# Meme Player Logic Snapshot

## Current Player Preview Logic
- Mobile player timeline preview now runs through `core_lib.preview.TimelinePreviewController` instead of decoding frames directly on the UI thread.
- Scrubbing behavior now shows preview while dragging and performs the actual `seekTo()` only when the user releases the timeline thumb.
- The player UI now keeps only one visible timeline scrub bar; the separate waveform strip is no longer rendered in the player surface.
- Preview source priority:
  1. External storyboard sidecar in `WebVTT/VTT` when available.
  2. Smart frame selection using cached scene-change signatures.
  3. Quantized frame extraction using `MediaMetadataRetriever`.
- Thumbnail preview uses an LRU-style in-memory cache keyed by media source and quantized time bucket.
- Background extraction now handles:
  - storyboard loading/parsing
  - waveform extraction
  - smart-preview scene index building
  - asynchronous frame preview generation
- Timeline UI now includes:
  - preview container with timestamp
  - smart/storyboard-backed preview result rendering
  - corrected preview positioning that maps nested seek bar coordinates to the root overlay

## Current Player Playlist Logic
- `VideoPlayerActivity` now resolves a playlist session from either:
  - explicit playlist data passed by the previous screen
  - or a fallback list built from the current folder / MediaStore bucket
- Player queue is shown directly inside the player overlay and lets the user:
  - inspect available videos
  - jump to another video
  - toggle autoplay for automatic advance
- Previous/Next navigation and end-of-video autoplay now use the active playlist session instead of only scanning siblings ad-hoc.
- Video switches persist playback history for the outgoing item before releasing the player.

## Current Subtitle Logic
- External subtitle loading is still driven by the existing SRT flow in `VideoPlayerActivity`.
- The new preview pipeline does not replace the subtitle renderer and does not alter subtitle persistence behavior.

## Current Home and Browser UI Logic
- `HomeFragment` no longer shows the floating "Browse" FAB because it duplicated the Library tab and covered the content area.
- Home entry into local browsing now stays on:
  - the existing empty-state "Browse Videos" button
  - and the bottom navigation Library flow.
- `DirectoryBrowserActivity` now restores the user's preferred browser view mode from SharedPreferences.
- Local file browsing now defaults to List View (`isGridView = false`) for both local storage and USB document tree browsing.
- The browser still keeps the toolbar toggle action so users can switch between list and grid at runtime.
- `item_file.xml` now renders as a horizontal list card focused on:
  - larger readable file names
  - compact metadata
  - a badge-like trailing duration/meta label.
- When the user switches Directory Browser back to Grid View, `VideoFileAdapter` now loads real video thumbnails through Glide for video items instead of repeating the generic video icon.
- The same adapter still keeps icon-based rendering for:
  - parent directory rows
  - folder rows
  - video rows shown in List View.

## Current Settings UI Logic
- The Settings screen no longer uses two large standalone buttons for "Clear cache" and "User guide".
- Both actions now live inside the same card style as the rest of Settings, using clickable rows with:
  - leading icons
  - main label text
  - trailing chevron affordance.
- `SettingsFragment` now binds these actions through row containers instead of `Button` widgets.

## Current Speed Control Logic
- The player no longer renders the large inline speed card inside `activity_video_player.xml`.
- The bottom deck now shows only a compact speed trigger button with the current value.
- Tapping the speed trigger opens a dedicated bottom sheet powered by `player.PlaybackSpeedBottomSheetController`.
- The bottom sheet now provides:
  - slim preset chips for common speeds
  - quick slower/reset/faster buttons
  - a logarithmic seek bar for precise speed control across `0.5x` to `16x`.
- Playback speed state still lives in `VideoPlayerActivity`, but the UI wiring for that state has been extracted out of the activity body.
- `initializePlayer()` now reapplies the current playback speed to every newly built `ExoPlayer` instance so speed survives player reinitialization and video switching.
- The transport/quick-seek deck is now rendered as a single inline horizontal row inside a `HorizontalScrollView` instead of three separated clusters in a large glass card.
- Existing button IDs and click handlers are preserved, so seek/navigation behavior did not need to be reimplemented when slimming the layout.

