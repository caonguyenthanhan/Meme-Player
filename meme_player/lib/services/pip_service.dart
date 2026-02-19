import 'dart:io';
import 'package:flutter/services.dart';

class PipService {
  static const MethodChannel _channel = MethodChannel('meme_player/pip');

  static Future<void> enterPipMode() async {
    if (!Platform.isAndroid) {
      return;
    }
    try {
      await _channel.invokeMethod('enterPip');
    } on MissingPluginException {
      return;
    }
  }
}
