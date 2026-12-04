package fr.rc4st.copilote;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.PendingIntent;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.SystemClock;
import androidx.core.content.ContextCompat;
import com.google.android.gms.location.ActivityRecognition;
import com.google.android.gms.location.ActivityTransition;
import com.google.android.gms.location.ActivityTransitionEvent;
import com.google.android.gms.location.ActivityTransitionRequest;
import com.google.android.gms.location.ActivityTransitionResult;
import com.google.android.gms.location.DetectedActivity;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Lot 81 · où est monsieur. Quatre signes, appli fermée comprise :
 * - la voiture : le Bluetooth de la voiture se connecte (départ) ou se coupe (garé) ;
 * - le Wi-Fi : celui de la maison (ou du travail) = il y est, à coup sûr ;
 * - le mouvement : « en véhicule » quand il n'y a pas de Bluetooth (facultatif) ;
 * - les zones posées par la page (maison, travail, rendez-vous chez un client), via GeoReceiver.
 * L'état (maison, route, garé, travail, client, ailleurs) et ses passages sont gardés ici ; la page les lit et les dessine.
 * Aux changements : les automatismes qu'il a réglés (adresses à appeler, ex. Home Assistant pour éteindre les lumières
 * oubliées), et les messages préparés par la page (« rien d'oublié ? » en partant, « en arrivant » au bureau…).
 */
public class Presence {

    static final String CLE_ETAT = "pres_etat";
    static final String CLE_JOURNAL = "pres_journal";
    static final String CLE_CONF = "pres_conf";      // préparé par la page : {on, voitures:[adresse], wifis:{ssid:{k,nom}}, mouv, autos:[{quand,url,corps,nom}], msgs:{cle:{t,x,u}}}
    static final String CLE_BT = "pres_bt";          // la voiture connectée (adresse Bluetooth), "" sinon
    static final String CLE_VUS = "pres_vus";        // les appareils Bluetooth vus se connecter (pour reconnaître la voiture)
    static final String CLE_PROCHE = "pres_proche";  // une zone atteinte en roulant : il y sera en se garant
    static final String CLE_LIEU = "pres_lieu";      // le dernier lieu « à faire ici » où il est passé
    static final String ACT_WIFI = "fr.rc4st.copilote.PRES_WIFI";
    static final String ACT_MOUV = "fr.rc4st.copilote.PRES_MOUV";
    static final int NOTIF_DEPART = 7821;

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(TempoNativePlugin.PREFS, Context.MODE_PRIVATE);
    }

    static JSONObject conf(Context c) {
        try { return new JSONObject(prefs(c).getString(CLE_CONF, "{}")); } catch (Exception e) { return new JSONObject(); }
    }

    static boolean actif(Context c) {
        return conf(c).optBoolean("on", false);
    }

    static JSONObject etat(Context c) {
        try { return new JSONObject(prefs(c).getString(CLE_ETAT, "{}")); } catch (Exception e) { return new JSONObject(); }
    }

    static JSONArray lis(Context c, String cle) {
        try { return new JSONArray(prefs(c).getString(cle, "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    /** les 40 derniers passages, pour que la page puisse dire ce qui s'est passé (et pourquoi) */
    static synchronized void journal(Context c, String k, String v) {
        try {
            JSONArray j = lis(c, CLE_JOURNAL);
            j.put(new JSONObject().put("t", System.currentTimeMillis()).put("k", k).put("v", v == null ? "" : v));
            while (j.length() > 40) j.remove(0);
            prefs(c).edit().putString(CLE_JOURNAL, j.toString()).apply();
        } catch (Exception ignored) {}
    }

    /** change l'état ; faux si rien ne change */
    static synchronized boolean pose(Context c, String k, String nom, String id, String src) {
        JSONObject e = etat(c);
        if (k.equals(e.optString("k")) && id.equals(e.optString("id", ""))) return false;
        try {
            JSONObject n = new JSONObject();
            n.put("k", k).put("t", System.currentTimeMillis()).put("nom", nom).put("id", id).put("src", src).put("de", e.optString("k", ""));
            prefs(c).edit().putString(CLE_ETAT, n.toString()).apply();
        } catch (Exception ignored) {}
        journal(c, k, src + (nom.isEmpty() ? "" : " · " + nom));
        TempoNativePlugin.signal("presence");
        return true;
    }

    // ------------------------------------------------------------------ les transitions

    /** la voiture démarre : on quitte l'endroit où l'on était */
    static void monte(Context c, String src) {
        JSONObject e = etat(c);
        String k = e.optString("k", "");
        if ("route".equals(k)) return;
        prefs(c).edit().remove(CLE_PROCHE).apply();
        if (!k.isEmpty() && !"ailleurs".equals(k) && !"gare".equals(k)) depart(c, k, e.optString("nom", ""));
        pose(c, "route", "", "", src);
    }

    /** la voiture s'arrête : là où la route menait (zone atteinte en roulant), la maison si son Wi-Fi est là, sinon « garé » */
    static void descend(Context c, String src) {
        JSONObject e = etat(c);
        if (!"route".equals(e.optString("k"))) return;
        if ("mouv".equals(src) && !prefs(c).getString(CLE_BT, "").isEmpty()) return;   // le mouvement ne contredit pas la voiture
        JSONObject w = wifiConnu(c);
        if (w != null) { arrive(c, w.optString("k"), w.optString("nom"), "", "garé · Wi-Fi", true); return; }
        JSONObject p = null;
        try { p = new JSONObject(prefs(c).getString(CLE_PROCHE, "")); } catch (Exception ignored) {}
        if (p != null && System.currentTimeMillis() - p.optLong("t") < 25 * 60000L) arrive(c, p.optString("k"), p.optString("nom"), p.optString("id"), "garé", true);
        else pose(c, "gare", "", "", src);
    }

    /** il arrive quelque part ; en roulant, on attend qu'il se gare (sauf le Wi-Fi : il y est) */
    static void arrive(Context c, String k, String nom, String id, String src, boolean force) {
        if (k == null || k.isEmpty()) return;
        JSONObject e = etat(c);
        if (!force && "route".equals(e.optString("k"))) {
            try { prefs(c).edit().putString(CLE_PROCHE, new JSONObject().put("k", k).put("nom", nom).put("id", id).put("t", System.currentTimeMillis()).toString()).apply(); } catch (Exception ignored) {}
            journal(c, "proche", k + (nom.isEmpty() ? "" : " · " + nom));
            TempoNativePlugin.signal("presence");
            return;
        }
        if (!pose(c, k, nom, id, src)) return;
        prefs(c).edit().remove(CLE_PROCHE).apply();
        autos(c, "arrivee_" + k, nom, false);
        message(c, "arrivee_" + k);
        if ("maison".equals(k)) GeoReceiver.chauffeParId(c, "chauffe-arrive", "présence");   // le Wi-Fi de la maison : le chauffage reprend son planning
    }

    /** il sort d'une zone (à pied, ou sans Bluetooth) */
    static void quitte(Context c, String k, String src) {
        JSONObject e = etat(c);
        if (!k.equals(e.optString("k"))) return;
        if (wifiDe(c, k)) { journal(c, "ignoré", "sortie de zone, mais toujours sur le Wi-Fi (" + k + ")"); return; }
        depart(c, k, e.optString("nom", ""));
        pose(c, "ailleurs", "", "", src);
    }

    /** en partant : ses automatismes, et ce qu'il ne doit pas oublier ; une fois par départ (10 min entre deux) */
    static void depart(Context c, String k, String nom) {
        SharedPreferences p = prefs(c);
        long now = System.currentTimeMillis();
        if (now - p.getLong("pres_dep_" + k, 0) < 10 * 60000L) return;
        p.edit().putLong("pres_dep_" + k, now).apply();
        autos(c, "depart_" + k, nom, false);
        message(c, "depart_" + k);
    }

    /** un lieu « à faire ici » (courses, colis, lieu habituel) : la page mettra la chose en avant */
    static void vu(Context c, String id) {
        try {
            prefs(c).edit().putString(CLE_LIEU, new JSONObject().put("id", id).put("t", System.currentTimeMillis()).toString()).apply();
            TempoNativePlugin.signal("presence");
        } catch (Exception ignored) {}
    }

    /** une zone posée par la page : {k, nom, id} */
    static void zone(Context c, JSONObject pr, boolean sortie) {
        if (pr == null || !actif(c)) return;
        String k = pr.optString("k", "");
        if (sortie) quitte(c, k, "zone");
        else arrive(c, k, pr.optString("nom", ""), pr.optString("id", ""), "zone", false);
    }

    // ------------------------------------------------------------------ les automatismes

    /** appelle les adresses réglées pour ce moment ({"evenement": …} en JSON, ou le corps donné) ; force = bouton « essayer » */
    static JSONArray autos(Context c, String quand, String nom, boolean force) {
        JSONArray res = new JSONArray();
        JSONArray L = conf(c).optJSONArray("autos");
        if (L == null) return res;
        SharedPreferences p = prefs(c);
        long now = System.currentTimeMillis();
        if (!force && now - p.getLong("pres_auto_" + quand, 0) < 5 * 60000L) return res;   // pas de rafale (allers-retours)
        p.edit().putLong("pres_auto_" + quand, now).apply();
        for (int i = 0; i < L.length(); i++) {
            JSONObject a = L.optJSONObject(i);
            if (a == null || !quand.equals(a.optString("quand"))) continue;
            String url = a.optString("url", "");
            if (!url.startsWith("https://") && !url.startsWith("http://")) continue;
            int code = 0;
            HttpURLConnection h = null;
            try {
                String corps = a.optString("corps", "");
                if (corps.isEmpty()) corps = new JSONObject().put("evenement", quand).put("lieu", nom == null ? "" : nom).put("t", now).toString();
                h = (HttpURLConnection) new URL(url).openConnection();
                h.setRequestMethod("POST");
                h.setConnectTimeout(5000);
                h.setReadTimeout(8000);
                h.setDoOutput(true);
                h.setRequestProperty("content-type", "application/json");
                try (OutputStream o = h.getOutputStream()) { o.write(corps.getBytes(StandardCharsets.UTF_8)); }
                code = h.getResponseCode();
            } catch (Exception ignored) {
                // pas de réseau (loin de la maison pour une adresse locale) : dit dans le journal
            } finally {
                if (h != null) h.disconnect();
            }
            boolean ok = code >= 200 && code < 300;
            String n = a.optString("nom", quand);
            journal(c, "auto", (ok ? "✓ " : "✗ ") + n + (ok ? "" : code > 0 ? " (" + code + ")" : " (injoignable)"));
            try { res.put(new JSONObject().put("nom", n).put("ok", ok).put("code", code)); } catch (Exception ignored) {}
        }
        return res;
    }

    /** le message préparé par la page pour ce moment ({t, x, u}) ; rien s'il est vide */
    static void message(Context c, String cle) {
        try {
            JSONObject m = conf(c).optJSONObject("msgs");
            JSONObject o = m == null ? null : m.optJSONObject(cle);
            if (o == null) return;
            String t = o.optString("t", ""), x = o.optString("x", "");
            if (t.isEmpty() || x.isEmpty()) return;
            GeoReceiver.show(c, "pres-" + cle, t, x, o.optString("u", "./"));
        } catch (Exception ignored) {}
    }

    // ------------------------------------------------------------------ la voiture (Bluetooth)

    static boolean permBt(Context c) {
        return Build.VERSION.SDK_INT < 31 || ContextCompat.checkSelfPermission(c, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
    }

    static boolean permMouv(Context c) {
        return Build.VERSION.SDK_INT < 29 || ContextCompat.checkSelfPermission(c, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED;
    }

    /** la voiture est-elle connectée ? (après 12 h sans nouvelle, on n'y croit plus) */
    static boolean btVoiture(Context c) {
        SharedPreferences p = prefs(c);
        if (!actif(c) || p.getString(CLE_BT, "").isEmpty()) return false;
        return System.currentTimeMillis() - p.getLong("pres_bt_t", 0) < 12 * 3600000L;
    }

    static boolean estVoiture(Context c, String mac, int cl) {
        JSONArray v = conf(c).optJSONArray("voitures");
        if (v != null && v.length() > 0) {
            for (int i = 0; i < v.length(); i++) if (mac.equalsIgnoreCase(v.optString(i))) return true;
            return false;
        }
        return cl == BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO || cl == BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE;
    }

    @SuppressLint("MissingPermission")
    static void bluetooth(Context c, BluetoothDevice d, boolean on) {
        String mac = "", nom = "";
        int cl = 0;
        try { mac = d.getAddress(); } catch (Exception ignored) {}
        try { nom = d.getName(); } catch (Exception ignored) {}
        try { BluetoothClass bc = d.getBluetoothClass(); if (bc != null) cl = bc.getDeviceClass(); } catch (Exception ignored) {}
        if (mac == null) mac = "";
        if (nom == null) nom = "";
        if (on) vuBt(c, mac, nom, cl);
        if (!actif(c) || mac.isEmpty() || !estVoiture(c, mac, cl)) return;
        SharedPreferences p = prefs(c);
        if (on) {
            p.edit().putString(CLE_BT, mac).putLong("pres_bt_t", System.currentTimeMillis()).apply();
            journal(c, "voiture", "Bluetooth connecté · " + nom);
            monte(c, "bt");
        } else if (mac.equalsIgnoreCase(p.getString(CLE_BT, ""))) {
            p.edit().putString(CLE_BT, "").apply();
            journal(c, "voiture", "Bluetooth coupé · " + nom);
            descend(c, "bt");
        }
        try { FilVecu.voiture(c); } catch (Throwable ignored) {}   // la route du fil vécu, comme avec Android Auto
    }

    /** les appareils vus se connecter (10 derniers) : la page propose de dire lequel est la voiture */
    static synchronized void vuBt(Context c, String mac, String nom, int cl) {
        if (mac.isEmpty()) return;
        try {
            JSONArray a = lis(c, CLE_VUS), b = new JSONArray();
            for (int i = 0; i < a.length(); i++) { JSONObject o = a.optJSONObject(i); if (o != null && !mac.equalsIgnoreCase(o.optString("mac"))) b.put(o); }
            b.put(new JSONObject().put("mac", mac).put("nom", nom).put("cl", cl).put("t", System.currentTimeMillis())
                .put("auto", cl == BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO || cl == BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE));
            while (b.length() > 10) b.remove(0);
            prefs(c).edit().putString(CLE_VUS, b.toString()).apply();
        } catch (Exception ignored) {}
    }

    /** les appareils appairés (pour choisir la voiture même avant de l'avoir vue) */
    @SuppressLint("MissingPermission")
    static JSONArray appaires(Context c) {
        JSONArray r = new JSONArray();
        if (!permBt(c)) return r;
        try {
            BluetoothManager bm = (BluetoothManager) c.getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothAdapter ad = bm == null ? null : bm.getAdapter();
            Set<BluetoothDevice> S = ad == null ? null : ad.getBondedDevices();
            if (S == null) return r;
            for (BluetoothDevice d : S) {
                int cl = 0;
                try { BluetoothClass bc = d.getBluetoothClass(); if (bc != null) cl = bc.getDeviceClass(); } catch (Exception ignored) {}
                String n = d.getName();
                r.put(new JSONObject().put("mac", d.getAddress()).put("nom", n == null ? "" : n).put("cl", cl)
                    .put("auto", cl == BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO || cl == BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE));
            }
        } catch (Exception ignored) {}
        return r;
    }

    // ------------------------------------------------------------------ le Wi-Fi

    static String propre(String s) {
        if (s == null) return "";
        s = s.trim();
        if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")) s = s.substring(1, s.length() - 1);
        if ("<unknown ssid>".equalsIgnoreCase(s) || "0x".equals(s)) return "";
        return s;
    }

    /** le nom du Wi-Fi actuel ("" sans Wi-Fi ou sans la permission de position) ; à appeler hors du fil principal */
    @SuppressLint("MissingPermission")
    static String ssid(Context c) {
        String s = "";
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) {   // pas de Wi-Fi actif : inutile d'attendre
                NetworkCapabilities a = cm.getNetworkCapabilities(cm.getActiveNetwork());
                if (a == null || !a.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "";
            }
            if (Build.VERSION.SDK_INT >= 31 && cm != null) {
                final String[] r = { "" };
                final CountDownLatch l = new CountDownLatch(1);
                ConnectivityManager.NetworkCallback cb = new ConnectivityManager.NetworkCallback(ConnectivityManager.NetworkCallback.FLAG_INCLUDE_LOCATION_INFO) {
                    @Override
                    public void onCapabilitiesChanged(Network n, NetworkCapabilities nc) {
                        if (nc != null && nc.getTransportInfo() instanceof WifiInfo) {
                            r[0] = ((WifiInfo) nc.getTransportInfo()).getSSID();
                            l.countDown();
                        }
                    }
                };
                cm.registerNetworkCallback(new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), cb);
                try { l.await(2500, TimeUnit.MILLISECONDS); } catch (InterruptedException ignored) {}
                try { cm.unregisterNetworkCallback(cb); } catch (Exception ignored) {}
                s = propre(r[0]);
            }
        } catch (Exception ignored) {}
        if (s.isEmpty()) {
            try {
                WifiManager wm = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                WifiInfo wi = wm == null ? null : wm.getConnectionInfo();
                if (wi != null) s = propre(wi.getSSID());
            } catch (Exception ignored) {}
        }
        return s;
    }

    /** le Wi-Fi actuel, s'il est connu ({k, nom}) */
    static JSONObject wifiConnu(Context c) {
        JSONObject w = conf(c).optJSONObject("wifis");
        if (w == null || w.length() == 0) return null;
        String s = ssid(c);
        prefs(c).edit().putString("pres_wifi", s).apply();
        return s.isEmpty() ? null : w.optJSONObject(s);
    }

    static boolean wifiDe(Context c, String k) {
        JSONObject w = wifiConnu(c);
        return w != null && k.equals(w.optString("k"));
    }

    static void wifi(Context c) {
        if (!actif(c)) return;
        JSONObject w = wifiConnu(c);
        if (w != null) arrive(c, w.optString("k"), w.optString("nom", ""), "", "wifi", true);
    }

    // ------------------------------------------------------------------ mise en route

    static PendingIntent interne(Context c, String act, int rc) {
        Intent i = new Intent(c, Interne.class).setAction(act);
        return PendingIntent.getBroadcast(c, rc, i, PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0));
    }

    /** (re)branche le Wi-Fi et le mouvement selon les réglages ; au démarrage du téléphone et à chaque réglage */
    @SuppressLint("MissingPermission")
    static void demarre(Context c) {
        JSONObject cf = conf(c);
        boolean on = cf.optBoolean("on", false);
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            PendingIntent pw = interne(c, ACT_WIFI, 7331);
            try { cm.unregisterNetworkCallback(pw); } catch (Exception ignored) {}
            JSONObject w = cf.optJSONObject("wifis");
            if (on && w != null && w.length() > 0) cm.registerNetworkCallback(new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), pw);
        } catch (Exception ignored) {}
        try {
            PendingIntent pm = interne(c, ACT_MOUV, 7332);
            if (on && cf.optBoolean("mouv", false) && permMouv(c)) {
                List<ActivityTransition> L = new ArrayList<>();
                L.add(new ActivityTransition.Builder().setActivityType(DetectedActivity.IN_VEHICLE).setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_ENTER).build());
                L.add(new ActivityTransition.Builder().setActivityType(DetectedActivity.IN_VEHICLE).setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_EXIT).build());
                ActivityRecognition.getClient(c).requestActivityTransitionUpdates(new ActivityTransitionRequest(L), pm);
            } else {
                ActivityRecognition.getClient(c).removeActivityTransitionUpdates(pm);
            }
        } catch (SecurityException ignored) {
        } catch (Exception ignored) {}
    }

    /** ce que la page lit : l'état, les passages, ce qui est vu, les permissions */
    static JSONObject resume(Context c) {
        JSONObject r = new JSONObject();
        try {
            SharedPreferences p = prefs(c);
            r.put("etat", etat(c));
            r.put("journal", lis(c, CLE_JOURNAL));
            r.put("vus", lis(c, CLE_VUS));
            r.put("bt", btVoiture(c) ? p.getString(CLE_BT, "") : "");
            r.put("wifi", ssid(c));
            try { r.put("proche", new JSONObject(p.getString(CLE_PROCHE, "{}"))); } catch (Exception ignored) {}
            try { r.put("lieu", new JSONObject(p.getString(CLE_LIEU, "{}"))); } catch (Exception ignored) {}
            r.put("permBt", permBt(c));
            r.put("permMouv", permMouv(c));
        } catch (Exception ignored) {}
        return r;
    }

    // ------------------------------------------------------------------ les récepteurs

    /** ce que le système envoie : la voiture (Bluetooth), le redémarrage, la mise à jour de l'appli */
    public static class Systeme extends BroadcastReceiver {
        @Override
        public void onReceive(Context ctx, Intent i) {
            final String a = i == null ? null : i.getAction();
            if (a == null) return;
            final Context c = ctx.getApplicationContext();
            if (Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) {
                final PendingResult pr = goAsync();
                new Thread(() -> {
                    try { demarre(c); } catch (Throwable ignored) {}
                    try { GeoReceiver.rearmer(c); } catch (Throwable ignored) {}
                    try { Veilles.armer(c); } catch (Throwable ignored) {}
                    if (pr != null) pr.finish();
                }).start();
                return;
            }
            if (!BluetoothDevice.ACTION_ACL_CONNECTED.equals(a) && !BluetoothDevice.ACTION_ACL_DISCONNECTED.equals(a)) return;
            final BluetoothDevice d;
            try {
                d = Build.VERSION.SDK_INT >= 33 ? i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice.class) : i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
            } catch (Exception e) {
                return;
            }
            if (d == null) return;
            final boolean on = BluetoothDevice.ACTION_ACL_CONNECTED.equals(a);
            final PendingResult pr = goAsync();
            new Thread(() -> {
                try { bluetooth(c, d, on); } catch (Throwable ignored) {}
                if (pr != null) pr.finish();
            }).start();
        }
    }

    /** ce que l'appli s'est demandé : le Wi-Fi qui se connecte, le mouvement */
    public static class Interne extends BroadcastReceiver {
        @Override
        public void onReceive(Context ctx, Intent i) {
            final String a = i == null ? null : i.getAction();
            if (a == null) return;
            final Context c = ctx.getApplicationContext();
            if (ACT_WIFI.equals(a)) {
                final PendingResult pr = goAsync();
                new Thread(() -> {
                    try { wifi(c); } catch (Throwable ignored) {}
                    if (pr != null) pr.finish();
                }).start();
                return;
            }
            if (ACT_MOUV.equals(a) && ActivityTransitionResult.hasResult(i)) {
                ActivityTransitionResult r = ActivityTransitionResult.extractResult(i);
                if (r == null || !actif(c)) return;
                final List<Integer> faits = new ArrayList<>();
                long maint = SystemClock.elapsedRealtimeNanos();
                for (ActivityTransitionEvent e : r.getTransitionEvents()) {
                    if (e.getActivityType() != DetectedActivity.IN_VEHICLE) continue;
                    if (maint - e.getElapsedRealTimeNanos() > 15L * 60 * 1000000000L) continue;   // un vieux signe, livré en retard
                    faits.add(e.getTransitionType());
                }
                if (faits.isEmpty()) return;
                final PendingResult pr = goAsync();
                new Thread(() -> {
                    try {
                        for (int t : faits) {
                            if (t == ActivityTransition.ACTIVITY_TRANSITION_ENTER) { if (prefs(c).getString(CLE_BT, "").isEmpty()) monte(c, "mouv"); }
                            else descend(c, "mouv");
                        }
                    } catch (Throwable ignored) {}
                    if (pr != null) pr.finish();
                }).start();
            }
        }
    }
}
