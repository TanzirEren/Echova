package com.echova.trim;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

/** Plays a frame range of a PCM buffer (optionally looping) with AudioTrack. */
public class ClipPlayer {
    private volatile Object session;
    private volatile AudioTrack track;
    private volatile boolean loop;
    private short[] data;
    private int sr = 44100, ch = 1;
    private volatile int startF, endF;

    public synchronized void setData(short[] d, int sampleRate, int channels) {
        stop();
        data = d; sr = sampleRate; ch = channels;
    }

    public void setLoop(boolean l) { loop = l; }

    public boolean isPlaying() { return session != null; }

    public synchronized void play(int s, int e, boolean lp) {
        stop();
        if (data == null || e <= s) return;
        startF = s; endF = e; loop = lp;
        final Object me = new Object();
        session = me;
        final short[] d = data;
        final int c = ch, rate = sr;
        AudioTrack t;
        try {
            int mask = c == 1 ? AudioFormat.CHANNEL_OUT_MONO : AudioFormat.CHANNEL_OUT_STEREO;
            int min = AudioTrack.getMinBufferSize(rate, mask, AudioFormat.ENCODING_PCM_16BIT);
            t = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setSampleRate(rate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(mask).build())
                    .setBufferSizeInBytes(Math.max(min, rate * c * 2 / 5))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build();
        } catch (Exception ex) {
            session = null;
            return;
        }
        track = t;
        final AudioTrack tt = t;
        final int sF = s, eF = e;
        new Thread(() -> run(tt, d, c, rate, sF, eF, me), "echova-player").start();
    }

    public synchronized void stop() {
        session = null;
        AudioTrack t = track;
        track = null;
        if (t != null) {
            try { t.pause(); t.flush(); } catch (Exception ignored) { }
        }
    }

    public int getPositionFrame() {
        AudioTrack t = track;
        if (t == null || session == null) return startF;
        try {
            long head = t.getPlaybackHeadPosition() & 0xFFFFFFFFL;
            int len = endF - startF;
            if (len <= 0) return startF;
            if (loop) return startF + (int) (head % len);
            return startF + (int) Math.min(head, len - 1L);
        } catch (Exception e) {
            return startF;
        }
    }

    private void run(AudioTrack t, short[] d, int c, int rate, int sF, int eF, Object me) {
        try {
            t.play();
            int chunk = Math.max(1024, rate / 10);
            int pos = sF;
            while (session == me) {
                if (pos >= eF) {
                    if (loop) { pos = sF; continue; }
                    break;
                }
                int n = Math.min(eF - pos, chunk);
                int w = t.write(d, pos * c, n * c);
                if (w <= 0) break;
                pos += w / c;
            }
            if (session == me) {
                long len = eF - sF;
                long deadline = System.currentTimeMillis() + 4000;
                while (session == me && (t.getPlaybackHeadPosition() & 0xFFFFFFFFL) < len
                        && System.currentTimeMillis() < deadline) {
                    Thread.sleep(15);
                }
            }
        } catch (Exception ignored) {
        } finally {
            try { t.stop(); } catch (Exception ignored) { }
            try { t.release(); } catch (Exception ignored) { }
            synchronized (this) { if (session == me) session = null; }
        }
    }
}
