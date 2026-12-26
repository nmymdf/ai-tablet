package app.xiaobao;

import java.util.ArrayList;
import java.util.List;

/**
 * Knows how the people of this house say the name: compares the last second and a half with the
 * examples they gave. Only a few numbers per moment are kept, never the sound itself.
 */
public final class Name {
    static final int HOP = 320, F = 512, MEL = 26, C = 13, D = C * 2;      // 20 ms steps
    private static final int[] from = new int[MEL], to = new int[MEL];
    private static final float[][] bank = new float[MEL][F / 2 + 1], dct = new float[C][MEL]; private static final float[] win = new float[F];
    static {
        double lo = mel(120), hi = mel(6000);
        for (int m = 0; m < MEL; m++) {
            double a = hz(lo + (hi - lo) * m / (MEL + 1)), b = hz(lo + (hi - lo) * (m + 1) / (MEL + 1)), c = hz(lo + (hi - lo) * (m + 2) / (MEL + 1));
            for (int k = 0; k <= F / 2; k++) { double f = k * 16000.0 / F; bank[m][k] = (float) Math.max(0, Math.min((f - a) / (b - a), (c - f) / (c - b))); if (bank[m][k] > 0) { if (to[m] == 0) from[m] = k; to[m] = k + 1; } }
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
        fft(re, im, false); float[] l = new float[MEL];
        for (int m = 0; m < MEL; m++) { float s = 0; float[] b = bank[m]; for (int k = from[m]; k < to[m]; k++) s += b[k] * (re[k] * re[k] + im[k] * im[k]); l[m] = (float) Math.log(s + 1e-5f); }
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
        float[][] h = new float[(n + 1) / 2][]; for (int i = 0; i < h.length; i++) h[i] = o[i * 2];      // the tablet is slow: every 40 ms will do
        return h;
    }
    /** How different two pieces are; small is alike. */
    static float dist(float[][] a, float[][] b) {
        int n = a.length, m = b.length; if (n > 1.8 * m || m > 1.8 * n) return 99;
        float[] p = new float[m + 1], q = new float[m + 1]; java.util.Arrays.fill(p, 1e9f); p[0] = 0;
        for (int i = 1; i <= n; i++) {
            java.util.Arrays.fill(q, 1e9f); int mid = i * m / n, w = Math.max(3, m / 4);
            for (int j = Math.max(1, mid - w); j <= Math.min(m, mid + w); j++) {
                float d = 0; float[] x = a[i - 1], y = b[j - 1]; for (int c = 0; c < D; c++) { float v = x[c] - y[c]; d += v * v; }
                d = (float) Math.sqrt(d); q[j] = Math.min(p[j - 1] + 2 * d, Math.min(p[j], q[j - 1]) + d);
            }
            float[] t = p; p = q; q = t;
        }
        return p[m] / (n + m);
    }

    public static float apart(float[][] a, float[][] b) { return dist(a, b); }
    /** One way of saying one name: the examples, and how alike they are among themselves. */
    private static final class Set { String word; List<float[][]> ex; float limit; }
    private final List<Set> sets = new ArrayList<>(); public float factor = 1.04f;
    private final float[][] ring = new float[128][C + 1]; private int n = 0, last = -99, on = -1; private float base = -90;
    /** The best comparison of the last piece, 1 = just as different as his own examples are. */
    public float score = 99;
    public String word = "";
    public void clear() { sets.clear(); }
    public void teach(String word, List<float[][]> l) {
        if (l.size() < 3) return;
        // how much the examples differ among themselves says how strict to be
        float[] near = new float[l.size()];
        for (int i = 0; i < near.length; i++) { near[i] = 99; for (int j = 0; j < near.length; j++) if (i != j) near[i] = Math.min(near[i], dist(l.get(i), l.get(j))); }
        java.util.Arrays.sort(near); Set s = new Set(); s.word = word; s.ex = l; s.limit = near[near.length / 2]; sets.add(s);
    }

    /** Any multiple of 20 ms; true when it was the name. */
    public boolean feed(short[] x) {
        score = 99; if (sets.isEmpty()) return false;
        for (int i = 0; i + HOP <= x.length; i += HOP) {
            shift(x, i); float[] f = ring[n % 128]; frame(f); n++;
            base = f[C] < base ? base + (f[C] - base) * 0.2f : base + 0.02f; if (n < 10) base = f[C];
            if (f[C] > base + 6) { if (n - last > 16) on = n; last = n; }
            int quiet = n - last;
            if (on < 0 || quiet > 7 || n - on < 16 || (n % 8 != 0 && quiet != 6)) continue;
            // the name lies at the end of what was heard, or it began when the speaking began
            for (Set s : sets) for (float[][] e : s.ex) for (int v = 0; v < 4; v++) {
                int size = e.length * 2, len = v == 3 ? size : Math.round(size * (0.82f + 0.18f * v)), z = Math.min(n, v < 3 ? last + 2 : on + len), a = v < 3 ? z - len : on - 3;
                if (a < 0 || z - a < 16 || n - a > 126) continue;
                float[][] w = new float[z - a][]; for (int q = a; q < z; q++) w[q - a] = ring[q % 128];
                float d = dist(norm(w, 0, w.length), e) / s.limit; if (d < score) { score = d; word = s.word; }
            }
        }
        if (score < factor) { on = -1; last = n - 99; return true; }
        return false;
    }

    // ---- plain radix-2 Fourier transform
    private static final java.util.HashMap<Integer, float[]> T = new java.util.HashMap<>();
    static void fft(float[] a, float[] b, boolean back) {
        int n = a.length; float[] w;
        synchronized (T) { w = T.get(n); if (w == null) { w = new float[n]; for (int i = 0; i < n / 2; i++) { w[2 * i] = (float) Math.cos(2 * Math.PI * i / n); w[2 * i + 1] = (float) -Math.sin(2 * Math.PI * i / n); } T.put(n, w); } }
        for (int i = 1, j = 0; i < n; i++) { int bit = n >> 1; for (; (j & bit) != 0; bit >>= 1) j ^= bit; j ^= bit; if (i < j) { float t = a[i]; a[i] = a[j]; a[j] = t; t = b[i]; b[i] = b[j]; b[j] = t; } }
        for (int len = 2; len <= n; len <<= 1) {
            int h = len / 2, st = n / len;
            for (int i = 0; i < n; i += len) for (int k = 0; k < h; k++) {
                float wr = w[2 * k * st], wi = back ? -w[2 * k * st + 1] : w[2 * k * st + 1];
                int p = i + k, q = p + h; float xr = a[q] * wr - b[q] * wi, xi = a[q] * wi + b[q] * wr;
                a[q] = a[p] - xr; b[q] = b[p] - xi; a[p] += xr; b[p] += xi;
            }
        }
        if (back) for (int i = 0; i < n; i++) { a[i] /= n; b[i] /= n; }
    }
}
