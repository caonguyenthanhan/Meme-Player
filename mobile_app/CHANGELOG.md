# Changelog

All notable changes to this project will be documented in this file.

The format is based on Keep a Changelog, and this project adheres to Semantic Versioning.

## [1.11.0] - 2026-12-06

### Added
- **Smart Random (Non-Repeating Discovery Engine):** Theo dõi các video đã xem theo từng nguồn/thư mục (`DiscoverySessionManager`), phát ngẫu nhiên không lặp lại trong toàn bộ chu kỳ, hiển thị tiến độ khám phá trên thanh meta của Player và tránh lặp lại ngay video cuối cùng khi sang chu kỳ mới.
- **Hold to Slow & Hold to Boost:** Nhấn giữ vùng trung tâm 40% màn hình (`≥ 250ms`) để tạm giảm tốc về `1x` khi đang xem `> 1x` (**Hold to Slow**) hoặc tạm tăng tốc `2.5x` khi đang xem `≤ 1x` (**Hold to Boost**), nhả tay để khôi phục chính xác tốc độ cũ mà không kích hoạt nhầm tap.
- **Quick Speed Toggle & Speed Memory:** Nhấn giữ nút tốc độ `1x` (hoặc phím `Q`) để đảo nhanh giữa 2 tốc độ yêu thích; tùy chọn ghi nhớ tốc độ giữa các video trong Cài đặt.
- **Seek Undo:** Lưu lịch sử các bước nhảy lớn (`SeekHistoryTracker`, tối đa 20 mốc) để quay lại vị trí trước khi tua qua phím `Z` hoặc nút `Undo` trong thanh Precision Tools.
- **Random Position:** Tự động nhảy vào đoạn an toàn `10%–85%` khi mở video mới (tùy chọn trong Cài đặt) và nhảy tức thì bằng phím `R` hoặc More Menu (`Random Jump`).
- **Minimal Explorer Mode:** Chế độ khám phá tối giản (`E` / More Menu → `Minimal Mode`) ẩn các nút phụ (`Pin`, `Playlist`, `Prev/Next`, `Markers`, `Precision Tools`, `Screen Lock`) nhưng giữ nguyên đầy đủ các năng lực cốt lõi: `Random` (kèm `Jump`, `Undo`, `Exit`), `Speed`, `Play/Pause`, `Timeline` và đủ 6 nút tua `±10s`, `±1m`, `±10m`.
- **Touch Precision Tools:** Thanh công cụ bật/tắt gọn gàng cho cảm ứng gồm `A–B Loop`, `Frame Stepping` (`<F` / `F>`), `Single Frame Snapshot`, `Hold 2.5x` và `Undo` mà không nhồi thêm nút vào Playback Panel chính.
- **Canonical Feature Registry & Product Landing Page:** Khởi tạo [`docs/FEATURES.md`](../docs/FEATURES.md), đồng bộ lại `README.md` theo định vị *Personal Video Discovery Engine* kèm ảnh thật của ứng dụng và banner nhận diện Dark/Green.

### Changed
- **Home & Settings Cleanup:** Loại bỏ các nút chết trên thanh trên cùng của Home, bổ sung nút `Random Play` luôn hiển thị và `Browse Folders`; gỡ công tắc Dark Mode vô hiệu (khóa chuẩn Dark Theme); chuẩn hóa nhãn Cài đặt theo đúng hành vi thật (`Auto-load saved subtitles`, `Brightness swipe gesture`, `Volume swipe gesture`, `Remember playback speed`, `Start at random position`) và cập nhật Hướng dẫn sử dụng khớp `v1.11.0`.
- **Dormant Code Hygiene:** Dọn dẹp mã chết đã xác minh (`MediaStoreHelper.kt`, `top_menu.xml`, shortcut lỗi, ~247 dòng `findNext/PrevVideoUri` cũ, nút giả đổi tên không lưu file) và chuyển Flutter Desktop sang trạng thái *Experimental / Frozen*.

