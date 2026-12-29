package com.gravavoz.app;

import android.content.*;
import android.media.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;

import java.io.*;
import java.nio.ByteBuffer;

/** Salva na pasta Música/Grava Voz, em WAV (sem perda) ou M4A (leve, bom para WhatsApp e CapCut). */
final class Exportar {
    static Uri salvar(Context c, Projeto p, File pcm, boolean m4a, float ganho) throws IOException {
        ContentResolver r = c.getContentResolver();
        ContentValues v = new ContentValues();
        v.put(MediaStore.Audio.Media.DISPLAY_NAME, p.nome.replaceAll("[\\\\/:*?\"<>|\\n]", "-") + (m4a ? ".m4a" : ".wav"));
        v.put(MediaStore.Audio.Media.MIME_TYPE, m4a ? "audio/mp4" : "audio/x-wav");
        v.put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/Grava Voz");
        v.put(MediaStore.Audio.Media.IS_PENDING, 1);
        Uri u = r.insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v);
        if (u == null) throw new IOException("sem destino");
        try {
            if (m4a) {
                try (ParcelFileDescriptor d = r.openFileDescriptor(u, "rw")) { m4a(pcm, d.getFileDescriptor(), ganho); }
            } else {
                try (OutputStream o = new BufferedOutputStream(r.openOutputStream(u))) { Som.wav(pcm, o, ganho); }
            }
            v.clear();
            v.put(MediaStore.Audio.Media.IS_PENDING, 0);
            r.update(u, v, null, null);
            return u;
        } catch (IOException | RuntimeException e) {
            r.delete(u, null, null);
            throw e;
        }
    }

    private static void m4a(File pcm, FileDescriptor fd, float g) throws IOException {
        MediaFormat f = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, Projeto.TAXA, 1);
        f.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
        f.setInteger(MediaFormat.KEY_BIT_RATE, 192000);
        f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384);
        MediaCodec c = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
        MediaMuxer m = null;
        boolean muxOn = false;
        try (InputStream in = new BufferedInputStream(new FileInputStream(pcm), 65536)) {
            c.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            c.start();
            m = new MediaMuxer(fd, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();
            byte[] b = new byte[4096];
            long lidos = 0;
            int faixa = -1;
            boolean fimE = false, fimS = false;
            while (!fimS) {
                if (!fimE) {
                    int i = c.dequeueInputBuffer(10000);
                    if (i >= 0) {
                        ByteBuffer e = c.getInputBuffer(i);
                        int n = Som.cheio(in, b);
                        long us = lidos * 1000000L / Projeto.BYTES_SEG;
                        if (n <= 0) { c.queueInputBuffer(i, 0, 0, us, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fimE = true; }
                        else {
                            Som.aplica(b, n, g);
                            e.clear();
                            e.put(b, 0, n);
                            c.queueInputBuffer(i, 0, n, us, 0);
                            lidos += n;
                        }
                    }
                }
                for (int o; (o = c.dequeueOutputBuffer(bi, fimE ? 10000 : 0)) != MediaCodec.INFO_TRY_AGAIN_LATER; ) {
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { faixa = m.addTrack(c.getOutputFormat()); m.start(); muxOn = true; }
                    else if (o >= 0) {
                        if (muxOn && bi.size > 0 && (bi.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) m.writeSampleData(faixa, c.getOutputBuffer(o), bi);
                        c.releaseOutputBuffer(o, false);
                        if ((bi.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) { fimS = true; break; }
                    }
                }
            }
            m.stop();
        } finally {
            c.release();
            if (m != null) m.release();
        }
    }
}
