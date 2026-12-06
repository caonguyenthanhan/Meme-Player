# MEME PLAYER — CANONICAL FEATURE REGISTRY (`v1.11.0`)

`version: 1.11.0` · `status: SINGLE SOURCE OF TRUTH` · `updated: 2026-12-06`

> **Product Identity:** **Meme Player** is a **Personal Video Discovery Engine** — *Explore more. Skip faster. Find what matters.*
> Built around three pillars: **RANDOM** (non-repeating library exploration), **SPEED** (scan up to 16x with pitch & hold controls), and **SEEK** (multi-scale 10s / 1m / 10m navigation with Seek Undo & Random Jump).

**Platform Scope:**
- **Android Native (`mobile_app/`):** Primary production product (`com.lightking.memeplayer`).
- **Flutter Desktop (`meme_player/`):** `EXPERIMENTAL / FROZEN` (source preserved; no active investment or deletion in `v1.11.0`).
- **Web Extension:** Not implemented and not promoted.

---

## A. User-Facing Capabilities (Android Native)

### 1. Random & Discovery Engine

| ID | Feature | Platform | Status | Actual Behavior | How to Use | Evidence | Limitations |
|---|---|---|---|---|---|---|---|
| `RND-01` | **Smart Random (Non-Repeating Cycles)** | Android | `IMPLEMENTED` | Tracks explored URIs per source (`DiscoverySessionManager`) so videos never repeat within a discovery cycle; automatically starts a fresh cycle without repeating the last-played item first. | Home → `Random Play`, or Directory Browser → `Shuffle` / `Phát ngẫu nhiên`. | `DiscoverySessionManager.kt`, `DirectoryBrowserActivity.kt`, `DiscoveryEngineV1110Test.kt` | Session state stored locally in SharedPreferences (`discovery_session`). |
| `RND-02` | **Always-Accessible Random Entry & Fallback** | Android | `IMPLEMENTED` | Persistent `Random Play` button at top of Home (always visible regardless of watch history). Falls back to Smart Random over MediaStore videos if no custom random folder is configured. | Home → `Random Play`. | `HomeFragment.kt`, `fragment_home.xml`, `DirectoryBrowserActivity.kt` | Requires media/storage permission. |
| `RND-03` | **Set Custom Random Subfolder** | Android | `IMPLEMENTED` | Saves the currently navigated local subdirectory (`currentNode.file`) as the default random discovery root. | Directory Browser (local tree) → Overflow Menu → `Đặt làm thư mục ngẫu nhiên`. | `DirectoryBrowserActivity.kt` (`action_set_random_folder`) | Local storage folders only (SAF folders use direct `Shuffle`). |
| `RND-04` | **Random Position & Random Jump** | Android | `IMPLEMENTED` | Jumps to a safe random timestamp (`10%–85%` of duration, avoiding intro/outro and current spot; videos `>= 15s`). Works both automatically on Random start (opt-in Setting) and on demand. | Settings → `Start at random position`; Player More Menu → `Random Jump`, Minimal Mode `Jump`, or key `R`. | `RandomPositionCalculator.kt`, `VideoPlayerActivity.kt`, `DiscoveryEngineV1110Test.kt` | Short clips `< 15s` start at `00:00`. |
| `RND-05` | **Discovery Progress Indicator** | Android | `IMPLEMENTED` | Displays video resolution and active cycle progress (`Discovery X/N`) in player header metadata (`video_meta`). | Automatic during Smart Random sessions. | `VideoPlayerActivity.kt` (`updateVideoMetaLabel`) | Shown only when launched from Smart Random. |

### 2. Speed & Audio Intelligence

