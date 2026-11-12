import 'dart:async';
import 'dart:io';
import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;

/// Servicio para la transferencia de archivos al servidor Go mediante HTTP POST.
class ServicioTransferencia {
  /// Envía el archivo binario sesion_roi.bin por HTTP POST a http://<ipServidor>:8080/upload
  /// usando stream para no sobrecargar la memoria RAM del teléfono, y cronometra el tiempo hasta el 200 OK.
  static Future<double> subirArchivoBinarioRoi({
    required String ipServidor,
    required File archivoBinario,
  }) async {
    if (!await archivoBinario.exists()) {
      throw FileSystemException(
        'El archivo binario ROI a transferir no existe',
        archivoBinario.path,
      );
    }

    final cronometro = Stopwatch()..start();
    final Uri uri = Uri.parse('http://$ipServidor:8080/upload');

    final peticion = http.StreamedRequest('POST', uri);
    const String nombreArchivo = 'sesion_roi.bin';

    peticion.headers['X-Filename'] = nombreArchivo;
    peticion.headers['Content-Type'] = 'application/octet-stream';
    peticion.contentLength = await archivoBinario.length();

    final Stream<List<int>> flujoArchivo = archivoBinario.openRead();
    flujoArchivo.listen(
      (bloque) => peticion.sink.add(bloque),
      onDone: () => peticion.sink.close(),
      onError: (error) => peticion.sink.addError(error),
      cancelOnError: true,
    );

    final http.StreamedResponse respuesta = await peticion.send().timeout(
      const Duration(minutes: 1),
      onTimeout: () => throw TimeoutException('Tiempo de espera agotado transfiriendo sesion_roi.bin al servidor Go'),
    );

    if (respuesta.statusCode != 200) {
      throw HttpException(
        'Respuesta inesperada del servidor Go: HTTP ${respuesta.statusCode}',
        uri: uri,
      );
    }

    // Consumir el flujo de respuesta completo
    await respuesta.stream.drain();

    cronometro.stop();
    final double tTransfSegundos = cronometro.elapsedMilliseconds / 1000.0;
    return tTransfSegundos;
  }
}
