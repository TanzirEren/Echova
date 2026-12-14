package com.echova.trim;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import androidx.core.content.ContextCompat;

/** Zoomable waveform with two draggable trim handles and a playhead. */
public class WaveformView extends View {
    public interface Listener {
        void onSelection(long start, long end);
        void onSeek(long frame);
    }

    private static final int STRIDE = 128;

    private Listener listener;
    private float[] peaks;
    private long total = 0;
    private int sr = 44100;
    private double viewStart = 0, viewLen = 1;
    private long selS = 0, selE = 0, playhead = 0;

    private final Paint barP = new Paint(Paint.ANTI_ALIAS_FLAG), dimP = new Paint(Paint.ANTI_ALIAS_FLAG),
            selP = new Paint(), handleP = new Paint(Paint.ANTI_ALIAS_FLAG), knobP = new Paint(Paint.ANTI_ALIAS_FLAG),
            ringP = new Paint(Paint.ANTI_ALIAS_FLAG), headP = new Paint(Paint.ANTI_ALIAS_FLAG), txtP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final float dp;
    private final ScaleGestureDetector scaler;
    private int drag = 0; // 1 start, 2 end, 3 pan
    private float lastX, downX;
    private boolean moved;

    public WaveformView(Context c, AttributeSet a) {
        super(c, a);
        dp = getResources().getDisplayMetrics().density;
        int accent = ContextCompat.getColor(c, R.color.clay_accent);
        barP.setColor(accent);
        dimP.setColor(ContextCompat.getColor(c, R.color.clay_wave_dim));
        selP.setColor(accent);
        selP.setAlpha(34);
        handleP.setColor(ContextCompat.getColor(c, R.color.clay_accent_dark));
        knobP.setColor(0xFFFFFFFF);
        ringP.setColor(accent);
        ringP.setStyle(Paint.Style.STROKE);
        ringP.setStrokeWidth(3 * dp);
        headP.setColor(ContextCompat.getColor(c, R.color.clay_peach_dark));
        headP.setStrokeWidth(2.5f * dp);
        txtP.setColor(ContextCompat.getColor(c, R.color.clay_text_soft));
        txtP.setTextSize(13 * dp);
        txtP.setTextAlign(Paint.Align.CENTER);
        scaler = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector d) {
                if (total <= 0 || getWidth() == 0) return true;
                float focus = d.getFocusX();
                double frameAt = viewStart + focus / getWidth() * viewLen;
                viewLen = viewLen / d.getScaleFactor();
                viewStart = frameAt - focus / getWidth() * viewLen;
                clampView();
                invalidate();
                return true;
            }
        });
    }

    public void setListener(Listener l) { listener = l; }

    public static float[] buildPeaks(short[] d, int ch) {
        int frames = d.length / ch;
        int n = (frames + STRIDE - 1) / STRIDE;
        float[] p = new float[Math.max(1, n)];
        for (int b = 0; b < n; b++) {
            int from = b * STRIDE * ch;
            int to = Math.min(d.length, from + STRIDE * ch);
            int m = 0;
            for (int i = from; i < to; i++) {
                int a = d[i] < 0 ? -d[i] : d[i];
                if (a > m) m = a;
            }
            p[b] = m / 32768f;
        }
        return p;
    }

    public void init(long totalFrames, int sampleRate) {
        total = totalFrames;
        sr = sampleRate;
        viewStart = 0;
        viewLen = Math.max(1, totalFrames);
        selS = 0;
        selE = totalFrames;
        playhead = 0;
        invalidate();
    }

    public void setPeaks(float[] p) { peaks = p; invalidate(); }

    public void setSelection(long s, long e) { selS = s; selE = e; invalidate(); }
    public long getSelStart() { return selS; }
    public long getSelEnd() { return selE; }
    public void setPlayhead(long f) { playhead = f; invalidate(); }
    public long getPlayhead() { return playhead; }

    public void zoomBy(float factor) {
        if (total <= 0) return;
        double center = viewStart + viewLen / 2;
        viewLen = viewLen / factor;
        viewStart = center - viewLen / 2;
        clampView();
        invalidate();
    }

    public void zoomFit() { viewStart = 0; viewLen = Math.max(1, total); invalidate(); }

    public void zoomToSelection() {
        if (total <= 0 || selE <= selS) return;
        double len = (selE - selS) * 1.3;
        viewLen = len;
        viewStart = selS - (len - (selE - selS)) / 2;
        clampView();
        invalidate();
    }

    private void clampView() {
        double minLen = Math.max(sr / 20.0, 64);
        if (viewLen < minLen) viewLen = minLen;
        if (viewLen > total) viewLen = Math.max(1, total);
        if (viewStart < 0) viewStart = 0;
        if (viewStart > total - viewLen) viewStart = Math.max(0, total - viewLen);
    }

    private float frameToX(long f) { return (float) ((f - viewStart) / viewLen * getWidth()); }

    private long xToFrame(float x) {
        long f = (long) (viewStart + x / Math.max(1, getWidth()) * viewLen);
        return Math.max(0, Math.min(total, f));
    }

    private float peakAmp(long f0, long f1) {
        int n = peaks.length;
        int i0 = (int) Math.max(0, Math.min(n - 1, f0 / STRIDE));
        int i1 = (int) Math.max(i0, Math.min(n - 1, f1 / STRIDE));
        float m = 0;
        for (int i = i0; i <= i1; i++) if (peaks[i] > m) m = peaks[i];
        return m;
    }

    @Override
    protected void onDraw(Canvas cv) {
        int w = getWidth(), h = getHeight();
        if (peaks == null || total <= 0) {
            cv.drawText("Loading waveform…", w / 2f, h / 2f, txtP);
            return;
        }
        float mid = h / 2f, step = 5 * dp, barW = 3 * dp;
        double fpp = viewLen / w;
        for (float x = 0; x < w; x += step) {
            long f0 = (long) (viewStart + x * fpp), f1 = (long) (viewStart + (x + step) * fpp);
            float amp = (float) Math.pow(peakAmp(f0, f1), 0.7);
            float bh = Math.max(3 * dp, amp * h * 0.86f);
            long fc = (f0 + f1) / 2;
            rf.set(x, mid - bh / 2, x + barW, mid + bh / 2);
            cv.drawRoundRect(rf, barW / 2, barW / 2, (fc >= selS && fc <= selE) ? barP : dimP);
        }
        float xs = frameToX(selS), xe = frameToX(selE);
        cv.drawRect(Math.max(0, xs), 0, Math.min(w, xe), h, selP);
        drawHandle(cv, xs, h);
        drawHandle(cv, xe, h);
        if (playhead >= viewStart && playhead <= viewStart + viewLen) {
            float px = frameToX(playhead);
            cv.drawLine(px, 0, px, h, headP);
        }
    }

    private void drawHandle(Canvas cv, float x, int h) {
        if (x < -20 * dp || x > getWidth() + 20 * dp) return;
        rf.set(x - 3 * dp, 0, x + 3 * dp, h);
        cv.drawRoundRect(rf, 3 * dp, 3 * dp, handleP);
        cv.drawCircle(x, h * 0.14f, 10 * dp, knobP);
        cv.drawCircle(x, h * 0.14f, 10 * dp, ringP);
        cv.drawCircle(x, h * 0.86f, 10 * dp, knobP);
        cv.drawCircle(x, h * 0.86f, 10 * dp, ringP);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (total <= 0 || peaks == null) return true;
        scaler.onTouchEvent(e);
        if (scaler.isInProgress() || e.getPointerCount() > 1) { drag = 0; return true; }
        float x = e.getX();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                getParent().requestDisallowInterceptTouchEvent(true);
                float ds = Math.abs(x - frameToX(selS)), de = Math.abs(x - frameToX(selE));
                float slop = 30 * dp;
                if (ds <= de && ds < slop) drag = 1;
                else if (de < slop) drag = 2;
                else drag = 3;
                lastX = downX = x;
                moved = false;
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                long minSel = Math.max(1, sr / 100);
                if (drag == 1) {
                    selS = Math.max(0, Math.min(xToFrame(x), selE - minSel));
                    if (listener != null) listener.onSelection(selS, selE);
                } else if (drag == 2) {
                    selE = Math.min(total, Math.max(xToFrame(x), selS + minSel));
                    if (listener != null) listener.onSelection(selS, selE);
                } else if (drag == 3) {
                    if (Math.abs(x - downX) > 8 * dp) moved = true;
                    viewStart -= (x - lastX) / getWidth() * viewLen;
                    clampView();
                }
                lastX = x;
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_UP:
                if (drag == 3 && !moved) {
                    playhead = xToFrame(x);
                    if (listener != null) listener.onSeek(playhead);
                    invalidate();
                }
                drag = 0;
                return true;
            case MotionEvent.ACTION_CANCEL:
                drag = 0;
                return true;
            default:
                return true;
        }
    }
}
