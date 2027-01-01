package com.achapauta.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.util.Base64;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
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
            "news.google.com", "www.youtube.com", "www.googleapis.com", "i.ytimg.com", "generativelanguage.googleapis.com"));

    private static final int PEDE_VIDEO = 1, PEDE_MATERIA = 2, PEDE_IMAGEM = 3;
    private static final long TETO = 2_000_000_000L;

    WebView web;
    volatile Uri video;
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
        else if (b.getString("video") != null) video = Uri.parse(b.getString("video"));
        web.loadUrl("file:///android_asset/index.html");
    }

    @Override
    protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        if (video != null) b.putString("video", video.toString());
    }

    @Override
    protected void onActivityResult(int pedido, int ok, Intent i) {
        super.onActivityResult(pedido, ok, i);
        if (ok != RESULT_OK || i == null) return;
        if (pedido == PEDE_VIDEO && i.getData() != null) {
            video = i.getData();
            String nome = "vídeo";
            try (Cursor q = getContentResolver().query(video, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (q != null && q.moveToFirst() && q.getString(0) != null) nome = q.getString(0);
            } catch (Exception ignored) {
            }
            web.evaluateJavascript("arquivoEscolhido(" + JSONObject.quote(nome) + ")", null);
        } else if (pedido == PEDE_IMAGEM && i.getData() != null) {
            Uri u = i.getData();
            fila.execute(() -> lerImagem(u));
        } else if (pedido == PEDE_MATERIA) {
            web.evaluateJavascript("materiaLida(" + JSONObject.quote(i.getStringExtra("link")) + "," + JSONObject.quote(i.getStringExtra("texto")) + ")", null);
        }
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

    private static String lerCorpo(HttpURLConnection c) throws IOException {
        return new String(lerBytes(c), StandardCharsets.UTF_8);
    }

    private static byte[] lerBytes(HttpURLConnection c) throws IOException {
        ByteArrayOutputStream r = new ByteArrayOutputStream();
        try (InputStream e = c.getResponseCode() >= 400 ? c.getErrorStream() : c.getInputStream()) {
            byte[] p = new byte[16384];
            int n;
            while (e != null && (n = e.read(p)) > 0) {
                r.write(p, 0, n);
                if (r.size() > 8_000_000) throw new IOException("resposta grande demais");
            }
        }
        return r.toByteArray();
    }

    /** Diminui o print antes de mandar, para gastar pouca internet e pouca cota. */
    void lerImagem(Uri u) {
        String r = "";
        try {
            Bitmap b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), u), (d, info, f) -> {
                d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                double k = Math.min(1, 1280.0 / Math.max(w, h));
                d.setTargetSize(Math.max(1, (int) (w * k)), Math.max(1, (int) (h * k)));
            });
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.JPEG, 80, o);
            r = Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP);
        } catch (Exception ignored) {
        }
        String b64 = r;
        runOnUiThread(() -> {
            if (!isDestroyed()) web.evaluateJavascript("imagemEscolhida('" + b64 + "')", null);
        });
    }

    private void telaAcesa(boolean sim) {
        runOnUiThread(() -> {
            if (sim) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        });
    }

    /** Envia o vídeo escolhido para a área de arquivos do Gemini, direto do aparelho, sem carregar tudo na memória. */
    private void enviar(int id) {
        HttpURLConnection c = null;
        telaAcesa(true);
        try {
            Uri u = video;
            if (u == null) throw new IOException("escolha o vídeo de novo");
            long tam;
            try (AssetFileDescriptor f = getContentResolver().openAssetFileDescriptor(u, "r")) {
                tam = f == null ? -1 : f.getLength();
            }
            if (tam <= 0) throw new IOException("não consegui ler o tamanho do vídeo. Salve o arquivo no aparelho e escolha de novo");
            if (tam > TETO) throw new IOException("o vídeo passa de 2 GB");
            String tipo = getContentResolver().getType(u);
            if (tipo == null || !tipo.startsWith("video/")) tipo = "video/mp4";
            if (tipo.equals("video/quicktime")) tipo = "video/mov";

            c = (HttpURLConnection) new URL("https://generativelanguage.googleapis.com/upload/v1beta/files").openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(20000);
            c.setReadTimeout(60000);
            c.setDoOutput(true);
            c.setRequestProperty("X-goog-api-key", chaves().getString("gemini", ""));
            c.setRequestProperty("X-Goog-Upload-Protocol", "resumable");
            c.setRequestProperty("X-Goog-Upload-Command", "start");
            c.setRequestProperty("X-Goog-Upload-Header-Content-Length", String.valueOf(tam));
            c.setRequestProperty("X-Goog-Upload-Header-Content-Type", tipo);
            c.setRequestProperty("Content-Type", "application/json");
            try (OutputStream o = c.getOutputStream()) {
                o.write("{\"file\":{\"display_name\":\"video\"}}".getBytes(StandardCharsets.UTF_8));
            }
            String corpo = lerCorpo(c), destino = c.getHeaderField("X-Goog-Upload-URL");
            if (c.getResponseCode() != 200 || destino == null) {
                responder(id, c.getResponseCode() == 200 ? 500 : c.getResponseCode(), corpo);
                return;
            }
            c.disconnect();
            URL d = new URL(destino);
            if (!"https".equals(d.getProtocol()) || !d.getHost().endsWith(".googleapis.com")) throw new IOException("endereço de envio inesperado");

            c = (HttpURLConnection) d.openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(20000);
            c.setReadTimeout(300000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setFixedLengthStreamingMode(tam);
            c.setRequestProperty("Content-Type", tipo);
            c.setRequestProperty("X-Goog-Upload-Offset", "0");
            c.setRequestProperty("X-Goog-Upload-Command", "upload, finalize");
            try (InputStream e = getContentResolver().openInputStream(u); OutputStream o = c.getOutputStream()) {
                if (e == null) throw new IOException("não consegui abrir o vídeo");
                byte[] p = new byte[65536];
                long foi = 0;
                int n, ultimo = -1;
                while ((n = e.read(p)) > 0) {
                    o.write(p, 0, n);
                    foi += n;
                    int pc = (int) (foi * 100 / tam);
                    if (pc != ultimo) {
                        ultimo = pc;
                        runOnUiThread(() -> {
                            if (!isDestroyed()) web.evaluateJavascript("progresso(" + pc + ")", null);
                        });
                    }
                }
            }
            responder(id, c.getResponseCode(), lerCorpo(c));
        } catch (Exception e) {
            responder(id, 0, "envio: " + e.getMessage());
        } finally {
            if (c != null) c.disconnect();
            telaAcesa(false);
        }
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
            c.setReadTimeout(corpo.isEmpty() ? 30000 : 300000);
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
            // a capa do vídeo volta em base64, para ir junto no pedido à IA
            responder(id, c.getResponseCode(), "i.ytimg.com".equals(u.getHost()) ? Base64.encodeToString(lerBytes(c), Base64.NO_WRAP) : lerCorpo(c));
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

        @JavascriptInterface
        public void escolherVideo() {
            escolher("video/*", PEDE_VIDEO);
        }

        @JavascriptInterface
        public void escolherImagem() {
            escolher("image/*", PEDE_IMAGEM);
        }

        private void escolher(String tipo, int pedido) {
            runOnUiThread(() -> {
                try {
                    startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(tipo), pedido);
                } catch (Exception e) {
                    web.evaluateJavascript("aviso('Não achei um app de arquivos neste aparelho.')", null);
                }
            });
        }

        @JavascriptInterface
        public void enviarVideo(int id) {
            fila.execute(() -> enviar(id));
        }

        @JavascriptInterface
        public void lerMateria(String link) {
            if (!link.startsWith("https://") && !link.startsWith("http://")) return;
            runOnUiThread(() -> startActivityForResult(new Intent(MainActivity.this, LeitorActivity.class).putExtra("link", link), PEDE_MATERIA));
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
