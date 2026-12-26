package app.xiaobao;

/**
 * Takes the tablet's own loudspeaker out of what its microphone hears, so that a person can be
 * understood while it is talking, and says whether somebody else is speaking.
 * 16 kHz. Plain Java, so that it can also be tried out on a computer.
 */
public final class Echo {
    static final int N = 256, F = 512, H = F / 2 + 1, P = 10;      // 16 ms blocks, 160 ms of room
    private static final int RING = 1 << 17;                       // 8 s of what was played
    private final float[] ring = new float[RING];
    private long written = 0;                                      // samples played since the start

    // ---- what is played
    /** 24 kHz sound on its way to the loudspeaker. */
    public synchronized void played(byte[] b, int off, int len) {
        for (int i = off; i + 1 < off + len; i += 2) {
            float x = (short) ((b[i] & 255) | (b[i + 1] << 8)) / 32768f;
            // 3 samples become 2, softly low-passed
            lp += (x - lp) * 0.85f;
            if (ph == 0) put(lp); else if (ph == 2) put((last + lp) * 0.5f);
            last = lp; ph = (ph + 1) % 3;
        }
    }
    private float lp, last; private int ph;
    private void put(float x) { ring[(int) (written++ & (RING - 1))] = x; }
    public synchronized long total() { return written; }
    private float ref(long i) { return i < 0 || i >= written || i < written - RING ? 0f : ring[(int) (i & (RING - 1))]; }

    // ---- where in it we are
    private long mics = 0, anchor = Long.MIN_VALUE; private int off = 0;
    public int delay = 1600; public boolean locked = false;
    private static final int HIST = 24000, BACK = 11200;            // 1.5 s compared, up to 0.7 s late
    private final float[] hist = new float[HIST]; private int since = 0; private int cand = -1, votes = 0;

    // ---- the room
    private final float[][] Xr = new float[P][H], Xi = new float[P][H];
    private final float[][] Wr = new float[P][H], Wi = new float[P][H], Vr = new float[P][H], Vi = new float[P][H];
    private final float[] pow = new float[H], old = new float[N], leak = new float[H], Er = new float[H], Ei = new float[H];
    private final float[] ola = new float[N], win = new float[F], prevE = new float[N], prevY = new float[N], ns = new float[H];
    private int head = 0; private float fgE = 0, bgE = 0; private int better = 0, worse = 0;
    private volatile float want = 1f; private float gain = 1f; private int swap = 0, votesG = 0;

    private int learned = 0;
    /** It has heard enough of its own voice to know it. */
    public boolean settled() { return learned > 200; }
    public boolean ready() { return locked && sureNow && learned > 80; }
    private volatile boolean fresh = false; private boolean sureNow = false;
    /** The loudspeaker was opened anew: the place has to be found again, the room is still known. */
    public void opened() { fresh = true; }
    /** For the test without a loudspeaker: what was played some time ago. */
    public synchronized float ago(long i) { return ref(i); }
    /** How loud somebody else is compared with what the loudspeaker would leave behind, in the last 100 ms (1 = nobody). */
    public float other = 0;
    /** Loudness of the cleaned sound (0..32768 scale) and of the echo in it. */
    public float level = 0, echo = 0;

    public Echo() {
        for (int i = 0; i < F; i++) win[i] = (float) Math.sqrt(0.5 - 0.5 * Math.cos(2 * Math.PI * i / F));
        for (int k = 0; k < H; k++) { leak[k] = 0.3f; ns[k] = 1f; }
    }

    /** The loudspeaker was turned down to this part of its loudness. */
    public void volume(float g) { want = g; }

    /** Nobody is talking with it: only keeps count of the time. */
    public void skip(int n) { if (!fresh) { mics += n; java.util.Arrays.fill(hist, 0f); } }

    private final float[] d = new float[N], x = new float[F], re = new float[F], im = new float[F], y1 = new float[N], y2 = new float[N], e1 = new float[N], e2 = new float[N];
    private double sE, sR, sY; private int sN;
    private final float[] inQ = new float[N * 16], outQ = new float[N * 24]; private int inN = 0, outN = 0;

