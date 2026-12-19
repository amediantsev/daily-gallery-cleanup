# Daily Gallery Cleanup Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** An Android app that reminds the owner each day to trash the new photos and videos they do not need, released as an APK on every merge.

**Architecture:** Pure Kotlin logic (`core`) decides what is new, when to remind and how texts read. A thin `media` layer talks to MediaStore. One ViewModel drives Compose screens; an exact alarm wakes a receiver that counts new files and notifies.

**Tech Stack:** Kotlin 2.0.20, AGP 8.5.2, Gradle 8.9, Compose BOM 2024.09.02, JDK 17. Thumbnails, full-screen images and video use the Android framework (`loadThumbnail`, `ImageDecoder`, `VideoView`); no image or video library.

**Spec:** `docs/superpowers/specs/2026-12-19-daily-gallery-cleanup-design.md`

## Global Constraints

- Package and applicationId `app.gallerycleanup`; minSdk 30, compileSdk and targetSdk 34.
- App name «Чистка дня». All UI text in Ukrainian.
- Nothing is deleted that the owner did not mark; deletion always means trash.
- Default reminder time 21:00.
- At most 2000 files per system request.
- APK name `gallery-cleanup-0.N.0.apk`; releases `v0.N.0`; signing key committed to the repo.
- Colours follow the phone's light or dark theme.

## Review Focus

1. Phone clock was wrong, so a file's added-time is in the future: later files must still be offered (Task 2).
2. A file in the grid was deleted elsewhere before the owner presses the button: the rest are still trashed, no crash (Task 3).
3. A damaged file, or a video without a known length: the tile still shows and can be marked (Task 2 for the length, Task 4 for the tile).
4. Media access is taken away or limited to selected photos after setup: explain, never claim the gallery is clean, and send no misleading reminder (Tasks 4 and 5).
5. Batch two of a large cleanup is declined: nothing counts as reviewed, and already trashed files leave the grid (Task 3).

---

### Task 1: Project that builds, with the release workflow

**Files:**
- Copy from `../LearnAlphabetGame`: `gradlew`, `gradlew.bat`, `gradle/`, `gradle.properties`, `build.gradle.kts`, `tools/next-version.sh`
- Create: `settings.gradle.kts`, `app/build.gradle.kts`, `app/signing.keystore`, `app/src/main/AndroidManifest.xml`, `app/src/main/res/` (strings, theme, launcher icon), `app/src/main/java/app/gallerycleanup/MainActivity.kt`, `.github/workflows/apk.yml`

**Interfaces:**
- Produces: Gradle properties `cleanupVersionName`, `cleanupVersionCode`; `./gradlew testDebugUnitTest assembleRelease`.

- [ ] **Step 1:** Create the project. Same build file as LearnAlphabetGame except the constraints above, the property names, `material-icons-core`, and a signing config for both build types using `signing.keystore` (new RSA key, alias `cleanup`, password `cleanup`, valid 10000 days). `MainActivity` shows the app name.
- [ ] **Step 2:** Adapt `apk.yml`: `abetka` becomes `gallery-cleanup` in file names and «Чистка дня» in titles, with the new property names. Add a step after the build that fails unless `apksigner verify --print-certs` matches the certificate in `app/signing.keystore`.
- [ ] **Step 3:** Run `./gradlew assembleRelease -PcleanupVersionName=0.1.0 -PcleanupVersionCode=1`. Expected: `BUILD SUCCESSFUL`; `aapt2 dump badging` shows `versionCode='1' versionName='0.1.0'`, `minSdkVersion:'30'`.
- [ ] **Step 4:** In a throwaway clone run `tools/next-version.sh`, then again after tagging `v0.1.0` and adding a commit. Expected: `0.1.0 1`, then `0.2.0 2`.
- [ ] **Step 5:** Commit.

### Task 2: Core logic

**Files:**
- Create in `app/src/main/java/app/gallerycleanup/core/`: `MediaItem.kt`, `ReviewProgress.kt`, `ReminderClock.kt`, `Texts.kt`
- Test: same names with `Test` in `app/src/test/java/app/gallerycleanup/core/`

