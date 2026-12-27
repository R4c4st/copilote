package fr.rc4st.copilote;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import com.google.android.gms.location.GeofencingClient;
import com.google.android.gms.location.GeofencingRequest;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.tasks.Tasks;
import java.util.ArrayList;
import java.util.concurrent.TimeUnit;
import androidx.core.app.NotificationManagerCompat;
import com.google.android.gms.location.Geofence;
import com.google.android.gms.location.GeofenceStatusCodes;
import com.google.android.gms.location.GeofencingEvent;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Nestor — le téléphone entre dans une zone surveillée (arrêt de bus, relais colis, lieu habituel) :
 * on affiche la notification préparée par l'appli.
 * Seule exception, déléguée par lui : les zones « chauffage » autour de la maison (il s'éloigne → absent,
 * il rentre → planning) envoient l'ordre à sa fonction serveur, puis préviennent avec de quoi annuler.
 * Lot 81 : les zones de présence (maison, travail, client) passent à Presence ; « absent » n'est pas envoyé
 * tant que le téléphone est sur le Wi-Fi de la maison (le GPS qui saute) ; tout se fait dans un seul fil de travail.
 */
public class GeoReceiver extends BroadcastReceiver {

    static final String CHANNEL = "lieux";

    @Override
    public void onReceive(Context ctx, Intent intent) {
        final PendingResult pr = goAsync();
        final Context app = ctx.getApplicationContext();
        new Thread(() -> {
            try { traite(app, intent); } catch (Throwable ignored) {}
            if (pr != null) pr.finish();
        }).start();
    }

    private static void traite(Context ctx, Intent intent) {
        GeofencingEvent ev = GeofencingEvent.fromIntent(intent);
        if (ev == null) return;
        if (ev.hasError()) {
            // localisation coupée : Android a retiré les zones, l'appli les reposera toutes à sa prochaine ouverture
            if (ev.getErrorCode() == GeofenceStatusCodes.GEOFENCE_NOT_AVAILABLE) {
                SharedPreferences p = ctx.getSharedPreferences(TempoNativePlugin.PREFS, Context.MODE_PRIVATE);
                p.edit().remove("geo_sig").apply();
                journal(p, "-", "zones retirées (localisation coupée)");
            }
            return;
        }
        int tr = ev.getGeofenceTransition();
        if (tr != Geofence.GEOFENCE_TRANSITION_ENTER && tr != Geofence.GEOFENCE_TRANSITION_EXIT) return;
        List<Geofence> hits = ev.getTriggeringGeofences();
        if (hits == null || hits.isEmpty()) return;
        SharedPreferences p = ctx.getSharedPreferences(TempoNativePlugin.PREFS, Context.MODE_PRIVATE);
        JSONArray fences;
        try {
            fences = new JSONArray(p.getString("geo_fences", "[]"));
        } catch (Exception e) {
            return;
        }
        long now = System.currentTimeMillis();
        for (Geofence g : hits) {
            String id = g.getRequestId();
            JSONObject f = null;
            for (int i = 0; i < fences.length(); i++) {
                JSONObject o = fences.optJSONObject(i);
                if (o != null && id.equals(o.optString("id"))) { f = o; break; }
            }
            if (f == null) continue;
            if (f.optBoolean("exit", false) != (tr == Geofence.GEOFENCE_TRANSITION_EXIT)) continue;
            if (f.has("pres")) { try { Presence.zone(ctx, f.optJSONObject("pres"), tr == Geofence.GEOFENCE_TRANSITION_EXIT); } catch (Throwable ignored) {} }
            else if (!f.has("hook") && tr == Geofence.GEOFENCE_TRANSITION_ENTER) { try { Presence.vu(ctx, id); } catch (Throwable ignored) {} }
            if (f.has("hook")) { hook(ctx, p, id, f, ""); continue; }
            if (f.optString("body", "").isEmpty()) continue;
            long until = f.optLong("until", 0);
            if (until > 0 && until < now) continue;
            // pas deux fois la même alerte en 45 min (on passe souvent plusieurs fois devant)
            long last = p.getLong("geo_last_" + id, 0);
            if (now - last < 45 * 60 * 1000L) continue;
            String title = f.optString("title", "Nestor");
            String body = f.optString("body", "");
            long dep = f.optLong("dep", 0);
            if (dep > 0) {
                long min = Math.round((dep - now) / 60000.0);
                if (min < -1) continue;                       // le bus est déjà passé
                if (min > 40) continue;                       // lot 88 : un bus plus tardif (ou d'un autre jour) ne sonne pas encore
                body = body.replace("{min}", String.valueOf(Math.max(0, min)));
            }
            p.edit().putLong("geo_last_" + id, now).apply();
            show(ctx, id, title, body, f.optString("url", "./"));
        }
    }

