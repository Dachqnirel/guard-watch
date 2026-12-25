# Guard Watch

Android watchdog for a self-imposed device lockdown. It runs with device-owner
rights delegated by [OwnDroid](https://github.com/BinTianqi/OwnDroid) through
Dhizuku and keeps the phone in a known state:

- **Browsers, Reddit clients and third-party Telegram clients** are hidden the
  moment they are installed (detected by the links they handle, not by a fixed
  package list).
- **App stores sleep.** Google Play, Galaxy Store, RuStore, F-Droid and any other
  `market://` handler are suspended (Play is hidden, since Android refuses to
  suspend it). They wake up on their own only while the screen is off and the
  phone is charging, so installed apps can update overnight.
- **User restrictions** are re-applied if removed: no unknown sources, no safe
  boot, no factory reset, no Private DNS changes, no app control, no extra users.

## Managed configuration

Set through OwnDroid → Apps → Guard Watch → Managed configuration:

| key            | effect                                              |
|----------------|-----------------------------------------------------|
| `stores_open`  | keep the stores awake (to update an app by hand)    |
| `locks_paused` | stop re-applying the user restrictions              |

To close the stores again, set `stores_open` explicitly to `false` and save.

## Build

```sh
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`fakebrowser`, `faketg` and `fakereddit` are tiny test apps that only register
the intents a browser, Telegram client or Reddit client would; install one and
it should disappear within a second.
