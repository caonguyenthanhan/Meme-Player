import 'dart:io';
import 'package:flutter/foundation.dart';
import 'package:path/path.dart' as path;
import 'package:subtitle/subtitle.dart' as sub;

class SubtitleService {
  // Singleton pattern
  static final SubtitleService _instance = SubtitleService._internal();
  factory SubtitleService() => _instance;
  SubtitleService._internal();

  // Lưu trữ các phụ đề đã tải
  final Map<String, List<sub.Subtitle>> _loadedSubtitles = {};

  // Tải phụ đề từ chuỗi text (dùng cho Web)
  Future<List<sub.Subtitle>?> loadSubtitleFromString(String key, String content) async {
    if (_loadedSubtitles.containsKey(key)) {
      return _loadedSubtitles[key];
    }
    try {
      final controller = sub.SubtitleController(
        provider: sub.SubtitleProvider.fromString(
          data: content,
          type: sub.SubtitleType.srt,
        ),
      );
      await controller.initial();
      _loadedSubtitles[key] = controller.subtitles;
      return controller.subtitles;
    } catch (e) {
      debugPrint('Lỗi khi tải phụ đề từ chuỗi: $e');
      return null;
    }
  }

  // Tải phụ đề từ tệp
  Future<List<sub.Subtitle>?> loadSubtitleFromFile(String subtitlePath) async {
    if (_loadedSubtitles.containsKey(subtitlePath)) {
      return _loadedSubtitles[subtitlePath];
    }

    if (kIsWeb) {
      debugPrint('Không thể tải tệp trực tiếp từ đường dẫn trên Web: $subtitlePath');
      return null;
    }

    try {
      final subtitleFile = File(subtitlePath);
      if (!await subtitleFile.exists()) {
        debugPrint('Tệp phụ đề không tồn tại: $subtitlePath');
        return null;
      }

      final controller = sub.SubtitleController(
        provider: sub.SubtitleProvider.fromFile(subtitleFile),
      );
      await controller.initial();
      _loadedSubtitles[subtitlePath] = controller.subtitles;
      return controller.subtitles;
    } catch (e) {
      debugPrint('Lỗi khi tải phụ đề: $e');
      return null;
    }
  }

  // Lấy phụ đề cho vị trí hiện tại
  String? getSubtitleTextAtPosition(String subtitlePath, Duration position, double playbackSpeed) {
    if (!_loadedSubtitles.containsKey(subtitlePath)) {
      return null;
    }

    // Điều chỉnh vị trí dựa trên tốc độ phát lại
    final adjustedPosition = Duration(milliseconds: (position.inMilliseconds / playbackSpeed).round());

    // Tìm phụ đề phù hợp với vị trí hiện tại
    for (final subtitle in _loadedSubtitles[subtitlePath]!) {
      if (subtitle.start <= adjustedPosition && adjustedPosition <= subtitle.end) {
        return subtitle.data;
      }
    }

    return null;
  }

  // Xóa phụ đề đã tải
  void clearLoadedSubtitles() {
    _loadedSubtitles.clear();
  }

  // Xóa phụ đề cụ thể
  void removeSubtitle(String subtitlePath) {
    _loadedSubtitles.remove(subtitlePath);
  }
}
