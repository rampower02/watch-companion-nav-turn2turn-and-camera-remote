# Turn2Turn Nav and Camera Control for the Amazfit Bip 6

Two free watch apps: directions on your wrist, and a remote control for your phone's camera.

**Compatible with Google Maps** on **Android** phones. In the rest of this page, "Maps" means that app.

| Turn2Turn Nav | Camera Control |
|---|---|
| ![Turn2Turn Nav](docs/turn2turn-nav.png) | ![Camera Control](docs/camera-control.png) |

*Simulated screens.*

- **Turn2Turn Nav**: arrow, distance, street, arrival time and speed limit from Maps. Vibrates at most twice per turn. Can
  open Maps, start its voice search and stop the route.
- **Camera Control**: shutter, photo/video, front/rear flip, 3 or 10 second timer, and opening the camera. It works with the
  phone's own camera app.

> [!WARNING]
> Speed limits and directions can be missing, late or wrong. Always follow the road signs, and do not use the watch while driving.

## You also need the phone app: Watch Companion

**The watch apps do nothing without it.** You install three things:

| App | Where it runs | What it does |
|---|---|---|
| **Watch Companion** | Android phone | Reads the directions, presses the camera buttons |
| **Turn2Turn Nav** | Watch | Shows the directions |
| **Camera Control** | Watch | Sends your taps to the phone |

Why: watch apps for Zepp OS cannot read another app's notifications or act as a Bluetooth remote. Watch Companion does that on
the phone and passes the result to the watch through the Zepp app, which must be installed and connected too:

```text
Maps / camera  <->  Watch Companion  <->  Zepp app  <-- Bluetooth -->  watch
```

- It is one app for both watch apps. Use either watch app alone if you like.
- After setup you do not need to open it, but keep it installed and allowed to run in the background.
- It needs two sensitive permissions, explained in the app and in [PRIVACY.md](PRIVACY.md).
- There is no iPhone version.

## Status

Tried on one setup: a Bip 6 with a OnePlus Nord 5. Camera and Maps buttons are recognised in English and Italian; other
phones and languages may need the adjustments in Watch Companion. Reports are welcome.

## Install

1. **Phone app.** The easiest way is [Obtainium](https://obtainium.imranr.dev), a free app that installs and updates apps from
   GitHub. Install it, open *Add app*, paste this address, then press *Add* and *Install*:

   ```text
   https://github.com/rampower02/watch-companion-nav-turn2turn-and-camera-remote
   ```

   You can also open `WatchCompanion.apk` from [Releases](../../releases) yourself. If Android then says **"App not
   installed"**, Google Play Protect has probably blocked it: it can refuse apps opened from a browser, a chat or a file
   manager when they ask for the two permissions below. On the phone we tried, that way was blocked and Obtainium worked. From a
   computer, `adb install WatchCompanion.apk` worked too. Or [build it](#build) yourself.
2. Open Watch Companion, read the notice, and turn on **Notification access** (navigation) and **Accessibility** (camera,
   speed limit, opening Maps). If Android blocks them, which is normal for apps installed from a file: try once, then go to
   *App info* > ⋮ (top right) > *Allow restricted settings*, and turn on both again.
3. In *App info* > *Battery*, allow background activity for both Watch Companion and Zepp.
4. **Watch apps.** Installing them from here needs Zepp's developer mode. Turn it on once: in Zepp, open *Profile* > *Settings* >
   *About* and tap the Zepp icon 7 times.
5. Save `QR-turn2turn-nav.png` and `QR-camera-control.png` from [Releases](../../releases) to the phone.
6. Open Watch Companion and keep it open: it provides the files. Then in Zepp go to *Profile* > *Settings* > *Developer mode* >
   **+** (top right) > *Scan*, and choose the first QR picture from the gallery. Repeat with the second. You can also scan them
   from another screen.

On some phones the two **Install** buttons in Watch Companion do step 6 without the QR codes.

> [!IMPORTANT]
> The watch apps are *preview* builds, the only kind Zepp's developer mode accepts. They carry a 2-day limit from the moment
> they are built. If Zepp calls them expired, you need a newer build.

## Use

- **Navigation**: open Turn2Turn Nav and start a route in Maps. The watch screen stays on while the app is open.
- **Open Maps** appears when Maps is not on the phone's screen. With **Voice on**, it also starts voice search.
- **Speed limit** is read from the Maps screen, so it appears only while Maps is open and shows a limit.
- **Camera**: open the camera and tap the circle. White is photo, red is video; in video, tap once to start and once to stop.
- **Camera mode**: with the camera open, press Video and then Photo on the watch once. The phone app learns how each mode
  looks and recognises it afterwards. The current mode is green.
- The phone must be unlocked for everything except the directions.
- In Watch Companion, section 3 chooses the camera app and section 4 corrects taps that land in the wrong place.
- **Copy diagnostics**, right after a problem, copies what the app read. Remove street names before sharing it.

## Privacy

Nothing leaves your phone and watch. See [PRIVACY.md](PRIVACY.md), including a known limitation about other apps installed
on the same phone.

## Build

On Ubuntu 24.04, with Node 22.21 or later and a JDK:

```sh
sudo apt install aapt apksigner dalvik-exchange zipalign android-framework-res
curl -LO https://repo1.maven.org/maven2/org/robolectric/android-all/15-robolectric-14663667-2/android-all-15-robolectric-14663667-2.jar
export ANDROID_JAR="$PWD/android-all-15-robolectric-14663667-2.jar"
(cd watch && npm ci && npm test && npm run build)
KEYSTORE_PASS='your password' android/build.sh
```

The first build creates `android/bip6.keystore`, the signing key. Android accepts updates only if they are signed with the same
key, so back it up and never commit it. To install a build over one signed with another key, uninstall the old one first.

### Releases

Run `bash android/new-key.sh` once on your own computer (on Windows, in Ubuntu/WSL or Git Bash): it creates the key and copies the
two secrets for you to paste on GitHub. To test them, use **Actions > Build > Run workflow**. Then:

```sh
git tag v1.6.6 && git push origin v1.6.6
```

GitHub builds and signs the APK and prepares a **draft** release to review and publish. Raise the version in
`android/AndroidManifest.xml` and both `watch/*/app.json` first.

### Zepp store

`cd watch && npm run store` writes the two store packages (`.zab`) to `watch/dist/`. The `appId` values in `watch/*/app.json` are
registered to this project: to publish a modified version, register your own with
[Zepp's guide](https://docs.zepp.com/docs/distribute/).

## Who made it

Written by **Claude**, Anthropic's AI, from the ideas, decisions and real-device testing of rampower02.

## License

Copyright (C) 2026 rampower02. [GNU General Public License v3.0](LICENSE) or later: you may use, change and share these apps,
and versions you distribute must stay under the same license with their source code. There is no warranty.
Included software is listed in [THIRD_PARTY.md](THIRD_PARTY.md).

This is an independent project, not affiliated with or endorsed by Google, Amazfit, Zepp Health or OnePlus. Their names
are trademarks of their owners.
