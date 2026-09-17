import 'package:flutter/services.dart';

class VideoPreProcessor {
  static const MethodChannel _channel = MethodChannel('video_preprocessor');

  Future<void> setRotation() async {
    try {
      await _channel.invokeMethod('setRotation');
    } on PlatformException catch (e) {
      print('Error setRotation: ${e.message}');
    }
  }

  Future<void> preProcessVideo(String rutaVideo, {int numThreads = 4}) async {
    try {
      print('Dart: Llamando a Java con $numThreads hilos...');
      await _channel.invokeMethod('preProcessVideo', {
        'videoFilePath': rutaVideo,
        'numThreads': numThreads,
      });
      print('Dart: Java completo la ejecucion exitosamente.');
    } on PlatformException catch (e) {
      print('Error desde Java: ${e.message}');
    }
  }
}