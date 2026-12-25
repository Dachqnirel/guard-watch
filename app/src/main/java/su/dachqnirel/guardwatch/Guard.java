package su.dachqnirel.guardwatch;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.admin.DevicePolicyManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.SystemClock;
import android.util.Log;

import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Ядро: находит браузеры и скрывает их правами, делегированными владельцем устройства. */
final class Guard {
    static final String TAG = "GuardWatch";
    static final String[] SCOPES = {
        DevicePolicyManager.DELEGATION_PACKAGE_ACCESS,   // setApplicationHidden / setPackagesSuspended
        DevicePolicyManager.DELEGATION_BLOCK_UNINSTALL   // запрет удаления себя
    };

    /** Вшито в сборку: не браузеры, хотя объявляют категорию браузера. */
    private static final Set<String> ALLOW = new HashSet<>(Arrays.asList(
        "su.dachqnirel.guardwatch",
        "android",
        "ru.pyaterochka.app.browser",  // приложение «Пятёрочки»
        "su.dachqnirel.tgguard"        // Guard — единственный разрешённый Telegram
    ));

    /** Telegram и форки (ещё ловятся по ссылкам tg://). */
    private static final Set<String> TELEGRAMS = new HashSet<>(Arrays.asList(
        "org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.messenger.beta",
        "org.telegram.plus", "org.thunderdog.challegram", "org.telegram.group",
        "tw.nekomimi.nekogram", "nekox.messenger", "xyz.nextalone.nagram", "com.xtaolabs.pagergram",
        "uz.unnarsx.cherrygram", "org.forkgram.messenger", "it.owlgram.android", "it.octogram.android",
        "com.exteragram.messenger", "app.nicegram", "com.iMe.android", "ir.ilmili.telegraph",
        "org.telegram.mdgram", "com.radolyn.ayugram", "one.ayugram.messenger", "com.blxueya.gugugram",
        "org.telegram.bgram", "com.turbotel", "app.swiftgram", "org.telegram.messenger.alpha"
    ));

    /** Системные приложения трогаем только если это известный браузер. */
    // Reddit: официальное приложение и сторонние клиенты
    private static final Set<String> REDDITS = new HashSet<>(Arrays.asList(
        "com.reddit.frontpage", "ml.docilealligator.infinityforreddit", "ml.docilealligator.infinityforreddit.plus",
        "org.quantumbadger.redreader", "com.rubenmayayo.reddit", "com.laurencedawson.reddit_sync",
        "com.laurencedawson.reddit_sync.pro", "com.laurencedawson.reddit_sync.dev", "free.reddit.news", "reddit.news",
        "o.o.joey", "me.ccrama.redditslide", "me.edgan.redditslide", "com.andrewshu.android.reddit",
        "com.andrewshu.android.redditdonation", "com.onelouder.baconreader", "com.onelouder.baconreader.premium",
        "com.phyora.apps.reddit_now", "com.cosmos.unreddit", "org.cygnusx1.continuum", "com.devgary.ready"
    ));
    private static final String[] REDDIT_LINKS = {
        "https://www.reddit.com/r/all", "https://reddit.com/r/all", "https://old.reddit.com/r/all",
        "https://redd.it/x", "reddit://reddit/r/all"
    };

    private static final Set<String> SYSTEM_BROWSERS = new HashSet<>(Arrays.asList(
        "com.sec.android.app.sbrowser", "com.sec.android.app.sbrowser.beta",
        "com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary",
        "com.android.browser", "org.mozilla.firefox",
        "ru.yandex.searchplugin", "com.yandex.browser", "com.yandex.browser.lite",
        "com.google.android.googlequicksearchbox", "com.microsoft.emmx",
        "com.opera.browser", "com.opera.mini.native", "com.mi.globalbrowser", "com.huawei.browser"
    ));

    /** Ошибочно скрытые первой версией — вернуть. */
    private static final String[] RESTORE = {
        "com.google.android.setupwizard", "com.android.carrierdefaultapp", "com.sec.android.app.SecSetupWizard"
    };

    private Guard () { }

