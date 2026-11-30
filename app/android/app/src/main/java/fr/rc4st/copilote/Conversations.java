package fr.rc4st.copilote;

import android.app.Activity;
import android.app.ActivityOptions;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Parcelable;
import android.service.notification.StatusBarNotification;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.app.Person;
import androidx.core.content.pm.ShortcutInfoCompat;
import androidx.core.content.pm.ShortcutManagerCompat;
import androidx.core.graphics.drawable.IconCompat;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Lot 56 · répondre par Nestor.
 * Les fils de conversation (WhatsApp, SMS) relevés dans les notifications, des deux côtés quand Android les donne,
 * le bouton « Répondre » de chaque notification (gardé en mémoire tant qu'elle est affichée), l'envoi d'une réponse
 * par ce bouton, et la bulle ronde de Nestor. Rien ne quitte le téléphone ici.
 */
final class Conversations {

    static final String CANAL = "nestor_bulles";
    static final String TAG = "nb";
    private static final int MAX_MSG = 30, MAX_CONV = 50;
    private static final long OUBLI = 60L * 86400000L;

    /** le bouton « Répondre » d'une notification encore affichée */
    static final class Act {
        Notification.Action reponse;
        PendingIntent ouvrir;
        String cle, pkg;
        long t;
    }

    static final Map<String, Act> ACTIONS = new ConcurrentHashMap<>();
    private static JSONObject FILS = null;

    private Conversations() {}

    // ------------------------------------------------------------------ réglages

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(TempoNativePlugin.PREFS, Context.MODE_PRIVATE);
    }

    static boolean repOn(Context c) { return prefs(c).getBoolean("rep", true); }
    static boolean bullesOn(Context c) { return prefs(c).getBoolean("bulles", true); }
    static boolean groupesOn(Context c) { return prefs(c).getBoolean("bullesGrp", false); }

    // ------------------------------------------------------------------ outils

    private static String s(CharSequence c) { return c == null ? "" : c.toString().trim(); }

    static String norm(String x) {
        String n = Normalizer.normalize(x == null ? "" : x, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return n.toLowerCase(Locale.FRENCH).replaceAll("[^a-z0-9]+", " ").trim();
    }

    /** « Julie (3 messages) », « Julie : » → « Julie » */
    static String nomPropre(String t) {
        String n = t == null ? "" : t.trim();
        n = n.replaceAll("\\s*\\(\\d+\\s+(?:nouveaux\\s+)?messages?\\)\\s*$", "");
        n = n.replaceAll("\\s*[:：]\\s*$", "");
        return n.trim();
    }

    static String idDe(String pkg, String nom) {
        return "c" + Integer.toHexString((pkg + "|" + norm(nom)).hashCode());
    }

    /** un numéro, un code court, un expéditeur automatique : pas de bulle */
    static boolean nomHumain(String nom) {
        String n = nom == null ? "" : nom.trim();
        if (n.isEmpty()) return false;
        if (n.matches("^[+\\d][\\d\\s.()\\-]{3,}$")) return false;
        if (n.matches("^[A-Z0-9 ._&-]{2,11}$")) return false;   // expéditeur automatique (AMELI, LAPOSTE, 38015…)
        return !n.startsWith("~");
    }

    // ------------------------------------------------------------------ le fichier des fils

    private static File fichier(Context c) { return new File(c.getFilesDir(), "fils.json"); }

    private static JSONObject fils(Context c) {
        if (FILS != null) return FILS;
        JSONObject o = new JSONObject();
        File f = fichier(c);
        if (f.exists()) {
            try (FileInputStream in = new FileInputStream(f)) {
                byte[] b = new byte[(int) f.length()];
                int lu = 0;
                while (lu < b.length) { int k = in.read(b, lu, b.length - lu); if (k < 0) break; lu += k; }
                o = new JSONObject(new String(b, 0, lu, StandardCharsets.UTF_8));
            } catch (Exception ignored) {}
        }
        FILS = o;
        return o;
    }

    private static void ecrire(Context c) {
        if (FILS == null) return;
        try {
            File f = fichier(c), tmp = new File(f.getAbsolutePath() + ".tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) { out.write(FILS.toString().getBytes(StandardCharsets.UTF_8)); }
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f); }
        } catch (Exception ignored) {}
    }

    private static void menage(JSONObject all) {
        long lim = System.currentTimeMillis() - OUBLI;
        List<String> ids = new ArrayList<>();
        for (Iterator<String> it = all.keys(); it.hasNext(); ) ids.add(it.next());
        for (String k : ids) { JSONObject cv = all.optJSONObject(k); if (cv == null || cv.optLong("maj", 0) < lim) all.remove(k); }
        while (all.length() > MAX_CONV) {
            String vieux = null; long t = Long.MAX_VALUE;
            for (Iterator<String> it = all.keys(); it.hasNext(); ) { String k = it.next(); JSONObject cv = all.optJSONObject(k); long m = cv == null ? 0 : cv.optLong("maj", 0); if (m < t) { t = m; vieux = k; } }
            if (vieux == null) break;
            all.remove(vieux);
        }
    }

    // ------------------------------------------------------------------ lecture d'une notification

    private static String nomPersonne(Object p) {
        if (p == null || Build.VERSION.SDK_INT < 28) return "";
        try { if (p instanceof android.app.Person) return s(((android.app.Person) p).getName()); } catch (Exception ignored) {}
        return "";
    }

    private static String clePersonne(Object p) {
        if (p == null || Build.VERSION.SDK_INT < 28) return "";
        try { if (p instanceof android.app.Person) { String k = ((android.app.Person) p).getKey(); return k == null ? "" : k; } } catch (Exception ignored) {}
        return "";
    }

    /** le bouton « Répondre » : une action avec saisie libre */
    static Notification.Action actionReponse(Notification n) {
        Notification.Action meilleure = null;
        List<Notification.Action> toutes = new ArrayList<>();
        if (n.actions != null) for (Notification.Action a : n.actions) toutes.add(a);
        try { toutes.addAll(new Notification.WearableExtender(n).getActions()); } catch (Exception ignored) {}
        for (Notification.Action a : toutes) {
            if (a == null || a.actionIntent == null) continue;
            RemoteInput[] ri = a.getRemoteInputs();
            if (ri == null) continue;
            boolean libre = false;
            for (RemoteInput r : ri) if (r != null && r.getAllowFreeFormInput()) libre = true;
            if (!libre) continue;
            if (Build.VERSION.SDK_INT >= 28 && a.getSemanticAction() == Notification.Action.SEMANTIC_ACTION_REPLY) return a;
            if (meilleure == null) meilleure = a;
        }
        return meilleure;
    }

    /**
     * Une notification WhatsApp ou SMS : ses messages rejoignent le fil, son bouton « Répondre » est gardé.
     * bulle = false au rebranchement de l'écoute (on relit l'existant sans faire surgir de bulles).
     */
    static synchronized void note(Context c, StatusBarNotification sbn, boolean bulle) {
        if (!repOn(c)) return;
        Notification n = sbn.getNotification();
        if (n == null || n.extras == null) return;
        if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0 || (n.flags & Notification.FLAG_ONGOING_EVENT) != 0) return;
        Bundle ex = n.extras;
        String pkg = sbn.getPackageName();
        String titre = nomPropre(s(ex.getCharSequence(Notification.EXTRA_TITLE)));
        CharSequence ct = ex.getCharSequence("android.conversationTitle");
        boolean g = ex.containsKey("android.isGroupConversation") ? ex.getBoolean("android.isGroupConversation", false) : ct != null;
        String nom = g && ct != null ? nomPropre(s(ct)) : titre;

        String moiNom = s(ex.getCharSequence("android.selfDisplayName")), moiCle = "";
        if (Build.VERSION.SDK_INT >= 28) {
            Object mp = ex.getParcelable("android.messagingUser");
            if (moiNom.isEmpty()) moiNom = nomPersonne(mp);
            moiCle = clePersonne(mp);
        }

        List<JSONObject> lus = new ArrayList<>();
        for (String k : new String[] { "android.messages.historic", "android.messages" }) {
            Parcelable[] arr = ex.getParcelableArray(k);
            if (arr == null) continue;
            for (Parcelable p : arr) {
                if (!(p instanceof Bundle)) continue;
                Bundle b = (Bundle) p;
                String x = s(b.getCharSequence("text"));
                if (x.isEmpty()) continue;
                long t = b.getLong("time", sbn.getPostTime());
                Object sp = Build.VERSION.SDK_INT >= 28 ? b.getParcelable("sender_person") : null;
                String de = nomPersonne(sp);
                if (de.isEmpty()) de = s(b.getCharSequence("sender"));
                String cle = clePersonne(sp);
                boolean moi = (de.isEmpty() && sp == null) || (!moiCle.isEmpty() && moiCle.equals(cle)) || (!moiNom.isEmpty() && moiNom.equals(de));
                try {
                    JSONObject m = new JSONObject();
                    m.put("t", t);
                    m.put("moi", moi);
                    if (!moi) m.put("de", de);
                    m.put("x", x.length() > 2000 ? x.substring(0, 2000) : x);
                    lus.add(m);
                } catch (Exception ignored) {}
            }
        }
        if (lus.isEmpty()) {
            String x = s(ex.getCharSequence(Notification.EXTRA_BIG_TEXT));
            if (x.isEmpty()) x = s(ex.getCharSequence(Notification.EXTRA_TEXT));
            if (x.isEmpty() || titre.isEmpty()) return;
            try {
                JSONObject m = new JSONObject();
                m.put("t", sbn.getPostTime());
                m.put("moi", false);
                m.put("de", titre);
                m.put("x", x.length() > 2000 ? x.substring(0, 2000) : x);
                lus.add(m);
            } catch (Exception ignored) {}
        }
        /* une notification qui ne contiendrait que « mes » messages : l'appli n'a pas nommé l'expéditeur.
           Sauf juste après une réponse envoyée par Nestor (c'est alors l'écho de la réponse), ce sont des messages reçus. */
        boolean unLui = false;
        for (JSONObject m : lus) if (!m.optBoolean("moi")) unLui = true;
        if (!unLui && !titre.isEmpty()) {
            JSONObject prec = fils(c).optJSONObject(idDe(pkg, nom.isEmpty() ? titre : nom));
            boolean echo = prec != null && System.currentTimeMillis() - prec.optLong("env", 0) < 90000L;
            if (!echo) for (JSONObject m : lus) {
                try { if (m.optBoolean("moi") && !m.has("de")) { m.put("moi", false); m.put("de", titre); } } catch (Exception ignored) {}
            }
        }
        if (nom.isEmpty()) for (JSONObject m : lus) if (!m.optBoolean("moi")) nom = m.optString("de", "");
        if (nom.isEmpty()) return;

        String id = idDe(pkg, nom);
        Notification.Action rep = actionReponse(n);
        if (rep != null) {
            Act a = new Act();
            a.reponse = rep;
            a.ouvrir = n.contentIntent;
            a.cle = sbn.getKey();
            a.pkg = pkg;
            a.t = System.currentTimeMillis();
            ACTIONS.put(id, a);
        }

        JSONObject all = fils(c);
        JSONObject cv = all.optJSONObject(id);
        int nouveaux = 0;
        long dernierLui = 0;
        try {
            if (cv == null) {
                cv = new JSONObject();
                cv.put("id", id);
                cv.put("m", new JSONArray());
                all.put(id, cv);
            }
            cv.put("nom", nom);
            cv.put("pkg", pkg);
            cv.put("app", TempoNotifListener.WA.contains(pkg) ? "WhatsApp" : "SMS");
            cv.put("g", g);
            JSONArray m = cv.optJSONArray("m");
            if (m == null) { m = new JSONArray(); cv.put("m", m); }
            java.util.HashSet<String> deja = new java.util.HashSet<>();
            for (int i = 0; i < m.length(); i++) { JSONObject o = m.optJSONObject(i); if (o != null) deja.add(o.optBoolean("moi") + "|" + o.optString("x")); }
            for (JSONObject o : lus) {
                String k = o.optBoolean("moi") + "|" + o.optString("x");
                if (deja.contains(k)) {
                    // déjà là : le même texte n'est recompté que s'il arrive bien plus tard (« ok » le lendemain)
                    boolean recent = false;
                    for (int i = m.length() - 1; i >= 0 && i >= m.length() - 8; i--) {
                        JSONObject p = m.optJSONObject(i);
                        if (p != null && (p.optBoolean("moi") + "|" + p.optString("x")).equals(k) && Math.abs(p.optLong("t") - o.optLong("t")) < 6 * 3600000L) recent = true;
                    }
                    if (recent || o.optLong("t") <= dernier(m)) continue;
                }
                m.put(o);
                deja.add(k);
                if (o.optBoolean("moi")) cv.put("moi", Math.max(cv.optLong("moi", 0), o.optLong("t")));
                else { nouveaux++; dernierLui = Math.max(dernierLui, o.optLong("t")); }
            }
            trier(m);
            while (m.length() > MAX_MSG) m.remove(0);
            cv.put("maj", Math.max(cv.optLong("maj", 0), dernier(m)));
            menage(all);
        } catch (Exception ignored) {}
        ecrire(c);
        if (bulle && nouveaux > 0 && rep != null && System.currentTimeMillis() - dernierLui < 10 * 60000L) {
            try { bulle(c, id, false); } catch (Exception ignored) {}
        }
    }

    private static long dernier(JSONArray m) {
        long t = 0;
        for (int i = 0; i < m.length(); i++) { JSONObject o = m.optJSONObject(i); if (o != null) t = Math.max(t, o.optLong("t")); }
        return t;
    }

    private static void trier(JSONArray m) throws Exception {
        List<JSONObject> l = new ArrayList<>();
        for (int i = 0; i < m.length(); i++) { JSONObject o = m.optJSONObject(i); if (o != null) l.add(o); }
        java.util.Collections.sort(l, (a, b) -> Long.compare(a.optLong("t"), b.optLong("t")));
        while (m.length() > 0) m.remove(0);
        for (JSONObject o : l) m.put(o);
    }

    /** au rebranchement de l'écoute : on relit les notifications encore affichées (boutons « Répondre » compris) */
    static void rafraichir(Context c) {
        TempoNotifListener l = TempoNotifListener.INSTANCE;
        if (l == null) return;
        try {
            StatusBarNotification[] a = l.getActiveNotifications();
            if (a == null) return;
            for (StatusBarNotification sbn : a) {
                String p = sbn.getPackageName();
                if (p != null && (TempoNotifListener.SMS.contains(p) || TempoNotifListener.WA.contains(p))) note(c, sbn, false);
            }
        } catch (Exception ignored) {}
    }

    /** la notification d'origine est-elle encore affichée ? (sans elle, Android ne garantit plus la réponse) */
    static boolean actif(String cle) {
        TempoNotifListener l = TempoNotifListener.INSTANCE;
        if (l == null || cle == null) return false;
        try {
            StatusBarNotification[] a = l.getActiveNotifications(new String[] { cle });
            return a != null && a.length > 0 && a[0] != null;
        } catch (Exception e) {
            return false;
        }
    }

    static boolean peut(String id) {
        Act a = ACTIONS.get(id);
        return a != null && actif(a.cle);
    }

    /** la notification d'origine est partie (lue dans WhatsApp…) : la bulle de Nestor s'en va aussi, sauf si on vient d'y répondre */
    static synchronized void retire(Context c, StatusBarNotification sbn) {
        String cle = sbn.getKey();
        for (Map.Entry<String, Act> e : ACTIONS.entrySet()) {
            if (!cle.equals(e.getValue().cle)) continue;
            String id = e.getKey();
            JSONObject cv = fils(c).optJSONObject(id);
            long env = cv == null ? 0 : cv.optLong("env", 0);
            if (System.currentTimeMillis() - env > 120000L && !id.equals(BulleActivity.VISIBLE)) {
                try { NotificationManagerCompat.from(c).cancel(TAG, id.hashCode()); } catch (Exception ignored) {}
            }
        }
    }

    // ------------------------------------------------------------------ ce que la page lit

    static synchronized JSONArray liste(Context c) {
        JSONArray r = new JSONArray();
        if (ACTIONS.isEmpty()) rafraichir(c);
        JSONObject all = fils(c);
        List<JSONObject> l = new ArrayList<>();
        for (Iterator<String> it = all.keys(); it.hasNext(); ) { JSONObject cv = all.optJSONObject(it.next()); if (cv != null) l.add(cv); }
        java.util.Collections.sort(l, (a, b) -> Long.compare(b.optLong("maj"), a.optLong("maj")));
        for (JSONObject cv : l) {
            try {
                JSONObject o = new JSONObject();
                String id = cv.optString("id");
                o.put("id", id);
                o.put("nom", cv.optString("nom"));
                o.put("app", cv.optString("app"));
                o.put("pkg", cv.optString("pkg"));
                o.put("g", cv.optBoolean("g"));
                o.put("maj", cv.optLong("maj"));
                o.put("env", cv.optLong("env"));
                o.put("moi", cv.optLong("moi"));
                o.put("peut", peut(id));
                JSONArray m = cv.optJSONArray("m");
                if (m != null && m.length() > 0) {
                    JSONObject d = m.optJSONObject(m.length() - 1), der = new JSONObject();
                    der.put("t", d.optLong("t"));
                    der.put("moi", d.optBoolean("moi"));
                    String x = d.optString("x");
                    der.put("x", x.length() > 160 ? x.substring(0, 160) : x);
                    o.put("der", der);
                }
                r.put(o);
            } catch (Exception ignored) {}
        }
        return r;
    }

    static synchronized JSONObject fil(Context c, String id) {
        if (!ACTIONS.containsKey(id)) rafraichir(c);
        JSONObject cv = fils(c).optJSONObject(id);
        JSONObject r = new JSONObject();
        try {
            if (cv == null) { r.put("id", id); r.put("nom", ""); r.put("m", new JSONArray()); r.put("peut", false); return r; }
            r = new JSONObject(cv.toString());
            r.put("peut", peut(id));
        } catch (Exception ignored) {}
        return r;
    }

    // ------------------------------------------------------------------ répondre

    /** envoie le texte par le bouton « Répondre » de la notification d'origine ; le fil garde la réponse */
    static synchronized JSONObject repondre(Context c, String id, String texte) {
        JSONObject r = new JSONObject();
        try {
            String tx = texte == null ? "" : texte.trim();
            if (tx.isEmpty()) { r.put("ok", false); r.put("err", "vide"); return r; }
            if (!ACTIONS.containsKey(id)) rafraichir(c);
            Act a = ACTIONS.get(id);
            if (a == null || !actif(a.cle)) { r.put("ok", false); r.put("err", "notif"); return r; }
            RemoteInput[] ris = a.reponse.getRemoteInputs();
            Intent i = new Intent();
            Bundle b = new Bundle();
            for (RemoteInput ri : ris) if (ri != null && ri.getAllowFreeFormInput()) b.putCharSequence(ri.getResultKey(), tx);
            RemoteInput.addResultsToIntent(ris, i, b);
            if (Build.VERSION.SDK_INT >= 28) RemoteInput.setResultsSource(i, RemoteInput.SOURCE_FREE_FORM_INPUT);
            a.reponse.actionIntent.send(c, 0, i);
            long now = System.currentTimeMillis();
            JSONObject cv = fils(c).optJSONObject(id);
            if (cv != null) {
                JSONArray m = cv.optJSONArray("m");
                if (m == null) { m = new JSONArray(); cv.put("m", m); }
                JSONObject o = new JSONObject();
                o.put("t", now);
                o.put("moi", true);
                o.put("x", tx);
                o.put("nestor", true);
                m.put(o);
                while (m.length() > MAX_MSG) m.remove(0);
                cv.put("env", now);
                cv.put("moi", now);
                cv.put("maj", now);
                ecrire(c);
            }
            try { bulle(c, id, true); } catch (Exception ignored) {}
            r.put("ok", true);
            r.put("t", now);
        } catch (PendingIntent.CanceledException e) {
            try { r.put("ok", false); r.put("err", "notif"); } catch (Exception ignored) {}
        } catch (Exception e) {
            try { r.put("ok", false); r.put("err", String.valueOf(e.getMessage())); } catch (Exception ignored) {}
        }
        return r;
    }

    /** « ouvrir » : la conversation dans WhatsApp / Messages, avec le texte déjà copié */
    static boolean ouvrir(Activity act, String id, String texte) {
        Context c = act.getApplicationContext();
        if (texte != null && !texte.trim().isEmpty()) {
            try {
                ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("Nestor", texte.trim()));
            } catch (Exception ignored) {}
        }
        Act a = ACTIONS.get(id);
        if (a != null && a.ouvrir != null && actif(a.cle)) {
            try {
                Bundle o = null;
                if (Build.VERSION.SDK_INT >= 34) o = ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle();
                a.ouvrir.send(act, 0, null, null, null, null, o);
                return true;
            } catch (Exception ignored) {}
        }
        JSONObject cv = fils(c).optJSONObject(id);
        String pkg = a != null ? a.pkg : cv != null ? cv.optString("pkg", "") : "";
        if (pkg.isEmpty()) return false;
        try {
            Intent i = act.getPackageManager().getLaunchIntentForPackage(pkg);
            if (i == null) return false;
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            act.startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ la bulle

    static boolean bullesPermises(Context c) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 31) return nm.getBubblePreference() == NotificationManager.BUBBLE_PREFERENCE_ALL;
            if (Build.VERSION.SDK_INT >= 30) return nm.areBubblesAllowed();
        } catch (Exception ignored) {}
        return false;
    }

    static int bullesPreference(Context c) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 31) return nm.getBubblePreference();
            if (Build.VERSION.SDK_INT >= 30) return nm.areBubblesAllowed() ? 1 : 0;
        } catch (Exception ignored) {}
        return -1;
    }

    private static void canal(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm.getNotificationChannel(CANAL) != null) return;
        NotificationChannel ch = new NotificationChannel(CANAL, "Bulles de messages", NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("La bulle ronde de Nestor pour répondre à un message (WhatsApp, SMS) sans ouvrir l'appli");
        ch.setSound(null, null);
        ch.enableVibration(false);
        ch.setShowBadge(false);
        if (Build.VERSION.SDK_INT >= 29) ch.setAllowBubbles(true);
        nm.createNotificationChannel(ch);
    }

    private static final int[][] TEINTES = {
        { 0xFFF2A7A0, 0xFFD9776F }, { 0xFF9FB6EE, 0xFF6D8FE0 }, { 0xFF8FD3C3, 0xFF4FAE98 },
        { 0xFFF0CB86, 0xFFD9A14A }, { 0xFFC2B2EC, 0xFF937CD6 }, { 0xFFA9C4CE, 0xFF6F95A3 }
    };

    /** l'avatar de la bulle : l'initiale sur un dégradé doux (le système l'arrondit) */
    static Bitmap avatar(String nom) {
        int n = 216;
        Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        int[] t = TEINTES[Math.abs(norm(nom).hashCode()) % TEINTES.length];
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, n, n, t[0], t[1], Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, n, n, p);
        String ini = norm(nom).isEmpty() ? "?" : nom.trim().substring(0, 1).toUpperCase(Locale.FRENCH);
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        tp.setColor(Color.WHITE);
        tp.setTextSize(n * 0.30f);
        tp.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        tp.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics fm = tp.getFontMetrics();
        cv.drawText(ini, n / 2f, n / 2f - (fm.ascent + fm.descent) / 2f, tp);
        return b;
    }

    /** la bulle ronde d'une conversation ; maj = mise à jour discrète après une réponse (pas de nouvelle bulle) */
    static void bulle(Context c, String id, boolean maj) {
        if (Build.VERSION.SDK_INT < 30) return;
        JSONObject cv = fils(c).optJSONObject(id);
        if (cv == null) return;
        NotificationManagerCompat nmc = NotificationManagerCompat.from(c);
        if (maj) {
            boolean la = false;
            try {
                NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
                for (StatusBarNotification x : nm.getActiveNotifications()) if (TAG.equals(x.getTag()) && x.getId() == id.hashCode()) la = true;
            } catch (Exception ignored) {}
            if (!la) return;
        } else {
            if (!bullesOn(c) || (cv.optBoolean("g") && !groupesOn(c))) return;
            if (!nomHumain(cv.optString("nom"))) return;
            if (!nmc.areNotificationsEnabled() || !bullesPermises(c)) return;
        }
        canal(c);
        String nom = cv.optString("nom");
        IconCompat ic = IconCompat.createWithAdaptiveBitmap(avatar(nom));
        Person lui = new Person.Builder().setName(nom).setKey(id).setIcon(ic).build();
        Person moi = new Person.Builder().setName("Moi").build();

        Intent vue = new Intent(c, MainActivity.class).setAction(Intent.ACTION_VIEW).setData(Uri.parse("copilote://reponse?c=" + id));
        ShortcutInfoCompat sc = new ShortcutInfoCompat.Builder(c, "nb_" + id)
            .setShortLabel(nom)
            .setLongLived(true)
            .setPerson(lui)
            .setIcon(ic)
            .setIntent(vue)
            .build();
        ShortcutManagerCompat.pushDynamicShortcut(c, sc);

        Intent bi = new Intent(c, BulleActivity.class).setAction(Intent.ACTION_VIEW).setData(Uri.parse("nestor://bulle/" + id)).putExtra("conv", id);
        PendingIntent bp = PendingIntent.getActivity(c, id.hashCode(), bi, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
        NotificationCompat.BubbleMetadata bm = new NotificationCompat.BubbleMetadata.Builder(bp, ic)
            .setDesiredHeight(640)
            .setAutoExpandBubble(false)
            .setSuppressNotification(true)
            .build();

        NotificationCompat.MessagingStyle st = new NotificationCompat.MessagingStyle(moi);
        if (cv.optBoolean("g")) { st.setConversationTitle(nom); st.setGroupConversation(true); }
        JSONArray m = cv.optJSONArray("m");
        String der = "";
        if (m != null) {
            for (int i = Math.max(0, m.length() - 6); i < m.length(); i++) {
                JSONObject o = m.optJSONObject(i);
                if (o == null) continue;
                der = o.optString("x");
                Person qui = null;
                if (!o.optBoolean("moi")) {
                    String de = o.optString("de", nom);
                    qui = de.isEmpty() || de.equals(nom) ? lui : new Person.Builder().setName(de).build();
                }
                st.addMessage(o.optString("x"), o.optLong("t"), qui);
            }
        }
        NotificationCompat.Builder nb = new NotificationCompat.Builder(c, CANAL)
            .setSmallIcon(R.drawable.ic_stat_tempo)
            .setContentTitle(nom)
            .setContentText(der)
            .setStyle(st)
            .setShortcutId("nb_" + id)
            .setBubbleMetadata(bm)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .addPerson(lui)
            .setContentIntent(bp)
            .setShowWhen(true)
            .setOnlyAlertOnce(maj)   // un nouveau message refait apparaître une bulle écartée ; une simple mise à jour, non
            .setAutoCancel(true);
        try { nmc.notify(TAG, id.hashCode(), nb.build()); } catch (SecurityException ignored) {}
    }
}
