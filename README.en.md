# 隐曜 · HiddenPlayer

<p align="center">
  <img src="assets/icon.png" alt="隐曜" width="112">
</p>

<p align="center">
  <a href="https://github.com/Smarterrrrrrr/HiddenPlayer/releases"><img src="https://img.shields.io/github/v/release/Smarterrrrrrr/HiddenPlayer" alt="Release"></a>
  <a href="app/build.gradle.kts"><img src="https://img.shields.io/badge/Android-11%2B-3DDC84?logo=android&amp;logoColor=white" alt="Android 11+"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-blue" alt="GPL-3.0"></a>
</p>

[简体中文](README.md)

An open-source, free, **fully offline** media browser and player for hidden folders on Android.

The name comes from Fan Zhongyan's *Memorial to Yueyang Tower* — "sun, stars, and moon hide their light; mountains and peaks conceal their form." It keeps the brightest things hidden, visible only to those who know where to look.

The app reads only the dot-prefixed hidden folder you pick (including subfolders) and gathers its **images, Live Photos, and videos** into one grid, browsed and played as a vertical feed. It requests no network permission: no accounts, no network access, no uploads.

<p align="center">
  <a href="https://github.com/Smarterrrrrrr/HiddenPlayer/releases/latest"><img src="https://img.shields.io/badge/Download-v0.3.5-2F81F7?style=for-the-badge&amp;logo=github&amp;logoColor=white" alt="Download"></a>
</p>

## Features

### Browsing & filtering

- **Direct hidden-folder access** — scans dot-prefixed folders and their subfolders via "All files access"; directories that MediaStore never indexes work just as well.
- **Mixed grid** — images, Live Photos, and videos grouped by date or shown flat, each with a type badge, watched/favorite state, and file size.
- **Two-row filters** — status (All / Unwatched / Watched / Favorites) × type (All types / Images / Live / Videos) stack freely, with live counts on every chip.
- **Sorting & shuffle** — by date (newest/oldest first), size, or name; or turn on Shuffle for random browsing with a one-tap reshuffle.
- **Search** — real-time filtering by file name.
- **Side fast scroller** — drag along the right edge to jump anywhere; a bubble shows the date group or "index / total", and the bar hides itself when the list fits on one screen.
- **Back to top** — returning to the gallery or switching back to "All" scrolls to the top automatically.
- **Multi-select** — long-press to batch favorite/unfavorite, move to trash, or move into/out of the favorites folder.
- **Favorites folder** — point it at a real hidden directory and everything inside counts as favorite; with "move on favorite" enabled, favoriting moves the file there.

### Playback

- **Vertical feed** — swipe up and down through images, Live Photos, and videos; neighbors preload ahead of time.
- **No playback position memory** — every video starts from the beginning, and browsing position is never remembered. Images, Live Photos, and videos are marked watched as soon as you land on the page, with no minimum playback time.
- **Image zoom** — double-tap or pinch up to 5×, with paging locked while zoomed.
- **Orientation toggle** — switch between portrait and landscape from the bottom bar.
- **Auto-play** — enabled from the gallery top bar. Images advance after a configurable 1–60 s dwell time (3 s default, slider or direct number input); videos and Live Photos advance when they finish. Paused, zoomed, or mid-swipe playback never triggers it, and the last item stops the feed.
- **Tap the center for an unobstructed view** — tap the middle of the screen to hide the top bar, bottom panel, side favorite button, and loading hints, leaving only the media; tap the center again to bring them back. Taps elsewhere still toggle play/pause.
- **Long-press the edge for 2× fast-forward** — while a video is playing, hold the left or right edge of the screen to play at 2× speed and release to return to 1× (if it was paused, it pauses again on release). Can be toggled off in Settings.
- **Horizontal swipe to seek** — on videos, swipe right to fast-forward and left to rewind, with a live preview bubble and a single seek on release. Optional in Settings, with adjustable sensitivity from 1 to 20 levels (slider or typed number) controlling the jump per 100 dp.
- **Delete & side favorite** — a fixed-position Delete button (moves to trash) sits to the left of the bottom Favorite button and can be toggled off; a compact side favorite button defaults to the right edge at ~62% screen height and can be switched off, moved to the left, or repositioned vertically. Favoriting no longer shows a "moved to favorites" toast.
- **Live Photo play modes** — play once, loop, or show the cover until tapped.
- **Bottom bar** — mark watched/unwatched, favorite, delete, portrait/landscape, move to favorites folder.
- **Caption colors** — separate colors for the file name and its extension.