**Interfaces:**
- Produces:
  - `data class MediaItem(val uri: String, val addedSec: Long, val sizeBytes: Long, val isVideo: Boolean, val durationMs: Long?)`
  - `data class ReviewProgress(val firstStartSec: Long, val reviewedUpToSec: Long, val recentlyReviewed: Map<String, Long>)` (uri to addedSec) with `val queryFromSec: Long`, `fun pending(items: List<MediaItem>): List<MediaItem>` (newest first), `fun finish(shown: List<MediaItem>, nowSec: Long): ReviewProgress`, and `companion fun start(now: ZonedDateTime): ReviewProgress`
  - `fun nextReminder(now: ZonedDateTime, time: LocalTime): ZonedDateTime`
  - `object Texts`: `files(n: Int)`, `size(bytes: Long)`, `duration(ms: Long?)`, `dayHeader(day: LocalDate, today: LocalDate)`, `finishButton(marked: Int, total: Int, bytes: Long)`, `reminder(items: List<MediaItem>, now: ZonedDateTime)`, `done(count: Int, bytes: Long)`, all returning `String`

- [ ] **Step 1: Write failing `ReviewProgressTest`.** With `start` at 2026-12-19 14:00 Kyiv, `S` = that day's midnight, `NOW = S + 50_000`:
  - `firstReviewOffersTodayOnly`: added `S - 1` is not pending; `S` and `S + 5` are, newest first.
  - `finishedFilesAreNotOfferedAgain`: after `finish([a, b])`, `pending([a, b])` is empty.
  - `fileArrivingDuringReviewIsOfferedNext`: `c` added after `a`, `finish([a])`, then `pending([a, c]) == [c]`.
  - `twoFilesInTheSameSecond`: `a`, `b` same `addedSec`, `finish([a])`, then `pending([a, b]) == [b]`.
  - `lateFileWithEarlierTimeIsOffered`: `finish([item(S + 1000)])`, then an unseen item at `S + 10` is pending.
  - `lookBackIsOneDayAndNeverBeforeFirstStart`: `queryFromSec == S` after a same-day review; `reviewedUpToSec - 86_400` after a review three days later.
  - `forgetsFilesOutsideTheWindow`: after that later review, `recentlyReviewed` has no entry older than `queryFromSec`.
  - `skippedDaysCarryOver`: no `finish` for three days, all three days' items are pending.
  - `futureTimestampDoesNotHideLaterFiles`: `finish([item(NOW + 1_000_000)], NOW)` gives `reviewedUpToSec == NOW`; an item at `NOW + 60` is pending; the future item is not.
  - `finishingNothingChangesNothing`: `finish([]) == this`.
- [ ] **Step 2: Write failing `ReminderClockTest`** (Europe/Kyiv): 20:00 gives today 21:00; exactly 21:00 gives tomorrow; 22:00 gives tomorrow; 31 December 22:00 gives 1 January; 27 March 2027 22:00 with time 03:30 gives 28 March 04:30 (clock change).
- [ ] **Step 3: Write failing `TextsTest`:**
  - files: 1 «1 файл», 2 «2 файли», 5 «5 файлів», 11 «11 файлів», 21 «21 файл», 23 «23 файли», 112 «112 файлів»
  - size (1000-based): 0 «0 КБ», 1 «1 КБ», 350_000 «350 КБ», 999_999 «1 МБ», 48_000_000 «48 МБ», 1_250_000_000 «1,3 ГБ», 2_000_000_000 «2 ГБ»
  - duration: 42_000 «0:42», 3_725_000 «1:02:05», null and 0 «»
  - dayHeader: «Сьогодні», «Вчора», «16 грудня»
  - finishButton: (0, 5) «Лишити все»; (2, 5, 48 MB) «У кошик 2 · 48 МБ, решту лишити»; (5, 5, 48 MB) «У кошик 5 · 48 МБ»
  - reminder: all today «Сьогодні нових: 23»; some earlier «Нових файлів: 41»
  - done: (2, 48 MB) «У кошику 2 файли, 48 МБ»; (0, 0) «»
