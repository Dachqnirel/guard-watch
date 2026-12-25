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
import android.os.UserManager;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Ловит каждую установку или обновление приложения и сразу проверяет. */
public class WatchService extends Service {
    private BroadcastReceiver receiver, stateReceiver;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    @Override
    public void onCreate () {
        super.onCreate();
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("watch", "Сторож", NotificationManager.IMPORTANCE_MIN));
        Notification n = new Notification.Builder(this, "watch")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("Guard Watch")
            .setContentText("Браузеры, Reddit и чужие Telegram не ставятся, магазины спят. Держись, бро.")
            .setOngoing(true)
            .build();
        startForeground(1, n);
        receiver = new BroadcastReceiver() {
            @Override
            public void onReceive (Context c, Intent i) {
                if (Intent.ACTION_PACKAGE_REPLACED.equals(i.getAction()) && i.getData() != null) {
                    String pkg = i.getData().getSchemeSpecificPart();
                    String by = null;
                    try { by = android.os.Build.VERSION.SDK_INT >= 30 ? getPackageManager().getInstallSourceInfo(pkg).getInstallingPackageName() : getPackageManager().getInstallerPackageName(pkg); } catch (Throwable ignored) {}
                    Guard.log(getApplicationContext(), "обновлено: " + pkg + (by != null ? " (" + by + ")" : ""));
                }
                worker.execute(() -> Guard.scan(getApplicationContext()));
            }
        };
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REPLACED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        registerReceiver(receiver, f);
        // экран, зарядка, ограничения, конфигурация от OwnDroid
        stateReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive (Context c, Intent i) {
                Context app = getApplicationContext();
                if (Intent.ACTION_SCREEN_ON.equals(i.getAction())) {
                    Locks.applyStores(app); // сразу, до разблокировки
                    return;
                }
                worker.execute(() -> {
                    Locks.applyStores(app);
                    Locks.enforce(app);
                });
            }
        };
        IntentFilter s = new IntentFilter();
        s.setPriority(IntentFilter.SYSTEM_HIGH_PRIORITY);
        s.addAction(Intent.ACTION_SCREEN_ON);
        s.addAction(Intent.ACTION_SCREEN_OFF);
        s.addAction(Intent.ACTION_USER_PRESENT);
        s.addAction(Intent.ACTION_POWER_CONNECTED);
        s.addAction(Intent.ACTION_POWER_DISCONNECTED);
        s.addAction(Intent.ACTION_APPLICATION_RESTRICTIONS_CHANGED);
        s.addAction("android.os.action.USER_RESTRICTIONS_CHANGED");
        registerReceiver(stateReceiver, s);
        worker.execute(() -> Guard.scan(getApplicationContext()));
    }

    @Override
    public int onStartCommand (Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy () {
        if (receiver != null) unregisterReceiver(receiver);
        if (stateReceiver != null) unregisterReceiver(stateReceiver);
        super.onDestroy();
    }

    @Override
    public IBinder onBind (Intent intent) {
        return null;
    }
}
