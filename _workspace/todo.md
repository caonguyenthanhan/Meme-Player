# TODO - Nâng cấp Meme Player (Android Native)

> Phiên bản mục tiêu: 1.5.0 → 1.6.0 (versionCode 7 → 8)
> Codebase: `mobile_app/` (Kotlin + Media3/ExoPlayer). KHÔNG có iOS — bỏ phần iOS theo quyết định.
> Quyết định đã chốt: Chỉ Android | Dịch = ML Kit on-device | Lưu trữ Playlist/Tag = Room/SQLite | Giai đoạn hiện tại: triển khai incremental theo TODO + cập nhật bộ nhớ sau mỗi đợt.

---

## NGUYÊN TẮC CHUNG
- Clean code, tách mock data, không hard-code (đọc config khi cần).
- Reusable code → đặt vào `core_lib/` và index vào `01_module_registry.md`.
- UI/End-user = English; commit & debug = Vietnamese.
- Chỉ build APK, KHÔNG tự chạy/test app trên thiết bị.
- Mỗi file > 300 dòng → dừng, đề xuất tách module trước khi viết tiếp.

---

## NHÓM 1 — KHÓA MÀN HÌNH (Screen Lock) [Ưu tiên 1]
**Mục tiêu đo lường:** Nút ổ khóa hiển thị trên player; khi khóa chặn mọi chạm trừ thao tác mở khóa; có animation bật/tắt; hiển thị đúng trên 16:9 / 18:9 / 20:9.

- [x] 1.1 Thêm drawable `ic_lock.xml` + `ic_lock_open.xml` (res/drawable).
- [x] 1.2 Thêm overlay `FrameLayout` trong suốt phủ PlayerView trong layout player (chặn touch khi khóa).
- [x] 1.3 Thêm FAB/ImageButton ổ khóa, neo mép phải-giữa (không che vùng trung tâm video), margin theo dp.
- [x] 1.4 State `isLocked` trong VideoPlayerActivity: khi khóa → ẩn controls, vô hiệu GestureDetector + ScaleGestureDetector, overlay nuốt MotionEvent.
- [x] 1.5 Mở khóa = double-tap lên icon ổ khóa (đã chốt cử chỉ này — ít nhầm).
- [x] 1.6 Animation bật/tắt bằng ViewPropertyAnimator (alpha/scale) + Snackbar gợi ý trạng thái.
- [x] 1.7 Kiểm tra responsive 3 tỉ lệ màn hình (visual review, không chạy app).

**File ảnh hưởng:** `VideoPlayerActivity.kt`, layout player, `res/drawable/`, `res/values/strings.xml`.

---

## NHÓM 5 — TAGGING & PLAYLISTS [Ưu tiên 2 — nền tảng dữ liệu]
**Mục tiêu đo lường:** Tạo không giới hạn playlist; thêm/xóa/sắp xếp video; gán nhiều tag/video; lọc & tìm full-text tiếng Việt có dấu; lưu cục bộ + export/import JSON.

- [x] 5.1 Thêm dependency `androidx.room` (runtime, ktx, compiler) vào `libs.versions.toml` + `build.gradle.kts`.
- [x] 5.2 Thiết kế schema Room: entity `PlaylistEntity`, `PlaylistItemEntity` (ordered), `VideoTagEntity` (many-to-many), DAO + Database.
- [x] 5.3 Nâng cấp model `Playlist.kt` (id, name, createdAt, items) thay cho data class rỗng hiện tại.
- [x] 5.4 FTS4 cho tìm full-text; chuẩn hóa Unicode (NFC) để hỗ trợ tiếng Việt có dấu. (Đã tách Room playlist thành entities/dao/database/repository, thêm `playlist_search` FTS4 + migration/backfill và query FTS cho playlist search.)
- [x] 5.5 Repository layer (core_lib/playlist) bọc DAO → index vào `01_module_registry.md`.
- [x] 5.6 UI Playlist: tạo/sửa/xóa, kéo-thả sắp xếp (ItemTouchHelper) — thay/ghép vào LibraryFragment. (Đã có create/list/open/edit/rename/delete playlist, remove item và drag-drop reorder trong playlist editor dialog.)
- [x] 5.7 UI Tagging: chip nhập nhiều tag cho video; gợi ý tag đã có. (Đã có chip-input editor thật trong dialog tag của Library, hỗ trợ thêm/xóa nhiều tag và gợi ý tag đã lưu dưới dạng chips.)
- [x] 5.8 UI Lọc/Tìm: theo tag, tên playlist, thời gian thêm, tên file; ô search full-text. (Đã có ô search theo tên playlist/video + tag filter chips + time filter chips trong Library; playlist search đã chạy qua FTS4.)
- [x] 5.9 Sao lưu/khôi phục: export/import JSON qua Storage Access Framework (chuyển thiết bị).
- [ ] 5.10 Migration: chuyển dữ liệu playlist cũ (nếu có trong SharedPreferences) sang Room. (Đã audit codebase hiện tại: mới thấy prefs cho settings/autoplay/history, chưa thấy payload playlist/tag legacy cụ thể để migrate nên chưa thể viết bootstrap migration an toàn.)

