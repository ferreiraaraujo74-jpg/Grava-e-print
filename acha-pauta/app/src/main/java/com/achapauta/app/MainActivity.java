package com.achapauta.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    /** O app só conversa com estes endereços. */
    private static final Set<String> SITES = new HashSet<>(Arrays.asList(
            "news.google.com", "www.youtube.com", "www.googleapis.com", "generativelanguage.googleapis.com"));

    WebView web;
    private final ExecutorService fila = Executors.newFixedThreadPool(4);
    private String recebido = "";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        web.setBackgroundColor(0xFF0D0D0D);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return true; // nenhum site abre dentro do app
            }
        });
        web.addJavascriptInterface(new Ponte(), "Ponte");
        setContentView(web);
        if (b == null) lerCompartilhado(getIntent());
        web.loadUrl("file:///android_asset/index.html");
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        lerCompartilhado(i);
        web.evaluateJavascript("window.chegou&&chegou()", null);
    }

    private synchronized void lerCompartilhado(Intent i) {
        if (i != null && Intent.ACTION_SEND.equals(i.getAction())) {
            CharSequence t = i.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if (t != null) recebido = t.toString();
        }
    }

    private synchronized String pegarRecebido() {
        String r = recebido;
        recebido = "";
        return r;
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("window.voltar?voltar():false", v -> {
            if (!"true".equals(v)) moveTaskToBack(true);
        });
    }

    @Override
    protected void onDestroy() {
        fila.shutdownNow();
        web.destroy();
        super.onDestroy();
    }

    private SharedPreferences chaves() {
        return getSharedPreferences("chaves", MODE_PRIVATE);
    }

    private SharedPreferences dados() {
        return getSharedPreferences("dados", MODE_PRIVATE);
    }

    private void responder(int id, int status, String corpo) {
        runOnUiThread(() -> {
            if (!isDestroyed()) web.evaluateJavascript("resposta(" + id + "," + status + "," + JSONObject.quote(corpo) + ")", null);
        });
    }

    private void buscar(int id, String endereco, String corpo, String chave) {
        HttpURLConnection c = null;
        try {
            URL u = new URL(endereco);
            if (!"https".equals(u.getProtocol()) || !SITES.contains(u.getHost())) {
                responder(id, 0, "endereço não permitido");
                return;
            }
            c = (HttpURLConnection) u.openConnection();
            c.setConnectTimeout(20000);
            c.setReadTimeout(corpo.isEmpty() ? 30000 : 180000);
            c.setRequestProperty("Accept-Language", "pt-BR,pt;q=0.9");
            // a chave vai no cabeçalho, nunca no endereço, e só para as APIs do Google
            if (!chave.isEmpty() && u.getHost().endsWith(".googleapis.com")) {
                c.setInstanceFollowRedirects(false);
                c.setRequestProperty("X-goog-api-key", chaves().getString(chave, ""));
            }
            if (!corpo.isEmpty()) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                try (OutputStream o = c.getOutputStream()) {
                    o.write(corpo.getBytes(StandardCharsets.UTF_8));
                }
            }
            int s = c.getResponseCode();
            ByteArrayOutputStream r = new ByteArrayOutputStream();
            try (InputStream e = s >= 400 ? c.getErrorStream() : c.getInputStream()) {
                byte[] p = new byte[16384];
                int n;
                while (e != null && (n = e.read(p)) > 0) {
                    r.write(p, 0, n);
                    if (r.size() > 8_000_000) throw new java.io.IOException("resposta grande demais");
                }
            }
            responder(id, s, r.toString("UTF-8"));
        } catch (Exception e) {
            responder(id, 0, String.valueOf(e.getMessage()));
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private class Ponte {
        @JavascriptInterface
        public void pedir(int id, String endereco, String corpo, String chave) {
            fila.execute(() -> buscar(id, endereco, corpo, chave));
        }

        /** A tela só sabe se existe uma chave; o valor nunca volta para ela. */
        @JavascriptInterface
        public boolean temChave(String qual) {
            return !chaves().getString(qual, "").isEmpty();
        }

        @JavascriptInterface
        public void guardarChave(String qual, String valor) {
            chaves().edit().putString(qual, valor.trim()).apply();
        }

        @JavascriptInterface
        public String ler(String k) {
            return dados().getString(k, "");
        }

        @JavascriptInterface
        public void gravar(String k, String v) {
            dados().edit().putString(k, v).apply();
        }

        @JavascriptInterface
        public String recebido() {
            return pegarRecebido();
        }

        @JavascriptInterface
        public void copiar(String t) {
            runOnUiThread(() -> getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Acha Pauta", t)));
        }

        @JavascriptInterface
        public void compartilhar(String t) {
            runOnUiThread(() -> startActivity(Intent.createChooser(
                    new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), "Compartilhar")));
        }

        @JavascriptInterface
        public void abrir(String endereco) {
            Uri u = Uri.parse(endereco);
            if (!"https".equals(u.getScheme()) && !"http".equals(u.getScheme())) return;
            runOnUiThread(() -> {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, u));
                } catch (Exception e) {
                    web.evaluateJavascript("aviso('Não achei um app para abrir esse link.')", null);
                }
            });
        }
    }
}
