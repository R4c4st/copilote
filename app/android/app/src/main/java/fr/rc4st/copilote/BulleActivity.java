package fr.rc4st.copilote;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import org.json.JSONObject;

/**
 * Lot 56 · la fenêtre de la bulle ronde : la même page que dans Nestor (bulle.html), servie depuis l'appli
 * à la même adresse (https://localhost), donc avec la même mémoire locale. La page parle au téléphone par
 * window.NestorBulle : le fil, l'envoi, « ouvrir », la dictée.
 */
public class BulleActivity extends Activity {

    /** la conversation affichée en ce moment (pour ne pas retirer sa bulle pendant qu'on la regarde) */
    static volatile String VISIBLE = null;

    private WebView wv;
    private String conv = "";
    private SpeechRecognizer sr;
    private long niveauT = 0;

    private static String convDe(Intent i) {
        if (i == null) return "";
        String c = i.getStringExtra("conv");
        if (c == null && i.getData() != null) c = i.getData().getLastPathSegment();
        return c == null ? "" : c.replaceAll("[^A-Za-z0-9_]", "");
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        conv = convDe(getIntent());
        wv = new WebView(this);
        wv.setBackgroundColor(Color.TRANSPARENT);
        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        wv.addJavascriptInterface(new Pont(), "NestorBulle");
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
        // lot 59 : la fenêtre se cale entre les barres du système et au-dessus du clavier (sinon le bas, le champ et l'envoi, passaient dessous)
        final android.widget.FrameLayout boite = new android.widget.FrameLayout(this);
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
        charger();
    }

    private void charger() {
        wv.loadUrl("https://localhost/bulle.html?h=bulle&c=" + Uri.encode(conv) + "&v=" + System.currentTimeMillis());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String c = convDe(intent);
        if (!c.isEmpty() && !c.equals(conv)) { conv = c; charger(); }
        else js("window.bulleMaj&&bulleMaj()");
    }

    @Override
    protected void onResume() {
        super.onResume();
        VISIBLE = conv;
        js("window.bulleMaj&&bulleMaj()");
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (conv.equals(VISIBLE)) VISIBLE = null;
        arreterDictee(true);
    }

    @Override
    protected void onDestroy() {
        arreterDictee(true);
        if (wv != null) {
            try { wv.removeJavascriptInterface("NestorBulle"); wv.destroy(); } catch (Exception ignored) {}
            wv = null;
        }
        super.onDestroy();
    }

    // ------------------------------------------------------------------ les fichiers de la page (version mise à jour, sinon embarquée)

    private WebResourceResponse local(String path) {
        String p = path == null || path.equals("/") ? "/index.html" : path;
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

    private void evenement(String type, String texte, float rms) {
        try {
            JSONObject o = new JSONObject();
            o.put("type", type);
            if (texte != null) o.put("text", texte);
            if (rms != 0) o.put("rms", rms);
            js("window.bulleDictee&&bulleDictee(" + o + ")");
        } catch (Exception ignored) {}
    }

    // ------------------------------------------------------------------ la dictée (reconnaissance d'Android, gratuite)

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
        public String fil(String id) {
            return Conversations.fil(getApplicationContext(), id).toString();
        }

        @JavascriptInterface
        public String envoyer(String id, String texte) {
            return Conversations.repondre(getApplicationContext(), id, texte).toString();
        }

        @JavascriptInterface
        public void ouvrir(final String id, final String texte) {
            runOnUiThread(() -> Conversations.ouvrir(BulleActivity.this, id, texte));
        }

        @JavascriptInterface
        public void dicter() {
            runOnUiThread(BulleActivity.this::demarrerDictee);
        }

        @JavascriptInterface
        public void dicterFin() {
            runOnUiThread(() -> arreterDictee(false));
        }

        @JavascriptInterface
        public void dicterAnnuler() {
            runOnUiThread(() -> arreterDictee(true));
        }

        @JavascriptInterface
        public void fermer() {
            runOnUiThread(() -> { try { moveTaskToBack(true); } catch (Exception ignored) {} });
        }

        @JavascriptInterface
        public int natif() {
            return TempoNativePlugin.NATIVE_BUILD;
        }
    }
}
