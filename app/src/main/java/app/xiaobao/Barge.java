package app.xiaobao;

/** Decides, ten times a second, whether somebody is speaking while the tablet talks: first it lowers its voice, and if that person goes on, it stops. */
public final class Barge {
    public static final int NONE = 0, LOWER = 1, BACK = 2, STOP = 3;
    public static final float LOW = 0.3f; static final float TH = 1.7f, TL = 1.5f;
    private final boolean[] v = new boolean[14];
    private int at = 0; private boolean low = false; private int calm = 0;
    public void reset() { java.util.Arrays.fill(v, false); low = false; calm = 0; }
    public int step(boolean ready, float other, float level, float floor, boolean settled) {
        boolean s = ready && other > (low ? TL : TH) && level > floor * 1.3f + 10;
        v[at] = s; at = (at + 1) % v.length;
        int all = 0, last = 0;
        for (int i = 0; i < v.length; i++) if (v[i]) { all++; if ((at - 1 - i + v.length) % v.length < 5) last++; }
        if (all >= (settled ? 4 : 6)) { reset(); return STOP; }
        if (!low && last >= 2) { low = true; calm = 0; return LOWER; }
        if (low) { calm = s ? 0 : calm + 1; if (calm >= 11) { low = false; return BACK; } }
        return NONE;
    }
}
