import 'package:flutter/material.dart';
import 'package:video_player/video_player.dart';
import 'package:chewie/chewie.dart';
import 'package:provider/provider.dart';
import 'dart:io';
import 'dart:ui';
import 'dart:async';
import '../models/media_file.dart';
import '../models/app_settings.dart';
import '../services/window_service.dart';
import '../services/thumbnail_service.dart';
import '../services/pip_service.dart';
import '../widgets/playback_speed_control.dart';
import '../widgets/subtitle_control.dart';
import '../widgets/preset_speed_buttons.dart';
import '../services/subtitle_service.dart';

class PlayerScreen extends StatefulWidget {
  final MediaFile mediaFile;
  final List<MediaFile>? playlist;
  final int? initialIndex;

  const PlayerScreen({super.key, required this.mediaFile, this.playlist, this.initialIndex});

  @override
  State<PlayerScreen> createState() => _PlayerScreenState();
}

class _PlayerScreenState extends State<PlayerScreen> {
  VideoPlayerController? _videoPlayerController;
  ChewieController? _chewieController;
  bool _isInitialized = false;
  bool _showControls = true;
  String? _errorMessage;
  Timer? _controlsHideTimer;
  final WindowService _windowService = WindowService();
  final SubtitleService _subtitleService = SubtitleService();
  String? _currentSubtitleText;
  late VoidCallback _positionListener;
  List<MediaFile>? _playlist;
  int _currentIndex = 0;
  Uint8List? _thumbnailBytes;
  double _previewPosition = 0;
  bool _showPreview = false;

  bool get _isGif =>
      !_currentMedia.isVideo && _currentMedia.extension.toLowerCase() == 'gif';

  MediaFile get _currentMedia => (_playlist != null && _playlist!.isNotEmpty)
      ? _playlist![_currentIndex]
      : widget.mediaFile;

  @override
  void initState() {
    super.initState();
    _playlist = widget.playlist;
    _currentIndex = widget.initialIndex ?? 0;
    _initializePlayer();
  }

  Future<void> _initializePlayer() async {
    try {
      final file = File(_currentMedia.path);
      if (!file.existsSync()) {
        setState(() {
          _errorMessage = 'Tệp không tồn tại: ${_currentMedia.path}';
        });
        return;
      }

      if (_isGif) {
        setState(() {
          _isInitialized = true;
        });
        return;
      }

      _videoPlayerController = VideoPlayerController.file(file);
      await _videoPlayerController!.initialize();

      // Load subtitles if present
      if (_currentMedia.subtitlePath != null) {
        await _subtitleService.loadSubtitleFromFile(_currentMedia.subtitlePath!);
      }

      // Get playback speed from settings
      final settings = Provider.of<AppSettings>(context, listen: false);
      
      _chewieController = ChewieController(
        videoPlayerController: _videoPlayerController!,
        autoPlay: true,
        looping: false,
        aspectRatio: _videoPlayerController!.value.aspectRatio,
        playbackSpeeds: [0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0],
        // Cần thiết lập tốc độ phát sau khi controller được khởi tạo
        // và đã được liên kết với VideoPlayerController.
        // Tham số playbackSpeed đã bị xóa khỏi constructor.
      );

      // Thiết lập tốc độ phát ban đầu từ cài đặt
      if (settings.playbackSpeed != 1.0) {
        await _chewieController!.setPlaybackSpeed(settings.playbackSpeed);
      }

      setState(() {
        _isInitialized = true;
      });

      _startHideControlsTimer();

      // Listen to position updates for subtitle rendering
      _positionListener = () {
        final position = _videoPlayerController!.value.position;
        // Lấy tốc độ phát từ VideoPlayerController, không phải ChewieController
        final speed = _videoPlayerController!.value.playbackSpeed;
        if (_currentMedia.subtitlePath != null) {
          final text = _subtitleService.getSubtitleTextAtPosition(
            _currentMedia.subtitlePath!,
            position,
            speed,
          );
          if (text != _currentSubtitleText) {
            setState(() {
              _currentSubtitleText = text;
            });
          }
        }
      };
      _videoPlayerController!.addListener(_positionListener);
    } catch (e) {
      setState(() {
        _errorMessage = 'Lỗi khi khởi tạo trình phát: $e';
      });
    }
  }

