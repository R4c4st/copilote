package fr.rc4st.copilote;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.StatusBarNotification;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import java.util.HashMap;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Lot 78 · le fil vécu : ce que le téléphone voit de la journée, sans rien lire d'autre.
 * - un appel décroché : du début à la fin de la notification d'appel en cours (2 min au moins) ;
 * - la route : Android Auto connecté, puis déconnecté (« garé »).
 * Gardé deux jours ; la page le dessine sur le fil et décale ce qui est souple.
 * En montant en voiture, les appels que la page propose pour la route ; en se garant, ce qui attendait ce moment.
 */
public class FilVecu {

    static final String CLE = "fil_vecu";
    static final String CLE_ROUTE = "fil_route";   // {"t":"…","x":"…"} préparé par la page
    static final String CLE_GARE = "fil_gare";
    static final String CLE_CAR = "fil_car";       // début de la route en cours (0 : pas en voiture)
    static final String CANAL = "fil_moment";
    static final String CLE_DEBRIEF = "fil_debrief";   // {"on":…,"susp":…,"calme":"…"} préparé par la page
    static final String CANAL_DEBRIEF = "fil_debrief";
    static final String GEARHEAD = "com.google.android.projection.gearhead";

    private static final Map<String, Long> APPELS = new HashMap<>();
    private static final Map<String, String> QUI = new HashMap<>();
    private static long carVu = 0;
    private static BroadcastReceiver RECEPTEUR = null;

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(TempoNativePlugin.PREFS, Context.MODE_PRIVATE);
    }

    static synchronized JSONArray journal(Context c) {
        try { return new JSONArray(prefs(c).getString(CLE, "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    static synchronized void ajoute(Context c, String k, long s, long e, String t) {
        JSONArray a = journal(c), b = new JSONArray();
        long lim = System.currentTimeMillis() - 2 * 86400000L;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && o.optLong("e", o.optLong("s")) > lim) b.put(o);
        }
        try {
            JSONObject o = new JSONObject();
            o.put("k", k); o.put("s", s); o.put("e", e); o.put("t", t == null ? "" : t);
            b.put(o);
        } catch (Exception ignored) {}
        while (b.length() > 80) b.remove(0);
        prefs(c).edit().putString(CLE, b.toString()).apply();
        TempoNativePlugin.signal("vecu");
    }

    /** ce qui est en cours : un appel (début), la route (début) */
    static JSONObject enCours(Context c) {
        JSONObject o = new JSONObject();
        try {
            long a = 0; String q = "";
            synchronized (APPELS) {
                for (Map.Entry<String, Long> e : APPELS.entrySet()) if (a == 0 || e.getValue() < a) { a = e.getValue(); q = QUI.containsKey(e.getKey()) ? QUI.get(e.getKey()) : ""; }
            }
            if (a > 0) { o.put("appel", a); o.put("qui", q); }
            long r = prefs(c).getLong(CLE_CAR, 0);
            if (r > 0) o.put("route", r);
        } catch (Exception ignored) {}
        return o;
    }

    private static String titre(Notification n) {
        try {
            CharSequence t = n.extras == null ? null : n.extras.getCharSequence(Notification.EXTRA_TITLE);
            return t == null ? "" : t.toString().trim();
        } catch (Exception e) { return ""; }
    }

    static void examine(Context c, StatusBarNotification sbn) {
        String pkg = sbn.getPackageName();
        if (pkg == null) return;
        Notification n = sbn.getNotification();
        if (n == null) return;
        if (GEARHEAD.equals(pkg)) { voiture(c); return; }
        boolean appel = Notification.CATEGORY_CALL.equals(n.category) && (n.flags & Notification.FLAG_ONGOING_EVENT) != 0;
        if (appel && (TempoNotifListener.DIALER.contains(pkg) || TempoNotifListener.WA.contains(pkg))) {
            boolean neuf;
            synchronized (APPELS) {
                neuf = !APPELS.containsKey(sbn.getKey());
                if (neuf) APPELS.put(sbn.getKey(), System.currentTimeMillis());
                String q = titre(n);
                if (!q.isEmpty()) QUI.put(sbn.getKey(), q);
            }
            if (neuf) TempoNativePlugin.signal("vecu");
        }
        if (System.currentTimeMillis() - carVu > 60000L) voiture(c);
    }

    static void retire(Context c, StatusBarNotification sbn) {
        String pkg = sbn.getPackageName();
        if (GEARHEAD.equals(pkg)) { voiture(c); return; }
        Long s; String q;
        synchronized (APPELS) { s = APPELS.remove(sbn.getKey()); q = QUI.remove(sbn.getKey()); }
        if (s == null) return;
        long e = System.currentTimeMillis();
        if (e - s >= 2 * 60000L) { ajoute(c, "appel", s, e, q); debrief(c, e, q); }   // une sonnerie sans réponse ne compte pas
        else TempoNativePlugin.signal("vecu");
    }

    /** lot 2 : après un appel, « Débrief ? ». Le lien ne porte que l'heure de fin : le nom est relu dans le journal. */
    private static void debrief(Context c, long fin, String qui) {
        try {
            JSONObject o = new JSONObject(prefs(c).getString(CLE_DEBRIEF, "{}"));
            if (!o.optBoolean("on", true) || o.optBoolean("susp") || Veilles.calme(o.optString("calme", "21:00-07:00"))) return;
            NotificationManagerCompat nmc = NotificationManagerCompat.from(c);
            if (!nmc.areNotificationsEnabled()) return;
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null && nm.getNotificationChannel(CANAL_DEBRIEF) == null) {
                    NotificationChannel ch = new NotificationChannel(CANAL_DEBRIEF, "Débrief après appel", NotificationManager.IMPORTANCE_DEFAULT);
                    ch.setShowBadge(false);
                    nm.createNotificationChannel(ch);
                }
            }
            boolean inconnu = qui == null || qui.isEmpty() || qui.matches("[+\\d\\s().-]+");
            Intent vue = new Intent(c, MainActivity.class).setAction(Intent.ACTION_VIEW)
                .setData(Uri.parse("copilote://debrief?t=" + fin)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            PendingIntent pi = PendingIntent.getActivity(c, 7813, vue, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            nmc.notify(7813, new NotificationCompat.Builder(c, CANAL_DEBRIEF)
                .setSmallIcon(R.drawable.ic_stat_tempo)
                .setContentTitle(inconnu ? "Débrief ?" : "Débrief avec " + qui + " ?")
                .setContentText("Un truc à retenir ?")
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .setTimeoutAfter(30 * 60000L)
                .build());
        } catch (Exception ignored) {}
    }

    /** la voiture : on regarde l'état d'Android Auto, au plus une fois par minute, et à chaque signe (câble, Android Auto) */
    static synchronized void voiture(Context c) {
        carVu = System.currentTimeMillis();
        boolean v;
        try { v = Veilles.enVoiture(c); } catch (Exception e) { return; }
        long debut = prefs(c).getLong(CLE_CAR, 0);
        if (v && debut == 0) {
            prefs(c).edit().putLong(CLE_CAR, carVu).apply();
            TempoNativePlugin.signal("vecu");
            moment(c, CLE_ROUTE, 7811);
        } else if (!v && debut > 0) {
            prefs(c).edit().putLong(CLE_CAR, 0).apply();
            if (carVu - debut >= 3 * 60000L) ajoute(c, "route", debut, carVu, "");
            else TempoNativePlugin.signal("vecu");
            try { NotificationManagerCompat.from(c).cancel(7811); } catch (Exception ignored) {}
            moment(c, CLE_GARE, 7812);
        }
    }

    /** écouté depuis l'écouteur de notifications (toujours en vie) : la connexion à la voiture, le câble */
    static void ecoute(Context c) {
        if (RECEPTEUR != null) return;
        final Context app = c.getApplicationContext();
        RECEPTEUR = new BroadcastReceiver() {
            @Override
            public void onReceive(Context x, Intent i) {
                try { voiture(app); } catch (Exception ignored) {}
                try { new Handler(Looper.getMainLooper()).postDelayed(() -> { try { voiture(app); } catch (Exception ignored) {} }, 20000); } catch (Exception ignored) {}
            }
        };
        IntentFilter f = new IntentFilter("androidx.car.app.connection.action.CAR_CONNECTION_UPDATED");
        f.addAction(Intent.ACTION_POWER_CONNECTED);
        f.addAction(Intent.ACTION_POWER_DISCONNECTED);
        try {
            if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(RECEPTEUR, f, Context.RECEIVER_EXPORTED);
            else app.registerReceiver(RECEPTEUR, f);
        } catch (Exception e) { RECEPTEUR = null; }
    }

    static void ranger(Context c, String route, String gare, String debrief) {
        SharedPreferences.Editor e = prefs(c).edit();
        if (debrief != null) {
            e.putString(CLE_DEBRIEF, debrief);
            if (debrief.contains("\"on\":false") || debrief.contains("\"susp\":true")) try { NotificationManagerCompat.from(c).cancel(7813); } catch (Exception ignored) {}
        }
        if (route != null) e.putString(CLE_ROUTE, route);
        if (gare != null) e.putString(CLE_GARE, gare);
        e.apply();
    }

    /** la notification du moment : sur la route (des appels possibles), garé (ce qui attendait) */
    private static void moment(Context c, String cle, int id) {
        try {
            JSONObject o = new JSONObject(prefs(c).getString(cle, "{}"));
            String t = o.optString("t", ""), x = o.optString("x", "");
            if (t.isEmpty() || x.isEmpty() || Veilles.calme(o.optString("calme", ""))) return;
            NotificationManagerCompat nmc = NotificationManagerCompat.from(c);
            if (!nmc.areNotificationsEnabled()) return;
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null && nm.getNotificationChannel(CANAL) == null) {
                    NotificationChannel ch = new NotificationChannel(CANAL, "Le bon moment (route, garé)", NotificationManager.IMPORTANCE_DEFAULT);
                    ch.setDescription("En montant en voiture, les appels possibles ; en se garant, ce qui attendait ce moment");
                    ch.setShowBadge(false);
                    nm.createNotificationChannel(ch);
                }
            }
            Intent vue = new Intent(c, MainActivity.class).setAction(Intent.ACTION_VIEW)
                .setData(Uri.parse("copilote://ouvrir?u=" + Uri.encode(o.optString("u", "./")))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            PendingIntent pi = PendingIntent.getActivity(c, id, vue, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            NotificationCompat.Builder b = new NotificationCompat.Builder(c, CANAL)
                .setSmallIcon(R.drawable.ic_stat_tempo)
                .setContentTitle(t)
                .setContentText(x)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(x))
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(pi)
                .setTimeoutAfter(id == 7811 ? 30 * 60000L : 2 * 3600000L);
            nmc.notify(id, b.build());
        } catch (SecurityException ignored) {
        } catch (Exception ignored) {}
    }
}
