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

        // título, canal e capa de um vídeo público, sem chave
        js("window.q={link:'https://youtu.be/jNQXAC9IVRw'};infoLink(q).then(()=>pedir('https://i.ytimg.com/vi/jNQXAC9IVRw/hqdefault.jpg')).then(r=>{q.capa=r.corpo.slice(0,4)+r.status})");
        ate("!!q.capa");
        Log.i("AchaPauta", "link=" + js("JSON.stringify(q)"));
        assertEquals("\"/9j/200\"", js("q.capa"));
        ate("!!q.titulo&&!!q.canal");
        js("window.z=null;umaMateria({busca:'Emerson Zóio'},'365').then(l=>{z=l.slice(0,5).map(x=>x.t)}).catch(e=>{z=[e.message]})");
        ate("!!z");
        Log.i("AchaPauta", "caso real: " + js("JSON.stringify(z)"));
        // print do aparelho diminuído
        java.io.File im = new java.io.File(a.getCacheDir(), "p.png");
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(im)) {
            android.graphics.Bitmap.createBitmap(2400, 1200, android.graphics.Bitmap.Config.ARGB_8888).compress(android.graphics.Bitmap.CompressFormat.PNG, 90, o);
        }
        a.lerImagem(android.net.Uri.fromFile(im));
        ate("(prints[P.id]||'').startsWith('/9j/')");

        // envio do aparelho: lê o arquivo, fala com o Google e a chave falsa é recusada
        java.io.File f = new java.io.File(a.getCacheDir(), "v.mp4");
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) {
            o.write(new byte[200000]);
        }
        a.video = android.net.Uri.fromFile(f);
        js("Ponte.guardarChave('gemini','falsa');window.er='';ir(1);arquivoEscolhido('v.mp4');document.getElementById('tudo').click()");
        ate("/não foi aceita/.test(document.getElementById('erro').textContent)");
        js("Ponte.guardarChave('gemini','')");

        // matérias de verdade: abre, espera sair do Google Notícias e leva o texto
        int lidas = 0;
        for (int k = 0; k < 4 && lidas == 0; k++) {
            js("ir(3);Ponte.lerMateria(P.m[" + k + "].u)");
            LeitorActivity[] l = {null};
            for (int t = 0; t < 40 && l[0] == null; t++) {
                Thread.sleep(500);
                n.runOnMainSync(() -> {
                    for (Activity x : ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED))
                        if (x instanceof LeitorActivity) l[0] = (LeitorActivity) x;
                });
            }
            assertTrue("o leitor não abriu", l[0] != null);
            for (int t = 0; t < 6 && !l[0].isFinishing(); t++) {
                Thread.sleep(5000);
                n.runOnMainSync(l[0]::usar);
                Thread.sleep(1500);
            }
            String[] u = {""};
            n.runOnMainSync(() -> {
                u[0] = l[0].isFinishing() ? "fechou com texto" : String.valueOf(l[0].web.getUrl());
                l[0].finish();
            });
            Thread.sleep(1500);
            lidas = Integer.parseInt(js("Object.keys(P.txt).length"));
            Log.i("AchaPauta", "leitor " + k + ": " + u[0] + " palavras=" + js("conta(Object.values(P.txt)[0]||'')") + " começo=" + js("(Object.values(P.txt)[0]||'').slice(0,120)"));
        }
        assertTrue("nenhuma matéria lida", lidas > 0);
    }
}
