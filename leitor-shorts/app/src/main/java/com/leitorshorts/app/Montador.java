package com.leitorshorts.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import androidx.media3.common.Effect;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.effect.BitmapOverlay;
import androidx.media3.effect.FrameDropEffect;
import androidx.media3.effect.OverlayEffect;
import androidx.media3.effect.Presentation;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.DefaultEncoderFactory;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.EditedMediaItemSequence;
import androidx.media3.transformer.Effects;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.ProgressHolder;
import androidx.media3.transformer.Transformer;
import androidx.media3.transformer.VideoEncoderSettings;

import com.google.common.collect.ImmutableList;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Junta trechos e narrações de formatos diferentes em um MP4 em pé (9:16). Usar só na thread principal. */
public class Montador {
    /** Um pedaço: o vídeo inteiro (fim = 0) ou só de inicio a fim, em milissegundos. */
    public static class Peca {
        final Uri uri;
        final long inicio;
        final long fim;
        final boolean original; // do vídeo reagido: leva o título e o enquadramento escolhido

        public Peca(Uri uri, long inicio, long fim, boolean original) {
            this.uri = uri;
            this.inicio = inicio;
            this.fim = fim;
            this.original = original;
        }
    }

    public interface Aviso {
        void pronto();

        void falhou(String motivo);
    }

    private Transformer motor;

    /**
     * Ajusta as peças antes de montar. Lê e copia arquivos: usar fora da thread principal.
     * 1) Vídeo inteiro termina junto com a imagem; senão, a sobra de som de cada um atrasa os seguintes.
     * 2) Som Opus em MP4: a Media3 1.4.1 lê o "pre-skip" com os bytes trocados e corta 0,3 s da fala.
     *    A cópia já vai com os bytes na ordem que ela espera. Conferir isto se a versão da Media3 mudar.
     */
    public static List<Peca> preparar(Context c, List<Peca> pecas, File pasta) throws IOException {
        limpar(pasta);
        pasta.mkdirs();
        Map<Uri, Uri> prontas = new HashMap<>();
        List<Peca> saida = new ArrayList<>();
        for (Peca p : pecas) {
            long imagem = 0;
            boolean opus = false;
            MediaExtractor x = new MediaExtractor();
            try {
                x.setDataSource(c, p.uri, null);
                for (int i = 0; i < x.getTrackCount(); i++) {
                    MediaFormat f = x.getTrackFormat(i);
                    String tipo = String.valueOf(f.getString(MediaFormat.KEY_MIME));
                    if (tipo.startsWith("video/") && f.containsKey(MediaFormat.KEY_DURATION)) imagem = f.getLong(MediaFormat.KEY_DURATION) / 1000;
                    if (tipo.equals("audio/opus")) opus = true;
                }
            } finally {
                x.release();
            }
            Uri u = p.uri;
            if (opus) {
                u = prontas.get(p.uri);
                if (u == null) {
                    u = corrigirOpus(c, p.uri, new File(pasta, prontas.size() + ".mp4"));
                    prontas.put(p.uri, u);
                }
            }
            saida.add(new Peca(u, p.inicio, p.fim > 0 ? p.fim : imagem, p.original));
        }
        return saida;
    }

    public static void limpar(File pasta) {
        File[] l = pasta.listFiles();
        if (l != null) for (File f : l) f.delete();
    }

    private static Uri corrigirOpus(Context c, Uri origem, File copia) throws IOException {
        try (InputStream e = c.getContentResolver().openInputStream(origem); OutputStream s = new FileOutputStream(copia)) {
            if (e == null) throw new IOException("não consegui abrir um dos vídeos");
            byte[] b = new byte[1 << 18];
            for (int n = e.read(b); n > 0; n = e.read(b)) s.write(b, 0, n);
        }
        try (RandomAccessFile f = new RandomAccessFile(copia, "rw")) {
            long pos = 0;
            while (pos + 8 <= f.length()) {
                f.seek(pos);
                long tam = f.readInt() & 0xffffffffL;
                int tipo = f.readInt();
                if (tam == 1) tam = f.readLong();
                if (tipo == 0x6d6f6f76 && tam < 64_000_000) { // moov
                    byte[] m = new byte[(int) Math.min(tam, f.length() - pos)];
                    f.seek(pos);
                    f.readFully(m);
                    for (int i = 0; i + 8 <= m.length; i++) {
                        // "dOps", versão 0: canais (1 byte) e pre-skip (2 bytes)
                        if (m[i] == 'd' && m[i + 1] == 'O' && m[i + 2] == 'p' && m[i + 3] == 's' && m[i + 4] == 0) {
                            f.seek(pos + i + 6);
                            f.write(new byte[]{m[i + 7], m[i + 6]});
                        }
                    }
                    break;
                }
                if (tam < 8) break;
                pos += tam;
            }
        }
        return Uri.fromFile(copia);
    }

