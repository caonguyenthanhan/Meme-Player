import 'package:flutter/material.dart';
import '../models/plugin.dart';
import '../models/media_file.dart';
import '../models/app_settings.dart';
import 'package:provider/provider.dart';
import 'package:shared_preferences/shared_preferences.dart';

class DarkThemePlugin extends Plugin {
  DarkThemePlugin()
      : super(
          id: 'dark_theme',
          name: 'Giao diện tối',
          description: 'Áp dụng giao diện tối cho toàn bộ ứng dụng',
          version: '1.0.0',
          author: 'Meme Player Team',
          icon: Icons.dark_mode,
          type: PluginType.ui,
          priority: 1,
          onActivate: () async {
            final prefs = await SharedPreferences.getInstance();
            final previousDarkMode = prefs.getBool('darkMode');
            await prefs.setBool(
              'dark_theme_plugin_prev_dark_mode',
              previousDarkMode ?? false,
            );
            if (AppSettings.instance != null) {
              AppSettings.instance!.darkMode = true;
            } else {
              await prefs.setBool('darkMode', true);
            }
          },
          onDeactivate: () async {
            final prefs = await SharedPreferences.getInstance();
            final previousDarkMode =
                prefs.getBool('dark_theme_plugin_prev_dark_mode');
            if (previousDarkMode != null) {
              if (AppSettings.instance != null) {
                AppSettings.instance!.darkMode = previousDarkMode;
              } else {
                await prefs.setBool('darkMode', previousDarkMode);
              }
            }
            await prefs.remove('dark_theme_plugin_prev_dark_mode');
          },
          configWidget: (context) {
            final appSettings = Provider.of<AppSettings>(context);
            return Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                const Text(
                  'Tùy chỉnh giao diện tối:',
                  style: TextStyle(fontWeight: FontWeight.bold, fontSize: 16),
                ),
                const SizedBox(height: 16),
                SwitchListTile(
                  title: const Text('Tự động chuyển theo thời gian'),
                  subtitle: const Text(
                      'Bật giao diện tối vào buổi tối (18:00 - 6:00)'),
                  value: false,
                  onChanged: (value) {},
                ),
                ListTile(
                  title: const Text('Độ tối của giao diện'),
                  subtitle: Slider(
                    value: 0.7,
                    min: 0.0,
                    max: 1.0,
                    divisions: 10,
                    label: 'Độ tối: ${(0.7 * 100).toStringAsFixed(0)}%',
                    onChanged: (value) {},
                  ),
                ),
                Center(
                  child: ElevatedButton(
                    onPressed: () {
                      appSettings.darkMode = true;
                      ScaffoldMessenger.of(context).showSnackBar(
                        const SnackBar(
                            content: Text('Đã áp dụng giao diện tối')),
                      );
                    },
                    child: const Text('Áp dụng ngay'),
                  ),
                ),
              ],
            );
          },
        );

  Future<MediaFile> processVideo(MediaFile mediaFile) async {
    return mediaFile;
  }
}
