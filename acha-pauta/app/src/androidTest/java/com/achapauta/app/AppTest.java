package com.achapauta.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Abre o app de verdade, recebe um texto compartilhado e faz uma busca real de matérias. */
@RunWith(AndroidJUnit4.class)
public class AppTest {
    private MainActivity a;

    private String js(String c) throws Exception {
        CountDownLatch l = new CountDownLatch(1);
        String[] r = {""};
        a.runOnUiThread(() -> a.web.evaluateJavascript(c, v -> {
            r[0] = v;
            l.countDown();
        }));
        assertTrue("a tela não respondeu", l.await(30, TimeUnit.SECONDS));
        return r[0];
    }

    private void ate(String c) throws Exception {
        for (int i = 0; i < 90; i++) {
            if ("true".equals(js(c))) return;
            Thread.sleep(500);
        }
        throw new AssertionError("não chegou em: " + c + " | erro na tela: " + js("document.getElementById('erro')&&document.getElementById('erro').textContent"));
    }

    @Test
    public void buscaDeVerdade() throws Exception {
        Instrumentation n = InstrumentationRegistry.getInstrumentation();
        Intent i = new Intent(n.getTargetContext(), MainActivity.class).setAction(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, "O Banco Central decidiu sobre a taxa Selic. A taxa Selic muda os juros, disse o Banco Central.")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        // startActivitySync espera a tela ficar parada e travava no aparelho virtual
        Log.i("AchaPauta", "abrindo");
        n.getTargetContext().startActivity(i);
        for (int k = 0; k < 120 && a == null; k++) {
            Thread.sleep(500);
            n.runOnMainSync(() -> {
                for (Activity x : ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)) a = (MainActivity) x;
            });
        }
        assertTrue("o app não abriu", a != null);
        Log.i("AchaPauta", "aberto");
        ate("typeof P==='object'&&document.getElementById('tr').value.includes('Selic')");
        js("document.getElementById('achar').click()");
        ate("tela===2");
        js("document.getElementById('buscar').click()");
        ate("tela===3");
        Log.i("AchaPauta", "materias=" + js("P.m.length") + " erros=" + js("JSON.stringify(P.erros)") + " primeira=" + js("P.m[0]&&P.m[0].t"));
        assertEquals("\"{}\"", js("JSON.stringify(P.erros)"));
        ate("P.m.length>0");
        // chave falsa: o Google recusa e o app explica, sem travar
        js("Ponte.guardarChave('youtube','falsa');umVideo({busca:'selic'},'7').catch(e=>{window.er=e.message})");
        ate("/não foi aceita/.test(window.er||'')");
        js("Ponte.guardarChave('youtube','')");
    }
}
