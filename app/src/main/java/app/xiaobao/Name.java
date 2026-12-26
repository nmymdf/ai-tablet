package app.xiaobao;

import java.util.ArrayList;
import java.util.List;

/**
 * Knows how the people of this house say the name: compares the last second and a half with the
 * examples they gave. Only a few numbers per moment are kept, never the sound itself.
 */
public final class Name {
    static final int HOP = 320, F = 512, MEL = 26, C = 13, D = C * 2;      // 20 ms steps
    private static final float[][] bank = new float[MEL][F / 2 + 1], dct = new float[C][MEL]; private static final float[] win = new float[F];
    static {
        double lo = mel(120), hi = mel(6000);
        for (int m = 0; m < MEL; m++) {
            double a = hz(lo + (hi - lo) * m / (MEL + 1)), b = hz(lo + (hi - lo) * (m + 1) / (MEL + 1)), c = hz(lo + (hi - lo) * (m + 2) / (MEL + 1));
            for (int k = 0; k <= F / 2; k++) { double f = k * 16000.0 / F; bank[m][k] = (float) Math.max(0, Math.min((f - a) / (b - a), (c - f) / (c - b))); }
        }
        for (int i = 0; i < C; i++) for (int m = 0; m < MEL; m++) dct[i][m] = (float) (Math.cos(Math.PI * (i + 1) * (m + 0.5) / MEL) * Math.sqrt(2.0 / MEL) * (1 + 6 * Math.sin(Math.PI * (i + 1) / 22)) / 4);
        for (int i = 0; i < F; i++) win[i] = (float) (0.54 - 0.46 * Math.cos(2 * Math.PI * i / F));
    }
    private static double mel(double f) { return 1127 * Math.log(1 + f / 700); }
    private static double hz(double m) { return 700 * (Math.exp(m / 1127) - 1); }

    private final float[] tail = new float[F]; private final float[] re = new float[F], im = new float[F];
    /** C numbers and the loudness for every 20 ms. */
    private void frame(float[] out) {
        double e = 0; for (int i = 0; i < F; i++) { re[i] = (tail[i] - (i > 0 ? 0.95f * tail[i - 1] : 0)) * win[i]; im[i] = 0; e += tail[i] * tail[i]; }
        Echo.fft(re, im, false); float[] l = new float[MEL];
        for (int m = 0; m < MEL; m++) { float s = 0; float[] b = bank[m]; for (int k = 1; k <= F / 2; k++) if (b[k] > 0) s += b[k] * (re[k] * re[k] + im[k] * im[k]); l[m] = (float) Math.log(s + 1e-5f); }
        for (int i = 0; i < C; i++) { float s = 0; for (int m = 0; m < MEL; m++) s += dct[i][m] * l[m]; out[i] = s; }
        out[C] = (float) (10 * Math.log10(e / F + 1e-9));
    }
    /** Of a whole recording. */
    public static float[][] features(short[] x) {
        Name n = new Name(); List<float[]> o = new ArrayList<>();
        for (int i = 0; i + HOP <= x.length; i += HOP) { n.shift(x, i); float[] f = new float[C + 1]; n.frame(f); o.add(f); }
        return o.toArray(new float[0][]);
    }
    private void shift(short[] x, int at) { System.arraycopy(tail, HOP, tail, 0, F - HOP); for (int i = 0; i < HOP; i++) tail[F - HOP + i] = x[at + i] / 32768f; }