    /** O título, em uma imagem transparente do tamanho do vídeo. Longe do topo e do pé, onde o YouTube põe os botões. */
    static Bitmap desenharTitulo(String texto, int largura, int altura, String quadro) {
        Bitmap b = Bitmap.createBitmap(largura, altura, Bitmap.Config.ARGB_8888);
        TextPaint t = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        t.setColor(Color.WHITE);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        int caixa = Math.round(largura * 0.84f);
        StaticLayout l = null;
        for (float tam = largura * 0.075f; tam > largura * 0.04f; tam *= 0.92f) { // diminui até caber em 3 linhas
            t.setTextSize(tam);
            l = StaticLayout.Builder.obtain(texto, 0, texto.length(), t, caixa)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER).build();
            if (l.getLineCount() <= 3) break;
        }
        float margem = largura * 0.03f;
        float topoDoVideo = quadro.equals("inteiro") ? altura / 2f - largura * 9 / 32f : quadro.equals("perto") ? altura / 2f - largura / 2f : altura;
        float y = Math.max(altura * 0.11f, Math.min(altura * 0.2f, topoDoVideo - l.getHeight() - 3 * margem));
        Canvas c = new Canvas(b);
        Paint fundo = new Paint(Paint.ANTI_ALIAS_FLAG);
        fundo.setColor(0xE6D35400);
        c.drawRoundRect((largura - caixa) / 2f - margem, y - margem, (largura + caixa) / 2f + margem, y + l.getHeight() + margem, margem, margem, fundo);
        c.translate((largura - caixa) / 2f, y);
        l.draw(c);
        return b;
    }

    /** lado: a largura do vídeo em pé (720 ou 1080). quadro: inteiro, perto ou cheio. */
    public void montar(Context c, List<Peca> pecas, int lado, String titulo, String quadro, File destino, Aviso aviso) {
        int largura = lado;
        int altura = lado * 16 / 9;
        OverlayEffect faixa = titulo.isEmpty() ? null : new OverlayEffect(ImmutableList.of(
                BitmapOverlay.createStaticBitmapOverlay(desenharTitulo(titulo, largura, altura, quadro))));
        List<EditedMediaItem> itens = new ArrayList<>();
        for (Peca p : pecas) {
            MediaItem.Builder m = new MediaItem.Builder().setUri(p.uri);
            if (p.fim > 0) {
                m.setClippingConfiguration(new MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(p.inicio).setEndPositionMs(p.fim).build());
            }
            List<Effect> efeitos = new ArrayList<>();
            efeitos.add(FrameDropEffect.createDefaultFrameDropEffect(30f));
            // a narração enche a tela; o original segue o enquadramento escolhido
            boolean encher = !p.original || quadro.equals("cheio");
            if (p.original && quadro.equals("perto")) {
                efeitos.add(Presentation.createForAspectRatio(1f, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP));
            }
            efeitos.add(Presentation.createForWidthAndHeight(largura, altura,
                    encher ? Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP : Presentation.LAYOUT_SCALE_TO_FIT));
            if (p.original && faixa != null) efeitos.add(faixa);
            itens.add(new EditedMediaItem.Builder(m.build()).setEffects(new Effects(Collections.emptyList(), efeitos)).build());
        }
        Composition tudo = new Composition.Builder(Collections.singletonList(new EditedMediaItemSequence(itens)))
                .experimentalSetForceAudioTrack(true) // pedaço sem som vira silêncio, sem desandar o resto
                .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
                .build();
        motor = new Transformer.Builder(c)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .setEncoderFactory(new DefaultEncoderFactory.Builder(c)
                        .setRequestedVideoEncoderSettings(new VideoEncoderSettings.Builder()
                                .setBitrate(lado >= 1080 ? 10_000_000 : 6_000_000).build())
                        .build())
                .addListener(new Transformer.Listener() {
                    @Override
                    public void onCompleted(Composition x, ExportResult r) {
                        motor = null;
                        aviso.pronto();
                    }

                    @Override
                    public void onError(Composition x, ExportResult r, ExportException e) {
                        motor = null;
                        Throwable t = e.getCause();
                        aviso.falhou(e.getErrorCodeName() + (t == null ? "" : " (" + t.getMessage() + ")"));
                    }
                })
                .build();
        motor.start(tudo, destino.getAbsolutePath());
    }

    /** De 0 a 100, ou o valor anterior quando ainda não dá para saber. */
    public int progresso(int antes) {
        if (motor == null) return antes;
        ProgressHolder p = new ProgressHolder();
        return motor.getProgress(p) == Transformer.PROGRESS_STATE_AVAILABLE ? Math.max(antes, p.progress) : antes;
    }

    public void cancelar() {
        if (motor != null) motor.cancel();
        motor = null;
    }
}
