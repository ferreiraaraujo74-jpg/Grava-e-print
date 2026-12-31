package com.leitorshorts.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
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

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.List;

/** Mostra o Leitor e entrega a ele a escolha do vídeo e a galeria. */
public class MainActivity extends Activity {
    // endereço interno e seguro da tela do app
    private static final String HOST = "appassets.androidplatform.net";
    private static final String PAGINA = "https://" + HOST + "/index.html";
    private WebView web;
    private ValueCallback<Uri[]> escolha;
    private boolean pedindoVideo;
    private volatile Uri video;
    private final Handler principal = new Handler(Looper.getMainLooper());
    private final Montador montador = new Montador();
    private volatile int montagem;
    private volatile int vezMontagem;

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
        if (c == 2) {
            List<Uri> l = new ArrayList<>();
            if (r == RESULT_OK && d != null) {
                if (d.getClipData() != null) {
                    for (int i = 0; i < d.getClipData().getItemCount(); i++) l.add(d.getClipData().getItemAt(i).getUri());
                } else if (d.getData() != null) {
                    l.add(d.getData());
                }
            }
            new Thread(() -> devolver(l)).start();
            return;
        }
        if (c != 1 || escolha == null) return;
        Uri u = r == RESULT_OK && d != null ? d.getData() : null;
        if (u != null && pedindoVideo) video = u;
        escolha.onReceiveValue(u == null ? null : new Uri[]{u});
        escolha = null;
    }

    /** Lê nome e duração dos vídeos de narração e entrega para a tela. */
    private void devolver(List<Uri> lista) {
        JSONArray a = new JSONArray();
        for (Uri u : lista) {
            try { // para o projeto continuar abrindo esse vídeo outro dia
                getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {
            }
            String nome = "vídeo";
            double dur = 0;
            try (Cursor q = getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (q != null && q.moveToFirst() && q.getString(0) != null) nome = q.getString(0);
            } catch (Exception ignored) {
            }
            MediaMetadataRetriever m = new MediaMetadataRetriever();
            try {
                m.setDataSource(this, u);
                dur = Long.parseLong(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)) / 1000.0;
            } catch (Exception ignored) {
            }
            try {
                m.release();
            } catch (Exception ignored) {
            }
            try {
                a.put(new JSONObject().put("u", u.toString()).put("n", nome).put("d", dur));
            } catch (JSONException ignored) {
            }
        }
        runOnUiThread(() -> web.evaluateJavascript("window.narracoes&&narracoes(" + a + ")", null));
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("window.voltar?voltar():false", v -> {
            if (!"true".equals(v)) moveTaskToBack(true);
        });
    }

    @Override
    protected void onDestroy() {
        montador.cancelar();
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
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, pasta + "/Leitor Shorts");
                v.put(MediaStore.MediaColumns.IS_PENDING, 1);
                uri = getContentResolver().insert(colecao, v);
                saida = uri == null ? null : getContentResolver().openOutputStream(uri);
                if (saida == null) throw new IOException("o Android não criou o arquivo");
                onde = pasta + " > Leitor Shorts > " + nome;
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

        @JavascriptInterface
        public void escolherNarracao(boolean varios) {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("video/*")
                    .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, varios)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            runOnUiThread(() -> {
                try {
                    startActivityForResult(i, 2);
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "Não encontrei um app para escolher vídeos.", Toast.LENGTH_LONG).show();
                }
            });
        }

        @JavascriptInterface
        public void abrirUri(String u) {
            lancar(new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(u), "video/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        }

        /** Monta o vídeo completo. pecas: [{u, a, b}]; sem u, é um trecho do vídeo original. */
        @JavascriptInterface
        public void montar(String pecas, int lado, String nome, String titulo, String quadro) {
            montagem = 0;
            erro = "";
            List<Montador.Peca> l = new ArrayList<>();
            try {
                JSONArray a = new JSONArray(pecas);
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.getJSONObject(i);
                    Uri u = o.has("u") ? Uri.parse(o.getString("u")) : video;
                    try (AssetFileDescriptor f = getContentResolver().openAssetFileDescriptor(u, "r")) {
                        if (f == null) throw new IOException();
                    } catch (Exception e) {
                        throw new IOException(o.has("u") ? "um vídeo de narração foi apagado ou mudou de lugar. Escolha ele de novo" : "escolha o vídeo original de novo");
                    }
                    l.add(new Montador.Peca(u, o.optLong("a"), o.optLong("b"), !o.has("u")));
                }
            } catch (Exception e) {
                erro = String.valueOf(e.getMessage());
                montagem = -1;
                return;
            }
            File temp = new File(getCacheDir(), "montagem.mp4");
            final File pasta = new File(getCacheDir(), "pecas");
            final int vez = ++vezMontagem;
            new Thread(() -> {
                List<Montador.Peca> certas;
                try {
                    certas = Montador.preparar(MainActivity.this, l, pasta);
                } catch (Exception e) {
                    if (vez != vezMontagem) return;
                    erro = "não consegui ler um dos vídeos (" + e.getMessage() + ")";
                    montagem = -1;
                    return;
                }
                principal.post(() -> comecarMontagem(certas, lado, titulo, quadro, nome, temp, pasta, vez));
            }).start();
        }

        private void comecarMontagem(List<Montador.Peca> l, int lado, String titulo, String quadro, String nome, File temp, File pasta, int vez) {
                if (vez != vezMontagem) return;
                montador.cancelar();
                temp.delete();
                try {
                    montador.montar(MainActivity.this, l, lado, titulo, quadro, temp, new Montador.Aviso() {
                        @Override
                        public void pronto() {
                            Montador.limpar(pasta);
                            montagem = 98;
                            new Thread(() -> guardar(temp, nome, vez)).start();
                        }

                        @Override
                        public void falhou(String motivo) {
                            Montador.limpar(pasta);
                            temp.delete();
                            erro = motivo;
                            montagem = -1;
                        }
                    });
                } catch (Exception e) {
                    erro = String.valueOf(e.getMessage());
                    montagem = -1;
                    return;
                }
                acompanhar(vez);
        }

        private void acompanhar(int vez) {
            if (vez != vezMontagem || montagem < 0 || montagem >= 98) return;
            montagem = Math.min(97, montador.progresso(montagem));
            principal.postDelayed(() -> acompanhar(vez), 400);
        }

        private void guardar(File temp, String nome, int vez) {
            boolean ok = comecar(nome, "video/mp4");
            if (ok) {
                try (FileInputStream e = new FileInputStream(temp)) {
                    byte[] b = new byte[1 << 18];
                    for (int n = e.read(b); n > 0; n = e.read(b)) saida.write(b, 0, n);
                    ok = terminar(temp.length());
                } catch (Exception x) {
                    erro = String.valueOf(x.getMessage());
                    cancelar();
                    ok = false;
                }
            }
            temp.delete();
            if (vez == vezMontagem) montagem = ok ? 100 : -1;
        }

        @JavascriptInterface
        public int montagem() {
            return montagem;
        }

        @JavascriptInterface
        public void cancelarMontagem() {
            principal.post(() -> {
                vezMontagem++;
                montador.cancelar();
                new File(getCacheDir(), "montagem.mp4").delete();
                Montador.limpar(new File(getCacheDir(), "pecas"));
            });
        }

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