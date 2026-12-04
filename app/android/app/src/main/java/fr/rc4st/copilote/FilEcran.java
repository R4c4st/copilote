package fr.rc4st.copilote;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Lot 78 · le fil sur l'écran verrouillé : une notification discrète qui dessine la journée
 * (Android 16 : segments pour les blocs, points pour les choses à faire, curseur pour maintenant ; avant : une simple barre).
 * La page prépare le dessin ; ici on avance le curseur tous les quarts d'heure, et on s'efface le soir venu.
 */
public class FilEcran {

    static final String CLE = "fil_ecran";
    static final String CANAL = "fil_jour";
    static final int ID = 7800;

    static void range(Context c, String json) {
        FilVecu.prefs(c).edit().putString(CLE, json == null ? "" : json).apply();
        montre(c);
        planifie(c);
    }

    private static int couleur(String s, int defaut) {
        try { return Color.parseColor(s); } catch (Exception e) { return defaut; }
    }

    static void montre(Context c) {
        NotificationManagerCompat nmc = NotificationManagerCompat.from(c);
        JSONObject o;
        try { o = new JSONObject(FilVecu.prefs(c).getString(CLE, "{}")); } catch (Exception e) { o = new JSONObject(); }
        long now = System.currentTimeMillis(), t0 = o.optLong("t0", 0), t1 = o.optLong("t1", 0);
        if (!o.optBoolean("on", false) || t0 <= 0 || t1 <= t0 || now > t1 || now < t0 - 3600000L) {
            try { nmc.cancel(ID); } catch (Exception ignored) {}
            return;
        }
        if (!nmc.areNotificationsEnabled()) return;
        int total = (int) ((t1 - t0) / 60000L), pos = (int) Math.max(0, Math.min(total, (now - t0) / 60000L));
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(CANAL) == null) {
                NotificationChannel ch = new NotificationChannel(CANAL, "Le fil du jour", NotificationManager.IMPORTANCE_LOW);
                ch.setDescription("La journée d'un coup d'œil, sur l'écran verrouillé");
                ch.setSound(null, null);
                ch.enableVibration(false);
                ch.setShowBadge(false);
                ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
                nm.createNotificationChannel(ch);
            }
        }
        Intent vue = new Intent(c, MainActivity.class).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, ID, vue, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String titre = o.optString("titre", "Le fil du jour"), texte = o.optString("texte", "");
        try {
            if (Build.VERSION.SDK_INT >= 36) {
                Notification.ProgressStyle st = new Notification.ProgressStyle().setStyledByProgress(true);
                JSONArray segs = o.optJSONArray("seg");
                int somme = 0;
                if (segs != null) for (int i = 0; i < segs.length(); i++) {
                    JSONObject s = segs.optJSONObject(i); if (s == null) continue;
                    int d = Math.max(1, s.optInt("d", 1)); somme += d;
                    st.addProgressSegment(new Notification.ProgressStyle.Segment(d).setColor(couleur(s.optString("c"), Color.GRAY)));
                }
                if (somme < total) st.addProgressSegment(new Notification.ProgressStyle.Segment(total - somme).setColor(Color.GRAY));
                JSONArray pts = o.optJSONArray("pts");
                if (pts != null) for (int i = 0; i < pts.length(); i++) {
                    JSONObject p = pts.optJSONObject(i); if (p == null) continue;
                    st.addProgressPoint(new Notification.ProgressStyle.Point(Math.max(0, Math.min(total, p.optInt("p", 0)))).setColor(couleur(p.optString("c"), Color.WHITE)));
                }
                st.setProgress(pos);
                Notification.Builder b = new Notification.Builder(c, CANAL)
                    .setSmallIcon(R.drawable.ic_stat_tempo)
                    .setContentTitle(titre)
                    .setContentText(texte)
                    .setStyle(st)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setShowWhen(false)
                    .setVisibility(Notification.VISIBILITY_PUBLIC)
                    .setContentIntent(pi);
                nmc.notify(ID, b.build());
            } else {
                NotificationCompat.Builder b = new NotificationCompat.Builder(c, CANAL)
                    .setSmallIcon(R.drawable.ic_stat_tempo)
                    .setContentTitle(titre)
                    .setContentText(texte)
                    .setProgress(total, pos, false)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setShowWhen(false)
                    .setSilent(true)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .setContentIntent(pi);
                nmc.notify(ID, b.build());
            }
        } catch (SecurityException ignored) {
        } catch (Exception ignored) {}
    }

    /** le curseur avance seul : un réveil discret tous les quarts d'heure, tant que le fil est affiché */
    static void planifie(Context c) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            Intent i = new Intent(c, FilRecepteur.class);
            PendingIntent p = PendingIntent.getBroadcast(c, ID, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            JSONObject o;
            try { o = new JSONObject(FilVecu.prefs(c).getString(CLE, "{}")); } catch (Exception e) { o = new JSONObject(); }
            if (am == null) return;
            if (!o.optBoolean("on", false)) { am.cancel(p); return; }
            am.setInexactRepeating(AlarmManager.RTC, System.currentTimeMillis() + AlarmManager.INTERVAL_FIFTEEN_MINUTES, AlarmManager.INTERVAL_FIFTEEN_MINUTES, p);
        } catch (Exception ignored) {}
    }

    public static class FilRecepteur extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent i) {
            try { montre(c); } catch (Exception ignored) {}
        }
    }
}