  void _startHideControlsTimer() {
    final settings = Provider.of<AppSettings>(context, listen: false);
    if (settings.alwaysShowControls) {
      _controlsHideTimer?.cancel();
      return;
    }
    _controlsHideTimer?.cancel();
    _controlsHideTimer = Timer(const Duration(seconds: 4), () {
      if (!mounted) return;
      if (_videoPlayerController?.value.isPlaying == true) {
        setState(() {
          _showControls = false;
        });
      }
    });
  }

  void _cancelHideControlsTimer() {
    _controlsHideTimer?.cancel();
  }

  void _toggleControls() {
    final settings = Provider.of<AppSettings>(context, listen: false);
    if (settings.alwaysShowControls) {
      return;
    }
    setState(() {
      _showControls = !_showControls;
    });
    if (_showControls) {
      _startHideControlsTimer();
    } else {
      _cancelHideControlsTimer();
    }
  }

  bool get _hasNext => _playlist != null && _currentIndex < (_playlist!.length - 1);
  bool get _hasPrev => _playlist != null && _currentIndex > 0;

  Future<void> _playAtIndex(int index) async {
    if (_playlist == null || index < 0 || index >= _playlist!.length) return;
    if (_videoPlayerController != null) {
      _videoPlayerController!.removeListener(_positionListener);
      await _videoPlayerController!.pause();
      await _videoPlayerController!.dispose();
      _videoPlayerController = null;
    }
    if (_chewieController != null) {
      await _chewieController!.pause();
      _chewieController!.dispose();
      _chewieController = null;
    }
    _subtitleService.clearLoadedSubtitles();
    setState(() {
      _currentSubtitleText = null;
      _isInitialized = false;
      _errorMessage = null;
      _currentIndex = index;
    });
    await _initializePlayer();
  }

  Future<void> _playNext() async {
    if (_hasNext) {
      await _playAtIndex(_currentIndex + 1);
    }
  }

  Future<void> _playPrev() async {
    if (_hasPrev) {
      await _playAtIndex(_currentIndex - 1);
    }
  }

  void _skipForward(Duration duration) {
    if (_videoPlayerController != null) {
      final currentPosition = _videoPlayerController!.value.position;
      final newPosition = currentPosition + duration;
      _videoPlayerController!.seekTo(newPosition);
      _startHideControlsTimer();
    }
  }

  void _skipBackward(Duration duration) {
    if (_videoPlayerController != null) {
      final currentPosition = _videoPlayerController!.value.position;
      final newPosition = currentPosition - duration;
      _videoPlayerController!.seekTo(newPosition);
      _startHideControlsTimer();
    }
  }

  void _setPlaybackSpeed(double speed) {
    if (_videoPlayerController != null) {
      _videoPlayerController!.setPlaybackSpeed(speed);
      final settings = Provider.of<AppSettings>(context, listen: false);
      settings.setPlaybackSpeed(speed);
      final volume = (1 / speed).clamp(0.3, 1.0);
      _videoPlayerController!.setVolume(volume);
      _startHideControlsTimer();
    }
  }

  String _formatDuration(Duration duration) {
    String twoDigits(int n) => n.toString().padLeft(2, '0');
    final hours = duration.inHours;
    final minutes = duration.inMinutes.remainder(60);
    final seconds = duration.inSeconds.remainder(60);
    
    if (hours > 0) {
      return '$hours:${twoDigits(minutes)}:${twoDigits(seconds)}';
    }
    return '${twoDigits(minutes)}:${twoDigits(seconds)}';
  }

  Future<void> _updatePreview(double position) async {
    if (_videoPlayerController != null) {
      final duration = _videoPlayerController!.value.duration;
      if (duration > Duration.zero) {
        final seekPosition = duration * position;
        final bytes =
            await ThumbnailService.getThumbnail(_currentMedia.path, seekPosition);
        if (!mounted) {
          return;
        }
        setState(() {
          _thumbnailBytes = bytes;
          _previewPosition = position;
          _showPreview = true;
        });
      }
    }
  }

  void _seekToPosition(double position) {
    if (_videoPlayerController != null) {
      final duration = _videoPlayerController!.value.duration;
      if (duration > Duration.zero) {
        final seekPosition = duration * position;
        _videoPlayerController!.seekTo(seekPosition);
      }
    }
    _startHideControlsTimer();
  }

  void _onSeekStart(double position) {
    _cancelHideControlsTimer();
    setState(() {
      _showControls = true;
      _showPreview = true;
      _previewPosition = position;
    });
  }

  Future<void> _onSeekEnd(double position) async {
    _seekToPosition(position);
    setState(() {
      _showPreview = false;
    });
  }

