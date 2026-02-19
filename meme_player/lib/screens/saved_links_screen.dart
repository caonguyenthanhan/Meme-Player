import 'package:flutter/material.dart';
import 'package:url_launcher/url_launcher.dart';
import '../services/link_service.dart';

class SavedLinksScreen extends StatefulWidget {
  const SavedLinksScreen({super.key});

  @override
  State<SavedLinksScreen> createState() => _SavedLinksScreenState();
}

class _SavedLinksScreenState extends State<SavedLinksScreen> {
  final LinkService _linkService = LinkService();
  final List<String> _links = <String>[];
  bool _isLoading = false;

  @override
  void initState() {
    super.initState();
    _loadLinks();
  }

  Future<void> _loadLinks() async {
    setState(() {
      _isLoading = true;
    });
    final links = await _linkService.getSavedLinks();
    setState(() {
      _links
        ..clear()
        ..addAll(links);
      _isLoading = false;
    });
  }

  Future<void> _openLink(String link) async {
    final uri = Uri.tryParse(link);
    if (uri == null) {
      return;
    }
    await launchUrl(uri);
  }

  Future<void> _removeLink(String link) async {
    await _linkService.removeLink(link);
    await _loadLinks();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('Liên kết đã lưu'),
      ),
      body: _isLoading
          ? const Center(child: CircularProgressIndicator())
          : _links.isEmpty
              ? const Center(child: Text('Chưa có liên kết nào được lưu'))
              : ListView.builder(
                  itemCount: _links.length,
                  itemBuilder: (context, index) {
                    final link = _links[index];
                    return ListTile(
                      title: Text(
                        link,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                      ),
                      onTap: () => _openLink(link),
                      trailing: IconButton(
                        icon: const Icon(Icons.delete),
                        onPressed: () => _removeLink(link),
                      ),
                    );
                  },
                ),
    );
  }
}