### Fixed
- **Random Folder & Browser:** Sửa `Set as Random Folder` lưu đúng thư mục con đang mở thay vì thư mục gốc; kết nối đầy đủ `btnPlayAll` và `btnPlayRandom` trong `DirectoryBrowserActivity`.
- **Home More Menu:** Kết nối thực tế menu 3 chấm trên Home (`Add to Playlist`, `Tags`, `Details`, `Delete Video` có đồng bộ xóa).
- **Default Subtitle Preferences:** Hợp nhất `DefaultSubtitleSettingsActivity` với `DefaultSubtitlePreferencesService` (`default_subtitle_prefs`), chuẩn hóa `sans-serif` và lưu `fontFamily` khi bật `Save as Default`.
- **Keyboard Shortcuts & Seek Performance:** Chuyển xử lý phím tắt sang `VideoPlayerActivity.dispatchKeyEvent()` để hoạt động ngay cả khi ẩn controls; khôi phục `SeekParameters.DEFAULT` sau khi dùng Frame Stepping.
- **Picture-in-Picture (PiP):** Giữ tỷ lệ khung hình video trong biên an toàn `[0.42..2.39]`, gắn `.setPackage(packageName)` cho `RemoteAction` (tương thích Android 14+ `RECEIVER_NOT_EXPORTED`), cập nhật icon Play/Pause trong PiP và ẩn `video_dimmer` khi vào PiP.
- **Data Integrity:** `exportJson()` bảo toàn cả tag độc lập ngoài playlist; `importJson()` kiểm tra payload hợp lệ trước khi ghi đè và hiển thị cảnh báo Dark Theme xác nhận trước khi Import; chuyển dọn cache `updates/` sang `Dispatchers.IO` và bổ sung `Clear history` cho Stream History.

## [1.10.1] - 2026-12-06

### Changed
- **Auto Update Verification Release:** Tăng phiên bản từ `1.10.0` (`versionCode = 14`) lên `1.10.1` (`versionCode = 15`) với cùng Signing Baseline (`786be84f...2b75`) để cô lập và kiểm chứng chu trình GitHub Auto Update end-to-end; không thay đổi tính năng hay logic ứng dụng.

## [1.10.0] - 2026-12-06 (Pending Owner Acceptance & Device QA)

### Added
- **GitHub Auto Update:** Kiểm tra bản phát hành ổn định từ GitHub Releases (`releases/latest`) tự động theo chu kỳ 12h khi mở app (`MainActivity`) và thủ công trong Cài đặt (`SettingsFragment`), hiển thị changelog và tiến độ tải. Chặn bản prerelease/draft, APK `-debug`, kiểm tra trùng khớp `packageName`, chống hạ phiên bản (downgrade) và đối chiếu chữ ký SHA-256 trước khi cài đặt qua `FileProvider`.
- **Delete Video:** Cho phép xóa video kèm hộp thoại xác nhận tại Library, Directory Browser (bao gồm thẻ SD/USB qua SAF khi có quyền ghi) và Player (ẩn đối với stream mạng). Hỗ trợ Android 10 `RecoverableSecurityException`, Android 11+ `MediaStore.createDeleteRequest`, đồng bộ xóa khỏi Room playlist/tags/FTS, `PlaybackHistoryService` và danh sách hiển thị.
- **Pin Player Panel:** Nút ghim/bỏ ghim (`btn_pin_controls`) ngay trên thanh điều khiển trình phát, lưu trạng thái qua `PlaybackModePreferences`, giữ bảng điều khiển không tự ẩn khi đang ghim trong khi vẫn ưu tiên Screen Lock và PiP.
- **Audio Pitch Control:** Tùy chọn bật/tắt giữ tông giọng (`pitch = 1.0` vs `pitch = speed`) trong bảng chọn tốc độ và Cài đặt (`switch_preserve_pitch`), áp dụng nhất quán khi đổi video, Hold `L` tăng tốc 2.5x và chuyển sang phát nền (`PlaybackService`).
- **Full-Height Brightness & Volume Gesture:** Vùng vuốt nửa trái (độ sáng) và nửa phải (âm lượng) phủ toàn bộ chiều cao khả dụng qua `PlayerGestureRootLayout` + `player_gesture_layer` tách riêng khỏi lớp zoom của `playerView`; neo giá trị ban đầu khi `ACTION_DOWN` và khóa mode đang thao tác để chống nhảy giá trị hay xung đột với seekbar, marker overlay, panel playlist và nút khóa màn hình.

### Changed
- **Final UI Refinement:** Nâng tương phản bảng điều khiển Player trên cả nền video sáng/tối và khi chỉnh độ sáng; chuẩn hóa bố cục responsive Portrait/Landscape với nút `Play/Pause` làm điểm nhấn trung tâm, hai nhóm tua lùi/tới cân đối (`<<10m..10m>>`), khử chồng lấn nút khóa màn hình và đưa badge tốc độ lên cùng hàng timeline; rút gọn Speed Panel thành lưới `2×5` cân đối với trạng thái Selected nổi bật; đổi tên thành `Preserve voice pitch` kèm mô tả chính xác (bỏ thuật ngữ anti-distortion); đồng bộ Dark Theme cho hộp thoại xóa (nút `Delete` cảnh báo đỏ, `Cancel` trung tính) và phân nhóm More Menu gọn nhẹ có vùng nguy hiểm tách biệt cho `Delete Video`.