**File ảnh hưởng:** `models/Playlist.kt`, `core_lib/playlist/*`, `LibraryFragment.kt`, adapters mới, `build.gradle.kts`, `libs.versions.toml`.

---

## NHÓM 2 — NÂNG CẤP AUTO-SUBTITLE [Ưu tiên 3 — chia 2 pha]
**Mục tiêu đo lường:** Giữ switch autoSubtitle; tùy chỉnh màu chữ/nền + opacity + font size + stroke; delay bước 100ms lưu riêng từng video; dịch real-time ≥10 ngôn ngữ, độ trễ <200ms.

### Pha 2A — Tùy chỉnh giao diện + delay (rủi ro thấp)
- [x] 2.1 Mở rộng `SubtitlePreferencesService` thêm: textColor, backgroundColor, backgroundOpacity, fontSize, strokeColor, strokeWidth.
- [x] 2.2 Render phụ đề có stroke (SpannableString hoặc custom TextView vẽ viền) trong VideoPlayerActivity.
- [x] 2.3 UI tùy chỉnh + preview trực tiếp trong `DefaultSubtitleSettingsActivity` / BottomSheet.
- [x] 2.4 Subtitle delay: offset ms cộng vào mốc thời gian khi tra `subtitleMap` theo currentPosition.
- [x] 2.5 UI nút +100ms / -100ms + hiển thị giá trị hiện tại.
- [x] 2.6 Lưu delay theo video; tự nạp lại khi mở video.

### Pha 2B — Dịch real-time (ML Kit on-device)
- [x] 2.7 Thêm dependency ML Kit Translate (`com.google.mlkit:translate`) và Language Identification cho nhận diện ngôn ngữ nguồn.
- [x] 2.8 Dropdown chọn ngôn ngữ đích (≥10 ngôn ngữ phổ biến) + tải model offline lần đầu.
- [x] 2.9 Dịch dòng phụ đề hiện tại + prefetch dòng kế tiếp để đạt độ trễ thấp (<200ms).
- [x] 2.10 Cache bản dịch theo phiên; fallback hiển thị nguyên gốc nếu model chưa sẵn sàng.

**File ảnh hưởng:** `SubtitlePreferencesService.kt`, `DefaultSubtitlePreferencesService.kt`, `DefaultSubtitleSettingsActivity.kt`, `VideoPlayerActivity.kt`, `SettingsFragment.kt`, gradle deps.

---

## NHÓM 3 — NETWORK STREAMING [Ưu tiên 4]
**Mục tiêu đo lường:** Nhập/dán URL phát .m3u8/.mp4/.webm/.avi; validate + báo lỗi chi tiết; cache + adaptive; lưu lịch sử URL.

- [x] 3.1 Thêm dependency `media3-exoplayer-hls` (+ dash nếu cần) vào gradle.
- [x] 3.2 UI nhập URL + nút Phát + nút dán clipboard trên HomeFragment.
- [x] 3.3 Validate URL: scheme https (ưu tiên), kiểm tra đuôi định dạng, regex chống ký tự lạ, chặn scheme nguy hiểm.
- [x] 3.4 Tích hợp ExoPlayer phát: HLS (.m3u8), progressive (.mp4/.webm). Ghi chú giới hạn .avi (codec hạn chế).
- [x] 3.5 Báo lỗi chi tiết: timeout mạng / format không hỗ trợ / 403 / không kết nối.
- [x] 3.6 Cache buffer bằng `SimpleCache` (Media3) + buffering indicator; HLS tự adaptive bitrate.
- [x] 3.7 Lịch sử URL (SharedPreferences service riêng) + truy cập lại nhanh từ Home.

**File ảnh hưởng:** `HomeFragment.kt`, `VideoPlayerActivity.kt`, service/util streaming mới (core_lib), gradle deps, AndroidManifest (cân nhắc cleartext — mặc định CHỈ https).

---

