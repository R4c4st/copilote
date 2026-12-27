package fr.rc4st.copilote;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.UiModeManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.database.Cursor;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Parcelable;
import android.service.notification.StatusBarNotification;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.app.Person;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Lot 71 · les veilles : monsieur dit ce qu'il attend (un mail, un message, un appel, un colis, autre chose) ;
 * le téléphone guette les notifications, même Nestor fermé, et prévient d'une façon à part :
 * son à part (au volume des alarmes, il passe le silencieux et « Ne pas déranger »), en grand sur l'écran verrouillé,
 * qui insiste puis revient tant qu'il n'a pas été vu, annoncé à voix haute en voiture (Android Auto).
 * Un appel attendu sonne même téléphone en silencieux. À l'échéance, s'il n'y a toujours rien : « je prépare une relance ? ».
 * Tout reste dans le téléphone (préférences de l'appli) ; la page reçoit la liste quand elle s'ouvre.
 */
final class Veilles {

    private Veilles() {}

    static final String CLE = "veilles";
    static final String CANAL = "nestor_veille_alerte";
    static final String CANAL_RELANCE = "nestor_veille_relance";
    static final String TAG = "veille";
    static final String A_ECHEANCE = "fr.rc4st.copilote.VEILLE_ECHEANCE";
    static final String A_RAPPEL = "fr.rc4st.copilote.VEILLE_RAPPEL";
    static final String A_VU = "fr.rc4st.copilote.VEILLE_VU";
    static final String A_PROLONGE = "fr.rc4st.copilote.VEILLE_PROLONGE";

    static final Set<String> MAIL = new HashSet<>(Arrays.asList(
        "com.google.android.gm", "com.microsoft.office.outlook", "com.samsung.android.email.provider", "com.yahoo.mobile.client.android.mail",
        "ch.protonmail.android", "com.fsck.k9", "com.android.email", "de.gmx.mobile.android.mail", "com.google.android.gm.lite",
        "com.readdle.spark", "com.easilydo.mail", "com.orange.mail.fr", "com.netease.mail", "com.microsoft.office.outlook.lite"
    ));
    static final Set<String> MESSAGERIES = new HashSet<>(Arrays.asList(
        "com.snapchat.android", "org.telegram.messenger", "org.thoughtcrime.securesms", "com.facebook.orca", "com.microsoft.teams",
        "com.google.android.apps.dynamite", "com.instagram.android", "com.discord", "com.viber.voip", "com.linkedin.android"
    ));
    private static final Pattern COLIS = Pattern.compile(
        "\\b(colis|livr|livraison|commande|expedi|relais|retrait|avis de passage|locker|consigne|acheminement|tracking|parcel|deliver|suivi)");

    private static JSONArray CACHE = null;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    // ------------------------------------------------------------------ la mémoire

    static synchronized JSONArray tout(Context c) {
        if (CACHE == null) {
            try { CACHE = new JSONArray(Conversations.prefs(c).getString(CLE, "[]")); } catch (Exception e) { CACHE = new JSONArray(); }
        }
        return CACHE;
    }

    private static synchronized void sauve(Context c) {
        if (CACHE != null) Conversations.prefs(c).edit().putString(CLE, CACHE.toString()).apply();
    }

    static synchronized JSONObject trouve(Context c, String id) {
        JSONArray a = tout(c);
        for (int i = 0; i < a.length(); i++) { JSONObject v = a.optJSONObject(i); if (v != null && id.equals(v.optString("id"))) return v; }
        return null;
    }

    /** y a-t-il au moins une veille en cours ? (chemin rapide pour chaque notification) */
    static synchronized boolean actives(Context c) {
        JSONArray a = tout(c);
        for (int i = 0; i < a.length(); i++) { JSONObject v = a.optJSONObject(i); if (v != null && "attente".equals(v.optString("etat"))) return true; }
        return false;
    }

    /** la liste pour la page ; les veilles trop anciennes passent « expirée » (30 jours sans échéance, 14 jours après l'échéance) */
    static synchronized JSONArray liste(Context c) {
        JSONArray a = tout(c);
        long now = System.currentTimeMillis();
        boolean change = false;
        for (int i = 0; i < a.length(); i++) {
            JSONObject v = a.optJSONObject(i);
            if (v == null || !"attente".equals(v.optString("etat"))) continue;
            long j = v.optLong("jusqu"), cr = v.optLong("cree");
            if ((j > 0 && now > j + 14 * 86400000L) || (j == 0 && now > cr + 30 * 86400000L)) {
                try { v.put("etat", "expire"); change = true; } catch (Exception ignored) {}
            }
        }
        if (change) { sauve(c); armer(c); }
        try { return new JSONArray(a.toString()); } catch (Exception e) { return new JSONArray(); }
    }

    private static JSONArray chaines(JSONArray in, int max) {
        JSONArray o = new JSONArray();
        if (in == null) return o;
        for (int i = 0; i < in.length() && o.length() < max; i++) {
            String x = in.optString(i, "").trim();
            if (!x.isEmpty()) o.put(x.length() > 80 ? x.substring(0, 80) : x);
        }
        return o;
    }

    static synchronized JSONObject ajoute(Context c, JSONObject in) {
        JSONObject v = new JSONObject();
        try {
            String id = in.optString("id", "").replaceAll("[^A-Za-z0-9_-]", "");
            if (id.isEmpty()) id = "v" + Long.toString(System.currentTimeMillis(), 36);
            String type = in.optString("type", "autre");
            if (!Arrays.asList("mail", "message", "appel", "colis", "autre").contains(type)) type = "autre";
            String quoi = in.optString("quoi", "").trim();
            v.put("id", id);
            v.put("quoi", quoi.length() > 120 ? quoi.substring(0, 120) : quoi);
            v.put("type", type);
            v.put("qui", chaines(in.optJSONArray("qui"), 4));
            v.put("mots", chaines(in.optJSONArray("mots"), 6));
            v.put("jusqu", Math.max(0, in.optLong("jusqu")));
            v.put("sp", "pro".equals(in.optString("sp")) ? "pro" : "perso");
            v.put("cree", System.currentTimeMillis());
            v.put("etat", "attente");
            JSONArray a = tout(c), b = new JSONArray();
            for (int i = 0; i < a.length(); i++) { JSONObject x = a.optJSONObject(i); if (x != null && !id.equals(x.optString("id"))) b.put(x); }
            b.put(v);
            while (b.length() > 40) b.remove(0);
            CACHE = b;
            sauve(c);
            armer(c);
        } catch (Exception ignored) {}
        return v;
    }

    static synchronized boolean etat(Context c, String id, String etat) {
        JSONObject v = trouve(c, id);
        if (v == null) return false;
        try {
            v.put("etat", etat);
            if ("attente".equals(etat)) {   // « pas ça, continuer » : on n'y revient plus pour la même notification
                JSONObject ar = v.optJSONObject("arrive");
                if (ar != null) {
                    JSONArray ig = v.optJSONArray("ign"); if (ig == null) { ig = new JSONArray(); v.put("ign", ig); }
                    ig.put(ar.optString("h"));
                    while (ig.length() > 10) ig.remove(0);
                }
                v.remove("arrive");
                v.remove("vu");
            }
        } catch (Exception ignored) {}
        sauve(c);
        armer(c);
        if (!"arrive".equals(etat)) retireNotif(c, id);
        return true;
    }

    static synchronized void vu(Context c, String id) {
        JSONObject v = trouve(c, id);
        if (v != null) { try { v.put("vu", System.currentTimeMillis()); } catch (Exception ignored) {} sauve(c); }
        retireNotif(c, id);
        arreteSonnerie(null);
    }

    static synchronized void prolonge(Context c, String id, long heures) {
        JSONObject v = trouve(c, id);
        if (v == null) return;
        try {
            long now = System.currentTimeMillis(), j = v.optLong("jusqu");
            v.put("jusqu", Math.max(now, j) + Math.max(1, heures) * 3600000L);
            if ("expire".equals(v.optString("etat"))) v.put("etat", "attente");
        } catch (Exception ignored) {}
        sauve(c);
        armer(c);
        try { NotificationManagerCompat.from(c).cancel(TAG + "r", id.hashCode()); } catch (Exception ignored) {}
    }

    // ------------------------------------------------------------------ guetter

    static String norm(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
        return n.replaceAll("[^a-z0-9]+", " ").trim();
    }

    private static String s(CharSequence c) { return c == null ? "" : c.toString().trim(); }

    private static boolean typeOk(String type, String pkg, String app, boolean appel) {
        switch (type) {
            case "mail": return MAIL.contains(pkg) || app.toLowerCase(Locale.ROOT).contains("mail");
            case "message": return TempoNotifListener.SMS.contains(pkg) || TempoNotifListener.WA.contains(pkg) || MESSAGERIES.contains(pkg);
            case "appel": return TempoNotifListener.DIALER.contains(pkg);
            default: return !appel;
        }
    }

    private static boolean quiOk(JSONArray qui, String hay, String chiffres) {
        if (qui == null || qui.length() == 0) return true;
        String h = " " + hay + " ";
        for (int i = 0; i < qui.length(); i++) {
            String q = qui.optString(i, "");
            String d = q.replaceAll("[^0-9]", "");
            if (d.length() >= 8) { if (chiffres.contains(d.substring(Math.max(0, d.length() - 9)))) return true; continue; }
            String base = q.contains("@") ? q.substring(0, q.indexOf('@')) : q;
            String[] t = norm(base).split(" ");
            boolean tous = false;
            for (String w : t) {
                if (w.length() < 3) continue;
                if (!h.contains(" " + w + " ")) { tous = false; break; }
                tous = true;
            }
            if (tous) return true;
        }
        return false;
    }

    private static boolean motsOk(JSONArray mots, String hay) {
        if (mots == null || mots.length() == 0) return true;
        String h = " " + hay + " ";
        for (int i = 0; i < mots.length(); i++) {
            String m = norm(mots.optString(i, ""));
            if (m.length() >= 2 && h.contains(" " + m)) return true;
        }
        return false;
    }

    /** chaque notification qui arrive (sauf celles de Nestor) passe ici, très vite s'il n'y a rien à guetter */
    static void examine(Context c, StatusBarNotification sbn) {
        if (!actives(c)) return;
        String pkg = sbn.getPackageName();
        Notification n = sbn.getNotification();
        if (pkg == null || n == null || n.extras == null) return;
        if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
        boolean dialer = TempoNotifListener.DIALER.contains(pkg);
        boolean enCours = (n.flags & Notification.FLAG_ONGOING_EVENT) != 0;
        boolean appel = dialer && (enCours || Notification.CATEGORY_CALL.equals(n.category));
        if (enCours && !appel) return;   // téléchargement, lecture, navigation…
        Bundle ex = n.extras;
        String titre = s(ex.getCharSequence(Notification.EXTRA_TITLE));
        String texte = s(ex.getCharSequence(Notification.EXTRA_BIG_TEXT));
        if (texte.isEmpty()) texte = s(ex.getCharSequence(Notification.EXTRA_TEXT));
        StringBuilder plus = new StringBuilder();
        plus.append(s(ex.getCharSequence(Notification.EXTRA_SUB_TEXT))).append(' ').append(s(ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)));
        CharSequence[] lignes = ex.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
        if (lignes != null) for (CharSequence l : lignes) plus.append(' ').append(s(l));
        Parcelable[] msgs = ex.getParcelableArray(Notification.EXTRA_MESSAGES);
        if (msgs != null) {
            for (int i = Math.max(0, msgs.length - 3); i < msgs.length; i++) {
                if (!(msgs[i] instanceof Bundle)) continue;
                Bundle b = (Bundle) msgs[i];
                String t = s(b.getCharSequence("text"));
                plus.append(' ').append(s(b.getCharSequence("sender"))).append(' ').append(t);
                if (i == msgs.length - 1 && !t.isEmpty()) texte = t;
            }
        }
        String app = TempoNotifListener.labelOf(c, pkg, ex);
        String brut = titre + " " + texte + " " + plus;
        String hay = norm(brut);
        if (hay.isEmpty()) return;
        String chiffres = brut.replaceAll("[^0-9]", "");
        String h = Integer.toHexString((pkg + "|" + titre + "|" + texte).hashCode());
        List<JSONObject> touches = new ArrayList<>();
        synchronized (Veilles.class) {
            JSONArray a = tout(c);
            long now = System.currentTimeMillis();
            for (int i = 0; i < a.length(); i++) {
                JSONObject v = a.optJSONObject(i);
                if (v == null || !"attente".equals(v.optString("etat"))) continue;
                String type = v.optString("type");
                if (!typeOk(type, pkg, app, appel)) continue;
                JSONArray qui = v.optJSONArray("qui"), mots = v.optJSONArray("mots");
                boolean vide = (qui == null || qui.length() == 0) && (mots == null || mots.length() == 0);
                if ("colis".equals(type)) { if (!COLIS.matcher(hay).find()) continue; }
                else if (vide) continue;   // trop large : on ne prévient pas pour n'importe quel mail
                if (!quiOk(qui, hay, chiffres) || !motsOk(mots, hay)) continue;
                JSONArray ig = v.optJSONArray("ign");
                boolean ignore = false;
                if (ig != null) for (int k = 0; k < ig.length(); k++) if (h.equals(ig.optString(k))) ignore = true;
                if (ignore) continue;
                try {
                    JSONObject ar = new JSONObject();
                    ar.put("t", now);
                    ar.put("app", app);
                    ar.put("pkg", pkg);
                    ar.put("titre", titre.length() > 140 ? titre.substring(0, 140) : titre);
                    ar.put("texte", texte.length() > 700 ? texte.substring(0, 700) : texte);
                    ar.put("cle", sbn.getKey());
                    ar.put("h", h);
                    if (appel) ar.put("appel", true);
                    v.put("arrive", ar);
                    v.put("etat", "arrive");
                    touches.add(v);
                } catch (Exception ignored) {}
            }
            if (!touches.isEmpty()) { sauve(c); armer(c); }
        }
        for (JSONObject v : touches) {
            try {
                if (appel && enCours) sonne(c, sbn.getKey());   // il sonne déjà à l'écran : on s'assure qu'on l'entend
                else alerte(c, v, false);
                if (enVoiture(c)) parler(c, phrase(v));
            } catch (Exception ignored) {}
        }
        if (!touches.isEmpty()) TempoNativePlugin.signal("veille");
    }

    /** une notification est partie : si c'était l'appel attendu, la sonnerie s'arrête */
    static void retire(Context c, StatusBarNotification sbn) {
        if (SONNE != null && sbn.getKey() != null && sbn.getKey().equals(SONNE_CLE)) arreteSonnerie(null);
    }

    static String phrase(JSONObject v) {
        JSONObject a = v.optJSONObject("arrive");
        String q = v.optString("quoi", "ce que tu attendais");
        String x = a == null ? "" : (a.optString("titre") + ". " + a.optString("texte")).trim();
        if (x.length() > 140) x = x.substring(0, 139) + "…";
        return "C'est arrivé : " + q + ". " + x;
    }

    // ------------------------------------------------------------------ prévenir

    private static void canaux(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm.getNotificationChannel(CANAL) == null) {
            NotificationChannel ch = new NotificationChannel(CANAL, "Veilles : c'est arrivé", NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("Ce que tu attends est arrivé : son à part, au volume des alarmes, même en silencieux");
            Uri son = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            ch.setSound(son, new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            ch.enableVibration(true);
            ch.setVibrationPattern(new long[] { 0, 500, 250, 500, 250, 900 });
            ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            ch.setShowBadge(true);
            nm.createNotificationChannel(ch);
        }
        if (nm.getNotificationChannel(CANAL_RELANCE) == null) {
            NotificationChannel ch = new NotificationChannel(CANAL_RELANCE, "Veilles : toujours rien", NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription("À l'échéance d'une veille, s'il n'y a toujours rien : une relance à préparer");
            nm.createNotificationChannel(ch);
        }
    }

    static boolean pleinEcranOk(Context c) {
        if (Build.VERSION.SDK_INT < 34) return true;
        try { return ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).canUseFullScreenIntent(); } catch (Exception e) { return false; }
    }

    private static PendingIntent diffusion(Context c, String action, String id, int code) {
        Intent i = new Intent(c, VeilleRecepteur.class).setAction(action).putExtra("id", id);
        return PendingIntent.getBroadcast(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static PendingIntent nestor(Context c, String id, boolean relance, int code) {
        Intent vue = new Intent(c, MainActivity.class).setAction(Intent.ACTION_VIEW)
            .setData(Uri.parse("copilote://veille?id=" + Uri.encode(id) + (relance ? "&relance=1" : ""))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(c, code, vue, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** « c'est arrivé » : insiste (le son se répète) une minute et demie, puis reste là en silence ; revient dans 10 et 30 minutes s'il n'est pas vu */
    static void alerte(Context c, JSONObject v, boolean rappel) {
        canaux(c);
        NotificationManagerCompat nmc = NotificationManagerCompat.from(c);
        if (!nmc.areNotificationsEnabled()) return;
        final String id = v.optString("id");
        JSONObject a = v.optJSONObject("arrive");
        String q = v.optString("quoi", "ce que tu attendais");
        String quoi = q.isEmpty() ? "" : Character.toUpperCase(q.charAt(0)) + q.substring(1);
        String ext = a == null ? "" : (a.optString("titre") + (a.optString("texte").isEmpty() ? "" : " · " + a.optString("texte"))).trim();
        if (ext.length() > 220) ext = ext.substring(0, 219) + "…";
        String corps = quoi + (ext.isEmpty() ? "" : "\n" + ext) + (a != null && !a.optString("app").isEmpty() ? "\n(" + a.optString("app") + ")" : "");
        int code = id.hashCode();
        PendingIntent voir = nestor(c, id, false, code);
        PendingIntent ok = diffusion(c, A_VU, id, code + 1);
        long now = System.currentTimeMillis();
        Person moi = new Person.Builder().setName("Toi").build();
        Person nest = new Person.Builder().setName("Nestor").setImportant(true).build();
        NotificationCompat.MessagingStyle ms = new NotificationCompat.MessagingStyle(moi)
            .setConversationTitle(rappel ? "Toujours là" : "C'est arrivé")
            .addMessage(corps, now, nest);
        NotificationCompat.Action lu = new NotificationCompat.Action.Builder(0, "Marquer comme lu", ok)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ).setShowsUserInterface(false).build();
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, CANAL)
            .setSmallIcon(R.drawable.ic_stat_tempo)
            .setContentTitle(rappel ? "Toujours là" : "C'est arrivé")
            .setContentText(quoi + (ext.isEmpty() ? "" : " · " + ext))
            .setStyle(ms)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(voir)
            .setDeleteIntent(ok)
            .addAction(0, "Voir", voir)
            .addAction(0, "C'est bon", ok)
            .addInvisibleAction(lu)
            .setAutoCancel(true)
            .setWhen(now)
            .setShowWhen(true);
        if (pleinEcranOk(c)) {
            Intent plein = new Intent(c, VeilleActivity.class).putExtra("id", id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
            b.setFullScreenIntent(PendingIntent.getActivity(c, code + 2, plein, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE), true);
        }
        Notification nn = b.build();
        if (!rappel) nn.flags |= Notification.FLAG_INSISTENT;
        try { nmc.notify(TAG, code, nn); } catch (SecurityException e) { return; }
        if (!rappel) {
            // au bout d'une minute et demie, le son s'arrête mais la notification reste
            MAIN.postDelayed(() -> {
                JSONObject w = trouve(c, id);
                if (w == null || w.has("vu") || !"arrive".equals(w.optString("etat"))) return;
                try { nmc.cancel(TAG, code); } catch (Exception ignored) {}
                b.setSilent(true).setFullScreenIntent(null, false);
                try { nmc.notify(TAG, code, b.build()); } catch (Exception ignored) {}
            }, 90000);
            // elle revient dans 10 puis 30 minutes s'il ne l'a pas vue
            programme(c, A_RAPPEL, id, now + 10 * 60000L, code + 3);
            programme(c, A_RAPPEL, id, now + 30 * 60000L, code + 4);
        }
    }

    static void rappel(Context c, String id) {
        JSONObject v = trouve(c, id);
        if (v == null || v.has("vu") || !"arrive".equals(v.optString("etat"))) return;
        alerte(c, v, true);
        if (enVoiture(c)) parler(c, phrase(v));
    }

    /** l'échéance est passée et rien n'est arrivé : « je prépare une relance ? » */
    static void echeance(Context c, String id) {
        JSONObject v = trouve(c, id);
        if (v == null || !"attente".equals(v.optString("etat"))) return;
        canaux(c);
        NotificationManagerCompat nmc = NotificationManagerCompat.from(c);
        if (!nmc.areNotificationsEnabled()) return;
        String q = v.optString("quoi", "ce que tu attendais");
        int code = id.hashCode();
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, CANAL_RELANCE)
            .setSmallIcon(R.drawable.ic_stat_tempo)
            .setContentTitle("Toujours rien")
            .setContentText(q + " · je prépare une relance ?")
            .setStyle(new NotificationCompat.BigTextStyle().bigText(q + "\nJe prépare une relance ?"))
            .setContentIntent(nestor(c, id, true, code + 5))
            .addAction(0, "Préparer la relance", nestor(c, id, true, code + 6))
            .addAction(0, "Encore un jour", diffusion(c, A_PROLONGE, id, code + 7))
            .setAutoCancel(true);
        try { nmc.notify(TAG + "r", code, b.build()); } catch (SecurityException ignored) {}
        if (enVoiture(c)) parler(c, "Toujours rien pour " + q + ". Veux-tu que je prépare une relance ?");
    }

    static void retireNotif(Context c, String id) {
        try {
            NotificationManagerCompat.from(c).cancel(TAG, id.hashCode());
            NotificationManagerCompat.from(c).cancel(TAG + "r", id.hashCode());
        } catch (Exception ignored) {}
        annuleProgramme(c, A_RAPPEL, id, id.hashCode() + 3);
        annuleProgramme(c, A_RAPPEL, id, id.hashCode() + 4);
    }

    /** une notification d'essai, pour entendre le son et voir l'écran verrouillé */
    static void essai(Context c) {
        try {
            JSONObject v = new JSONObject();
            v.put("id", "essai");
            v.put("quoi", "le mail que tu attendais (essai)");
            JSONObject a = new JSONObject();
            a.put("titre", "Exemple");
            a.put("texte", "Voici à quoi ressemble une veille arrivée.");
            a.put("app", "Nestor");
            v.put("arrive", a);
            alerte(c, v, true);
        } catch (Exception ignored) {}
    }

    // ------------------------------------------------------------------ les échéances (AlarmManager)

    private static void programme(Context c, String action, String id, long quand, int code) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            PendingIntent pi = diffusion(c, action, id, code);
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quand, pi);
            else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quand, pi);
        } catch (Exception ignored) {}
    }

    private static void annuleProgramme(Context c, String action, String id, int code) {
        try { ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(diffusion(c, action, id, code)); } catch (Exception ignored) {}
    }

    /** chaque veille en cours avec une échéance future a son réveil ; les autres n'en ont plus */
    static synchronized void armer(Context c) {
        JSONArray a = tout(c);
        long now = System.currentTimeMillis();
        for (int i = 0; i < a.length(); i++) {
            JSONObject v = a.optJSONObject(i);
            if (v == null) continue;
            String id = v.optString("id");
            long j = v.optLong("jusqu");
            if ("attente".equals(v.optString("etat")) && j > now) programme(c, A_ECHEANCE, id, j, id.hashCode() + 8);
            else annuleProgramme(c, A_ECHEANCE, id, id.hashCode() + 8);
        }
    }

    // ------------------------------------------------------------------ l'appel attendu sonne, même en silencieux

    private static Ringtone SONNE = null;
    private static String SONNE_CLE = null;

    static synchronized void sonne(Context c, String cle) {
        try {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            if (am != null && am.getRingerMode() == AudioManager.RINGER_MODE_NORMAL) return;   // il sonne déjà
            arreteSonnerie(null);
            Uri u = RingtoneManager.getActualDefaultRingtoneUri(c, RingtoneManager.TYPE_RINGTONE);
            if (u == null) u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            Ringtone r = RingtoneManager.getRingtone(c, u);
            if (r == null) return;
            r.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            if (Build.VERSION.SDK_INT >= 28) r.setLooping(true);
            r.play();
            SONNE = r;
            SONNE_CLE = cle;
            MAIN.postDelayed(() -> arreteSonnerie(r), 45000);
        } catch (Exception ignored) {}
    }

    static synchronized void arreteSonnerie(Ringtone seulement) {
        if (SONNE == null || (seulement != null && seulement != SONNE)) return;
        try { SONNE.stop(); } catch (Exception ignored) {}
        SONNE = null;
        SONNE_CLE = null;
    }

    // ------------------------------------------------------------------ en voiture : Nestor le dit à voix haute

    /** Android Auto branché (ou le téléphone en mode voiture) */
    static boolean enVoiture(Context c) {
        try { if (Presence.btVoiture(c)) return true; } catch (Throwable ignored) {}   // lot 81 : le Bluetooth de la voiture, même sans Android Auto
        try (Cursor q = c.getContentResolver().query(Uri.parse("content://androidx.car.app.connection"), new String[] { "CarConnectionState" }, null, null, null)) {
            if (q != null && q.moveToFirst() && q.getInt(0) > 0) return true;
        } catch (Exception ignored) {}
        try {
            UiModeManager um = (UiModeManager) c.getSystemService(Context.UI_MODE_SERVICE);
            return um != null && um.getCurrentModeType() == Configuration.UI_MODE_TYPE_CAR;
        } catch (Exception e) {
            return false;
        }
    }

    private static TextToSpeech VOIX = null;

    /** lot 1 (v221) : heures calmes « 21:00-07:00 », préparées par la page ; vide = coupées */
    static boolean calme(String plage) {
        try {
            if (plage == null || plage.length() != 11) return false;
            int a = Integer.parseInt(plage.substring(0, 2)) * 60 + Integer.parseInt(plage.substring(3, 5));
            int b = Integer.parseInt(plage.substring(6, 8)) * 60 + Integer.parseInt(plage.substring(9, 11));
            java.util.Calendar k = java.util.Calendar.getInstance();
            int m = k.get(java.util.Calendar.HOUR_OF_DAY) * 60 + k.get(java.util.Calendar.MINUTE);
            return a != b && (a < b ? m >= a && m < b : m >= a || m < b);
        } catch (Exception e) { return false; }
    }

    static void parler(Context c, final String texte) {
        MAIN.post(() -> {
            try {
                if (VOIX != null) { try { VOIX.shutdown(); } catch (Exception ignored) {} }
                final TextToSpeech[] t = new TextToSpeech[1];
                t[0] = new TextToSpeech(c.getApplicationContext(), st -> {
                    if (st != TextToSpeech.SUCCESS) return;
                    try {
                        t[0].setLanguage(Locale.FRANCE);
                        t[0].setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
                        t[0].setOnUtteranceProgressListener(new UtteranceProgressListener() {
                            @Override public void onStart(String u) {}
                            @Override public void onDone(String u) { MAIN.postDelayed(() -> { try { t[0].shutdown(); } catch (Exception ignored) {} if (VOIX == t[0]) VOIX = null; }, 500); }
                            @Override public void onError(String u) { onDone(u); }
                        });
                        t[0].speak(texte, TextToSpeech.QUEUE_FLUSH, null, "veille");
                    } catch (Exception ignored) {}
                });
                VOIX = t[0];
            } catch (Exception ignored) {}
        });
    }
}
