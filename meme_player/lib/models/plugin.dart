import 'package:flutter/material.dart';

/// Định nghĩa một plugin cho Meme Player
class Plugin extends ChangeNotifier {
  /// ID duy nhất của plugin
  final String id;
  
  /// Tên hiển thị của plugin
  final String name;
  
  /// Mô tả về chức năng của plugin
  final String description;
  
  /// Phiên bản của plugin
  final String version;
  
  /// Tác giả của plugin
  final String author;
  
  /// Icon hiển thị cho plugin
  final IconData icon;
  
  /// Trạng thái kích hoạt của plugin
  bool isEnabled;
  
  /// Thứ tự ưu tiên của plugin (số càng nhỏ càng ưu tiên cao)
  final int priority;
  
  /// Loại plugin (video, audio, subtitle, ui, system)
  final PluginType type;
  
  Plugin({
    required this.id,
    required this.name,
    required this.description,
    required this.version,
    required this.author,
    required this.icon,
    required this.type,
    this.isEnabled = false,
    this.priority = 100,
  });

  /// Hàm xử lý khi plugin được kích hoạt
  Future<void> onActivate() async {}
  
  /// Hàm xử lý khi plugin bị vô hiệu hóa
  Future<void> onDeactivate() async {}
  
  /// Widget cấu hình cho plugin (nếu có)
  Widget? configWidget(BuildContext context) => null;
  
  /// Kích hoạt plugin
  void activate() {
    isEnabled = true;
    onActivate();
  }
  
  /// Vô hiệu hóa plugin
  void deactivate() {
    isEnabled = false;
    onDeactivate();
  }
  
  /// Chuyển đổi trạng thái kích hoạt của plugin
  void toggle() {
    if (isEnabled) {
      deactivate();
    } else {
      activate();
    }
  }
  
  /// Tạo một bản sao của plugin với các thuộc tính được cập nhật
  Plugin copyWith({
    String? id,
    String? name,
    String? description,
    String? version,
    String? author,
    IconData? icon,
    bool? isEnabled,
    int? priority,
    PluginType? type,
  }) {
    return Plugin(
      id: id ?? this.id,
      name: name ?? this.name,
      description: description ?? this.description,
      version: version ?? this.version,
      author: author ?? this.author,
      icon: icon ?? this.icon,
      isEnabled: isEnabled ?? this.isEnabled,
      priority: priority ?? this.priority,
      type: type ?? this.type,
    );
  }
}

/// Các loại plugin được hỗ trợ
enum PluginType {
  /// Plugin xử lý video
  video,
  
  /// Plugin xử lý audio
  audio,
  
  /// Plugin xử lý phụ đề
  subtitle,
  
  /// Plugin tùy chỉnh giao diện
  ui,
  
  /// Plugin hệ thống
  system,
}