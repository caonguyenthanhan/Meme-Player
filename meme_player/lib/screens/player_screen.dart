import 'package:flutter/material.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter/gestures.dart';
import 'package:video_player/video_player.dart';
import 'package:chewie/chewie.dart';
import 'package:provider/provider.dart';
import 'dart:io';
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
  final FocusNode _focusNode = FocusNode();
  
  // Desktop Feature & Input States
  String? _hudMessage;
  Timer? _hudTimer;
  Duration? _loopPointA;
  Duration? _loopPointB;
  bool _isLoopActive = false;
  double _preBoostSpeed = 1.0;
  bool _isSpeedBoosted = false;
  bool _isHoldingL = false;
  Timer? _boostKeyTimer;
  Timer? _wheelDebounceTimer;
  Duration? _pendingWheelPosition;
  int _subtitleDelayMs = 0;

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
      if (_isGif) {
        setState(() {
          _isInitialized = true;
        });
        return;
      }

      if (kIsWeb) {
        _videoPlayerController = VideoPlayerController.networkUrl(Uri.parse(_currentMedia.path));
      } else {
        final file = File(_currentMedia.path);
        if (!file.existsSync()) {
          setState(() {
            _errorMessage = 'Tệp không tồn tại: ${_currentMedia.path}';
          });
          return;
        }
        _videoPlayerController = VideoPlayerController.file(file);
      }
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
        showControls: false,
      );

      // Thiết lập tốc độ phát ban đầu từ cài đặt
      if (settings.playbackSpeed != 1.0) {
        await _videoPlayerController!.setPlaybackSpeed(settings.playbackSpeed);
      }

      setState(() {
        _isInitialized = true;
      });

      _startHideControlsTimer();

      // Listen to position updates for subtitle rendering and auto-play next
      _positionListener = () {
        if (_videoPlayerController == null) return;
        final value = _videoPlayerController!.value;
        final position = value.position;
        final duration = value.duration;
        
        // Check A-B Loop
        if (_isLoopActive && _loopPointB != null && _loopPointA != null) {
          if (position >= _loopPointB!) {
            _videoPlayerController!.seekTo(_loopPointA!);
            return;
          }
        }

        // Tự động chuyển video tiếp theo khi video hiện tại kết thúc
        if (duration > Duration.zero && position >= duration && !value.isPlaying) {
          final settings = Provider.of<AppSettings>(context, listen: false);
          if (!settings.looping && _hasNext) {
            _videoPlayerController!.removeListener(_positionListener);
            _playNext();
            return;
          }
        }

        // Lấy tốc độ phát từ VideoPlayerController, không phải ChewieController
        final speed = value.playbackSpeed;
        if (_currentMedia.subtitlePath != null) {
          final adjustedMs = (position.inMilliseconds - _subtitleDelayMs).clamp(0, duration.inMilliseconds);
          final text = _subtitleService.getSubtitleTextAtPosition(
            _currentMedia.subtitlePath!,
            Duration(milliseconds: adjustedMs),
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

  void _showHud(String message, {Duration timeout = const Duration(milliseconds: 1200)}) {
    _hudTimer?.cancel();
    setState(() {
      _hudMessage = message;
    });
    _hudTimer = Timer(timeout, () {
      if (mounted) {
        setState(() {
          _hudMessage = null;
        });
      }
    });
  }

  void _stepFrame(bool forward) {
    if (_videoPlayerController == null) return;
    if (_videoPlayerController!.value.isPlaying) {
      _videoPlayerController!.pause();
    }
    final current = _videoPlayerController!.value.position;
    final total = _videoPlayerController!.value.duration;
    // Best-effort frame step for desktop (~33ms per frame)
    const stepDuration = Duration(milliseconds: 33);
    final target = forward
        ? (current + stepDuration > total ? total : current + stepDuration)
        : (current - stepDuration < Duration.zero ? Duration.zero : current - stepDuration);
    _videoPlayerController!.seekTo(target);
    _showHud('${forward ? "▶" : "◀"} Frame Step [${_formatDuration(target)}]');
  }

  void _setLoopA() {
    if (_videoPlayerController == null) return;
    final pos = _videoPlayerController!.value.position;
    setState(() {
      _loopPointA = pos;
      _isLoopActive = false;
    });
    _showHud('🔄 Điểm A: ${_formatDuration(pos)}');
  }

  void _setLoopB() {
    if (_videoPlayerController == null) return;
    final pos = _videoPlayerController!.value.position;
    if (_loopPointA == null) {
      _showHud('⚠️ Hãy đặt Điểm A trước ([)');
      return;
    }
    if (pos <= _loopPointA!) {
      _showHud('⚠️ Điểm B phải lớn hơn Điểm A');
      return;
    }
    setState(() {
      _loopPointB = pos;
      _isLoopActive = true;
    });
    _showHud('🔁 Loop A-B: ${_formatDuration(_loopPointA!)} ➔ ${_formatDuration(pos)}');
  }

  void _clearLoop() {
    setState(() {
      _loopPointA = null;
      _loopPointB = null;
      _isLoopActive = false;
    });
    _showHud('⏹ Đã hủy Loop A-B');
  }

  void _handlePointerScroll(PointerScrollEvent event, BoxConstraints constraints) {
    if (_videoPlayerController == null) return;
    final dx = event.scrollDelta.dx;
    final dy = event.scrollDelta.dy;

    // Phân biệt: Cuộn dọc ở 15% viền phải -> chỉnh volume
    if (event.localPosition.dx >= constraints.maxWidth * 0.85) {
      if (dy.abs() > 0) {
        _changeVolume(dy < 0 ? 0.05 : -0.05);
      }
      return;
    }

    // Cuộn ngang hoặc cuộn chuột thông thường -> Seek với debounce
    final deltaY = dy != 0 ? -dy : dx;
    if (deltaY.abs() < 1) return;

    final isShiftPressed = HardwareKeyboard.instance.isShiftPressed;
    final isCtrlPressed = HardwareKeyboard.instance.isControlPressed;

    final stepSeconds = isShiftPressed ? 1 : (isCtrlPressed ? 30 : 5);
    final seekOffset = Duration(seconds: (deltaY > 0 ? 1 : -1) * stepSeconds);

    final currentBase = _pendingWheelPosition ?? _videoPlayerController!.value.position;
    final total = _videoPlayerController!.value.duration;
    var target = currentBase + seekOffset;
    if (target < Duration.zero) target = Duration.zero;
    if (target > total) target = total;

    _pendingWheelPosition = target;
    final diff = target - _videoPlayerController!.value.position;
    final signStr = diff.inSeconds >= 0 ? "+${diff.inSeconds}s" : "${diff.inSeconds}s";
    _showHud('⏩ $signStr [${_formatDuration(target)} / ${_formatDuration(total)}]');

    _wheelDebounceTimer?.cancel();
    _wheelDebounceTimer = Timer(const Duration(milliseconds: 60), () {
      if (_pendingWheelPosition != null) {
        _videoPlayerController!.seekTo(_pendingWheelPosition!);
        _pendingWheelPosition = null;
      }
    });
  }

  String _formatDuration(Duration duration) {
    String twoDigits(int n) => n.toString().padLeft(2, '0');
    final minutes = twoDigits(duration.inMinutes.remainder(60));
    final seconds = twoDigits(duration.inSeconds.remainder(60));
    if (duration.inHours > 0) {
      return '${twoDigits(duration.inHours)}:$minutes:$seconds';
    }
    return '$minutes:$seconds';
  }

  void _togglePlayPause() {
    if (_videoPlayerController != null) {
      if (_videoPlayerController!.value.isPlaying) {
        _videoPlayerController!.pause();
      } else {
        _videoPlayerController!.play();
      }
      setState(() {});
      _showControlsTemporarily();
    }
  }

  void _changeVolume(double delta) {
    if (_videoPlayerController != null) {
      final currentVolume = _videoPlayerController!.value.volume;
      final newVolume = (currentVolume + delta).clamp(0.0, 1.0);
      _videoPlayerController!.setVolume(newVolume);
      _showControlsTemporarily();
      
      ScaffoldMessenger.of(context).clearSnackBars();
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text('Âm lượng: ${(newVolume * 100).toInt()}%'),
          duration: const Duration(seconds: 1),
          behavior: SnackBarBehavior.floating,
          width: 150,
        ),
      );
    }
  }

  void _showControlsTemporarily() {
    setState(() {
      _showControls = true;
    });
    _startHideControlsTimer();
  }

  Future<void> _toggleFullScreen() async {
    if (!kIsWeb) {
      await _windowService.toggleFullScreen();
      setState(() {});
    }
  }

  void _setPlaybackSpeed(double speed) {
    if (_videoPlayerController != null) {
      _videoPlayerController!.setPlaybackSpeed(speed);
      final settings = Provider.of<AppSettings>(context, listen: false);
      settings.playbackSpeed = speed;
      final volume = (1 / speed).clamp(0.3, 1.0);
      _videoPlayerController!.setVolume(volume);
      _startHideControlsTimer();
    }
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
    _focusNode.dispose();
    _controlsHideTimer?.cancel();
    _hudTimer?.cancel();
    _boostKeyTimer?.cancel();
    _wheelDebounceTimer?.cancel();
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
            if (!kIsWeb) ...[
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
            ],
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
            if (!kIsWeb) ...[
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
          child: kIsWeb
              ? Image.network(
                  _currentMedia.path,
                  fit: BoxFit.contain,
                )
              : Image.file(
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
                if (!kIsWeb && Platform.isAndroid && _currentMedia.isVideo)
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
                        builder: (context) => SubtitleControl(
                          onSubtitleSelected: (subtitleName, subtitleContent) async {
                            await _subtitleService.loadSubtitleFromString(subtitleName, subtitleContent);
                            setState(() {
                              _currentMedia.subtitlePath = subtitleName;
                            });
                          },
                        ),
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
      body: LayoutBuilder(
        builder: (context, constraints) => Listener(
          onPointerSignal: (pointerSignal) {
            if (pointerSignal is PointerScrollEvent) {
              _handlePointerScroll(pointerSignal, constraints);
            }
          },
          child: KeyboardListener(
            focusNode: _focusNode,
            autofocus: true,
            onKeyEvent: (KeyEvent event) {
              final isAlt = HardwareKeyboard.instance.isAltPressed;

              if (event is KeyDownEvent) {
                final key = event.logicalKey;
                if (key == LogicalKeyboardKey.space) {
                  _togglePlayPause();
                } else if (key == LogicalKeyboardKey.period) {
                  _stepFrame(true);
                } else if (key == LogicalKeyboardKey.comma) {
                  _stepFrame(false);
                } else if (key == LogicalKeyboardKey.bracketLeft) {
                  if (isAlt) {
                    setState(() {
                      _subtitleDelayMs -= 100;
                    });
                    final sign = _subtitleDelayMs > 0 ? "+" : "";
                    _showHud('💬 Subtitle: $sign${_subtitleDelayMs}ms');
                  } else {
                    _setLoopA();
                  }
                } else if (key == LogicalKeyboardKey.bracketRight) {
                  if (isAlt) {
                    setState(() {
                      _subtitleDelayMs += 100;
                    });
                    final sign = _subtitleDelayMs > 0 ? "+" : "";
                    _showHud('💬 Subtitle: $sign${_subtitleDelayMs}ms');
                  } else {
                    _setLoopB();
                  }
                } else if (key == LogicalKeyboardKey.backslash) {
                  _clearLoop();
                } else if (key == LogicalKeyboardKey.keyL) {
                  if (!_isHoldingL) {
                    _isHoldingL = true;
                    _boostKeyTimer?.cancel();
                    _boostKeyTimer = Timer(const Duration(milliseconds: 250), () {
                      if (_isHoldingL && _videoPlayerController != null) {
                        _preBoostSpeed = _videoPlayerController!.value.playbackSpeed;
                        _setPlaybackSpeed(2.5);
                        _isSpeedBoosted = true;
                        _showHud('⚡ 2.5x Boost', timeout: const Duration(seconds: 3));
                      }
                    });
                  }
                } else if (key == LogicalKeyboardKey.arrowLeft) {
                  _skipBackward(const Duration(seconds: 10));
                } else if (key == LogicalKeyboardKey.arrowRight) {
                  _skipForward(const Duration(seconds: 10));
                } else if (key == LogicalKeyboardKey.arrowUp) {
                  _changeVolume(0.05);
                } else if (key == LogicalKeyboardKey.arrowDown) {
                  _changeVolume(-0.05);
                } else if (key == LogicalKeyboardKey.keyF) {
                  _toggleFullScreen();
                }
              } else if (event is KeyUpEvent) {
                if (event.logicalKey == LogicalKeyboardKey.keyL) {
                  _isHoldingL = false;
                  _boostKeyTimer?.cancel();
                  if (_isSpeedBoosted && _videoPlayerController != null) {
                    _setPlaybackSpeed(_preBoostSpeed);
                    _isSpeedBoosted = false;
                    _showHud('Tốc độ: ${_preBoostSpeed.toStringAsFixed(2)}x');
                  }
                }
              }
            },
        child: GestureDetector(
          onTap: () {
            _focusNode.requestFocus();
            _toggleControls();
          },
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
            // Floating Desktop HUD Message
            if (_hudMessage != null)
              Center(
                child: Container(
                  padding: const EdgeInsets.symmetric(horizontal: 20, vertical: 10),
                  decoration: BoxDecoration(
                    color: Colors.black.withValues(alpha: 0.8),
                    borderRadius: BorderRadius.circular(12),
                    border: Border.all(color: Colors.white24),
                  ),
                  child: Text(
                    _hudMessage!,
                    style: const TextStyle(
                      color: Colors.white,
                      fontSize: 16,
                      fontWeight: FontWeight.bold,
                    ),
                  ),
                ),
              ),
          ],
        ),
      ),
    ),
  ),
),
);
  }
}
