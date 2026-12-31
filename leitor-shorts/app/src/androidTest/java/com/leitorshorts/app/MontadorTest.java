package com.leitorshorts.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.net.Uri;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

@RunWith(AndroidJUnit4.class)
public class MontadorTest {
    private final Context c = InstrumentationRegistry.getInstrumentation().getTargetContext();

    private Montador.Peca original(long s) {
        return new Montador.Peca(Uri.fromFile(new File(c.getFilesDir(), "original.mp4")), s * 1000, (s + 6) * 1000, true);
    }

    private Montador.Peca inteiro(String n) {
        return new Montador.Peca(Uri.fromFile(new File(c.getFilesDir(), n + ".mp4")), 0, 0, false);
    }

    private void montar(String nome, String quadro, Montador.Peca... pecas) throws Exception {
        CountDownLatch fim = new CountDownLatch(1);
        String[] erro = {""};
        List<Montador.Peca> certas = Montador.preparar(c, Arrays.asList(pecas), new File(c.getCacheDir(), "pecas"));
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> new Montador().montar(c, certas, 720, "Título de teste: olha só o que ele falou", quadro,
                new File(c.getFilesDir(), "saida_" + nome + ".mp4"), new Montador.Aviso() {
                    @Override
                    public void pronto() {
                        fim.countDown();
                    }

                    @Override
                    public void falhou(String motivo) {
                        erro[0] = motivo;
                        fim.countDown();
                    }
                }));
        assertTrue("demorou demais", fim.await(9, TimeUnit.MINUTES));
        assertEquals("", erro[0]);
    }

    /** Catorze pedaços: o som não pode ir desandando ao longo do vídeo. */
    @Test
    public void reactCompleto() throws Exception {
        Montador.Peca a = original(7), b = original(31), x = inteiro("narracao1"), y = inteiro("narracao2");
        montar("react", "inteiro", a, x, b, y, a, x, b, y, a, x, b, y, y, x);
    }

    @Test
    public void pedacoSemSom() throws Exception {
        montar("mudo", "perto", original(7), inteiro("mudo"), inteiro("narracao1"), inteiro("mudo"), inteiro("narracao2"), original(31));
    }
}
