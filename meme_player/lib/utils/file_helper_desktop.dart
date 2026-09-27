import 'dart:io';
import 'package:file_picker/file_picker.dart';

String createBlobUrl(PlatformFile file) {
  return file.path ?? '';
}

Future<String> readSubtitleText(PlatformFile file) async {
  if (file.path != null) {
    return File(file.path!).readAsString();
  }
  return '';
}

Future<List<PlatformFile>?> pickDirectoryFiles() async {
  return null;
}