## NHÓM 4 — PHÁT NỀN (Background Audio) [Ưu tiên 5 — rủi ro kiến trúc cao nhất]
**Mục tiêu đo lường:** Tùy chọn "Audio only"; phát tiếp khi tắt màn hình/chạy nền; điều khiển ở màn khóa + notification; tối ưu pin; tuân thủ chính sách Google Play.

- [x] 4.1 Thêm quyền `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MEDIA_PLAYBACK` vào Manifest.
- [x] 4.2 Tạo `PlaybackService` (Media3 MediaSessionService) host ExoPlayer + MediaSession.
- [ ] 4.3 Notification media style: play/pause/next/prev + hiển thị ở lock screen. (Đã có MediaSessionService handoff nền cho audio-only; chưa xác nhận hành vi notification thực tế trên thiết bị và chưa tùy biến controls riêng.)
- [ ] 4.4 Chuyển vòng đời player từ Activity-owned → Service-owned (hoặc bind) để audio không dừng khi onStop. Giữ tương thích PiP. (Đã có handoff sang service khi audio-only + app đi nền; chưa chuyển full-time ownership/bind cho toàn player và chưa chốt tương thích PiP trong kiến trúc mới.)
- [x] 4.5 Tùy chọn "Chỉ phát âm thanh" trong Settings: ẩn surface video, giữ audio.
- [ ] 4.6 Tối ưu pin: release video decoder khi audio-only; xử lý audio focus đúng (AudioManager). (Service background đã bật AudioAttributes + audio focus/noisy handling; phần release video decoder, giảm giữ tài nguyên và tối ưu pin sâu vẫn còn.)
- [x] 4.7 Đăng ký service trong Manifest (foregroundServiceType="mediaPlayback").

**File ảnh hưởng:** `AndroidManifest.xml`, service mới `PlaybackService.kt`, `VideoPlayerActivity.kt`, `SettingsFragment.kt`.

---

## NHÓM 6 — TỐI ƯU UI/UX [Ưu tiên cao — nhiều việc độc lập, rủi ro thấp]
**Mục tiêu đo lường:** Giao diện thanh thoát, không trùng lặp nút; speed control thu gọn; List View mặc định cho browser; gỡ FAB Browse; Settings đồng nhất ngôn ngữ thiết kế.

### 6.1 Trình phát Video & Bộ điều khiển tốc độ
- [x] 6.1.1 Thay bảng tốc độ lớn hiện tại bằng nút văn bản nhỏ hiển thị giá trị (vd "1.0x") trên thanh điều khiển.
- [x] 6.1.2 Nhấn nút → mở BottomSheet/Popup chứa bảng tốc độ chi tiết (không chiếm toàn màn hình).
- [x] 6.1.3 Dùng preset chips mỏng gọn (0.5x/0.75x/1x/1.25x/1.5x/2x...) thay cụm nút rời rạc; loại bỏ nút trùng lặp.
- [x] 6.1.4 Slider tùy chỉnh tốc độ: tích hợp ánh xạ phi tuyến (logarithmic) để kéo mượt + chọn chính xác trên dải rộng.
- [x] 6.1.5 Tổ chức lại cụm Play/Pause/Tua theo hàng inline gọn hơn, giữ cơ chế auto-hide hiện có.
- [x] 6.1.R Refactor tốc độ phát: tách speed control khỏi `VideoPlayerActivity.kt` sang controller riêng + layout bottom sheet để giảm áp lực cho player activity.

### 6.2 Trang chủ & Thư viện
- [x] 6.2.1 Xóa hoàn toàn ExtendedFloatingActionButton `fab_browse` ("Browse") trong `fragment_home.xml` + gỡ binding trong `HomeFragment.kt` (trùng tab Thư viện ở Bottom Nav).
- [x] 6.2.2 Kiểm tra các luồng từng dùng FAB → chuyển sang tab Thư viện hoặc nút "Browse Videos" trong empty state (đã có).

### 6.3 Trình duyệt File Local
- [x] 6.3.1 Đổi chế độ mặc định Grid → List View trong `DirectoryBrowserActivity.kt` (`isGridView = false` mặc định) cho cả file nội bộ + USB.
- [x] 6.3.2 Layout item dạng list hiển thị đủ tên file dài (ellipsize end / 2 dòng), không cắt gọt.
- [x] 6.3.3 Nếu giữ tùy chọn Grid: trích xuất khung hình thực của video làm thumbnail (Glide + MediaMetadataRetriever / `thumbnail_service` đã có) thay icon thư mục lặp lại.
- [x] 6.3.4 Giữ nút chuyển đổi Grid/List để người dùng tự chọn; lưu lựa chọn vào SharedPreferences.

