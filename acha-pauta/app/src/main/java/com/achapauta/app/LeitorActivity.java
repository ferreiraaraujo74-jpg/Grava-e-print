package com.achapauta.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Toast;

import org.json.JSONArray;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Mostra a matéria e, só quando a pessoa toca no botão, leva o texto visível para o roteiro. */
public class LeitorActivity extends Activity {
    WebView web;
    private String link;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        link = getIntent().getStringExtra("link");
        web = new WebView(this);
        // sites de notícia precisam disso para abrir; nenhuma função do app fica ao alcance deles
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String e = r.getUrl().getScheme();
                return !"https".equals(e) && !"http".equals(e);
            }
        });
        LinearLayout barra = new LinearLayout(this);
        barra.addView(botao("Fechar", v -> finish()), new LinearLayout.LayoutParams(0, -1, 2));
        barra.addView(botao("Navegador", v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(web.getUrl() == null ? link : web.getUrl())));
            } catch (Exception e) {
                aviso("Não achei um navegador.");
            }
        }), new LinearLayout.LayoutParams(0, -1, 3));
        Button usar = botao("Usar esta matéria", v -> usar());
        usar.setBackgroundTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.destaque)));
        usar.setTextColor(0xFF140900);
        barra.addView(usar, new LinearLayout.LayoutParams(0, -1, 4));
        LinearLayout tudo = new LinearLayout(this);
        tudo.setOrientation(LinearLayout.VERTICAL);
        tudo.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        tudo.addView(barra, new LinearLayout.LayoutParams(-1, Math.round(60 * getResources().getDisplayMetrics().density)));
        setContentView(tudo);
        web.loadUrl(link);
    }

    private Button botao(String t, View.OnClickListener f) {
        Button b = new Button(this);
        b.setText(t);
        b.setAllCaps(false);
        b.setOnClickListener(f);
        return b;
    }

    private void aviso(String t) {
        Toast.makeText(this, t, Toast.LENGTH_LONG).show();
    }

    void usar() {
        String u = web.getUrl();
        if (u == null || "news.google.com".equals(Uri.parse(u).getHost())) {
            aviso("Espere a matéria abrir.");
            return;
        }
        String codigo;
        try (InputStream e = getAssets().open("extrair.js")) {
            byte[] p = new byte[e.available()];
            int n = 0, k;
            while (n < p.length && (k = e.read(p, n, p.length - n)) > 0) n += k;
            codigo = new String(p, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return;
        }
        web.evaluateJavascript(codigo, v -> {
            String t = "";
            try {
                t = new JSONArray("[" + v + "]").optString(0, "");
            } catch (Exception ignored) {
            }
            if (t.split("\\s+").length < 30) {
                aviso("Não achei o texto. Selecione o texto com o dedo e toque de novo em Usar esta matéria.");
                return;
            }
            setResult(RESULT_OK, new Intent().putExtra("link", link).putExtra("texto", t.length() > 8000 ? t.substring(0, 8000) : t));
            finish();
        });
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack() && !String.valueOf(web.getUrl()).startsWith("https://news.google.com")) {
            // a página anterior do Google Notícias só redireciona de volta: nesse caso fecha
            int i = web.copyBackForwardList().getCurrentIndex();
            if (i > 1 || !link.contains("news.google.com")) {
                web.goBack();
                return;
            }
        }
        finish();
    }

    @Override
    protected void onDestroy() {
        web.destroy();
        super.onDestroy();
    }
}