### Fixed
- **Lifecycle & Background Playback:** Sửa race condition recycle bitmap khi export Meme Grid (kèm dismiss `currentAnnotationDialog` trước khi giải phóng bitmap); chặn lỗi chưa khởi tạo `lateinit` ở luồng GIF/`ACTION_SEND` (chuyển hiển thị GIF bằng Glide); xử lý `onNewIntent` (cả `ACTION_VIEW` và `ACTION_SEND` text/stream) và sửa lỗi tự đóng trên `singleTask` khi mở liên kết chia sẻ; hỗ trợ `onConfigurationChanged`; giữ vòng lặp subtitle/A-B Loop sống khi đồng bộ phát nền và hủy callback triệt để trong `onDestroy`; thay `stopService` bằng `PlaybackService.requestStop` (`buildStopIntent`) kèm khôi phục vị trí/tốc độ/pitch/queue khi tạo lại Activity từ nền; chặn handoff nền khi đang chờ dialog xác nhận xóa ở chế độ Audio-Only; thêm guard `Build.VERSION_CODES.Q` cho `MediaStore.RELATIVE_PATH` khi lưu snapshot/Meme Grid; chuẩn hóa multi-touch `ACTION_POINTER_DOWN`/`ACTION_POINTER_UP` tránh nhảy cử chỉ hoặc kích hoạt nhầm long-press.
- **UI Thread Performance & Refresh:** Đưa tác vụ nạp file phụ đề `.srt` (`SubtitleFileLoader`) và quét danh sách file/MediaStore/SAF trong `DirectoryBrowserActivity` sang `Dispatchers.IO`; chống race coroutine quét thư mục và cập nhật lại breadcrumb; đồng bộ làm mới Library/Home/Browser sau khi xóa video ở màn hình khác.
- **Auto Update & Delete Video Hardening (AI-r Review):** Xử lý hủy an toàn hộp thoại tiến độ `AppUpdateDialogHelper` bằng `NonCancellable` khi xoay màn hình/đổi tab, hỗ trợ nút Hủy download, kiểm tra `SigningInfo` tương thích khi xoay khóa (rotation) / đa chữ ký (`hasCompatibleSignerUpgrade`), và khôi phục APK/consent xóa video qua Recreation; chuẩn hóa alias URI (`file://`, đường dẫn thô, `MediaStore content://`, `filePath`) khi xóa và đồng bộ dừng `PlaybackService` nếu video đang phát nền bị xóa.
- **W1-04 Data Integrity & R8:** Bổ sung `-keep` trong `proguard-rules.pro` cho `SavedMoment`, `PlaylistBackupPayload`, `Playlist` và `PlaylistItem`; chuyển `GitHubReleaseParser` sang `com.google.gson.JsonParser`, bổ sung `GsonProguardCompatibilityTest`, `AppUpdateManagerTest` và regression tests (`17` suites, `106/106` unit tests đạt, `lintVitalRelease` & `minifyReleaseWithR8` thành công).

## [1.9.0] - 2026-08-02

### Removed
- Tính năng dịch phụ đề tự động (ML Kit Translate + Language ID). Lý do: chiếm ~60MB trong 74MB dung lượng app cho một tính năng ngách. Dữ liệu cài đặt phụ đề cũ của người dùng KHÔNG bị ảnh hưởng (Gson bỏ qua field `translationEnabled` không còn tồn tại).

### Changed
- Dung lượng AAB release giảm 21.05MB → 6.16MB; APK debug 79.8MB → 11.4MB.

### Fixed
- Cải thiện hiệu năng: `setMediaItem(item, position)` trước `prepare()` (bỏ buffer 2 lần khi xem tiếp), chỉ dựng cache datasource cho URI mạng, quét thư mục sang background + cache, guard teardown trong `onDestroy`, `clearHistory()` xoá hết key rác.

### Security
- Đã chuyển sang keystore release riêng và bật R8 minify cho bản release.

## [1.8.2] - 2026-06-30

### Fixed
- Khắc phục lỗi không quét được USB gắn ngoài (OTG) bằng cách luôn hiển thị shortcut Chọn thư mục USB (mở SAF) và USB đã cấp quyền trên màn hình chính, ngăn việc thẻ nhớ SD che khuất lối vào của USB.
- Thay thế hàm lấy đường dẫn volume qua reflection bằng API chính thức `StorageVolume.getDirectory()` trên Android 11+ (API 30+), tăng độ tin cậy và tránh bị hệ điều hành chặn.
- Cập nhật hộp thoại lựa chọn thiết bị lưu trữ ngoài để luôn cung cấp tùy chọn chọn thư mục qua SAF, cho phép cấp quyền lại hoặc chọn USB ngoài mọi lúc.

