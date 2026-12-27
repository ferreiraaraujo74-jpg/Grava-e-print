package com.somforte.app;

import android.Manifest;
import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

public class MainActivity extends Activity {
    private static final int MAX = 15, LOUD = 8;
    private SharedPreferences prefs;
    private TextView status, gain, warn;
    private Button power;
    private boolean dragging;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = BoostService.prefs(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = dp(24);
        box.setPadding(p, p, p, p);

        box.addView(text("Som Forte", 30, Color.WHITE));
        status = text("", 16, 0xFFA9CBCB);
        box.addView(status);
        power = new Button(this);
        power.setTextSize(18);
        power.setAllCaps(false);
        power.setMinHeight(dp(56));
        power.setOnClickListener(v -> {
            if (BoostService.state == BoostService.ON) BoostService.stop(this);
            else BoostService.start(this);
        });
        box.addView(power, row(16));

        gain = text("", 18, Color.WHITE);
        box.addView(gain, row(20));
        SeekBar bar = new SeekBar(this);
        bar.setMax(MAX);
        bar.setProgress(prefs.getInt("db", 0));
        bar.setMinimumHeight(dp(48));
        bar.setContentDescription("Reforço em decibéis");
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) { save("db", v); }
            @Override public void onStartTrackingTouch(SeekBar s) { dragging = true; }
            @Override public void onStopTrackingTouch(SeekBar s) {
                dragging = false; // só aplica ao soltar, para o som não estalar
                save("db", s.getProgress());
            }
        });
        box.addView(bar, row(8));
        warn = text("Volume alto pode machucar o ouvido e forçar o alto-falante. Use por pouco tempo, principalmente com fone.", 15, 0xFFFFC2B3);
        box.addView(warn);

        box.addView(text("Modo", 18, Color.WHITE), row(20));
        RadioGroup modes = new RadioGroup(this);
        String[] help = {"sem mudar o som", "menos grave, mais nitidez para jogos", "fala mais clara", "mais grave e brilho"};
        for (int i = 0; i < Booster.MODES.length; i++) {
            RadioButton r = new RadioButton(this);
            r.setId(100 + i);
            r.setText(Booster.MODES[i] + ": " + help[i]);
            r.setTextSize(16);
            r.setTextColor(Color.WHITE);
            r.setMinHeight(dp(48));
            modes.addView(r);
        }
        modes.check(100 + prefs.getInt("modo", 0));
        modes.setOnCheckedChangeListener((g, id) -> save("modo", id - 100));
        box.addView(modes);

        Button test = new Button(this);
        test.setText("Testar som: passos na esquerda e na direita");
        test.setAllCaps(false);
        test.setMinHeight(dp(56));
        test.setOnClickListener(v -> StepSound.play());
        box.addView(test, row(16));
        box.addView(text("Toque no teste com o reforço ligado e desligado e compare. Alguns jogos tocam o som por um caminho que este app não alcança.", 15, 0xFFA9CBCB));

        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        LinearLayout center = new LinearLayout(this);
        center.setGravity(Gravity.CENTER_HORIZONTAL);
        int w = Math.min(getResources().getDisplayMetrics().widthPixels, dp(600));
        center.addView(box, new LinearLayout.LayoutParams(w, -2));
        scroll.addView(center);
        setContentView(scroll);

        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }

    @Override
    protected void onStart() {
        super.onStart();
        BoostService.listener = this::show;
        show();
    }

    @Override
    protected void onStop() {
        BoostService.listener = null;
        StepSound.stop();
        super.onStop();
    }

    private void save(String key, int v) {
        prefs.edit().putInt(key, v).apply();
        show();
        if (!dragging && BoostService.state == BoostService.ON) BoostService.start(this);
    }

    private void show() {
        int db = prefs.getInt("db", 0);
        boolean on = BoostService.state == BoostService.ON;
        gain.setText("Reforço: +" + db + " dB");
        warn.setVisibility(db > LOUD ? View.VISIBLE : View.GONE);
        power.setText(on ? "Desligar" : "Ligar");
        status.setText(on ? "Ligado. Pode abrir o jogo."
                : BoostService.state == BoostService.REFUSED
                ? "Este aparelho não aceitou o reforço. Use o equalizador das configurações de som."
                : "Desligado");
    }

    private TextView text(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private LinearLayout.LayoutParams row(int top) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = dp(top);
        return l;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