    /** lot 81 : l'ordre d'une zone chauffage, sans passer par la zone (le Wi-Fi de la maison) */
    static void chauffeParId(Context ctx, String id, String pourquoi) {
        try {
            SharedPreferences p = ctx.getSharedPreferences(TempoNativePlugin.PREFS, Context.MODE_PRIVATE);
            JSONArray fences = new JSONArray(p.getString("geo_fences", "[]"));
            for (int i = 0; i < fences.length(); i++) {
                JSONObject o = fences.optJSONObject(i);
                if (o != null && id.equals(o.optString("id")) && o.has("hook")) { hook(ctx, p, id, o, pourquoi); return; }
            }
        } catch (Exception ignored) {}
    }

    /** zone chauffage : un seul ordre par changement (rien si le dernier ordre était déjà le même) ; appelé hors du fil principal */
    private static void hook(Context ctx, SharedPreferences p, String id, JSONObject f, String pourquoi) {
        JSONObject h = f.optJSONObject("hook");
        if (h == null) return;
        JSONObject body = h.optJSONObject("body");
        if (body == null) return;
        final String mode = body.optString("mode", "");
        long now = System.currentTimeMillis();
        if (mode.isEmpty()) return;
        if (mode.equals(p.getString("chauffe_etat", ""))) { if (pourquoi.isEmpty()) journal(p, id, "déjà " + mode); return; }
        if (now - p.getLong("chauffe_t", 0) < 3 * 60 * 1000L) { journal(p, id, "ignoré (moins de 3 min)"); return; }   // pas d'aller-retour en rafale
        // lot 81 : toujours sur le Wi-Fi de la maison = pas parti (le GPS saute parfois de plusieurs centaines de mètres)
        if ("away".equals(mode)) { try { if (Presence.actif(ctx) && Presence.wifiDe(ctx, "maison")) { journal(p, id, "pas parti (Wi-Fi de la maison)"); return; } } catch (Throwable ignored) {} }
        p.edit().putString("chauffe_etat", mode).putLong("chauffe_t", now).apply();
        final Context app = ctx.getApplicationContext();
        {
            boolean ok = false;
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(h.optString("url")).openConnection();
                c.setRequestMethod("POST");
                c.setConnectTimeout(7000);
                c.setReadTimeout(20000);   // le serveur peut mettre ~17 s (deux essais) : plus de fausse alerte
                c.setDoOutput(true);
                c.setRequestProperty("content-type", "application/json");
                c.setRequestProperty("Authorization", "Bearer " + h.optString("key"));
                c.setRequestProperty("apikey", h.optString("key"));
                try (OutputStream o = c.getOutputStream()) { o.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
                ok = c.getResponseCode() == 200;
            } catch (Exception ignored) {
                // pas de réseau : on le dira dans la notification
            } finally {
                if (c != null) c.disconnect();
            }
            journal(p, id, (ok ? "envoyé " : "échec ") + mode + (pourquoi.isEmpty() ? "" : " (" + pourquoi + ")"));
            if (ok) {
                // 17/12/2026 : au retour, chauffe temporaire si le planning est bas ; dite dans la notification seulement après confirmation de Netatmo
                String suite = "";
                JSONObject ap = f.optJSONObject("apres");
                if ("schedule".equals(mode) && ap != null && ap.optJSONObject("body") != null) suite = confort(ap);
                if (!Veilles.calme(f.optString("calme", ""))) show(app, id, f.optString("title", "Nestor"), f.optString("body", "") + (suite.isEmpty() ? "" : " " + suite), f.optString("url", "./"));
            }
            else {
                p.edit().remove("chauffe_etat").apply();   // on retentera au prochain passage
                show(app, id, "Chauffage : Netatmo n'a pas répondu", "away".equals(mode) ? "Tu t'es éloigné de la maison, mais le chauffage n'a pas pu passer en absent." : "Tu rentres, mais le chauffage n'a pas pu reprendre son planning.", "./");
            }
        }
    }