| ID | Feature | Platform | Status | Actual Behavior | How to Use | Evidence | Limitations |
|---|---|---|---|---|---|---|---|
| `SPD-01` | **Speed Panel (`0.5x–16x`)** | Android | `IMPLEMENTED` | Balanced `2×5` preset grid (`0.50x..16x`), `±0.25x` fine steps, `1x` reset, log-scale slider, high-contrast Selected state. | Tap `1x` badge on timeline row. | `PlaybackSpeedBottomSheetController.kt`, `sheet_playback_speed.xml` | Hardware decoder limits apply at `8x–16x` on older SoCs. |
| `SPD-02` | **Preserve Voice Pitch** | Android | `IMPLEMENTED` | Switches between `pitch = 1.0f` (natural tone) and `pitch = speed`; synced across Speed Panel, Settings, video switches, Hold speed, and `PlaybackService`. | Toggle `Preserve voice pitch` in Speed Panel or Settings. | `PlaybackModePreferences.kt`, `PlaybackService.kt` | None. |
| `SPD-03` | **Hold to Slow & Hold to Boost** | Android | `IMPLEMENTED` | Press-and-hold center 40% of video surface (`>= 250ms`): if playing `> 1x`, drops temporarily to `1x` (**Hold to Slow**); if `<= 1x`, boosts to `2.5x` (**Hold to Boost**). Releases back to exact previous speed; cancels safely on drag/pinch/pause/lock. | Touch-hold center of video, hold `L` key (`2.5x`), or hold `2.5x` in Precision Tools. | `HoldSpeedController.kt`, `VideoPlayerActivity.kt`, `DiscoveryEngineV1110Test.kt` | Edge 30% zones remain dedicated to `±3s` hold-seek & brightness/volume swipes. |
| `SPD-04` | **Quick Speed Toggle & Speed Memory** | Android | `IMPLEMENTED` | Switches immediately between `1x` and your last non-1x favorite speed (default `2x`). Optional Speed Memory keeps chosen speed across video switches. | Long-press `1x` speed badge or press key `Q`. Settings → `Remember playback speed`. | `PlaybackModePreferences.kt`, `HoldSpeedController.kt`, `VideoPlayerActivity.kt` | None. |

### 3. Seek, Timeline & Navigation

