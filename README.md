<div align="center">

<img src="docs/brand/meme-player-hero.svg" alt="Meme Player — Explore more. Skip faster. Find what matters." width="100%" />

<br/>

[![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024%2B)-007134?style=flat-square&logo=android&logoColor=white)](https://github.com/caonguyenthanhan/Meme-Player/releases/latest)
[![Latest Release](https://img.shields.io/badge/GitHub%20Release-Latest-00E471?style=flat-square&logo=github&logoColor=003917)](https://github.com/caonguyenthanhan/Meme-Player/releases/latest)
[![Speed](https://img.shields.io/badge/Playback-0.5x%20%E2%80%93%2016x-1E2621?style=flat-square)](#-core-experience--random--speed--seek)
[![Local First](https://img.shields.io/badge/Privacy-100%25%20Local%20Storage-163829?style=flat-square)](#-privacy--data)

[**Download Latest APK**](https://github.com/caonguyenthanhan/Meme-Player/releases/latest) · [**Core Experience**](#-core-experience--random--speed--seek) · [**Product Showcase**](#-product-showcase) · [**Gestures & Shortcuts**](#-gestures--keyboard-shortcuts) · [**Feature Registry**](docs/FEATURES.md) · [**Tiếng Việt**](#-giới-thiệu-nhanh-tiếng-việt)

</div>

---

## What Is Meme Player?

**Meme Player** is a native Android **Personal Video Discovery Engine** — built to help you explore large personal video libraries faster, scan long clips up to **16x**, and jump straight to the moments that matter.

Instead of competing as a generic all-purpose media player full of unused menus, Meme Player focuses on reducing the time and taps required to **find something worth watching** across internal storage, hidden folders, SD cards, and USB OTG drives.

---

## Product Philosophy

| 1. Discover Without Friction | 2. Scan Fast, Slow Down Instantly | 3. Navigate With Precision |
| :--- | :--- | :--- |
| One tap on **Random Play** launches a non-repeating Smart Random cycle across your chosen folder or full device library — even into `.gl`, `.ntx`, `.nomedia`, and USB SAF directories. | Scan hours of footage at **2x–16x** with **Preserve voice pitch**, toggle between two speeds with a long-press, or press-and-hold the center of the screen to drop temporarily to **1x** (**Hold to Slow**). | Jump effortlessly with symmetric **±10s / ±1m / ±10m** controls, **Random Position**, **Seek Undo**, live frame previews, and a distraction-free **Minimal Explorer Mode**. |

---

## Download

1. Download the signed release APK (`memeplayer-release-*.apk`) from [**GitHub Releases (Latest)**](https://github.com/caonguyenthanhan/Meme-Player/releases/latest) (`Android 7.0+`, `arm64-v8a` & `armeabi-v7a`).
2. Open the APK on your Android device and allow installation from your browser or file manager.
3. **Built-in Auto Update:** Future releases are checked automatically every 12 hours (or manually in **Settings → Kiểm tra cập nhật (GitHub)**) against GitHub `releases/latest`. Every update is verified for matching `packageName` (`com.lightking.memeplayer`), non-downgrade `versionCode`, and official **SHA-256 signing certificate** before installation.

---

## Core Experience — Random · Speed · Seek

<p align="center">
  <img src="docs/brand/meme-player-pillars.svg" alt="Meme Player Core Pillars: Random, Speed, Seek" width="100%" />
</p>

| Pillar | Built-in Capabilities |
| :--- | :--- |
| **RANDOM** | **Smart Random** (non-repeating discovery cycles with persistent progress), always-visible Home **Random Play**, custom local subfolder pinning, recursive scan across internal/hidden/SD/USB SAF folders, **Random Start Position** (10%–85%), and instant **Random Jump** (`R`). |
| **SPEED** | **0.5x–16x** balanced `2×5` preset grid + `±0.25x` fine steps + log slider, **Preserve voice pitch** (`pitch = 1.0` vs `pitch = speed`), **Hold to Slow** (hold center screen while fast-forwarding to drop to `1x`), **Hold to Boost** (`2.5x`), **Quick Speed Toggle** (long-press speed badge or `Q`), and **Speed Memory** across videos. |
| **SEEK** | Symmetric **±10s / ±1m / ±10m** quick-seek strip, **Seek Undo** (`Z` / 1-tap), horizontal scrub & double-tap `±10s`, edge hold `±3s`, live timeline thumbnail preview + `.storyboard.vtt` support, **Frame Stepping**, **A–B Loop**, and **Minimal Explorer Mode** (`E`). |

---

## Feature Highlights

<table>
  <tr>
    <td width="50%" valign="top">
      <strong>🔍 Discovery &amp; Library Organization</strong><br/>
      • Recursive local folder browser (supports <code>.gl</code>, <code>.ntx</code>, <code>.nomedia</code>)<br/>
      • External SD Card &amp; USB OTG via Android SAF<br/>
      • Room Playlists with drag-and-drop reorder &amp; Queue Panel<br/>
      • <code>#tags</code>, date-added filters (7d / 30d / 365d) &amp; diacritic-free FTS4 search<br/>
      • Synchronized Delete Video across Home, Library, Browser &amp; Player
    </td>
    <td width="50%" valign="top">
      <strong>🎛️ Player &amp; Precision Tools</strong><br/>
      • High-contrast Dark Theme controls over bright &amp; dark frames<br/>
      • Full-height left brightness &amp; right volume swipe gestures<br/>
      • Pin playback panel, double-tap Screen Lock &amp; Pinch Zoom (0.1x–5x)<br/>
      • Toggleable <strong>Precision Tools</strong> bar: A–B Loop, Frame Step, Snapshot, Boost &amp; Undo<br/>
      • Network Streams (<code>.m3u8</code>/<code>.mp4</code>/<code>.webm</code>/<code>.avi</code>) with 256MB cache &amp; GIF viewer
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <strong>💬 Subtitles, Transcript &amp; Meme Curation</strong><br/>
      • Async UTF-8 <code>.srt</code> loader with stroked text &amp; per-video style/delay editor<br/>
      • Interactive <strong>Transcript Drawer</strong> (<code>T</code>): real-time dialogue search, tap-to-seek, 1-tap cue loop<br/>
      • <strong>Saved Moments</strong> with timeline markers for instant loop recall<br/>
      • Single-frame PNG <strong>Snapshot</strong> &amp; 2/3/4-frame <strong>Meme Grid</strong> with drawing annotations &amp; Copy/Share
    </td>
    <td width="50%" valign="top">
      <strong>🎧 Background, Backup &amp; Reliability</strong><br/>
      • Media3 Background Playback Notification + headset <code>MEDIA_BUTTON</code> controls<br/>
      • Audio-only playback mode &amp; Picture-in-Picture (PiP) with video aspect ratio<br/>
      • Full JSON Export/Import for playlists &amp; all tags (with overwrite confirmation)<br/>
      • Built-in GitHub Releases Auto Update with SHA-256 certificate verification
    </td>
  </tr>
</table>

---

## Product Showcase

*All screenshots below are rendered directly from the native Android application (`Theme.MemePlayer` Dark Theme) — no mockups.*

| High-Contrast Playback (Portrait) | Landscape Responsive Layout | Speed Panel (`2×5` + Pitch) |
| :---: | :---: | :---: |
| <img src="docs/screenshots/player-portrait-bright.png" alt="Playback controls over bright video frame" width="230" /> | <img src="docs/screenshots/player-landscape.png" alt="Landscape responsive playback controls" width="320" /> | <img src="docs/screenshots/speed-panel.png" alt="Playback Speed 2x5 grid and Preserve voice pitch" width="230" /> |
| All 9 transport &amp; seek controls stay crisp over bright frames | Centered 540dp card with zero lock-button overlap | Balanced `0.50x–16x` presets with clear active highlight |

| Grouped Dark More Menu | Semantic Delete Dialog | Dark Mode Settings |
| :---: | :---: | :---: |
| <img src="docs/screenshots/more-menu.png" alt="Grouped dark player more menu" width="230" /> | <img src="docs/screenshots/delete-dialog.png" alt="Dark delete confirmation dialog" width="230" /> | <img src="docs/screenshots/settings-dark.png" alt="Dark theme settings screen" width="230" /> |
| Grouped actions with isolated red danger zone for Delete | Neutral Cancel vs red warning Delete on `#222426` card | Clear labels matched to actual playback &amp; gesture behavior |

---

## Quick Start

1. **Grant storage access** on first launch (standard media permission, or *All Files Access* if you want recursive scanning of hidden `.nomedia` / `.gl` / `.ntx` folders).
2. Tap **Random Play** on Home to start a non-repeating Smart Random session immediately — or tap **Browse Folders** to pick a specific internal, SD, or USB OTG directory (and optionally set it as your default Random folder from the browser overflow menu).
3. Inside the player: tap **`1x`** for speed presets, **long-press `1x`** to toggle between your two favorite speeds, **hold the center of the video** to temporarily slow down to `1x`, and open **`⋮`** for **Minimal Mode**, **Precision Tools**, **Transcript**, **Moments**, or **3-Frame Meme**.

---

## Gestures & Keyboard Shortcuts

### Touch Gestures (Android Player)

| Gesture | Action |
| :--- | :--- |
| **Tap** | Show / hide controls (stays open when Pinned) |
| **Double-tap left / right** | Seek `-10s` / `+10s` |
| **Swipe horizontally** | Scrub timeline proportionally |
| **Swipe vertically (left / right half, full height)** | Adjust screen brightness / media volume |
| **Hold center 40% (`≥ 250ms`)** | **Hold to Slow** (`1x` when playing `> 1x`) or **Hold to Boost** (`2.5x` when `≤ 1x`) |
| **Hold left / right 30% edge (`≥ 600ms`)** | Continuous seek `-3s` / `+3s` |
| **Pinch** | Zoom video (`0.1x–5.0x`) |
| **Long-press `1x` speed badge** | Quick Speed Toggle (`1x` ↔ favorite speed) |
| **Tap / Long-press subtitle text** | Replay current cue / toggle subtitles on/off |

### Hardware Keyboard Shortcuts (Work Even When Controls Are Hidden)

| Shortcut | Action | Shortcut | Action |
| :--- | :--- | :--- | :--- |
| `Space` | Play / Pause | `Q` | Quick Speed Toggle |
| `Hold L` | Temporary `2.5x` Speed Boost | `Z` | Seek Undo |
| `,` / `.` | Frame Step Back / Forward | `R` | Random Position Jump |
| `[` / `]` / `\` | Set Loop A / Set Loop B / Clear Loop | `E` | Toggle Minimal Explorer Mode |
| `S` / `Shift + S` | Single Frame Snapshot / 3-Frame Meme | `T` | Open Transcript Drawer |
| `M` or `Ctrl + [` | Save Active Loop as Moment | `Alt + [` / `Alt + ]` | Subtitle Delay `-100ms` / `+100ms` |
| `P` | Enter Picture-in-Picture (PiP) | | |

---

## Platform Support

| Platform | Directory | Status | Notes |
| :--- | :--- | :--- | :--- |
| **Android Native** | `mobile_app/` | **Official Production** | Android 7.0+ (API 24+), targetSdk 35, signed APK via GitHub Releases. |
| **Flutter Desktop** | `meme_player/` | **Experimental / Frozen** | Source preserved for reference; not actively maintained or packaged for release. |

---

## Privacy & Data

- **100% Local Data:** Watch history, playlists, tags, saved moments, discovery sessions, and subtitle preferences stay strictly on your device (Room SQLite + SharedPreferences). No accounts, no analytics, no telemetry.
- **Minimal Network Usage:** The app only connects to the network when you (1) play an explicit `http(s)` stream URL or (2) check/download updates from `https://api.github.com/repos/caonguyenthanhan/Meme-Player/releases/latest`.
- **Transparent Permissions:**
  - `READ_MEDIA_VIDEO` / `READ_EXTERNAL_STORAGE`: list and play device videos.
  - `MANAGE_EXTERNAL_STORAGE` (optional): recursive access to hidden folders (`.nomedia`, `.gl`, `.ntx`).
  - `POST_NOTIFICATIONS`: Media3 background playback controls on Android 13+.
  - `REQUEST_INSTALL_PACKAGES`: in-app GitHub Release APK updates after signature verification.

---

## Technical Architecture

- **Language & Core:** Kotlin, AndroidX, Material 3 Dark Theme (`Theme.Material3.Dark.NoActionBar`).
- **Playback Engine:** AndroidX Media3 (`ExoPlayer` + `MediaSessionService` + `SimpleCache` 256MB).
- **Persistence:** Room Database v2 (`playlists`, `playlist_items`, `video_tags`, SQLite `@Fts4` `playlist_search` with `MIGRATION_1_2`) + modular SharedPreferences (`PlaybackModePreferences`, `DiscoverySessionManager`, `PlaybackHistoryService`, `SavedMomentRepository`).
- **Media & UI:** Glide (thumbnails & GIFs), `PixelCopy` / Canvas stitching (Snapshots & Meme Grid), R8 minification with verified Gson ProGuard rules.

---

## Roadmap (Post-`v1.11.0` Backlog)

Evaluated candidates for future cycles (not yet implemented):
- **Random Intelligence:** Random Filters (duration, tag, watched/unwatched), Weighted Random, Exclusion List.
- **Speed & Navigation:** Saved Playback Profiles (Speed + Pitch + Seek presets), Custom Seek Steps, Percentage Seek, Scene Navigation using luma deltas.
- **Visual Discovery:** Multi-frame Quick Preview / Storyboard Grid, Contact Sheet, Viewing Heatmap.
- **Interaction & Architecture:** One-Hand Mode, Configurable Gestures, RecyclerView `DiffUtil` migration, optional FFmpeg codec fallback, and modularizing `VideoPlayerActivity`.

---

## Documentation, Changelog, Releases & License

- **Canonical Feature Registry:** [`docs/FEATURES.md`](docs/FEATURES.md)
- **Changelog:** [`mobile_app/CHANGELOG.md`](mobile_app/CHANGELOG.md)
- **Releases & Downloads:** [GitHub Releases](https://github.com/caonguyenthanhan/Meme-Player/releases)
- **License:** No open-source license file is currently attached to this repository (all rights reserved by the repository owner until a `LICENSE` file is explicitly added).

---

## Giới thiệu nhanh (Tiếng Việt)

**Meme Player** là ứng dụng Android native theo định hướng **Personal Video Discovery Engine** (*Explore more. Skip faster. Find what matters.*), tập trung vào 3 trụ cột cốt lõi:

1. **RANDOM:** Khám phá kho video không lặp lại trong chu kỳ (**Smart Random**), hỗ trợ bộ nhớ trong, thư mục ẩn (`.gl`, `.ntx`, `.nomedia`), thẻ SD/USB qua SAF, tự chọn vị trí ngẫu nhiên (**Random Position**) và nhảy ngẫu nhiên tức thì (`R`).
2. **SPEED:** Quét nhanh video tới **16x** với lưới preset `2×5`, bật/tắt **Preserve voice pitch**, nhấn giữ giữa màn hình để tạm giảm về `1x` (**Hold to Slow**), giữ lâu nút `1x` (hoặc phím `Q`) để đảo nhanh 2 tốc độ yêu thích, và ghi nhớ tốc độ khi chuyển bài.
3. **SEEK:** Cụm nút tua đối xứng **±10s / ±1m / ±10m**, **Seek Undo** (`Z`), xem trước khung hình, **Minimal Explorer Mode** (`E`), cùng thanh **Precision Tools** (A–B Loop, Frame Stepping, Snapshot) gọn gàng mà không làm rối bảng điều khiển chính.

- **Tải bản cài đặt mới nhất:** [GitHub Releases (Latest)](https://github.com/caonguyenthanhan/Meme-Player/releases/latest)
- **Danh mục tính năng đầy đủ:** [`docs/FEATURES.md`](docs/FEATURES.md) · **Lịch sử thay đổi:** [`mobile_app/CHANGELOG.md`](mobile_app/CHANGELOG.md)
