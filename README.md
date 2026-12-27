# Bip Nav and Bip Shutter for the Amazfit Bip 6

Free apps that show Google Maps directions on the watch and control the camera of an **Android** phone.

| Bip Nav | Bip Shutter |
|---|---|
| ![Bip Nav](docs/bip-nav.png) | ![Bip Shutter](docs/bip-shutter.png) |

*Simulated screens.*

- **Bip Nav**: arrow, distance, street, arrival time and speed limit from Google Maps. Vibrates at most twice per turn. Can
  open Maps, start its voice search and stop the route.
- **Bip Shutter**: shutter, photo/video, front/rear flip, 3 or 10 second timer, and opening the camera.
- **Bip 6 Companion**: the phone app that both need. Zepp OS does not let watch apps read other apps' notifications or act
  as a Bluetooth remote, so they cannot work without it.

> [!WARNING]
> Speed limits and directions can be missing, late or wrong. Always follow the road signs, and do not use the watch while driving.

## Status

Tried on one setup: a Bip 6 with a OnePlus Nord 5. Camera and Maps buttons are recognised in English and Italian; other
phones and languages may need the adjustments in the phone app. Reports are welcome.

## Install

1. Get `Bip6Companion.apk` from [Releases](../../releases), or [build it](#build), and install it on the phone.
2. Open it, read the notice, and turn on **Notification access** (navigation) and **Accessibility** (camera, speed limit,
   opening Maps). If Android blocks them: *App info* > ⋮ > *Allow restricted settings*, then try again.
3. In *App info* > *Battery*, allow background activity for both Bip 6 Companion and Zepp.
4. In Zepp: *Profile* > *Settings* > *About*, tap the Zepp icon 7 times to turn on developer mode.
5. In Bip 6 Companion press **Install Bip Nav** and **Install Bip Shutter**. If Zepp does not open, use *Scan* in Zepp's
   developer mode and pick `QR-nav.png`, then `QR-camera.png`, from the gallery (or scan them from another screen).
   Keep Bip 6 Companion open: it provides the files.

> [!IMPORTANT]
> The watch apps are *preview* builds, the only kind Zepp's developer mode accepts. They carry a 2-day limit from the moment
> they are built. If Zepp calls them expired, you need a newer build.

## Use

- **Navigation**: open Bip Nav and start a route in Google Maps. The watch screen stays on while the app is open.
- **Open Maps** appears when Google Maps is not on the phone's screen. With **Voice on**, it also starts voice search.
- **Speed limit** is read from the Google Maps screen, so it appears only while Maps is open and shows a limit.
- **Camera**: open the camera and tap the circle. White is photo, red is video; in video, tap once to start and once to stop.
- **Camera mode**: with the camera open, press Video and then Photo on the watch once. The phone app learns how each mode
  looks and recognises it afterwards. The current mode is green.
- The phone must be unlocked for everything except the directions.
- In Bip 6 Companion, section 3 chooses the camera app and section 4 corrects taps that land in the wrong place.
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

Run `android/new-key.sh` once on your own computer and add the two secrets it describes to GitHub. Then:

```sh
git tag v1.5.0 && git push origin v1.5.0
```

GitHub builds and signs the APK and prepares a **draft** release to review and publish. Raise the version in
`android/AndroidManifest.xml` and both `watch/*/app.json` first.

To publish in the Zepp store, follow [Zepp's guide](https://docs.zepp.com/docs/distribute/) to register both apps, then replace the
`appId` values in `watch/*/app.json`: the current ones are placeholders.

## License

Copyright (C) 2026 rampower02. [GNU General Public License v3.0](LICENSE) or later: you may use, change and share these apps,
and versions you distribute must stay under the same license with their source code. There is no warranty.
Included software is listed in [THIRD_PARTY.md](THIRD_PARTY.md).

This is an independent project, not affiliated with or endorsed by Google, Amazfit, Zepp Health or OnePlus. Their names
are trademarks of their owners.