### Privacy & security

- **App lock** — 4+ dot pattern (salted SHA-256), with optional fingerprint unlock; screenshots and the recents preview are blocked while locked.
- **In-app trash** — deleted files go to trash first, where you can restore or purge them.
- **Backup & restore** — export/read `.hiddenplayer_backup_*.json` inside the hidden folder: favorites, watch records, colors, and settings (never the lock pattern).

### Looks

- 19 accent colors that recolor backgrounds, cards, buttons, and icons.
- Adaptive launcher icon "Crescent · Corona", plus a monochrome icon for Android 13+ themed icons.

### Performance

- Two-level (memory + disk) thumbnail cache with deferred generation while scrolling.
- Watch records live in an append-only log (`watch_records.txt`) written by a single writer thread; cold-start loading and legacy migration run on IO threads.
- Two-tier player buffering (40 MB active / 12 MB preload) with staggered shrinking of pages left behind.
- Release builds enable R8 minification and resource shrinking — the APK is about 4.3 MB.

## Download

Get the latest APK from [Releases](https://github.com/Smarterrrrrrr/HiddenPlayer/releases/latest) (currently v0.3.5).

- Requires Android 11 or newer (minSdk 30).
- Release builds share the same signing key as earlier versions, so they install over the top; if your installed build uses a different key, uninstall it first.

## Usage

1. Install and open 隐曜, then grant "All files access" when asked (required to read dot-prefixed hidden folders).
2. Pick a hidden folder as the media directory.
3. Browse, filter, and search the grid; tap any item to open the feed and swipe up/down continuously.
4. The play button in the gallery top bar toggles auto-play; image dwell time, Live Photo mode, theme color, and app lock live in Settings.

## Permissions & privacy

| Permission | Purpose |
|---|---|
| `MANAGE_EXTERNAL_STORAGE` (All files access) | Read media inside dot-prefixed hidden folders and subfolders. MediaStore does not index such directories, so the app must read the file system directly. |

- The app does **not** request `INTERNET`; it has no networking capability at all.
- Lock pattern, watch records, favorites, and settings stay on your device.
- Backup files are written inside the hidden folder you choose and are never uploaded.

## Build

Requires JDK 17 and Android SDK 36:

```sh
./gradlew :app:assembleDebug
# or Release (R8 minification + resource shrinking, ~4.3 MB)
./gradlew :app:assembleRelease
```

On Windows use `gradlew.bat`. APKs are written to `app/build/outputs/apk/`.

Release builds currently reuse the debug signing config (see `app/build.gradle.kts`) so they install over older builds; replace it with your own release key before distributing publicly.

Stack: Kotlin 2.1, Jetpack Compose (Material 3), Media3 ExoPlayer 1.6, Coil 2.7, AGP 8.10 / Gradle 8.11, minSdk 30 / targetSdk 36.

## Layout

```
app/src/main/java/com/log/hiddenplayer/
├── data/   scanning, caching, storage, watch records, Live Photo parsing
├── ui/     Compose screens: gallery, feed, settings, lock, trash
└── util/   thumbnail cache, sizing and formatting helpers
```

## License

[GPL-3.0](LICENSE). For learning and lawful personal use only; please respect copyright and privacy.
