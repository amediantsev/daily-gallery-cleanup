# Daily gallery cleanup

An Android app that clears the day's clutter out of the gallery. At a time you choose, it tells you how many new photos, videos, screenshots and screen recordings appeared. Tap the notification, mark what you do not need, and it goes to the trash. Everything else stays and is not offered again.

The app's own UI is in Ukrainian; its name on the phone is «Чистка дня». It is made for personal use and is not on Google Play.

Design: [docs/superpowers/specs/2026-12-19-daily-gallery-cleanup-design.md](docs/superpowers/specs/2026-12-19-daily-gallery-cleanup-design.md)

## Install

You need Android 11 or newer.

1. On the phone, open the [latest release](https://github.com/amediantsev/daily-gallery-cleanup/releases/latest) and download `gallery-cleanup-0.N.0.apk`.
2. Open the file and allow installing apps from that source when Android asks. On Xiaomi, choose "Install anyway" if the security check appears.
3. Start the app and allow access to **all** photos and videos, then notifications.

Install new versions the same way, over the old one. Your settings stay.

Install APKs only from this repo's releases page. The signing key is in the repo (`app/signing.keystore`) so that every build installs over the last one, which also means anyone could sign an APK that Android accepts as an update.

### So that reminders arrive on time (Xiaomi)

In the app, open ⚙ → «Щоб нагадування приходили вчасно». On the page that opens, turn on Autostart and set the battery saver to "No restrictions".

### Without the confirmation dialog

Android asks before each batch goes to the trash. To skip that, open ⚙ → «Без підтвердження системи» and allow media management (Android 12 or newer).

## Good to know

- Skipped days are not lost: the list holds everything new since your last finished review. The first launch shows only that day's files.
- Trashed files can be restored in the app (trash icon). Android deletes them for good after a while, normally 30 days, and only then is the storage freed.
- If nothing new appeared, there is no notification.

## Releases

GitHub Actions (`.github/workflows/apk.yml`) runs the tests and builds the APK:

- every merge into `main` makes a new release: `v0.1.0`, `v0.2.0`, …;
- every PR gets a `pr-<number>` pre-release and a comment with a link to its APK. The pre-release is deleted when the PR closes.

Version numbers come from `tools/next-version.sh`.

## Build it yourself

You need JDK 17 and the Android SDK.

```bash
./gradlew testDebugUnitTest assembleRelease
```

The APK is `app/build/outputs/apk/release/app-release.apk`. A local build has `versionCode` 1, so Android will not install it over a release. Pass a number to change that: `-PcleanupVersionName=0.5.0 -PcleanupVersionCode=5`.