- [ ] **Step 4:** Run `./gradlew testDebugUnitTest`. Expected: compilation fails on the missing names.
- [ ] **Step 5:** Implement. `finish` sets `reviewedUpToSec = max(old, min(newest shown, nowSec))`, then keeps remembered and shown entries with `addedSec >= queryFromSec`.
- [ ] **Step 6:** Run again. Expected: PASS. Commit.

### Task 3: Review flow and MediaStore

**Files:**
- Create in `app/src/main/java/app/gallerycleanup/`: `media/MediaSource.kt`, `media/MediaStoreSource.kt`, `media/MediaAccess.kt`, `data/AppPrefs.kt`, `ui/CleanupViewModel.kt`
- Test: `app/src/test/java/app/gallerycleanup/ui/CleanupViewModelTest.kt`

**Interfaces:**
- Consumes: Task 2 types.
- Produces:
  - `interface MediaSource { suspend fun addedSince(sec: Long): List<MediaItem>; suspend fun trashed(): List<MediaItem> }`; `MediaStoreSource(context): MediaSource`
  - `interface ProgressStore { var progress: ReviewProgress }`; `AppPrefs(context): ProgressStore` also with `var reminderTime: LocalTime`
  - `enum class MediaAccess { FULL, PARTIAL, NONE }`, `fun mediaAccess(context): MediaAccess`
  - `class CleanupViewModel(source, store, nowSec: () -> Long)` with `val review: StateFlow<ReviewState>`, `val trash: StateFlow<TrashState>`, `val request: StateFlow<SystemRequest?>`, and `refresh()`, `toggle(uri)`, `toggleAll()`, `finishReview()`, `refreshTrash()`, `toggleTrash(uri)`, `restoreSelected()`, `onRequestResult(ok: Boolean)`
  - `data class ReviewState(val loading: Boolean, val items: List<MediaItem>, val marked: Set<String>, val lastDone: Done?)`, `data class Done(val count: Int, val bytes: Long)`, `data class TrashState(val loading: Boolean, val items: List<MediaItem>, val selected: Set<String>)`, `data class SystemRequest(val id: Int, val uris: List<String>, val toTrash: Boolean)`

- [ ] **Step 1: Check trash visibility first.** On the emulator (API 35), push a photo with `adb`, trash it with a throwaway activity through `createTrashRequest`, then query with `QUERY_ARG_MATCH_TRASHED = MATCH_ONLY` holding only the read media permissions. Expected: the photo is listed. If it is not, `AppPrefs` remembers trashed addresses and `trashed()` resolves those. Record the result in the spec.
- [ ] **Step 2: Write failing `CleanupViewModelTest`** with a fake source and store:
  - `keepAllFinishesWithoutASystemRequest`: no marks, `finishReview()`: `request` is null, the store moved, items empty, `lastDone == Done(0, 0)`.
  - `trashMovesProgressOnlyAfterConfirmation`: one marked, `finishReview()`: request holds exactly that uri and the store is unchanged; after `onRequestResult(true)` the store moved and `lastDone` has its count and size.
  - `declineChangesNothing`: `onRequestResult(false)`: store unchanged, items and marks kept.
  - `fileArrivingWhileDialogIsOpenIsOfferedNext`: source gains an item after `finishReview()`; after confirmation it is the only item.
  - `largeCleanupIsSplit`: 4500 marked gives requests of 2000, 2000, 500; progress moves only after the third.
  - `secondBatchDeclined`: progress unchanged; trashed files are gone from items; the rest remain marked.
  - `markedFileDeletedElsewhere`: the source no longer returns one of two marked files when finishing; the request holds only the other.
  - `refreshKeepsMarksOfRemainingFiles` and `toggleAllMarksThenClears`.
  - `restoreSendsSelectedAndRefreshes`: request has `toTrash == false`; after confirmation the selection is empty and the list reloaded.
- [ ] **Step 3:** Run. Expected: FAIL to compile. Implement the ViewModel, then `MediaStoreSource`: query `MediaStore.Files` on the `external` volume, media types image and video, `DATE_ADDED >= ?`; build each address from the item's own `VOLUME_NAME`, because ids repeat between storage volumes.
- [ ] **Step 4:** Run `./gradlew testDebugUnitTest`. Expected: PASS. Commit.

### Task 4: Screens

