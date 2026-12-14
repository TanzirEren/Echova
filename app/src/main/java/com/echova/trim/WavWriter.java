package com.echova.trim;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;

public final class WavWriter {
    private WavWriter() {}

    public static void write(OutputStream raw, short[] pcm, int sampleRate, int channels) throws IOException {
        OutputStream os = new BufferedOutputStream(raw, 64 * 1024);
        try {
            int dataLen = pcm.length * 2;
            byte[] h = new byte[44];
            put(h, 0, "RIFF"); le32(h, 4, 36 + dataLen); put(h, 8, "WAVE"); put(h, 12, "fmt ");
            le32(h, 16, 16); le16(h, 20, 1); le16(h, 22, channels); le32(h, 24, sampleRate);
            le32(h, 28, sampleRate * channels * 2); le16(h, 32, channels * 2); le16(h, 34, 16);
            put(h, 36, "data"); le32(h, 40, dataLen);
            os.write(h);
            byte[] buf = new byte[16384];
            int i = 0;
            while (i < pcm.length) {
                int n = Math.min(buf.length / 2, pcm.length - i);
                for (int k = 0; k < n; k++) {
                    short v = pcm[i + k];
                    buf[2 * k] = (byte) (v & 0xFF);
                    buf[2 * k + 1] = (byte) ((v >> 8) & 0xFF);
                }
                os.write(buf, 0, n * 2);
                i += n;
            }
            os.flush();
        } finally {
            os.close();
        }
    }

    private static void put(byte[] b, int o, String s) { for (int i = 0; i < s.length(); i++) b[o + i] = (byte) s.charAt(i); }
    private static void le16(byte[] b, int o, int v) { b[o] = (byte) v; b[o + 1] = (byte) (v >> 8); }
    private static void le32(byte[] b, int o, int v) { le16(b, o, v); le16(b, o + 2, v >> 16); }
}
