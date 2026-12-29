package com.gravavoz.app;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

import java.io.IOException;
import java.util.List;

public class MainActivity extends Activity {
    private static final int LARANJA = 0xFFFF7A1A, PRETO = 0xFF17110D, CINZA = 0xFF3A2F27, CLARO = 0xFFF7EFE8, APAGADO = 0xFFB8ABA0;
    private final Handler h = new Handler(Looper.getMainLooper());
    private TextView nome, tempo, estado, aviso, pos;
    private Button grava, ouve, final5, refaz, corta, icone, salvaM, salvaW, manda, desfaz, mic, todas, traz;
    private View nivel;
    private LinearLayout nivelCx, depois, lista;
    private SeekBar barra;
    private boolean arrastando, quisIcone;
    private Runnable aoPermitir;
    private String listaDe = "";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Estado.iniciar(this);
        ScrollView sc = new ScrollView(this);
        sc.setFillViewport(true);
        LinearLayout fora = new LinearLayout(this);
        fora.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout c = new LinearLayout(this) {
            @Override protected void onMeasure(int w, int hh) {
                super.onMeasure(MeasureSpec.makeMeasureSpec(Math.min(MeasureSpec.getSize(w), dp(620)), MeasureSpec.EXACTLY), hh);
            }
        };
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(20), dp(20), dp(20), dp(40));
        fora.addView(c, new LinearLayout.LayoutParams(-1, -2));
        sc.addView(fora);

        nome = texto(c, "", 20, CLARO, true);
        nome.setPadding(0, dp(10), 0, dp(10));
        nome.setOnClickListener(v -> renomear());
        tempo = texto(c, "00:00", 68, LARANJA, true);
        tempo.setIncludeFontPadding(false);
        estado = texto(c, "", 17, APAGADO, false);
        nivelCx = new LinearLayout(this);
        nivelCx.setBackground(fundo(CINZA, 8));
        nivel = new View(this);
        nivelCx.addView(nivel, new LinearLayout.LayoutParams(0, -1));
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, dp(16));
        np.topMargin = dp(12);
        c.addView(nivelCx, np);
        aviso = texto(c, "", 16, 0xFFFFC9A3, true);

        grava = botao(c, "Gravar", LARANJA, PRETO, v -> {
            if (Estado.gravando) { Estado.pausar(); tela(); } else if (Estado.contagem > 0) IconeService.mandar(this, IconeService.ALTERNAR); else comMic(() -> IconeService.mandar(this, IconeService.GRAVAR));
        });
        grava.setTextSize(24);
        grava.getLayoutParams().height = dp(78);
        icone = botao(c, "Ligar ícone flutuante", CLARO, PRETO, v -> { if (IconeService.comIcone) stopService(new Intent(this, IconeService.class)); else ligarIcone(); });

        desfaz = botao(c, "Desfazer o que apaguei", CLARO, PRETO, v -> {
            if (Estado.ocupado() || Estado.atual == null) return;
            Estado.parar();
            try { if (Estado.atual.desfazer()) { Estado.posicao = Estado.atual.bytes(); Estado.aviso = "Voltou como estava."; } } catch (IOException e) { Estado.aviso = "Não consegui desfazer."; }
            tela();
        });

        depois = new LinearLayout(this);
        depois.setOrientation(LinearLayout.VERTICAL);
        c.addView(depois);
        titulo(depois, "Ouvir e corrigir");
        pos = texto(depois, "", 16, APAGADO, false);
        barra = new SeekBar(this);
        barra.setMax(1000);
        barra.setPadding(dp(16), dp(14), dp(16), dp(14));
        barra.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) { if (u && Estado.atual != null) pos.setText(posTexto(Estado.atual.bytes() * p / 1000)); }
            @Override public void onStartTrackingTouch(SeekBar s) { arrastando = true; }
            @Override public void onStopTrackingTouch(SeekBar s) {
                arrastando = false;
                if (Estado.atual == null) return;
                long p = Estado.atual.bytes() * s.getProgress() / 1000;
                if (Estado.tocando) Estado.ouvir(p); else Estado.posicao = p;
            }
        });
        depois.addView(barra);
        LinearLayout l1 = linha(depois);
        ouve = botao(l1, "Ouvir", CINZA, CLARO, v -> { if (Estado.tocando) Estado.parar(); else Estado.ouvir(Estado.posicao); tela(); });
        final5 = botao(l1, "Ouvir o final", CINZA, CLARO, v -> { Estado.ouvirFinal(); tela(); });
        LinearLayout l2 = linha(depois);
        refaz = botao(l2, "Apagar último trecho", CINZA, CLARO, v -> pergunta("Apagar o último trecho?", "Apaga o que você gravou depois da última pausa. Dá para desfazer até você gravar de novo.", "Apagar", () -> {
            Estado.parar();
            Estado.atual.apagarUltimo();
            Estado.posicao = Estado.atual.bytes();
        }));
        corta = botao(l2, "Cortar daqui em diante", CINZA, CLARO, v -> {
            Estado.parar();
            final long p = Estado.posicao;
            if (p <= 0 || p >= Estado.atual.bytes()) { diz("Arraste a barra até o ponto do corte primeiro."); return; }
            pergunta("Cortar a partir de " + Estado.relogio(p / (double) Projeto.BYTES_SEG) + "?", "Apaga tudo depois desse ponto. A gravação continua dali. Dá para desfazer até você gravar de novo.", "Cortar", () -> { Estado.atual.cortar(p); Estado.posicao = Estado.atual.bytes(); });
        });

        titulo(depois, "Salvar no aparelho");
        LinearLayout l3 = linha(depois);
        salvaM = botao(l3, "Salvar M4A (leve)", LARANJA, PRETO, v -> salvar(true, false));
        salvaW = botao(l3, "Salvar WAV (máxima)", CINZA, CLARO, v -> salvar(false, false));
        manda = botao(depois, "Compartilhar", CINZA, CLARO, v -> salvar(true, true));
        botao(depois, "Começar outra gravação", CINZA, CLARO, v -> {
            if (Estado.ocupado()) return;
            Estado.abrir(null);
            Estado.aviso = "";
            tela();
        });

        titulo(c, "Ajustes");
        mic = botao(c, "", CINZA, CLARO, v -> escolherMic());
        opcao(c, "Contagem 3, 2, 1 antes de gravar", "contagem", true);
        opcao(c, "Reduzir barulho de fundo", "ruido", true);
        opcao(c, "Acertar o volume ao salvar", "nivelar", true);
        opcao(c, "Encurtar silêncios longos ao salvar", "silencio", false);
        titulo(c, "Suas gravações");
        lista = new LinearLayout(this);
        lista.setOrientation(LinearLayout.VERTICAL);
        c.addView(lista);
        todas = botao(c, "Salvar todas as que faltam", CINZA, CLARO, v -> salvarTodas(0));
        traz = botao(c, "Trazer de volta a última apagada", CINZA, CLARO, v -> {
            Estado.aviso = Estado.trazerDeVolta() ? "A gravação voltou para a lista." : "Não consegui trazer de volta.";
            listaDe = "?";
            tela();
        });
        setContentView(sc);
    }

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private GradientDrawable fundo(int cor, int raio) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(cor);
        g.setCornerRadius(dp(raio));
        return g;
    }

    private TextView texto(ViewGroup p, String t, int sp, int cor, boolean forte) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(sp);
        v.setTextColor(cor);
        if (forte) v.setTypeface(Typeface.DEFAULT_BOLD);
        p.addView(v);
        return v;
    }

    private void titulo(ViewGroup p, String t) { texto(p, t, 20, CLARO, true).setPadding(0, dp(30), 0, dp(4)); }

    private LinearLayout linha(ViewGroup p) { LinearLayout l = new LinearLayout(this); p.addView(l); return l; }

    private Button botao(LinearLayout p, String t, int cor, int letra, View.OnClickListener q) {
        Button b = new Button(this);
        b.setText(t);
        b.setAllCaps(false);
        b.setTextSize(17);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(letra);
        b.setBackground(fundo(cor, 16));
        b.setStateListAnimator(null);
        b.setOnClickListener(q);
        b.setMinHeight(dp(56));
        boolean lado = p.getOrientation() == LinearLayout.HORIZONTAL;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(lado ? 0 : -1, lado ? -1 : -2, lado ? 1 : 0);
        lp.topMargin = dp(10);
        if (lado && p.getChildCount() > 0) lp.leftMargin = dp(10);
        p.addView(b, lp);
        return b;
    }

    private void opcao(ViewGroup p, String t, String chave, boolean padrao) {
        Switch s = new Switch(this);
        s.setText(t);
        s.setTextSize(17);
        s.setTextColor(CLARO);
        s.setMinHeight(dp(52));
        s.setChecked(Estado.prefs().getBoolean(chave, padrao));
        s.setOnCheckedChangeListener((v, on) -> Estado.prefs().edit().putBoolean(chave, on).apply());
        p.addView(s);
    }

    private void diz(String t) { Estado.aviso = t; tela(); }

    private interface Faz { void vai() throws IOException; }

    private void pergunta(String t, String m, String sim, Faz f) {
        if (Estado.ocupado() || Estado.atual == null) return;
        new AlertDialog.Builder(this).setTitle(t).setMessage(m).setNegativeButton("Cancelar", null).setPositiveButton(sim, (d, w) -> {
            if (Estado.ocupado()) return;
            try { f.vai(); Estado.aviso = ""; } catch (IOException e) { Estado.aviso = "Não consegui mudar a gravação."; }
            tela();
        }).show();
    }

    private void renomear() {
        final Projeto p = Estado.atual;
        if (p == null) return;
        EditText e = new EditText(this);
        e.setSingleLine();
        e.setText(p.nome);
        e.selectAll();
        new AlertDialog.Builder(this).setTitle("Nome da gravação").setView(e).setNegativeButton("Cancelar", null).setPositiveButton("Salvar", (d, w) -> {
            String n = e.getText().toString().trim();
            if (!n.isEmpty()) try { p.renomear(n); } catch (IOException x) { Estado.aviso = "Não consegui mudar o nome."; }
            tela();
        }).show();
    }

    private void escolherMic() {
        if (Estado.ocupado()) return;
        final List<Integer> tipos = new java.util.ArrayList<>();
        tipos.add(0);
        for (android.media.AudioDeviceInfo d : Estado.microfones()) tipos.add(d.getType());
        String[] n = new String[tipos.size()];
        for (int i = 0; i < n.length; i++) n[i] = Estado.nomeMic(tipos.get(i));
        new AlertDialog.Builder(this).setTitle("Qual microfone usar?").setSingleChoiceItems(n, tipos.indexOf(Estado.prefs().getInt("mic", 0)), (d, i) -> {
            Estado.prefs().edit().putInt("mic", tipos.get(i)).apply();
            d.dismiss();
            tela();
        }).setNegativeButton("Fechar", null).show();
    }

    private void salvarTodas(final int feitas) {
        if (Estado.ocupado()) return;
        for (Projeto p : Estado.lista()) if (p.bytes() > 0 && !p.salvo()) {
            Estado.salvar(p, true, (u, erro) -> {
                listaDe = "?";
                if (erro != null) diz(erro); else { diz("Salvando todas… " + (feitas + 1)); salvarTodas(feitas + 1); }
            });
            tela();
            return;
        }
        diz(feitas == 1 ? "1 gravação salva em Música, na pasta Grava Voz." : feitas + " gravações salvas em Música, na pasta Grava Voz.");
    }

    private void salvar(boolean m4a, boolean mandar) {
        if (Estado.ocupado()) return;
        Estado.salvar(m4a, (u, erro) -> {
            listaDe = "?";
            Estado.aviso = erro != null ? erro : "Salvo em Música, na pasta Grava Voz.";
            tela();
            if (u != null && mandar && !isFinishing()) startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("audio/mp4")
                .putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Compartilhar"));
        });
        tela();
    }

    // ---------- permissões ----------
    private void comMic(Runnable r) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) { r.run(); return; }
        aoPermitir = r;
        requestPermissions(Build.VERSION.SDK_INT >= 33 ? new String[]{Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS} : new String[]{Manifest.permission.RECORD_AUDIO}, 1);
    }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) {
        super.onRequestPermissionsResult(c, p, r);
        if (r.length == 0) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) { Runnable a = aoPermitir; aoPermitir = null; if (a != null) a.run(); }
        else diz("Sem o microfone não dá para gravar. Libere em Configurações, Apps, Grava Voz, Permissões.");
    }

    private void ligarIcone() {
        comMic(() -> {
            if (Settings.canDrawOverlays(this)) { quisIcone = false; IconeService.mandar(this, IconeService.MOSTRAR); return; }
            new AlertDialog.Builder(this).setTitle("Permitir o ícone flutuante").setMessage("Na próxima tela, ache o Grava Voz e ligue a permissão de aparecer sobre outros apps. Depois volte para cá.")
                .setNegativeButton("Agora não", null).setPositiveButton("Abrir", (d, w) -> {
                    quisIcone = true;
                    try { startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))); }
                    catch (ActivityNotFoundException e) { startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)); }
                }).show();
        });
    }

    // ---------- tela ----------
    private final Runnable volta = new Runnable() { @Override public void run() { tela(); h.postDelayed(this, Estado.gravando || Estado.tocando ? 80 : 300); } };

    @Override protected void onResume() {
        super.onResume();
        h.post(volta);
        if (quisIcone && Settings.canDrawOverlays(this)) ligarIcone();
    }

    @Override protected void onPause() { h.removeCallbacks(volta); super.onPause(); }

    private String posTexto(long p) { return Estado.relogio(p / (double) Projeto.BYTES_SEG) + " de " + Estado.relogio(Estado.segundos()); }

    private void tela() {
        Projeto p = Estado.atual;
        boolean g = Estado.gravando || Estado.contagem > 0;
        double s = Estado.segundos();
        nome.setText(p == null ? "Nova gravação" : p.nome + "  ✎");
        tempo.setText(Estado.contagem > 0 ? "" + Estado.contagem : Estado.relogio(s));
        int n = p == null ? 0 : p.marcas.size();
        estado.setText(Estado.contagem > 0 ? "Prepare-se" : g ? (Estado.estourou ? "Gravando. Alto demais, afaste um pouco o microfone." : "Gravando") : Estado.salvando ? "Salvando…" :
            s > 0 ? "Pausado · " + n + (n == 1 ? " trecho" : " trechos emendados") : "Pronto para gravar");
        grava.setText(Estado.contagem > 0 ? "Cancelar" : g ? "Pausar" : s > 0 ? "Continuar gravando" : "Gravar");
        grava.setEnabled(!Estado.salvando);
        icone.setText(IconeService.comIcone ? "Desligar ícone flutuante" : "Ligar ícone flutuante");
        aviso.setText(Estado.aviso);
        aviso.setVisibility(Estado.aviso.isEmpty() ? View.GONE : View.VISIBLE);
        int larg = Math.round(nivelCx.getWidth() * Math.min(1, Estado.nivel * 1.2f));
        if (nivel.getLayoutParams().width != larg) { nivel.getLayoutParams().width = larg; nivel.setBackground(fundo(Estado.nivel > .97f ? 0xFFE5322D : LARANJA, 8)); nivel.requestLayout(); }
        desfaz.setVisibility(!g && p != null && p.temVolta() ? View.VISIBLE : View.GONE);
        mic.setText("Microfone: " + Estado.nomeMic(Estado.prefs().getInt("mic", 0)));
        depois.setVisibility(!g && s > 0 ? View.VISIBLE : View.GONE);
        if (!g && s > 0 && !arrastando) {
            long q = Math.min(Estado.posicao, p.bytes());
            barra.setProgress((int) (q * 1000 / Math.max(1, p.bytes())));
            pos.setText(posTexto(q));
        }
        ouve.setText(Estado.tocando ? "Parar" : "Ouvir");
        for (Button x : new Button[]{ouve, final5, refaz, corta, salvaM, salvaW, manda}) x.setEnabled(!Estado.salvando);
        String chave = g ? listaDe : (p == null ? "" : p.dir.getName() + p.nome + p.bytes());
        if (lista.getChildCount() == 0 || !chave.equals(listaDe)) { listaDe = chave; montaLista(); }
    }

    private void montaLista() {
        lista.removeAllViews();
        List<Projeto> l = Estado.lista();
        l.removeIf(p -> p.bytes() == 0 && !p.temVolta());
        boolean falta = false;
        for (Projeto p : l) falta |= p.bytes() > 0 && !p.salvo();
        todas.setVisibility(falta ? View.VISIBLE : View.GONE);
        traz.setVisibility(Estado.temLixeira() ? View.VISIBLE : View.GONE);
        if (l.isEmpty()) { texto(lista, "O que você gravar aparece aqui. Dá para continuar qualquer uma depois.", 16, APAGADO, false); return; }
        for (Projeto p : l) {
            LinearLayout r = linha(lista);
            r.setGravity(Gravity.CENTER_VERTICAL);
            TextView t = texto(r, p.nome + "\n" + Estado.relogio(p.segundos()) + (p == Estado.atual ? " · aberta" : "") + (p.bytes() == 0 ? " · vazia" : p.salvo() ? " · salva" : " · falta salvar"), 17, p == Estado.atual ? LARANJA : CLARO, false);
            t.setPadding(0, dp(12), dp(8), dp(12));
            t.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
            t.setOnClickListener(v -> { if (Estado.ocupado()) { diz("Pause a gravação antes de abrir outra."); return; } Estado.abrir(p); Estado.posicao = p.bytes(); Estado.aviso = "Aberta. Toque em Continuar gravando para emendar."; tela(); });
            Button x = new Button(this);
            x.setText("Apagar");
            x.setAllCaps(false);
            x.setTextColor(APAGADO);
            x.setBackgroundColor(Color.TRANSPARENT);
            x.setOnClickListener(v -> {
                if (Estado.ocupado()) return;
                new AlertDialog.Builder(this).setTitle("Apagar " + p.nome + "?").setMessage("Fica guardada por 7 dias, e você pode trazer de volta. O que já salvou na pasta Música continua lá.").setNegativeButton("Cancelar", null)
                    .setPositiveButton("Apagar", (d, w) -> { if (Estado.ocupado()) return; Estado.parar(); Estado.aviso = Estado.paraLixeira(p) ? "" : "Não consegui apagar."; listaDe = "?"; tela(); }).show();
            });
            r.addView(x);
        }
    }
}
