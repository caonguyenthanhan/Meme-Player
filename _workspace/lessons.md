# Lessons Learned

## 2026-06-16
- After evolving `Playlist.kt`, rebuild immediately because older adapters can still compile in the editor while Gradle fails on removed fields such as `videoCount`.
- Reusable playback toggles should live in one small preference service instead of duplicating SharedPreferences keys across `SettingsFragment` and `VideoPlayerActivity`.
- For incremental background-audio work, keep the current status explicit in `todo.md`: `PlaybackService` and manifest wiring can compile long before service-owned playback is actually complete.
- For a large legacy `VideoPlayerActivity`, a safe background-audio step is handoff-on-background for audio-only mode before attempting a full controller/service ownership rewrite.
- When adding playlist UI into an existing video library screen, reusing the card `more` affordance is cheaper and less disruptive than adding another dedicated action row first.
- When a screen file crosses 300 lines, split data scanning, backup I/O, or navigation helpers out first so the screen class stays focused on UI orchestration.
- For incremental tagging UI, a dialog-based editor with repository-backed suggestions is a safe first step before investing in a full chip-input/filter experience.
- For Library filtering, tag chips backed by Room queries are a low-risk bridge step before implementing full FTS and richer multi-filter state.
- When a Room module grows beyond one file, split entities/dao/database/repository before adding migrations or FTS so schema changes stay reviewable and build failures are easier to isolate.
- For playlist search, rebuilding a small FTS row per playlist after playlist/tag mutations is simpler and safer than trying to maintain multi-table trigger logic too early.
- Android Studio diagnostics can miss androidTest compile issues that Gradle catches, so always run `assembleDebugAndroidTest` after adding instrumentation tests.
- For mobile e2e under a no-device CI constraint, buildable instrumentation smoke tests are a good intermediate step even when `connectedAndroidTest` cannot be executed here.
- When a screen file is already near the 300-line guardrail, move playlist card actions into a helper instead of adding rename/delete flow directly into the fragment.
- For playlist editing in Library, a dialog-hosted RecyclerView with `ItemTouchHelper` is a lower-risk first reorder UI than trying to retrofit drag-drop directly into the main screen rail.
- For chip-based tag dialogs, keep helper APIs typed to `MutableSet<String>` instead of a concrete `LinkedHashSet` so Gradle does not fail when suggestion/render callbacks pass the same mutable selection through different set views.
- When `LibraryFragment` approaches the 300-line guardrail, extract filter composition and chip rendering into a dedicated helper before adding another filter bar, otherwise simple UI additions quickly turn into layout/state bloat.
