package com.echova.trim;

/**
 * On-device enhancement (no AI model, no internet):
 *  - CLEAN: removes rumble (high-pass), soft noise gate, loudness normalise
 *  - SFX focus: additionally attenuates centre-panned content (usually voice / lead vocals)
 *    so that wide / side effects stand out more.
 */
public final class Enhancer {
    public static final int ORIGINAL = 0, CLEAN = 1, SFX = 2;

    private Enhancer() {}

    public static short[] process(short[] in, int sr, int ch, int mode, float strength) {
        if (mode == ORIGINAL || in == null || in.length == 0) return in;
        final int frames = in.length / ch;
        final float k = Math.max(0f, Math.min(1f, strength));

        int pk = 0;
        for (short v : in) { int a = Math.abs((int) v); if (a > pk) pk = a; }
        float peakIn = pk / 32768f;
        if (peakIn < 1e-4f) return in;

        double fc = mode == SFX ? (ch == 2 ? 110 : 160) : 60;
        double w0 = 2 * Math.PI * fc / sr, cs = Math.cos(w0), al = Math.sin(w0) / (2 * 0.7071);
        double a0 = 1 + al;
        final float b0 = (float) (((1 + cs) / 2) / a0), b1 = (float) (-(1 + cs) / a0), b2 = b0;
        final float a1 = (float) (-2 * cs / a0), a2 = (float) ((1 - al) / a0);

        float[] x1 = new float[ch], x2 = new float[ch], y1 = new float[ch], y2 = new float[ch];
        float thr = peakIn * (0.015f + 0.07f * k);
        float floorG = mode == SFX ? 1f - 0.88f * k : 1f - 0.6f * k;
        float rel = (float) Math.exp(-1.0 / (0.08 * sr));
        float sm = (float) (1.0 - Math.exp(-1.0 / (0.008 * sr)));
        float centerKeep = 1f - 0.92f * k;
        float env = 0f, g = 1f;
        int peakOut = 0;
        short[] out = new short[in.length];
        float[] s = new float[ch];

        for (int i = 0; i < frames; i++) {
            int base = i * ch;
            for (int c = 0; c < ch; c++) s[c] = in[base + c] / 32768f;
            if (mode == SFX && ch == 2) {
                float m = (s[0] + s[1]) * 0.5f, sd = (s[0] - s[1]) * 0.5f;
                m *= centerKeep;
                s[0] = m + sd;
                s[1] = m - sd;
            }
            float lvl = 0f;
            for (int c = 0; c < ch; c++) {
                float x = s[c];
                float y = b0 * x + b1 * x1[c] + b2 * x2[c] - a1 * y1[c] - a2 * y2[c];
                x2[c] = x1[c]; x1[c] = x; y2[c] = y1[c]; y1[c] = y;
                s[c] = y;
                float a = Math.abs(y);
                if (a > lvl) lvl = a;
            }
            env = lvl > env ? lvl : env * rel;
            float target = env < thr ? floorG : 1f;
            g += (target - g) * sm;
            for (int c = 0; c < ch; c++) {
                int q = Math.round(s[c] * g * 32767f);
                if (q > 32767) q = 32767; else if (q < -32768) q = -32768;
                out[base + c] = (short) q;
                int a = Math.abs(q);
                if (a > peakOut) peakOut = a;
            }
        }

        if (peakOut > 0) {
            float scale = Math.min(12f, 0.89f * 32767f / peakOut);
            for (int i = 0; i < out.length; i++) {
                int q = Math.round(out[i] * scale);
                if (q > 32767) q = 32767; else if (q < -32768) q = -32768;
                out[i] = (short) q;
            }
        }
        return out;
    }
}
