package fr.rc4st.copilote;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.service.wallpaper.WallpaperService;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Lot 29-30 : le fond d'écran animé de Nestor.
 * Lot 30 : le fond se dessine en direct (décor fixe + éléments animés décrits par scene.json) et réagit à Nestor :
 * la journée en or (une étoile par chose réglée aujourd'hui), un rappel proche (ambre) ou en retard (rouge),
 * les messages en attente (des influx vers le cœur), les teintes selon l'heure, une onde au toucher.
 * Le cœur de Nestor (la constellation qui remplace le widget) n'apparaît que sur la première page d'accueil
 * quand le téléphone dit quelle page est affichée. En mode économie d'énergie, le fond se fige.
 * Lot 33 : plus de mouvement (étoiles qui flottent davantage, une étoile filante de temps en temps, une vague de pensée
 * qui traverse le réseau, plus d'influx, un cœur plus vivant) ; le cœur reste à sa place (plus de mise en scène verrouillée).
 * Sans scène, il rejoue l'ancienne boucle vidéo (lot 29).
 */
public class NestorFond extends WallpaperService {

    static File dossier(Context c) { return new File(c.getFilesDir(), "fond"); }
    static File fichier(Context c) { return new File(dossier(c), "actuel.mp4"); }
    static File scene(Context c) { return new File(dossier(c), "scene.json"); }
    static File decor(Context c) { return new File(dossier(c), "decor.jpg"); }

    static final float LW = 1080f, LH = 2340f;
    static final int[][] PAL = {
        {46, 184, 196}, {143, 214, 220}, {255, 255, 255}, {96, 140, 232}, {185, 201, 245},
        {232, 180, 88}, {242, 205, 130}, {238, 166, 76}, {236, 95, 95}
    };

    // le cerveau : pro bleu, perso lilas, mêlés
    static final int[] PRO = {110, 160, 255}, PERSO = {175, 140, 255};

    @Override
    public Engine onCreateEngine() { return new Moteur(); }

    /** un influx parti d'un toucher : à chaque neurone, son rang (nombre de sauts) et d'où il vient */
    private static final class Onde {
        final int[] rang, parent;
        final float x, y;
        final long depart;

        Onde(int[][] voisins, int debut, float x, float y, long depart) {
            this.x = x; this.y = y; this.depart = depart;
            rang = new int[voisins.length]; parent = new int[voisins.length];
            java.util.Arrays.fill(rang, -1); java.util.Arrays.fill(parent, -1);
            int[] file = new int[voisins.length];
            int tete = 0, queue = 0;
            file[queue++] = debut; rang[debut] = 0;
            while (tete < queue) { int i = file[tete++];
                if (rang[i] >= 14) continue;
                for (int j : voisins[i]) if (rang[j] < 0) { rang[j] = rang[i] + 1; parent[j] = i; file[queue++] = j; } }
        }
    }

    class Moteur extends Engine implements SharedPreferences.OnSharedPreferenceChangeListener, SensorEventListener {
        // vidéo (lot 29)
        private MediaPlayer mp;
        private long charge = -1;
        private boolean pret = false;
        // scène (lot 30)
        private JSONObject sc;
        private long sceneCharge = -1;
        private Bitmap decorBmp;
        private final Handler h = new Handler(Looper.getMainLooper());
        private final Runnable image = this::image;
        private boolean visible = false, enCours = false;
        private int sw = 0, sh = 0;
        private float k = 1f, dx = 0f, dy = 0f;
        private float horloge = 0f;
        private long avant = SystemClock.uptimeMillis();
        // état de Nestor
        private long[] faits = new long[0], rappels = new long[0];
        private int or = 0, orAvant = -1, naissance = -1, msgs = 0;
        private long naissanceT = 0, etatT = 0;
        private float coeur = 1f;
        private Float premierDecalage = null;
        private boolean decalagesVus = false;
        private float xOff = 0f, xPas = 0f;
        private float downX, downY;
        private long downT;
        // pinceaux
        private final Paint plein = new Paint(Paint.ANTI_ALIAS_FLAG), trait = new Paint(Paint.ANTI_ALIAS_FLAG), image_ = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Map<Integer, Paint> lueurs = new HashMap<>();
        private Bitmap lueur;
        private final RectF rect = new RectF();
        private Path etoile;
        // paramètres tirés une fois par scène (dérive, scintillement, influx)
        private float[][] ptsP, twP, arcP;
        private float[][] coeurP;
        // le cerveau : 150 neurones de structure, puis un par personne ou chantier ; les synapses sont calculées une fois
        private String memoire = "[]";
        private boolean aBatir = true;
        private final Map<Long, Long> nes = new HashMap<>();   // souvenir → instant de sa naissance (pour l'éclat)
        private boolean dejaRempli = false;
        private float[][] neurones;      // x, y, z, taille, phase, force (-1 = structure), 1 = perso
        private long[] ids;
        private int[][] synapses;
        private float[][] relations = new float[0][];
        private int[][] ponts = new int[0][];   // réseau du décor → sphère
        private float[] nx = new float[0], ny = new float[0];   // place de chaque neurone à la dernière image
        private int[][] voisins = new int[0][];
        private final Set<Long> connus = new HashSet<>();
        private final Path courbe = new Path();
        private final List<Onde> influxTouche = new ArrayList<>();
        // inclinaison du téléphone (la sphère tourne un peu avec), écoutée seulement quand l'accueil est affiché
        private boolean ecoute = false;
        private long penche = 0;
        private float tx = 0f, ty = 0f, px = 0f, py = 0f;
        private Float g0 = null, b0 = null;

        private boolean suit() { return prefs().getBoolean("fond_gyro", true); }

        private void capte(boolean oui) {
            if (!oui) { tx = 0f; ty = 0f; g0 = null; }
            if (oui == ecoute) return;
            SensorManager sm = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
            Sensor a = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            if (a == null) return;
            if (oui) sm.registerListener(this, a, SensorManager.SENSOR_DELAY_UI); else sm.unregisterListener(this);
            ecoute = oui;
        }

        @Override
        public void onSensorChanged(SensorEvent e) {
            float ax = e.values[0], ay = e.values[1], az = e.values[2];
            float g = (float) Math.toDegrees(Math.atan2(-ax, Math.hypot(ay, az))), b = (float) Math.toDegrees(Math.atan2(ay, az));
            // le point neutre suit lentement la façon dont le téléphone est tenu
            if (g0 == null || Math.abs(g - g0) > 60 || Math.abs(b - b0) > 60) { g0 = g; b0 = b; }
            g0 += (g - g0) * .0015f; b0 += (b - b0) * .0015f;   // à 16 mesures par seconde : il faut une quarantaine de secondes pour s'y habituer
            tx = Math.max(-1.2f, Math.min(1.2f, (g - g0) / 18f)); ty = Math.max(-1f, Math.min(1f, (b - b0) / 18f));
            // les réglages disent si le fond reçoit bien le capteur
            if ((Math.abs(tx) > .3f || Math.abs(ty) > .3f) && System.currentTimeMillis() - penche > 60000L) {
                penche = System.currentTimeMillis();
                prefs().edit().putLong("incline_vu", penche).apply(); }
        }

        @Override
        public void onAccuracyChanged(Sensor s, int precision) {}

        @Override
        public void onCreate(SurfaceHolder holder) {
            super.onCreate(holder);
            setTouchEventsEnabled(true);
            trait.setStyle(Paint.Style.STROKE);
            trait.setStrokeCap(Paint.Cap.ROUND);
            plein.setStyle(Paint.Style.FILL);
            preparePinceaux();
            prefs().registerOnSharedPreferenceChangeListener(this);
            litEtat();
        }

        private SharedPreferences prefs() { return getSharedPreferences(TempoNativePlugin.PREFS, Context.MODE_PRIVATE); }

        @Override
        public void onSharedPreferenceChanged(SharedPreferences p, String cle) {
            if (cle != null && cle.startsWith("fond_")) {
                litEtat();
                capte(visible && !economie() && suit());
                if (visible && !enCours) h.post(image);
            }
        }

        @Override
        public void onSurfaceCreated(SurfaceHolder holder) {
            super.onSurfaceCreated(holder);
            if (visible) capte(!economie() && suit());
            if (!chargeScene()) prepareVideo(holder);
        }

        @Override
        public void onSurfaceChanged(SurfaceHolder holder, int format, int w, int hh) {
            super.onSurfaceChanged(holder, format, w, hh);
            sw = w; sh = hh;
            k = Math.max(w / LW, hh / LH);
            dx = (w - LW * k) / 2f; dy = (hh - LH * k) / 2f;
            if (sc != null) relance();
        }

        @Override
        public void onSurfaceDestroyed(SurfaceHolder holder) {
            capte(false);
            arrete();
            libereVideo();
            super.onSurfaceDestroyed(holder);
        }

        @Override
        public void onVisibilityChanged(boolean v) {
            visible = v;
            capte(v && !economie() && suit());
            if (v) {
                if (temps() > 3600) horloge = 0;   // le temps reste petit : les mouvements restent fluides
                litEtat();
                File s = scene(NestorFond.this);
                // une autre scène (ou la première) a été rangée : on la prend en revenant sur l'accueil
                if (s.exists() && decor(NestorFond.this).exists() && (sc == null || s.lastModified() != sceneCharge)) {
                    libereVideo();
                    if (chargeScene()) { relance(); return; }
                }
                if (sc != null) { relance(); return; }
                File f = fichier(NestorFond.this);
                if (f.exists() && (mp == null || f.lastModified() != charge)) { libereVideo(); prepareVideo(getSurfaceHolder()); return; }
                if (mp != null && pret) try { mp.start(); } catch (Exception ignored) {}
            } else {
                arrete();
                if (mp != null && pret) try { mp.pause(); } catch (Exception ignored) {}
            }
        }

        @Override
        public void onOffsetsChanged(float xOffset, float yOffset, float xStep, float yStep, int xPx, int yPx) {
            if (premierDecalage == null) premierDecalage = xOffset;
            else if (Math.abs(xOffset - premierDecalage) > 0.001f) decalagesVus = true;
            xOff = xOffset; xPas = xStep;
            if (sc != null && visible && !enCours) h.post(image);
        }

        @Override
        public void onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN) { downX = e.getX(); downY = e.getY(); downT = SystemClock.uptimeMillis(); }
            else if (e.getAction() == MotionEvent.ACTION_UP && SystemClock.uptimeMillis() - downT < 300 && Math.hypot(e.getX() - downX, e.getY() - downY) < 30) onde(e.getX(), e.getY());
        }

        @Override
        public Bundle onCommand(String action, int x, int y, int z, Bundle extras, boolean resultRequested) {
            if ("android.wallpaper.tap".equals(action)) onde(x, y);
            return null;
        }

        private void onde(float x, float y) {
            if (sc == null) return;
            float lx = (x - dx) / k, ly = (y - dy) / k;
            long ms = SystemClock.uptimeMillis();
            if (!influxTouche.isEmpty() && ms - influxTouche.get(influxTouche.size() - 1).depart < 200) return;   // même toucher signalé deux fois
            int debut = -1; float mieux = Float.MAX_VALUE;
            for (int i = 0; i < voisins.length; i++) { float d = (float) Math.hypot(nx[i] - lx, ny[i] - ly); if (d < mieux) { mieux = d; debut = i; } }
            if (debut < 0) return;
            influxTouche.add(new Onde(voisins, debut, lx, ly, ms));
            if (influxTouche.size() > 3) influxTouche.remove(0);
            if (visible && !enCours) relance();
        }

        @Override
        public void onDestroy() {
            capte(false);
            arrete();
            libereVideo();
            try { prefs().unregisterOnSharedPreferenceChangeListener(this); } catch (Exception ignored) {}
            super.onDestroy();
        }

        /* ------------------------------------------------------------ état de Nestor */

        private void litEtat() {
            SharedPreferences p = prefs();
            faits = tableau(p.getString("fond_or", "[]"));
            rappels = tableau(p.getString("fond_rappels", "[]"));
            String m = p.getString("fond_cerveau", "[]");
            if (!m.equals(memoire)) { memoire = m; aBatir = true; }
            calculeEtat(true);
        }

        private long[] tableau(String s) {
            try { JSONArray a = new JSONArray(s); long[] r = new long[a.length()]; for (int i = 0; i < r.length; i++) r[i] = a.optLong(i); return r; }
            catch (Exception e) { return new long[0]; }
        }

        private void calculeEtat(boolean force) {
            long now = System.currentTimeMillis();
            if (!force && now - etatT < 5000) return;
            etatT = now;
            Calendar c = Calendar.getInstance();
            c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
            long minuit = c.getTimeInMillis();
            int n = 0;
            for (long f : faits) if (f >= minuit) n++;
            if (orAvant >= 0 && n > orAvant) { naissance = n - 1; naissanceT = SystemClock.uptimeMillis(); }
            orAvant = n; or = n;
            msgs = Math.min(5, TempoNotifListener.enAttente());
        }

        /** null, "proche" (dans le quart d'heure) ou "retard" (passé depuis moins de 6 h, pas encore réglé) */
        private String rappel() {
            long now = System.currentTimeMillis();
            boolean proche = false;
            for (long r : rappels) {
                if (r <= now && now - r < 6 * 3600_000L) return "retard";
                if (r > now && r - now <= 15 * 60_000L) proche = true;
            }
            return proche ? "proche" : null;
        }

        /* ------------------------------------------------------------ scène */

        private boolean chargeScene() {
            File s = scene(NestorFond.this), d = decor(NestorFond.this);
            if (!s.exists() || !d.exists()) return false;
            try {
                byte[] b = new byte[(int) s.length()];
                try (FileInputStream in = new FileInputStream(s)) { int lu = 0; while (lu < b.length) { int n = in.read(b, lu, b.length - lu); if (n < 0) break; lu += n; } }
                JSONObject o = new JSONObject(new String(b, StandardCharsets.UTF_8));
                BitmapFactory.Options op = new BitmapFactory.Options();
                op.inPreferredConfig = Bitmap.Config.ARGB_8888;
                Bitmap bm = BitmapFactory.decodeFile(d.getAbsolutePath(), op);
                if (bm == null) return false;
                if (decorBmp != null && decorBmp != bm) decorBmp.recycle();
                decorBmp = bm;
                sc = o;
                sceneCharge = s.lastModified();
                tireParametres();
                aBatir = true;
                influxTouche.clear();
                return true;
            } catch (Throwable e) {
                sc = null;
                return false;
            }
        }

        private void tireParametres() {
            Random r = new Random(99);
            JSONArray pts = sc.optJSONArray("pts"), tw = sc.optJSONArray("tw"), arcs = sc.optJSONArray("arcs");
            ptsP = new float[pts == null ? 0 : pts.length()][];
            for (int i = 0; i < ptsP.length; i++) ptsP[i] = new float[]{1 + r.nextInt(2), 1 + r.nextInt(2), 1 + r.nextInt(3), r.nextFloat() * 6.2832f, r.nextFloat() * 6.2832f, r.nextFloat() * 6.2832f, .5f + r.nextFloat()};
            twP = new float[tw == null ? 0 : tw.length()][];
            for (int i = 0; i < twP.length; i++) twP[i] = new float[]{1 + r.nextInt(3), r.nextFloat() * 6.2832f};
            arcP = new float[arcs == null ? 0 : arcs.length()][];
            for (int i = 0; i < arcP.length; i++) arcP[i] = new float[]{r.nextFloat() < .62f ? 1 : 0, r.nextFloat(), .1f + r.nextFloat() * .12f, r.nextFloat() < .5f ? 1 : 0};
            Random c = new Random(424242);
            coeurP = new float[150][];   // sphère : latitude, longitude, profondeur dans la boule, taille, phase
            for (int i = 0; i < 150; i++) coeurP[i] = new float[]{c.nextFloat() * 2 - 1, c.nextFloat() * 6.2832f, .34f + .66f * (float) Math.pow(c.nextFloat(), .45), .6f + c.nextFloat() * 1.6f, c.nextFloat() * 6.2832f};
        }

        /** 150 neurones de structure (toujours les mêmes) puis un par personne ou chantier, placé d'après son numéro */
        private void batis(JSONArray neur, JSONArray arcs) {
            aBatir = false;
            influxTouche.clear();
            JSONArray m;
            try { m = new JSONArray(memoire); } catch (Exception e) { m = new JSONArray(); }
            int base = coeurP.length, n = base + Math.min(150, m.length()), nb = neur == null ? 0 : neur.length();
            boolean[] perso = new boolean[n];
            Map<Long, Integer> place = new HashMap<>();
            neurones = new float[n][]; ids = new long[n];
            for (int i = 0; i < n; i++) {
                float lat, lon, ray, taille, phase, force = -1;
                if (i < base) { perso[i] = i % 2 == 1; float[] p = coeurP[i]; lat = p[0]; lon = p[1]; ray = p[2]; taille = p[3]; phase = p[4]; }
                else { JSONArray e = m.optJSONArray(i - base); ids[i] = e == null ? 0 : e.optLong(0);
                    Random r = new Random(ids[i] * 2654435761L);
                    r.nextFloat();
                    lat = -.94f + 1.88f * r.nextFloat(); lon = r.nextFloat() * 6.2832f; ray = .45f + .55f * r.nextFloat(); taille = 1.1f; phase = r.nextFloat() * 6.2832f;
                    force = e == null ? 0 : Math.max(0, Math.min(1, e.optInt(1) / 100f));
                    perso[i] = e != null && e.optInt(2) == 1;
                    place.put(ids[i], i);
                    if (dejaRempli && !connus.contains(ids[i])) nes.put(ids[i], 0L); }
                double q = Math.sqrt(1 - lat * lat);
                neurones[i] = new float[]{(float) (q * Math.cos(lon) * ray), lat * ray, (float) (q * Math.sin(lon) * ray), taille, phase, force, perso[i] ? 1 : 0};
            }
            for (int i = base; i < n; i++) connus.add(ids[i]);
            if (n > base) dejaRempli = true;
            // synapses : les proches entre eux ; un souvenir a toujours ses trois plus proches voisins, plus épais quand il sert
            Map<Integer, int[]> l = new HashMap<>();
            List<float[]> actifs = new ArrayList<>();   // de, vers, force : les relations qui envoient des influx
            for (int i = 0; i < base; i++) for (int j = i + 1; j < base; j++) { float d = ecart(i, j);
                if (d < .3f) l.put(i * 1000 + j, new int[]{i, j, (int) (100 * (1 - d / .3f)), 0}); }
            for (int i = base; i < n; i++) {
                int[] pres = {-1, -1, -1};
                for (int v = 0; v < 2; v++) { float mieux = Float.MAX_VALUE;
                    for (int j = 0; j < n; j++) { if (j == i || j == pres[0] || j == pres[1]) continue; float d = ecart(i, j); if (d < mieux) { mieux = d; pres[v] = j; } }
                    int j = pres[v]; if (j < 0) continue;
                    l.put(Math.min(i, j) * 1000 + Math.max(i, j), new int[]{i, j, 70, 0});
                    if (v == 0 && neurones[i][5] > .25f) actifs.add(new float[]{i, j, neurones[i][5]}); }
            }
            // les liens réels : un contact et les chantiers qu'ils partagent
            for (int i = base; i < n; i++) { JSONArray e = m.optJSONArray(i - base);
                for (int q = 3; e != null && q < e.length(); q++) { Integer j = place.get(e.optLong(q));
                    if (j != null && j != i) actifs.add(new float[]{j, i, neurones[j][5]}); } }
            synapses = l.values().toArray(new int[0][]);
            relations = actifs.toArray(new float[0][]);
            // ponts : une douzaine de neurones du décor autour de la sphère, chacun relié au point le plus proche (vu de face)
            List<int[]> p = new ArrayList<>();
            for (int i = 0; i < nb && p.size() < 14; i++) { JSONArray a = neur.optJSONArray(i);
                double ax = a.optDouble(0) - 540, ay = a.optDouble(1) - 1000, d = Math.hypot(ax, ay);
                if (d < 450 || d > 700 || i % 2 != 0) continue;
                int best = 0; double mieux = Double.MAX_VALUE;
                for (int j = 0; j < base; j++) { double e = Math.hypot(ax - neurones[j][0] * 400, ay - neurones[j][1] * 400); if (e < mieux) { mieux = e; best = j; } }
                p.add(new int[]{i, nb + best});
            }
            ponts = p.toArray(new int[0][]);
            nx = new float[nb + n]; ny = new float[nb + n];
            List<List<Integer>> v = new ArrayList<>();
            for (int i = 0; i < nb + n; i++) v.add(new ArrayList<>());
            if (arcs != null) for (int i = 0; i < arcs.length(); i++) { JSONArray e = arcs.optJSONArray(i); relie(v, e.optInt(0), e.optInt(1)); }
            for (int[] s : synapses) relie(v, nb + s[0], nb + s[1]);
            for (int[] s : ponts) relie(v, s[0], s[1]);
            voisins = new int[nb + n][];
            for (int i = 0; i < voisins.length; i++) { voisins[i] = new int[v.get(i).size()]; for (int j = 0; j < voisins[i].length; j++) voisins[i][j] = v.get(i).get(j); }
        }

        private void relie(List<List<Integer>> v, int a, int b) {
            if (a < 0 || b < 0 || a >= v.size() || b >= v.size()) return;
            v.get(a).add(b); v.get(b).add(a);
        }

        private float ecart(int i, int j) {
            float ex = neurones[i][0] - neurones[j][0], ey = neurones[i][1] - neurones[j][1], ez = neurones[i][2] - neurones[j][2];
            return (float) Math.sqrt(ex * ex + ey * ey + ez * ez);
        }

        /* ------------------------------------------------------------ boucle */

        private float temps() { return horloge; }

        /** la nuit il ralentit, le matin il se réveille, le soir il se pose */
        private float rythme() {
            Calendar c = Calendar.getInstance();
            float h = c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60f;
            if (h >= 23 || h < 6) return .35f;
            if (h < 9) return .35f + (h - 6) / 3f * .65f;
            return h < 19 ? 1f : 1f - (h - 19) / 4f * .35f;
        }

        private boolean economie() {
            try { PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE); return pm != null && pm.isPowerSaveMode(); }
            catch (Exception e) { return false; }
        }

        private void relance() { h.removeCallbacks(image); h.post(image); }

        private void arrete() { h.removeCallbacks(image); enCours = false; }

        private void image() {
            h.removeCallbacks(image);
            if (sc == null || sw == 0) { enCours = false; return; }
            calculeEtat(false);
            long ms = SystemClock.uptimeMillis();
            horloge += Math.min(.1f, (ms - avant) / 1000f) * rythme();
            avant = ms;
            SurfaceHolder holder = getSurfaceHolder();
            Canvas c = null;
            try {
                c = Build.VERSION.SDK_INT >= 26 ? holder.lockHardwareCanvas() : holder.lockCanvas();
                if (c != null) dessine(c, temps());
            } catch (Throwable ignored) {
            } finally {
                if (c != null) try { holder.unlockCanvasAndPost(c); } catch (Throwable ignored) {}
            }
            int heure = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
            enCours = visible && !economie();
            if (enCours) h.postDelayed(image, (heure >= 23 || heure < 6) ? 50 : 33);
        }

        /* ------------------------------------------------------------ dessin (suit le rendu de référence) */

        private void dessine(Canvas c, float t) {
            c.drawColor(Color.BLACK);
            c.save();
            c.translate(dx, dy);
            c.scale(k, k);
            rect.set(0, 0, LW, LH);
            c.drawBitmap(decorBmp, null, rect, image_);
            int heure = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
            if (heure >= 22 || heure < 6) c.drawColor(Color.argb(56, 0, 0, 0));
            else if (heure >= 18) c.drawColor(Color.argb(18, 40, 70, 160));
            else if (heure < 9) c.drawColor(Color.argb(13, 255, 214, 170));
            String style = sc.optString("style");
            // poussière qui scintille
            JSONArray tw = sc.optJSONArray("tw");
            if (tw != null && !"art-deco".equals(style)) for (int i = 0; i < tw.length(); i++) {
                JSONArray p = tw.optJSONArray(i);
                double v = Math.pow(Math.max(0, Math.sin(t * .52 * twP[i][0] + twP[i][1])), 2);
                if (v > .02) point(c, (float) p.optDouble(0), (float) p.optDouble(1), (float) p.optDouble(2), PAL[p.optInt(3)], (float) (.75 * v), 0);
            }
            JSONObject C0 = sc.optJSONObject("coeur");
            float chx = C0 == null ? 840 : (float) C0.optDouble("x"), chy = C0 == null ? 1100 : (float) C0.optDouble("y"), chr = C0 == null ? 150 : (float) C0.optDouble("r", 150);
            // lot 33 : une lueur lente qui remonte la voie lactée, et une étoile filante de temps en temps
            if ("voie-lactee".equals(style)) { float s = (t / 26f) % 1, q = s * 1.3f - .15f; lueur(c, -80 + 1240 * q, 2050 - 1670 * q, 460, PAL[1], .085f * (float) Math.sin(Math.PI * s)); }
            if ("voie-lactee".equals(style) || "nuit".equals(style)) filantes(c, t, chx, chy);
            // étoiles reliées
            JSONArray pts = sc.optJSONArray("pts");
            if (pts != null) {
                JSONObject l = sc.optJSONObject("lien");
                int n = pts.length(); float A = (float) sc.optDouble("drift", 6) * 2.3f;   // lot 33 : elles flottent davantage
                float[] x = new float[n], y = new float[n];
                for (int i = 0; i < n; i++) { JSONArray p = pts.optJSONArray(i); float[] q = ptsP[i];
                    x[i] = (float) (p.optDouble(0) + A * q[6] * Math.sin(t * .52 * q[0] + q[3])); y[i] = (float) (p.optDouble(1) + A * q[6] * Math.cos(t * .52 * q[1] + q[4])); }
                liens(c, x, y, (float) l.optDouble("d", 100), PAL[l.optInt("ci", 1)], (float) l.optDouble("a", .25), (float) l.optDouble("w", 1));
                for (int i = 0; i < n; i++) { JSONArray p = pts.optJSONArray(i);
                    float al = (float) (p.optDouble(4) * (.72 + .28 * Math.sin(t * .52 * ptsP[i][2] + ptsP[i][5])));
                    point(c, x[i], y[i], (float) p.optDouble(2), PAL[p.optInt(5)], al, p.optInt(3) == 1 ? 3.2f : 0); }
            }
            // réseau neuronal : influx et neurones qui s'allument
            JSONArray arcs = sc.optJSONArray("arcs"), neur = sc.optJSONArray("neur");
            if (arcs != null && neur != null) {
                float[] flash = new float[neur.length()];
                for (int i = 0; i < arcs.length(); i++) {
                    if (arcP[i][0] == 0) continue;
                    JSONArray e = arcs.optJSONArray(i); JSONArray a = neur.optJSONArray(e.optInt(0)), b = neur.optJSONArray(e.optInt(1));
                    float g = (float) (((t / 9f - arcP[i][1]) % 1 + 1) % 1), d = arcP[i][2]; boolean rev = arcP[i][3] == 1;
                    if (g < d) { float u = g / d; influx(c, (float) a.optDouble(0), (float) a.optDouble(1), (float) e.optDouble(2), (float) e.optDouble(3), (float) b.optDouble(0), (float) b.optDouble(1), u, melange(PAL[1], PAL[2], .45f), (float) Math.pow(Math.sin(Math.PI * Math.min(1, u * 1.1)), .6), rev, 1); }
                    float dt = g - d; if (dt >= 0 && dt < .06f) { int kk = rev ? e.optInt(0) : e.optInt(1); flash[kk] = Math.max(flash[kk], 1 - dt / .06f); }
                }
                // lot 33 : une vague de pensée traverse le réseau de bas en haut
                float fy = LH * (1.12f - 1.3f * ((t / 15f) % 1));
                for (int i = 0; i < neur.length(); i++) { JSONArray m = neur.optJSONArray(i); float my = (float) m.optDouble(1), dd = Math.abs(my - fy); if (dd > 170) continue;
                    float v = (float) Math.pow(1 - dd / 170, 1.6), s = (float) m.optDouble(2), mx = (float) m.optDouble(0); int[] col = {m.optInt(3), m.optInt(4), m.optInt(5)};
                    lueur(c, mx, my, s * 8, melange(col, PAL[2], .3f), .3f * v); point(c, mx, my, s * (1 + .35f * v), new int[]{235, 250, 255}, .65f * v, 0); }
                for (int i = 0; i < flash.length; i++) if (flash[i] > 0) { JSONArray m = neur.optJSONArray(i); int[] col = {m.optInt(3), m.optInt(4), m.optInt(5)}; float s = (float) m.optDouble(2);
                    lueur(c, (float) m.optDouble(0), (float) m.optDouble(1), s * 9, melange(col, PAL[2], .3f), .45f * flash[i]);
                    point(c, (float) m.optDouble(0), (float) m.optDouble(1), s * (1 + .5f * flash[i]), new int[]{240, 253, 255}, .9f * flash[i], 0); }
            }
            // art déco : le faisceau qui tourne
            JSONObject rays = sc.optJSONObject("rays");
            if (rays != null) {
                float ox = (float) rays.optDouble("x"), oy = (float) rays.optDouble("y"), r0 = (float) rays.optDouble("r0"), cercle = (float) rays.optDouble("cercle");
                int n = rays.optInt("n", 112);
                double th = -Math.PI / 2 + 2 * Math.PI * ((t / 15f) % 1), env = .75 + .25 * Math.sin(t * 1.04);
                for (int i = 0; i < n; i++) {
                    double a = 2 * Math.PI * i / n; boolean lg = i % 2 == 0;
                    double d = Math.abs(((a - th) % (2 * Math.PI) + 3 * Math.PI) % (2 * Math.PI) - Math.PI), bb = env * Math.exp(-Math.pow(d / .16, 2));
                    if (bb < .01) continue;
                    float L = (float) (lg ? rays.optDouble("long") : rays.optDouble("court")), ca = (float) Math.cos(a), sa = (float) Math.sin(a);
                    float x0 = ox + ca * r0, y0 = oy + sa * r0, x1 = ox + ca * L, y1 = oy + sa * L;
                    trait.setShader(new LinearGradient(x0, y0, x1, y1, new int[]{couleur(PAL[6], (float) (.7 * bb)), couleur(PAL[6], (float) (.3 * bb)), couleur(PAL[6], 0)}, new float[]{0, .4f, 1}, Shader.TileMode.CLAMP));
                    trait.setStrokeWidth(lg ? 1.8f : 1.3f);
                    c.drawLine(x0, y0, x1, y1, trait);
                    trait.setShader(null);
                }
                for (int j = -3; j <= 3; j++) { double a = th + j * .04; point(c, (float) (ox + Math.cos(a) * cercle), (float) (oy + Math.sin(a) * cercle), 1.6f, new int[]{255, 228, 160}, (float) (.85 * env * (1 - Math.abs(j) / 4.0)), 0); }
                if (tw != null) for (int i = 0; i < tw.length(); i++) { JSONArray p = tw.optJSONArray(i);
                    float v = (float) Math.max(0, Math.sin(t * .52 * (1 + (int) twP[i][0] % 2) + twP[i][1]));
                    if (v > .05f) etincelle(c, (float) p.optDouble(0), (float) p.optDouble(1), (float) p.optDouble(2) * v, v); }
            }
            // la journée en or
            JSONObject o = sc.optJSONObject("or");
            if (o != null) {
                JSONArray slots = o.optJSONArray("slots");
                int n = Math.min(or, slots == null ? 0 : slots.length());
                float age = (SystemClock.uptimeMillis() - naissanceT) / 1000f;
                if ("neurone".equals(o.optString("mode")) && neur != null && arcs != null) {
                    JSONArray noeuds = o.optJSONArray("noeuds");
                    for (int kk = 0; kk < n; kk++) {
                        int ni = noeuds.optInt(kk); JSONArray m = neur.optJSONArray(ni); float mx = (float) m.optDouble(0), my = (float) m.optDouble(1);
                        float bb = kk == naissance && age < 1.8f ? 1 - age / 1.8f : 0;
                        lueur(c, mx, my, 60 * (1 + bb), PAL[5], .22f + .3f * bb);
                        point(c, mx, my, 6.5f, PAL[6], 1, 0);
                        etincelle(c, mx, my, 4.4f * (1 + bb), .9f);
                        for (int i = 0; i < arcs.length(); i++) { JSONArray e2 = arcs.optJSONArray(i); if (e2.optInt(0) != ni && e2.optInt(1) != ni) continue;
                            JSONArray a = neur.optJSONArray(e2.optInt(0)), b = neur.optJSONArray(e2.optInt(1)); float u = (float) ((t / 3f + kk * .27f + e2.optDouble(2) * .001) % 1);
                            influx(c, (float) a.optDouble(0), (float) a.optDouble(1), (float) e2.optDouble(2), (float) e2.optDouble(3), (float) b.optDouble(0), (float) b.optDouble(1), u, PAL[6], (float) (.9 * Math.sin(Math.PI * u)), e2.optInt(1) == ni, 1); }
                    }
                } else if (slots != null) {
                    float taille = (float) o.optDouble("taille", 5);
                    if (o.optBoolean("lien")) for (int i = 1; i < n; i++) { JSONArray a = slots.optJSONArray(i - 1), b = slots.optJSONArray(i);
                        trait.setColor(couleur(PAL[5], .34f)); trait.setStrokeWidth(1.2f); c.drawLine((float) a.optDouble(0), (float) a.optDouble(1), (float) b.optDouble(0), (float) b.optDouble(1), trait); }
                    for (int i = 0; i < slots.length(); i++) { JSONArray p = slots.optJSONArray(i); float px = (float) p.optDouble(0), py = (float) p.optDouble(1);
                        if (i >= n) { point(c, px, py, 1.6f, PAL[6], .32f, 0); continue; }
                        float w = (float) Math.sin(t * 1.04 + i * 1.7), bb = i == naissance && age < 1.8f ? 1 - age / 1.8f : 0;
                        etincelle(c, px, py, taille * (1 + .13f * w) * (1 + bb * 1.6f), .84f + .16f * w);
                        if (bb > 0) lueur(c, px, py, 90, PAL[6], .45f * bb); }
                }
            }
            // le cerveau : (re)construit quand la mémoire ou le décor change
            int nb = neur == null ? 0 : neur.length();
            if (aBatir) batis(neur, arcs);
            for (int i = 0; i < nb; i++) { JSONArray m = neur.optJSONArray(i); nx[i] = (float) m.optDouble(0); ny[i] = (float) m.optDouble(1); }
            // l'ancienne place du cœur reste assombrie dans le décor neuronal : on la comble
            if (C0 != null && "reseau-neuronal".equals(style)) lueur(c, chx, chy, 330, PAL[0], .1f);
            // le cœur de Nestor (grande sphère au centre), seulement sur la première page quand le téléphone le dit
            float cible = decalagesVus && xPas > 0 && xPas < 1 ? Math.max(0, Math.min(1, 1 - xOff / xPas)) : 1;
            coeur += (cible - coeur) * .25f;
            if (coeur <= .01f) java.util.Arrays.fill(nx, nb, nx.length, -9999f);   // sphère cachée : le toucher reste sur le réseau
            if (C0 != null && coeur > .01f) {
                float cx = 540 + px * 55, cy = 1000 + py * 45, R = 400, kc = R / 142f, ka = coeur;
                int[] col = PAL[C0.optInt("ci")], lcol = PAL[C0.optInt("lci")];
                String rp = rappel();
                if (rp != null) { int[] rc = "retard".equals(rp) ? PAL[8] : PAL[7]; float v = (float) (.55 + .45 * Math.sin(t * Math.PI));
                    lueur(c, cx, cy, 250 * kc, rc, .4f * v * ka);
                    trait.setColor(couleur(rc, .55f * v * ka)); trait.setStrokeWidth(2.4f); c.drawCircle(cx, cy, (158 + 8 * v) * kc, trait); }
                lueur(c, cx, cy, 115 * kc, col, .2f * ka);
                px += (tx - px) * .15f; py += (ty - py) * .15f;
                double yaw = t * .14 + px * 1.4, pitch = .22 - py * .9;
                double cyw = Math.cos(yaw), syw = Math.sin(yaw), cp = Math.cos(pitch), sp = Math.sin(pitch);
                int n = neurones.length;
                float[] x = new float[n], y = new float[n], Z = new float[n];
                for (int i = 0; i < n; i++) { float[] p = neurones[i];
                    double br = 1 + .035 * Math.sin(t / 1.5 + p[4]), a0 = p[0] * br, b0y = p[1] * br, c0 = p[2] * br;
                    double a1 = a0 * cyw - c0 * syw, c1 = a0 * syw + c0 * cyw, b2 = b0y * cp - c1 * sp, c2 = b0y * sp + c1 * cp;
                    Z[i] = (float) c2;
                    x[i] = (float) (cx + a1 * R * (1 + c2 * .14)); y[i] = (float) (cy + b2 * R * (1 + c2 * .14));
                    nx[nb + i] = x[i]; ny[nb + i] = y[i]; }
                for (int[] l : synapses) { int i = l[0], j = l[1];
                    float dp = Math.max(.3f, Math.min(1.25f, .85f + (Z[i] + Z[j]) * .3f));
                    trait.setStrokeWidth(1.4f);
                    trait.setColor(couleur(neurones[i][6] == 1 ? PERSO : PRO, Math.min(1, .55f * (l[2] / 100f) * dp + .08f) * ka));
                    c.drawLine(x[i], y[i], x[j], y[j], trait); }
                // les relations : un influx qui file d'un neurone à l'autre, d'autant plus souvent et fort qu'elle est active
                float charge = relations.length * 1.4f / 6f;   // jamais plus d'une demi-douzaine à la fois en moyenne
                for (int r = 0; r < relations.length; r++) {
                    int i = (int) relations[r][0], j = (int) relations[r][1]; float force = relations[r][2];
                    float cycle = Math.max(2.5f + 14f * (1 - force), charge), age = (t + r * 1.618f) % cycle;
                    if (age > 1.8f) continue;
                    float u = Math.min(1, age / 1.4f), mx = (x[i] + x[j]) / 2, my = (y[i] + y[j]) / 2;
                    float qx = mx + (mx - cx) * .35f, qy = my + (my - cy) * .35f, eclat = (.45f + .55f * force) * ka;
                    int[] ci = neurones[i][6] == 1 ? PERSO : PRO, cj = neurones[j][6] == 1 ? PERSO : PRO;
                    if (age <= 1.4f) influx(c, x[i], y[i], qx, qy, x[j], y[j], u, ci, eclat, false, 1.3f + force);
                    float depart = 1 - age / .4f, arrivee = age < 1.3f ? 0 : 1 - (age - 1.3f) / .5f;
                    if (depart > 0) lueur(c, x[i], y[i], 34, ci, .6f * depart * eclat);
                    if (arrivee > 0) lueur(c, x[j], y[j], 40, cj, .7f * arrivee * eclat);
                }
                // un seul cerveau : le réseau du décor est relié à la sphère, les influx vont dans les deux sens
                for (int i = 0; i < ponts.length; i++) {
                    int u0 = ponts[i][0], v0 = ponts[i][1] - nb;
                    float ax = nx[u0], ay = ny[u0], bx = x[v0], by = y[v0], qx = (ax + bx) / 2 + (by - ay) * .18f, qy = (ay + by) / 2 - (bx - ax) * .18f;
                    trait.setStrokeWidth(1.3f); trait.setColor(couleur(lcol, .22f * ka));
                    courbe.reset(); courbe.moveTo(ax, ay); courbe.quadTo(qx, qy, bx, by); c.drawPath(courbe, trait);
                    float u = (float) ((t / 4f + i * .173f) % 1);
                    influx(c, ax, ay, qx, qy, bx, by, u, melange(PAL[1], PAL[2], .45f), (float) Math.sin(Math.PI * u) * ka, i % 2 == 0, 1.2f);
                }
                long ms = SystemClock.uptimeMillis();
                for (int i = 0; i < n; i++) { float[] p = neurones[i];
                    float dp = Math.max(.3f, Math.min(1.25f, .85f + Z[i] * .6f)), force = Math.max(0, p[5]);
                    point(c, x[i], y[i], p[3] * 2.3f * (1 + Z[i] * .14f) * (1 + .7f * force), p[6] == 1 ? PERSO : PRO, Math.min(1, (.7f + .2f * (float) Math.sin(t / .65 + p[4])) * dp) * ka, p[5] >= 0 || p[3] > 1.5f ? 3.2f : 0);
                    Long ne = p[5] >= 0 ? nes.get(ids[i]) : null;
                    if (ne != null) { if (ne == 0) { ne = ms; nes.put(ids[i], ne); }   // l'éclat attend qu'il soit à l'écran
                        float age = (ms - ne) / 4000f;
                        if (age < 1) { lueur(c, x[i], y[i], 90 * (1 - age) + 20, PAL[6], .6f * (1 - age) * ka); etincelle(c, x[i], y[i], 6 * (1 - age) + 2, (1 - age) * ka); }
                        else nes.remove(ids[i]); }
                }
                point(c, cx, cy, 5.5f, new int[]{235, 252, 255}, .95f * ka, 6);
                for (int i = 0; i < msgs; i++) {
                    double an = -2.3 + i * 1.05, d0 = 720;
                    float sx = (float) Math.max(40, Math.min(LW - 40, cx + Math.cos(an) * d0)), sy = (float) Math.max(160, Math.min(LH - 200, cy + Math.sin(an) * d0));
                    float qx = (float) ((sx + cx) / 2 + Math.cos(an + 1.57) * 160), qy = (float) ((sy + cy) / 2 + Math.sin(an + 1.57) * 160), u = (t / 3.5f + i * .37f) % 1;
                    influx(c, sx, sy, qx, qy, cx, cy, u * .96f, melange(PAL[1], PAL[2], .5f), (float) Math.pow(Math.sin(Math.PI * u), .5) * ka, false, 1.5f);
                }
            }
            // le toucher : un influx part du doigt et court de neurone en neurone
            long maintenant = SystemClock.uptimeMillis();
            for (int q = influxTouche.size() - 1; q >= 0; q--) { Onde w = influxTouche.get(q);
                float age = (maintenant - w.depart) / 1000f;
                if (age > 2f || w.rang.length != nx.length) { influxTouche.remove(q); continue; }
                float fin = 1 - age / 2f;
                if (age < .3f) lueur(c, w.x, w.y, 70, PAL[1], .5f * (1 - age / .3f));
                for (int i2 = 0; i2 < w.rang.length; i2++) {
                    if (w.rang[i2] < 0) continue;
                    float local = age - w.rang[i2] * .09f;
                    int de = w.parent[i2];
                    if (de >= 0 && local > -.09f && local < .12f) {
                        trait.setStrokeWidth(2.2f); trait.setColor(couleur(PAL[1], .8f * fin));
                        float u = Math.min(1, (local + .09f) / .09f);
                        c.drawLine(nx[de], ny[de], nx[de] + (nx[i2] - nx[de]) * u, ny[de] + (ny[i2] - ny[de]) * u, trait); }
                    if (local >= 0 && local < .45f) { float f = (1 - local / .45f) * fin;
                        lueur(c, nx[i2], ny[i2], 28, PAL[1], .5f * f);
                        point(c, nx[i2], ny[i2], 4.5f, new int[]{240, 253, 255}, .9f * f, 0); }
                }
            }
            c.restore();
        }

        /* ------------------------------------------------------------ lot 33 : les étoiles filantes */

        /** le même tirage que le rendu de référence (mulberry32), pour que l'aperçu et le téléphone se ressemblent */
        private float[] tirage(int graine, int n) {
            int a = graine; float[] out = new float[n];
            for (int i = 0; i < n; i++) { a += 0x6D2B79F5; int t = (a ^ (a >>> 15)) * (1 | a); t = (t + ((t ^ (t >>> 7)) * (61 | t))) ^ t; out[i] = (float) (((t ^ (t >>> 14)) & 0xffffffffL) / 4294967296.0); }
            return out;
        }

        private void filantes(Canvas c, float t, float chx, float chy) {
            float per = 6.5f; int s0 = (int) Math.floor(t / per);
            for (int s = s0 - 1; s <= s0; s++) {
                float[] r = tirage(9000 + s * 7919, 24); int k2 = 0;
                if (r[k2++] > .72f) continue;
                float t0 = s * per + r[k2++] * (per - 1.4f), dur = .9f + r[k2++] * .5f, u = (t - t0) / dur;
                if (u < 0 || u > 1) continue;
                int sens = r[k2++] < .5f ? 1 : -1; double an = Math.PI / 2 + sens * (.55 + r[k2++] * .4);
                float D = 480 + r[k2++] * 260, L = 230 + r[k2++] * 170, ux = (float) Math.cos(an), uy = (float) Math.sin(an), x0 = 0, y0 = 0;
                for (int j = 0; j < 8; j++) { x0 = 90 + r[k2++] * 900; y0 = 170 + r[k2++] * 1500; float mx = x0 + ux * D / 2, my = y0 + uy * D / 2;
                    if (Math.hypot(mx - chx, my - chy) > 330 && Math.hypot(x0 + ux * D - chx, y0 + uy * D - chy) > 260) break; }
                float e = 1 - (1 - u) * (1 - u), hx = x0 + ux * D * e, hy = y0 + uy * D * e, l = L * Math.min(1, u * 2.5f), a = (float) Math.pow(Math.sin(Math.PI * u), .7);
                trait.setShader(new LinearGradient(hx, hy, hx - ux * l, hy - uy * l, new int[]{couleur(new int[]{235, 250, 255}, .85f * a), couleur(PAL[1], .35f * a), couleur(PAL[1], 0)}, new float[]{0, .25f, 1}, Shader.TileMode.CLAMP));
                trait.setStrokeWidth(2.2f); c.drawLine(hx, hy, hx - ux * l, hy - uy * l, trait); trait.setShader(null);
                lueur(c, hx, hy, 26, PAL[1], .4f * a); point(c, hx, hy, 2.1f, new int[]{245, 253, 255}, a, 0);
            }
        }

        /* ------------------------------------------------------------ petits outils de dessin */

        private int couleur(int[] c, float a) { return Color.argb(Math.max(0, Math.min(255, Math.round(a * 255))), c[0], c[1], c[2]); }

        private int[] melange(int[] a, int[] b, float t) { return new int[]{Math.round(a[0] + (b[0] - a[0]) * t), Math.round(a[1] + (b[1] - a[1]) * t), Math.round(a[2] + (b[2] - a[2]) * t)}; }

        private void preparePinceaux() {
            int n = 128; lueur = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(lueur); Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setShader(new RadialGradient(n / 2f, n / 2f, n / 2f, new int[]{Color.WHITE, Color.argb(115, 255, 255, 255), Color.TRANSPARENT}, new float[]{0, .45f, 1}, Shader.TileMode.CLAMP));
            cv.drawCircle(n / 2f, n / 2f, n / 2f, p);
            etoile = new Path(); float L = 3.4f, q = .32f;
            etoile.moveTo(0, -L); etoile.quadTo(q, -q, L, 0); etoile.quadTo(q, q, 0, L); etoile.quadTo(-q, q, -L, 0); etoile.quadTo(-q, -q, 0, -L); etoile.close();
        }

        private void lueur(Canvas c, float x, float y, float r, int[] col, float a) {
            if (a <= .004f || r <= 0) return;
            int cle = (col[0] << 16) | (col[1] << 8) | col[2];
            Paint p = lueurs.get(cle);
            if (p == null) { p = new Paint(Paint.FILTER_BITMAP_FLAG); p.setColorFilter(new PorterDuffColorFilter(Color.rgb(col[0], col[1], col[2]), PorterDuff.Mode.SRC_IN)); lueurs.put(cle, p); }
            p.setAlpha(Math.max(0, Math.min(255, Math.round(a * 255))));
            rect.set(x - r, y - r, x + r, y + r);
            c.drawBitmap(lueur, null, rect, p);
        }

        private void point(Canvas c, float x, float y, float r, int[] col, float a, float halo) {
            if (a <= .004f) return;
            if (halo > 0) lueur(c, x, y, r * halo, col, a * .32f);
            plein.setColor(couleur(col, a));
            c.drawCircle(x, y, r, plein);
        }

        private void liens(Canvas c, float[] x, float[] y, float maxD, int[] col, float la, float w) {
            trait.setStrokeWidth(w);
            float m2 = maxD * maxD;
            for (int i = 0; i < x.length; i++) for (int j = i + 1; j < x.length; j++) {
                float ddx = x[i] - x[j], ddy = y[i] - y[j], d2 = ddx * ddx + ddy * ddy;
                if (d2 < m2) { float d = (float) Math.sqrt(d2); trait.setColor(couleur(col, la * (1 - d / maxD))); c.drawLine(x[i], y[i], x[j], y[j], trait); }
            }
        }

        private void etincelle(Canvas c, float x, float y, float r, float a) {
            lueur(c, x, y, r * 7, PAL[5], .22f * a);
            plein.setColor(couleur(PAL[6], .9f * a));
            c.save(); c.translate(x, y); c.scale(r, r); c.drawPath(etoile, plein); c.restore();
            point(c, x, y, r * .62f, new int[]{255, 244, 220}, a, 0);
        }

        private void influx(Canvas c, float ax, float ay, float qx, float qy, float bx, float by, float u, int[] col, float a, boolean rev, float z) {
            if (a <= .01f) return;
            for (int j = 7; j >= 0; j--) {
                float v = rev ? 1 - (u - j * .018f) : u - j * .018f;
                if (v < 0 || v > 1) continue;
                float w = 1 - v, x = w * w * ax + 2 * w * v * qx + v * v * bx, y = w * w * ay + 2 * w * v * qy + v * v * by, f = 1 - j / 8f;
                point(c, x, y, (.8f + 2.2f * f) * z, col, a * f, 0);
            }
            float v = rev ? 1 - u : u, w = 1 - v;
            lueur(c, w * w * ax + 2 * w * v * qx + v * v * bx, w * w * ay + 2 * w * v * qy + v * v * by, 16 * z, col, .45f * a);
        }

        /* ------------------------------------------------------------ vidéo (lot 29), sans scène */

        private void prepareVideo(SurfaceHolder holder) {
            File f = fichier(NestorFond.this);
            if (holder == null || !f.exists()) return;
            try {
                pret = false;
                mp = new MediaPlayer();
                mp.setSurface(holder.getSurface());
                mp.setDataSource(f.getAbsolutePath());
                mp.setLooping(true);
                mp.setVolume(0f, 0f);
                mp.setOnPreparedListener(p -> {
                    pret = true;
                    try {
                        p.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING);
                        if (visible || isVisible()) p.start();
                    } catch (Exception ignored) {}
                });
                mp.setOnErrorListener((p, quoi, extra) -> { libereVideo(); return true; });
                charge = f.lastModified();
                mp.prepareAsync();
            } catch (Exception e) {
                libereVideo();
            }
        }

        private void libereVideo() {
            pret = false;
            if (mp == null) return;
            try { mp.stop(); } catch (Exception ignored) {}
            try { mp.release(); } catch (Exception ignored) {}
            mp = null;
        }
    }
}
