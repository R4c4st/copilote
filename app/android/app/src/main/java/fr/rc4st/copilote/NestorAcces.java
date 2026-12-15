package fr.rc4st.copilote;

import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Lot 75 · le service d'accessibilité de Nestor : savoir que monsieur a répondu.
 * Android ne lui transmet que ce qui se passe dans WhatsApp, Messages (Samsung, Google) et Snapchat (res/xml/nestor_acces.xml).
 * Il ne lit pas l'écran en continu : il garde le texte en cours de frappe, le note quand monsieur touche « envoyer »,
 * et, au plus une fois par seconde quand la conversation change, regarde si le dernier message affiché est devenu le sien
 * (un vocal, une photo, un snap). Le relevé rejoint le fil de la conversation (Conversations) ; rien ne quitte le téléphone.
 */
public class NestorAcces extends AccessibilityService {

    static final String PREFS = "nestor_acces";
    private static final Map<String, String> APPS = new HashMap<>();
    static {
        APPS.put("com.whatsapp", "WhatsApp");
        APPS.put("com.whatsapp.w4b", "WhatsApp");
        APPS.put("com.samsung.android.messaging", "Messages");
        APPS.put("com.google.android.apps.messaging", "Messages");
        APPS.put("com.snapchat.android", "Snapchat");
    }
    private static final int MAX_NOEUDS = 900;
    private static final Pattern ENVOYER = Pattern.compile("(?i)^(envoyer|send)\\b.*");
    private static final Pattern VOCAL = Pattern.compile("(?i)(message vocal|messages vocaux|note vocale|vocal|voice message|voice note|audio)");
    private static final Pattern MEDIA = Pattern.compile("(?i)(photo|image|vid[ée]o|gif|autocollant|sticker|snap\\b|fichier|document|pi[èe]ce jointe)");
    private static final Pattern HEURE = Pattern.compile("^\\s*(\\d{1,2})[:h.](\\d{2})\\s*$");
    private static final Pattern ETAT = Pattern.compile("(?i)^(lu|distribu[ée]|envoy[ée]|en attente|read|delivered|sent|pending|vu|seen|opened|ouvert|modifi[ée]|edited)$");
    private static final Pattern PAS_TITRE = Pattern.compile("(?i)(en ligne|online|vu (aujourd|hier|à|le)|last seen|en train|typing|[ée]crit|enregistr|appuyez|touchez|tap |chiffr|encrypted|\\d{1,2}:\\d{2})");
    private static final Pattern MOI = Pattern.compile("(?i)^(moi|me|vous|you)$");
    private static final String[] IDS_TITRE = {
        "com.whatsapp:id/conversation_contact_name", "com.whatsapp.w4b:id/conversation_contact_name",
        "com.google.android.apps.messaging:id/conversation_title", "com.samsung.android.messaging:id/toolbar_title",
        "com.samsung.android.messaging:id/title"
    };

    private final Handler h = new Handler(Looper.getMainLooper());
    private String saisie = "", saisiePkg = "";
    private long saisieT = 0;
    private String conv = "", convPkg = "", sig = "";
    private boolean base = false, prevu = false;
    private long examenT = 0;
    private String examenPkg = "";
    private final Runnable examenR = () -> {
        prevu = false;
        try { examen(examenPkg); } catch (Throwable t) { diag("examen : " + t.getClass().getSimpleName()); }
    };

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    /** activé dans Réglages › Accessibilité ? */
    static boolean actif(Context c) {
        try {
            String on = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (on == null || on.isEmpty()) return false;
            ComponentName cn = new ComponentName(c, NestorAcces.class);
            String a = cn.flattenToString(), b = cn.flattenToShortString();
            for (String s : on.split(":")) if (s.equalsIgnoreCase(a) || s.equalsIgnoreCase(b)) return true;
        } catch (Exception ignored) {}
        return false;
    }