    /**
     * One piece from the microphone, cleaned; the answer comes a few hundredths of a second late.
     * @param pos how much had been played (16 kHz samples) when it was recorded, or -1 when the loudspeaker is off
     */
    public void clean(short[] mic, short[] out, long pos) {
        int n = mic.length; mics += n;
        if (fresh) { fresh = false; java.util.Arrays.fill(hist, 0f); inN = 0; anchor = Long.MIN_VALUE; off = 0; sureNow = false; votes = 0; since = 0; }
        if (pos >= 0) {
            long a = pos - mics;
            if (anchor == Long.MIN_VALUE) anchor = a;
            else if (Math.abs(a - anchor) > 1920) { if (++off > 3) { anchor = a; off = 0; votes = 0; since = 0; sureNow = false; } } else off = 0;
        }
        long end = anchor == Long.MIN_VALUE ? -1 : mics + anchor;
        System.arraycopy(hist, n, hist, 0, HIST - n);
        for (int i = 0; i < n; i++) hist[HIST - n + i] = mic[i] / 32768f;
        since += n;
        if (end > 0 && since >= (sureNow ? 24000 : 4800)) { since = 0; align(end); }
        for (int i = 0; i < n; i++) inQ[inN++] = mic[i] / 32768f;
        sE = sR = sY = 0; sN = 0;
        int use = 0;
        while (inN - use >= N) {
            long first = end < 0 ? -1 : end - (inN - use) - delay;          // played sample that belongs to the first one of this block
            System.arraycopy(inQ, use, d, 0, N); step(first); use += N;
        }
        System.arraycopy(inQ, use, inQ, 0, inN - use); inN -= use;
        int have = Math.min(n, outN);
        for (int i = 0; i < n; i++) { float v = i < n - have ? 0 : outQ[i - (n - have)]; out[i] = (short) Math.max(-32768, Math.min(32767, Math.round(v * 32767f))); }
        System.arraycopy(outQ, have, outQ, 0, outN - have); outN -= have;
        if (sN > 0) {
            level = (float) Math.sqrt(sE / sN) * 2048f; echo = (float) Math.sqrt(sR / sN) * 2048f;
            other = (float) Math.sqrt(sE / Math.max(1e-12, sR));
        }
    }

