# Daily gallery cleanup: design

Status: approved by the owner on 2026-12-19.

## Why

Every day the owner's phone collects photos, screenshots and screen recordings that were useful for a moment and never again. They get in the way when looking for something in the gallery later, and they take up storage. Cleaning months of it at once never happens; a short daily pass, prompted by the phone, can.

## Goals

- At a time the owner sets, a notification says how many new files appeared.
- Tapping it opens a grid of those files. The owner marks what to delete; the rest stays.
- Marked files go to the trash, so a wrong tap can be undone.
- Public GitHub repo. Every merged PR publishes a release with an APK that installs over the previous version.

## Non-goals

Google Play, other users, iOS, cloud backup, duplicate or blur detection, albums, automatic deletion, an in-app updater, files that are not photos or videos.

## Anti-goals

- Deleting anything the owner did not mark.
- A missed day leaving clutter that is never offered again.
- Being so slow or chatty that the owner turns the notification off.

## Constraints

- Personal use on one Android phone, probably a Xiaomi (the owner's earlier app documents installing on one). The Android version is not confirmed. minSdk 30, because the system trash starts at Android 11.
- Android does not let an app change other apps' media silently. `MediaStore.createTrashRequest` shows one system dialog per batch. The special "media management" access (Android 12+) removes that dialog.
- Alarms are cleared on reboot and must be set again.
- Xiaomi's battery saver may delay or drop alarms unless autostart is on and the battery limit is off for the app.

## Approaches

| Approach | Trade-off |
|---|---|
| **Exact alarm, then query the gallery (picked)** | On time, nothing running in between. Must be re-set after a reboot. |
| WorkManager periodic job | Slightly less code, but Android picks the moment, so the reminder can be hours late. |
| Always-on service watching the gallery | Live count, but a permanent notification, battery use, and Xiaomi is likely to kill it. |

The owner left the technical choice to us. We picked the exact alarm because a time the owner sets has to mean that time.

## Decided by the owner

- Marked files go to the trash, not permanent deletion.
- Review happens in a grid, not one card at a time.
- The cleanup time is configurable.
- Releases work as in LearnAlphabetGame.

## Proposed by us, not objected to

- All photos and videos that appear in the gallery count: camera, screenshots, screen recordings, messenger images, downloads.
- Skipped days carry over: the grid shows everything since the last finished review.
- Files the owner kept are not offered again.
- Nothing new means no notification.

## Behaviour

### What counts as new

The app stores `reviewedUpTo`, a point in time. New files are, in short, photos and videos MediaStore added after it, excluding trashed and still-being-written ones.

- On first launch `reviewedUpTo` is the start of today, so the first review covers today only.
- Finishing a review moves it to the newest added-time among the files that were **shown**. A file that arrives while the grid is open is therefore offered next time.
- A long download or recording may become visible only after a review that finished later than its added-time. So the app looks one day further back than `reviewedUpTo` (never before the first launch's start of day) and leaves out files it remembers were already shown in a finished review. It needs to remember only files from that one-day window.
- If the phone's clock ran ahead during a review, progress counts as no later than the corrected time, so new files are still offered.
- Leaving the grid, or declining the system dialog, changes nothing.

### Review screen (also the app's home screen)

```
 Нове · 23 файли   [Позначити все]  🗑 ⚙
 ── Сьогодні ──────────────
 ┌──────┐ ┌──────┐ ┌──────┐
 │  🗑  │ │      │ │ ▶0:42│
 └──────┘ └──────┘ └──────┘
 ── Вчора ─────────────────
 ┌──────┐ ┌──────┐ ┌──────┐
 │      │ │  🗑  │ │      │
 └──────┘ └──────┘ └──────┘
 [ У кошик 2 · 48 МБ, решту лишити ]
```

- Newest first, grouped by day. Nothing is marked at the start.
- Tap marks or unmarks. Long press opens the file full screen; videos play there.
- «Позначити все» becomes «Зняти все» once everything is marked.
- The button reads «Лишити все» when nothing is marked, and finishes the review.
- If Android confirms but a marked file did not move, or the gallery cannot be read, the app says so and the review stays open.
- After the system confirms, the screen shows «Чисто! У кошику 2 файли, 48 МБ».
- With nothing new, the same empty state without the count.
- Marks survive rotation and opening a file. They need not survive the app being closed.
- More than 2000 marked files are sent in several requests, because Android caps a request at 2000. `reviewedUpTo` moves only after all of them succeed.

### Trash screen

Xiaomi's gallery may not show files in Android's own trash, so the app has its own list of trashed photos and videos. Tap to select, then «Відновити». Android empties the trash itself after a period it sets (30 days in standard Android; the docs do not promise a number).

Android's docs do not say whether an app may list trashed files that other apps created. Checked on the emulator (Android 15) on 2026-12-19: it may, with ordinary access to photos and videos. Media management access also removed the confirmation dialog there.

### Notification

- At the set time (default 21:00, every day) the app counts new files. If there are any: «Почистимо галерею? Сьогодні нових: 23». If some are from earlier days: «Нових файлів: 41». Tapping opens the review screen.
- The alarm is set again after each firing, a reboot, an app update, a clock or time zone change, and a change of the setting.
- `USE_EXACT_ALARM` on Android 13+, `SCHEDULE_EXACT_ALARM` on 12. Google Play restricts the first one; that does not matter here.

### Settings

- Reminder time.
- «Без підтвердження системи»: opens the Android page for media management access, shows whether it is on. Android 12+ only.
- «Щоб нагадування приходили вчасно»: opens battery settings for the app and explains Xiaomi autostart.

### Permissions

First launch asks for photos and videos, then notifications. Full media access is required: with Android 14's "selected photos" access the app would silently miss files, so it explains this and links to settings. Without notifications the app still works when opened by hand, and settings show a warning.

## Repo and releases

- Public repo `amediantsev/daily-gallery-cleanup`, created with `gh`.
- Same scheme as LearnAlphabetGame's `.github/workflows/apk.yml` and `tools/next-version.sh`: a PR gets tests, a build and a `pr-N` pre-release with a link in a comment; a merge into `main` gets release `v0.N.0` with `gallery-cleanup-0.N.0.apk`.
- A signing key made for this repo and committed to it, so every build installs over the last. Trade-off: in a public repo anyone can sign an APK that Android accepts as an update of this one. So install APKs only from this repo's releases page.
- The setup and the app arrive as a PR, and the owner merges it. That merge makes `v0.1.0`.

## Testing

- Unit tests: which files count as new (including late-appearing files and several added in the same second), when `reviewedUpTo` moves, next alarm time (including clock changes), size and count texts with Ukrainian plurals, splitting into batches of 2000.
- On the emulator: seed photos, a screenshot and a video, then go through notification, grid, trash, restore, and a declined dialog.
- On the owner's phone: that the reminder arrives on time with Xiaomi's battery saver. Only the owner can check this.

## Left to the builder

Kotlin and Compose as in LearnAlphabetGame. Library versions, image loading, video playback, storage for settings, package layout, icon, colours (follow the phone's light or dark theme), exact wording of secondary texts. The app's UI is in Ukrainian; its name on the phone is «Чистка дня».