| ID | Feature | Platform | Status | Actual Behavior | How to Use | Evidence | Limitations |
|---|---|---|---|---|---|---|---|
| `SEK-01` | **Multi-Scale Seek (`±10s`, `±1m`, `±10m`)** | Android | `IMPLEMENTED` | Symmetric 6-column quick-seek strip below centered `Play/Pause` FAB; responsive across Portrait, Landscape, and `320dp` screens. | Tap quick-seek buttons or drag `seek_timeline`. | `activity_video_player.xml`, `VideoPlayerActivity.kt` | None. |
| `SEK-02` | **Seek Undo** | Android | `IMPLEMENTED` | Bounded LIFO stack (`20` entries, ignores `< 1.5s` nudges) recording pre-seek positions across buttons, scrubbing, gestures, and Random Jump. | More Menu → `Undo Seek`, Precision Tools / Minimal Mode `Undo`, or key `Z`. | `SeekHistoryTracker.kt`, `VideoPlayerActivity.kt`, `DiscoveryEngineV1110Test.kt` | Cleared when switching videos. |
| `SEK-03` | **Timeline Frame Preview & WebVTT Storyboard** | Android | `IMPLEMENTED` | Background frame extraction with LRU cache (`48` frames) + `SmartPreviewSelector` + automatic `.storyboard.vtt`/`.vtt` sidecar support. | Drag `seek_timeline` thumb. | `TimelinePreviewController.kt`, `WebVttStoryboardParser.kt`, `SmartPreviewSelector.kt` | Sidecar VTT auto-detection applies to `file://` URIs. |
| `SEK-04` | **Frame Stepping (Touch + Keyboard)** | Android | `IMPLEMENTED` | Pauses and steps `±1` frame using `SeekParameters.EXACT`; automatically restores `SeekParameters.DEFAULT` on resume or normal seek (no seek slowdown leak). | Precision Tools → `◀\|` / `\|▶`, or keys `,` / `.`. | `VideoPlayerActivity.kt` (`stepFrame`, `seekBy`, `onIsPlayingChanged`) | Precision depends on video keyframe/decoder support. |
| `SEK-05` | **A–B Loop (Touch + Keyboard)** | Android | `IMPLEMENTED` | Sets loop points A & B and loops continuously; cleared on video switch. | Precision Tools → `A` / `B` / `Clr`, Transcript cue loop, Saved Moments, or keys `[` / `]` / `\`. | `VideoPlayerActivity.kt` | None. |
| `SEK-06` | **Minimal Explorer Mode** | Android | `IMPLEMENTED` | Hides secondary chrome (`Pin`, `Playlist`, `Prev/Next`, `Markers`, `Precision Tools`, `Screen Lock`) while keeping all core discovery controls: **Random** (`Jump`/`Undo`/`Exit` strip), **Play/Pause**, **all 6 seek buttons (`±10s`, `±1m`, `±10m`)**, **Timeline**, and **Speed (`1x`)**. | More Menu → `Minimal Mode`, `Exit` pill, or key `E`. | `activity_video_player.xml`, `VideoPlayerActivity.kt`, `PlaybackModePreferences.kt` | Persisted across sessions. |

### 4. Playback, Gestures, Library, Subtitles, Meme Tools & Background

| ID | Feature | Platform | Status | Actual Behavior | How to Use | Evidence | Limitations |
|---|---|---|---|---|---|---|---|
| `VID-01` | **Local Video/Audio, Network Streams & GIF** | Android | `IMPLEMENTED` | ExoPlayer Media3 with 256MB stream cache (`SimpleCache`), auto-retry, Glide GIF viewer, and `ACTION_VIEW`/`ACTION_SEND` sharing. | Open from Home/Library/Browser/External App. | `VideoPlayerActivity.kt`, `StreamCacheFactory.kt` | Stream validator accepts `http(s)` URLs containing `.m3u8`/`.mp4`/`.webm`/`.avi`. |
| `GES-01` | **Full-Height Brightness/Volume, Pinch Zoom, Pin & Screen Lock** | Android | `IMPLEMENTED` | Left/right vertical swipes across 100% height, horizontal scrub, double-tap `±10s`, edge hold `±3s`, pinch zoom `0.1x–5x`, Pin Panel, double-tap Screen Lock. | Direct gestures on player surface; Pin & Lock icons. | `PlayerGestureRootLayout.kt`, `PlayerGestureListener.kt` | Brightness/Volume swipes can be toggled in Settings. |
| `GES-02` | **Global Activity Keyboard Shortcuts** | Android | `IMPLEMENTED` | Handled via `VideoPlayerActivity.dispatchKeyEvent()` so all shortcuts (`Space`, `P`, `,`, `.`, `[`, `]`, `\`, `L`, `S`, `Shift+S`, `T`, `M`, `Q`, `Z`, `R`, `E`, `Alt+[/]`, `Ctrl+[`) work even when controls are hidden. | Hardware keyboard in Player. | `VideoPlayerActivity.kt` (`dispatchKeyEvent`) | Disabled while typing in `EditText` or while Screen Locked. |
| `LIB-01` | **MediaStore, Recursive Hidden Folders & SD/USB SAF** | Android | `IMPLEMENTED` | Scans MediaStore, recursive local folders (including `.gl`/`.ntx`/`.nomedia` with All Files Access), and external SD/USB via SAF with breadcrumb, List/Grid, SearchView, and pull-to-refresh. | Library tab or Home → `Browse Folders`. | `DirectoryBrowserActivity.kt`, `LocalDirectoryTreeScanner.kt`, `DocumentDirectoryTreeScanner.kt` | Hidden local folders require `MANAGE_EXTERNAL_STORAGE` on Android 11+. |
| `LIB-02` | **Synchronized Delete Video (Home / Library / Browser / Player)** | Android | `IMPLEMENTED` | Dark confirmation dialog with red Delete; handles `File.delete`, SAF, Android 10/11+ consent; cleans Room playlists/tags/FTS, history, caches, and active `PlaybackService`. | 3-dot menu on Home/Library/Browser or Player More Menu → `Delete Video`. | `VideoDeletionHelper.kt`, `VideoDeleteFlowController.kt`, `HomeFragment.kt` | Disabled for network streams. |
| `PLH-01` | **Room Playlists, Drag Reorder, Tags & FTS4 Search** | Android | `IMPLEMENTED` | Full playlist CRUD, drag-and-drop reorder, `#tag` suggestions/filters, date-added filters, diacritic-insensitive SQLite FTS4 search, and playback history. | Library tab & Player Queue Panel. | `PlaylistRepository.kt`, `PlaylistDatabase.kt`, `LibraryFragment.kt` | None. |
| `SUB-01` | **SRT Subtitles, Style Editor, Unified Defaults & Transcript Drawer** | Android | `IMPLEMENTED` | Async `.srt` loader, stroked subtitle rendering, tap-to-replay / long-press toggle, per-video style editor, unified `DefaultSubtitleSettingsActivity` (`default_subtitle_prefs`), and searchable Transcript drawer (`T`). | Player More Menu → `Subtitles & Transcript`. | `SubtitleFileLoader.kt`, `DefaultSubtitleSettingsActivity.kt`, `TranscriptHelper.kt` | SRT format only. |
| `SNP-01` | **Saved Moments, Single Snapshot & Multi-Frame Meme Grid** | Android | `IMPLEMENTED` | Named A–B loop moments with timeline markers, touch + keyboard single-frame PNG snapshot (`Snap` / `S`) with Copy/Share banner, and 2/3/4-frame Meme Grid with drawing annotations & captions. | More Menu (`Snapshot`, `Save Moment`, `Saved Moments`, `Create 3-Frame Meme`) & Precision Tools. | `SavedMomentRepository.kt`, `MemeGridHelper.kt`, `MemeDrawingOverlayView.kt` | Saved to `Pictures/MemePlayer`. |
| `BGP-01` | **Background Playback, Audio-Only & Fixed PiP** | Android | `IMPLEMENTED` | Media3 `PlaybackService` with notification controls & headset buttons, Audio-Only mode, and PiP preserving clamped video aspect ratio (`0.42–2.39`) + 3 RemoteActions. | Home button / Audio-only Setting / More Menu `PiP` (`P`). | `PlaybackService.kt`, `VideoPlayerActivity.kt` (`buildPipParams`) | Background network streams do not use `SimpleCache`. |
| `DAT-01` | **Full JSON Backup (incl. Standalone Tags), Protected Import & Clear Cache** | Android | `IMPLEMENTED` | Export saves all playlists AND all tags (including standalone tags outside playlists); Import shows Dark Theme overwrite warning; Clear Cache clears watch history, stream history, directory caches, Glide caches, and stale update APKs. | Library → `Export` / `Import`; Settings → `Xóa cache & lịch sử`; Stream History → `Clear history`. | `PlaylistRepository.kt`, `LibraryFragment.kt`, `SettingsFragment.kt`, `HomeFragment.kt` | Does not delete active 256MB `stream_cache` directory while ExoPlayer may hold it. |
| `UPD-01` | **GitHub Releases Auto Update** | Android | `IMPLEMENTED` | 12h auto-check + manual check against `releases/latest`; blocks drafts/prereleases/`debug`; verifies package, non-downgrade, and SHA-256 signer compatibility before `FileProvider` install. | Automatic on launch or Settings → `Kiểm tra cập nhật (GitHub)`. | `AppUpdateManager.kt`, `GitHubReleaseUpdate.kt` | Requires Android "Install unknown apps" permission once. |

---

## B. Dormant Code & Experimental Platform Triage

| Item | Classification | Disposition (`v1.11.0`) | Reason |
|---|---|---|---|
| `utils/MediaStoreHelper.kt`, `top_menu.xml`, `Meme Player - Shortcut.lnk`, `VideoPlayerActivity` legacy `findNext/PrevVideoUri` (~247L), `RandomVideoPicker.pickRandomVideoFile()`, `DirectoryBrowserActivity.getSavedUsbTreeUri()`, dead Home/Browser toolbar buttons | `DORMANT` | **`REMOVED`** | Verified 0 callers / unbound dead chrome; zero data impact. |
| `video_meta`, `StreamHistoryService.clear()` | `DORMANT` | **`ACTIVATED`** | Populates real video resolution + Discovery progress; clears Stream History cleanly. |
| `WaveformTimelineView.kt` & `WaveformBucketer.kt` | `DORMANT` | **`KEEP` (Inactive)** | Preserved & unit-tested without UI activation per `v1.11.0` scope rule. |
| `Meme Player/meme_player/` (Flutter Desktop) | `PARTIAL / BROKEN` | **`ARCHIVE / FROZEN`** | Experimental/Frozen; code preserved untouched; not promoted as a production build. |

---

## C. Engineering & Release Infrastructure (Non-User-Facing)

| ID | Component | Status | Behavior & Evidence |
|---|---|---|---|
| `INF-01` | **Signing Baseline & Windows DPAPI Vault** | `IMPLEMENTED` | Locked `PKCS12 RSA-2048` (`786be84f...2b75`), zero plaintext in Git/docs, portable AES backup (`.agent/tools/signing_keystore_manager.ps1`, `RELEASE_BASELINE.md`). |
| `INF-02` | **Automated Release & Verification Pipeline** | `IMPLEMENTED` | `run_release_pipeline.ps1`, `build_signed_release.ps1`, `publish_github_release.ps1` (enforces clean tree, R8/10-model DEX check, `aapt2`/`apksigner`, `-PreviousApkPath` cert match, `-OwnerAccepted` gate). |
| `INF-03` | **Automated Test Suite** | `IMPLEMENTED` | `18` unit test suites (`118` JVM/Robolectric tests including `DiscoveryEngineV1110Test`) + `5` preserved Robolectric E2E tests (`.agent/qa/1.10.0-e2e/`). |
