import 'dart:async';
import 'dart:io';
import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;

class VideoTransferService {
  /// Envía el archivo de video completo por HTTP POST a http://<serverIp>:8080/upload
  /// usando stream para no sobrecargar la memoria RAM, y cronometra el tiempo hasta el 200 OK.
  static Future<double> uploadVideo({
    required String serverIp,
    required File videoFile,
  }) async {
    if (!await videoFile.exists()) {
      throw FileSystemException(
        'El archivo de video a transferir no existe',
        videoFile.path,
      );
    }

    final stopwatch = Stopwatch()..start();
    final Uri uri = Uri.parse('http://$serverIp:8080/upload');

    final request = http.StreamedRequest('POST', uri);
    final String filename = videoFile.path.split('/').last;

    request.headers['X-Filename'] = filename;
    request.headers['Content-Type'] = 'video/mp4';
    request.contentLength = await videoFile.length();

    final Stream<List<int>> fileStream = videoFile.openRead();
    fileStream.listen(
      (chunk) => request.sink.add(chunk),
      onDone: () => request.sink.close(),
      onError: (e) => request.sink.addError(e),
      cancelOnError: true,
    );

    debugPrint('[VideoTransferService] Enviando $filename (${request.contentLength} bytes) a $uri...');
    final http.StreamedResponse response = await request.send().timeout(
      const Duration(minutes: 2),
      onTimeout: () => throw TimeoutException('Timeout transfiriendo video al servidor Go'),
    );

    if (response.statusCode != 200) {
      throw HttpException(
        'Respuesta inesperada del servidor Go: HTTP ${response.statusCode}',
        uri: uri,
      );
    }

    // Consumir el stream de respuesta para completar la recepción
    await response.stream.drain();

    stopwatch.stop();
    final double tTransfSeconds = stopwatch.elapsedMilliseconds / 1000.0;
    debugPrint(
        '[VideoTransferService] Transferencia exitosa: HTTP 200 OK en ${tTransfSeconds.toStringAsFixed(3)}s');
    return tTransfSeconds;
  }
}
