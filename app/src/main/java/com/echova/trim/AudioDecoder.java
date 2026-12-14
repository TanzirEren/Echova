package com.echova.trim;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.util.Arrays;

/** Decodes the first audio track of any audio/video file to 16-bit PCM (1 or 2 channels). */
public final class AudioDecoder {
    private AudioDecoder() {}

    public static class Result {
        public short[] data;
        public int sampleRate;
        public int channels;
        public boolean truncated;
    }

    public interface Progress { void onProgress(int pct); }

    private static class Buf {
        short[] a = new short[1 << 20];
        int n = 0;
        void add(short[] s, int len) {
            if (n + len > a.length) {
                long cap = Math.max((long) a.length * 2, (long) n + len);
                a = Arrays.copyOf(a, (int) Math.min(cap, Integer.MAX_VALUE - 16));
            }
            System.arraycopy(s, 0, a, n, len);
            n += len;
        }
    }

    public static Result decode(String path, int maxSeconds, Progress progress) throws IOException {
        MediaExtractor ex = new MediaExtractor();
        MediaCodec codec = null;
        try {
            ex.setDataSource(path);
            int track = -1;
            MediaFormat fmt = null;
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat f = ex.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) { track = i; fmt = f; break; }
            }
            if (track < 0) throw new IOException("No audio track found in this file.");
            ex.selectTrack(track);
            String mime = fmt.getString(MediaFormat.KEY_MIME);
            long durationUs = fmt.containsKey(MediaFormat.KEY_DURATION) ? fmt.getLong(MediaFormat.KEY_DURATION) : 0;
            int sr = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE);
            int ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT);

            codec = MediaCodec.createDecoderByType(mime);
            codec.configure(fmt, null, null, 0);
            codec.start();

            Buf out = new Buf();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inDone = false, outDone = false, truncated = false;
            short[] tmp = new short[8192];
            int lastPct = -1;

            while (!outDone) {
                if (!inDone) {
                    int ii = codec.dequeueInputBuffer(10000);
                    if (ii >= 0) {
                        ByteBuffer ib = codec.getInputBuffer(ii);
                        int n = ib == null ? -1 : ex.readSampleData(ib, 0);
                        if (n < 0) {
                            codec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inDone = true;
                        } else {
                            long t = ex.getSampleTime();
                            codec.queueInputBuffer(ii, 0, n, t, 0);
                            ex.advance();
                            if (progress != null && durationUs > 0) {
                                int pct = (int) Math.min(99, 100L * t / durationUs);
                                if (pct != lastPct) { lastPct = pct; progress.onProgress(pct); }
                            }
                        }
                    }
                }
                int oi = codec.dequeueOutputBuffer(info, 10000);
                if (oi >= 0) {
                    if (info.size > 0) {
                        ByteBuffer ob = codec.getOutputBuffer(oi);
                        if (ob != null) {
                            ob.position(info.offset);
                            ob.limit(info.offset + info.size);
                            ShortBuffer sb = ob.order(ByteOrder.nativeOrder()).asShortBuffer();
                            if (ch <= 2) {
                                while (sb.remaining() > 0) {
                                    int n = Math.min(sb.remaining(), tmp.length);
                                    sb.get(tmp, 0, n);
                                    out.add(tmp, n);
                                }
                            } else {
                                // more than 2 channels: keep first two
                                short[] two = new short[2];
                                while (sb.remaining() >= ch) {
                                    two[0] = sb.get();
                                    two[1] = sb.get();
                                    for (int k = 2; k < ch; k++) sb.get();
                                    out.add(two, 2);
                                }
                            }
                        }
                    }
                    codec.releaseOutputBuffer(oi, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outDone = true;
                    int outCh = Math.min(ch, 2);
                    if (out.n >= (long) maxSeconds * sr * outCh) { truncated = true; outDone = true; }
                } else if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat nf = codec.getOutputFormat();
                    if (nf.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sr = nf.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    if (nf.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) ch = nf.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                }
            }

            Result r = new Result();
            r.channels = Math.min(ch, 2);
            r.sampleRate = sr;
            int len = out.n - (out.n % r.channels);
            r.data = Arrays.copyOf(out.a, len);
            r.truncated = truncated;
            if (r.data.length == 0) throw new IOException("Could not decode any audio from this file.");
            return r;
        } catch (IllegalStateException | IllegalArgumentException e) {
            throw new IOException("This file format is not supported on your phone.");
        } finally {
            try { if (codec != null) { codec.stop(); codec.release(); } } catch (Exception ignored) { }
            ex.release();
        }
    }
}