    /** audit : le mode diagnostic s'arrête seul au bout de 30 min */
    static boolean diagOn(Context c) {
        SharedPreferences p = prefs(c);
        if (!p.getBoolean("diag", false)) return false;
        if (System.currentTimeMillis() > p.getLong("diagFin", 0L)) { p.edit().putBoolean("diag", false).apply(); return false; }
        return true;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        prefs(this).edit().putLong("connecte", System.currentTimeMillis()).apply();
    }

    @Override
    public void onInterrupt() {}

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e == null || e.getPackageName() == null) return;
        String pkg = e.getPackageName().toString();
        if (!APPS.containsKey(pkg)) return;
        try {
            int ty = e.getEventType();
            if (ty == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) saisie(e, pkg);
            else if (ty == AccessibilityEvent.TYPE_VIEW_CLICKED) clic(e, pkg);
            else if (ty == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) plusTard(pkg, 400);
            else if (ty == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) plusTard(pkg, 1100);
        } catch (Throwable t) {
            diag("évènement : " + t.getClass().getSimpleName() + " " + t.getMessage());
        }
    }

    /** au plus un examen à la fois, et pas plus d'un par seconde */
    private void plusTard(String pkg, long ms) {
        examenPkg = pkg;
        if (prevu) return;
        prevu = true;
        long reste = 1000 - (System.currentTimeMillis() - examenT);
        h.postDelayed(examenR, Math.max(ms, reste));
    }

    // ------------------------------------------------------------------ ce qu'il tape, et « envoyer »

    private static String texte(AccessibilityEvent e) {
        StringBuilder b = new StringBuilder();
        for (CharSequence c : e.getText()) if (c != null) b.append(c);
        return b.toString().trim();
    }

    private void saisie(AccessibilityEvent e, String pkg) {
        if (e.isPassword()) return;
        CharSequence cls = e.getClassName();
        if (cls == null || !cls.toString().contains("EditText")) return;
        CharSequence avant = e.getBeforeText();
        // le champ se vide d'un coup : envoyé (certaines applis ne signalent pas le clic sur « envoyer »)
        if (avant != null && avant.toString().trim().length() >= 2 && e.getAddedCount() == 0 && e.getRemovedCount() >= avant.length()) {
            final String x = avant.toString().trim();
            if (pkg.equals(saisiePkg) && x.equals(saisie)) {
                saisie = "";
                h.postDelayed(() -> { try { envoye(pkg, "texte", x, "vidage"); } catch (Throwable ignored) {} }, 250);
            }
            return;
        }
        String t = texte(e);
        if (!t.isEmpty() && e.getAddedCount() + e.getRemovedCount() > 0) { saisie = t; saisiePkg = pkg; saisieT = System.currentTimeMillis(); }
    }

    private void clic(AccessibilityEvent e, String pkg) {
        AccessibilityNodeInfo n = e.getSource();
        String id = n != null && n.getViewIdResourceName() != null ? n.getViewIdResourceName() : "";
        String desc = n != null && n.getContentDescription() != null ? n.getContentDescription().toString().trim() : "";
        if (desc.isEmpty() && e.getContentDescription() != null) desc = e.getContentDescription().toString().trim();
        String txt = texte(e);
        if (diagOn(this)) diag("clic " + id + " « " + desc + " » " + court(txt, 40));
        boolean envoi = id.endsWith(":id/send") || id.contains("send_button") || id.contains("send_message") || id.contains("sendButton")
            || ENVOYER.matcher(desc).matches() || (txt.length() < 20 && ENVOYER.matcher(txt).matches());
        if (envoi && !saisie.isEmpty() && pkg.equals(saisiePkg) && System.currentTimeMillis() - saisieT < 120000L) {
            String x = saisie;
            saisie = "";
            try { envoye(pkg, "texte", x, "clic"); } catch (Exception ex) { diag("envoi : " + ex.getClass().getSimpleName()); }
        }
        plusTard(pkg, 900);   // un vocal, une photo : on regarde le dernier message un instant après
    }

    // ------------------------------------------------------------------ la conversation affichée

    private static void parcours(AccessibilityNodeInfo n, List<AccessibilityNodeInfo> out, int prof) {
        if (n == null || out.size() >= MAX_NOEUDS || prof > 45) return;
        out.add(n);
        int k = n.getChildCount();
        for (int i = 0; i < k && out.size() < MAX_NOEUDS; i++) parcours(n.getChild(i), out, prof + 1);
    }

    private static String classe(AccessibilityNodeInfo n) { return n.getClassName() == null ? "" : n.getClassName().toString(); }
    private static String txt(AccessibilityNodeInfo n) { return n.getText() == null ? "" : n.getText().toString().trim(); }
    private static String desc(AccessibilityNodeInfo n) { return n.getContentDescription() == null ? "" : n.getContentDescription().toString().trim(); }
    private static String vid(AccessibilityNodeInfo n) { return n.getViewIdResourceName() == null ? "" : n.getViewIdResourceName(); }
    private static String court(String s, int n) { return s == null ? "" : s.length() > n ? s.substring(0, n) + "…" : s; }

    private void examen(String pkg) {
        examenT = System.currentTimeMillis();
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null || root.getPackageName() == null || !pkg.equals(root.getPackageName().toString())) return;
        Rect ecran = new Rect();
        root.getBoundsInScreen(ecran);
        int W = Math.max(1, ecran.width()), H = Math.max(1, ecran.height());
        List<AccessibilityNodeInfo> tous = new ArrayList<>();
        parcours(root, tous, 0);
        boolean champ = false;
        for (AccessibilityNodeInfo n : tous) if (classe(n).contains("EditText")) { champ = true; break; }
        if (!champ) { conv = ""; base = false; return; }   // pas un écran de conversation
        String titre = titre(tous, ecran, W, H);
        if (titre.isEmpty()) return;
        if (!titre.equals(conv) || !pkg.equals(convPkg)) { conv = titre; convPkg = pkg; base = false; }
        Dernier d = dernier(pkg, tous, W, H);
        if (d == null) return;
        if (!base) {   // on entre dans la conversation : ce qui est déjà affiché ne compte pas
            sig = d.sig;
            base = true;
            if (diagOn(this)) diag("conversation « " + titre + " » " + d.info);
            return;
        }
        if (d.sig.equals(sig)) return;
        sig = d.sig;
        if (diagOn(this)) diag("dernier " + (d.moi == null ? "?" : d.moi ? "MOI" : "eux") + " " + d.type + (d.recent ? " récent" : " ancien") + " « " + court(d.x, 40) + " » " + d.info);
        if (Boolean.TRUE.equals(d.moi) && d.recent) {
            try { envoye(pkg, d.type, d.x, "dernier"); } catch (Exception ex) { diag("envoi : " + ex.getClass().getSimpleName()); }
        }
    }

    private String titre(List<AccessibilityNodeInfo> tous, Rect ecran, int W, int H) {
        for (AccessibilityNodeInfo n : tous) {
            String id = vid(n);
            if (id.isEmpty()) continue;
            for (String k : IDS_TITRE) if (k.equals(id)) { String t = txt(n); if (t.length() >= 1 && t.length() <= 80) return t; }
        }
        // sinon : le texte le plus haut de la barre de titre, à droite de la flèche retour
        String best = "";
        int haut = Integer.MAX_VALUE;
        Rect r = new Rect();
        for (AccessibilityNodeInfo n : tous) {
            String t = txt(n);
            if (t.length() < 2 || t.length() > 60 || PAS_TITRE.matcher(t).find() || classe(n).contains("EditText")) continue;
            n.getBoundsInScreen(r);
            if (r.top < ecran.top || r.bottom > ecran.top + H * 0.16 || r.left < ecran.left + W * 0.08) continue;
            if (r.top < haut) { haut = r.top; best = t; }
        }
        return best;
    }

    private static final class Dernier {
        Boolean moi;
        String type = "autre", x = "", sig = "", info = "";
        boolean recent;
    }

    /** une heure « 23:45 » proche de maintenant (± 3 min) */
    private static boolean heureRecente(String s) {
        Matcher m = HEURE.matcher(s);
        if (!m.matches()) return false;
        int hh = Integer.parseInt(m.group(1)), mm = Integer.parseInt(m.group(2));
        if (hh > 23 || mm > 59) return false;
        Calendar c = Calendar.getInstance();
        int maintenant = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE), la = hh * 60 + mm;
        int ecart = Math.abs(maintenant - la);
        return Math.min(ecart, 1440 - ecart) <= 3;
    }

    private Dernier dernier(String pkg, List<AccessibilityNodeInfo> tous, int W, int H) {
        // la liste des messages : le plus grand conteneur qui défile
        AccessibilityNodeInfo liste = null;
        int best = 0;
        Rect r = new Rect();
        for (AccessibilityNodeInfo n : tous) {
            if (!n.isScrollable() || n.getChildCount() <= best) continue;
            n.getBoundsInScreen(r);
            if (r.height() < H * 0.3) continue;
            liste = n;
            best = n.getChildCount();
        }
        if (liste == null) return null;
        AccessibilityNodeInfo der = null;
        int bas = -1, idx = -1;
        for (int i = 0; i < liste.getChildCount(); i++) {
            AccessibilityNodeInfo c = liste.getChild(i);
            if (c == null) continue;
            c.getBoundsInScreen(r);
            if (r.height() < 12) continue;
            if (r.bottom > bas) { bas = r.bottom; der = c; idx = i; }
        }
        if (der == null) return null;
        List<AccessibilityNodeInfo> sous = new ArrayList<>();
        parcours(der, sous, 0);
        StringBuilder descs = new StringBuilder();
        String texte = "", duree = "", heureMsg = "";
        boolean coche = false, lecteur = false, recent = false, heureVue = false;
        Rect bulle = null;
        for (AccessibilityNodeInfo n : sous) {
            String t = txt(n), d = desc(n), id = vid(n), cl = classe(n);
            if (cl.contains("SeekBar")) lecteur = true;
            if (id.endsWith("/status") || id.endsWith("/message_status") || ETAT.matcher(d).matches()) coche = true;
            if (!d.isEmpty()) descs.append(d).append(" | ");
            if (t.isEmpty()) continue;
            if (HEURE.matcher(t).matches()) { if (t.matches("\\d{2}[:h]\\d{2}")) heureMsg = t; heureVue = true; if (heureRecente(t)) recent = true; else if (duree.isEmpty()) duree = t; continue; }
            if (ETAT.matcher(t).matches()) { coche = true; continue; }
            if (t.length() > texte.length()) texte = t;
            n.getBoundsInScreen(r);
            if (bulle == null) bulle = new Rect(r); else bulle.union(r);
        }
        Dernier o = new Dernier();
        String tout = descs + " " + texte;
        if (lecteur || VOCAL.matcher(tout).find()) { o.type = "vocal"; o.x = duree; }
        else if (texte.length() < 2 && MEDIA.matcher(descs).find()) o.type = "photo";
        else if (!texte.isEmpty()) { o.type = "texte"; o.x = texte; }
        if ("com.snapchat.android".equals(pkg)) o.moi = snapMoi(liste, idx);
        else if (coche) o.moi = true;   // WhatsApp, Messages : les coches de lecture ne sont que sur ses messages
        else if (bulle != null) {
            if (bulle.left > W * 0.28 && bulle.right > W * 0.80) o.moi = true;   // ses bulles sont à droite
            else if (bulle.left < W * 0.16) o.moi = false;
        }
        // un message ancien qui remonte en faisant défiler ne compte pas : heure toute proche, ou liste tout en bas
        boolean basDeListe = !liste.getActionList().contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        o.recent = recent || (!heureVue && basDeListe) || (heureVue && basDeListe && "vocal".equals(o.type));
        // v151 : le compteur d'un vocal (écoute, enregistrement) change chaque seconde : seule l'heure du message le distingue
        o.sig = "vocal".equals(o.type) ? "vocal|" + heureMsg : o.type + "|" + court(texte, 120) + "|" + duree + "|" + court(descs.toString(), 80);
        o.info = "[" + (bulle == null ? "-" : bulle.left * 100 / W + "-" + bulle.right * 100 / W + "%") + (coche ? " coche" : "") + (lecteur ? " lecteur" : "") + (basDeListe ? " bas" : " défile") + "] " + court(descs.toString(), 80);
        return o;
    }

    /** Snapchat : les messages sont groupés sous le nom de l'expéditeur (« MOI » pour lui) */
    private static Boolean snapMoi(AccessibilityNodeInfo liste, int idx) {
        for (int i = idx; i >= 0 && i >= idx - 12; i--) {
            AccessibilityNodeInfo c = liste.getChild(i);
            if (c == null) continue;
            List<AccessibilityNodeInfo> sous = new ArrayList<>();
            parcours(c, sous, 0);
            for (AccessibilityNodeInfo n : sous) {
                String t = txt(n);
                if (t.isEmpty() || t.length() > 25 || HEURE.matcher(t).matches()) continue;
                if (MOI.matcher(t).matches()) return true;
                boolean lettres = t.matches(".*\\p{L}.*");
                if (lettres && t.equals(t.toUpperCase(Locale.FRENCH)) && t.length() >= 2) return false;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ le relevé

    private void envoye(String pkg, String type, String x, String via) throws Exception {
        long t = System.currentTimeMillis();
        String nom = pkg.equals(convPkg) ? conv : "";
        if (nom.isEmpty()) {   // pas encore de titre : on le cherche maintenant
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null) {
                Rect ecran = new Rect();
                root.getBoundsInScreen(ecran);
                List<AccessibilityNodeInfo> tous = new ArrayList<>();
                parcours(root, tous, 0);
                nom = titre(tous, ecran, Math.max(1, ecran.width()), Math.max(1, ecran.height()));
            }
        }
        if (nom.isEmpty()) { diag("envoi sans conversation (" + type + ")"); return; }
        x = x == null ? "" : x.trim();
        SharedPreferences p = prefs(this);
        JSONArray l;
        try { l = new JSONArray(p.getString("journal", "[]")); } catch (Exception e) { l = new JSONArray(); }
        for (int i = l.length() - 1; i >= 0 && i >= l.length() - 6; i--) {   // déjà noté (le clic, puis le dernier message)
            JSONObject o = l.optJSONObject(i);
            if (o == null || !nom.equals(o.optString("c")) || t - o.optLong("t") > 5 * 60000L) continue;
            if (o.optString("x").equals(court(x, 300)) && (o.optString("k").equals(type) || "texte".equals(type))) return;
            if ("vocal".equals(type) && type.equals(o.optString("k")) && t - o.optLong("t") < 20000L) return;
        }
        String id = null;
        try { id = Conversations.envoiVu(getApplicationContext(), pkg, nom, type, x, t); } catch (Exception ignored) {}
        JSONObject o = new JSONObject();
        o.put("t", t);
        o.put("app", APPS.get(pkg));
        o.put("c", nom);
        o.put("k", type);
        o.put("x", court(x, 300));
        o.put("via", via);
        if (id != null) o.put("id", id);
        l.put(o);
        while (l.length() > 120) l.remove(0);
        p.edit().putString("journal", l.toString()).putInt("n", p.getInt("n", 0) + 1).putLong("dernier", t).apply();
        TempoNativePlugin.signal("acces");
    }

    private void diag(String s) {
        try {
            if (!diagOn(this)) return;
            SharedPreferences p = prefs(this);
            JSONArray l;
            try { l = new JSONArray(p.getString("diagL", "[]")); } catch (Exception e) { l = new JSONArray(); }
            JSONObject o = new JSONObject();
            o.put("t", System.currentTimeMillis());
            o.put("s", court(s, 400));
            l.put(o);
            while (l.length() > 80) l.remove(0);
            p.edit().putString("diagL", l.toString()).apply();
        } catch (Exception ignored) {}
    }
}
