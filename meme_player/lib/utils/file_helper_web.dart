import 'dart:html' as html;
import 'dart:convert';
import 'dart:async';
import 'package:file_picker/file_picker.dart';

String createBlobUrl(PlatformFile file) {
  if (file.bytes != null) {
    final blob = html.Blob([file.bytes!]);
    return html.Url.createObjectUrlFromBlob(blob);
  }
  return '';
}

Future<String> readSubtitleText(PlatformFile file) async {
  if (file.bytes != null) {
    try {
      return utf8.decode(file.bytes!);
    } catch (_) {
      // Fallback if utf8 decoding fails
      return String.fromCharCodes(file.bytes!);
    }
  }
  return '';
}

Future<List<PlatformFile>?> pickDirectoryFiles() async {
  final completer = Completer<List<PlatformFile>?>();
  
  final html.FileUploadInputElement input = html.FileUploadInputElement()
    ..multiple = true;
  
  // Thiết lập các thuộc tính để trình duyệt mở hộp thoại chọn THƯ MỤC
  input.setAttribute('webkitdirectory', 'true');
  input.setAttribute('directory', 'true');
  
  input.onChange.listen((event) {
    final files = input.files;
    if (files == null || files.isEmpty) {
      completer.complete(null);
      return;
    }
    
    final platformFiles = <PlatformFile>[];
    for (final file in files) {
      // Tạo Blob URL trực tiếp từ đối tượng html.File mà không nạp toàn bộ bytes
      final blobUrl = html.Url.createObjectUrlFromBlob(file);
      
      platformFiles.add(PlatformFile(
        name: file.name,
        size: file.size,
        path: blobUrl, // Lưu URL Blob vào trường path
      ));
    }
    completer.complete(platformFiles);
  });
  
  html.window.onFocus.first.then((_) async {
    await Future.delayed(const Duration(milliseconds: 500));
    if (!completer.isCompleted) {
      completer.complete(null);
    }
  });
  
  input.click();
  return completer.future;
}