### 6.4 Màn hình Cài đặt
- [x] 6.4.1 Chuyển 2 Button lớn "Xóa cache" + "Hướng dẫn sử dụng" thành mục danh sách có icon (giống bố cục card "Plugins") trong `fragment_settings.xml`.
- [x] 6.4.2 Thêm icon phù hợp (ic_storage cho cache, ic mới cho user guide); dùng layout row icon + text + chevron.
- [x] 6.4.3 Cập nhật binding tương ứng trong `SettingsFragment.kt` (đổi từ Button sang row clickable).
- [x] 6.4.4 Cân bằng visual weight: thống nhất MaterialCardView + row style cho toàn màn hình Settings.

**File ảnh hưởng:** `activity_video_player.xml`, `VideoPlayerActivity.kt`, `fragment_home.xml`, `HomeFragment.kt`, `DirectoryBrowserActivity.kt`, `VideoFileAdapter.kt`, `item_file.xml`, `fragment_settings.xml`, `SettingsFragment.kt`, `res/drawable/`.

---

## HẠ TẦNG CHUNG & PHÁT HÀNH
- [ ] C1 Cập nhật versionCode 7→8, versionName 1.5.0→1.6.0 trong `build.gradle.kts`. (Chưa làm vì chưa chốt đủ scope release còn mở ở Nhóm 4/5.)
- [ ] C2 Ghi changelog ý nghĩa bản cập nhật vào `mobile_app/CHANGELOG.md` (chuẩn quốc tế Keep a Changelog). (Chưa làm vì đang đợi chốt scope release 1.6.0.)
- [x] C3 Cập nhật `00_logic.md` (logic mới) + `01_module_registry.md` (module mới trong core_lib).
- [ ] C4 Kiểm thử tương thích Android 10+ (minSdk 24 đã phủ); chú ý scoped storage 11+. (Đã có `androidTest` smoke e2e scaffold cho Home/Library/Settings và build `assembleDebugAndroidTest` pass; chưa chạy trên emulator/device và chưa xác nhận scoped storage trên Android 11+.)
- [ ] C5 Build APK cuối bằng PowerShell script hiện có (`auto_build_apk.ps1`).

---

## RỦI RO & GHI CHÚ
- iOS/App Store: KHÔNG áp dụng (không có codebase iOS). Nếu cần iOS → phải port Flutter (kế hoạch riêng, khối lượng rất lớn).
- Nhóm 4 đụng vòng đời player nhiều nhất → làm cuối, test kỹ leak/tương thích PiP.
- .avi streaming: ExoPlayer hỗ trợ hạn chế, có thể không phát được mọi codec.
- Dịch <200ms: ML Kit on-device khả thi nhờ offline + prefetch; lần đầu cần tải model.

---

## TRẠNG THÁI
- [x] Khảo sát codebase + chốt quyết định kiến trúc.
- [x] Lập kế hoạch chi tiết (file này).
- [x] Thực thi đợt 1 UI/UX: gỡ FAB Browse, chuyển browser sang List View mặc định, lưu tùy chọn Grid/List, chuẩn hóa Settings thành row có icon.
- [x] Thực thi đợt 2 UI/UX: refactor speed control sang `PlaybackSpeedBottomSheetController`, thay panel lớn bằng nút tốc độ thu gọn + bottom sheet preset/non-linear slider.
- [x] Thực thi đợt 3 UI/UX: nén cụm quick seek/transport thành một hàng inline cuộn ngang để giảm độ nặng của bottom deck player.
- [x] Thực thi đợt 4 UI/UX: dùng thumbnail video thật khi người dùng chuyển Directory Browser sang Grid View.
- [x] Thực thi đợt 5 Player UX: thêm Screen Lock với overlay chặn touch, nút lock nổi và double-tap unlock.
- [x] Thực thi Nhóm 2 Pha 2A: thêm stroke cho phụ đề, editor preview mở rộng, và subtitle delay lưu theo từng video.
- [x] Thực thi Nhóm 2 Pha 2B: thêm dịch phụ đề real-time bằng ML Kit, chọn ngôn ngữ đích, cache theo phiên và prefetch dòng kế tiếp.
- [x] Build xác nhận: `mobile_app\\gradlew.bat assembleDebug` thành công.
- [x] Build xác nhận: `mobile_app\\gradlew.bat assembleDebugAndroidTest` thành công cho e2e smoke scaffold.
- [ ] Chưa thực hiện xong: Nhóm 4 phần notification controls riêng + full service-owned/bind playback + tối ưu pin sâu; Nhóm 5 phần migration dữ liệu cũ; phần phát hành còn version bump, changelog, kiểm thử Android 10+ thực máy/emulator và build APK cuối.
