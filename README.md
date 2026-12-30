# OwnYourFrame

![OwnYourFrame running on the frame: a two-photo collage with the clock and weather widget](docs/images/slideshow.webp)

*Screenshots use generated demo photos and sample weather.*

OwnYourFrame is an Android photo frame app built to keep your personal photos private. It displays photos from the SD card and lets you manage them over your home Wi-Fi, without sending them through a third-party cloud server or having to trust how that provider stores and protects them.

It runs as the frame's home screen, with Frameo installed but disabled. The slideshow adapts when you rotate the frame, and scanning its QR code opens the photo manager in your phone's browser, already signed in. No cloud account or phone app is required. The optional weather widget uses Open-Meteo and does not send photos.

## Target device

| | |
| --- | --- |
| Frame | YIAISIGN 10X1 (Frameo frame) |
| SoC / RAM | Rockchip RK3326, 1 GB |
| Android | 11 (API 30), firmware `YJ_3326S_10X1-202606011146` |
| Display | 1280 × 800, 160 dpi, touchscreen |
| Storage | microSD card formatted **FAT32** (the firmware does not mount exFAT) |

The app requires Android 11 or newer (`minSdk 30`). Other devices may work but are untested.

To check a frame, enable USB debugging and run:

```powershell
adb shell "getprop ro.product.model; getprop ro.board.platform; getprop ro.build.display.id"
# Same frame:  10X1 / rk3326 / YJ_3326S_10X1-...
adb shell getprop ro.build.version.release
# Must be 11 or newer
adb shell "wm size; ls /storage"
# 1280x800 here (other sizes work); the SD card appears as a folder like 1D02-2653 when mounted
```

## Features

- **Slideshow** of JPEG, PNG and WebP photos from the SD-card root, with crossfades, swipe navigation and a shuffle that keeps shots of the same moment apart.
- **Layouts that follow the frame's position**: photos shaped like the screen fill it, the others are paired (portraits side by side on a lying frame, landscapes stacked on a standing one), and collages of 3–5 photos appear now and then.
- **Clock, date and weather widget**, positioned by dragging it on the slideshow.
- **Web interface** on port 8080 for phones and PCs on the local network: sign in by password or by scanning a QR code on the frame, browse, upload (checksum-verified) and delete. Clients outside the frame's local subnet are refused.
- **Home app**: opens at boot and returns to the front if its process is restarted.
- **Updates over Wi-Fi** from the PC, verified by SHA-256 and the app's signing key, confirmed with one tap on the frame.
- **Privacy**: no accounts, no analytics. The only outside connection is the weather from Open-Meteo, which can be turned off. The install script blocks camera and microphone access for all apps.

## Prerequisites

Everything runs on a Windows PC. Installing a ready-made APK needs only `adb`; building also needs the JDK and the Android SDK.

