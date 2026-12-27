package com.somforte.app;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

import java.util.Random;

/** Som de teste: um estouro forte no meio e depois quatro passos baixos de cada lado. */
final class StepSound {
    private static final int RATE = 48000;
    private static AudioTrack track;

    static void play() {
        stop();
        short[] s = make();
        track = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(s.length * 2).build();
        track.write(s, 0, s.length);
        track.play();
    }

    static void stop() {
        if (track != null) track.release();
        track = null;
    }

    static short[] make() {
        int from = RATE * 7 / 10, gap = RATE * 45 / 100, len = RATE * 12 / 100;
        short[] out = new short[(from + gap * 8) * 2];
        Random r = new Random(7);
        double boom = 0;
        for (int i = 0; i < from / 2; i++) {
            double t = i / (double) RATE;
            boom += (r.nextDouble() * 2 - 1 - boom) * 0.5;
            short v = (short) (Math.max(-1, Math.min(1, boom * Math.exp(-t * 14) * 0.9)) * 32767);
            out[i * 2] = v;
            out[i * 2 + 1] = v;
        }
        for (int k = 0; k < 8; k++) {
            double low = 0;
            for (int i = 0; i < len; i++) {
                double t = i / (double) RATE, n = r.nextDouble() * 2 - 1;
                low += (n - low) * 0.3;
                double v = low * Math.exp(-t * 45) * 0.16 + Math.sin(2 * Math.PI * 85 * t) * Math.exp(-t * 30) * 0.10;
                v *= Math.min(1, i / 60.0);
                int at = (from + k * gap + i) * 2, side = k < 4 ? 0 : 1;
                out[at + side] = (short) (v * 32767);
                out[at + 1 - side] = (short) (v * 32767 * 0.12);
            }
        }
        return out;
    }
}
