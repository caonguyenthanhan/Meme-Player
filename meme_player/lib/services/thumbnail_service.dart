import 'dart:typed_data';
import 'package:flutter/foundation.dart';
import 'package:video_thumbnail/video_thumbnail.dart';

class ThumbnailService {
  static final Map<String, Map<int, Uint8List>> _cache = {};

  static Future<Uint8List?> getThumbnail(
    String path,
    Duration position,
  ) async {
    if (kIsWeb) {
      return null;
    }
    
    final seconds = position.inSeconds;
    final fileCache = _cache.putIfAbsent(path, () => <int, Uint8List>{});
    final existing = fileCache[seconds];
    if (existing != null) {
      return existing;
    }
    final data = await VideoThumbnail.thumbnailData(
      video: path,
      timeMs: position.inMilliseconds,
      imageFormat: ImageFormat.PNG,
      quality: 75,
    );
    if (data != null) {
      fileCache[seconds] = data;
    }
    return data;
  }
}