**Files:**
- Create in `app/src/main/java/app/gallerycleanup/ui/`: `Theme.kt`, `App.kt` (navigation, system requests, permissions), `MediaGrid.kt` (tiles, thumbnails), `ReviewScreen.kt`, `TrashScreen.kt`, `ViewerScreen.kt`, `SettingsScreen.kt`
- Modify: `MainActivity.kt`, `AndroidManifest.xml`, `strings.xml`

**Interfaces:**
- Consumes: Task 3 `CleanupViewModel`, `mediaAccess`, `AppPrefs`.
- Produces: `SettingsScreen` calls `onReminderTimeChange(LocalTime)`, which Task 5 connects to the scheduler.

- [ ] **Step 1:** Build the review screen per the spec's sketch: 3 columns, day headers, tap marks, long press opens the viewer, «Позначити все» / «Зняти все», the button from `Texts.finishButton`, empty state «Чисто!» with `Texts.done`. A tile whose thumbnail fails shows a placeholder icon and can still be marked. Tiles have content descriptions («Фото», «Відео 0:42») and expose the marked state to screen readers.
- [ ] **Step 2:** Trash screen: same grid, «Відновити N» button, empty state «Кошик порожній».
- [ ] **Step 3:** Viewer: image fitted to the screen, or video with controls; Back returns to the same scroll position. A file that cannot be opened shows «Не вдалося відкрити файл».
- [ ] **Step 4:** Settings: reminder time picker (24 h), «Без підтвердження системи» (Android 12+), «Щоб нагадування приходили вчасно», a warning row when notifications are off, app version.
- [ ] **Step 5:** Access gate: when `mediaAccess` is not `FULL`, show an explanation with «Дати доступ», or «Відкрити налаштування» once Android no longer asks; check again on every resume. After full access, ask for notifications once (Android 13+).
- [ ] **Step 6:** Run `./gradlew testDebugUnitTest assembleDebug`, install, seed 4 images, 1 video and 1 damaged JPEG with `adb`. Expected, from screenshots: access gate, grid with the placeholder tile, marks, system dialog, «Чисто!», trash, restore; declining the dialog keeps the marks; with `appops set app.gallerycleanup MANAGE_MEDIA allow` no dialog appears. Commit.

### Task 5: Daily reminder

**Files:**
- Create in `app/src/main/java/app/gallerycleanup/reminder/`: `ReminderScheduler.kt`, `ReminderReceiver.kt`
- Modify: `AndroidManifest.xml`, `MainActivity.kt`, `ui/App.kt`

**Interfaces:**
- Consumes: `nextReminder`, `Texts.reminder`, `MediaStoreSource`, `AppPrefs`, `mediaAccess`.
- Produces: `object ReminderScheduler { fun schedule(context: Context) }`.

- [ ] **Step 1:** `schedule` sets one `setExactAndAllowWhileIdle` alarm at `nextReminder`, or `setAndAllowWhileIdle` if exact alarms are not allowed. Call it on app start, time change in settings, alarm firing, `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED`.
- [ ] **Step 2:** On firing: schedule the next alarm first, then, with `FULL` access, count pending files; if any, notify «Почистимо галерею?» with `Texts.reminder`. Tapping opens the review screen and dismisses the notification. Without full access, notify «Немає доступу до галереї» instead.
- [ ] **Step 3:** On the emulator, set the time two minutes ahead and send the app to the background. Expected: the notification arrives in that minute, its count matches the grid, tapping opens the grid. `dumpsys alarm` shows one alarm for the app before and after a reboot and after a time zone change. With nothing new, no notification. Commit.

### Task 6: README and publishing

**Files:**
- Create: `README.md`

- [ ] **Step 1:** README in English: what the app does, download link to `releases/latest`, install and Xiaomi steps, the signing key warning from the spec, local build commands.
- [ ] **Step 2:** Whole-branch review by a fresh reviewer; fix what matters.
- [ ] **Step 3:** Create the public repo with `gh repo create`, push `main` (design and plan only), push the branch, open the PR. Expected: the `APK` check passes, pre-release `pr-1` has `gallery-cleanup-pr-1.apk`, and that downloaded APK installs on the emulator over the local build and starts. The owner merges.
