# Amazfit Bip 6 apps (Android phone)

- **Bip Nav**: shows the Google Maps arrow, distance, street, arrival time and, when readable, the speed limit. **Stop** (two taps) ends the route. It vibrates at most twice per turn: when the turn is announced and at 60 m or less.
- **Bip Shutter**: shutter, photo/video switch, front/rear flip, 3 or 10 second timer, and "Open" to start the camera.
- **Bip 6 Companion**: the phone app that both need.

## Install

1. Build `Bip6Companion.apk` (see Build; it is not stored in this repository). Copy it to the phone, open it and install it. It updates the previous version in place.
2. Open Bip 6 Companion and turn on **Notification access** (navigation) and **Accessibility** (camera).
   If Android blocks them: *App info* > ⋮ > *Allow restricted settings*, then try again.
3. In *App info* > *Battery*, allow background activity for both Bip 6 Companion and Zepp.
4. In Zepp: *Profile* > *Settings* > *About*, tap the Zepp icon 7 times to turn on developer mode.
5. In Bip 6 Companion press **Install Bip Nav** and **Install Bip Shutter**. If Zepp does not open, use *Scan* in Zepp's
   developer mode and pick `QR-nav.png`, then `QR-camera.png`, from the gallery (or scan them from another screen).
   Keep Bip 6 Companion open: it provides the files.

The watch apps are *preview* builds, the only kind developer mode accepts. They are marked with a 2-day limit from the build
time, so install them soon after building. If Zepp calls them expired, build again.

## Use

- **Navigation**: start the route in Google Maps, then open Bip Nav. The watch screen stays on while the app is open.
- **Camera**: unlock the phone, open the camera (or tap "Open") and tap the circle. White is photo, red is video; in video, tap once to start and once to stop.
- **Open Maps**: shown when Google Maps is not on the phone's screen. With **Voice on**, it also starts Maps' voice search. The phone must be unlocked.
- **Speed limit**: read from the Google Maps screen, so it appears only while Maps is open on the phone and shows a limit. Always follow the road signs.
- **Camera mode**: with the camera open, press Video and then Photo on the watch once. The companion learns how each mode looks and recognises it afterwards. The current mode is green.
- Section 3 of Bip 6 Companion chooses which camera "Open" starts.
- If a tap lands in the wrong place, adjust section 4 of Bip 6 Companion.
- If something is wrong, press **Copy diagnostics** right after trying it. It contains the Maps notification texts, speed information and icon names from the Maps screen, and the names of the camera buttons.

## Privacy

Data stays on the phone and watch. The companion reads the Google Maps notification, the camera's buttons, and, on the Maps screen, the speed limit and the microphone button. It answers only on
`127.0.0.1`, the phone itself. Another app installed on the phone could in theory query it.

## Build

```sh
cd watch && npm install && npm run build && npm test   # Node 22.21 or later
cd ../android && ANDROID_JAR=/path/to/android.jar KEYSTORE_PASS=... ./build.sh
```

`android/bip6.keystore` is the signing key, needed to install updates over the current version. It is not stored in this
repository: keep your own copy and put it back before building. Without it, the script creates a new key, and the app must be
uninstalled from the phone before installing the new build.
