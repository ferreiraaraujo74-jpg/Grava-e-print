package com.somforte.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/** Mantém o reforço ligado enquanto outro app ou jogo está aberto. */
public class BoostService extends Service {
    static final int OFF = 0, ON = 1, REFUSED = 2;
    private static final String STOP = "parar", CHANNEL = "som";
    static int state = OFF;
    static Runnable listener;

    private static final long CHECK_MS = 3000;

    private final Booster booster = new Booster();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable check = new Runnable() {
        @Override
        public void run() {
            if (!booster.healthy()) apply();
            handler.postDelayed(this, CHECK_MS);
        }
    };

    private boolean apply() {
        return booster.start(prefs(this).getInt("db", 0), prefs(this).getInt("modo", 0));
    }

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("som", MODE_PRIVATE);
    }

    static void start(Context c) {
        c.startForegroundService(new Intent(c, BoostService.class));
    }

    static void stop(Context c) {
        c.stopService(new Intent(c, BoostService.class));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int id) {
        if (intent != null && STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        int db = prefs(this).getInt("db", 0), mode = prefs(this).getInt("modo", 0);
        startForeground(1, notice(db, mode), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        boolean ok = true;
        if (state == ON && booster.healthy()) {
            try {
                booster.update(db, mode);
            } catch (RuntimeException e) {
                ok = apply();
            }
        } else ok = apply();
        handler.removeCallbacks(check);
        if (ok) {
            handler.postDelayed(check, CHECK_MS);
            set(ON);
        } else {
            stopSelf();
            set(REFUSED);
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    private Notification notice(int db, int mode) {
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, "Reforço ligado", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent off = PendingIntent.getService(this, 1,
                new Intent(this, BoostService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_som)
                .setContentTitle("Som Forte ligado")
                .setContentText("+" + db + " dB, modo " + Booster.MODES[mode])
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(this, R.drawable.ic_som), "Desligar", off).build())
                .build();
    }

    private static void set(int s) {
        state = s;
        if (listener != null) listener.run();
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(check);
        booster.release();
        if (state == ON) set(OFF);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }
}
