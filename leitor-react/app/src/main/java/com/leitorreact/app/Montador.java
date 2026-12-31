package com.leitorreact.app;

import android.content.Context;
import android.net.Uri;

import androidx.media3.common.Effect;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.effect.FrameDropEffect;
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

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Junta trechos e narrações de formatos diferentes em um MP4 deitado (16:9). Usar só na thread principal. */
public class Montador {
    /** Um pedaço: o vídeo inteiro (fim = 0) ou só de inicio a fim, em milissegundos. */
    public static class Peca {
        final Uri uri;
        final long inicio;
        final long fim;

        public Peca(Uri uri, long inicio, long fim) {
            this.uri = uri;
            this.inicio = inicio;
            this.fim = fim;
        }
    }

    public interface Aviso {
        void pronto();

        void falhou(String motivo);
    }

    private Transformer motor;

    public void montar(Context c, List<Peca> pecas, int altura, File destino, Aviso aviso) {
        int largura = altura * 16 / 9;
        List<EditedMediaItem> itens = new ArrayList<>();
        for (Peca p : pecas) {
            MediaItem.Builder m = new MediaItem.Builder().setUri(p.uri);
            if (p.fim > 0) {
                m.setClippingConfiguration(new MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(p.inicio).setEndPositionMs(p.fim).build());
            }
            List<Effect> efeitos = new ArrayList<>();
            efeitos.add(FrameDropEffect.createDefaultFrameDropEffect(30f));
            // cabe inteiro na tela; vídeo em pé ganha faixas pretas dos lados
            efeitos.add(Presentation.createForWidthAndHeight(largura, altura, Presentation.LAYOUT_SCALE_TO_FIT));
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
                                .setBitrate(altura >= 1080 ? 10_000_000 : 6_000_000).build())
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
