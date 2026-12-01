package fr.rc4st.copilote;

import android.Manifest;
import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.ContactsContract;
import android.provider.Telephony;
import android.telephony.SmsManager;
import androidx.core.content.ContextCompat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Lot 68 · les textos du téléphone, pour le Hub.
 * L'historique complet vient du fournisseur SMS d'Android (lecture seule), le nom vient des contacts.
 * L'envoi passe par le réseau du téléphone, comme depuis Messages ; Android range le texto envoyé
 * dans Messages (Nestor n'est pas l'appli de SMS par défaut, il n'écrit rien lui-même).
 * Les RCS (« chat » de Messages) ne sont pas dans ce fournisseur : ils restent captés par les notifications.
 */
final class Textos {

    private Textos() {}

    static final long FENETRE = 60L * 86400000L;   // les fils actifs ces 60 derniers jours
    static final int MAX_FILS = 40, MAX_LIGNES = 2500, MAX_MSG = 60;

    static boolean lecture(Context c) {
        return ContextCompat.checkSelfPermission(c, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED;
    }

    static boolean envoi(Context c) {
        if (ContextCompat.checkSelfPermission(c, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) return false;
        return telephonie(c);
    }

    /** le téléphone sait-il envoyer des textos ? (une tablette sans carte SIM, non) */
    static boolean telephonie(Context c) {
        try {
            String f = Build.VERSION.SDK_INT >= 33 ? PackageManager.FEATURE_TELEPHONY_MESSAGING : PackageManager.FEATURE_TELEPHONY;
            return c.getPackageManager().hasSystemFeature(f);
        } catch (Exception e) {
            return true;
        }
    }

    // ------------------------------------------------------------------ les noms

    private static final Map<String, String[]> NOMS = new HashMap<>();   // numéro → { nom, heure }

    static String chiffres(String a) { return a == null ? "" : a.replaceAll("[^0-9]", ""); }

    /** deux numéros sont le même si leurs 9 derniers chiffres concordent (+33 6… = 06…) */
    static boolean memeNumero(String a, String b) {
        String x = chiffres(a), y = chiffres(b);
        if (x.length() < 8 || y.length() < 8) return x.equals(y) && !x.isEmpty();
        String fx = x.substring(Math.max(0, x.length() - 9)), fy = y.substring(Math.max(0, y.length() - 9));
        return fx.equals(fy);
    }

    /** un expéditeur automatique : code court, nom de société (AMELI, 38015…) */
    static boolean auto(String adresse) {
        return chiffres(adresse).length() < 8;
    }

    /** le nom du contact, sinon le numéro tel quel */
    static synchronized String nom(Context c, String adresse) {
        if (adresse == null || adresse.isEmpty()) return "";
        String[] k = NOMS.get(adresse);
        long now = System.currentTimeMillis();
        if (k != null && now - Long.parseLong(k[1]) < 10 * 60000L) return k[0];
        String n = adresse;
        if (!auto(adresse) && ContextCompat.checkSelfPermission(c, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            try (Cursor q = c.getContentResolver().query(
                    Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(adresse)),
                    new String[] { ContactsContract.PhoneLookup.DISPLAY_NAME }, null, null, null)) {
                if (q != null && q.moveToFirst()) { String d = q.getString(0); if (d != null && !d.trim().isEmpty()) n = d.trim(); }
            } catch (Exception ignored) {}
        }
        NOMS.put(adresse, new String[] { n, String.valueOf(now) });
        return n;
    }

    // ------------------------------------------------------------------ lecture

    static boolean moi(int type) { return type != Telephony.Sms.MESSAGE_TYPE_INBOX && type != Telephony.Sms.MESSAGE_TYPE_ALL; }

    /** un fil par correspondant, le plus récent d'abord : { th, num, nom, auto, maj, moi, vu, der:{t,moi,x}, nl } */
    static List<JSONObject> fils(Context c) {
        List<JSONObject> r = new ArrayList<>();
        if (!lecture(c)) return r;
        Map<Long, JSONObject> par = new LinkedHashMap<>();
        long lim = System.currentTimeMillis() - FENETRE;
        try (Cursor q = c.getContentResolver().query(Telephony.Sms.CONTENT_URI,
                new String[] { Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS, Telephony.Sms.DATE, Telephony.Sms.TYPE, Telephony.Sms.READ, Telephony.Sms.BODY },
                Telephony.Sms.DATE + " > ? AND " + Telephony.Sms.TYPE + " != " + Telephony.Sms.MESSAGE_TYPE_DRAFT, new String[] { String.valueOf(lim) }, Telephony.Sms.DATE + " DESC")) {
            if (q == null) return r;
            int lignes = 0;
            while (q.moveToNext() && lignes++ < MAX_LIGNES) {
                long th = q.getLong(0);
                String ad = q.getString(1);
                long t = q.getLong(2);
                int type = q.getInt(3);
                boolean lu = q.getInt(4) != 0, mien = moi(type);
                String x = q.getString(5);
                JSONObject f = par.get(th);
                if (f == null) {
                    if (par.size() >= MAX_FILS) continue;
                    if (ad == null || ad.isEmpty()) continue;
                    f = new JSONObject();
                    f.put("th", th);
                    f.put("num", ad);
                    f.put("maj", t);
                    JSONObject der = new JSONObject();
                    der.put("t", t);
                    der.put("moi", mien);
                    String s = x == null ? "" : x.trim();
                    der.put("x", s.length() > 160 ? s.substring(0, 160) : s);
                    f.put("der", der);
                    f.put("moi", 0L);
                    f.put("vu", 0L);
                    f.put("nl", 0);
                    par.put(th, f);
                }
                if (mien) { if (f.optLong("moi") == 0) f.put("moi", t); }
                else if (lu) { if (f.optLong("vu") == 0) f.put("vu", t); }
                else f.put("nl", f.optInt("nl") + 1);
            }
        } catch (Exception ignored) {}
        for (JSONObject f : par.values()) {
            try {
                String ad = f.optString("num");
                f.put("nom", nom(c, ad));
                f.put("auto", auto(ad));
                r.add(f);
            } catch (Exception ignored) {}
        }
        return r;
    }

    /** les derniers messages d'un fil, du plus ancien au plus récent : { t, moi, x } */
    static JSONArray messages(Context c, long th) {
        JSONArray m = new JSONArray();
        if (!lecture(c) || th < 0) return m;
        List<JSONObject> l = new ArrayList<>();
        try (Cursor q = c.getContentResolver().query(Telephony.Sms.CONTENT_URI,
                new String[] { Telephony.Sms.DATE, Telephony.Sms.TYPE, Telephony.Sms.BODY },
                Telephony.Sms.THREAD_ID + " = ? AND " + Telephony.Sms.TYPE + " != " + Telephony.Sms.MESSAGE_TYPE_DRAFT, new String[] { String.valueOf(th) }, Telephony.Sms.DATE + " DESC")) {
            if (q == null) return m;
            while (q.moveToNext() && l.size() < MAX_MSG) {
                String x = q.getString(2);
                if (x == null || x.trim().isEmpty()) continue;
                JSONObject o = new JSONObject();
                o.put("t", q.getLong(0));
                o.put("moi", moi(q.getInt(1)));
                o.put("x", x.length() > 2000 ? x.substring(0, 2000) : x);
                o.put("sms", true);
                l.add(o);
            }
        } catch (Exception ignored) {}
        for (int i = l.size() - 1; i >= 0; i--) m.put(l.get(i));
        return m;
    }

    /** le numéro d'un fil */
    static String adresse(Context c, long th) {
        if (!lecture(c)) return "";
        try (Cursor q = c.getContentResolver().query(Telephony.Sms.CONTENT_URI, new String[] { Telephony.Sms.ADDRESS },
                Telephony.Sms.THREAD_ID + " = ?", new String[] { String.valueOf(th) }, Telephony.Sms.DATE + " DESC")) {
            while (q != null && q.moveToNext()) { String a = q.getString(0); if (a != null && !a.isEmpty()) return a; }
        } catch (Exception ignored) {}
        return "";
    }

    /** le fil d'un numéro (pour rattacher une conversation captée par notification) ; -1 s'il n'y en a pas */
    static long filDe(Context c, String num, String nomContact) {
        for (JSONObject f : fils(c)) {
            if ((num != null && !num.isEmpty() && memeNumero(num, f.optString("num")))
                || (nomContact != null && !nomContact.isEmpty() && Conversations.norm(nomContact).equals(Conversations.norm(f.optString("nom")))))
                return f.optLong("th", -1);
        }
        return -1;
    }

    // ------------------------------------------------------------------ envoi

    /** envoie un texto ; attend l'accusé du réseau (au plus 12 s) : { ok, err?, t } */
    static JSONObject envoyer(Context c, String adresse, String texte) {
        JSONObject r = new JSONObject();
        try {
            String tx = texte == null ? "" : texte.trim();
            if (tx.isEmpty()) { r.put("ok", false); r.put("err", "vide"); return r; }
            if (adresse == null || adresse.trim().isEmpty() || auto(adresse)) { r.put("ok", false); r.put("err", "numero"); return r; }
            if (!envoi(c)) { r.put("ok", false); r.put("err", "permission"); return r; }
            SmsManager sm = Build.VERSION.SDK_INT >= 31 ? c.getSystemService(SmsManager.class) : SmsManager.getDefault();
            if (sm == null) { r.put("ok", false); r.put("err", "reseau"); return r; }
            ArrayList<String> parts = sm.divideMessage(tx);
            String action = c.getPackageName() + ".TEXTO_PARTI." + System.nanoTime();
            final CountDownLatch fin = new CountDownLatch(parts.size());
            final AtomicInteger echecs = new AtomicInteger(0);
            final AtomicInteger code = new AtomicInteger(Activity.RESULT_OK);
            BroadcastReceiver br = new BroadcastReceiver() {
                @Override public void onReceive(Context cx, Intent i) {
                    int rc = getResultCode();
                    if (rc != Activity.RESULT_OK) { echecs.incrementAndGet(); code.set(rc); }
                    fin.countDown();
                }
            };
            ContextCompat.registerReceiver(c, br, new IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED);
            ArrayList<PendingIntent> pis = new ArrayList<>();
            for (int i = 0; i < parts.size(); i++) {
                Intent it = new Intent(action).setPackage(c.getPackageName());
                pis.add(PendingIntent.getBroadcast(c, i, it, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_ONE_SHOT));
            }
            long t = System.currentTimeMillis();
            try {
                if (parts.size() > 1) sm.sendMultipartTextMessage(adresse, null, parts, pis, null);
                else sm.sendTextMessage(adresse, null, tx, pis.get(0), null);
                boolean recu = fin.await(12, TimeUnit.SECONDS);
                if (echecs.get() > 0) {
                    r.put("ok", false);
                    int rc = code.get();
                    r.put("err", rc == SmsManager.RESULT_ERROR_NO_SERVICE || rc == SmsManager.RESULT_ERROR_RADIO_OFF ? "reseau" : "envoi");
                    r.put("code", rc);
                } else {
                    r.put("ok", true);
                    if (!recu) r.put("attente", true);   // parti vers le réseau, accusé pas encore reçu
                }
                r.put("t", t);
            } finally {
                try { c.unregisterReceiver(br); } catch (Exception ignored) {}
            }
        } catch (SecurityException e) {
            try { r.put("ok", false); r.put("err", "permission"); } catch (Exception ignored) {}
        } catch (Exception e) {
            try { r.put("ok", false); r.put("err", String.valueOf(e.getMessage())); } catch (Exception ignored) {}
        }
        return r;
    }
}
