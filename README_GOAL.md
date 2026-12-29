# OwnYourFrame — Private, Local-Only Digital Photo Frame

*Your photos. Your frame. No cloud.*

**Project status (2026-12-29):** USB ADB access established and confirmed to survive a reboot with Frameo enabled. Home launcher and native Android Settings behavior investigated. 128 GB FAT32 microSD mounting and ADB directory listing confirmed after resolving unsupported exFAT. OwnYourFrame-specific file picker/photo reading, root status, and physical microphone/camera presence still require verification. No custom application has been installed yet.

## 1. Project objective

Add a private, standalone photo display mode to an existing YIAISIGN 10X1 digital picture frame using our own lightweight, open-source Android application.

OwnYourFrame is installed **alongside Frameo**. Frameo stays installed, enabled and fully functional as the frame's default app and Home launcher; OwnYourFrame is an additional app that the owner opens when wanted, and closing it returns to Frameo.

The frame should display photos directly from a removable microSD card, without requiring a phone app, Internet access, a cloud account, a subscription, a NAS or a dedicated server.

OwnYourFrame also runs a small built-in web server for managing photos from a browser on a phone or a PC on the same local network: view, upload and delete photos on the card. The server is reachable only from the local network, never from other networks or the Internet, and is protected by simple credentials.

All OwnYourFrame photos are stored directly at the **root of the microSD card**: no OwnYourFrame folders or subdirectories.

Two supported workflows:

```text
Computer -> Copy photos to the root of the microSD card -> Insert card into frame -> Slideshow
Phone or PC browser on the local network -> Log in to OwnYourFrame's web page -> Upload or delete photos -> Card root updated -> Slideshow
```

This document captures the project requirements, research, and actual diagnostic session. No rooting, firmware flashing, or custom app installations have been performed.

## 2. Device and current software

The owner identified the device as a **YIAISIGN 10X1**, with Shenzhen Jueyi Technology mentioned on the product and Frameo installed. The exact corporate/manufacturing relationship has not been independently established.

### Confirmed specifications of our unit (USB ADB)

| Component | Actual reading / interpretation |
| --- | --- |
| Product / model / device | `10X1` / `10X1` / `10X1` |
| Android manufacturer identifier | `incar` |
| Android brand | `IQUAL` |
| Board platform | Rockchip `rk3326` |
| Android version | **11 (API 30)** |
| Primary ABI | `armeabi-v7a` (32-bit ARM userspace) |
| Firmware build | `YJ_3326S_10X1-202606011146` |
| Android security patch | 2022-01-05 |
| RAM total | 991,252 KiB (~968 MiB; 1 GB class) |
| RAM available at measurement | 429,264 KiB (~419 MiB) |
| Swap total | 743,432 KiB (~726 MiB) |
| Display resolution | 1280 × 800 |
| Display density | 160 dpi |
| Userdata filesystem | 25 GiB total, 626 MiB used, 24 GiB available (rounded `df -h` readings) |
| Removable storage volume | 128 GB microSD detected and mounted after FAT32 formatting; current path `/storage/1D02-2653` |
| Frameo package | `net.frameo.frame` |
| USB ADB | **Authorized and working** |
| SELinux | **Permissive** |
| Root privileges | Not yet tested successfully |
| Microphone and camera | Android advertises both; physical hardware not confirmed |

The firmware identifier appears to contain a June 2026 build timestamp, but the security-patch date is January 2022. A newer firmware build does not guarantee newer security patches.

### Same-model community reference (different hardware)

