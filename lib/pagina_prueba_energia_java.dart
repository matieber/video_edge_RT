import 'dart:io';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:battery_plus/battery_plus.dart';
import 'package:screen_brightness/screen_brightness.dart';
import 'package:wakelock_plus/wakelock_plus.dart';
import 'package:path_provider/path_provider.dart';
import 'package:permission_handler/permission_handler.dart';
import 'servicio_transferencia.dart';

/// Pantalla Estado 1: Configuración Previa (Pre-Test) para la rama Java-MediaPipe.
/// Se muestra en la pestaña central de CameraPage.
class PaginaPruebaEnergiaJava extends StatefulWidget {
  const PaginaPruebaEnergiaJava({super.key});

  @override
  State<PaginaPruebaEnergiaJava> createState() => _PaginaPruebaEnergiaJavaState();
}

class _PaginaPruebaEnergiaJavaState extends State<PaginaPruebaEnergiaJava> {
  final TextEditingController _controladorIp = TextEditingController(text: '192.168.1.112');
  final Battery _bateria = Battery();
  final ScreenBrightness _brilloPantalla = ScreenBrightness();

  String? _mensajeEstado;
  bool _estaIniciando = false;
  int _iteracionesSeleccionadas = 32; // 32 para prueba de laboratorio, 4 o 1 para desarrollo rápido

  @override
  void dispose() {
    _controladorIp.dispose();
    super.dispose();
  }

  Future<void> _verificarPermisos() async {
    if (Platform.isAndroid) {
      if (await Permission.camera.isDenied) {
        await Permission.camera.request();
      }
      if (await Permission.manageExternalStorage.isDenied) {
        await Permission.manageExternalStorage.request();
      }
      if (await Permission.storage.isDenied) {
        await Permission.storage.request();
      }
    }
  }

  Future<String> _obtenerDirectorioAlmacenamiento() async {
    try {
      final carpetaDescargas = Directory('/storage/emulated/0/Download');
      if (await carpetaDescargas.exists()) {
        return carpetaDescargas.path;
      }
    } catch (_) {}

    try {
      final carpetaExterna = await getExternalStorageDirectory();
      if (carpetaExterna != null && await carpetaExterna.exists()) {
        return carpetaExterna.path;
      }
    } catch (_) {}

    final carpetaDocumentosApp = await getApplicationDocumentsDirectory();
    return carpetaDocumentosApp.path;
  }

  /// Busca el archivo de video en el almacenamiento local según las especificaciones del dataset
  Future<File?> _buscarArchivoVideo(String nombreArchivo) async {
    final rutasCandidatas = [
      '/storage/emulated/0/Download/dataset/vid_testing_energetico/$nombreArchivo',
      '/storage/emulated/0/Downloads/dataset/vid_testing_energetico/$nombreArchivo',
      '/sdcard/Download/dataset/vid_testing_energetico/$nombreArchivo',
      '/storage/emulated/0/Download/$nombreArchivo',
    ];

    for (final ruta in rutasCandidatas) {
      final archivo = File(ruta);
      if (await archivo.exists()) {
        return archivo;
      }
    }
    return null;
  }

