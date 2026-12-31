package com.leitorreact.app;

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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

@RunWith(AndroidJUnit4.class)
public class MontadorTest {
    @Test
    public void juntaFormatosDiferentes() throws Exception {
        Context c = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File d = c.getFilesDir();
        Uri original = Uri.fromFile(new File(d, "original.mp4"));
        CountDownLatch fim = new CountDownLatch(1);
        String[] erro = {""};
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> new Montador().montar(c, Arrays.asList(
                new Montador.Peca(original, 7000, 13000),
                new Montador.Peca(Uri.fromFile(new File(d, "narracao1.mp4")), 0, 0),
                new Montador.Peca(original, 31000, 37000),
                new Montador.Peca(Uri.fromFile(new File(d, "mudo.mp4")), 0, 0),
                new Montador.Peca(Uri.fromFile(new File(d, "narracao2.mp4")), 0, 0)
        ), 720, new File(d, "saida.mp4"), new Montador.Aviso() {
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
        assertTrue("demorou demais", fim.await(8, TimeUnit.MINUTES));
        assertEquals("", erro[0]);
    }
}
