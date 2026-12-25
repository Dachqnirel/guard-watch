package su.dachqnirel.guardwatch;

import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.IBinder;
import android.os.IInterface;
import android.os.PowerManager;
import android.os.UserManager;
import android.util.Log;

import com.rosan.dhizuku.api.Dhizuku;

import org.lsposed.hiddenapibypass.HiddenApiBypass;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Магазины приложений и ограничения OwnDroid.
 *
 * Магазины заморожены, пока телефоном можно пользоваться. Размораживаются только
 * когда экран выключен и телефон заряжается — тогда они сами обновляют приложения.
 * Включился экран → сразу снова заморожены.
 *
 * Открыть магазины днём может только тот, у кого пароль от OwnDroid: OwnDroid →
 * Приложения → Guard Watch → Управляемая конфигурация → «Магазины открыты».
 */
final class Locks {
    private static final String TAG = Guard.TAG;

    static final Set<String> STORES = new HashSet<>(Arrays.asList(
        "com.android.vending", "com.sec.android.app.samsungapps", "org.fdroid.fdroid", "org.fdroid.basic",
        "ru.vk.store", "ru.sbcs.store", "com.aurora.store", "com.looker.droidify", "com.machiav3lli.fdroid",
        "com.apkpure.aegon", "com.uptodown", "com.huawei.appmarket", "com.xiaomi.mipicks", "com.xiaomi.market",
        "com.heytap.market", "com.amazon.venezia", "com.farsitel.bazaar", "com.taptap.global", "com.qooapp.qoohelper",
        "ru.yandex.store", "com.android.packageinstaller.store", "dev.imranr.obtainium", "com.aefyr.sai",
        "in.sunilpaulmathew.sai", "com.apkmirror.helper.prod", "com.apkcombo.app", "app.revanced.manager.flutter"
    ));

    /** Ограничения OwnDroid, которые держатся всегда. Установка приложений и отладка — нет (обновления, USB). */
    static final String[] RESTRICTIONS = {
        UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES,
        UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY,
        UserManager.DISALLOW_SAFE_BOOT,
        UserManager.DISALLOW_FACTORY_RESET,
        UserManager.DISALLOW_CONFIG_PRIVATE_DNS,
        UserManager.DISALLOW_APPS_CONTROL,
        UserManager.DISALLOW_ADD_USER,
        UserManager.DISALLOW_USER_SWITCH,
    };

    static final ComponentName OWNER = new ComponentName("com.bintianqi.owndroid", "com.bintianqi.owndroid.Receiver");

    /** Ключи управляемой конфигурации (ставит только владелец устройства — OwnDroid). */
    static final String KEY_STORES_OPEN = "stores_open";
    static final String KEY_LOCKS_PAUSED = "locks_paused";

    static Bundle config (Context c) {
        try {
            Bundle b = c.getSystemService(UserManager.class).getApplicationRestrictions(c.getPackageName());
            return b != null ? b : new Bundle();
        } catch (Throwable t) {
            return new Bundle();
        }
    }