  Future<void> _iniciarPrueba() async {
    setState(() {
      _estaIniciando = true;
      _mensajeEstado = 'Verificando permisos y conjunto de videos...';
    });

    try {
      await _verificarPermisos();

      // Determinar qué videos se necesitan según la cantidad de iteraciones
      final int cantidadVideosRequeridos =
          _iteracionesSeleccionadas < 4 ? _iteracionesSeleccionadas : 4;
      final Map<String, File> mapaVideos = {};
      final List<String> videosFaltantes = [];

      for (int i = 1; i <= cantidadVideosRequeridos; i++) {
        final nombreVideo = 'V$i.mp4';
        final archivo = await _buscarArchivoVideo(nombreVideo);
        if (archivo != null) {
          mapaVideos['V$i'] = archivo;
        } else {
          videosFaltantes.add(nombreVideo);
        }
      }

      if (videosFaltantes.isNotEmpty) {
        setState(() {
          _estaIniciando = false;
          _mensajeEstado =
              'Faltan los siguientes videos en Download/dataset/vid_testing_energetico/:\n${videosFaltantes.join(', ')}';
        });
        return;
      }

      // 1. Consultar porcentaje entero de batería al sistema (batt_start)
      final int battStart = await _bateria.batteryLevel;

      // 2. Crear archivo CSV de salida (resultados_java.csv) y escribir encabezados
      final String rutaDirectorio = await _obtenerDirectorioAlmacenamiento();
      final File archivoCsv = File('$rutaDirectorio/resultados_java.csv');
      if (await archivoCsv.exists()) {
        try {
          await archivoCsv.delete();
        } catch (_) {}
      }
      const String cabeceraCsv =
          'iteracion,video_id,T_grab_s,T_proc_s,T_transf_s,T_iter_s,frames_proc,fps,tam_transf_mb,vel_transf_mb,batt_start,batt_end,battLevelDrops\n';
      await archivoCsv.writeAsString(cabeceraCsv, mode: FileMode.write, flush: true);

      // 3. Activar FLAG_KEEP_SCREEN_ON para que la pantalla no se apague
      await WakelockPlus.enable();

      // 4 y 5. Fijar brillo de pantalla al mínimo (0.01 = 1%)
      await _brilloPantalla.setScreenBrightness(0.01);

      debugPrint(
          '[PRUEBA ENERGIA JAVA] Estado 2 activado. batt_start=$battStart, CSV=${archivoCsv.path}');

      if (!mounted) return;

      // 6. Transición a la pantalla negra minimalista para la ejecución del bucle
      await Navigator.of(context).push(
        MaterialPageRoute(
          builder: (context) => PaginaEjecucionPruebaEnergiaJava(
            ipServidor: _controladorIp.text.trim(),
            battStart: battStart,
            archivoCsv: archivoCsv,
            mapaVideos: mapaVideos,
            rutaDirectorioTemporal: rutaDirectorio,
            totalIteraciones: _iteracionesSeleccionadas,
          ),
        ),
      );

      // Al regresar (cuando finalice la prueba o se cierre)
      await _brilloPantalla.resetScreenBrightness();
      await WakelockPlus.disable();

      if (mounted) {
        setState(() {
          _estaIniciando = false;
          _mensajeEstado = 'Prueba finalizada.';
        });
      }
    } catch (e) {
      debugPrint('[PRUEBA ENERGIA JAVA] Error en inicialización: $e');
      await _brilloPantalla.resetScreenBrightness();
      await WakelockPlus.disable();
      if (mounted) {
        setState(() {
          _estaIniciando = false;
          _mensajeEstado = 'Error al iniciar prueba: $e';
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    return Center(
      child: SingleChildScrollView(
        padding: const EdgeInsets.symmetric(horizontal: 28.0, vertical: 20.0),
        child: Column(
          mainAxisAlignment: MainAxisAlignment.center,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            const Icon(
              Icons.bolt,
              color: Colors.amber,
              size: 56,
            ),
            const SizedBox(height: 12),
            const Text(
              'Prueba Energética — Java-MediaPipe',
              textAlign: TextAlign.center,
              style: TextStyle(
                fontSize: 20,
                fontWeight: FontWeight.bold,
              ),
            ),
            const SizedBox(height: 8),
            const Text(
              'Procesamiento en vivo con inyección de cuadros simulada (30 FPS) y transmisión de sesion_roi.bin al servidor Go.',
              textAlign: TextAlign.center,
              style: TextStyle(fontSize: 13, color: Colors.grey),
            ),
            const SizedBox(height: 24),
            TextField(
              controller: _controladorIp,
              keyboardType: TextInputType.text,
              decoration: const InputDecoration(
                labelText: 'Dirección IP del Servidor Go',
                hintText: 'Ej: 192.168.1.112',
                border: OutlineInputBorder(),
                prefixIcon: Icon(Icons.lan),
              ),
            ),
            const SizedBox(height: 16),
            DropdownButtonFormField<int>(
              value: _iteracionesSeleccionadas,
              decoration: const InputDecoration(
                labelText: 'Cantidad de iteraciones',
                border: OutlineInputBorder(),
                prefixIcon: Icon(Icons.repeat),
              ),
              isExpanded: true,
              items: const [
                DropdownMenuItem(value: 32, child: Text('32 (Prueba completa spec)')),
                DropdownMenuItem(value: 4, child: Text('4 (1 ciclo V1..V4)')),
                DropdownMenuItem(value: 3, child: Text('3 (Prueba rápida V1..V3)')),
                DropdownMenuItem(value: 1, child: Text('1 (Prueba mínima solo V1)')),
              ],
              onChanged: (valor) {
                if (valor != null) {
                  setState(() {
                    _iteracionesSeleccionadas = valor;
                  });
                }
              },
            ),
            const SizedBox(height: 20),
            ElevatedButton.icon(
              onPressed: _estaIniciando ? null : _iniciarPrueba,
              icon: _estaIniciando
                  ? const SizedBox(
                      width: 18,
                      height: 18,
                      child: CircularProgressIndicator(strokeWidth: 2, color: Colors.white),
                    )
                  : const Icon(Icons.play_arrow),
              label: Text(_estaIniciando ? 'Iniciando...' : 'Comenzar Prueba'),
              style: ElevatedButton.styleFrom(
                padding: const EdgeInsets.symmetric(vertical: 14),
                textStyle: const TextStyle(fontSize: 16, fontWeight: FontWeight.bold),
              ),
            ),
            if (_mensajeEstado != null) ...[
              const SizedBox(height: 16),
              Text(
                _mensajeEstado!,
                textAlign: TextAlign.center,
                style: TextStyle(
                  fontSize: 13,
                  color: _mensajeEstado!.startsWith('Error') || _mensajeEstado!.startsWith('Faltan')
                      ? Colors.red
                      : Colors.blueGrey,
                ),
              ),
            ],
          ],
        ),
      ),
    );
  }
}

/// Pantalla de Ejecución y Resumen Final (Estados 2, 3 y 4 de la spec para Java-MediaPipe).
class PaginaEjecucionPruebaEnergiaJava extends StatefulWidget {
  final String ipServidor;
  final int battStart;
  final File archivoCsv;
  final Map<String, File> mapaVideos;
  final String rutaDirectorioTemporal;
  final int totalIteraciones;

  const PaginaEjecucionPruebaEnergiaJava({
    super.key,
    required this.ipServidor,
    required this.battStart,
    required this.archivoCsv,
    required this.mapaVideos,
    required this.rutaDirectorioTemporal,
    required this.totalIteraciones,
  });

  @override
  State<PaginaEjecucionPruebaEnergiaJava> createState() =>
      _PaginaEjecucionPruebaEnergiaJavaState();
}

class _PaginaEjecucionPruebaEnergiaJavaState
    extends State<PaginaEjecucionPruebaEnergiaJava> {
  static const MethodChannel _canalPlataforma = MethodChannel('benchmark_channel');
  final Battery _bateria = Battery();
  final ScreenBrightness _brilloPantalla = ScreenBrightness();

  int _iteracionActual = 1;
  bool _estaFinalizado = false;
  int? _battEnd;
  int? _battLevelDrops;
  String? _mensajeError;

  @override
  void initState() {
    super.initState();
    // Iniciar bucle de ejecución de la prueba energética
    WidgetsBinding.instance.addPostFrameCallback((_) {
      _ejecutarBuclePrueba();
    });
  }

  /// Bucle principal de ejecución de las N iteraciones (Estado 3 de la spec)
  Future<void> _ejecutarBuclePrueba() async {
    try {
      final String rutaSalidaBin = '${widget.rutaDirectorioTemporal}/sesion_roi.bin';

      for (int k = 1; k <= widget.totalIteraciones; k++) {
        if (!mounted) return;

        setState(() {
          _iteracionActual = k;
        });

        // 1. Determinar el video según la secuencia cíclica ((k - 1) mod 4) + 1
        final int indiceVideo = ((k - 1) % 4) + 1;
        final String idVideo = 'V$indiceVideo';
        final File? archivoVideo = widget.mapaVideos[idVideo];

        if (archivoVideo == null || !await archivoVideo.exists()) {
          throw FileSystemException('Video no disponible para la iteración', idVideo);
        }

        // Imprimir en terminal únicamente la iteración en curso
        print('Iteración número $k');

        // 2. Etapa 1 — T_grab: en Java es 0.000 (captura y procesamiento en vivo)
        const double tGrabS = 0.000;

        // 3. Etapa 2 — T_proc: Inyección de frames a 30 FPS y procesamiento MediaPipe en Java
        // Se ejecuta InyectorVideoMediaPipe en Java y genera sesion_roi.bin
        final Map<dynamic, dynamic> resultadosNativos =
            await _canalPlataforma.invokeMethod('procesarVideoEnergia', {
          'videoPath': archivoVideo.path,
          'outputBinPath': rutaSalidaBin,
          'hilos': 4,
          'lotes': 10,
        });

        final double tProcS = (resultadosNativos['tProcS'] as num).toDouble();
        final int framesProc = (resultadosNativos['framesProc'] as num).toInt();
        final double fps = (resultadosNativos['fps'] as num).toDouble();

        final File archivoBinarioGenerado = File(rutaSalidaBin);
        if (!await archivoBinarioGenerado.exists()) {
          throw FileSystemException(
              'No se generó el archivo sesion_roi.bin esperado', rutaSalidaBin);
        }

        // 4. Etapa 3 — T_transf: Transferencia HTTP de sesion_roi.bin al servidor Go
        final double tTransfS = await ServicioTransferencia.subirArchivoBinarioRoi(
          ipServidor: widget.ipServidor,
          archivoBinario: archivoBinarioGenerado,
        );

        // 5. Cálculo de tiempo total de la iteración: T_iter = T_grab + T_proc + T_transf
        final double tIterS = tGrabS + tProcS + tTransfS;

        // 6. En la iteración final se registra batt_end y battLevelDrops; en las anteriores '-'
        String battEndStr = '-';
        String battLevelDropsStr = '-';

        if (k == widget.totalIteraciones) {
          final int battEnd = await _bateria.batteryLevel;
          final int battLevelDrops = widget.battStart - battEnd;
          _battEnd = battEnd;
          _battLevelDrops = battLevelDrops;
          battEndStr = '$battEnd';
          battLevelDropsStr = '$battLevelDrops';
        }

        // 7. Escritura inmediata (append + flush) en resultados_java.csv
        final int tamanoBytesBin = await archivoBinarioGenerado.length();
        final double tamTransfMb = tamanoBytesBin / (1024.0 * 1024.0);
        final double velTransfMb = tTransfS > 0 ? (tamTransfMb / tTransfS) : 0.0;

        final String filaCsv =
            '$k,$idVideo,${tGrabS.toStringAsFixed(3)},${tProcS.toStringAsFixed(3)},${tTransfS.toStringAsFixed(3)},${tIterS.toStringAsFixed(3)},$framesProc,${fps.toStringAsFixed(2)},${tamTransfMb.toStringAsFixed(2)},${velTransfMb.toStringAsFixed(2)},${widget.battStart},$battEndStr,$battLevelDropsStr\n';

        await widget.archivoCsv.writeAsString(filaCsv, mode: FileMode.append, flush: true);
      }

      // Finalización exitosa: restaurar brillo del sistema y liberar wakelock
      await _brilloPantalla.resetScreenBrightness();
      await WakelockPlus.disable();

      if (mounted) {
        setState(() {
          _estaFinalizado = true;
        });
      }
    } catch (e, stack) {
      debugPrint('[PRUEBA ENERGIA JAVA] Error en ejecución del bucle: $e\n$stack');
      await _brilloPantalla.resetScreenBrightness();
      await WakelockPlus.disable();
      if (mounted) {
        setState(() {
          _mensajeError = 'Error durante la ejecución: $e';
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    if (_estaFinalizado) {
      // Estado 4: Pantalla de Resumen Final
      return Scaffold(
        backgroundColor: Colors.white,
        body: SafeArea(
          child: Padding(
            padding: const EdgeInsets.all(24.0),
            child: Column(
              mainAxisAlignment: MainAxisAlignment.center,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                const Icon(Icons.check_circle_outline, color: Colors.green, size: 72),
                const SizedBox(height: 16),
                Text(
                  'Prueba Finalizada (${widget.totalIteraciones}/${widget.totalIteraciones})',
                  textAlign: TextAlign.center,
                  style: const TextStyle(fontSize: 22, fontWeight: FontWeight.bold),
                ),
                const SizedBox(height: 24),
                Card(
                  elevation: 2,
                  child: Padding(
                    padding: const EdgeInsets.all(16.0),
                    child: Column(
                      children: [
                        _construirFilaResumen('Batería inicial (batt_start):', '${widget.battStart}%'),
                        const Divider(),
                        _construirFilaResumen('Batería final (batt_end):', '$_battEnd%'),
                        const Divider(),
                        _construirFilaResumen(
                          'Caída de batería (battLevelDrops):',
                          '$_battLevelDrops%',
                          esDestacado: true,
                        ),
                      ],
                    ),
                  ),
                ),
                const SizedBox(height: 16),
                Text(
                  'Archivo CSV generado en:\n${widget.archivoCsv.path}',
                  textAlign: TextAlign.center,
                  style: const TextStyle(fontSize: 12, color: Colors.grey),
                ),
                const SizedBox(height: 28),
                ElevatedButton(
                  onPressed: () => Navigator.of(context).pop(),
                  child: const Text('Volver al Menú'),
                ),
              ],
            ),
          ),
        ),
      );
    }

    if (_mensajeError != null) {
      return Scaffold(
        backgroundColor: Colors.black,
        body: Center(
          child: Padding(
            padding: const EdgeInsets.all(24.0),
            child: Column(
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                const Icon(Icons.error_outline, color: Colors.redAccent, size: 48),
                const SizedBox(height: 16),
                Text(
                  _mensajeError!,
                  textAlign: TextAlign.center,
                  style: const TextStyle(color: Colors.white, fontSize: 14),
                ),
                const SizedBox(height: 24),
                ElevatedButton(
                  onPressed: () async {
                    await _brilloPantalla.resetScreenBrightness();
                    await WakelockPlus.disable();
                    if (mounted) Navigator.of(context).pop();
                  },
                  child: const Text('Cerrar'),
                ),
              ],
            ),
          ),
        ),
      );
    }

    // Estados 2 y 3: Pantalla negra absoluta (#000000) con texto minimalista (#222222)
    return PopScope(
      canPop: false,
      child: Scaffold(
        backgroundColor: const Color(0xFF000000),
        body: Center(
          child: Text(
            'Iteración $_iteracionActual/${widget.totalIteraciones}',
            style: const TextStyle(
              color: Color(0xFF222222),
              fontSize: 24,
              fontWeight: FontWeight.w600,
              letterSpacing: 1.2,
            ),
          ),
        ),
      ),
    );
  }

  Widget _construirFilaResumen(String etiqueta, String valor, {bool esDestacado = false}) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 6.0),
      child: Row(
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          Text(
            etiqueta,
            style: TextStyle(
              fontSize: 14,
              fontWeight: esDestacado ? FontWeight.bold : FontWeight.normal,
            ),
          ),
          Text(
            valor,
            style: TextStyle(
              fontSize: 15,
              fontWeight: FontWeight.bold,
              color: esDestacado ? Colors.blueAccent : Colors.black87,
            ),
          ),
        ],
      ),
    );
  }
}
