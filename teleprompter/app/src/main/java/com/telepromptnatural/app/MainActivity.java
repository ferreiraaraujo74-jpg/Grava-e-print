package com.telepromptnatural.app;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.AssetFileDescriptor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/** Mostra o teleprompter e entrega a ele a câmera, o microfone e a galeria. */
public class MainActivity extends Activity {
    // endereço interno e seguro: só com https a tela pode usar câmera e microfone
    private static final String HOST = "appassets.androidplatform.net";
    private static final String PAGINA = "https://" + HOST + "/index.html";
    private WebView web;
    private PermissionRequest pedido;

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
        s.setAllowContentAccess(false);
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
                return !PAGINA.equals(r.getUrl().toString()); // nada além do próprio app abre aqui
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(PermissionRequest r) {
                runOnUiThread(() -> pedir(r));
            }
        });
        web.loadUrl(PAGINA);
    }

    private static String permissao(String recurso) {
        if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(recurso)) return Manifest.permission.CAMERA;
        if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(recurso)) return Manifest.permission.RECORD_AUDIO;
        return null;
    }

    private void pedir(PermissionRequest r) {
        if (!HOST.equals(r.getOrigin().getHost())) {
            r.deny();
            return;
        }
        List<String> falta = new ArrayList<>();
        for (String x : r.getResources()) {
            String p = permissao(x);
            if (p != null && checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) falta.add(p);
        }
        if (falta.isEmpty()) {
            liberar(r);
        } else {
            pedido = r;
            requestPermissions(falta.toArray(new String[0]), 1);
        }
    }

    private void liberar(PermissionRequest r) {
        List<String> ok = new ArrayList<>();
        for (String x : r.getResources()) {
            String p = permissao(x);
            if (p != null && checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED) ok.add(x);
        }
        if (ok.size() == r.getResources().length) r.grant(ok.toArray(new String[0]));
        else r.deny();
    }

    @Override
    public void onRequestPermissionsResult(int c, String[] p, int[] g) {
        super.onRequestPermissionsResult(c, p, g);
        if (c == 2) {
            web.evaluateJavascript("window.btPronto&&btPronto()", null);
            return;
        }
        if (pedido != null) {
            PermissionRequest r = pedido;
            pedido = null;
            liberar(r);
        }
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

    /** Recebe o arquivo em pedaços e salva na galeria (Filmes ou Música). */
    private class Ponte {
        private Uri uri;
        private OutputStream saida;

        /** Pede a permissão do fone Bluetooth. Devolve true quando não há nada a pedir. */
        @JavascriptInterface
        public boolean bluetooth() {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                    || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) return true;
            runOnUiThread(() -> requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, 2));
            return false;
        }

        private Uri pronto;
        private String tipoPronto = "";
        private String erro = "";
        private String onde = "";

        private boolean abrirSaida(Uri colecao, String pasta, String nome, String tipo) {
            try {
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, nome);
                v.put(MediaStore.MediaColumns.MIME_TYPE, tipo);
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, pasta + "/Teleprompter Natural");
                v.put(MediaStore.MediaColumns.IS_PENDING, 1);
                uri = getContentResolver().insert(colecao, v);
                saida = uri == null ? null : getContentResolver().openOutputStream(uri);
                if (saida == null) throw new IOException("o Android não criou o arquivo");
                onde = pasta + " > Teleprompter Natural > " + nome;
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
            boolean video = tipo.startsWith("video/");
            String vol = MediaStore.VOLUME_EXTERNAL_PRIMARY;
            return abrirSaida(video ? MediaStore.Video.Media.getContentUri(vol) : MediaStore.Audio.Media.getContentUri(vol),
                    video ? Environment.DIRECTORY_MOVIES : Environment.DIRECTORY_MUSIC, nome, tipo)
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
