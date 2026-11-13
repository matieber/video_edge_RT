import 'dart:async';
import 'dart:io';
import 'package:camera/camera.dart';
import 'package:flutter/foundation.dart';

class RecordingSimulator {
  /// Graba con la cámara real durante [durationSeconds] (por defecto 60s)
  /// reproduciendo fielmente la etapa de captura de la solución original (devsetup),
  /// detiene el cronómetro de T_grab y luego descarta (elimina) el archivo temporal
  /// fuera del cronómetro para continuar el flujo con el video pregrabado V_i.
  static Future<double> simulate({
    required CameraController cameraController,
    int durationSeconds = 60,
  }) async {
    if (!cameraController.value.isInitialized) {
      throw StateError('CameraController no está inicializado');
    }

    if (cameraController.value.isRecordingVideo) {
      try {
        final XFile prev = await cameraController.stopVideoRecording();
        final File prevFile = File(prev.path);
        if (await prevFile.exists()) {
          await prevFile.delete();
        }
      } catch (_) {}
    }

    final Stopwatch stopwatch = Stopwatch()..start();

    await cameraController.prepareForVideoRecording();
    await cameraController.startVideoRecording();

    await Future.delayed(Duration(seconds: durationSeconds));

    final XFile recordedFile = await cameraController.stopVideoRecording();
    stopwatch.stop();

    final double tGrabSeconds = stopwatch.elapsedMilliseconds / 1000.0;

    // Se elimina el archivo grabado fuera del cronómetro para no afectar T_grab ni T_proc
    try {
      final File tempVideo = File(recordedFile.path);
      if (await tempVideo.exists()) {
        await tempVideo.delete();
      }
    } catch (e) {
      debugPrint('[RecordingSimulator] Error al descartar archivo temporal: $e');
    }

    debugPrint(
        '[RecordingSimulator] Grabación real completada y descartada: T_grab_s = ${tGrabSeconds.toStringAsFixed(3)}s');
    return tGrabSeconds;
  }
}