    private static boolean isSystem (PackageManager pm, String pkg) {
        try {
            int f = pm.getApplicationInfo(pkg, PackageManager.MATCH_UNINSTALLED_PACKAGES | PackageManager.MATCH_DISABLED_COMPONENTS).flags;
            return (f & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    static DevicePolicyManager dpm (Context c) {
        return (DevicePolicyManager) c.getSystemService(Context.DEVICE_POLICY_SERVICE);
    }

    static boolean hasScopes (Context c) {
        try {
            List<String> s = dpm(c).getDelegatedScopes(null, c.getPackageName());
            return s.contains(SCOPES[0]);
        } catch (Throwable t) {
            return false;
        }
    }

    static Set<String> findBrowsers (Context c) {
        PackageManager pm = c.getPackageManager();
        Set<String> out = new HashSet<>();
        int flags = PackageManager.MATCH_ALL | PackageManager.MATCH_DISABLED_COMPONENTS;
        for (String scheme : new String[] {"https", "http"}) {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(scheme + "://guard-watch-probe.invalid/x"));
            i.addCategory(Intent.CATEGORY_BROWSABLE);
            for (ResolveInfo r : pm.queryIntentActivities(i, flags)) out.add(r.activityInfo.packageName);
        }
        // любой клиент Telegram: открывает ссылки tg://
        Intent tg = new Intent(Intent.ACTION_VIEW, Uri.parse("tg://resolve?domain=telegram"));
        tg.addCategory(Intent.CATEGORY_BROWSABLE);
        for (ResolveInfo r : pm.queryIntentActivities(tg, flags)) out.add(r.activityInfo.packageName);
        for (android.content.pm.ApplicationInfo ai : pm.getInstalledApplications(0)) {
            if (TELEGRAMS.contains(ai.packageName) || REDDITS.contains(ai.packageName)) out.add(ai.packageName);
        }
        // любой клиент Reddit: открывает ссылки reddit.com / redd.it
        for (String link : REDDIT_LINKS) {
            Intent r = new Intent(Intent.ACTION_VIEW, Uri.parse(link));
            r.addCategory(Intent.CATEGORY_BROWSABLE);
            for (ResolveInfo ri : pm.queryIntentActivities(r, flags)) out.add(ri.activityInfo.packageName);
        }
        Intent b = new Intent(Intent.ACTION_MAIN);
        b.addCategory(Intent.CATEGORY_APP_BROWSER);
        for (ResolveInfo r : pm.queryIntentActivities(b, flags)) out.add(r.activityInfo.packageName);
        out.removeAll(ALLOW);
        out.removeAll(Locks.STORES); // магазины не скрываются, а замораживаются (Locks)
        out.removeIf(p -> isSystem(pm, p) && !SYSTEM_BROWSERS.contains(p));
        return out;
    }

    /** Проверить все приложения; вернуть, что скрыто сейчас. */
    static synchronized Set<String> scan (Context c) {
        Set<String> hidden = new HashSet<>();
        if (!hasScopes(c)) {
            Log.w(TAG, "нет делегированных прав");
            return hidden;
        }
        DevicePolicyManager dpm = dpm(c);
        try { dpm.setUninstallBlocked(null, c.getPackageName(), true); } catch (Throwable t) { Log.w(TAG, "self-block", t); }
        for (String pkg : RESTORE) {
            try {
                if (dpm.isApplicationHidden(null, pkg)) Log.i(TAG, "restore " + pkg + " " + dpm.setApplicationHidden(null, pkg, false));
            } catch (Throwable t) { Log.w(TAG, "restore " + pkg, t); }
        }
        for (String pkg : findBrowsers(c)) {
            boolean ok = false;
            try { ok = dpm.setApplicationHidden(null, pkg, true); } catch (Throwable t) { Log.w(TAG, "hide " + pkg, t); }
            if (!ok) {
                try { ok = dpm.setPackagesSuspended(null, new String[] {pkg}, true).length == 0; } catch (Throwable t) { Log.w(TAG, "suspend " + pkg, t); }
            }
            Log.i(TAG, "browser " + pkg + " blocked=" + ok);
            if (ok) {
                hidden.add(pkg);
                log(c, pkg);
            }
        }
        Locks.applyStores(c);
        Locks.enforce(c);
        return hidden;
    }

    static void log (Context c, String pkg) {
        SharedPreferences p = c.getSharedPreferences("log", Context.MODE_PRIVATE);
        String t = new SimpleDateFormat("dd.MM HH:mm", Locale.ROOT).format(new Date());
        String prev = p.getString("log", "");
        String line = t + "  " + pkg + "\n";
        p.edit().putString("log", (line + prev).substring(0, Math.min(4000, line.length() + prev.length()))).apply();
    }

    static String readLog (Context c) {
        return c.getSharedPreferences("log", Context.MODE_PRIVATE).getString("log", "");
    }

    /** Сервис-сторож + страховочная проверка каждые 15 минут. */
    static void arm (Context c) {
        try {
            c.startForegroundService(new Intent(c, WatchService.class));
        } catch (Throwable t) {
            Log.w(TAG, "service", t);
        }
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pi = PendingIntent.getBroadcast(c, 0, new Intent(c, AlarmReceiver.class), PendingIntent.FLAG_IMMUTABLE);
        am.setInexactRepeating(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + 60_000,
            AlarmManager.INTERVAL_FIFTEEN_MINUTES, pi);
    }
}
