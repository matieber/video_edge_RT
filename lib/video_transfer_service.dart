import 'dart:async';
import 'dart:io';
import 'package:flutter/foundation.dart';

class VideoTransferService {
  /// Envia el archivo de video completo por HTTP POST a http://<serverIp>:8080/upload
  /// usando HttpClient nativo con control de backpressure TCP, cierre forzado de sockets
  /// (sin reusar conexiones keep-alive inactivas) y reintentos automaticos ante micro-cortes Wi-Fi.
  static Future<double> uploadVideo({
    required String serverIp,
    required File videoFile,
    int maxAttempts = 6,
  }) async {
    if (!await videoFile.exists()) {
      throw FileSystemException(
        'El archivo de video a transferir no existe',
        videoFile.path,
      );
    }

    final Uri uri = Uri.parse('http://$serverIp:8080/upload');
    final String filename = videoFile.path.split('/').last;
    final int fileLength = await videoFile.length();

    const List<int> backoffSeconds = [3, 5, 8, 12, 15];
    Object? lastError;

    for (int attempt = 1; attempt <= maxAttempts; attempt++) {
      final HttpClient httpClient = HttpClient()
        ..connectionTimeout = const Duration(seconds: 15)
        ..idleTimeout = Duration.zero;

      final Stopwatch stopwatch = Stopwatch()..start();

      try {
        debugPrint(
            '[VideoTransferService] [Intento $attempt/$maxAttempts] Enviando $filename ($fileLength bytes) a $uri...');

        final HttpClientRequest request = await httpClient
            .postUrl(uri)
            .timeout(const Duration(seconds: 15));

        request.persistentConnection = false;
        request.headers.set('X-Filename', filename);
        request.headers.set(HttpHeaders.contentTypeHeader, 'video/mp4');
        request.headers.set(HttpHeaders.connectionHeader, 'close');
        request.contentLength = fileLength;

        // addStream aplica backpressure real de TCP; el timeout por inactividad (30s sin emitir bloques)
        // evita cortar transferencias lentas que siguen avanzando (hasta un tope amplio de 6 minutos).
        final Stream<List<int>> fileStream = videoFile.openRead().timeout(
          const Duration(seconds: 30),
        );
        await request
            .addStream(fileStream)
            .timeout(const Duration(minutes: 6));

        final HttpClientResponse response = await request
            .close()
            .timeout(const Duration(seconds: 30));

        await response.drain<void>().timeout(const Duration(seconds: 15));

        if (response.statusCode != 200) {
          throw HttpException(
            'Respuesta inesperada del servidor Go: HTTP ${response.statusCode}',
            uri: uri,
          );
        }

        stopwatch.stop();
        final double tTransfSeconds = stopwatch.elapsedMilliseconds / 1000.0;
        debugPrint(
            '[VideoTransferService] Transferencia exitosa (intento $attempt/$maxAttempts): HTTP 200 OK en ${tTransfSeconds.toStringAsFixed(3)}s');
        return tTransfSeconds;
      } catch (e) {
        stopwatch.stop();
        lastError = e;
        debugPrint(
            '[VideoTransferService] WARN: Fallo intento $attempt/$maxAttempts tras ${(stopwatch.elapsedMilliseconds / 1000.0).toStringAsFixed(1)}s: $e');

        if (attempt < maxAttempts) {
          final int waitSec = backoffSeconds[(attempt - 1).clamp(0, backoffSeconds.length - 1)];
          debugPrint(
              '[VideoTransferService] Reintentando transferencia en ${waitSec}s (reiniciando cronometro T_transf)...');
          await Future.delayed(Duration(seconds: waitSec));
        }
      } finally {
        // Cierra de inmediato cualquier socket TCP colgado a nivel SO
        httpClient.close(force: true);
      }
    }

    throw Exception(
      'No se pudo transferir $filename tras $maxAttempts intentos. Ultimo error: $lastError',
    );
  }
}