## [1.8.1] - 2026-06-21

### Fixed
- Sửa lỗi không hiển thị thông báo điều khiển phát nền (Background Media Notification) bằng cách xuất bản dịch vụ `PlaybackService` ra hệ thống (`exported="true"`). Điều này giúp tiến trình `SystemUI` của Android kết nối được với dịch vụ và hiển thị giao diện thông báo.
- Bổ sung hành động `android.intent.action.MEDIA_BUTTON` vào bộ lọc ý định của dịch vụ nhằm tiếp nhận các phím bấm vật lý từ tai nghe hoặc thiết bị Bluetooth.
- Thay đổi cơ chế khởi chạy từ `startForegroundService` sang `startService` để đồng bộ hoàn toàn với trình quản lý Foreground tự động của thư viện Google Media3.

## [1.8.0] - 2026-06-21

### Added
- Hỗ trợ quyền truy cập tất cả tệp (`MANAGE_EXTERNAL_STORAGE`) trên các thiết bị chạy Android 11+ nhằm cho phép quét và hiển thị video từ các thư mục ẩn đặc biệt như `.gl`, `.ntx`, hoặc các thư mục có tệp `.nomedia`.
- Thêm thuộc tính `requestLegacyExternalStorage="true"` trong Manifest nhằm hỗ trợ truy cập bộ nhớ ngoài trên các thiết bị Android 10.
- Tích hợp hộp thoại giải thích quyền và tự động chuyển hướng đến màn hình cài đặt của hệ thống.
- Bổ sung chuỗi tài nguyên ngôn ngữ tiếng Việt hỗ trợ hiển thị hộp thoại xin quyền All Files Access.

## [1.7.0] - 2026-06-21

### Added
- Tích hợp thông báo phát nền (Background Playback Notification) đầy đủ với các nút điều khiển: Phát/Tạm dừng (Play/Pause), Bài trước (Previous), Bài tiếp theo (Next), và Tắt nhanh (Stop).
- Hỗ trợ lưu và phục hồi toàn bộ danh sách phát (Playlist) trong nền thông qua `BackgroundPlaybackSnapshot`.
- Yêu cầu quyền gửi thông báo (`POST_NOTIFICATIONS`) khi khởi động ứng dụng trên Android 13+.
- Tự động mở lại đúng video đang phát khi nhấn vào thông báo phát nền.

### Changed
- Mở rộng chức năng phát nền cho tất cả chế độ (không còn bị giới hạn chỉ ở chế độ Audio Only).

## [1.6.0] - 2026-06-21

### Added
- Tích hợp nút **Shuffle** (Phát ngẫu nhiên) trực tiếp trên thanh công cụ của màn hình Duyệt thư mục.
- Hỗ trợ phát ngẫu nhiên đệ quy toàn bộ video trong thư mục hiện tại và các thư mục con.
- Hỗ trợ xáo trộn ngẫu nhiên trên toàn bộ các loại hình lưu trữ: Bộ nhớ trong, Thẻ nhớ SD, và thiết bị USB ngoại vi (qua Scoped Storage / SAF).

### Changed
- Cải thiện cơ chế phát ngẫu nhiên từ cấu hình: tự động xây dựng danh sách phát đã xáo trộn thay vì chỉ chọn phát một video đơn lẻ.
- Tối ưu hóa hiệu năng quét và lập chỉ mục cây thư mục bằng cách tận dụng dữ liệu bộ nhớ cache có sẵn thay vì quét lại đĩa cứng.

## [1.3.3] - 2026-06-15


### Fixed
- Nút xoay màn hình hoạt động ổn định, không bị ghi đè handler.
- PiP hoạt động ổn định, giữ tỷ lệ khung hình theo PlayerView.
- Mở màn hình chọn file phụ đề ổn định hơn (fallback OpenDocument/GetContent).
- Chỉnh kiểu chữ phụ đề áp dụng đúng (chuẩn hoá font family).
- Vị trí phụ đề tự căn theo chiều cao thanh điều khiển, tránh che nội dung.

### Changed
- Cụm điều khiển playback được đặt gần đáy màn hình thay vì ở giữa.

## [1.3.2] - 2026-04-12

### Added
- Công cụ phát ngẫu nhiên 1 video từ thư mục gốc (hỗ trợ thư mục con).
- Nút “Phát ngẫu nhiên” tại Trang chủ và menu tại màn hình Duyệt thư mục.

### Fixed
- “Video tiếp theo” khi video kết thúc: tự tìm video kế tiếp trong cùng thư mục và phát (có wrap về đầu danh sách).

### Changed
- Ràng buộc coroutine theo vòng đời Fragment để tránh leak.
