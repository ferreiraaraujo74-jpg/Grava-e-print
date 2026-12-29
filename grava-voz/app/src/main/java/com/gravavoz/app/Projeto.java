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
    private final File fMarcas, fNome, fSalvo, volta, fVolta;
    String nome;
    /** Onde cada trecho começa, em bytes. */
    final List<Long> marcas = new ArrayList<>();

    Projeto(File dir) throws IOException {
        this.dir = dir;
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Não consegui criar a pasta");
        pcm = new File(dir, "som.pcm");
        fMarcas = new File(dir, "marcas.txt");
        fNome = new File(dir, "nome.txt");
        fSalvo = new File(dir, "salvo.txt");
        volta = new File(dir, "volta.pcm");
        fVolta = new File(dir, "volta.txt");
        nome = fNome.exists() ? new String(Files.readAllBytes(fNome.toPath()), StandardCharsets.UTF_8) : dir.getName();
        if (pcm.length() % 2 != 0) try (RandomAccessFile f = new RandomAccessFile(pcm, "rw")) { f.setLength(f.length() - 1); }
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

    synchronized void abrirTrecho() throws IOException { fSalvo.delete(); marcas.add(bytes()); salvarMarcas(); }

    /** Tira o toque no botão do fim do trecho e desce o som em 12 ms, para a emenda não estalar. */
    synchronized void fecharTrecho(int cortaMs) throws IOException {
        if (marcas.isEmpty()) return;
        long ini = marcas.get(marcas.size() - 1), n = bytes() - ini;
        if (n < BYTES_SEG * 3 / 10) { tira(ini); return; }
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

    /** Apaga daqui para a frente, guardando o pedaço para poder desfazer. Dali mesmo a gravação pode continuar. */
    synchronized void cortar(long pos) throws IOException {
        pos = Math.max(0, Math.min(pos / 2 * 2, pcm.length()));
        if (pos == pcm.length()) return;
        long de = Math.max(0, pos - 4096); // o fim que fica é suavizado, então guarda o original dele também
        fVolta.delete();
        try (RandomAccessFile f = new RandomAccessFile(pcm, "r"); OutputStream o = new BufferedOutputStream(new FileOutputStream(volta), 65536)) {
            f.seek(de);
            byte[] b = new byte[65536];
            for (int n; (n = f.read(b)) > 0; ) o.write(b, 0, n);
        }
        StringBuilder s = new StringBuilder().append(pos).append('\n').append(de);
        for (long m : marcas) s.append('\n').append(m);
        Files.write(fVolta.toPath(), s.toString().getBytes(StandardCharsets.UTF_8));
        tira(pos);
    }

    /** Só dá para desfazer enquanto nada novo foi gravado depois do corte. */
    boolean temVolta() {
        try { return fVolta.exists() && volta.exists() && Long.parseLong(linhasVolta()[0]) == pcm.length(); }
        catch (IOException | NumberFormatException e) { return false; }
    }

    private String[] linhasVolta() throws IOException { return new String(Files.readAllBytes(fVolta.toPath()), StandardCharsets.UTF_8).split("\n"); }

    synchronized boolean desfazer() throws IOException {
        if (!temVolta()) return false;
        String[] l = linhasVolta();
        try (RandomAccessFile f = new RandomAccessFile(pcm, "rw"); InputStream in = new FileInputStream(volta)) {
            f.seek(Long.parseLong(l[1]));
            byte[] b = new byte[65536];
            for (int n; (n = in.read(b)) > 0; ) f.write(b, 0, n);
        }
        marcas.clear();
        for (int i = 2; i < l.length; i++) marcas.add(Long.parseLong(l[i]));
        salvarMarcas();
        fVolta.delete();
        volta.delete();
        return true;
    }

    /** Já existe uma cópia na pasta Música igual ao que está aqui? */
    boolean salvo() { return fSalvo.exists(); }
    void marcarSalvo() { try { fSalvo.createNewFile(); } catch (IOException ignored) { } }

    private void tira(long pos) throws IOException {
        fSalvo.delete();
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
}