    /** The loud part of an example, ready for comparing; null when there is no clear one. */
    public static float[][] example(short[] x) {
        float[][] f = features(x); if (f.length < 20) return null;
        float[] e = new float[f.length]; for (int i = 0; i < e.length; i++) e[i] = f[i][C];
        float[] s = e.clone(); java.util.Arrays.sort(s); float base = s[s.length / 10], top = s[s.length - 3]; if (top - base < 8) return null;
        float on = base + Math.max(5, (top - base) * 0.35f); int a = -1, z = -1, run = 0;
        // the last stretch of speech; gaps up to 0.3 s belong to it
        for (int i = 0; i < e.length; i++) if (e[i] > on) { if (a < 0 || i - z > 16) { if (a >= 0 && z - a >= 18) break; a = i; } z = i; }
        if (a < 0 || z - a < 18 || z - a > 100) return null;
        a = Math.max(0, a - 2); z = Math.min(e.length - 1, z + 2);
        return norm(f, a, z + 1);
    }
    private static float[][] norm(float[][] f, int a, int z) {
        float[] m = new float[C]; int n = z - a; float[][] o = new float[n][D];
        for (int i = a; i < z; i++) for (int c = 0; c < C; c++) m[c] += f[i][c] / n;
        for (int i = 0; i < n; i++) for (int c = 0; c < C; c++) o[i][c] = f[a + i][c] - m[c];
        for (int i = 0; i < n; i++) { float[] p = o[Math.max(0, i - 2)], q = o[Math.min(n - 1, i + 2)]; for (int c = 0; c < C; c++) o[i][C + c] = (q[c] - p[c]) * 0.8f; }
        return o;
    }
    /** How different two pieces are; small is alike. */
    static float dist(float[][] a, float[][] b) {
        int n = a.length, m = b.length; if (n > 1.8 * m || m > 1.8 * n) return 99;
        float[] p = new float[m + 1], q = new float[m + 1]; java.util.Arrays.fill(p, 1e9f); p[0] = 0;
        for (int i = 1; i <= n; i++) {
            java.util.Arrays.fill(q, 1e9f); int mid = i * m / n, w = Math.max(6, m / 4);
            for (int j = Math.max(1, mid - w); j <= Math.min(m, mid + w); j++) {
                float d = 0; float[] x = a[i - 1], y = b[j - 1]; for (int c = 0; c < D; c++) { float v = x[c] - y[c]; d += v * v; }
                d = (float) Math.sqrt(d); q[j] = Math.min(p[j - 1] + 2 * d, Math.min(p[j], q[j - 1]) + d);
            }
            float[] t = p; p = q; q = t;
        }
        return p[m] / (n + m);
    }

    public static float apart(float[][] a, float[][] b) { return dist(a, b); }
    private final List<float[][]> ex = new ArrayList<>(); private float limit = 0; public float factor = 1.0f;
    private final float[][] ring = new float[128][C + 1]; private int n = 0, last = -99, on = -1; private float base = -90;
    public float score = 99;
    public void teach(List<float[][]> l) {
        ex.clear(); ex.addAll(l); if (l.size() < 3) { limit = 0; return; }
        // how much the examples differ among themselves says how strict to be
        float[] near = new float[l.size()];
        for (int i = 0; i < near.length; i++) { near[i] = 99; for (int j = 0; j < near.length; j++) if (i != j) near[i] = Math.min(near[i], dist(l.get(i), l.get(j))); }
        java.util.Arrays.sort(near); limit = near[near.length / 2];
    }
    public boolean ready() { return limit > 0; }
    public float limit() { return limit * factor; }

    /** Any multiple of 20 ms; true when it was the name. */
    public boolean feed(short[] x) {
        boolean hit = false; score = 99;
        for (int i = 0; i + HOP <= x.length; i += HOP) {
            shift(x, i); float[] f = ring[n % 128]; frame(f); n++;
            base = f[C] < base ? base + (f[C] - base) * 0.2f : base + 0.02f; if (n < 10) base = f[C];
            boolean s = f[C] > base + 6;
            if (s) { if (n - last > 16) on = n; last = n; }
            if (ex.isEmpty() || limit <= 0 || on < 0 || n % 4 != 0 || n - last > 10 || n - on < 16) continue;
            // the name lies at the end of what was heard, or it began when the speaking began
            for (float[][] e : ex) for (int back = 0; back < 2; back++) for (int k = -1; k <= 1; k++) {
                int len = Math.round(e.length * (1 + 0.18f * k)), z = back == 0 ? last + 2 : Math.min(n, on + len), a = back == 0 ? z - len : on - 3; if (back == 1 && k != 0) continue;
                if (z > n) z = n; if (a < 0 || z - a < 16 || n - a > 126) continue;
                float[][] w = new float[z - a][]; for (int q = a; q < z; q++) w[q - a] = ring[q % 128];
                float d = dist(norm(w, 0, w.length), e); if (d < score) score = d;
            }
        }
        if (score < limit()) { hit = true; on = -1; last = n - 99; }
        return hit;
    }
}
