# Changelog

All notable changes to this project will be documented in this file.

The format is based on Keep a Changelog, and this project adheres to Semantic Versioning.

## [1.3.2] - 2026-04-12

### Added
- Công cụ phát ngẫu nhiên 1 video từ thư mục gốc (hỗ trợ thư mục con).
- Nút “Phát ngẫu nhiên” tại Trang chủ và menu tại màn hình Duyệt thư mục.

### Fixed
- “Video tiếp theo” khi video kết thúc: tự tìm video kế tiếp trong cùng thư mục và phát (có wrap về đầu danh sách).

### Changed
- Ràng buộc coroutine theo vòng đời Fragment để tránh leak.

