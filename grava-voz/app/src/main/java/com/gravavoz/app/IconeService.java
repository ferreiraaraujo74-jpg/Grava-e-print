package com.gravavoz.app;

import android.annotation.SuppressLint;
import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

/** Mantém o microfone liberado fora do app e mostra o ícone flutuante. */
public class IconeService extends Service {
    static final String GRAVAR = "gravar", MOSTRAR = "mostrar", ALTERNAR = "alternar", SAIR = "sair";
    static boolean vivo, comIcone;
    private static final int LARANJA = 0xFFFF7A1A, PRETO = 0xFF17110D, VERMELHO = 0xFFE5322D;
    private final Handler h = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private WindowManager.LayoutParams lp;
    private LinearLayout caixa, painel;
    private ScrollView rolo;
    private int xBola;
    private Bola bola;
    private TextView tempo, msg;
    private Button bGrava, bFinal, bRefaz, bVolta, bSalva;
    private PowerManager.WakeLock trava;
    private boolean ultimo;
    private long msgAte;
    private String avisoVisto = "";

    static void mandar(Context c, String acao) { c.startForegroundService(new Intent(c, IconeService.class).setAction(acao)); }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        Estado.iniciar(this);
        NotificationChannel ch = new NotificationChannel("gv", "Gravador", NotificationManager.IMPORTANCE_LOW);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
        trava = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "gravavoz:gravando");
        trava.setReferenceCounted(false);
    }

    @Override public int onStartCommand(Intent i, int fl, int id) {
        String a = i == null ? SAIR : i.getAction();
        if (!vivo) {
            try {
                startForeground(1, aviso(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            } catch (RuntimeException e) {
                Estado.aviso = "O Android não deixou usar o microfone. Abra o Grava Voz e tente de novo.";
                stopSelf();
                return START_NOT_STICKY;
            }
            vivo = true;
            h.post(volta);
        }
        if (SAIR.equals(a)) { sair(); return START_NOT_STICKY; }
        if (MOSTRAR.equals(a)) mostrar();
        if (GRAVAR.equals(a) && !Estado.gravando && Estado.contagem == 0) comecar();
        if (ALTERNAR.equals(a)) alternar();
        atualiza();
        return START_NOT_STICKY;
    }

    private void alternar() {
        if (Estado.gravando) Estado.pausar();
        else if (Estado.contagem > 0) pararContagem();
        else comecar();
        atualiza();
    }

    private void comecar() {
        if (Estado.salvando) return;
        Estado.parar();
        if (!Estado.prefs().getBoolean("contagem", true)) { Estado.gravar(); return; }
        Estado.contagem = 3;
        h.postDelayed(conta, 800);
    }

    private final Runnable conta = new Runnable() {
        @Override public void run() {
            if (Estado.contagem > 1) { Estado.contagem--; h.postDelayed(this, 800); pinta(); return; }
            Estado.contagem = 0;
            Estado.gravar();
            atualiza();
        }
    };

    private void pararContagem() { h.removeCallbacks(conta); Estado.contagem = 0; }

    private void sair() {
        pararContagem();
        if (Estado.gravando) Estado.pausar();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    private PendingIntent acao(String a, int n) {
        return PendingIntent.getService(this, n, new Intent(this, IconeService.class).setAction(a), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private Notification aviso() {
        boolean g = Estado.gravando;
        android.graphics.drawable.Icon ic = android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_mic);
        return new Notification.Builder(this, "gv").setSmallIcon(R.drawable.ic_mic).setOngoing(true).setOnlyAlertOnce(true)
            .setContentTitle(g ? "Gravando" : "Pausado em " + Estado.relogio(Estado.segundos()))
            .setContentText(g ? "Toque em Pausar para parar um pouco." : "Continuar emenda no mesmo áudio.")
            .setContentIntent(PendingIntent.getActivity(this, 9, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE))
            .addAction(new Notification.Action.Builder(ic, g ? "Pausar" : Estado.segundos() > 0 ? "Continuar" : "Gravar", acao(ALTERNAR, 1)).build())
            .addAction(new Notification.Action.Builder(ic, "Fechar", acao(SAIR, 2)).build()).build();
    }

    private void atualiza() {
        ultimo = Estado.gravando;
        if (ultimo) trava.acquire(6 * 3600000L); else if (trava.isHeld()) trava.release();
        if (vivo) getSystemService(NotificationManager.class).notify(1, aviso());
        pinta();
    }

    private final Runnable volta = new Runnable() {
        @Override public void run() {
            if (!vivo) return;
            if (Estado.gravando != ultimo) atualiza(); else pinta();
            h.postDelayed(this, Estado.gravando ? 80 : 250);
        }
    };

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private Button botao(String t, int cor, int letra, View.OnClickListener q) {
        Button b = new Button(this);
        b.setText(t);
        b.setAllCaps(false);
        b.setTextSize(17);
        b.setSingleLine(true);
        b.setPadding(dp(6), 0, dp(6), 0);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(letra);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(14));
        g.setColor(cor);
        b.setBackground(g);
        b.setStateListAnimator(null);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(52));
        p.topMargin = dp(8);
        b.setLayoutParams(p);
        b.setOnClickListener(q);
        return b;
    }

    private void mostrar() {
        if (caixa != null || !Settings.canDrawOverlays(this)) return;
        wm = getSystemService(WindowManager.class);
        caixa = new LinearLayout(this);
        caixa.setOrientation(LinearLayout.VERTICAL);
        bola = new Bola(this);
        caixa.addView(bola, new LinearLayout.LayoutParams(dp(64), dp(64)));
        painel = new LinearLayout(this);
        painel.setOrientation(LinearLayout.VERTICAL);
        painel.setPadding(dp(14), dp(12), dp(14), dp(14));
        GradientDrawable f = new GradientDrawable();
        f.setColor(PRETO);
        f.setCornerRadius(dp(20));
        f.setStroke(dp(2), LARANJA);
        painel.setBackground(f);
        tempo = new TextView(this);
        tempo.setTextColor(Color.WHITE);
        tempo.setTextSize(32);
        tempo.setSingleLine(true);
        tempo.setGravity(Gravity.CENTER_HORIZONTAL);
        tempo.setTypeface(Typeface.DEFAULT_BOLD);
        painel.addView(tempo);
        msg = new TextView(this);
        msg.setTextColor(0xFFFFC9A3);
        msg.setTextSize(16);
        msg.setVisibility(View.GONE);
        painel.addView(msg);
        int cinza = 0xFF3A2F27;
        painel.addView(bGrava = botao("Gravar", LARANJA, PRETO, v -> alternar()));
        painel.addView(bFinal = botao("Ouvir o final", cinza, Color.WHITE, v -> { if (Estado.tocando) Estado.parar(); else Estado.ouvirFinal(); pinta(); }));
        painel.addView(bRefaz = botao("Apagar último trecho", cinza, Color.WHITE, v -> {
            if (Estado.ocupado()) return;
            Estado.parar();
            try { if (Estado.atual != null && Estado.atual.apagarUltimo()) diz("Trecho apagado. Se foi sem querer, toque em Desfazer."); }
            catch (java.io.IOException e) { diz("Não consegui apagar."); }
            atualiza();
        }));
        painel.addView(bVolta = botao("Desfazer", 0xFFF7EFE8, PRETO, v -> {
            if (Estado.ocupado()) return;
            Estado.parar();
            try { if (Estado.atual != null && Estado.atual.desfazer()) diz("O trecho voltou."); }
            catch (java.io.IOException e) { diz("Não consegui desfazer."); }
            atualiza();
        }));
        painel.addView(bSalva = botao("Salvar áudio", cinza, Color.WHITE, v -> {
            if (Estado.ocupado()) return;
            diz("Salvando…");
            Estado.salvar(true, (u, erro) -> diz(erro != null ? erro : "Salvo em Música, na pasta Grava Voz."));
        }));
        painel.addView(botao("Abrir o app", cinza, Color.WHITE, v -> { abre(false);
            startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }));
        painel.addView(botao("Fechar ícone", cinza, Color.WHITE, v -> sair()));
        // largura fixa: sem isso o painel herda a largura do ícone e corta os nomes
        rolo = new ScrollView(this);
        rolo.setVerticalScrollBarEnabled(false);
        rolo.addView(painel, new FrameLayout.LayoutParams(-1, -2));
        rolo.setVisibility(View.GONE);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(dp(LARGURA), -2);
        rp.topMargin = dp(6);
        caixa.addView(rolo, rp);
        lp = new WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = Estado.prefs().getInt("x", dp(12));
        lp.y = Estado.prefs().getInt("y", dp(160));
        arrasta(bola);
        try { wm.addView(caixa, lp); comIcone = true; } catch (RuntimeException e) { caixa = null; Estado.aviso = "O ícone flutuante não abriu. Confira a permissão."; }
    }

    private static final int LARGURA = 252;

    /** Abre ou fecha os botões. Perto da borda direita, o painel abre para a esquerda e o ícone não sai do lugar. */
    private void abre(boolean sim) {
        if (caixa == null || sim == (rolo.getVisibility() == View.VISIBLE)) return;
        if (sim) {
            int tela = getResources().getDisplayMetrics().widthPixels, larg = dp(LARGURA), b = dp(64);
            xBola = Math.max(0, Math.min(lp.x, tela - b));
            boolean esquerda = xBola + larg > tela;
            caixa.setGravity(esquerda ? Gravity.END : Gravity.START);
            lp.x = esquerda ? Math.max(0, xBola + b - larg) : xBola;
        } else {
            caixa.setGravity(Gravity.START);
            lp.x = xBola;
        }
        rolo.setVisibility(sim ? View.VISIBLE : View.GONE);
        wm.updateViewLayout(caixa, lp);
    }

    private void diz(String t) { if (msg == null) return; msg.setText(t); msg.setVisibility(View.VISIBLE); msgAte = SystemClock.elapsedRealtime() + 6000; }

    /** Toque curto abre o painel; segurar grava ou pausa na hora; arrastar muda de lugar. */
    @SuppressLint("ClickableViewAccessibility")
    private void arrasta(View v) {
        final int folga = ViewConfiguration.get(this).getScaledTouchSlop();
        v.setOnTouchListener(new View.OnTouchListener() {
            float x0, y0; int px, py; boolean mexeu, longo;
            final Runnable seg = () -> { longo = true; bola.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); alternar(); };
            @Override public boolean onTouch(View w, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        x0 = e.getRawX(); y0 = e.getRawY(); px = lp.x; py = lp.y; mexeu = longo = false;
                        h.postDelayed(seg, 550);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (!mexeu && Math.hypot(e.getRawX() - x0, e.getRawY() - y0) > folga) { mexeu = true; h.removeCallbacks(seg); abre(false); px = lp.x; }
                        if (mexeu && !longo) {
                            android.util.DisplayMetrics d = getResources().getDisplayMetrics();
                            lp.x = Math.max(0, Math.min(d.widthPixels - dp(64), px + Math.round(e.getRawX() - x0)));
                            lp.y = Math.max(0, Math.min(d.heightPixels - dp(64), py + Math.round(e.getRawY() - y0)));
                            wm.updateViewLayout(caixa, lp);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        h.removeCallbacks(seg);
                        if (mexeu) Estado.prefs().edit().putInt("x", lp.x).putInt("y", lp.y).apply();
                        else if (!longo && e.getActionMasked() == MotionEvent.ACTION_UP) { abre(rolo.getVisibility() == View.GONE); pinta(); }
                        return true;
                }
                return false;
            }
        });
    }

    private void pinta() {
        if (caixa == null) return;
        bola.invalidate();
        if (!Estado.aviso.equals(avisoVisto)) {
            avisoVisto = Estado.aviso;
            if (!avisoVisto.isEmpty()) { diz(avisoVisto); abre(true); }
        }
        if (rolo.getVisibility() != View.VISIBLE) return;
        boolean g = Estado.gravando, tem = Estado.segundos() > 0;
        tempo.setText(Estado.relogio(Estado.segundos()));
        bGrava.setText(Estado.contagem > 0 ? "Cancelar (" + Estado.contagem + ")" : g ? "Pausar" : tem ? "Continuar" : "Gravar");
        bFinal.setText(Estado.tocando ? "Parar de ouvir" : "Ouvir o final");
        boolean livre = !g && Estado.contagem == 0;
        bVolta.setVisibility(livre && Estado.atual != null && Estado.atual.temVolta() ? View.VISIBLE : View.GONE);
        int v = livre && tem ? View.VISIBLE : View.GONE;
        bFinal.setVisibility(v); bRefaz.setVisibility(v); bSalva.setVisibility(v);
        bSalva.setEnabled(!Estado.salvando);
        if (msgAte > 0 && SystemClock.elapsedRealtime() > msgAte) { msg.setVisibility(View.GONE); msgAte = 0; }
    }

    @Override public void onTaskRemoved(Intent i) { if (!comIcone && !Estado.gravando && Estado.contagem == 0) sair(); }

    @Override public void onDestroy() {
        vivo = comIcone = false;
        Estado.contagem = 0;
        h.removeCallbacksAndMessages(null);
        if (Estado.gravando) Estado.pausar();
        if (trava.isHeld()) trava.release();
        if (caixa != null) try { wm.removeView(caixa); } catch (RuntimeException ignored) { }
        caixa = null;
        super.onDestroy();
    }

    /** O ícone: microfone parado, tempo correndo quando grava, anel que cresce com a voz. */
    private static final class Bola extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.drawable.Drawable mic;
        Bola(Context c) { super(c); mic = c.getDrawable(R.drawable.ic_mic); setContentDescription("Grava Voz"); }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), m = w / 2, r = w * .39f;
            boolean g = Estado.gravando;
            if (g) { p.setStyle(Paint.Style.FILL); p.setColor(0x66E5322D); c.drawCircle(m, m, r + (m - r) * Math.min(1, Estado.nivel * 1.6f), p); }
            p.setStyle(Paint.Style.FILL);
            p.setColor(g ? VERMELHO : LARANJA);
            c.drawCircle(m, m, r, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(w * .035f); p.setColor(PRETO);
            c.drawCircle(m, m, r, p);
            if (Estado.contagem > 0) {
                p.setStyle(Paint.Style.FILL); p.setColor(PRETO); p.setTypeface(Typeface.DEFAULT_BOLD); p.setTextAlign(Paint.Align.CENTER);
                p.setTextSize(w * .5f);
                c.drawText("" + Estado.contagem, m, m + w * .18f, p);
            } else if (g) {
                p.setStyle(Paint.Style.FILL); p.setColor(Color.WHITE); p.setTypeface(Typeface.DEFAULT_BOLD); p.setTextAlign(Paint.Align.CENTER);
                String t = Estado.relogio(Estado.segundos());
                p.setTextSize(w * (t.length() > 5 ? .17f : .23f));
                c.drawText(t, m, m + w * .08f, p);
            } else { int q = Math.round(w * .3f); mic.setBounds(q, q, Math.round(w) - q, Math.round(w) - q); mic.draw(c); }
        }
    }
}