| Tool | Needed for | How to get it |
| --- | --- | --- |
| Android SDK Platform-Tools (`adb`) | Install | `winget install Google.PlatformTools`, or [download](https://developer.android.com/tools/releases/platform-tools) and add the folder to `PATH` |
| JDK 17 | Build | `winget install EclipseAdoptium.Temurin.17.JDK` |
| Android SDK: platform 34 and build-tools 34.0.0 | Build | [Command-line tools](https://developer.android.com/studio#command-tools) only (no Android Studio), set up as below |

To set up the Android SDK in, for example, `C:\android-sdk`: extract the command-line tools zip and move its `cmdline-tools` folder to `C:\android-sdk\cmdline-tools\latest`, then run:

```powershell
C:\android-sdk\cmdline-tools\latest\bin\sdkmanager.bat --licenses
C:\android-sdk\cmdline-tools\latest\bin\sdkmanager.bat "platforms;android-34" "build-tools;34.0.0"
```

Gradle does not need to be installed: `gradlew.bat` downloads Gradle 8.9, and the first build downloads the Android Gradle plugin and libraries, so it needs an Internet connection.

Check the setup:

```powershell
adb devices          # the frame is listed as "device" (not "unauthorized")
java -version        # 17.x, only for building
```

## Build

Point `JAVA_HOME` at the JDK and `ANDROID_HOME` at the Android SDK (or set `sdk.dir` in `local.properties`), for example:

```powershell
$env:JAVA_HOME = (Get-ChildItem 'C:\Program Files\Eclipse Adoptium\jdk-17*' | Select-Object -Last 1).FullName
$env:ANDROID_HOME = 'C:\android-sdk'
```

```powershell
.\gradlew.bat assembleDebug       # app\build\outputs\apk\debug\app-debug.apk
.\gradlew.bat testDebugUnitTest   # unit tests
```

The debug key is created per PC (`%USERPROFILE%\.android\debug.keystore`). Updating an install built on another PC requires uninstalling first, which deletes the app's settings.

## Install

With the frame connected over USB (see [Prerequisites](#prerequisites)); pass `-Adb <path to adb.exe>` if `adb` is not on `PATH`:

```powershell
.\tools\install.ps1
```

The script installs the debug APK and:

1. Makes OwnYourFrame the Home app and disables Frameo, which stays installed. Android then deletes the Wi-Fi network saved during Frameo's setup; reconnect once on the frame (tap the slideshow, **Settings → Wi-Fi → Wi-Fi settings**). Networks saved there are kept.
2. Blocks camera and microphone access for all apps.
3. Grants All files access, "Modify system settings", "Display over other apps", "Install unknown apps" (used only to update OwnYourFrame itself) and the sleep-mode permission (device admin, used only to turn the screen off at the sleep time), so the frame never asks for them.
4. Sets the default web login `home` / `password` (an existing login is kept) and turns the web server on.

Options: `-Apk <file>`, `-WebUser <name>`, `-WebPassword <password>`. **Change the default password** in Settings → Manage photos.

## Update over Wi-Fi

After the first install over USB, new versions need no cable. The script uses the same sign-in as the photo page, so first look on the frame: tap the slideshow, then **Manage photos**. It shows the frame's address (for example `http://192.168.1.50:8080`) and "Sign in with username: …".

```powershell
.\gradlew.bat assembleDebug
.\tools\update.ps1 -Frame 192.168.1.50 -User home
```

- `-Frame`: the address shown on the frame.
- `-User`: the username shown on the frame; it can be left out if it is the default `home`.
- The script then asks for the password. It is the one set on the frame, or `password` if it was never changed.

Then tap **Install** on the frame; settings, photos and permissions are kept. The frame installs the APK only if its SHA-256 matches what the PC sent, it is OwnYourFrame signed with the same key (built on the PC that installed it), and it is not an older version.

## Use

### On the frame

| Action | Result |
| --- | --- |
| Swipe left / right | Next / previous slide |
| Tap | Menu with **Manage photos** and **Settings** |
| Press and hold the clock, then drag | Moves the clock and weather widget |
| Turn the frame upright or flat | Layouts switch to the new shape from the next slide |

**Settings** (the arrow at the top left goes back):

| Page | What it does |
| --- | --- |
| Manage photos | QR code and address for adding and deleting photos from a phone or computer; username and password; on/off switch |
| Wi-Fi | Wi-Fi and Internet status (green / yellow / red); opens Wi-Fi settings |
| Slideshow | Time per slide, fill the screen, shuffle, collages and their maximum size (2–5) |
| Display | Brightness; sleep mode that turns the screen off and on at set times |
| Widgets | Clock and weather on or off, style (Classic, Card, Compact bar, Big clock), time, date, time zone, weather city and °C / °F |
| SD card | Card status, photo count, free space, rescan |
| Maintenance | Opens Android Settings or Developer options |
| Device | Model, Android and app version, memory |

The weather city defaults to the city of the frame's time zone and can be changed by searching in Settings → Widgets. Weather is hidden while the frame has no Internet connection.

### From a phone or PC

![OwnYourFrame web interface showing the upload area and four demo photos](docs/images/web-gallery.webp)

1. On the frame, tap the slideshow, then **Manage photos**. Scan the QR code with the phone's camera to sign in without a password, or open the address shown there (for example `http://192.168.1.50:8080`) and sign in with the username and password. Each QR code works once; sessions end after 2 hours without activity, on sign-out, or when the password is changed on the frame.
2. **Upload**: drop photos on the page or choose them (up to 50 MB each). Photos already on the frame are skipped; one progress bar shows the whole batch.
3. **Browse**: 60 photos per page; tap a photo to view it full size.
4. **Delete**: select photos, then delete them from the bar at the bottom.

Photos are stored at the root of the SD card under their original names; a name already taken gets `-1`, `-2`, … added, so nothing is overwritten. You can also copy photos to the card from a PC.

## Uninstall

```powershell
.\tools\uninstall.ps1
```

Enables Frameo and makes it the Home app again, turns off sleep mode (its device-admin permission blocks uninstalling), then removes OwnYourFrame. The camera and microphone block stays; to lift it, run `.\tools\privacy-lockdown.ps1 -Revert`.

## Recovery

Keep USB debugging enabled. Settings → Maintenance opens Android Settings and Developer options from the touchscreen.

## License

[GPL-3.0](LICENSE)
