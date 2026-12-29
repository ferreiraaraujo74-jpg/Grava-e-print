package com.gravavoz.app;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

/** Uma gravação. O som fica em PCM puro (48 kHz, 16 bits, mono): continuar é só escrever no fim do arquivo. */
final class Projeto {
    static final int TAXA = 48000;
    static final long BYTES_SEG = TAXA * 2L;
    final File dir, pcm;
    private final File fMarcas, fNome;
    String nome;
    /** Onde cada trecho começa, em bytes. */
    final List<Long> marcas = new ArrayList<>();

    Projeto(File dir) throws IOException {
        this.dir = dir;
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Não consegui criar a pasta");
        pcm = new File(dir, "som.pcm");
        fMarcas = new File(dir, "marcas.txt");
        fNome = new File(dir, "nome.txt");
        nome = fNome.exists() ? new String(Files.readAllBytes(fNome.toPath()), StandardCharsets.UTF_8) : dir.getName();
        if (pcm.length() % 2 != 0) cortar(pcm.length() - 1);
        if (fMarcas.exists())
            for (String l : new String(Files.readAllBytes(fMarcas.toPath()), StandardCharsets.UTF_8).split("\n"))
                try {
                    long m = Long.parseLong(l.trim());
                    if (m < pcm.length()) marcas.add(m);
                } catch (NumberFormatException ignored) { }
        if (marcas.isEmpty() && pcm.length() > 0) marcas.add(0L);
    }

    long bytes() { return pcm.length(); }
    double segundos() { return bytes() / (double) BYTES_SEG; }

    void renomear(String n) throws IOException {
        nome = n;
        Files.write(fNome.toPath(), n.getBytes(StandardCharsets.UTF_8));
    }

    synchronized void abrirTrecho() throws IOException { marcas.add(bytes()); salvarMarcas(); }

    /** Tira o toque no botão do fim do trecho e desce o som em 12 ms, para a emenda não estalar. */
    synchronized void fecharTrecho(int cortaMs) throws IOException {
        if (marcas.isEmpty()) return;
        long ini = marcas.get(marcas.size() - 1), n = bytes() - ini;
        if (n < BYTES_SEG * 3 / 10) { cortar(ini); return; }
        long corta = Math.min(BYTES_SEG * cortaMs / 1000, n / 4) / 2 * 2;
        try (RandomAccessFile f = new RandomAccessFile(pcm, "rw")) {
            f.setLength(f.length() - corta);
            suavizaFim(f);
        }
    }

    private static void suavizaFim(RandomAccessFile f) throws IOException {
        int m = (int) Math.min(TAXA * 12L / 1000, f.length() / 2);
        byte[] b = new byte[m * 2];
        f.seek(f.length() - b.length);
        f.readFully(b);
        for (int i = 0; i < m; i++) {
            int s = (short) ((b[2 * i] & 255) | (b[2 * i + 1] << 8));
            s = Math.round(s * (float) (m - 1 - i) / m);
            b[2 * i] = (byte) s;
            b[2 * i + 1] = (byte) (s >> 8);
        }
        f.seek(f.length() - b.length);
        f.write(b);
    }

    /** Apaga daqui para a frente. Dali mesmo a gravação pode continuar. */
    synchronized void cortar(long pos) throws IOException {
        pos = Math.max(0, Math.min(pos / 2 * 2, pcm.length()));
        boolean naMarca = marcas.contains(pos);
        try (RandomAccessFile f = new RandomAccessFile(pcm, "rw")) {
            f.setLength(pos);
            if (pos > 0 && !naMarca) suavizaFim(f);
        }
        final long p = pos;
        marcas.removeIf(m -> m >= p);
        salvarMarcas();
    }

    synchronized boolean apagarUltimo() throws IOException {
        if (marcas.isEmpty()) return false;
        cortar(marcas.get(marcas.size() - 1));
        return true;
    }

    private void salvarMarcas() throws IOException {
        StringBuilder s = new StringBuilder();
        for (long m : marcas) s.append(m).append('\n');
        Files.write(fMarcas.toPath(), s.toString().getBytes(StandardCharsets.UTF_8));
    }

    void apagar() {
        File[] l = dir.listFiles();
        if (l != null) for (File f : l) f.delete();
        dir.delete();
    }
}
