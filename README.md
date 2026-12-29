# OwnYourFrame

A private, local-only photo frame app for Android-based digital frames. It shows a slideshow of the photos at the root of the SD card and lets you upload and delete photos from a browser on your home network. It needs no account, no cloud and no app on your phone.

## Target device

| | |
| --- | --- |
| Frame | YIAISIGN 10X1 (Frameo frame) |
| SoC / RAM | Rockchip RK3326, 1 GB |
| Android | 11 (API 30), firmware `YJ_3326S_10X1-202606011146` |
| Display | 1280 × 800, 160 dpi, touchscreen |
| Storage | microSD card formatted **FAT32** (the firmware does not mount exFAT) |

The app requires Android 11 or newer (`minSdk 30`). Other devices may work but are untested.

## Features

- **Slideshow** of JPEG, PNG and WebP photos from the SD-card root, with crossfades, swipe navigation, shuffle and automatic collages of up to 5 photos.
- **Web interface** on port 8080: login, gallery, upload (CRC-verified) and delete. Only clients on the frame's local subnet are accepted.
- **Settings** on the touchscreen: Wi-Fi, web login, slideshow, brightness, sleep schedule, SD card, clock/date/weather widget, and maintenance shortcuts.
- **Home app**: opens at boot and returns to the front if its process is restarted.
- **Privacy**: no analytics and no outbound connections, except the optional weather widget (Open-Meteo, off by default). The install script blocks camera and microphone access for all apps.

## Build

Requirements: JDK 17, Android SDK (platform 34, build-tools 34). Point `JAVA_HOME` and `ANDROID_HOME` (or `sdk.dir` in `local.properties`) at them.

```powershell
.\gradlew.bat assembleDebug       # app\build\outputs\apk\debug\app-debug.apk
.\gradlew.bat testDebugUnitTest   # unit tests
```

The debug key is created per PC (`%USERPROFILE%\.android\debug.keystore`). Updating an install built on another PC requires uninstalling first, which deletes the app's settings.

## Install

Requirements: USB debugging enabled and authorized on the frame, and `adb` (Android SDK platform-tools) on `PATH`. Otherwise pass `-Adb <path to adb.exe>`.

```powershell
.\tools\install.ps1
```

The script installs the debug APK and:

1. Makes OwnYourFrame the Home app. Frameo stays installed.
2. Blocks camera and microphone access for all apps.
3. Grants All files access, "Modify system settings" and "Display over other apps".
4. Sets the default web login `home` / `password` (an existing login is kept) and turns the web server on.

Options: `-Apk <file>`, `-WebUser <name>`, `-WebPassword <password>`. **Change the default password** in Settings → Web server.

## Use

- **Tap** the slideshow, then **Settings**. **Swipe** left or right to change photos.
- **Press and hold** the clock widget, then drag it to move it.
- **Web interface:** open the address shown in Settings → Network (for example `http://192.168.1.50:8080`) from a phone or PC on the same network.

## Uninstall

```powershell
.\tools\uninstall.ps1
```

Makes Frameo the Home app again, turns off sleep mode (its device-admin permission blocks uninstalling), then removes OwnYourFrame. The camera and microphone block stays; to lift it, run `.\tools\privacy-lockdown.ps1 -Revert`.

## Recovery

Keep USB debugging enabled. Settings → Maintenance opens Android Settings and Developer options from the touchscreen.

## License

[GPL-3.0](LICENSE)
