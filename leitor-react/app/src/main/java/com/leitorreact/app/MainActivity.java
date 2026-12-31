package com.leitorreact.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.content.res.AssetFileDescriptor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.channels.FileChannel;

/** Mostra o Leitor e entrega a ele a escolha do vídeo e a galeria. */
public class MainActivity extends Activity {
    // endereço interno e seguro da tela do app
    private static final String HOST = "appassets.androidplatform.net";
    private static final String PAGINA = "https://" + HOST + "/index.html";
    private WebView web;
    private ValueCallback<Uri[]> escolha;
    private boolean pedindoVideo;
    private volatile Uri video;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        web = new WebView(this);
        web.setBackgroundColor(0xFF0D0D0D);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setTextZoom(100);
        web.addJavascriptInterface(new Ponte(), "App");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (HOST.equals(u.getHost()) && "/index.html".equals(u.getPath())) {
                    try {
                        return new WebResourceResponse("text/html", "utf-8", getAssets().open("index.html"));
                    } catch (IOException e) {
                        return null;
                    }
                }
                return null;
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (HOST.equals(u.getHost())) return false;
                if ("https".equals(u.getScheme())) { // links de fora abrem no navegador
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, u));
                    } catch (Exception ignored) {
                    }
                }
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> retorno, FileChooserParams p) {
                if (escolha != null) escolha.onReceiveValue(null);
                escolha = retorno;
                pedindoVideo = p.getAcceptTypes().length > 0 && p.getAcceptTypes()[0].startsWith("video");
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType(pedindoVideo ? "video/*" : "*/*");
                try {
                    startActivityForResult(i, 1);
                } catch (Exception e) {
                    escolha = null;
                    return false;
                }
                return true;
            }
        });
        web.loadUrl(PAGINA);
    }

    @Override
    protected void onActivityResult(int c, int r, Intent d) {
        super.onActivityResult(c, r, d);
        if (c != 1 || escolha == null) return;
        Uri u = r == RESULT_OK && d != null ? d.getData() : null;
        if (u != null && pedindoVideo) video = u;
        escolha.onReceiveValue(u == null ? null : new Uri[]{u});
        escolha = null;
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("window.voltar?voltar():false", v -> {
            if (!"true".equals(v)) moveTaskToBack(true);
        });
    }

    @Override
    protected void onDestroy() {
        web.destroy();
        super.onDestroy();
    }

    /** Salva os arquivos na galeria (vídeos) ou em Downloads (projetos). */
    private class Ponte {
        private Uri uri;
        private OutputStream saida;

        private Uri pronto;
        private String tipoPronto = "";
        private volatile String erro = "";
        private String onde = "";

        private boolean abrirSaida(Uri colecao, String pasta, String nome, String tipo) {
            try {
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, nome);
                v.put(MediaStore.MediaColumns.MIME_TYPE, tipo);
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, pasta + "/Leitor React");
                v.put(MediaStore.MediaColumns.IS_PENDING, 1);
                uri = getContentResolver().insert(colecao, v);
                saida = uri == null ? null : getContentResolver().openOutputStream(uri);
                if (saida == null) throw new IOException("o Android não criou o arquivo");
                onde = pasta + " > Leitor React > " + nome;
                tipoPronto = tipo;
                return true;
            } catch (Exception e) {
                erro = String.valueOf(e.getMessage());
                cancelar();
                return false;
            }
        }

        /** Tenta a galeria; se o aparelho recusar, usa a pasta Downloads. */
        @JavascriptInterface
        public synchronized boolean comecar(String nome, String tipo) {
            cancelar();
            erro = "";
            String vol = MediaStore.VOLUME_EXTERNAL_PRIMARY;
            return tipo.startsWith("video/") && abrirSaida(MediaStore.Video.Media.getContentUri(vol), Environment.DIRECTORY_MOVIES, nome, tipo)
                    || abrirSaida(MediaStore.Downloads.getContentUri(vol), Environment.DIRECTORY_DOWNLOADS, nome, tipo);
        }

        @JavascriptInterface
        public synchronized boolean pedaco(String b64) {
            try {
                saida.write(Base64.decode(b64, Base64.DEFAULT));
                return true;
            } catch (Exception e) {
                erro = String.valueOf(e.getMessage());
                cancelar();
                return false;
            }
        }

        /** Fecha o arquivo e confere se ele ficou com o tamanho certo. */
        @JavascriptInterface
        public synchronized boolean terminar(double tamanho) {
            try {
                saida.close();
                saida = null;
                try (AssetFileDescriptor f = getContentResolver().openAssetFileDescriptor(uri, "r")) {
                    if (f == null || f.getLength() != (long) tamanho) throw new IOException("o arquivo ficou incompleto. Veja se tem espaço livre no aparelho");
                }
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.IS_PENDING, 0);
                getContentResolver().update(uri, v, null, null);
                pronto = uri;
                uri = null;
                return true;
            } catch (Exception e) {
                erro = String.valueOf(e.getMessage());
                cancelar();
                return false;
            }
        }

        private volatile int progresso;
        private volatile int trabalho; // muda a cada cópia nova ou cancelada

        /** O vídeo escolhido ainda está acessível e é o mesmo que a tela leu? */
        @JavascriptInterface
        public boolean temVideo(double tamanho) {
            if (video == null) return false;
            try (AssetFileDescriptor f = getContentResolver().openAssetFileDescriptor(video, "r")) {
                return f != null && f.getLength() == (long) tamanho;
            } catch (Exception e) {
                return false;
            }
        }

        /** Copia pedaços do vídeo original ("inicio-fim,inicio-fim") para o arquivo aberto, sem recomprimir. */
        @JavascriptInterface
        public synchronized void copiar(String pedacos) {
            final OutputStream destino = saida;
            progresso = 0;
            final int meu = ++trabalho;
            new Thread(() -> {
                try (ParcelFileDescriptor f = getContentResolver().openFileDescriptor(video, "r");
                     FileInputStream entrada = new FileInputStream(f.getFileDescriptor())) {
                    FileChannel canal = entrada.getChannel();
                    String[] lista = pedacos.split(",");
                    long total = 0;
                    long feito = 0;
                    for (String x : lista) {
                        int t = x.indexOf('-');
                        total += Long.parseLong(x.substring(t + 1)) - Long.parseLong(x.substring(0, t));
                    }
                    byte[] b = new byte[1 << 18];
                    for (String x : lista) {
                        int t = x.indexOf('-');
                        long falta = Long.parseLong(x.substring(t + 1)) - Long.parseLong(x.substring(0, t));
                        canal.position(Long.parseLong(x.substring(0, t)));
                        while (falta > 0) {
                            if (meu != trabalho) return;
                            int n = entrada.read(b, 0, (int) Math.min(b.length, falta));
                            if (n < 0) throw new IOException("o vídeo original terminou antes da hora");
                            destino.write(b, 0, n);
                            falta -= n;
                            feito += n;
                            if (meu == trabalho) progresso = (int) Math.min(99, feito * 100 / Math.max(1, total));
                        }
                    }
                    if (meu == trabalho) progresso = 100;
                } catch (Exception e) {
                    if (meu != trabalho) return;
                    erro = String.valueOf(e.getMessage());
                    progresso = -1;
                }
            }).start();
        }

        @JavascriptInterface
        public int progresso() {
            return progresso;
        }

        @JavascriptInterface
        public synchronized String erro() {
            return erro;
        }

        @JavascriptInterface
        public synchronized String onde() {
            return onde;
        }

        /** Manda o último arquivo salvo para outro app, como o CapCut. */
        @JavascriptInterface
        public synchronized void compartilhar() {
            if (pronto == null) return;
            Intent i = new Intent(Intent.ACTION_SEND).setType(tipoPronto).putExtra(Intent.EXTRA_STREAM, pronto);
            i.setClipData(ClipData.newRawUri("", pronto));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            lancar(Intent.createChooser(i, "Enviar para"));
        }

        @JavascriptInterface
        public synchronized void abrir() {
            if (pronto == null) return;
            lancar(new Intent(Intent.ACTION_VIEW).setDataAndType(pronto, tipoPronto).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        }

        private void lancar(Intent i) {
            runOnUiThread(() -> {
                try {
                    startActivity(i);
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "Nenhum app abriu este arquivo.", Toast.LENGTH_LONG).show();
                }
            });
        }

        @JavascriptInterface
        public synchronized void cancelar() {
            trabalho++;
            try {
                if (saida != null) saida.close();
            } catch (IOException ignored) {
            }
            try {
                if (uri != null) getContentResolver().delete(uri, null, null);
            } catch (Exception ignored) {
            }
            saida = null;
            uri = null;
        }
    }
}