## Current Screen Lock Logic
- `VideoPlayerActivity` now owns a dedicated screen lock state instead of relying on the normal controls visibility state.
- The player layout now includes:
  - a floating lock button anchored at the right-center edge
  - a full-screen transparent overlay that consumes touch input while locked
  - a compact unlock hint label.
- Locking the screen now:
  - hides player controls and playlist panel
  - hides gesture indicators
  - blocks all player touches before they reach gesture handling
  - swaps the lock icon to a closed state
  - shows an unlock hint.
- Unlocking now requires a double tap on the floating lock button.
- The lock button remains available outside `controls_container`, so the user can still unlock even when the main controls are hidden.
- Screen lock UI is temporarily hidden in PiP mode and restored when leaving PiP.

## Player Refactor Constraint
- `VideoPlayerActivity.kt` and `activity_video_player.xml` were large enough that speed control was extracted first before any further player-facing UI work.
- The next player-facing tasks blocked by this constraint are:
  - Screen Lock (Group 1)
  - any other bottom-deck/player overlay additions.

## Configuration Source
- Technical tuning values for preview are stored in:
  - `mobile_app/app/src/main/assets/player_preview_config.json`
- Current config covers:
  - thumbnail bucket size
  - preview cache size
  - storyboard sheet cache size
  - waveform bar count
  - waveform sampling cap
  - scene sampling interval
  - smart-preview snap radius

## File Changes
- Added `core_lib.preview` module group for preview-related reusable logic.
- Added `core_lib.playlist` module group for reusable player queue resolution and playlist session transport.
- Updated `VideoPlayerActivity.kt` to orchestrate the new preview controller and waveform view.
- Updated `VideoPlayerActivity.kt` to manage playlist session, autoplay preference, and in-player queue navigation.
- Updated `activity_video_player.xml` to include a richer preview container, in-player playlist panel, and simplified speed controls.
- Added unit tests for cache, VTT parser, waveform bucketing, and smart preview selection.
- Updated `fragment_home.xml` and `HomeFragment.kt` to remove the duplicate floating Browse action.
- Updated `DirectoryBrowserActivity.kt` and `item_file.xml` to make List View the default browser experience and persist the user's view preference.
- Updated `fragment_settings.xml` and `SettingsFragment.kt` to use list-style action rows for cache clearing and user guide access.
- Added `ic_chevron_right.xml` and `ic_help.xml` for the refreshed Settings action rows.
- Added `player/PlaybackSpeedBottomSheetController.kt` to isolate compact speed trigger + bottom sheet behavior from `VideoPlayerActivity`.
- Added `sheet_playback_speed.xml` and updated `activity_video_player.xml` to replace the large inline speed panel with a compact trigger.
- Updated `VideoPlayerActivity.kt` so speed changes are delegated to the new controller while playback speed is preserved across player initialization.
- Updated `activity_video_player.xml` again to collapse the seek/transport cluster into one compact inline row.
- Added `ic_lock.xml` and `ic_lock_open.xml` plus player lock strings for the screen lock affordance.
- Updated `activity_video_player.xml` and `VideoPlayerActivity.kt` to support floating screen lock controls, touch-blocking overlay, and double-tap unlock behavior.

## Current Subtitle Styling Logic
- Subtitle rendering now supports a real outline stroke through `StrokeSubtitleTextView` in `core_lib/subtitle`.
- The player subtitle surface and the subtitle editor preview both use the same stroke-capable view, so preview styling is closer to playback styling.
- Subtitle appearance state in `VideoPlayerActivity` now includes:
  - text size
  - text color
  - background color
  - background opacity
  - font family
  - stroke color
  - stroke width
  - subtitle delay per video.
