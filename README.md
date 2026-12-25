# Nijatva Photos

A local-first Android gallery — your photos stay on your device unless you explicitly share or back them up.

**This is the gallery of the suite.** Nijatva Gallery (`com.nijatva.gallery`) is deprecated and
superseded by this app; everything gallery used to do — folders as albums, one grid for photos
and videos, EXIF stripped on share — lives here, along with day headers, on-device AI, a vault,
a 30-day trash, an in-app editor, text selection on photos and search by the text inside them.

- **App name / launcher label:** Photos
- **Product name:** Nijatva Photos
- **Package:** `com.nijatva.photos`
- **minSdk 26 · targetSdk / compileSdk 34**

## Download

Every push builds a debug APK; every `v*` tag attaches it to a release.

- **Releases:** https://github.com/nijatva/nijatva-photos/releases/latest
- **APK name:** `NijatvaPhotos-<version>.apk` (for example `NijatvaPhotos-1.2.0.apk`)
- **Package:** `com.nijatva.photos` — installs separately from any earlier `com.vasudev.photos` build
- **Built by CI:** `.github/workflows/build.yml`, so the APK matches the commit it came from
- **ABI:** universal (arm64-v8a, armeabi-v7a, x86, x86_64)
- **Signing:** debug key — uninstall an earlier build before installing this one

## Features

- **Gallery** — Photos / Albums toggle, pinned sections (Camera, Videos, Screenshots, Favourites, Trash, Private), custom section order, sort toggle.
- **Albums** — user albums, bucket albums, featured, media types, pinning.
- **Search** — file names, places, times, media-type filters (GIF, screenshots, videos, documents).
- **On-device AI (ML Kit)** — image labelling, face detection, text recognition (OCR). Nothing leaves the phone.
- **Lens** — visual search and OCR via the bundled MyLensKit, with a floating one-tap Lens button in the viewer and Copy / Translate / Search actions on recognised text.
- **Viewer** — Material 3 viewer with a categorized action sheet (Cloud / Organize / Security / Conversion), video playback, details panel.
- **Photo editor** — the Photalius web editor (fabric.js) merged in-app and hosted in a WebView, so editing needs no separate install. Photos open straight into the canvas and exports are saved to `Pictures/Nijatva Photos`.
- **Private vault** — PIN/biometric-protected private album hidden from the main view.
- **Trash** — 30-day recycle bin with a per-item countdown badge.
- **Sharing** — optional EXIF/metadata stripping before share; PDF conversion.
- **Backup** — Google Photos hand-off (opens Google Photos so you can turn on its own Backup & sync); no account access by this app.
- **Brand** — GBWB palette (Green, Blue, White, Black); Material You dynamic colour is intentionally disabled so the app looks the same on every device.
- **Icon** — dark slate adaptive icon with a monochrome layer for Android 13+ themed icons.

## Stack

Kotlin · Jetpack Compose · Material 3 · Navigation Compose · Room · Coil (+ coil-video) · ML Kit (image labelling, face detection, text recognition) · androidx.webkit `WebViewAssetLoader` for the embedded editor.

## Build

Requires JDK 17 and the Android SDK (platform 34).

```sh
# point Gradle at your SDK
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

./gradlew assembleDebug
# -> app/build/outputs/apk/debug/app-debug.apk
```

The debug APK built this way contains native libraries for every ABI, which makes it large.
For a phone-only build, strip the emulator ABIs before signing:

```sh
zip -d app-debug.apk "lib/x86/*" "lib/x86_64/*" "lib/armeabi-v7a/*"
zipalign -p -f 4 app-debug.apk aligned.apk
apksigner sign --ks nijatva.keystore --ks-key-alias nijatva --out NijatvaPhotos.apk aligned.apk
```

## Signing

Signing material is **not** in this repository. To produce builds that keep a stable signature (so updates install over an existing install), place your keystore in the project root and a gitignored `keystore.properties` next to it:

```properties
storeFile=nijatva.keystore
storePassword=...
keyAlias=nijatva
keyPassword=...
```

Without both files the build falls back to the standard Android debug key.

## Network

Photos declares `INTERNET`, and this is what it is for: the Google Lens hand-off (the image goes to
the Lens app, the Google app or lens.google.com, whichever the user picks) and the optional
"Back up to Google Photos" row. Nothing else in the app touches the network — no telemetry, no
account, no background sync, and no image is uploaded unless you start one of those actions.

The suite's index policy records this as `network: on-demand` rather than `none`, so the
declaration and the manifest agree.

### Play Services classes

ML Kit (image labelling, face detection, text recognition, barcode scanning) is bundled, but its
libraries carry Play Services and Firebase support classes (the Task API and firebase-components).
The app never calls Play Services itself and works on a device where it is not installed. The suite
policy therefore lists this app as `gms: allowed` in `nijatva-suite/tools/index-policy.json`, and
the QA run passes `--gms allowed`; ads, analytics and crash SDKs stay banned.

## Notes

- The editor assets under `app/src/main/assets/photalius/` come from the Photalius project (MIT, by Hossein Pira) and are bundled so the editor works fully offline.

## Licence

Nijatva is free software: you can redistribute it and/or modify it under the terms of the
GNU General Public License as published by the Free Software Foundation, either version 3 of
the License, or (at your option) any later version.

It is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even
the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
[LICENSE](LICENSE) file for the full text.
