package com.gravavoz.app;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.*;
import android.media.audiofx.AutomaticGainControl;
import android.media.audiofx.NoiseSuppressor;
import android.os.Handler;
import android.os.Looper;

import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** O que a tela e o ícone flutuante dividem: a gravação aberta, o gravador e o tocador. */
final class Estado {
    private static final Handler UI = new Handler(Looper.getMainLooper());
    static Context app;
    static Projeto atual;
    private static boolean iniciado;
    static volatile boolean gravando;
    static volatile float nivel;
    static volatile long gravados;
    static volatile boolean estourou;
    /** Aviso para mostrar na tela ou no ícone. */
    static volatile String aviso = "";
    static volatile boolean salvando;
    /** 3, 2, 1 antes de gravar; 0 quando não está contando. */
    static volatile int contagem;
    static boolean ocupado() { return gravando || salvando || contagem > 0; }
    private static Thread fio;
    private static volatile boolean querParar;

    static SharedPreferences prefs() { return app.getSharedPreferences("gv", Context.MODE_PRIVATE); }
    private static File raiz() { return new File(app.getFilesDir(), "gravacoes"); }
    private static File lixeira() { return new File(app.getFilesDir(), "lixeira"); }

    /** Apagar uma gravação só tira ela da lista: fica 7 dias na lixeira. */
    static boolean paraLixeira(Projeto p) {
        File l = lixeira();
        l.mkdirs();
        if (!p.dir.renameTo(new File(l, System.currentTimeMillis() + "_" + p.dir.getName()))) return false;
        if (p == atual) abrir(null);
        return true;
    }

    private static File ultimaDaLixeira() {
        File[] f = lixeira().listFiles();
        if (f == null || f.length == 0) return null;
        Arrays.sort(f);
        return f[f.length - 1];
    }

    static boolean temLixeira() { return ultimaDaLixeira() != null; }

    static boolean trazerDeVolta() {
        File f = ultimaDaLixeira();
        return f != null && f.renameTo(new File(raiz(), f.getName().substring(f.getName().indexOf('_') + 1)));
    }

    private static void limparLixeira() {
        File[] l = lixeira().listFiles();
        if (l != null) for (File f : l) try {
            if (System.currentTimeMillis() - Long.parseLong(f.getName().split("_")[0]) > 7 * 86400000L) {
                File[] d = f.listFiles();
                if (d != null) for (File x : d) x.delete();
                f.delete();
            }
        } catch (NumberFormatException ignored) { }
    }

    static void iniciar(Context c) {
        app = c.getApplicationContext();
        if (iniciado) return;
        iniciado = true;
        limparLixeira();
        String id = prefs().getString("atual", null);
        try {
            if (id != null && new File(raiz(), id).isDirectory()) atual = new Projeto(new File(raiz(), id));
        } catch (IOException e) { aviso = "Não consegui abrir a última gravação."; }
    }

    static List<Projeto> lista() {
        List<Projeto> l = new ArrayList<>();
        File[] d = raiz().listFiles();
        if (d != null) {
            Arrays.sort(d, (a, b) -> b.getName().compareTo(a.getName()));
            for (File f : d) try {
                l.add(atual != null && atual.dir.equals(f) ? atual : new Projeto(f));
            } catch (IOException ignored) { }
        }
        return l;
    }

    static void abrir(Projeto p) {
        if (gravando || contagem > 0) return;
        parar();
        atual = p;
        prefs().edit().putString("atual", p == null ? null : p.dir.getName()).apply();
        posicao = 0;
    }

    static void nova() throws IOException {
        Date d = new Date();
        Projeto p = new Projeto(new File(raiz(), new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(d)));
        p.renomear("Gravação " + new SimpleDateFormat("dd-MM HH.mm.ss", Locale.US).format(d));
        abrir(p);
    }