    /** chauffe temporaire : un second ordre à la fonction ; renvoie la phrase à ajouter (vide si rien à dire) */
    private static String confort(JSONObject ap) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(ap.optString("url")).openConnection();
            c.setRequestMethod("POST");
            c.setConnectTimeout(7000);
            c.setReadTimeout(25000);
            c.setDoOutput(true);
            c.setRequestProperty("content-type", "application/json");
            c.setRequestProperty("Authorization", "Bearer " + ap.optString("key"));
            c.setRequestProperty("apikey", ap.optString("key"));
            try (OutputStream o = c.getOutputStream()) { o.write(ap.getJSONObject("body").toString().getBytes(StandardCharsets.UTF_8)); }
            if (c.getResponseCode() != 200) return "La chauffe temporaire n'a pas pu démarrer.";
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[1024]; int n;
            try (java.io.InputStream in = c.getInputStream()) { while ((n = in.read(buf)) > 0) bo.write(buf, 0, n); }
            JSONObject r = new JSONObject(bo.toString("UTF-8"));
            String fin = r.optString("jusqua", "");
            if (!r.optBoolean("ok") || fin.isEmpty()) return "";
            java.text.SimpleDateFormat iso = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US);
            iso.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
            java.util.Date d = iso.parse(fin.substring(0, 19));
            java.util.Calendar cal = java.util.Calendar.getInstance(); cal.setTime(d);
            int m = cal.get(java.util.Calendar.MINUTE);
            return "Je chauffe à " + (int) r.optDouble("temp", 20) + " °C jusqu'à " + cal.get(java.util.Calendar.HOUR_OF_DAY) + " h" + (m > 0 ? String.format(java.util.Locale.FRANCE, " %02d", m) : "") + ".";
        } catch (Exception e) {
            return "La chauffe temporaire n'a pas pu démarrer.";
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** lot 81 : après un redémarrage du téléphone, Android a oublié les zones : on les repose telles que la page les a laissées
        (la page reposera tout elle-même à sa prochaine ouverture) */
    static void rearmer(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(TempoNativePlugin.PREFS, Context.MODE_PRIVATE);
        p.edit().remove("geo_sig").apply();
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;
        if (Build.VERSION.SDK_INT >= 29 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_BACKGROUND_LOCATION) != PackageManager.PERMISSION_GRANTED) return;
        try {
            JSONArray fences = new JSONArray(p.getString("geo_fences", "[]"));
            long now = System.currentTimeMillis();
            java.util.List<Geofence> entree = new ArrayList<>(), sortie = new ArrayList<>();
            for (int i = 0; i < fences.length() && entree.size() + sortie.size() < 90; i++) {
                JSONObject f = fences.optJSONObject(i);
                if (f == null || !f.has("lat") || !f.has("lon")) continue;
                long until = f.optLong("until", 0);
                if (until > 0 && until <= now) continue;
                boolean exit = f.optBoolean("exit", false);
                Geofence g = new Geofence.Builder()
                    .setRequestId(f.optString("id", "f" + i))
                    .setCircularRegion(f.optDouble("lat"), f.optDouble("lon"), (float) Math.max(100, Math.min(5000, f.optDouble("r", 200))))
                    .setExpirationDuration(until > 0 ? until - now : Geofence.NEVER_EXPIRE)
                    .setTransitionTypes(exit ? Geofence.GEOFENCE_TRANSITION_EXIT : Geofence.GEOFENCE_TRANSITION_ENTER)
                    .build();
                (exit ? sortie : entree).add(g);
            }
            Intent i = new Intent(ctx, GeoReceiver.class);
            PendingIntent pi = PendingIntent.getBroadcast(ctx, 7301, i, PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0));
            GeofencingClient gc = LocationServices.getGeofencingClient(ctx);
            if (!entree.isEmpty()) Tasks.await(gc.addGeofences(new GeofencingRequest.Builder().setInitialTrigger(0).addGeofences(entree).build(), pi), 15, TimeUnit.SECONDS);
            if (!sortie.isEmpty()) Tasks.await(gc.addGeofences(new GeofencingRequest.Builder().setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_EXIT).addGeofences(sortie).build(), pi), 15, TimeUnit.SECONDS);
            journal(p, "-", "zones reposées après redémarrage (" + (entree.size() + sortie.size()) + ")");
        } catch (SecurityException ignored) {
        } catch (Exception e) {
            journal(p, "-", "zones à reposer : ouvre l'appli");
        }
    }

    /** les 20 derniers passages, pour que l'appli puisse dire ce qui s'est passé */
    static void journal(SharedPreferences p, String id, String quoi) {
        try {
            JSONArray j = new JSONArray(p.getString("geo_journal", "[]"));
            j.put(new JSONObject().put("t", System.currentTimeMillis()).put("id", id).put("q", quoi));
            while (j.length() > 20) j.remove(0);
            p.edit().putString("geo_journal", j.toString()).apply();
        } catch (Exception ignored) {}
    }

    static void show(Context ctx, String id, String title, String body, String url) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null && nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Alertes de lieu", NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("Quand tu arrives à ton arrêt, à un relais colis ou à un lieu où tu as quelque chose à faire");
            nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(Intent.ACTION_VIEW, Uri.parse("copilote://ouvrir?u=" + Uri.encode(url)));
        open.setPackage(ctx.getPackageName());
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(ctx, id.hashCode(), open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder b = new NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_tempo)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pi);
        try {
            NotificationManagerCompat.from(ctx).notify(id.hashCode(), b.build());
        } catch (SecurityException e) {
            // notifications refusées : rien à faire
        }
    }
}