    private void step(long first) {
        for (int i = 0; i < N; i++) { x[i] = old[i]; float v = first < 0 ? 0 : pull(first + i + 64); x[N + i] = v; old[i] = v; }
        head = (head + P - 1) % P;
        System.arraycopy(x, 0, re, 0, F); java.util.Arrays.fill(im, 0); fft(re, im, false);
        float[] ar = Xr[head], ai = Xi[head]; double px = 0;
        for (int k = 0; k < H; k++) { ar[k] = re[k]; ai[k] = im[k]; float q = ar[k] * ar[k] + ai[k] * ai[k]; pow[k] += (q - pow[k]) * 0.1f; px += q; }
        double all = 0; for (int k = 0; k < H; k++) all += pow[k];
        boolean on = all > 1e-3 * H;                                          // something is being played
        filter(Wr, Wi, y1); filter(Vr, Vi, y2);
        // the new loudness is not heard at once: whichever fits what comes in is the one in force
        if (want != gain) {
            float a1 = 0, b1 = 0;
            for (int i = 0; i < N; i++) { float p = d[i] - y1[i] * gain, q = d[i] - y1[i] * want; a1 += p * p; b1 += q * q; }
            if (b1 < a1 * 0.95f) votesG++; else votesG = Math.max(0, votesG - 1);
            if (votesG >= 2 || ++swap > 95) { gain = want; swap = 0; votesG = 0; }
        } else { swap = 0; votesG = 0; }
        float most = Math.max(gain, want); boolean full = gain == 1f && want == 1f;
        if (gain != 1f) for (int i = 0; i < N; i++) { y1[i] *= gain; y2[i] *= gain; }
        float a = 0, b = 0;
        for (int i = 0; i < N; i++) { e1[i] = d[i] - y1[i]; e2[i] = d[i] - y2[i]; a += e1[i] * e1[i]; b += e2[i] * e2[i]; }
        fgE += (a - fgE) * 0.2f; bgE += (b - bgE) * 0.2f;
        if (on && locked && full) {
            learned++;
            // the second filter learns all the time; the first one, which is used, takes over only what has proved better
            java.util.Arrays.fill(re, 0); java.util.Arrays.fill(im, 0);
            System.arraycopy(e2, 0, re, N, N); fft(re, im, false);
            float mu = 0.35f;
            for (int p = 0; p < P; p++) {
                float[] xr = Xr[(head + p) % P], xi = Xi[(head + p) % P], vr = Vr[p], vi = Vi[p];
                for (int k = 0; k < H; k++) {
                    float s = mu / (P * pow[k] + 0.02f);
                    vr[k] += s * (xr[k] * re[k] + xi[k] * im[k]); vi[k] += s * (xr[k] * im[k] - xi[k] * re[k]);
                }
            }
            constrain(turn); turn = (turn + 1) % P;
            if (bgE < fgE * 0.9f) { if (++better > 5) { copy(Vr, Wr); copy(Vi, Wi); fgE = bgE; better = 0; } } else better = 0;
            if (bgE > fgE * 1.6f) { if (++worse > 12) { copy(Wr, Vr); copy(Wi, Vi); bgE = fgE; worse = 0; } } else worse = 0;
        }
        float up = most / gain;
        // what is left of the echo is held down, band by band
        for (int i = 0; i < N; i++) { re[i] = prevE[i] * win[i]; re[N + i] = e1[i] * win[N + i]; im[i] = prevY[i] * win[i]; im[N + i] = y1[i] * up * win[N + i]; prevE[i] = e1[i]; prevY[i] = y1[i] * up; }
        fft(re, im, false);                                                   // two real signals at once
        double me = 0, my = 0, mn = 0;
        for (int k = 0; k < H; k++) {
            int m = (F - k) % F;
            float er = (re[k] + re[m]) / 2, ei = (im[k] - im[m]) / 2, yr = (im[k] + im[m]) / 2, yi = (re[m] - re[k]) / 2;
            float pe = er * er + ei * ei, py = yr * yr + yi * yi;
            tail[k] = Math.max(py, tail[k] * 0.75f);                          // the room goes on for a moment
            sm[k] += (pe - sm[k]) * 0.3f; ty[k] += (tail[k] - ty[k]) * 0.3f;
            if (on && full && ty[k] > 1e-4f) { float q = sm[k] / ty[k]; leak[k] = q < leak[k] ? leak[k] + (q - leak[k]) * 0.05f : Math.min(1f, leak[k] * 1.0025f); }
            ns[k] = sm[k] < ns[k] ? ns[k] + (sm[k] - ns[k]) * 0.2f : ns[k] * 1.002f;
            float r = Math.min(1f, leak[k] * 2f) * tail[k];
            float g = Math.max(0.1f, 1f - r / Math.max(pe, 1e-12f));
            gn[k] += (g - gn[k]) * (g > gn[k] ? 0.6f : 0.5f);
            Er[k] = er * gn[k]; Ei[k] = ei * gn[k];
            if (k >= 10 && k <= 110) { sE += pe; sR += r + 4 * ns[k] + 1e-9; sY += py; sN++; me += pe; my += tail[k]; mn += ns[k]; }
        }
        // a small loudspeaker crackles into all bands at once, most of all when a syllable begins
        if (my > 0) {
            double q = (me - 4 * mn) / my;
            if (on && full && my > 20 * mn) wild = (float) Math.min(0.06, q > wild ? wild * 1.006 + 1e-6 : wild * 0.9988);
            sR += wild * 0.5 * my;
        }
        for (int k = 0; k < H; k++) { re[k] = Er[k]; im[k] = Ei[k]; if (k > 0 && k < F / 2) { re[F - k] = Er[k]; im[F - k] = -Ei[k]; } }
        fft(re, im, true);
        for (int i = 0; i < N; i++) { outQ[outN++] = ola[i] + re[i] * win[i]; ola[i] = re[N + i] * win[N + i]; }
    }
    private final float[] tail = new float[H], sm = new float[H], ty = new float[H], gn = new float[H];
    private int turn = 0; private float wild = 0.004f;
    private synchronized float pull(long i) { return ref(i); }

