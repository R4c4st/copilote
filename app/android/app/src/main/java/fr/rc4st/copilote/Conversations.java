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
import androidx.core.content.pm.ShortcutInfoCompat;
import androidx.core.content.pm.ShortcutManagerCompat;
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

    // lot 68 : Snapchat (seulement les prénoms choisis), la notification du Hub
    static final String SNAP = "com.snapchat.android";
    static boolean snapOn(Context c) { return prefs(c).getBoolean("snapOn", false); }
    static String snapNoms(Context c) { return prefs(c).getString("snapNoms", ""); }
    static boolean hubAlerte(Context c) { return prefs(c).getBoolean("hubAlerte", false); }

    /** les paquets dont Nestor tient les fils */
    static boolean suivi(Context c, String pkg) {
        if (pkg == null) return false;
        if (TempoNotifListener.SMS.contains(pkg) || TempoNotifListener.WA.contains(pkg)) return true;
        return SNAP.equals(pkg) && snapOn(c);
    }

    static String appDe(String pkg) {
        if (TempoNotifListener.WA.contains(pkg)) return "WhatsApp";
        if (SNAP.equals(pkg)) return "Snapchat";
        return "SMS";
    }

    /** un des prénoms choisis pour Snapchat (« Léo », « Léo 🦊 », « Martin_c54 » ; la liste vide n'en laisse passer aucun) */
    static boolean snapPermis(Context c, String nom) {
        String n = " " + norm(nom) + " ";
        for (String p : snapNoms(c).split("[,;\\n]")) {
            String q = norm(p);
            if (!q.isEmpty() && n.contains(" " + q + " ")) return true;
        }
        return false;
    }

    private static final java.util.regex.Pattern FRAPPE = java.util.regex.Pattern.compile(
        "(?i)(en train d.?[ée]crire|is typing|[ée]crit\\s*(\\.\\.\\.|…)$)");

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

    // ------------------------------------------------------------------ lot 75 : ce qu'il envoie, le ménage

    /**
     * Ce que monsieur vient d'envoyer dans WhatsApp, Messages ou Snapchat, vu par le service d'accessibilité :
     * le texte, ou qu'un vocal ou une photo est parti. Le fil de la conversation le sait (moi = maintenant).
     * Rend l'identifiant de la conversation, ou null.
     */
    static synchronized String envoiVu(Context c, String pkg, String nom, String type, String x, long t) {
        if (pkg == null || nom == null) return null;
        nom = nomPropre(nom);
        if (nom.isEmpty()) return null;
        JSONObject all = fils(c);
        String id = idDe(pkg, nom);
        JSONObject cv = all.optJSONObject(id);
        if (cv == null) {   // la même conversation sous un nom un peu différent (« Julie » / « Julie Martin »), dans la même appli
            String n = norm(nom);
            boolean sms = TempoNotifListener.SMS.contains(pkg);
            for (Iterator<String> it = all.keys(); it.hasNext(); ) {
                JSONObject o = all.optJSONObject(it.next());
                if (o == null) continue;
                String op = o.optString("pkg");
                if (!op.equals(pkg) && !(sms && TempoNotifListener.SMS.contains(op))) continue;
                String on = norm(o.optString("nom"));
                if (!on.isEmpty() && (on.equals(n) || on.startsWith(n + " ") || n.startsWith(on + " "))) { cv = o; break; }
            }
        }
        try {
            if (cv == null) {
                if (SNAP.equals(pkg) && !(snapOn(c) && snapPermis(c, nom))) return null;   // Snapchat : seulement les prénoms choisis
                if (!nomHumain(nom)) return null;
                cv = new JSONObject();
                cv.put("id", id);
                cv.put("nom", nom);
                cv.put("pkg", pkg);
                cv.put("app", appDe(pkg));
                cv.put("g", false);
                cv.put("m", new JSONArray());
                all.put(id, cv);
            }
            String tx = x == null ? "" : x.trim();
            String lib = "vocal".equals(type) ? "🎤 vocal envoyé" + (tx.isEmpty() ? "" : " (" + tx + ")")
                : "photo".equals(type) ? "📷 photo envoyée" : tx.isEmpty() ? "(réponse envoyée)" : tx;
            if (lib.length() > 2000) lib = lib.substring(0, 2000);
            JSONArray m = cv.optJSONArray("m");
            if (m == null) { m = new JSONArray(); cv.put("m", m); }
            for (int i = m.length() - 1; i >= 0 && i >= m.length() - 6; i--) {   // déjà là (la notification l'avait donné)
                JSONObject p = m.optJSONObject(i);
                if (p != null && p.optBoolean("moi") && p.optString("x").equals(lib) && Math.abs(p.optLong("t") - t) < 5 * 60000L) return cv.optString("id", id);
            }
            JSONObject o = new JSONObject();
            o.put("t", t);
            o.put("moi", true);
            o.put("x", lib);
            o.put("vu", type == null ? "autre" : type);
            m.put(o);
            trier(m);
            while (m.length() > MAX_MSG) m.remove(0);
            cv.put("moi", Math.max(cv.optLong("moi", 0), t));
            cv.put("maj", Math.max(cv.optLong("maj", 0), t));
            menage(all);
        } catch (Exception e) {
            return null;
        }
        ecrire(c);
        return cv.optString("id", id);
    }

    /** une seule fois : les bulles, leurs raccourcis, la notification et les canaux du Hub disparaissent */
    static void menage75(Context c) {
        SharedPreferences p = prefs(c);
        if (p.getBoolean("menage75", false)) return;
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                for (StatusBarNotification x : nm.getActiveNotifications()) if (TAG.equals(x.getTag()) || TAG_HUB.equals(x.getTag())) nm.cancel(x.getTag(), x.getId());
                if (Build.VERSION.SDK_INT >= 26) { nm.deleteNotificationChannel(CANAL); nm.deleteNotificationChannel(CANAL_HUB); }
            }
        } catch (Exception ignored) {}
        try {
            if (Build.VERSION.SDK_INT >= 25) {
                android.content.pm.ShortcutManager sm = c.getSystemService(android.content.pm.ShortcutManager.class);
                if (sm != null) {
                    List<android.content.pm.ShortcutInfo> l = Build.VERSION.SDK_INT >= 30
                        ? sm.getShortcuts(android.content.pm.ShortcutManager.FLAG_MATCH_DYNAMIC | android.content.pm.ShortcutManager.FLAG_MATCH_CACHED)
                        : sm.getDynamicShortcuts();
                    List<String> ids = new ArrayList<>();
                    for (android.content.pm.ShortcutInfo s : l) if (s.getId().startsWith("nb_")) ids.add(s.getId());
                    if (!ids.isEmpty()) {
                        sm.removeDynamicShortcuts(ids);
                        if (Build.VERSION.SDK_INT >= 30) sm.removeLongLivedShortcuts(ids);
                    }
                }
            }
        } catch (Exception ignored) {}
        p.edit().putBoolean("bulles", false).putBoolean("hubAlerte", false).putBoolean("menage75", true).apply();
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
        boolean snap = SNAP.equals(pkg);
        if (snap && !snapOn(c)) return;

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
                if (snap && FRAPPE.matcher(x).find()) continue;   // « est en train d'écrire… » n'est pas un message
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
            if (snap && FRAPPE.matcher(x).find()) return;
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
        if (snap) {   // lot 68 : seulement les prénoms choisis (le nom du fil ou l'expéditeur)
            boolean ok = snapPermis(c, nom);
            for (JSONObject m : lus) if (!ok && !m.optBoolean("moi")) ok = snapPermis(c, m.optString("de", ""));
            if (!ok) return;
        }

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
            cv.put("app", appDe(pkg));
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
                else { nouveaux++; dernierLui = Math.max(dernierLui, o.optLong("t")); cv.remove("vuN"); }   // lot 68 : un nouveau message efface « lu ailleurs »
            }
            trier(m);
            while (m.length() > MAX_MSG) m.remove(0);
            cv.put("maj", Math.max(cv.optLong("maj", 0), dernier(m)));
            menage(all);
        } catch (Exception ignored) {}
        ecrire(c);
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
                if (suivi(c, p)) note(c, sbn, false);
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
        boolean vu = false;
        for (Map.Entry<String, Act> e : ACTIONS.entrySet()) {
            if (!cle.equals(e.getValue().cle)) continue;
            String id = e.getKey();
            JSONObject cv = fils(c).optJSONObject(id);
            if (cv != null) { try { cv.put("vuN", System.currentTimeMillis()); vu = true; } catch (Exception ignored) {} }   // lot 68 : lue dans WhatsApp, Messages…
            long env = cv == null ? 0 : cv.optLong("env", 0);
            if (System.currentTimeMillis() - env > 120000L) {
                try { NotificationManagerCompat.from(c).cancel(TAG, id.hashCode()); } catch (Exception ignored) {}
            }
        }
        if (vu) ecrire(c);
    }

    // ------------------------------------------------------------------ ce que la page lit

    private static JSONObject resume(JSONObject cv, boolean peutRep) throws Exception {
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
        o.put("vu", cv.optLong("vuN"));
        o.put("auto", estAuto(cv));
        o.put("peut", peutRep);
        JSONArray m = cv.optJSONArray("m");
        if (m != null && m.length() > 0) {
            JSONObject d = m.optJSONObject(m.length() - 1), der = new JSONObject();
            der.put("t", d.optLong("t"));
            der.put("moi", d.optBoolean("moi"));
            String x = d.optString("x");
            der.put("x", x.length() > 160 ? x.substring(0, 160) : x);
            o.put("der", der);
        }
        return o;
    }

    /** un expéditeur automatique (AMELI, 38015…) : un texto sans personne derrière */
    static boolean estAuto(JSONObject cv) {
        if (!"SMS".equals(cv.optString("app"))) return false;
        String nom = cv.optString("nom"), num = cv.optString("num", "");
        return !nomHumain(nom) && Textos.auto(num.isEmpty() ? nom : num);
    }

    /** la conversation captée (notifications) rattachée à un fil de textos, ou null */
    private static String capteDe(Context c, long th) {
        JSONObject all = fils(c);
        for (Iterator<String> it = all.keys(); it.hasNext(); ) {
            JSONObject cv = all.optJSONObject(it.next());
            if (cv != null && "SMS".equals(cv.optString("app")) && cv.optLong("th", -1) == th) return cv.optString("id");
        }
        return null;
    }

    private static long thDe(String id) {
        try { return id != null && id.startsWith("s") ? Long.parseLong(id.substring(1)) : -1; } catch (Exception e) { return -1; }
    }

    /**
     * Lot 68 : les conversations captées (WhatsApp, Snapchat, SMS/RCS), et, si Nestor peut lire les textos, tout l'historique
     * des textos des 60 derniers jours. Une conversation SMS captée et son fil de textos ne font qu'une (identifiant « s » + fil).
     */
    static synchronized JSONArray liste(Context c) {
        JSONArray r = new JSONArray();
        if (ACTIONS.isEmpty()) rafraichir(c);
        JSONObject all = fils(c);
        List<JSONObject> l = new ArrayList<>();
        for (Iterator<String> it = all.keys(); it.hasNext(); ) { JSONObject cv = all.optJSONObject(it.next()); if (cv != null) l.add(cv); }
        List<JSONObject> out = new ArrayList<>();
        Map<String, JSONObject> parId = new java.util.HashMap<>();
        for (JSONObject cv : l) {
            try { JSONObject o = resume(cv, peut(cv.optString("id"))); out.add(o); parId.put(cv.optString("id"), o); } catch (Exception ignored) {}
        }
        if (Textos.lecture(c)) {
            boolean envoi = Textos.envoi(c), change = false;
            for (JSONObject f : Textos.fils(c)) {
                try {
                    long th = f.optLong("th");
                    String num = f.optString("num"), nomT = f.optString("nom");
                    JSONObject cv = null;
                    for (JSONObject x : l) {
                        if (!"SMS".equals(x.optString("app")) || x.optBoolean("g")) continue;
                        long xth = x.optLong("th", -1);
                        if (xth == th) { cv = x; break; }
                        if (xth < 0 && (norm(x.optString("nom")).equals(norm(nomT)) || Textos.memeNumero(x.optString("nom"), num))) { cv = x; break; }
                    }
                    if (cv != null && cv.optLong("th", -1) != th) { cv.put("th", th); cv.put("num", num); change = true; }
                    JSONObject o = cv != null ? parId.get(cv.optString("id")) : null;
                    boolean auto = f.optBoolean("auto");
                    if (o == null) {
                        o = new JSONObject();
                        o.put("nom", nomT);
                        o.put("app", "SMS");
                        o.put("pkg", "sms");
                        o.put("g", false);
                        o.put("env", 0L);
                        o.put("moi", 0L);
                        o.put("vu", 0L);
                        o.put("peut", false);
                        out.add(o);
                    }
                    o.put("id", "s" + th);
                    o.put("num", num);
                    o.put("auto", auto);
                    o.put("maj", Math.max(o.optLong("maj"), f.optLong("maj")));
                    o.put("moi", Math.max(o.optLong("moi"), f.optLong("moi")));
                    o.put("vu", Math.max(o.optLong("vu"), f.optLong("vu")));
                    o.put("nl", f.optInt("nl"));
                    o.put("peut", o.optBoolean("peut") || (envoi && !auto));
                    JSONObject dT = f.optJSONObject("der"), dN = o.optJSONObject("der");
                    if (dT != null && (dN == null || dT.optLong("t") > dN.optLong("t"))) o.put("der", dT);
                } catch (Exception ignored) {}
            }
            if (change) ecrire(c);
        }
        java.util.Collections.sort(out, (a, b) -> Long.compare(b.optLong("maj"), a.optLong("maj")));
        for (JSONObject o : out) r.put(o);
        return r;
    }

    /** les messages captés et ceux du fil de textos, sans doublon (même sens, même texte, à moins de 6 h) */
    private static JSONArray unir(JSONArray capte, JSONArray textos) {
        List<JSONObject> l = new ArrayList<>();
        if (capte != null) for (int i = 0; i < capte.length(); i++) { JSONObject o = capte.optJSONObject(i); if (o != null) l.add(o); }
        int n = l.size();
        if (textos != null) for (int i = 0; i < textos.length(); i++) {
            JSONObject o = textos.optJSONObject(i);
            if (o == null) continue;
            boolean double_ = false;
            for (int j = 0; j < n && !double_; j++) {
                JSONObject p = l.get(j);
                if (p.optBoolean("moi") == o.optBoolean("moi") && p.optString("x").trim().equals(o.optString("x").trim())
                    && Math.abs(p.optLong("t") - o.optLong("t")) < 6 * 3600000L) double_ = true;
            }
            if (!double_) l.add(o);
        }
        java.util.Collections.sort(l, (a, b) -> Long.compare(a.optLong("t"), b.optLong("t")));
        JSONArray m = new JSONArray();
        for (int i = Math.max(0, l.size() - Textos.MAX_MSG); i < l.size(); i++) m.put(l.get(i));
        return m;
    }

    static synchronized JSONObject fil(Context c, String id) {
        JSONObject r = new JSONObject();
        try {
            long th = thDe(id);
            if (th >= 0) {   // lot 68 : un fil de textos (et la conversation captée qui lui est rattachée)
                String capte = capteDe(c, th);
                if (capte != null && !ACTIONS.containsKey(capte)) rafraichir(c);
                JSONObject cv = capte != null ? fils(c).optJSONObject(capte) : null;
                String num = cv != null && !cv.optString("num").isEmpty() ? cv.optString("num") : Textos.adresse(c, th);
                r.put("id", id);
                r.put("nom", cv != null ? cv.optString("nom") : Textos.nom(c, num));
                r.put("app", "SMS");
                r.put("pkg", cv != null ? cv.optString("pkg") : "sms");
                r.put("g", false);
                r.put("num", num);
                r.put("env", cv != null ? cv.optLong("env") : 0L);
                r.put("moi", cv != null ? cv.optLong("moi") : 0L);
                r.put("maj", cv != null ? cv.optLong("maj") : 0L);
                r.put("m", unir(cv != null ? cv.optJSONArray("m") : null, Textos.messages(c, th)));
                r.put("peut", (capte != null && peut(capte)) || (Textos.envoi(c) && !Textos.auto(num)));
                return r;
            }
            if (!ACTIONS.containsKey(id)) rafraichir(c);
            JSONObject cv = fils(c).optJSONObject(id);
            if (cv == null) { r.put("id", id); r.put("nom", ""); r.put("m", new JSONArray()); r.put("peut", false); return r; }
            r = new JSONObject(cv.toString());
            boolean p = peut(id);
            long cth = cv.optLong("th", -1);
            if ("SMS".equals(cv.optString("app")) && cth >= 0 && Textos.lecture(c)) {
                r.put("m", unir(cv.optJSONArray("m"), Textos.messages(c, cth)));
                p = p || (Textos.envoi(c) && !Textos.auto(cv.optString("num")));
            }
            r.put("peut", p);
        } catch (Exception ignored) {}
        return r;
    }

    // ------------------------------------------------------------------ répondre

    /**
     * Lot 68 : par le bouton « Répondre » de la notification quand elle est encore là (WhatsApp, Snapchat, RCS…),
     * sinon, pour un texto, directement par le réseau du téléphone. Jamais un WhatsApp par texto.
     * L'envoi d'un texto attend l'accusé du réseau : il se fait hors du verrou, pour ne pas retenir les notifications.
     */
    static JSONObject repondre(Context c, String id, String texte) {
        String capte, num = "";
        long th;
        synchronized (Conversations.class) {
            th = thDe(id);
            capte = th >= 0 ? capteDe(c, th) : id;
            JSONObject cv = capte != null ? fils(c).optJSONObject(capte) : null;
            if (capte != null) {
                if (!ACTIONS.containsKey(capte)) rafraichir(c);
                if (peut(capte) || (cv != null && !"SMS".equals(cv.optString("app")))) return repondreNotif(c, capte, texte);
            }
            if (cv != null) {
                num = cv.optString("num", "");
                if (th < 0) th = cv.optLong("th", -1);
                if (num.isEmpty() && th < 0 && Textos.lecture(c)) {   // pas encore rattachée : on cherche son fil de textos
                    th = Textos.filDe(c, nomHumain(cv.optString("nom")) ? null : cv.optString("nom"), cv.optString("nom"));
                    if (th >= 0) { try { cv.put("th", th); cv.put("num", Textos.adresse(c, th)); ecrire(c); } catch (Exception ignored) {} }
                }
                if (num.isEmpty()) num = cv.optString("num", "");
            }
        }
        JSONObject r = new JSONObject();
        try {
            if (num.isEmpty() && th >= 0) num = Textos.adresse(c, th);
            if (num.isEmpty() || !Textos.envoi(c)) { r.put("ok", false); r.put("err", "notif"); return r; }
            r = Textos.envoyer(c, num, texte);
            if (r.optBoolean("ok")) {
                long now = System.currentTimeMillis();
                r.put("t", now);
                r.put("par", "sms");
                synchronized (Conversations.class) {
                    JSONObject cv = capte != null ? fils(c).optJSONObject(capte) : null;
                    if (cv != null) noteEnvoi(c, cv, texte.trim(), now);
                }
            }
        } catch (Exception e) {
            try { r.put("ok", false); r.put("err", String.valueOf(e.getMessage())); } catch (Exception ignored) {}
        }
        return r;
    }

    private static void noteEnvoi(Context c, JSONObject cv, String tx, long now) throws Exception {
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

    /** envoie le texte par le bouton « Répondre » de la notification d'origine ; le fil garde la réponse */
    static synchronized JSONObject repondreNotif(Context c, String id, String texte) {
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
            if (cv != null) noteEnvoi(c, cv, tx, now);
            r.put("ok", true);
            r.put("t", now);
        } catch (PendingIntent.CanceledException e) {
            try { r.put("ok", false); r.put("err", "notif"); } catch (Exception ignored) {}
        } catch (Exception e) {
            try { r.put("ok", false); r.put("err", String.valueOf(e.getMessage())); } catch (Exception ignored) {}
        }
        return r;
    }

    // ------------------------------------------------------------------ lot 68 : la notification du Hub

    static final String CANAL_HUB = "nestor_hub";
    static final String TAG_HUB = "hub";
    static final int ID_HUB = 6801;

    /** le Hub a été ouvert : tout ce qui est arrivé avant est vu, la notification s'en va */
    static void hubVu(Context c) {
        prefs(c).edit().putLong("hubVu", System.currentTimeMillis()).apply();
        try { NotificationManagerCompat.from(c).cancel(TAG_HUB, ID_HUB); } catch (Exception ignored) {}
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
        long th = thDe(id);   // lot 68 : un fil de textos → sa conversation captée, sinon Messages sur ce numéro
        if (th >= 0) {
            String capte = capteDe(c, th);
            if (capte != null && peut(capte)) id = capte;
            else {
                JSONObject cv = capte != null ? fils(c).optJSONObject(capte) : null;
                String num = cv != null && !cv.optString("num").isEmpty() ? cv.optString("num") : Textos.adresse(c, th);
                if (num.isEmpty()) return false;
                try {
                    Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(num)));
                    if (texte != null && !texte.trim().isEmpty()) i.putExtra("sms_body", texte.trim());
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    act.startActivity(i);
                    return true;
                } catch (Exception e) {
                    return false;
                }
            }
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
}
