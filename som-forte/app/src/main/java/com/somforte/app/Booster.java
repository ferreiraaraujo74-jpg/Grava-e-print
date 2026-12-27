package com.somforte.app;

import android.media.audiofx.DynamicsProcessing;
import android.media.audiofx.Equalizer;
import android.media.audiofx.LoudnessEnhancer;

/** Reforço no som geral (sessão 0). Usa DynamicsProcessing e, se o aparelho recusar, LoudnessEnhancer + Equalizer. */
final class Booster {
    static final String[] MODES = {"Normal", "Passos", "Voz", "Música", "Jogo equilibrado"};
    /** Limite de cima de cada faixa, em Hz. */
    private static final float[] CUT = {120, 300, 1000, 2000, 4500, 20000};
    /** Ganho de cada faixa, em dB, por modo. */
    private static final float[][] GAIN = {
            {0, 0, 0, 0, 0, 0},
            {-9, -5, -1, 3, 5, 0},
            {-6, -2, 2, 4, 2, -2},
            {4, 2, 0, 0, 2, 3},
            {-4, -2, 0, 1, 2, 0}};
    /** Faixas do controle de tiros, em Hz. */
    private static final float[] SHOT_CUT = {250, 5000, 20000};

    static boolean isGame(int mode) {
        return mode == 1 || mode == 4;
    }

    /** Prioridade alta, para outro app não tomar o controle do efeito. */
    private static final int PRIORITY = 1000;

    private DynamicsProcessing dp;
    private LoudnessEnhancer loud;
    private Equalizer eq;

    /** Devolve true se o aparelho aceitou algum dos reforços. */
    boolean start(int db, int mode, int shots) {
        release();
        try {
            DynamicsProcessing.Config c = new DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_TIME_RESOLUTION, 2,
                    true, CUT.length, true, SHOT_CUT.length, false, 0, true)
                    .setPreferredFrameDuration(10f).build();
            dp = new DynamicsProcessing(PRIORITY, 0, c);
            update(db, mode, shots);
            dp.setEnabled(true);
            if (dp.hasControl() && dp.getEnabled()) return true;
        } catch (RuntimeException e) {
            // tenta o plano B abaixo
        }
        release();
        boolean ok = false;
        try {
            loud = new LoudnessEnhancer(0);
            update(db, mode, shots);
            loud.setEnabled(true);
            ok = loud.hasControl() && loud.getEnabled();
        } catch (RuntimeException e) {
            loud = null;
        }
        try {
            eq = new Equalizer(PRIORITY, 0);
            update(db, mode, shots);
            eq.setEnabled(true);
        } catch (RuntimeException e) {
            eq = null;
        }
        if (!ok) release();
        return ok;
    }

    /** shots: de 0 (não segura) a 10 (segura muito) os sons fortes, como tiro e explosão. */
    void update(int db, int mode, int shots) {
        if (dp != null) {
            DynamicsProcessing.Eq e = new DynamicsProcessing.Eq(true, true, CUT.length);
            for (int i = 0; i < CUT.length; i++) {
                e.getBand(i).setCutoffFrequency(CUT[i]);
                e.getBand(i).setGain(GAIN[mode][i]);
            }
            dp.setPreEqAllChannelsTo(e);
            dp.setInputGainAllChannelsTo(db);
            // Só age nos sons fortes. O passo fica abaixo do limiar e mantém a diferença entre os lados.
            int hold = isGame(mode) ? shots : 0;
            DynamicsProcessing.Mbc m = new DynamicsProcessing.Mbc(true, true, SHOT_CUT.length);
            float limit = Math.min(-8f, -26f + db);
            for (int i = 0; i < SHOT_CUT.length; i++) {
                m.setBand(i, new DynamicsProcessing.MbcBand(true, SHOT_CUT[i],
                        2f, 90f, 1f + hold * 0.6f, limit, 6f, -90f, 1f, 0f, hold * 0.4f));
            }
            dp.setMbcAllChannelsTo(m);
            // segura os picos para não estourar
            dp.setLimiterAllChannelsTo(new DynamicsProcessing.Limiter(true, true, 0, 1f, 60f, 10f, -2f, 0f));
        }
        if (loud != null) loud.setTargetGain(db * 100);
        if (eq != null) {
            short[] range = eq.getBandLevelRange();
            for (short b = 0; b < eq.getNumberOfBands(); b++) {
                float hz = eq.getCenterFreq(b) / 1000f;
                int i = 0;
                while (i < CUT.length - 1 && hz > CUT[i]) i++;
                int mb = Math.round(GAIN[mode][i] * 100);
                eq.setBandLevel(b, (short) Math.max(range[0], Math.min(range[1], mb)));
            }
        }
    }

    /** O sistema de som às vezes reinicia ou outro app toma o efeito; aí é preciso ligar de novo. */
    boolean healthy() {
        try {
            if (dp != null) return dp.hasControl() && dp.getEnabled();
            return loud != null && loud.hasControl() && loud.getEnabled();
        } catch (RuntimeException e) {
            return false;
        }
    }

    void release() {
        if (dp != null) dp.release();
        if (loud != null) loud.release();
        if (eq != null) eq.release();
        dp = null;
        loud = null;
        eq = null;
    }
}