    // ---------- gravar ----------
    @SuppressLint("MissingPermission")
    static void gravar() {
        if (gravando || salvando) return;
        parar();
        AudioRecord r = null;
        try {
            if (atual == null) nova();
            int min = AudioRecord.getMinBufferSize(Projeto.TAXA, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            r = new AudioRecord.Builder().setAudioSource(MediaRecorder.AudioSource.MIC)
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(Projeto.TAXA).setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(Math.max(min * 4, Projeto.TAXA)).build();
            AudioDeviceInfo mic = microfone();
            boolean falta = mic == null && prefs().getInt("mic", 0) != 0;
            if (mic != null) r.setPreferredDevice(mic);
            r.startRecording();
            if (r.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) throw new IOException();
            atual.abrirTrecho();
            aviso = falta ? "O microfone que você escolheu não está ligado. Gravando com o automático." : "";
        } catch (Exception e) {
            if (r != null) r.release();
            aviso = "O microfone não abriu. Feche outro app que esteja gravando e veja a permissão.";
            return;
        }
        final AudioRecord rec = r;
        final Projeto p = atual;
        estourou = false;
        querParar = false;
        gravados = p.bytes();
        gravando = true;
        fio = new Thread(() -> laco(rec, p), "gravador");
        fio.setPriority(Thread.MAX_PRIORITY);
        fio.start();
    }

    static List<AudioDeviceInfo> microfones() {
        List<AudioDeviceInfo> l = new ArrayList<>();
        Set<Integer> vi = new HashSet<>();
        for (AudioDeviceInfo d : app.getSystemService(AudioManager.class).getDevices(AudioManager.GET_DEVICES_INPUTS))
            if (nomeMic(d.getType()) != null && vi.add(d.getType())) l.add(d);
        return l;
    }

    static String nomeMic(int tipo) {
        switch (tipo) {
            case 0: return "Automático";
            case AudioDeviceInfo.TYPE_BUILTIN_MIC: return "Do aparelho";
            case AudioDeviceInfo.TYPE_WIRED_HEADSET: return "Fone com fio";
            case AudioDeviceInfo.TYPE_USB_HEADSET: return "Fone USB";
            case AudioDeviceInfo.TYPE_USB_DEVICE: return "Microfone USB";
            default: return null;
        }
    }

    private static AudioDeviceInfo microfone() {
        int t = prefs().getInt("mic", 0);
        if (t != 0) for (AudioDeviceInfo d : microfones()) if (d.getType() == t) return d;
        return null;
    }

    private static void laco(AudioRecord rec, Projeto p) {
        NoiseSuppressor ns = null;
        AutomaticGainControl gc = null;
        String erro = null;
        try {
            if (NoiseSuppressor.isAvailable() && (ns = NoiseSuppressor.create(rec.getAudioSessionId())) != null)
                ns.setEnabled(prefs().getBoolean("ruido", true));
            // o ganho automático deixa o fundo "respirando"; o volume é acertado só ao salvar
            if (AutomaticGainControl.isAvailable() && (gc = AutomaticGainControl.create(rec.getAudioSessionId())) != null)
                gc.setEnabled(false);
        } catch (RuntimeException ignored) { }
        try (OutputStream out = new BufferedOutputStream(new FileOutputStream(p.pcm, true), 32768)) {
            short[] s = new short[960];
            byte[] b = new byte[1920];
            Som.Filtro f = new Som.Filtro();
            int pular = Projeto.TAXA * 180 / 1000, volta = 0; // pula o barulho do toque no botão
            while (!querParar) {
                int n = rec.read(s, 0, s.length);
                if (n < 0) { erro = "O microfone parou. O que você gravou até aqui está guardado."; break; }
                if (n == 0) continue;
                if (pular > 0) { pular -= n; continue; }
                float pico = f.passa(s, n);
                if (pico > .985f) estourou = true;
                nivel = Math.max(pico, nivel * .85f);
                for (int i = 0; i < n; i++) { b[2 * i] = (byte) s[i]; b[2 * i + 1] = (byte) (s[i] >> 8); }
                out.write(b, 0, n * 2);
                gravados += n * 2L;
                if (++volta % 50 == 0) {
                    out.flush();
                    AudioRecordingConfiguration c = rec.getActiveRecordingConfiguration();
                    if (c != null && c.isClientSilenced()) { erro = "Outro app ou uma ligação pegou o microfone. Pausei para você."; break; }
                    if (p.dir.getUsableSpace() < 30L << 20) { erro = "A memória do aparelho está cheia. Pausei a gravação."; break; }
                }
            }
        } catch (IOException e) {
            erro = "Não consegui guardar o som. Veja se a memória está cheia.";
        } finally {
            if (ns != null) ns.release();
            if (gc != null) gc.release();
            try { rec.stop(); } catch (IllegalStateException ignored) { }
            rec.release();
        }
        try { p.fecharTrecho(130); } catch (IOException e) { erro = "Não consegui fechar o trecho."; }
        nivel = 0;
        gravados = p.bytes();
        posicao = p.bytes();
        if (erro != null) aviso = erro;
        gravando = false;
    }

    static void pausar() {
        querParar = true;
        Thread t = fio;
        if (t != null) try { t.join(2500); } catch (InterruptedException ignored) { }
        fio = null;
    }

    static double segundos() { return atual == null ? 0 : (gravando ? gravados : atual.bytes()) / (double) Projeto.BYTES_SEG; }

    // ---------- ouvir ----------
    static volatile boolean tocando;
    static volatile long posicao;
    private static Thread fioT;
    private static volatile int vez;

    static void ouvir(long de) {
        if (gravando || atual == null || atual.bytes() == 0) return;
        parar();
        final Projeto p = atual;
        final int eu = ++vez;
        final long ini = de >= p.bytes() ? 0 : Math.max(0, de / 2 * 2);
        posicao = ini;
        tocando = true;
        fioT = new Thread(() -> toca(p, ini, eu), "tocador");
        fioT.start();
    }

    /** Toca só os últimos segundos, para pegar o tom antes de continuar. */
    static void ouvirFinal() { if (atual != null) ouvir(Math.max(0, atual.bytes() - 5 * Projeto.BYTES_SEG)); }

    private static void toca(Projeto p, long ini, int eu) {
        AudioTrack t = null;
        try (RandomAccessFile f = new RandomAccessFile(p.pcm, "r")) {
            int min = AudioTrack.getMinBufferSize(Projeto.TAXA, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
            t = new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(Projeto.TAXA).setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()).setBufferSizeInBytes(Math.max(min, 9600)).build();
            t.play();
            f.seek(ini);
            byte[] b = new byte[4800];
            for (int n; eu == vez && (n = f.read(b)) > 0; ) {
                if (t.write(b, 0, n) < 0) break;
                posicao = ini + (t.getPlaybackHeadPosition() & 0xffffffffL) * 2;
            }
            if (eu == vez) {
                t.stop();
                long fim = p.bytes(), limite = System.currentTimeMillis() + 1500;
                while (eu == vez && System.currentTimeMillis() < limite && ini + (t.getPlaybackHeadPosition() & 0xffffffffL) * 2 < fim && t.getPlaybackHeadPosition() > 0) Thread.sleep(30);
                if (eu == vez) posicao = fim;
            }
        } catch (Exception e) {
            if (eu == vez) aviso = "Não consegui tocar o áudio.";
        } finally {
            if (t != null) t.release();
            if (eu == vez) tocando = false;
        }
    }

    static void parar() {
        vez++;
        tocando = false;
        Thread t = fioT;
        if (t != null) try { t.join(800); } catch (InterruptedException ignored) { }
        fioT = null;
    }

    // ---------- salvar ----------
    interface Pronto { void ok(android.net.Uri u, String erro); }

    static void salvar(boolean m4a, Pronto pr) { salvar(atual, m4a, pr); }

    static void salvar(final Projeto p, boolean m4a, Pronto pr) {
        if (ocupado() || p == null) return;
        parar();
        if (p.bytes() == 0) { pr.ok(null, "Ainda não tem nada gravado."); return; }
        salvando = true;
        final boolean curto = prefs().getBoolean("silencio", false);
        final boolean nivelar = prefs().getBoolean("nivelar", true);
        new Thread(() -> {
            android.net.Uri u = null;
            File tmp = new File(app.getCacheDir(), "curto.pcm");
            String erro = null;
            try {
                File f = p.pcm;
                if (curto) Som.encurta(p.pcm, f = tmp);
                u = Exportar.salvar(app, p, f, m4a, nivelar ? Som.ganho(f) : 1f);
                p.marcarSalvo();
            } catch (Exception e) { erro = "Não consegui salvar. A gravação continua guardada aqui no app."; } finally { tmp.delete(); }
            final android.net.Uri fu = u;
            final String fe = erro;
            UI.post(() -> { salvando = false; pr.ok(fu, fe); });
        }, "salvar").start();
    }

    static String relogio(double s) {
        int t = (int) s;
        return t >= 3600 ? String.format(Locale.US, "%d:%02d:%02d", t / 3600, t / 60 % 60, t % 60) : String.format(Locale.US, "%02d:%02d", t / 60, t % 60);
    }
}