- Subtitle delay is applied by shifting the subtitle lookup position before searching `subtitleMap`.
- Per-video subtitle settings now persist stroke and delay together with the existing style fields.
- Default subtitle settings now also persist stroke color and stroke width through `DefaultSubtitlePreferencesService`.
- The player subtitle bottom sheet now includes:
  - live preview
  - stroke width control
  - stroke color presets/custom picker
  - subtitle delay `-100ms` / `+100ms` controls with current value display.

## Current Subtitle Translation Logic
- Subtitle translation now lives in `core_lib/subtitle/SubtitleTranslationController` instead of inside `VideoPlayerActivity`.
- The translation controller wraps:
  - ML Kit Language Identification to infer source language per subtitle line
  - ML Kit Translate for on-device translation
  - a per-session translation cache
  - lightweight next-line prefetch.
- The subtitle editor bottom sheet now includes:
  - a real-time translation switch
  - a target-language dropdown with 10 common languages
  - a translation status hint.
- Runtime playback behavior is now:
  - show the original subtitle immediately
  - replace it with a cached translation if available
  - request translation in the background if not cached
  - prefetch the next subtitle line using the same target language
  - keep showing the original subtitle while the first translation model download is still in progress.
- Per-video subtitle settings now persist:
  - translation enabled/disabled
  - target translation language tag.
- Default subtitle settings also persist translation enabled state and default target language for future videos.

## Current Network Streaming Logic
- `HomeFragment` now includes a dedicated network stream entry card with:
  - URL input
  - clipboard paste
  - quick history reopen.
- Stream validation is centralized in `core_lib.streaming.StreamUrlValidator`, which:
  - normalizes supported URLs
  - blocks dangerous schemes
  - limits accepted inputs to supported network media extensions.
- Stream history is persisted by `core_lib.streaming.StreamHistoryService` so shared links and Home playback reuse the same recent list.
- `VideoPlayerActivity` now initializes Media3 playback through `StreamCacheFactory`, enabling:
  - `SimpleCache`-backed HTTP/HLS reads
  - buffering indication while network playback is loading
  - adaptive bitrate behavior for HLS playback.
- Stream playback errors are mapped to user-facing messages for timeout, denied access, unsupported format, and generic failures.

## Current Playlist And Tag Storage Logic
- Playlist/tag persistence now has a Room-backed foundation in `core_lib.playlist.PlaylistDatabase`.
- The current schema includes:
  - `PlaylistEntity`
  - ordered `PlaylistItemEntity`
  - `VideoTagEntity`.
- `PlaylistRepository` currently supports:
  - save/update playlist payloads
  - save tags per video
  - get playlist summaries
  - load a full playlist
  - delete playlist
  - export JSON backup payloads.
- Playlist persistence is now split into dedicated `PlaylistEntities`, `PlaylistDao`, `PlaylistDatabase`, and `PlaylistRepository` files so the Room layer stays under the file-size guardrail.
- Playlist search now uses a real `playlist_search` FTS4 table instead of only normalized `LIKE`.
- The FTS index is rebuilt by the repository whenever playlists or tags change, so playlist search can match:
  - playlist names
  - item display names
  - file paths
  - saved tags.
- The Room database version is now migrated with a backfill step that creates the FTS table and seeds search rows from existing playlists/items/tags on upgrade.
- Android instrumentation smoke e2e scaffolding now exists under `app/src/androidTest`:
  - seeds Room playlist/tag data before launch
  - opens `MainActivity`
  - smoke-checks Home streaming entry points
  - smoke-checks Library playlist/search/tag-filter UI
  - smoke-checks Settings audio-only/storage rows.
- Current environment only builds `assembleDebugAndroidTest`; it does not execute `connectedAndroidTest` here.

