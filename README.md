# Countdown

## Android TV / Google TV

The separate `tv` module installs alongside the phone app as `Countdown TV`
(package `ru.countdown.app.tv`). Android 8.0 or later is required.
Samsung Tizen and LG webOS do not support this APK.

- Separate hour (00-99), minute (00-59), and second (00-59) controls.
- Landscape layout with large text, remote D-pad/OK navigation and focus outlines.
- TV launcher entry and dedicated banner; no touchscreen required.
- Foreground countdown continues after Home/Back; reopen to see the remaining time.
- Enable device administration from the app for automatic sleep mode. Some TV
  firmware does not expose this feature. Without it the timer only finishes its
  countdown; it cannot force the television off or close other apps.
- At expiry the service first returns to the TV launcher and then calls
  `DevicePolicyManager.lockNow()` when the permission is active. This hides the
  current app and puts supported TVs into sleep/lock mode; it is not a power-off command.
- Screen locking is not a guaranteed TV power-off/HDMI-CEC command. Firmware power
  management may delay background work. Force-stop and reboot do not preserve a
  running timer; check the behavior on the intended television before use.

Build in Android Studio by selecting the `tv` run configuration, or run:

```text
gradlew.bat :tv:assembleDebug :tv:lintDebug
adb install -r Countdown-TV-debug.apk
```

The TV APK is published separately at [Countdown-TV-debug.apk](https://github.com/avbetekhtin/Countdown/raw/refs/heads/main/Countdown-TV-debug.apk).
The phone APK remains [Countdown-debug.apk](https://github.com/avbetekhtin/Countdown/raw/refs/heads/main/Countdown-debug.apk).

TV device checks: launch from the TV home screen, navigate all time controls with
the D-pad and OK, try 00:00:10, cancel a timer, then run one after pressing Home.
Check device administration support and the result at expiry. Build/lint checks
do not substitute for these tests on the actual TV firmware.

Android sleep timer built with Kotlin and Jetpack Compose.

## What it does

- Counts down hours, minutes, and seconds from a foreground service.
- Keeps the timer alive when the app is in the background.
- Shows the remaining time in a persistent notification.
- Requests Android Device Administrator access and locks the device when the timer ends.

Android does not allow a regular third-party app to force-close other applications. When the timer finishes, Countdown locks the device; the system then handles the running apps. Device Administrator access must be enabled once from the app.

## Build

Open this folder in Android Studio and let it sync Gradle. From a terminal with the Android SDK configured:

```text
gradlew.bat :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Test flow

1. Install the debug APK on an Android 8.0+ device or emulator.
2. Grant notification permission when prompted.
3. Tap `Разрешить блокировку экрана` and activate the device administrator.
4. Set a short timer, start it, send the app to the background, and wait for the device to lock.