    private void filter(float[][] wr, float[][] wi, float[] y) {
        java.util.Arrays.fill(re, 0); java.util.Arrays.fill(im, 0);
        for (int p = 0; p < P; p++) {
            float[] xr = Xr[(head + p) % P], xi = Xi[(head + p) % P], a = wr[p], b = wi[p];
            for (int k = 0; k < H; k++) { re[k] += xr[k] * a[k] - xi[k] * b[k]; im[k] += xr[k] * b[k] + xi[k] * a[k]; }
        }
        for (int k = 1; k < F / 2; k++) { re[F - k] = re[k]; im[F - k] = -im[k]; }
        fft(re, im, true); System.arraycopy(re, N, y, 0, N);
    }
    private void constrain(int p) {
        float[] a = Vr[p], b = Vi[p]; java.util.Arrays.fill(re, 0); java.util.Arrays.fill(im, 0);
        for (int k = 0; k < H; k++) { re[k] = a[k]; im[k] = b[k]; if (k > 0 && k < F / 2) { re[F - k] = a[k]; im[F - k] = -b[k]; } }
        fft(re, im, true); for (int i = 0; i < F; i++) { if (i >= N) re[i] = 0; im[i] = 0; }
        fft(re, im, false); for (int k = 0; k < H; k++) { a[k] = re[k]; b[k] = im[k]; }
    }
    private static void copy(float[][] a, float[][] b) { for (int p = 0; p < P; p++) System.arraycopy(a[p], 0, b[p], 0, H); }

    /** How late the microphone hears the loudspeaker: the shift at which the two match best. */
    private void align(long end) {
        int S = 65536; float[] ar = new float[S], ai = new float[S]; double e = 0;
        for (int i = 0; i < HIST; i++) ar[i] = hist[i];
        for (int i = 0; i < HIST + BACK; i++) { float v = pull(end - HIST - BACK + i); ai[i] = v; e += v * v; }
        if (e / (HIST + BACK) < 1e-5) return;
        fft(ar, ai, false);
        float[] br = new float[S], bi = new float[S];
        for (int k = 0; k <= S / 2; k++) {
            int m = (S - k) % S; float mr = (ar[k] + ar[m]) / 2, mi = (ai[k] - ai[m]) / 2, rr = (ai[k] + ai[m]) / 2, ri = (ar[m] - ar[k]) / 2;
            double hz = k * 16000.0 / S; if (hz < 300 || hz > 5000) continue;
            float cr = rr * mr + ri * mi, ci = ri * mr - rr * mi;            // ref * conj(mic)
            float z = (float) Math.pow(cr * cr + ci * ci + 1e-12, -0.35); br[k] = cr * z; bi[k] = ci * z;
            if (k > 0 && k < S / 2) { br[m] = br[k]; bi[m] = -bi[k]; }
        }
        fft(br, bi, true);
        // ref[j + lag] matches mic[j]; lag = BACK - delay
        int at = -1; double top = 0, sum = 0;
        for (int l = 0; l <= BACK + 1600 && l < S; l++) { double v = Math.abs(br[l]); sum += v; if (v > top) { top = v; at = l; } }
        double mean = sum / (BACK + 1600), q = top / mean; int found = BACK - at; boolean near = false;
        if (locked) {                                                        // most likely about where it was before
            double best = 0; int w = at;
            for (int l = Math.max(0, BACK - delay - 1500); l <= Math.min(BACK + 1600, BACK - delay + 1500); l++) { double v = Math.abs(br[l]); if (v > best) { best = v; w = l; } }
            if (best / mean >= 9) { near = true; q = best / mean; found = BACK - w; }
        }
        if (q < 9) return;
        if (Math.abs(found - cand) < 48) votes++; else { cand = found; votes = 1; }
        if (locked && !near ? votes >= 4 : q > 25 || votes >= 2) { if (!sureNow || (votes >= 2 && Math.abs(found - delay) > 60)) delay = found; if (!sureNow) { learned = 0; java.util.Arrays.fill(leak, 0.3f); } locked = true; sureNow = true; }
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