## Current Background Audio Logic
- `PlaybackService` now exists as a compile-safe `MediaSessionService` skeleton and is registered in the manifest with media playback foreground permissions.
- Player mode preferences now live in `core_lib.playback.PlaybackModePreferences` so Settings and `VideoPlayerActivity` share one persisted audio-only toggle.
- The Settings screen now exposes an `Audio only playback` switch.
- When audio-only mode is enabled, `VideoPlayerActivity` clears the video surface and hides `PlayerView` so playback can prioritize audio-first behavior while the full service-owned lifecycle is still pending.
- When the app goes to background while audio-only mode is enabled, `VideoPlayerActivity` now hands off the current media URI, position, speed, and play state to `PlaybackService`.
- `PlaybackService` now configures Media3 audio attributes with audio focus handling and `setHandleAudioBecomingNoisy(true)` for the background audio path.
- When the user returns to the player, the activity now restores position/speed/play state from the background service snapshot and stops the temporary background session.

## Current Library Playlist UI Logic
- `LibraryFragment` is no longer only a raw video grid.
- The Library screen now includes:
  - a shared search field for playlist names and video names
  - a horizontal playlist summary rail
  - import/export backup actions
  - the existing video grid underneath.
- Playlist summaries now load from `PlaylistRepository` and support:
  - create playlist
  - open playlist into `VideoPlayerActivity`
  - open a long-press action sheet with edit / rename / delete actions
  - rename playlist from that action sheet
  - delete playlist from that action sheet.
- Playlist editing now opens a dialog with a dedicated item list editor:
  - uses `ItemTouchHelper` long-press drag to reorder playlist items
  - allows removing items before saving
  - persists the updated `sortOrder` back through `PlaylistRepository.savePlaylist(...)`.
- Video cards in Library now expose the existing `btn_more` affordance to add a video into an existing playlist.
- Search behavior is currently split:
  - playlist search uses Room repository summary lookup
  - video search uses in-memory name filtering over the scanned MediaStore list.
- Playlist backup now works through Storage Access Framework from the Library screen:
  - export writes repository JSON to a user-chosen document URI
  - import reads JSON from a chosen document URI and replaces the current playlist/tag dataset.
- `LibraryFragment` was split back under the 300-line guardrail by moving MediaStore scanning and playlist backup/player-launch helpers into dedicated `library` helpers.
- Video cards in Library now open a small action chooser from `btn_more`:
  - add to playlist
  - edit tags.
- Tag editing now uses a dedicated dialog-based chip editor instead of comma-separated text entry.
- The tag editor supports:
  - adding one tag at a time from text input
  - removing tags from selected chips
  - quick-pick suggestion chips sourced from the distinct saved tag pool in Room.
- Library now renders tag filter chips from the distinct saved tag pool:
  - `All` resets the active tag filter
  - selecting a tag filters the visible MediaStore video grid by tagged `videoUri`
  - playlist summaries are also re-queried through Room with the same active tag filter.
- Library now also renders date-added filter chips for the video grid:
  - `Any time`
  - `Last 7 days`
  - `Last 30 days`
  - `Last year`.
- Video filtering logic was moved into `library/LibraryVideoFilterHelper.kt` so `LibraryFragment` stays below the file-size guardrail while combining search text, tag selection, and date-added filtering.
- `LibraryVideoScanner` now reads `MediaStore.Video.Media.DATE_ADDED` and stores it on `Video.dateAddedMs` so time-based filtering works without rescanning on every chip tap.
- SharedPreferences migration is still pending because no legacy playlist/tag payload has been identified yet in the current codebase.

## Verification State
- `./gradlew testDebugUnitTest assembleDebug` passes.
- `mobile_app\gradlew.bat assembleDebug` passes after the UI/UX cleanup changes.
- `mobile_app\gradlew.bat assembleDebug` passes after the Room playlist foundation, `PlaybackService`, and audio-only preference integration changes.
- `mobile_app\gradlew.bat assembleDebug` passes after background handoff wiring and the first Library playlist/search UI slice.
- Remaining warnings are legacy deprecations outside the new preview pipeline.
