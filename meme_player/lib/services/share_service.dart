import 'package:flutter/services.dart';

class ShareService {
  static const MethodChannel _channel = MethodChannel('meme_player/share');

  static Future<String?> getInitialSharedText() async {
    try {
      final result = await _channel.invokeMethod<String>('getInitialSharedText');
      return result;
    } on MissingPluginException {
      return null;
    }
  }
}
