import 'dart:async';
import 'dart:io';
import 'package:flutter/foundation.dart';

class RecordingSimulator {
  /// Simula la grabación de 60 segundos leyendo bloques de 1s de sourceVideo
  /// y escribiéndolos a temp_recording.mp4, según la sección 4.2.1 de la spec.
  static Future<double> simulate({
    required File sourceVideo,
    required String tempDirPath,
    void Function(int secondElapsed)? onTick,
  }) async {
    if (!await sourceVideo.exists()) {
      throw FileSystemException(
        'El archivo de video de entrada no existe',
        sourceVideo.path,
      );
    }

    final int fileSize = await sourceVideo.length();
    if (fileSize == 0) {
      throw FileSystemException(
        'El archivo de video está vacío (0 bytes)',
        sourceVideo.path,
      );
    }

    final int chunkSize = fileSize ~/ 60; // floor(fileSize / 60)
    final File tempFile = File('$tempDirPath/temp_recording.mp4');

    if (await tempFile.exists()) {
      await tempFile.delete();
    }

    final RandomAccessFile rafRead = await sourceVideo.open(mode: FileMode.read);
    final RandomAccessFile rafWrite = await tempFile.open(mode: FileMode.write);

    final Stopwatch stopwatch = Stopwatch()..start();
    final Completer<double> completer = Completer<double>();

    int secondsElapsed = 0;
    Timer? timer;

    timer = Timer.periodic(const Duration(seconds: 1), (t) async {
      secondsElapsed++;

      try {
        final int currentPos = await rafRead.position();
        if (currentPos + chunkSize <= fileSize) {
          final Uint8List chunk = await rafRead.read(chunkSize);
          await rafWrite.writeFrom(chunk);
          await rafWrite.flush();
        } else {
          final int remaining = fileSize - currentPos;
          if (remaining > 0) {
            final Uint8List chunk = await rafRead.read(remaining);
            await rafWrite.writeFrom(chunk);
            await rafWrite.flush();
          }
        }
      } catch (e) {
        debugPrint('[RecordingSimulator] Error en segundo $secondsElapsed: $e');
      }

      if (onTick != null) {
        onTick(secondsElapsed);
      }

      if (secondsElapsed >= 60) {
        t.cancel();
        stopwatch.stop();

        try {
          await rafRead.close();
          await rafWrite.close();
          if (await tempFile.exists()) {
            await tempFile.delete();
          }
        } catch (e) {
          debugPrint('[RecordingSimulator] Error al limpiar archivos: $e');
        }

        final double tGrabSeconds = stopwatch.elapsedMilliseconds / 1000.0;
        debugPrint(
            '[RecordingSimulator] Simulación completada: T_grab_s = ${tGrabSeconds.toStringAsFixed(3)}s');
        completer.complete(tGrabSeconds);
      }
    });

    return completer.future;
  }
}
