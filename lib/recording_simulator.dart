import 'dart:async';
import 'dart:io';
import 'package:camera/camera.dart';
import 'package:flutter/foundation.dart';

class RecordingSimulator {
  /// Inicializa la cámara frontal, graba durante [durationSeconds] (por defecto 60s)
  /// reproduciendo fielmente la etapa de captura de la solución original (devsetup),
  /// detiene el cronómetro de T_grab y luego libera la cámara y elimina el archivo temporal
  /// fuera del cronómetro para continuar el flujo con el video pregrabado V_i.
  static Future<double> simulate({
    int durationSeconds = 60,
  }) async {
    final cameras = await availableCameras();
    final frontCamera = cameras.firstWhere(
      (camera) => camera.lensDirection == CameraLensDirection.front,
      orElse: () => cameras.first,
    );

    final CameraController cameraController = CameraController(
      frontCamera,
      ResolutionPreset.high,
      enableAudio: false,
      imageFormatGroup: Platform.isAndroid
          ? ImageFormatGroup.nv21
          : ImageFormatGroup.bgra8888,
    );

    XFile? recordedFile;
    try {
      await cameraController.initialize();

      final Stopwatch stopwatch = Stopwatch()..start();

      await cameraController.prepareForVideoRecording();
      await cameraController.startVideoRecording();

      await Future.delayed(Duration(seconds: durationSeconds));

      recordedFile = await cameraController.stopVideoRecording();
      stopwatch.stop();

      final double tGrabSeconds = stopwatch.elapsedMilliseconds / 1000.0;
      debugPrint(
          '[RecordingSimulator] Grabación real completada y descartada: T_grab_s = ${tGrabSeconds.toStringAsFixed(3)}s');
      return tGrabSeconds;
    } finally {
      // Se libera el hardware de la cámara y se elimina el archivo grabado fuera del cronómetro
      // para no afectar T_grab ni dejar el sensor encendido durante T_proc y T_transf
      try {
        await cameraController.dispose();
      } catch (e) {
        debugPrint('[RecordingSimulator] Error al liberar cámara: $e');
      }

      if (recordedFile != null) {
        try {
          final File tempVideo = File(recordedFile.path);
          if (await tempVideo.exists()) {
            await tempVideo.delete();
          }
        } catch (e) {
          debugPrint('[RecordingSimulator] Error al descartar archivo temporal: $e');
        }
      }
    }
  }
}
