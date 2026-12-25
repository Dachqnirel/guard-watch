package su.dachqnirel.guardwatch;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive (Context c, Intent i) {
        PendingResult r = goAsync();
        new Thread(() -> {
            try {
                Guard.scan(c.getApplicationContext());
                Guard.arm(c.getApplicationContext());
            } finally {
                r.finish();
            }
        }).start();
    }
}
