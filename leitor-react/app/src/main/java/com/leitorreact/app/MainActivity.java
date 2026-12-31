package com.leitorreact.app;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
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

import java.io.IOException;
import java.io.OutputStream;

/** Mostra o Leitor e entrega a ele a escolha do vídeo e a galeria. */
public class MainActivity extends Activity {
    // endereço interno e seguro da tela do app
    private static final String HOST = "appassets.androidplatform.net";
    private static final String PAGINA = "https://" + HOST + "/index.html";
    private WebView web;
    private ValueCallback<Uri[]> escolha;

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
                boolean video = p.getAcceptTypes().length > 0 && p.getAcceptTypes()[0].startsWith("video");
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType(video ? "video/*" : "*/*");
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

    /** Recebe o arquivo em pedaços e salva: vídeo na galeria, projeto em Downloads. */
    private class Ponte {
        private Uri uri;
        private OutputStream saida;

        @JavascriptInterface
        public synchronized boolean comecar(String nome, String tipo) {
            cancelar();
            try {
                boolean video = tipo.startsWith("video/");
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, nome);
                v.put(MediaStore.MediaColumns.MIME_TYPE, tipo);
                v.put(MediaStore.MediaColumns.RELATIVE_PATH,
                        (video ? Environment.DIRECTORY_MOVIES : Environment.DIRECTORY_DOWNLOADS) + "/Leitor React");
                v.put(MediaStore.MediaColumns.IS_PENDING, 1);
                ContentResolver cr = getContentResolver();
                uri = cr.insert(video ? MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                        : MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v);
                saida = uri == null ? null : cr.openOutputStream(uri);
                return saida != null;
            } catch (Exception e) {
                cancelar();
                return false;
            }
        }

        @JavascriptInterface
        public synchronized boolean pedaco(String b64) {
            try {
                saida.write(Base64.decode(b64, Base64.DEFAULT));
                return true;
            } catch (Exception e) {
                cancelar();
                return false;
            }
        }

        @JavascriptInterface
        public synchronized boolean terminar() {
            try {
                saida.close();
                saida = null;
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.IS_PENDING, 0);
                getContentResolver().update(uri, v, null, null);
                uri = null;
                return true;
            } catch (Exception e) {
                cancelar();
                return false;
            }
        }

        @JavascriptInterface
        public synchronized void cancelar() {
            try {
                if (saida != null) saida.close();
            } catch (IOException ignored) {
            }
            if (uri != null) getContentResolver().delete(uri, null, null);
            saida = null;
            uri = null;
        }
    }
}
