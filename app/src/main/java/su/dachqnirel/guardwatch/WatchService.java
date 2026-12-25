package su.dachqnirel.guardwatch;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.IBinder;

/** Ловит каждую установку или обновление приложения и сразу проверяет. */
public class WatchService extends Service {
    private BroadcastReceiver receiver;

    @Override
    public void onCreate () {
        super.onCreate();
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("watch", "Сторож", NotificationManager.IMPORTANCE_MIN));
        Notification n = new Notification.Builder(this, "watch")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("Guard Watch")
            .setContentText("Браузеры и чужие Telegram не ставятся. Держись, бро.")
            .setOngoing(true)
            .build();
        startForeground(1, n);
        receiver = new BroadcastReceiver() {
            @Override
            public void onReceive (Context c, Intent i) {
                new Thread(() -> Guard.scan(getApplicationContext())).start();
            }
        };
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REPLACED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        registerReceiver(receiver, f);
        new Thread(() -> Guard.scan(getApplicationContext())).start();
    }

    @Override
    public int onStartCommand (Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy () {
        if (receiver != null) unregisterReceiver(receiver);
        super.onDestroy();
    }

    @Override
    public IBinder onBind (Intent intent) {
        return null;
    }
}
