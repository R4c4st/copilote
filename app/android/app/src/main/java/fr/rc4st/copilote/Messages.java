package fr.rc4st.copilote;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import androidx.core.app.NotificationManagerCompat;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import org.json.JSONObject;

/**
 * Lot 69 · « Messages », l'appli à part : sa propre fenêtre, sa carte dans les applis récentes, le retour ramène au
 * téléphone. Même appli que Nestor (mêmes conversations, même mémoire locale https://localhost), mais une autre tâche :
 * l'icône Nestor ouvre toujours Nestor. La page (messages.html) parle au téléphone par window.NestorMessages ; la
 * conversation ouverte (bulle.html, dans la page) y trouve aussi window.NestorBulle pour la dictée.
 * Le nom de la classe reprend celui de l'ancienne deuxième icône (.Messages) : le raccourci de l'écran d'accueil reste bon.
 */
public class Messages extends Activity {

    private static final int DEMANDE_SMS = 6901;

    private WebView wv;
    private SpeechRecognizer sr;
    private long niveauT = 0;
    private int smsRappel = 0;
    private Object retourCb = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        wv = new WebView(this);
        wv.setBackgroundColor(Color.TRANSPARENT);
        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        Pont p = new Pont();
        wv.addJavascriptInterface(p, "NestorMessages");
        wv.addJavascriptInterface(p, "NestorBulle");
        wv.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (u != null && "localhost".equals(u.getHost())) return local(u.getPath());
                return null;
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (u != null && "localhost".equals(u.getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) {}
                return true;
            }
        });
        // la fenêtre se cale entre les barres du système et au-dessus du clavier ; le fond reprend le ciel de la page
        final android.widget.FrameLayout boite = new android.widget.FrameLayout(this);
        boite.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { 0xFF010309, 0xFF08102A }));
        boite.addView(wv, new android.widget.FrameLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT));
        boite.setOnApplyWindowInsetsListener((v, ins) -> {
            int l, t, r, b;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets i = ins.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.ime() | android.view.WindowInsets.Type.displayCutout());
                l = i.left; t = i.top; r = i.right; b = i.bottom;
            } else {
                l = ins.getSystemWindowInsetLeft(); t = ins.getSystemWindowInsetTop(); r = ins.getSystemWindowInsetRight(); b = ins.getSystemWindowInsetBottom();
            }
            v.setPadding(l, t, r, b);
            return Build.VERSION.SDK_INT >= 30 ? android.view.WindowInsets.CONSUMED : ins.consumeSystemWindowInsets();
        });
        setContentView(boite);
        boite.requestApplyInsets();
        // le retour : la page ferme d'abord un panneau ou la conversation ; sinon Messages passe derrière (comme une appli)
        if (Build.VERSION.SDK_INT >= 33) {
            android.window.OnBackInvokedCallback cb = this::retour;
            retourCb = cb;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb);
        }
        Intent i0 = getIntent();
        charger(revue(i0), i0 == null ? null : i0.getStringExtra("conv"), i0 == null ? null : i0.getStringExtra("texte"));
    }

    private static boolean revue(Intent i) {
        if (i == null) return false;
        if (i.getBooleanExtra("rep", false)) return true;
        Uri d = i.getData();
        return d != null && "1".equals(d.getQueryParameter("rep"));
    }

    private void charger(boolean rep, String conv, String texte) {
        wv.loadUrl("https://localhost/messages.html?v=" + System.currentTimeMillis() + (rep ? "&rep=1" : "")
            + (conv != null && !conv.isEmpty() ? "&c=" + Uri.encode(conv) : "") + (texte != null && !texte.isEmpty() ? "&t=" + Uri.encode(texte) : ""));
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String conv = intent.getStringExtra("conv"), texte = intent.getStringExtra("texte");
        if (conv != null && !conv.isEmpty()) {   // lot 71 : une relance prête, dans la conversation
            js("window.msgOuvre&&msgOuvre(" + org.json.JSONObject.quote(conv) + "," + org.json.JSONObject.quote(texte == null ? "" : texte) + ")");
        } else if (revue(intent)) js("window.msgRevue&&msgRevue()");
        else js("window.msgMaj&&msgMaj()");
    }

    @Override
    protected void onResume() {
        super.onResume();
        js("window.msgMaj&&msgMaj()");
    }

    @Override
    protected void onPause() {
        super.onPause();
        arreterDictee(true);
    }

    @Override
    protected void onDestroy() {
        arreterDictee(true);
        if (Build.VERSION.SDK_INT >= 33 && retourCb != null) {
            try { getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback((android.window.OnBackInvokedCallback) retourCb); } catch (Exception ignored) {}
        }
        if (wv != null) {
            try { wv.removeJavascriptInterface("NestorMessages"); wv.removeJavascriptInterface("NestorBulle"); wv.destroy(); } catch (Exception ignored) {}
            wv = null;
        }
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        retour();
    }

    private void retour() {
        if (wv == null) { moveTaskToBack(true); return; }
        wv.evaluateJavascript("(window.msgRetour&&msgRetour())?1:0", v -> {
            if (!"1".equals(v)) { try { moveTaskToBack(true); } catch (Exception ignored) {} }
        });
    }

    // ------------------------------------------------------------------ les fichiers de la page (version mise à jour, sinon embarquée)

    private WebResourceResponse local(String path) {
        String p = path == null || path.equals("/") ? "/messages.html" : path;
        if (p.contains("..")) return vide(404);
        String mime = p.endsWith(".html") ? "text/html" : p.endsWith(".js") ? "application/javascript" : p.endsWith(".css") ? "text/css"
            : p.endsWith(".json") ? "application/json" : p.endsWith(".png") ? "image/png" : p.endsWith(".svg") ? "image/svg+xml" : "application/octet-stream";
        InputStream in = null;
        try {
            String base = getSharedPreferences(com.getcapacitor.plugin.WebView.WEBVIEW_PREFS_NAME, Activity.MODE_PRIVATE)
                .getString(com.getcapacitor.plugin.WebView.CAP_SERVER_PATH, "");
            if (base != null && !base.isEmpty()) {
                File f = new File(base, p.substring(1));
                if (f.exists() && f.isFile()) in = new FileInputStream(f);
            }
        } catch (Exception ignored) {}
        if (in == null) {
            try { in = getAssets().open("public" + p); } catch (Exception e) { return vide(404); }
        }
        HashMap<String, String> h = new HashMap<>();
        h.put("Cache-Control", "no-cache");
        return new WebResourceResponse(mime, "utf-8", 200, "OK", h, in);
    }

    private static WebResourceResponse vide(int code) {
        return new WebResourceResponse("text/plain", "utf-8", code, "Not Found", new HashMap<>(), new ByteArrayInputStream(new byte[0]));
    }

    private void js(final String code) {
        runOnUiThread(() -> {
            try { if (wv != null) wv.evaluateJavascript(code, null); } catch (Exception ignored) {}
        });
    }

    private void rappel(int k, String json) {
        js("window.msgCb&&msgCb(" + k + "," + (json == null ? "null" : json) + ")");
    }

    // ------------------------------------------------------------------ la permission des textos

    private JSONObject smsEtat() {
        JSONObject r = new JSONObject();
        try {
            r.put("lecture", Textos.lecture(this));
            r.put("envoi", Textos.envoi(this));
            r.put("telephonie", Textos.telephonie(this));
        } catch (Exception ignored) {}
        return r;
    }

    private void demanderSms(int k) {
        if (Textos.lecture(this) && Textos.envoi(this)) { rappel(k, smsEtat().toString()); return; }
        smsRappel = k;
        requestPermissions(new String[] { Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS }, DEMANDE_SMS);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code != DEMANDE_SMS) return;
        int k = smsRappel;
        smsRappel = 0;
        if (k > 0) rappel(k, smsEtat().toString());
    }

    private JSONObject reglages() {
        JSONObject r = new JSONObject();
        try {
            r.put("snapOn", Conversations.snapOn(this));
            r.put("snapNoms", Conversations.snapNoms(this));
            r.put("hubAlerte", Conversations.hubAlerte(this));
            r.put("notifs", NotificationManagerCompat.from(this).areNotificationsEnabled());
            r.put("notifAccess", NotificationManagerCompat.getEnabledListenerPackages(this).contains(getPackageName()));
            r.put("sms", smsEtat());
        } catch (Exception ignored) {}
        return r;
    }

    // ------------------------------------------------------------------ la dictée (reconnaissance d'Android, gratuite)

    private void evenement(String type, String texte, float rms) {
        try {
            JSONObject o = new JSONObject();
            o.put("type", type);
            if (texte != null) o.put("text", texte);
            if (rms != 0) o.put("rms", rms);
            js("window.bulleDictee&&bulleDictee(" + o + ")");
        } catch (Exception ignored) {}
    }

    private void demarrerDictee() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { evenement("error", "micro", 0); evenement("end", null, 0); return; }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { evenement("error", "indisponible", 0); evenement("end", null, 0); return; }
        arreterDictee(true);
        sr = SpeechRecognizer.createSpeechRecognizer(this);
        sr.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle b) { evenement("pret", null, 0); }
            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float rms) {
                long t = System.currentTimeMillis();
                if (t - niveauT < 70) return;
                niveauT = t;
                evenement("niveau", null, rms == 0 ? 0.01f : rms);
            }
            @Override public void onBufferReceived(byte[] buf) {}
            @Override public void onEndOfSpeech() {}
            @Override public void onError(int error) {
                if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) evenement("error", String.valueOf(error), 0);
                evenement("end", null, 0);
            }
            @Override public void onResults(Bundle b) {
                ArrayList<String> l = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (l != null && !l.isEmpty()) evenement("final", l.get(0), 0);
                evenement("end", null, 0);
            }
            @Override public void onPartialResults(Bundle b) {
                ArrayList<String> l = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (l != null && !l.isEmpty()) evenement("partial", l.get(0), 0);
            }
            @Override public void onEvent(int t, Bundle b) {}
        });
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR");
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName());
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L);
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L);
        if (Build.VERSION.SDK_INT >= 33) i.putExtra(RecognizerIntent.EXTRA_ENABLE_FORMATTING, RecognizerIntent.FORMATTING_OPTIMIZE_QUALITY);
        try { sr.startListening(i); } catch (Exception e) { evenement("error", "demarrage", 0); evenement("end", null, 0); }
    }

    private void arreterDictee(boolean annuler) {
        if (sr == null) return;
        try {
            if (annuler) { sr.cancel(); sr.destroy(); sr = null; }
            else sr.stopListening();
        } catch (Exception ignored) {}
    }

    // ------------------------------------------------------------------ ce que la page peut demander

    public final class Pont {
        @JavascriptInterface
        public String liste() {
            return Conversations.liste(getApplicationContext()).toString();
        }

        @JavascriptInterface
        public String fil(String id) {
            return Conversations.fil(getApplicationContext(), id).toString();
        }

        /** pour la conversation ouverte en dehors d'une page qui sait attendre (même signature que la bulle) */
        @JavascriptInterface
        public String envoyer(String id, String texte) {
            return Conversations.repondre(getApplicationContext(), id, texte).toString();
        }

        /** l'envoi sans figer la page : la réponse revient par msgCb(k, résultat) */
        @JavascriptInterface
        public void envoyerAsync(final String id, final String texte, final int k) {
            new Thread(() -> {
                String r;
                try { r = Conversations.repondre(getApplicationContext(), id, texte).toString(); }
                catch (Exception e) { r = "{\"ok\":false,\"err\":\"envoi\"}"; }
                rappel(k, r);
            }, "messages-envoi").start();
        }

        @JavascriptInterface
        public void ouvrir(final String id, final String texte) {
            runOnUiThread(() -> Conversations.ouvrir(Messages.this, id, texte));
        }

        @JavascriptInterface
        public void dicter() { runOnUiThread(Messages.this::demarrerDictee); }

        @JavascriptInterface
        public void dicterFin() { runOnUiThread(() -> arreterDictee(false)); }

        @JavascriptInterface
        public void dicterAnnuler() { runOnUiThread(() -> arreterDictee(true)); }

        @JavascriptInterface
        public void fermer() { runOnUiThread(() -> { try { moveTaskToBack(true); } catch (Exception ignored) {} }); }

        @JavascriptInterface
        public int natif() { return TempoNativePlugin.NATIVE_BUILD; }

        /** la page est regardée : ce qui attendait est vu, la notification groupée s'en va */
        @JavascriptInterface
        public void vu() { Conversations.hubVu(getApplicationContext()); }

        /** réglages : Snapchat et ses prénoms, la notification groupée ; un objet vide les lit seulement */
        @JavascriptInterface
        public String reglage(String json) {
            try {
                JSONObject o = new JSONObject(json == null || json.isEmpty() ? "{}" : json);
                android.content.SharedPreferences.Editor e = Conversations.prefs(getApplicationContext()).edit();
                if (o.has("snapOn")) e.putBoolean("snapOn", o.optBoolean("snapOn"));
                if (o.has("snapNoms")) { String n = o.optString("snapNoms"); e.putString("snapNoms", n.length() > 300 ? n.substring(0, 300) : n); }
                if (o.has("hubAlerte")) e.putBoolean("hubAlerte", o.optBoolean("hubAlerte"));
                e.apply();
                if (o.has("hubAlerte") && !o.optBoolean("hubAlerte")) {
                    try { NotificationManagerCompat.from(Messages.this).cancel(Conversations.TAG_HUB, Conversations.ID_HUB); } catch (Exception ignored) {}
                }
                if (o.optBoolean("snapOn")) { try { Conversations.rafraichir(getApplicationContext()); } catch (Exception ignored) {} }
            } catch (Exception ignored) {}
            return reglages().toString();
        }

        @JavascriptInterface
        public void smsDemander(final int k) { runOnUiThread(() -> demanderSms(k)); }

        @JavascriptInterface
        public void reglagesAppli() {
            runOnUiThread(() -> {
                try { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); } catch (Exception ignored) {}
            });
        }

        @JavascriptInterface
        public void accesNotifs() {
            runOnUiThread(() -> {
                try { startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); } catch (Exception ignored) {}
            });
        }

        /** « répondre avec Nestor » : Nestor (le grand modèle) prend la conversation */
        @JavascriptInterface
        public void aide(final String id, final String t) {
            runOnUiThread(() -> {
                try {
                    String u = "copilote://aide?c=" + Uri.encode(id == null ? "" : id) + (t == null || t.isEmpty() ? "" : "&t=" + Uri.encode(t));
                    startActivity(new Intent(Messages.this, MainActivity.class).setAction(Intent.ACTION_VIEW).setData(Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (Exception ignored) {}
            });
        }

        /** une tâche ou un rappel vient d'être noté : Nestor le range tout de suite s'il tourne */
        @JavascriptInterface
        public void signal() { TempoNativePlugin.signal("repFile"); }
    }
}
