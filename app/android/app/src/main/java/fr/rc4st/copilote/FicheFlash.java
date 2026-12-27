package fr.rc4st.copilote;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Parcelable;
import android.service.notification.StatusBarNotification;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import java.text.Normalizer;
import java.util.HashMap;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Lot 76 · la fiche flash : quand quelqu'un écrit ou appelle, une ligne sur ce qui est en cours avec lui
 * (une promesse, ce qu'il te doit, une tâche, une veille, un anniversaire proche).
 * Les lignes sont préparées par la page de Nestor et rangées ici ; on ne fait que les retrouver par le nom affiché.
 * Rien ne quitte le téléphone, rien n'est lu au-delà du nom de l'expéditeur.
 */
public class FicheFlash {

    static final String CLE = "fiches_flash";
    static final String CANAL = "fiche_flash";
    static final String TAG = "fiche_flash";

    private static final Map<String, Long> VU = new HashMap<>();
    private static JSONArray CACHE = null;
    private static String CACHE_SRC = null;
    private static String CALME = "";   // lot 1 : heures calmes, préparées par la page

    /** la page range ses lignes : {"t":…, "l":[{"n":["marc martin"],"t":"Marc Martin","x":"…"}]} */
    static void range(Context c, String json) {
        c.getSharedPreferences(TempoNativePlugin.PREFS, Context.MODE_PRIVATE).edit().putString(CLE, json == null ? "" : json).apply();
        synchronized (FicheFlash.class) { CACHE = null; CACHE_SRC = null; }
    }

    static int combien(Context c) {
        return liste(c).length();
    }

    private static String s(CharSequence c) {
        return c == null ? "" : c.toString().trim();
    }

    /** même clé que la page : sans accents, en minuscules, lettres et chiffres seulement */
    static String norm(String x) {
        if (x == null) return "";
        String n = Normalizer.normalize(x, Normalizer.Form.NFD).replaceAll("[\\u0300-\\u036f]", "").toLowerCase();
        return n.replaceAll("[^a-z0-9]+", " ").trim();
    }

    private static JSONArray liste(Context c) {
        String src = c.getSharedPreferences(TempoNativePlugin.PREFS, Context.MODE_PRIVATE).getString(CLE, "");
        if (src == null) src = "";
        synchronized (FicheFlash.class) {
            if (CACHE != null && src.equals(CACHE_SRC)) return CACHE;
            JSONArray a = new JSONArray();
            try {
                if (!src.isEmpty()) {
                    JSONObject o = new JSONObject(src);
                    CALME = o.optString("calme", "");
                    JSONArray l = o.optJSONArray("l");
                    if (l != null) a = l;
                }
            } catch (Exception ignored) {}
            CACHE = a;
            CACHE_SRC = src;
            return a;
        }
    }

    static JSONObject trouve(JSONArray l, String k) {
        if (k == null || k.length() < 2) return null;
        for (int i = 0; i < l.length(); i++) {
            JSONObject e = l.optJSONObject(i);
            if (e == null) continue;
            JSONArray ns = e.optJSONArray("n");
            if (ns == null) continue;
            for (int j = 0; j < ns.length(); j++) {
                String m = ns.optString(j, "");
                if (m.length() >= 2 && (k.equals(m) || k.startsWith(m + " "))) return e;
            }
        }
        return null;
    }

    /** chaque notification passe ici, très vite s'il n'y a rien de préparé */
    static void examine(Context c, StatusBarNotification sbn) {
        String pkg = sbn.getPackageName();
        if (pkg == null) return;
        boolean dialer = TempoNotifListener.DIALER.contains(pkg);
        boolean msg = TempoNotifListener.SMS.contains(pkg) || TempoNotifListener.WA.contains(pkg) || "com.snapchat.android".equals(pkg);
        if (!dialer && !msg) return;
        Notification n = sbn.getNotification();
        if (n == null || n.extras == null) return;
        if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
        boolean enCours = (n.flags & Notification.FLAG_ONGOING_EVENT) != 0;
        boolean appel = Notification.CATEGORY_CALL.equals(n.category) || (dialer && enCours);
        if (dialer && !appel) return;     // appel manqué, messagerie : Nestor le traite ailleurs
        if (!appel && enCours) return;
        JSONArray l = liste(c);
        if (l.length() == 0 || Veilles.calme(CALME)) return;
        Bundle ex = n.extras;
        if (ex.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false)) return;   // un groupe n'est pas une personne
        String qui = s(ex.getCharSequence(Notification.EXTRA_TITLE));
        if (!appel) {
            Parcelable[] msgs = ex.getParcelableArray(Notification.EXTRA_MESSAGES);
            if (msgs != null && msgs.length > 0 && msgs[msgs.length - 1] instanceof Bundle) {
                String exp = s(((Bundle) msgs[msgs.length - 1]).getCharSequence("sender"));
                if (!exp.isEmpty()) qui = exp;
            }
        }
        JSONObject e = trouve(l, norm(qui));
        if (e == null && appel) e = trouve(l, norm(s(ex.getCharSequence(Notification.EXTRA_TEXT))));
        if (e == null) return;
        String x = e.optString("x", "");
        if (x.isEmpty()) return;
        String nom = e.optString("t", qui);
        long now = System.currentTimeMillis();
        synchronized (VU) {
            Long t = VU.get(nom);
            if (t != null && now - t < (appel ? 5 * 60000L : 2 * 3600000L)) return;   // une fois suffit
            VU.put(nom, now);
        }
        montre(c, nom, x, appel);
    }

    private static void montre(Context c, String nom, String x, boolean appel) {
        NotificationManagerCompat nmc = NotificationManagerCompat.from(c);
        if (!nmc.areNotificationsEnabled()) return;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(CANAL) == null) {
                NotificationChannel ch = new NotificationChannel(CANAL, "Fiche flash", NotificationManager.IMPORTANCE_HIGH);
                ch.setDescription("Quand quelqu'un écrit ou appelle : une ligne sur ce qui est en cours avec lui");
                ch.setSound(null, null);
                ch.enableVibration(false);
                ch.setShowBadge(false);
                nm.createNotificationChannel(ch);
            }
        }
        int code = ("ff|" + nom).hashCode();
        Intent vue = new Intent(c, MainActivity.class).setAction(Intent.ACTION_VIEW)
            .setData(Uri.parse("copilote://ouvrir?u=" + Uri.encode("./?ciel=" + nom))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, code, vue, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, CANAL)
            .setSmallIcon(R.drawable.ic_stat_tempo)
            .setContentTitle(nom)
            .setContentText(x)
            .setStyle(new NotificationCompat.BigTextStyle().bigText(x))
            .setSubText("en cours")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setTimeoutAfter(appel ? 3 * 60000L : 60 * 60000L);
        try { nmc.notify(TAG, code, b.build()); } catch (SecurityException ignored) {}
    }
}
