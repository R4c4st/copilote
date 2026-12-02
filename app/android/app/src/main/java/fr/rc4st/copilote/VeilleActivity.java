package fr.rc4st.copilote;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONObject;

/**
 * Lot 71 · « Monsieur, c'est arrivé », en grand, même sur l'écran verrouillé (la notification d'une veille l'ouvre
 * quand le téléphone dort). Deux boutons : voir dans Nestor (le résumé et la suite), ou « c'est bon ».
 */
public class VeilleActivity extends Activity {

    private String id = "";

    private int dp(float v) { return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true); }
        else getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        peindre(getIntent());
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        peindre(i);
    }

    private TextView texte(String s, float sp, int couleur, boolean gras) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(couleur);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setLineSpacing(0, 1.2f);
        if (gras) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        else t.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        return t;
    }

    private Button bouton(String s, boolean plein) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        b.setTextColor(plein ? Color.parseColor("#040918") : Color.parseColor("#E4E8F2"));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(26));
        if (plein) g.setColor(Color.parseColor("#E4E8F2"));
        else { g.setColor(Color.parseColor("#14FFFFFF")); g.setStroke(dp(1), Color.parseColor("#26FFFFFF")); }
        b.setBackground(g);
        b.setMinHeight(dp(52));
        b.setPadding(dp(22), 0, dp(22), 0);
        return b;
    }

    private void peindre(Intent i) {
        id = i == null ? "" : String.valueOf(i.getStringExtra("id"));
        JSONObject v = Veilles.trouve(this, id);
        JSONObject a = v == null ? null : v.optJSONObject("arrive");
        String q = v == null ? "" : v.optString("quoi");
        String quoi = q.isEmpty() ? "Ce que vous attendiez" : Character.toUpperCase(q.charAt(0)) + q.substring(1);
        String ext = a == null ? "" : (a.optString("titre") + (a.optString("texte").isEmpty() ? "" : "\n" + a.optString("texte"))).trim();
        if (ext.length() > 320) ext = ext.substring(0, 319) + "…";

        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER);
        l.setPadding(dp(30), dp(40), dp(30), dp(40));
        l.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { 0xFF010309, 0xFF08102A }));
        TextView etoile = texte("✦", 54, Color.parseColor("#F1C45E"), false);
        etoile.setShadowLayer(dp(14), 0, 0, Color.parseColor("#F1C45E"));
        l.addView(etoile);
        TextView t1 = texte("Monsieur, c'est arrivé", 26, Color.parseColor("#E4E8F2"), false);
        t1.setPadding(0, dp(10), 0, dp(14));
        l.addView(t1);
        l.addView(texte(quoi, 19, Color.parseColor("#E4E8F2"), true));
        if (!ext.isEmpty()) {
            TextView t3 = texte(ext, 15, Color.parseColor("#A9B2C6"), false);
            t3.setMaxLines(6);
            t3.setPadding(0, dp(12), 0, 0);
            l.addView(t3);
        }
        if (a != null && !a.optString("app").isEmpty()) {
            TextView t4 = texte(a.optString("app"), 13, Color.parseColor("#8A95AD"), false);
            t4.setPadding(0, dp(8), 0, 0);
            l.addView(t4);
        }
        LinearLayout bs = new LinearLayout(this);
        bs.setOrientation(LinearLayout.HORIZONTAL);
        bs.setGravity(Gravity.CENTER);
        bs.setPadding(0, dp(34), 0, 0);
        Button ok = bouton("C'est bon", false), voir = bouton("Voir dans Nestor", true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(6), 0, dp(6), 0);
        bs.addView(ok, lp);
        bs.addView(voir, lp);
        l.addView(bs);
        setContentView(l);

        ok.setOnClickListener(x -> { Veilles.vu(this, id); TempoNativePlugin.signal("veille"); finish(); });
        voir.setOnClickListener(x -> {
            Veilles.vu(this, id);
            final Intent n = new Intent(this, MainActivity.class).setAction(Intent.ACTION_VIEW)
                .setData(Uri.parse("copilote://veille?id=" + Uri.encode(id))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
            if (Build.VERSION.SDK_INT >= 26 && km != null && km.isKeyguardLocked()) {
                km.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
                    @Override public void onDismissSucceeded() { try { startActivity(n); } catch (Exception ignored) {} finish(); }
                    @Override public void onDismissCancelled() {}
                    @Override public void onDismissError() {}
                });
            } else {
                try { startActivity(n); } catch (Exception ignored) {}
                finish();
            }
        });
    }
}
