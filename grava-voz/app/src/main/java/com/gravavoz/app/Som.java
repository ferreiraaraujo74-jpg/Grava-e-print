package com.gravavoz.app;

import java.io.*;

/** Tratamento do som: limpeza do grave, subida suave no começo do trecho e volume final. */
final class Som {
    /** Passa-altas de 75 Hz: tira ronco, vento e batida na mesa sem mexer na voz. */
    static final class Filtro {
        private final double b0, b1, b2, a1, a2;
        private double x1, x2, y1, y2;
        private int n;
        Filtro() {
            double w = 2 * Math.PI * 75 / Projeto.TAXA, al = Math.sin(w) / (2 * 0.7071), c = Math.cos(w), a0 = 1 + al;
            b0 = (1 + c) / 2 / a0; b1 = -(1 + c) / a0; b2 = b0; a1 = -2 * c / a0; a2 = (1 - al) / a0;
        }
        /** Trata no lugar e devolve o pico, de 0 a 1. */
        float passa(short[] s, int len) {
            int pico = 0;
            final int sobe = Projeto.TAXA * 12 / 1000;
            for (int i = 0; i < len; i++) {
                pico = Math.max(pico, Math.abs((int) s[i]));
                double x = s[i], y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
                x2 = x1; x1 = x; y2 = y1; y1 = y;
                if (n < sobe) y *= n++ / (double) sobe;
                s[i] = (short) Math.max(-32768, Math.min(32767, Math.round(y)));
            }
            return pico / 32768f;
        }
    }

    static short le(byte[] b, int i) { return (short) ((b[i] & 255) | (b[i + 1] << 8)); }

    /** Quanto multiplicar para o ponto mais alto chegar perto do máximo, sem estourar. No máximo 6 vezes. */
    static float ganho(File pcm) throws IOException {
        int pico = 1;
        byte[] b = new byte[65536];
        try (DataInputStream in = new DataInputStream(new FileInputStream(pcm))) {
            for (int n; (n = cheio(in, b)) > 0; )
                for (int i = 0; i + 1 < n; i += 2) pico = Math.max(pico, Math.abs((int) le(b, i)));
        }
        return Math.min(6f, 0.89f * 32767 / pico);
    }

    static void aplica(byte[] b, int n, float g) {
        if (g == 1f) return;
        for (int i = 0; i + 1 < n; i += 2) {
            int s = Math.max(-32768, Math.min(32767, Math.round(le(b, i) * g)));
            b[i] = (byte) s;
            b[i + 1] = (byte) (s >> 8);
        }
    }

    /** Lê até encher o bloco; devolve quantos bytes vieram. */
    static int cheio(InputStream in, byte[] b) throws IOException {
        int t = 0;
        for (int n; t < b.length && (n = in.read(b, t, b.length - t)) > 0; ) t += n;
        return t;
    }

    static byte[] cabecalhoWav(long dados) {
        java.nio.ByteBuffer h = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        h.put("RIFF".getBytes()).putInt((int) (36 + dados)).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1)
            .putInt(Projeto.TAXA).putInt(Projeto.TAXA * 2).putShort((short) 2).putShort((short) 16).put("data".getBytes()).putInt((int) dados);
        return h.array();
    }

    static void wav(File pcm, OutputStream out, float g) throws IOException {
        out.write(cabecalhoWav(pcm.length()));
        byte[] b = new byte[65536];
        try (InputStream in = new FileInputStream(pcm)) {
            for (int n; (n = cheio(in, b)) > 0; ) { aplica(b, n, g); out.write(b, 0, n); }
        }
    }
}
