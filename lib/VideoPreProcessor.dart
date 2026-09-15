import 'package:flutter/services.dart';
import 'ResultadoBenchmark.dart';

class VideoPreProcessor {
  static const MethodChannel _channel = MethodChannel('video_preprocessor');

  Future<void> setRotation() async {
    try {
      await _channel.invokeMethod('setRotation');
    } on PlatformException catch (e) {
      print('Error setRotation: ${e.message}');
    }
  }

  Future<ResultadoBenchmark?> preProcessVideo(String rutaVideo, {int numThreads = 1}) async {
    try {
      print('Dart: Llamando a Java con $numThreads hilos...');
      final Map<dynamic, dynamic>? resultado = await _channel.invokeMethod('preProcessVideo', {
        'videoFilePath': rutaVideo,
        'numThreads': numThreads,
      });

      if (resultado == null) return null;

      print('Dart: Respuesta de Java: $resultado');

      return ResultadoBenchmark(
        nombreVideo: rutaVideo.split('/').last,
        tecnologia: "Java ($numThreads Threads)",
        tiempoExtraccion: resultado['extraccion'] ?? 0,
        tiempoML: resultado['ml'] ?? 0,
        tiempoTotal: resultado['total'] ?? 0,
        cantidadFrames: resultado['frames'] ?? 0,
        carasDetectadas: resultado['caras'] ?? 0,
      );

    } on PlatformException catch (e) {
      print('Error desde Java: ${e.message}');
      return null;
    }
  }
}