The [YIAISIGN 10X1 community notes](https://github.com/wesbos/photo-frame-dashboard/blob/main/docs/yiaisign-10x1.md) describe another device using RK3126, Android 6.0.1, a 2016 security patch, and Biu Frame software. They reported factory root and permissive SELinux on that unit.

**Do not use the RK3126-specific flashing, partition, root, or debloat scripts on our RK3326-based device.** Same model names can refer to substantially different hardware. Our actual diagnostic results take precedence over the community reference.

## 3. Privacy and security requirements

The project is motivated by minimizing trust in third-party cloud infrastructure, proprietary software and manufacturer firmware.

Frameo's [privacy policy](https://privacy.frameo.com/) states that media may be temporarily stored in encrypted form during transfer, optional cloud backups are encrypted, and device and usage information is collected. These are the provider's stated practices, not an independent audit. There is no confirmed evidence that our device is secretly collecting photos or audio.

Our desired behavior:

- No cloud services, accounts, subscriptions, analytics, ads or telemetry.
- The slideshow works with Wi-Fi and Internet disconnected. Only the web server uses the network, and only the local network.
- OwnYourFrame never needs Internet access and makes no outbound connections. It requests `android.permission.INTERNET` solely because Android requires it to open the web server's listening socket on the local network.
- No `android.permission.RECORD_AUDIO` or camera permission in the custom app.
- No unnecessary permissions, remote administration features, or uploads to external services.
- The web server is reachable only from the frame's local network and requires credentials (see [Local network web server](#local-network-web-server)).
- Photos are read from the root of the SD card; do not copy them into internal storage.
- OwnYourFrame never modifies the contents of photo files. Photos are added or deleted only through an explicit, authenticated action in the web interface; uploads never overwrite existing files.
- The frame joins the home Wi-Fi network for the local web interface. Frameo's own photo receiving requires Internet access; whether the frame's Internet access is allowed or blocked at the router is the owner's choice and does not affect OwnYourFrame. Blocking it at the router keeps OwnYourFrame's web interface working while cutting Frameo's cloud features.
- Use USB-only ADB for initial installation and diagnostics; do not enable wireless ADB.
- USB ADB stays enabled permanently so the device can always be recovered from a trusted PC. Never disable ADB or USB debugging, and never revoke the trusted PC's authorization.

The custom APK does not replace the manufacturer-controlled Android system. An app with no outbound networking or microphone permissions cannot guarantee that system applications, Frameo or the firmware behave the same way. Blocking the frame's Internet access at the router substantially reduces external data exposure. Avoid installing untrusted system packages or giving apps root privileges.

**Confirmed security concerns on this unit:** SELinux is permissive (policy violations are logged rather than enforced), the security patch is dated January 2022, and Android declares microphone and camera features. The manufacturer updater and sound recorder are installed. None of these facts alone proves that photos or audio are being collected or uploaded. Do not equate Android feature declarations with physical hardware.

## 4. Proposed application

Application name: **OwnYourFrame** (chosen by the owner; availability/trademark checks have not been done).

- Repository: [alexmuraru27/OwnYourFrame](https://github.com/alexmuraru27/OwnYourFrame)
- Package: `io.github.alexmuraru27.ownyourframe`
- Tagline: *Your photos. Your frame. No cloud.*

### Minimum viable product (MVP)

- Native fullscreen slideshow.
- Read pictures directly from the root of the microSD card (see [SD-card root storage](#sd-card-root-storage)).
- Display JPEG and PNG; optionally support other formats available on the target Android version.
- Read directly from the card; no mandatory import, external server or phone.
- Built-in local network web server with simple credentials for viewing, uploading and deleting photos from a phone or PC browser (see [Local network web server](#local-network-web-server)).
- Pick up uploaded and deleted photos without restarting the slideshow.
- Configurable slideshow interval.
- Sequential and random playback.
- Fit-to-screen mode that preserves the image aspect ratio.
- Simple touch controls for pause, previous, next and settings.
- Handle an absent, removed, empty or unreadable card gracefully.
- Run the slideshow without a network connection or special root permissions.
- Provide a touchscreen-accessible maintenance menu with Android Settings, Developer Options (or instructions to open them through Settings if the direct shortcut fails), device information, web server settings (on/off, address, and setting or resetting the web username and password), and a way to exit the slideshow and return to Frameo.
- Coexist with Frameo (see [Coexistence with Frameo](#coexistence-with-frameo)).

### Coexistence with Frameo

- Frameo stays installed, enabled and the default Home launcher. OwnYourFrame never disables, replaces or force-stops Frameo.
- OwnYourFrame does not declare a Home launcher activity, so Android never prompts to choose a Home app and Frameo's startup behavior is unchanged.
- OwnYourFrame declares a normal `LAUNCHER` activity. Exiting OwnYourFrame, or pressing Home, returns to Frameo.
- OwnYourFrame does not auto-start its slideshow at boot or bring itself to the foreground; the owner opens it when wanted.
- A touchscreen way to open OwnYourFrame without a PC must be confirmed on this firmware (for example via Android Settings app info, or a launch shortcut reachable from Frameo). ADB launch is the development fallback.
- Frameo writes to the microSD card and can display photos from external storage. Verify that Frameo does not move, rename or delete files at the card root, and note whether Frameo also shows OwnYourFrame's photos.
- Test interactions: Frameo returning itself to the foreground while OwnYourFrame is displayed, and Frameo's sleep schedule versus OwnYourFrame keeping the screen on.

### SD-card root storage

- All photos live directly at the root of the microSD card. OwnYourFrame creates no folders and does not read subfolders.
- Android creates standard media folders (`DCIM`, `Pictures`, etc.) on mount, and Windows/formatters can add `System Volume Information` and `autorun.*`. OwnYourFrame ignores all directories and any non-image, hidden (`.`-prefixed) or macOS metadata (`._*`) files.
- Discover the removable volume at runtime (`StorageManager.getStorageVolumes()`, removable volume, `getDirectory()` on API 30). Do not hardcode `/storage/1D02-2653`; another card or a reformat changes the volume ID.
- OwnYourFrame needs read and write access to the card root:
  - Preferred: Storage Access Framework (`ACTION_OPEN_DOCUMENT_TREE`) on the card root with persisted read/write URI permission. Android 11 can refuse tree access to the root of an SD card volume it considers reliable; verify on this device with DocumentsUI.
  - Fallback if root selection is refused: **All files access** (`MANAGE_EXTERNAL_STORAGE`), granted by the owner in Settings > Apps > Special app access > All files access, or with `adb shell appops set <package> MANAGE_EXTERNAL_STORAGE allow`.
- FAT32 limits a directory to 65,536 entries, and each long file name uses several entries (one per 13 characters, plus one). A single root directory therefore holds roughly 10,000–20,000 photos depending on name length. Keep uploaded names short, show the photo count and free space in settings, and refuse uploads when the root directory is full.
- Large root directories enumerate slowly on FAT32; cache the listing and refresh it after uploads or card changes rather than rescanning for every slide.

### Local network web server

A small HTTP server built into OwnYourFrame lets the owner manage the frame's photos (view, upload and delete) from a phone or PC browser on the same local network.

**Local network only**

- Listen on a non-privileged port (for example `8080`), bound only to the frame's Wi-Fi interface address, never to all interfaces.
- Accept a connection only if the client address is in the same subnet as the frame's Wi-Fi interface (from Android `LinkProperties`). Reject every other source, including public addresses that could arrive through a router port forward.
- No UPnP/NAT-PMP port mapping, tunnels, relays or cloud connectivity. The app makes no outbound connections.
- Run only while Wi-Fi is connected; stop listening when Wi-Fi disconnects.
- The server can be turned on and off from OwnYourFrame's settings. Settings show the address to open, e.g. `http://192.168.1.50:8080`.

**Credentials**

- One account: a username and a password. There is no default username or password; the web server stays off until both are set.
- Username and password are set, changed and reset **only from OwnYourFrame's settings on the frame's touchscreen**, never through the web interface:
  - **Set**: first-time setup asks for a username and a password (entered twice to confirm, with a show/hide toggle).
  - **Change**: edit the username, the password, or both.
  - **Reset**: if the password is forgotten, enter a new username and password on the frame without needing the old password. Physical access to the frame is the trust anchor for recovery.
- Username: required, trimmed, limited length. Password: required, minimum length (e.g. 8 characters).
- Any set, change or reset immediately invalidates all existing web sessions and clears failed-login lockouts.
- The settings screen never displays the stored password.
- Store only a salted password hash (e.g. PBKDF2) and the username in app-private storage.
- Log in through a simple form; on success, issue a random session token in an `HttpOnly`, `SameSite=Strict` cookie that expires after inactivity. Provide logout.
- Add an increasing delay and temporary lockout after repeated failed logins.
- Traffic is plain HTTP on the local network, so anyone able to capture LAN traffic could read the credentials and photos. Use a unique password not reused elsewhere. HTTPS with a self-signed certificate is a possible later enhancement.

**Web interface (phone and PC)**

- Plain HTML page, no external scripts, fonts or CDNs. Responsive layout that works equally well in phone browsers (touch, small screens) and PC browsers (mouse, large screens).
- Gallery of the photos at the card root with small thumbnails, file name and date, paginated for large collections. Thumbnails are generated on the frame at low resolution and cached in OwnYourFrame's private cache, never written to the card.
- Upload: select multiple photos with the browser file picker (the phone's gallery or camera roll, or files on a PC), plus drag-and-drop on PC, with progress and a per-file result.
- Delete: select one or more photos and delete them after an explicit confirmation. Deletion is permanent (the card has no recycle bin). The slideshow skips deleted photos immediately.

**Uploads**

- Accept JPEG and PNG (plus any other formats the slideshow supports). Validate content by file signature and successful image decoding of the bounds, not only by extension.
- Enforce a configurable maximum file size and check free space on the card before writing.
- Save directly to the card root. Sanitize file names: strip path components, remove FAT32-invalid characters (`\ / : * ? " < > |`) and leading dots, and limit length.
- Never overwrite: on a name collision, add a numeric suffix.
- Write to a temporary hidden name and rename it on completion; delete partial files after a failed or cancelled upload.

**Deletes**

- Delete only image files at the card root that appear in the gallery. Reject directories, hidden files, non-image files and any name containing path separators or `..`.
- State-changing requests (upload, delete) use `POST` with a per-session anti-CSRF token in addition to the `SameSite=Strict` session cookie.
- Never modify the contents of existing photos; the only file operations are adding and deleting.

**Runtime**

- Run the server in a foreground service with a persistent notification, so the web interface works while Frameo is on screen.
- Optionally start the service at boot (`RECEIVE_BOOT_COMPLETED`) without opening OwnYourFrame's UI or taking the foreground from Frameo. Verify on this firmware.
- Keep memory low: stream uploads to the card instead of buffering whole files in RAM (see [Memory budget](#memory-budget)).
- Prefer a small self-written HTTP handler, or a single small, audited, well-known embedded server library if needed.

### Memory budget

The frame has 1 GB of RAM (991,252 KiB total). Android itself uses about 500 MB, and the remaining ~420 MB (measured `MemAvailable`: 429,264 KiB) is shared by Frameo, which keeps running, OwnYourFrame and system services. When memory runs short, Android's low-memory killer stops background processes, which can include Frameo or OwnYourFrame's web server. OwnYourFrame is designed to use as little memory as possible.

**Targets** (measured with `adb shell dumpsys meminfo <package>` as total PSS):

- Slideshow on screen plus web server running: under ~80 MB.
- Web server only, slideshow closed: under ~30 MB.
- No growth over a 24-hour soak test with continuous slideshow and periodic uploads/deletes.

**Images**

- Never decode photos at full resolution: a 12 MP photo needs ~48 MB as an ARGB_8888 bitmap. Read dimensions first (`inJustDecodeBounds`), then decode with `inSampleSize`/`ImageDecoder.setTargetSize` to at most the 1280 × 800 screen size (~4 MB in ARGB_8888, ~2 MB in RGB_565).
- Keep at most the current and next slide in memory (two bitmaps, also enough for a fade transition). Release previous bitmaps immediately.
- Decode on one background thread; never decode several photos in parallel.
- Thumbnails for the web gallery: decode with a large `inSampleSize` directly to thumbnail size, one at a time, cache them as small JPEG files in the app's cache directory (size-capped), and keep at most a small in-memory cache (a few MB).

**Web server**

- Small fixed thread pool (2–4 threads) and a cap on concurrent connections; extra requests wait or are refused.
- Stream uploads to the card through a small buffer (e.g. 64 KB); never hold a whole file in memory. Enforce a maximum request size.
- Validate uploads by reading image bounds only, not by fully decoding the image.
- Serve the gallery page by page; never build a response containing every photo.

**General**

- Keep the photo list as file names only; load dates/sizes per gallery page, not for the whole card.
- Single app process (a second process adds its own runtime overhead). No `android:largeHeap`.
- No WebView, no image-loading or networking frameworks, no heavy dependencies; plain Android APIs.
- Release bitmaps and caches when the slideshow leaves the screen (`onStop`) and in response to `onTrimMemory`.
- Check the per-app heap limit on the device (`adb shell getprop dalvik.vm.heapgrowthlimit`) and stay well below it.

### Possible later enhancements

- Resume slideshow and settings across reboots.
- Detect replacement/insertion of an SD card automatically.
- Fade transitions; optional fill/crop mode.
- Portrait and landscape rotation, including photo EXIF orientation.
- Brightness and scheduled screen sleep/wake, using supported Android APIs.
- Display video from the card if useful.
- Optional file filtering and on-device settings backup.
- HTTPS for the local web interface.

### Implementation direction

- Native Java or Kotlin Android application to keep resource use low; Java remains a practical starting choice.
- Confirmed test target: Android 11 / API 30. A minimum SDK of 30 is sufficient for this unit; a lower minimum SDK can be chosen later if broader compatibility is desired.
- Use a modern compile/target SDK compatible with our tooling; test behavior on the actual API 30 device. Avoid native libraries where possible, or ensure 32-bit ARM compatibility.
- Build using Android Studio, Android SDK, Android Gradle Plugin and Gradle wrapper.
- Access the card root as described in [SD-card root storage](#sd-card-root-storage). DocumentsUI and the external storage provider are installed, though picker functionality is not yet tested. Handle missing/replaced cards and revoked permissions gracefully.
- Decode images at display resolution and load at most two at a time (see [Memory budget](#memory-budget)).
- Use no external SDKs unless necessary; audit dependencies and the final APK manifest.
- Keep the source code available for inspection and local builds. Choose an explicit open-source license when creating the repository.

No APK has been developed or built yet.

## 5. Installation strategy

Start with the least invasive approach:

1. Establish USB ADB access.
2. Collect read-only diagnostics and identify the actual firmware.
3. Build or test a compatible slideshow APK.
4. Install the APK **alongside the existing Frameo app**. Frameo stays enabled and remains the default Home launcher.
5. Launch and test the slideshow and web interface manually, including SD-card removal and reboot behavior.
6. Confirm Frameo still works normally with OwnYourFrame installed, including after a reboot.
7. Keep a documented rollback procedure (uninstalling OwnYourFrame).

**Recovery is a release requirement:** the device must always be recoverable if something goes wrong. Two independent recovery paths are kept at all times:

- **USB ADB** stays enabled permanently, with the trusted PC authorized. It is never disabled.
- **Local touchscreen access**: Frameo remains the Home launcher, and OwnYourFrame exposes Android Settings locally, without a PC.

OwnYourFrame never changes ADB, USB debugging, Developer Options or the default launcher.

Do not root, unlock the bootloader, flash firmware, install Magisk, disable OTA updates, or run a generic debloat script just to implement an SD-card slideshow.

Do not disable or replace Frameo or the original launcher; on this firmware, disabling the only Home launcher can leave an unusable home screen.

## 6. Windows PC tooling

### Required for initial access

- Windows PowerShell.
- USB data cable (not a charge-only cable); use an appropriate USB port on the frame.
- Normal frame power adapter.
- Official [Android SDK Platform Tools](https://developer.android.com/tools/releases/platform-tools).
- An appropriate Windows USB driver only if device discovery fails. See [Android OEM USB driver documentation](https://developer.android.com/studio/run/oem-usb).

Platform Tools are installed and working on the owner's Windows PC at `D:\platform-tools`. For a new PC, download and extract the official Windows ZIP, then use the corresponding directory in PowerShell:

```powershell
cd D:\platform-tools
.\adb.exe version
```

Power the frame and connect it to the PC. In the Frameo settings, look for **About > Beta Program > ADB Access** or a similarly named option. Some firmware has ADB enabled already. Accept an on-device USB debugging prompt if shown.

```powershell
.\adb.exe devices -l
```

- `device`: connected and authorized.
- `unauthorized`: approve the debugging prompt.
- `offline`: troubleshoot connection or restart ADB.
- Empty list: check cable, port, ADB settings and Windows Device Manager.

Do not download random driver packs or enable remote ADB to bypass USB problems.

### Actual connection troubleshooting and resolution

- Initially Windows detected the frame, but ADB reported `unauthorized`.
- At one point the frame connected and then shut down/disconnected (Windows USB disconnect sound).
- Normal boot using the original power cable and adapter was successful. This suggests a possible USB power issue, but the cause is not confirmed.
- The ADB daemon was restarted and initialized successfully. The frame continued reporting `unauthorized` until a later attempt succeeded.
- The final status is `device`, with product/model/device all identified as `10X1`. The user did not specify the exact action that resolved authorization.
- No new USB driver, root exploit, or firmware modification was reported.

If the problem returns, use the normal power adapter and a known-good data cable, with a separate supported USB data connection if provided by the frame. If the device has only one shared power/data port, do not improvise a power-injection cable; verify a compatible powered data connection first. Do not flash or modify firmware while power is unstable.

To restart ADB authorization discovery, if needed:

```powershell
.\adb.exe kill-server
.\adb.exe start-server
.\adb.exe devices -l
```

Look for the USB debugging prompt on the frame; accept only the trusted PC. Do not toggle ADB Access off to troubleshoot. Do not install beta firmware updates.

For monitoring an unstable USB connection:

```powershell
while ($true) {
    .\adb.exe devices -l
    Start-Sleep -Seconds 1
}
```

Stop the loop with Ctrl+C.

### Required when building the app

- [Android Studio](https://developer.android.com/studio) and its recommended SDK packages.
- Android SDK Platform Tools (already covered above).
- Android SDK platform and Build Tools for the selected compile SDK.
- Compatible JDK (normally the one bundled with Android Studio) and Gradle wrapper.
- [Git](https://git-scm.com/download/win), optional for local version control.

An Android emulator is optional because the actual picture frame will be the primary test device.

## 7. Diagnostics and next steps

The following commands have been run successfully unless noted. Execute from `D:\platform-tools` in PowerShell. ADB was already authorized.

| Command after `adb shell` | Actual output |
| --- | --- |
| `getprop ro.product.manufacturer` | `incar` |
| `getprop ro.product.brand` | `IQUAL` |
| `getprop ro.build.display.id` | `YJ_3326S_10X1-202606011146` |
| `getprop ro.build.version.release` | `11` |
| `getprop ro.build.version.sdk` | `30` |
| `getprop ro.build.version.security_patch` | `2022-01-05` |
| `getprop ro.board.platform` | `rk3326` |
| `getprop ro.product.cpu.abi` | `armeabi-v7a` |
| `wm size` | `Physical size: 1280x800` |
| `wm density` | `Physical density: 160` |
| `getenforce` | `Permissive` |

### Storage

```text
adb shell ls -l /storage
total 3
drwxrwx--- 4 media_rw media_rw 3452 2017-08-04 12:00 emulated
drwxr-xr-x 2 root     root       60 2026-06-01 06:47 self

adb shell sm list-volumes all
private mounted null
emulated;0 mounted null
```

Both original readings of `/storage` were the same, before the later successful microSD test. No public/removable volume or SD-card UUID was shown at that point. The later tests below establish that the slot works when the card uses FAT32. Useful validation commands:

```powershell
.\adb.exe shell ls -l /storage
.\adb.exe shell sm list-volumes all
.\adb.exe shell df -h
```

Internal storage has ample space for the app, but the main photo collection should stay on removable storage.

### Confirmed 128 GB microSD compatibility and exFAT limitation

The owner inserted a 128 GB microSD card that Frameo did not initially recognize. Android and Linux both detected the hardware and partition, but the filesystem failed to mount.

```text
adb shell sm list-disks
disk:179,0

adb shell sm list-volumes all
private mounted null
public:179,1 unmountable 4ED7-ABD7
emulated;0 mounted null

adb shell cat /proc/partitions
...
179        0  124999680 mmcblk0
179        1  124983296 mmcblk0p1
...
```

The raw block device is approximately 128 GB (decimal), separate from the internal `rknand0` device. `blkid /dev/block/mmcblk0p1` returned no output from the ordinary ADB shell, but Android's volume manager explicitly identified the filesystem and failure:

```text
12-29 21:18:41.845 D vold: DISK mbr
12-29 21:18:41.845 D vold: PART 1 7
12-29 21:18:42.028 D vold: /dev/block/vold/public:179,1: LABEL="disk" UUID="4ED7-ABD7" TYPE="exfat"
12-29 21:18:42.032 E vold: public:179,1 unsupported filesystem exfat
```

`cat /proc/filesystems` reported `vfat`, `msdos`, `ext2`, `ext3`, `ext4`, `f2fs` and other kernel filesystems, but not exFAT. Kernel filesystem support alone is not proof that Android can mount a removable volume through its public storage framework. NTFS support was not verified. FAT32 is our confirmed solution. No root or firmware change was needed.

#### Windows formatting workflow

Windows' graphical format dialog only offered exFAT and NTFS for the 128 GB card. The owner successfully used [Rufus](https://rufus.ie/) v4.16.2445 to format the entire card.

**Warning:** Formatting erases the selected device. Back up files first, verify the correct removable disk and drive letter, and wait until all writes finish before safely ejecting it.

Actual successful formatting parameters:

| Setting | Value |
| --- | --- |
| Disk size | 119.2 GiB (~128 GB decimal) |
| Filesystem | Large FAT32 / FAT32 LBA (0x0c) |
| Partition scheme | MBR |
| Boot selection | Non bootable (resulting partition is not bootable) |
| Cluster size | 32,768 bytes |
| Sector size | 512 bytes |
| Partition offset | 1,048,576 bytes (sector 2048) |
| Partition size | 127,998,590,976 bytes |
| New filesystem volume ID | `1D02-2653` |
| Windows drive at time of formatting | `K:` (may change) |

Rufus reported `Format completed.` and successfully remounted the FAT32 volume. Its warnings concerning a Bitdefender VHD were unrelated to the SD card. The formatter created `autorun.inf` and `autorun.ico`; neither is needed by OwnYourFrame. A 128 GB FAT32 card is now proven to mount on this unit; sustained read/write tests across its entire capacity have not been performed.

#### Successful mounting in the frame

After reinsertion, the owner reported that the existing app was writing to the card. The ADB listing confirmed the new filesystem was mounted and readable by the shell:

```text
adb shell ls -l /storage
total 35
drwxrwx--- 16 root     media_rw 32768 2026-12-29 21:25 1D02-2653
drwxrwx---  4 media_rw media_rw  3452 2017-08-04 12:00 emulated
drwxr-xr-x  2 root     root        60 2026-06-01 06:47 self

adb shell ls -la /storage/1D02-2653
total 544
drwxrwx--- 2 root media_rw 32768 2026-12-29 21:25 Alarms
drwxrwx--- 3 root media_rw 32768 2026-12-29 21:25 Android
drwxrwx--- 2 root media_rw 32768 2026-12-29 21:25 Audiobooks
drwxrwx--- 2 root media_rw 32768 2026-12-29 21:25 DCIM
drwxrwx--- 2 root media_rw 32768 2026-12-29 21:25 Documents
drwxrwx--- 2 root media_rw 32768 2026-12-29 21:25 Download
drwxrwx--- 2 root media_rw 32768 2026-12-29 21:25 LOST.DIR
drwxrwx--- 3 root media_rw 32768 2026-12-29 21:25 Movies
drwxrwx--- 3 root media_rw 32768 2026-12-29 21:25 Music
drwxrwx--- 2 root media_rw 32768 2026-12-29 21:25 Notifications
drwxrwx--- 3 root media_rw 32768 2026-12-29 21:25 Pictures
drwxrwx--- 2 root media_rw 32768 2026-12-29 21:25 Podcasts
drwxrwx--- 2 root media_rw 32768 2026-12-29 21:25 Ringtones
drwxrwx--- 2 root media_rw 32768 2026-12-29 21:24 System Volume Information
-rwxrwx--- 1 root media_rw 34494 2026-12-29 21:24 autorun.ico
-rwxrwx--- 1 root media_rw   200 2026-12-29 21:24 autorun.inf
```

Android commonly creates media directories when a volume is first mounted. This listing doesn't establish which app created each directory, and does not by itself establish that ordinary third-party apps can read arbitrary files under Android 11's storage restrictions.

**Development implications:** Use the Storage Access Framework to select a dedicated photo folder (e.g. `Pictures/OwnYourFrame`) and persist read-only access. The current mount path is `/storage/1D02-2653`, but do not hardcode this volume ID, as another card or reformat changes it. Store URI permissions, detect unavailable volumes, handle card replacement and folder re-selection, and display a helpful compatibility message if the user inserts an unmountable card. Do not copy or alter original photos by default. Test the actual folder picker and image display from an installed app before declaring OwnYourFrame's storage implementation complete.

### Reported microphone and camera features

The feature query returned:

```text
feature:android.hardware.camera
feature:android.hardware.camera.any
feature:android.hardware.camera.autofocus
feature:android.hardware.microphone
```

These declarations are **not proof** that physical cameras or microphones are installed. Generic Android firmware may declare unpopulated components. Further read-only checks:

```powershell
.\adb.exe shell dumpsys media.audio_policy
.\adb.exe shell dumpsys media.camera
.\adb.exe shell dumpsys package net.frameo.frame
```

Inspect for `AUDIO_DEVICE_IN_BUILTIN_MIC`, available camera devices, and requested/granted `android.permission.RECORD_AUDIO` and `android.permission.CAMERA`. Avoid recording audio or video unless the owner explicitly decides to test it. Physical inspection or reliable exact-model hardware documentation provides stronger confirmation.

### SELinux and root

The first attempt accidentally concatenated two commands:

```text
PS D:\platform-tools> .\adb.exe shell getenforce.\adb.exe shell su -c id
/system/bin/sh: getenforce.adb.exe: inaccessible or not found
```

This error does **not** show that SELinux or root is absent. A separate `getenforce` query subsequently returned `Permissive`.

Root access remains unknown. It is not necessary for developing the initial application. If a separate check becomes useful later:

```powershell
.\adb.exe shell su -c id
```

### Installed applications of interest

| Package | Significance |
| --- | --- |
| `net.frameo.frame` | Frameo, confirmed present |
| `com.incar.update` | Manufacturer updater; behavior not verified |
| `com.DeviceTest` | Device test package; behavior not verified |
| `com.android.documentsui` | Android file picker |
| `com.android.externalstorage` | External storage provider |
| `com.android.soundrecorder` | Sound recorder package; presence is not proof of a physical microphone |
| `com.android.webview` | System WebView |
| `com.android.settings` | Android settings |
| `com.android.systemui` | System UI |
| `com.android.packageinstaller` | Android package installer |
| `com.android.permissioncontroller` | Android permission management |
| `android.rk.RockVideoPlayer` | Rockchip video player |

No packages have been removed or disabled. Full raw package/diagnostic output is preserved in the appendix. Redact unique device serial numbers, MAC addresses and any personal data before public sharing.

### ADB persistence and maintenance access (additional tests)

Initial read-only checks returned:

```text
adb shell settings get global adb_enabled
1
adb shell settings get global development_settings_enabled
null
adb shell getprop persist.sys.usb.config
adb
adb shell getprop sys.usb.config
adb
```

The `null` developer-settings value meant no explicit value was returned by that query, not that Developer Options were disabled. The owner later confirmed Developer Options showed **ON** in the UI.

Native Android Settings was opened successfully:

```powershell
.\adb.exe shell am start -a android.settings.SETTINGS
```

The direct Developer Options intent produced a very brief screen that closed immediately; its precise behavior is not yet resolved. Developer Options could nevertheless be seen through the Settings UI. A direct intent that launches successfully from ADB is not proof that the same action will remain accessible from OwnYourFrame; test the maintenance menu on the device.

```powershell
.\adb.exe shell am start -a android.settings.APPLICATION_DEVELOPMENT_SETTINGS
```

Normal reboot test (with the original Frameo app enabled):

```powershell
.\adb.exe reboot
# Wait until the frame is fully booted.
.\adb.exe devices -l
.\adb.exe shell settings get global adb_enabled
.\adb.exe shell getprop persist.sys.usb.config
```

Results after reboot: ADB returned as `device` (authorized, transport_id:3); `adb_enabled` remained `1`; `persist.sys.usb.config` remained `adb`. This confirms persistence and PC authorization for the normal reboot configuration, not for a disabled Frameo app.

### Home launcher discovery and force-stop test

```powershell
.\adb.exe shell cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME
```

Actual result:

```text
2 activities found:
  Activity #0:
    priority=0 preferredOrder=0 match=0x108000 specificIndex=-1 isDefault=true
    net.frameo.frame/.ui.activities.AWaitForDeferredInitCompleted
  Activity #1:
    priority=-1000 preferredOrder=0 match=0x108000 specificIndex=-1 isDefault=true
    com.android.settings/.FallbackHome
```

Frameo is the only identified full Home launcher; the negative-priority Android FallbackHome is not a conventional desktop launcher. The owner temporarily force-stopped Frameo:

```powershell
.\adb.exe shell am force-stop net.frameo.frame
```

**Observed result:** Frameo automatically started again. It has not been persistently disabled, removed or replaced. Force-stop is not equivalent to disabling the package.

OwnYourFrame does not declare a Home launcher activity; Frameo stays the default Home app. OwnYourFrame declares a normal `LAUNCHER` activity for opening it and for ADB testing. Do not override the default launcher or disable Frameo.

### Recovery and lockout prevention

- Keep Frameo enabled at all times; it is the Home launcher and the primary fallback UI.
- Keep the original power adapter connected and use a stable USB-only ADB connection during testing.
- Keep USB debugging enabled permanently; never disable ADB, revoke the existing USB debugging authorization or turn on wireless debugging.
- Keep Frameo's **ADB Access** setting ON. After any Frameo or firmware update, confirm `.\adb.exe devices -l` still reports `device`.
- If the PC loses authorization while USB debugging is enabled, the device must expose a visible USB authorization prompt so that the owner can approve it.
- Optionally make a secure offline backup of the trusted host ADB key pair from `%USERPROFILE%\.android\adbkey` and `%USERPROFILE%\.android\adbkey.pub`. The private key is sensitive: never include it in Git, app source, this README, or diagnostic exports. Restoring a key pair only helps if the device continues to trust that key.
- If the device loses ADB and no functional Home/Settings UI remains, recovery is much harder; do not intentionally create that scenario.
- Re-test the full reboot, local Settings access, authorization prompt and Frameo's Home launcher behavior after the custom app has been installed.
- Official references: [Frameo ADB guide](https://support.frameo.com/hc/en-us/articles/6126183308434--How-to-Enable-ADB-on-Your-Frame), [Android developer options](https://developer.android.com/studio/debug/dev-options), [Android Debug Bridge](https://developer.android.com/tools/adb).

## 8. Example APK installation and rollback

Once an APK has been built:

```powershell
.\adb.exe install .\OwnYourFrame.apk
.\adb.exe shell am start -n io.github.alexmuraru27.ownyourframe/.slideshow.SlideshowActivity
```

To return to Frameo, if installed under the expected package name:

```powershell
.\adb.exe shell monkey -p net.frameo.frame 1
```

To remove the custom app:

```powershell
.\adb.exe uninstall io.github.alexmuraru27.ownyourframe
```

Frameo stays installed and enabled throughout; uninstalling OwnYourFrame leaves the frame exactly as Frameo configured it. Photos at the card root remain on the card.

## 9. Alternative projects and references

- [YIAISIGN 10X1 hardware notes](https://github.com/wesbos/photo-frame-dashboard/blob/main/docs/yiaisign-10x1.md) — a same-model hardware and ADB reference; do not blindly run model-specific scripts.
- [watercrossing/frameo-pictureframes](https://github.com/watercrossing/frameo-pictureframes) — a successful conversion using Android slideshow software, Nextcloud, FTP, WireGuard and Magisk on a different frame. Useful for ideas, but not necessary for our local-only use case.
- [Simple Frame (F-Droid)](https://f-droid.org/packages/com.louissimonmcnicoll.simpleframe/) — GPLv3, Android 6+, local-only slideshow without networking. A candidate for initial testing or adaptation; external SD-card compatibility and startup behavior still need verification.
- [OpenPhotoFrame (F-Droid)](https://f-droid.org/packages/io.github.micw.openphotoframe/) — local and Nextcloud slideshow app, Android 7+; our Android 11 satisfies the listed minimum version.
- [ImmichFrame](https://github.com/immichFrame/ImmichFrame) and [Immich Kiosk Frameo setup guide](https://docs.immichkiosk.app/misc/frameo/) — self-hosted alternatives if we ever decide to support a photo server.
- [Frameo: Play from External Storage](https://support.frameo.com/hc/en-us/articles/6179369638674--Play-from-External-Storage) — existing Frameo versions may already display files directly from microSD; we can test this offline while developing our own app. FAT32-formatted microSD cards up to 32 GB are a common compatibility starting point.
- [Frameo: Offline operation](https://support.frameo.com/hc/en-us/articles/8862934490130--Does-the-Frame-Work-Without-Wi-Fi)
- [Frameo privacy policy](https://privacy.frameo.com/)

## 10. Milestones and acceptance criteria

- [x] Install official Android Platform Tools on the Windows PC.
- [x] Verify and authorize USB ADB access.
- [x] Collect Android version, firmware, chipset, RAM, display, internal storage and package list.
- [x] Check SELinux status and Android microphone/camera feature declarations.
- [x] Verify USB ADB remains authorized after a reboot with Frameo enabled.
- [x] Verify native Android Settings opens via ADB and investigate available Home activities.
- [x] Confirm Frameo restarts automatically after force-stop.
- [ ] Implement and test touchscreen maintenance menu without a PC or ADB.
- [ ] Verify Frameo remains the default Home launcher and fully functional with OwnYourFrame installed, including after a reboot.
- [ ] Confirm a touchscreen way to open OwnYourFrame while Frameo is the Home launcher.
- [x] Diagnose the 128 GB microSD card: detected by Android but exFAT unsupported.
- [x] Format as FAT32 and confirm Android mounts the card and the ADB shell can list the root directory.
- [ ] Verify OwnYourFrame read/write access to the card root (Storage Access Framework root selection, or All files access) and direct reading of JPEG/PNG files.
- [ ] Investigate physical microphone/camera presence and audio routing if desired.
- [ ] Optionally check factory root availability (not required for initial app).
- [ ] Test an existing local-only slideshow app or build a minimal test APK.
- [ ] Validate access to the SD card root and display JPEG/PNG files without changing or importing the originals.
- [ ] Verify slideshow behavior on the frame with Wi-Fi disabled and no Internet access.
- [ ] Verify the web interface from both a phone browser and a PC browser on the local network: login, gallery, upload and delete.
- [ ] Verify setting, changing and resetting the web username and password from the frame's touchscreen, and that each change logs out existing web sessions.
- [ ] Verify the web server rejects clients outside the frame's local subnet, wrong credentials and requests without a valid session or anti-CSRF token.
- [ ] Verify uploads never overwrite existing files, partial uploads are cleaned up, and the slideshow picks up uploads and deletions.
- [ ] Verify Frameo leaves photos at the card root untouched.
- [ ] Build and test the custom application alongside Frameo.
- [ ] Validate permissions, orientation, power cycling and card removal.
- [ ] Verify the [memory budget](#memory-budget) targets with `dumpsys meminfo`, including a 24-hour soak test, and confirm Frameo keeps running alongside OwnYourFrame.
- [ ] Document how to open OwnYourFrame from the touchscreen and how to uninstall it.
- [ ] Verify USB ADB access and the local Settings path both still work in the final configuration, including after a reboot.

**Definition of done:** Frameo remains installed and fully functional. OwnYourFrame can be opened from the frame to show a slideshow of photos stored directly at the root of the microSD card, with no phone app or cloud account, and without an Internet connection. From a phone or PC browser on the same local network, an authenticated user can view, upload and delete photos on the card; the web server is unreachable from other networks. The app source is inspectable, and its installation and recovery steps are documented.

## Appendix A — Diagnostic output (2026-12-29)

The USB ADB device serial has been omitted for privacy. This is the owner's actual output; no values have been inferred from same-model community documentation.

### ADB connection

```text
List of devices attached
[serial redacted]       device product:10X1 model:10X1 device:10X1 transport_id:2
```

### Memory (cat /proc/meminfo)

```text
MemTotal:         991252 kB
MemFree:           25548 kB
MemAvailable:     429264 kB
Buffers:            2404 kB
Cached:           403244 kB
SwapCached:          528 kB
Active:           336192 kB
Inactive:         343452 kB
Active(anon):     135576 kB
Inactive(anon):   146428 kB
Active(file):     200616 kB
Inactive(file):   197024 kB
Unevictable:        2500 kB
Mlocked:            2500 kB
SwapTotal:        743432 kB
SwapFree:         730120 kB
Dirty:                52 kB
Writeback:             0 kB
AnonPages:        276496 kB
Mapped:           326920 kB
Shmem:              6144 kB
KReclaimable:      56816 kB
Slab:             139012 kB
SReclaimable:      49040 kB
SUnreclaim:        89972 kB
KernelStack:       13880 kB
PageTables:        18792 kB
NFS_Unstable:          0 kB
Bounce:                0 kB
WritebackTmp:          0 kB
CommitLimit:     1239056 kB
Committed_AS:   13346712 kB
VmallocTotal:   263061440 kB
VmallocUsed:       24148 kB
VmallocChunk:          0 kB
Percpu:             3296 kB
CmaTotal:          16384 kB
CmaAllocated:      1300 kB
CmaReleased:       15084 kB
CmaFree:           15084 kB
```

### Filesystems (df -h)

```text
Filesystem            Size  Used Avail Use% Mounted on
tmpfs                 481M  808K  480M   1% /dev
tmpfs                 481M     0  481M   0% /mnt
/dev/block/rknand0p11  11M  104K   11M   1% /metadata
/dev/block/dm-0       784M  781M     0 100% /
/dev/block/dm-2       105M  104M     0 100% /vendor
/dev/block/dm-4        45M   45M     0 100% /odm
/dev/block/dm-3       131M  130M     0 100% /product
/dev/block/dm-1       114M  114M     0 100% /system_ext
tmpfs                 481M     0  481M   0% /apex
tmpfs                 481M  352K  481M   1% /linkerconfig
/dev/block/rknand0p10 356M  204K  344M   1% /cache
/dev/block/rknand0p12 3.8M   32K  3.7M   1% /fotocube
/dev/block/rknand0p16  25G  626M   24G   3% /data
tmpfs                 484M     0  484M   0% /data_mirror
/dev/fuse              25G  626M   24G   3% /storage/emulated
```

The system partitions are reported near 100% allocated; this does not mean the user-data filesystem is full. The system partitions should not be modified for OwnYourFrame.

### Installed packages (pm list packages)

```text
package:com.android.cts.priv.ctsshim
package:com.android.internal.display.cutout.emulation.corner
package:com.android.internal.display.cutout.emulation.double
package:com.android.providers.telephony
package:com.android.dynsystem
package:com.android.theme.color.amethyst
package:com.android.theme.icon.pebble
package:com.android.providers.media
package:com.android.internal.systemui.navbar.gestural_wide_back
package:com.incar.update
package:com.android.theme.color.sand
package:com.android.wallpapercropper
package:com.android.theme.icon.vessel
package:com.android.theme.color.cinnamon
package:com.android.theme.icon_pack.victor.settings
package:com.android.theme.icon_pack.rounded.systemui
package:com.android.theme.icon.taperedrect
package:com.android.documentsui
package:com.android.externalstorage
package:com.android.htmlviewer
package:com.android.companiondevicemanager
package:com.android.providers.downloads
package:com.android.networkstack.inprocess
package:com.android.theme.icon_pack.rounded.android
package:com.android.theme.icon_pack.victor.systemui
package:com.android.theme.icon_pack.circular.themepicker
package:com.android.soundrecorder
package:com.android.theme.color.tangerine
package:com.android.providers.downloads.ui
package:com.android.simappdialog
package:com.android.theme.color.aquamarine
package:com.android.internal.display.cutout.emulation.hole
package:com.android.internal.display.cutout.emulation.tall
package:com.android.modulemetadata
package:com.android.certinstaller
package:com.android.theme.color.black
package:com.android.theme.color.green
package:com.android.theme.color.ocean
package:com.android.theme.color.space
package:com.android.internal.systemui.navbar.threebutton
package:android
package:com.android.theme.icon_pack.rounded.launcher
package:com.android.theme.icon_pack.kai.settings
package:com.android.egg
package:com.android.mtp
package:com.android.nfc
package:com.android.backupconfirm
package:com.android.statementservice
package:com.android.theme.icon_pack.sam.settings
package:net.frameo.frame
package:com.android.settings.intelligence
package:com.android.internal.systemui.navbar.gestural_extra_wide_back
package:com.android.theme.icon_pack.kai.themepicker
package:com.android.providers.settings
package:com.android.sharedstoragebackup
package:com.android.theme.icon_pack.victor.launcher
package:com.android.theme.icon_pack.filled.settings
package:com.android.theme.icon_pack.kai.systemui
package:com.android.webview
package:com.android.se
package:com.android.inputdevices
package:com.android.bips
package:com.android.theme.icon_pack.circular.settings
package:com.android.musicfx
package:com.android.theme.icon_pack.sam.systemui
package:com.android.cellbroadcastreceiver
package:com.android.theme.icon.teardrop
package:android.ext.shared
package:com.android.cellbroadcastservice
package:com.android.theme.icon_pack.rounded.themepicker
package:com.android.printservice.recommendation
package:com.android.theme.icon_pack.filled.systemui
package:android.ext.services
package:com.android.wifi.resources
package:com.android.localtransport
package:com.android.packageinstaller
package:com.android.theme.icon_pack.sam.android
package:com.android.theme.font.notoserifsource
package:com.android.theme.icon_pack.filled.android
package:com.android.proxyhandler
package:com.android.internal.display.cutout.emulation.waterfall
package:com.android.theme.icon_pack.circular.systemui
package:com.android.theme.icon_pack.kai.android
package:com.android.managedprovisioning
package:com.android.soundpicker
package:com.android.theme.icon_pack.kai.launcher
package:com.android.theme.icon_pack.sam.launcher
package:com.android.theme.icon.squircle
package:com.android.theme.icon_pack.victor.android
package:com.android.storagemanager
package:com.android.theme.color.palette
package:com.android.bookmarkprovider
package:com.android.settings
package:com.android.theme.icon_pack.filled.launcher
package:com.android.networkstack.tethering.inprocess
package:com.android.networkstack.permissionconfig
package:com.android.cts.ctsshim
package:com.android.theme.color.carbon
package:com.android.theme.icon_pack.circular.launcher
package:com.android.shell
package:com.android.theme.icon_pack.filled.themepicker
package:com.android.wallpaperbackup
package:com.android.providers.blockednumber
package:com.android.providers.userdictionary
package:com.android.providers.media.module
package:com.android.hotspot2.osulogin
package:com.android.internal.systemui.navbar.gestural
package:com.android.location.fused
package:com.android.theme.icon_pack.victor.themepicker
package:com.android.theme.color.orchid
package:com.android.systemui
package:com.android.theme.color.purple
package:com.android.bluetoothmidiservice
package:com.android.permissioncontroller
package:com.android.traceur
package:com.DeviceTest
package:com.android.theme.icon_pack.sam.themepicker
package:com.android.bluetooth
package:com.android.wallpaperpicker
package:com.android.providers.contacts
package:com.android.captiveportallogin
package:com.android.theme.icon.roundedrect
package:android.rk.RockVideoPlayer
package:com.android.internal.systemui.navbar.gestural_narrow_back
package:com.android.theme.icon_pack.rounded.settings
package:com.google.android.inputmethod.latin
package:android.auto_generated_rro_vendor__
package:com.android.theme.icon_pack.circular.android
```
