package su.dachqnirel.guardwatch;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.rosan.dhizuku.api.Dhizuku;
import com.rosan.dhizuku.api.DhizukuRequestPermissionListener;

import java.util.Set;

public class MainActivity extends Activity {
    private TextView status;
    private Button connect;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate (Bundle b) {
        super.onCreate(b);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(pad, pad * 2, pad, pad);
        TextView title = new TextView(this);
        title.setText("Guard Watch");
        title.setTextSize(26);
        l.addView(title);
        status = new TextView(this);
        status.setTextSize(16);
        status.setPadding(0, pad, 0, pad);
        l.addView(status);
        connect = new Button(this);
        connect.setText("Подключить через OwnDroid (Dhizuku)");
        connect.setOnClickListener(v -> connect());
        l.addView(connect);
        ScrollView sv = new ScrollView(this);
        sv.addView(l);
        setContentView(sv);
    }

    @Override
    protected void onResume () {
        super.onResume();
        refresh();
    }

    private void refresh () {
        boolean ok = Guard.hasScopes(this);
        connect.setVisibility(ok ? android.view.View.GONE : android.view.View.VISIBLE);
        if (ok) {
            Guard.arm(this);
            new Thread(() -> {
                Set<String> now = Guard.scan(getApplicationContext());
                ui.post(() -> show(true, now));
            }).start();
        } else {
            show(false, null);
        }
    }

    private void show (boolean ok, Set<String> now) {
        StringBuilder s = new StringBuilder();
        if (ok) {
            s.append("✅ Сторож работает.\nЛюбой браузер, Reddit и любой Telegram, кроме Guard, — из Google Play, F-Droid или файла — скрывается сразу после установки.\n");
            if (now != null && !now.isEmpty()) s.append("\nТолько что скрыто: ").append(now).append('\n');
            boolean open = getSharedPreferences("state", MODE_PRIVATE).getBoolean("storesOpen", false);
            s.append(open ? "\n🔓 Магазины открыты (OwnDroid).\n"
                : "\n🛒 Магазины спят. Обновляют приложения сами, когда экран выключен и телефон на зарядке.\n");
            new Thread(() -> {
                java.util.List<String> miss = Locks.enforce(getApplicationContext());
                ui.post(() -> status.append(miss.isEmpty() ? "\n🔒 Ограничения OwnDroid держатся.\n"
                    : "\n⚠️ Не удаётся включить: " + miss + "\nПроверь, что в OwnDroid включён «Dhizuku server».\n"));
            }).start();
        } else {
            s.append("⛔ Нет прав.\n\n1. OwnDroid → Настройки → включи «Dhizuku server».\n2. Нажми кнопку ниже и разреши в OwnDroid.\n");
        }
        String log = Guard.readLog(this);
        if (!log.isEmpty()) s.append("\nЖурнал:\n").append(log);
        status.setText(s);
    }

    private void connect () {
        new Thread(() -> {
            String err = null;
            try {
                if (!Dhizuku.init(getApplicationContext())) {
                    err = "OwnDroid не ответил. Включи в нём «Dhizuku server».";
                } else if (Dhizuku.isPermissionGranted()) {
                    delegate();
                } else {
                    Dhizuku.requestPermission(new DhizukuRequestPermissionListener() {
                        @Override
                        public void onRequestPermission (int grantResult) {
                            if (grantResult == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                                delegate();
                            } else {
                                ui.post(() -> status.setText("Разрешение не выдано."));
                            }
                        }
                    });
                }
            } catch (Throwable t) {
                err = "Ошибка: " + t;
            }
            if (err != null) {
                String e = err;
                ui.post(() -> status.setText(e));
            }
        }).start();
    }

    private void delegate () {
        try {
            Dhizuku.setDelegatedScopes(Guard.SCOPES);
        } catch (Throwable t) {
            ui.post(() -> status.setText("Не удалось выдать права: " + t));
            return;
        }
        ui.post(this::refresh);
    }
}
