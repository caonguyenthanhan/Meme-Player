import 'package:shared_preferences/shared_preferences.dart';

class LinkService {
  static const String _savedLinksKey = 'saved_links';

  Future<List<String>> getSavedLinks() async {
    final prefs = await SharedPreferences.getInstance();
    return prefs.getStringList(_savedLinksKey) ?? <String>[];
    }

  Future<void> addLink(String link) async {
    final prefs = await SharedPreferences.getInstance();
    final List<String> links = prefs.getStringList(_savedLinksKey) ?? <String>[];
    if (!links.contains(link)) {
      links.add(link);
      await prefs.setStringList(_savedLinksKey, links);
    }
  }

  Future<void> removeLink(String link) async {
    final prefs = await SharedPreferences.getInstance();
    final List<String> links = prefs.getStringList(_savedLinksKey) ?? <String>[];
    links.remove(link);
    await prefs.setStringList(_savedLinksKey, links);
  }
}