    /** Все магазины на телефоне: из списка + всё, что открывает ссылки market://. */
    static Set<String> findStores (Context c) {
        PackageManager pm = c.getPackageManager();
        Set<String> out = new HashSet<>();
        for (android.content.pm.ApplicationInfo ai : pm.getInstalledApplications(PackageManager.MATCH_UNINSTALLED_PACKAGES)) {
            if (STORES.contains(ai.packageName) && (ai.flags & android.content.pm.ApplicationInfo.FLAG_INSTALLED) != 0) out.add(ai.packageName);
        }
        int flags = PackageManager.MATCH_ALL | PackageManager.MATCH_DISABLED_COMPONENTS;
        for (String link : new String[] {"market://details?id=su.dachqnirel.guardwatch", "market://search?q=x"}) {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(link));
            for (ResolveInfo r : pm.queryIntentActivities(i, flags)) out.add(r.activityInfo.packageName);
        }
        out.remove(c.getPackageName());
        out.remove("su.dachqnirel.tgguard");
        return out;
    }

    static boolean screenOn (Context c) {
        return c.getSystemService(PowerManager.class).isInteractive();
    }

    static boolean charging (Context c) {
        Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        return b != null && b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
    }

    /** Окно обновлений: экран выключен и телефон на зарядке. */
    static boolean updateWindow (Context c) {
        return !screenOn(c) && charging(c);
    }

    /** Заморозить или разморозить магазины по текущему состоянию. */
    static synchronized void applyStores (Context c) {
        if (!Guard.hasScopes(c)) return;
        boolean open = config(c).getBoolean(KEY_STORES_OPEN, false) || updateWindow(c);
        DevicePolicyManager dpm = c.getSystemService(DevicePolicyManager.class);
        List<String> list = new ArrayList<>(findStores(c));
        Set<String> unsuspendable = new HashSet<>();
        try {
            unsuspendable.addAll(Arrays.asList(dpm.setPackagesSuspended(null, list.toArray(new String[0]), !open)));
        } catch (Throwable t) {
            Log.w(TAG, "stores", t);
        }
        // Google Play система заморозить не даёт (проверяет установки) — его скрываем
        for (String pkg : list) {
            boolean wantHidden = !open && unsuspendable.contains(pkg);
            if (!wantHidden && !STORES.contains(pkg)) continue; // не из списка — может быть браузером, не трогаем
            try {
                if (dpm.isApplicationHidden(null, pkg) != wantHidden) dpm.setApplicationHidden(null, pkg, wantHidden);
            } catch (Throwable t) { Log.w(TAG, "hide " + pkg, t); }
        }
        Log.i(TAG, "stores " + (open ? "OPEN" : "frozen") + " " + list + " hidden-instead=" + unsuspendable);
        android.content.SharedPreferences st = c.getSharedPreferences("state", Context.MODE_PRIVATE);
        if (st.getBoolean("storesOpen", false) != open) {
            Guard.log(c, open ? "магазины открыты (" + (updateWindow(c) ? "окно обновлений" : "OwnDroid") + ")" : "магазины заморожены");
        }
        st.edit().putBoolean("storesOpen", open).putLong("storesAt", System.currentTimeMillis()).apply();
    }

    // ---- ограничения через Dhizuku (права владельца устройства) ----

    private static DevicePolicyManager ownerDpm;

    static synchronized DevicePolicyManager ownerDpm (Context c) {
        if (ownerDpm != null) return ownerDpm;
        try {
            if (!Dhizuku.init(c) || !Dhizuku.isPermissionGranted()) return null;
            HiddenApiBypass.addHiddenApiExemptions("L");
            DevicePolicyManager sys = c.getSystemService(DevicePolicyManager.class);
            Field f = DevicePolicyManager.class.getDeclaredField("mService");
            f.setAccessible(true);
            IBinder wrapped = Dhizuku.binderWrapper(((IInterface) f.get(sys)).asBinder());
            Class<?> iface = Class.forName("android.app.admin.IDevicePolicyManager");
            Object svc = Class.forName("android.app.admin.IDevicePolicyManager$Stub")
                .getMethod("asInterface", IBinder.class).invoke(null, wrapped);
            Constructor<DevicePolicyManager> k = DevicePolicyManager.class.getDeclaredConstructor(Context.class, iface);
            k.setAccessible(true);
            ownerDpm = k.newInstance(c, svc);
            return ownerDpm;
        } catch (Throwable t) {
            Log.w(TAG, "owner dpm", t);
            return null;
        }
    }

    /** Вернуть снятые ограничения. Возвращает список тех, что не держатся (пусто — всё хорошо). */
    static synchronized List<String> enforce (Context c) {
        List<String> missing = new ArrayList<>();
        UserManager um = c.getSystemService(UserManager.class);
        boolean paused = config(c).getBoolean(KEY_LOCKS_PAUSED, false);
        for (String r : RESTRICTIONS) if (!um.hasUserRestriction(r)) missing.add(r);
        if (missing.isEmpty() || paused) return paused ? new ArrayList<>() : missing;
        DevicePolicyManager dpm = ownerDpm(c);
        if (dpm == null) return missing;
        List<String> still = new ArrayList<>();
        for (String r : missing) {
            try {
                dpm.addUserRestriction(OWNER, r);
                Log.i(TAG, "restriction back: " + r);
            } catch (Throwable t) {
                Log.w(TAG, "restriction " + r, t);
                ownerDpm = null; // Dhizuku мог переподключиться
            }
            if (!um.hasUserRestriction(r)) still.add(r);
        }
        if (still.size() < missing.size()) Guard.log(c, "ограничения возвращены: " + (missing.size() - still.size()));
        return still;
    }
}