  @override
  void dispose() {
    _controlsHideTimer?.cancel();
    _videoPlayerController?.dispose();
    _chewieController?.dispose();
    if (_videoPlayerController != null) {
      _videoPlayerController!.removeListener(_positionListener);
    }
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final settings = Provider.of<AppSettings>(context);
    final showControls = settings.alwaysShowControls || _showControls;
    if (_errorMessage != null) {
      return Scaffold(
        appBar: AppBar(
          title: Text(_currentMedia.name),
          actions: [
            if (_playlist != null)
              IconButton(
                icon: const Icon(Icons.skip_previous),
                tooltip: 'Trước đó',
                onPressed: _hasPrev ? _playPrev : null,
              ),
            // Nút Always on top
            IconButton(
              icon: Icon(
                Icons.pin_drop,
                color: _windowService.isAlwaysOnTop ? Colors.amber : null,
              ),
              tooltip: 'Luôn hiển thị trên cùng',
              onPressed: () async {
                await _windowService.toggleAlwaysOnTop();
                setState(() {}); // Cập nhật UI
              },
            ),
            // Nút toàn màn hình
            IconButton(
              icon: const Icon(Icons.fullscreen),
              tooltip: 'Toàn màn hình',
              onPressed: () async {
                await _windowService.toggleFullScreen();
              },
            ),
            if (_playlist != null)
              IconButton(
                icon: const Icon(Icons.skip_next),
                tooltip: 'Tiếp theo',
                onPressed: _hasNext ? _playNext : null,
              ),
          ],
        ),
        body: Center(child: Text(_errorMessage!)),
      );
    }

    if (!_isInitialized) {
      return Scaffold(
        appBar: AppBar(
          title: Text(_currentMedia.name),
          actions: [
            // Nút Always on top
            IconButton(
              icon: Icon(
                Icons.pin_drop,
                color: _windowService.isAlwaysOnTop ? Colors.amber : null,
              ),
              tooltip: 'Luôn hiển thị trên cùng',
              onPressed: () async {
                await _windowService.toggleAlwaysOnTop();
                setState(() {}); // Cập nhật UI
              },
            ),
          ],
        ),
        body: const Center(child: CircularProgressIndicator()),
      );
    }

    if (_isGif) {
      return Scaffold(
        appBar: AppBar(
          title: Text(_currentMedia.name),
        ),
        body: Center(
          child: Image.file(
            File(_currentMedia.path),
            fit: BoxFit.contain,
          ),
        ),
      );
    }

    return Scaffold(
      appBar: showControls
          ? AppBar(
              title: Text(_currentMedia.name),
              actions: [
                if (_playlist != null)
                  IconButton(
                    icon: const Icon(Icons.skip_previous),
                    tooltip: 'Trước đó',
                    onPressed: _hasPrev ? _playPrev : null,
                  ),
                if (Platform.isAndroid && _currentMedia.isVideo)
                  IconButton(
                    icon: const Icon(Icons.picture_in_picture_alt),
                    tooltip: 'PiP',
                    onPressed: () {
                      PipService.enterPipMode();
                    },
                  ),
                IconButton(
                  icon: const Icon(Icons.speed),
                  onPressed: () {
                    showModalBottomSheet(
                      context: context,
                      builder: (context) => PlaybackSpeedControl(
                        // Lấy tốc độ phát từ videoPlayerController
                        currentSpeed: _videoPlayerController!.value.playbackSpeed,
                        onSpeedChanged: _setPlaybackSpeed,
                      ),
                    );
                  },
                ),
                if (_currentMedia.isVideo)
                  IconButton(
                    icon: const Icon(Icons.subtitles),
                    onPressed: () {
                      showModalBottomSheet(
                        context: context,
                        builder: (context) => const SubtitleControl(),
                      );
                    },
                  ),
                if (_playlist != null)
                  IconButton(
                    icon: const Icon(Icons.skip_next),
                    tooltip: 'Tiếp theo',
                    onPressed: _hasNext ? _playNext : null,
                  ),
              ],
            )
          : null,
      body: GestureDetector(
        onTap: _toggleControls,
        onDoubleTap: () {
          _skipForward(const Duration(seconds: 10));
        },
        child: Stack(
          children: [
            Center(
              child: AspectRatio(
                aspectRatio: _videoPlayerController!.value.aspectRatio,
                child: Chewie(controller: _chewieController!),
              ),
            ),
            if (_showPreview && _thumbnailBytes != null)
              LayoutBuilder(
                builder: (context, constraints) {
                  final sliderWidth = constraints.maxWidth - 32;
                  final clampedPosition =
                      _previewPosition.clamp(0.0, 1.0);
                  final dx = 16 + sliderWidth * clampedPosition;
                  return Positioned(
                    bottom: 120,
                    left: dx - 80,
                    child: Container(
                      width: 160,
                      height: 90,
                      decoration: BoxDecoration(
                        color: Colors.black87,
                        borderRadius: BorderRadius.circular(8),
                      ),
                      clipBehavior: Clip.hardEdge,
                      child: Image.memory(
                        _thumbnailBytes!,
                        fit: BoxFit.cover,
                      ),
                    ),
                  );
                },
              ),
            // Subtitle overlay
            if (_currentMedia.isVideo && _currentSubtitleText != null && _currentSubtitleText!.isNotEmpty)
              Positioned(
                left: 0,
                right: 0,
                bottom: 40,
                child: Consumer<AppSettings>(
                  builder: (context, settings, _) => IgnorePointer(
                    child: Padding(
                      padding: const EdgeInsets.symmetric(horizontal: 16.0),
                      child: Text(
                        _currentSubtitleText!,
                        textAlign: TextAlign.center,
                        style: TextStyle(
                          color: settings.subtitleColor,
                          fontSize: settings.subtitleFontSize,
                          fontFamily: settings.subtitleFontFamily,
                          backgroundColor: settings.subtitleBackgroundColor,
                          shadows: const [
                            Shadow(blurRadius: 2, color: Colors.black54, offset: Offset(0.5, 0.5)),
                          ],
                        ),
                      ),
                    ),
                  ),
                ),
              ),
            if (showControls)
              Positioned(
                left: 0,
                right: 0,
                bottom: 16,
                child: Container(
                  padding: const EdgeInsets.symmetric(horizontal: 16.0),
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      // Timeline with current time and duration
                      Row(
                        children: [
                          Text(
                            _formatDuration(_videoPlayerController!.value.position),
                            style: const TextStyle(color: Colors.white, fontSize: 14),
                          ),
                          Expanded(
                            child: Slider(
                              value: _videoPlayerController!.value.duration > Duration.zero
                                  ? _videoPlayerController!.value.position.inMilliseconds /
                                      _videoPlayerController!.value.duration.inMilliseconds
                                  : 0.0,
                              onChanged: _updatePreview,
                              onChangeStart: _onSeekStart,
                              onChangeEnd: (value) {
                                _onSeekEnd(value);
                              },
                              activeColor: Colors.white,
                              inactiveColor: Colors.white24,
                            ),
                          ),
                          Text(
                            _formatDuration(_videoPlayerController!.value.duration),
                            style: const TextStyle(color: Colors.white, fontSize: 14),
                          ),
                        ],
                      ),
                      const SizedBox(height: 16),
                      // Seek buttons row
                      Row(
                        mainAxisAlignment: MainAxisAlignment.center,
                        children: [
                          // Backward buttons
                          Column(
                            children: [
                              IconButton(
                                icon: const Icon(Icons.replay_10),
                                onPressed: () => _skipBackward(const Duration(minutes: 10)),
                                color: Colors.white,
                                iconSize: 32,
                                tooltip: 'Lùi 10 phút',
                              ),
                              const Text('10p', style: TextStyle(color: Colors.white, fontSize: 10)),
                            ],
                          ),
                          const SizedBox(width: 8),
                          Column(
                            children: [
                              IconButton(
                                icon: const Icon(Icons.replay_30),
                                onPressed: () => _skipBackward(const Duration(minutes: 1)),
                                color: Colors.white,
                                iconSize: 32,
                                tooltip: 'Lùi 1 phút',
                              ),
                              const Text('1p', style: TextStyle(color: Colors.white, fontSize: 10)),
                            ],
                          ),
                          const SizedBox(width: 8),
                          Column(
                            children: [
                              IconButton(
                                icon: const Icon(Icons.replay_10),
                                onPressed: () => _skipBackward(const Duration(seconds: 10)),
                                color: Colors.white,
                                iconSize: 32,
                                tooltip: 'Lùi 10 giây',
                              ),
                              const Text('10s', style: TextStyle(color: Colors.white, fontSize: 10)),
                            ],
                          ),
                          const SizedBox(width: 32),
                          // Play/Pause button
                          IconButton(
                            icon: Icon(
                              _videoPlayerController!.value.isPlaying
                                  ? Icons.pause
                                  : Icons.play_arrow,
                            ),
                            onPressed: () {
                              if (_videoPlayerController!.value.isPlaying) {
                                _videoPlayerController!.pause();
                              } else {
                                _videoPlayerController!.play();
                              }
                              setState(() {});
                              _startHideControlsTimer();
                            },
                            color: Colors.white,
                            iconSize: 48,
                            tooltip: 'Phát/Tạm dừng',
                          ),
                          const SizedBox(width: 32),
                          // Forward buttons
                          Column(
                            children: [
                              IconButton(
                                icon: const Icon(Icons.forward_10),
                                onPressed: () => _skipForward(const Duration(seconds: 10)),
                                color: Colors.white,
                                iconSize: 32,
                                tooltip: 'Tiến 10 giây',
                              ),
                              const Text('10s', style: TextStyle(color: Colors.white, fontSize: 10)),
                            ],
                          ),
                          const SizedBox(width: 8),
                          Column(
                            children: [
                              IconButton(
                                icon: const Icon(Icons.forward_30),
                                onPressed: () => _skipForward(const Duration(minutes: 1)),
                                color: Colors.white,
                                iconSize: 32,
                                tooltip: 'Tiến 1 phút',
                              ),
                              const Text('1p', style: TextStyle(color: Colors.white, fontSize: 10)),
                            ],
                          ),
                          const SizedBox(width: 8),
                          Column(
                            children: [
                              IconButton(
                                icon: const Icon(Icons.forward_10),
                                onPressed: () => _skipForward(const Duration(minutes: 10)),
                                color: Colors.white,
                                iconSize: 32,
                                tooltip: 'Tiến 10 phút',
                              ),
                              const Text('10p', style: TextStyle(color: Colors.white, fontSize: 10)),
                            ],
                          ),
                        ],
                      ),
                      const SizedBox(height: 16),
                      // Speed control row
                      Row(
                        mainAxisAlignment: MainAxisAlignment.center,
                        children: [
                          ElevatedButton(
                            onPressed: () => _setPlaybackSpeed(
                              (_videoPlayerController!.value.playbackSpeed - 0.25).clamp(0.1, 10.0)
                            ),
                            style: ElevatedButton.styleFrom(
                              backgroundColor: Colors.white24,
                              foregroundColor: Colors.white,
                              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
                            ),
                            child: const Text('-0.25'),
                          ),
                          const SizedBox(width: 8),
                          ElevatedButton(
                            onPressed: () => _setPlaybackSpeed(
                              (_videoPlayerController!.value.playbackSpeed - 0.1).clamp(0.1, 10.0)
                            ),
                            style: ElevatedButton.styleFrom(
                              backgroundColor: Colors.white24,
                              foregroundColor: Colors.white,
                              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
                            ),
                            child: const Text('-0.1'),
                          ),
                          const SizedBox(width: 16),
                          Container(
                            padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
                            decoration: BoxDecoration(
                              color: Colors.white24,
                              borderRadius: BorderRadius.circular(20),
                            ),
                            child: Text(
                              // Lấy tốc độ phát từ VideoPlayerController
                              '${_videoPlayerController!.value.playbackSpeed.toStringAsFixed(2)}x',
                              style: const TextStyle(
                                color: Colors.white,
                                fontSize: 16,
                                fontWeight: FontWeight.bold,
                              ),
                            ),
                          ),
                          const SizedBox(width: 16),
                          ElevatedButton(
                            onPressed: () => _setPlaybackSpeed(
                              (_videoPlayerController!.value.playbackSpeed + 0.1).clamp(0.1, 10.0)
                            ),
                            style: ElevatedButton.styleFrom(
                              backgroundColor: Colors.white24,
                              foregroundColor: Colors.white,
                              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
                            ),
                            child: const Text('+0.1'),
                          ),
                          const SizedBox(width: 8),
                          ElevatedButton(
                            onPressed: () => _setPlaybackSpeed(
                              (_videoPlayerController!.value.playbackSpeed + 0.25).clamp(0.1, 10.0)
                            ),
                            style: ElevatedButton.styleFrom(
                              backgroundColor: Colors.white24,
                              foregroundColor: Colors.white,
                              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
                            ),
                            child: const Text('+0.25'),
                          ),
                        ],
                      ),
                      const SizedBox(height: 8),
                      // Preset speed buttons
                      PresetSpeedButtons(
                        currentSpeed: _videoPlayerController!.value.playbackSpeed,
                        onSpeedChanged: _setPlaybackSpeed,
                      ),
                    ],
                  ),
                ),
              ),
          ],
        ),
      ),
    );
  }
}
