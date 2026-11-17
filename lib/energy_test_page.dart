import 'dart:io';
import 'package:flutter/material.dart';
import 'package:battery_plus/battery_plus.dart';
import 'package:screen_brightness/screen_brightness.dart';
import 'package:wakelock_plus/wakelock_plus.dart';
import 'package:path_provider/path_provider.dart';
import 'package:permission_handler/permission_handler.dart';
import 'recording_simulator.dart';
import 'video_transfer_service.dart';
import 'video_checker.dart';

/// Pantalla Estado 1: Configuración Previa (Pre-Test)
/// Se muestra en la pestaña central de CameraPage.
class EnergyTestPage extends StatefulWidget {
  const EnergyTestPage({super.key});

  @override
  State<EnergyTestPage> createState() => _EnergyTestPageState();
}

class _EnergyTestPageState extends State<EnergyTestPage> {
  final TextEditingController _ipController = TextEditingController(text: '192.168.1.112');
  final Battery _battery = Battery();
  final ScreenBrightness _screenBrightness = ScreenBrightness();

  String? _statusMessage;
  bool _isStarting = false;
  int _selectedIterations = 32; // 32 para prueba real de lab, 4 para prueba rápida de desarrollo

  @override
  void dispose() {
    _ipController.dispose();
    super.dispose();
  }

  Future<void> _checkPermissions() async {
    if (Platform.isAndroid) {
      if (await Permission.manageExternalStorage.isDenied) {
        await Permission.manageExternalStorage.request();
      }
      if (await Permission.storage.isDenied) {
        await Permission.storage.request();
      }
    }
  }

  Future<String> _getStorageDirectory() async {
    try {
      final downloadDir = Directory('/storage/emulated/0/Download');
      if (await downloadDir.exists()) {
        return downloadDir.path;
      }
    } catch (_) {}

    try {
      final extDir = await getExternalStorageDirectory();
      if (extDir != null && await extDir.exists()) {
        return extDir.path;
      }
    } catch (_) {}

    final appDocDir = await getApplicationDocumentsDirectory();
    return appDocDir.path;
  }

  /// Busca el archivo de video en la ruta indicada por el usuario y variantes posibles
  Future<File?> _findVideoFile(String filename) async {
    final candidatePaths = [
      '/storage/emulated/0/Download/dataset/vid_testing_energetico/$filename',
      '/storage/emulated/0/Downloads/dataset/vid_testing_energetico/$filename',
      '/sdcard/Download/dataset/vid_testing_energetico/$filename',
      '/storage/emulated/0/Download/$filename',
    ];

    for (final path in candidatePaths) {
      final file = File(path);
      if (await file.exists()) {
        return file;
      }
    }
    return null;
  }

  Future<void> _startTest() async {
    setState(() {
      _isStarting = true;
      _statusMessage = 'Verificando permisos y conjunto de videos...';
    });

    try {
      await _checkPermissions();

      // Determinar qué videos se necesitan según la cantidad de iteraciones
      // (por ejemplo: si son 3 iteraciones, solo se necesitan V1, V2 y V3)
      final int neededVideosCount = _selectedIterations < 4 ? _selectedIterations : 4;
      final Map<String, File> videosMap = {};
      final List<String> missingVideos = [];

      for (int i = 1; i <= neededVideosCount; i++) {
        final videoName = 'V$i.mp4';
        final file = await _findVideoFile(videoName);
        if (file != null) {
          videosMap['V$i'] = file;
        } else {
          missingVideos.add(videoName);
        }
      }

      if (missingVideos.isNotEmpty) {
        setState(() {
          _isStarting = false;
          _statusMessage =
              'Faltan los siguientes videos en Download/dataset/vid_testing_energetico/:\n${missingVideos.join(', ')}';
        });
        return;
      }

      // Asegurar que la carpeta temporal de frames esté limpia antes de iniciar la prueba
      await FrameChecker().cleanTempFrames();

      // 1. Consultar porcentaje entero de batería al sistema (batt_start)
      final int battStart = await _battery.batteryLevel;

      // 2. Crear archivo CSV de salida y escribir encabezados
      final String dirPath = await _getStorageDirectory();
      final File csvFile = File('$dirPath/resultados_flutter.csv');
      if (await csvFile.exists()) {
        try {
          await csvFile.delete();
        } catch (_) {}
      }
      const String csvHeader =
          'iteracion,video_id,T_grab_s,T_proc_s,T_transf_s,T_iter_s,frames_proc,fps,tam_transf_mb,vel_transf_mb,batt_start,batt_end,battLevelDrops\n';
      await csvFile.writeAsString(csvHeader, mode: FileMode.write, flush: true);

      // 3. Activar FLAG_KEEP_SCREEN_ON
      await WakelockPlus.enable();

      // 4 & 5. Fijar brillo de pantalla al mínimo (0.01 = 1%)
      await _screenBrightness.setScreenBrightness(0.01);

      debugPrint('[TEST ENERGIA] Estado 2 activado. batt_start=$battStart, CSV=${csvFile.path}');

      if (!mounted) return;

      // 6. Transición a la pantalla negra completa para ejecutar el bucle
      await Navigator.of(context).push(
        MaterialPageRoute(
          builder: (context) => EnergyTestExecutionPage(
            serverIp: _ipController.text.trim(),
            battStart: battStart,
            csvFile: csvFile,
            videosMap: videosMap,
            tempDirPath: dirPath,
            totalIterations: _selectedIterations,
          ),
        ),
      );

      // Al regresar (cuando finalice la prueba o se cierre)
      await _screenBrightness.resetScreenBrightness();
      await WakelockPlus.disable();

      if (mounted) {
        setState(() {
          _isStarting = false;
          _statusMessage = 'Prueba finalizada.';
        });
      }
    } catch (e) {
      debugPrint('[TEST ENERGIA] Error en inicialización: $e');
      await _screenBrightness.resetScreenBrightness();
      await WakelockPlus.disable();
      if (mounted) {
        setState(() {
          _isStarting = false;
          _statusMessage = 'Error al iniciar prueba: $e';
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
              'Prueba de Consumo Energético',
              textAlign: TextAlign.center,
              style: TextStyle(
                fontSize: 20,
                fontWeight: FontWeight.bold,
              ),
            ),
            const SizedBox(height: 8),
            const Text(
              'Versión Flutter: Grabación simulada + Edge AI diferido + Transferencia HTTP.',
              textAlign: TextAlign.center,
              style: TextStyle(fontSize: 13, color: Colors.grey),
            ),
            const SizedBox(height: 24),
            TextField(
              controller: _ipController,
              keyboardType: TextInputType.text,
              decoration: const InputDecoration(
                labelText: 'Dirección IP del servidor Go',
                helperText: 'Puerto fijo: 8080 (http://<IP>:8080/upload)',
                border: OutlineInputBorder(),
                prefixIcon: Icon(Icons.computer),
              ),
            ),
            const SizedBox(height: 16),
            DropdownButtonFormField<int>(
              value: _selectedIterations,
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
              onChanged: (val) {
                if (val != null) {
                  setState(() {
                    _selectedIterations = val;
                  });
                }
              },
            ),
            const SizedBox(height: 20),
            ElevatedButton.icon(
              onPressed: _isStarting ? null : _startTest,
              icon: const Icon(Icons.play_arrow),
              label: Text(
                _isStarting ? 'Iniciando...' : 'Comenzar Prueba ($_selectedIterations iter)',
                style: const TextStyle(fontSize: 16, fontWeight: FontWeight.bold),
              ),
              style: ElevatedButton.styleFrom(
                padding: const EdgeInsets.symmetric(vertical: 14),
                backgroundColor: Colors.blueAccent,
                foregroundColor: Colors.white,
              ),
            ),
            if (_statusMessage != null) ...[
              const SizedBox(height: 16),
              Text(
                _statusMessage!,
                textAlign: TextAlign.center,
                style: const TextStyle(color: Colors.redAccent, fontSize: 13),
              ),
            ],
          ],
        ),
      ),
    );
  }
}

/// Estado 2, 3 y 4: Pantalla negra (#000000) con texto minimalista (#222222)
/// y vista de resumen final al completar la iteración N.
class EnergyTestExecutionPage extends StatefulWidget {
  final String serverIp;
  final int battStart;
  final File csvFile;
  final Map<String, File> videosMap;
  final String tempDirPath;
  final int totalIterations;

  const EnergyTestExecutionPage({
    super.key,
    required this.serverIp,
    required this.battStart,
    required this.csvFile,
    required this.videosMap,
    required this.tempDirPath,
    required this.totalIterations,
  });

  @override
  State<EnergyTestExecutionPage> createState() => _EnergyTestExecutionPageState();
}

class _EnergyTestExecutionPageState extends State<EnergyTestExecutionPage> {
  final Battery _battery = Battery();
  final FrameChecker _frameChecker = FrameChecker();
  final ScreenBrightness _screenBrightness = ScreenBrightness();

  int _currentIteration = 1;
  bool _isRunning = true;
  String? _errorMessage;

  // Métricas finales (Estado 4)
  int _battEnd = 0;
  int _battLevelDrops = 0;

  @override
  void initState() {
    super.initState();
    _executeTestLoop();
  }

  @override
  void dispose() {
    _frameChecker.dispose();
    super.dispose();
  }

  Future<void> _executeTestLoop() async {
    debugPrint('[TEST ENERGIA] Iniciando bucle de ${widget.totalIterations} iteraciones...');

    try {
      for (int k = 1; k <= widget.totalIterations; k++) {
        if (!mounted) return;

        setState(() {
          _currentIteration = k;
        });

        // Secuencia cíclica: V1, V2, V3, V4, V1... => ((k - 1) % 4) + 1
        final int videoIndex = ((k - 1) % 4) + 1;
        final String videoId = 'V$videoIndex';
        final File videoFile = widget.videosMap[videoId]!;

        debugPrint('========================================================');
        debugPrint('[TEST ENERGIA] Iteración $k/${widget.totalIterations} — Video: $videoId');
        debugPrint('========================================================');

        // -----------------------------------------------------------------
        // ETAPA 1 — Grabación Real de 60s y Descarte (T_grab)
        // -----------------------------------------------------------------
        debugPrint('[TEST ENERGIA] [Iteración $k] Etapa 1: T_grab (grabación real 60s)...');
        final double tGrab = await RecordingSimulator.simulate();
        debugPrint('[TEST ENERGIA] [Iteración $k] T_grab_s = ${tGrab.toStringAsFixed(3)} s');

        // -----------------------------------------------------------------
        // ETAPA 2 — Procesamiento en el Borde IA Diferido (T_proc)
        // -----------------------------------------------------------------
        debugPrint('[TEST ENERGIA] [Iteración $k] Etapa 2: T_proc (FaceMesh ML Kit)...');
        final ProcessingResult procResult =
            await _frameChecker.processVideoForEnergyTest(videoFile.path);
        final double tProc = procResult.tProcSeconds;
        final int framesProc = procResult.totalFrames;
        final double fps = procResult.fps;
        debugPrint(
            '[TEST ENERGIA] [Iteración $k] T_proc_s = ${tProc.toStringAsFixed(3)} s, frames = $framesProc, fps = ${fps.toStringAsFixed(2)}');

        // -----------------------------------------------------------------
        // ETAPA 3 — Transferencia al Servidor Go (T_transf)
        // -----------------------------------------------------------------
        debugPrint('[TEST ENERGIA] [Iteración $k] Etapa 3: T_transf HTTP POST...');
        final double tTransf = await VideoTransferService.uploadVideo(
          serverIp: widget.serverIp,
          videoFile: videoFile,
        );
        debugPrint('[TEST ENERGIA] [Iteración $k] T_transf_s = ${tTransf.toStringAsFixed(3)} s');

        // -----------------------------------------------------------------
        // TIEMPO TOTAL DE LA ITERACIÓN: T_iter = T_grab + T_proc + T_transf
        // -----------------------------------------------------------------
        final double tIter = tGrab + tProc + tTransf;
        debugPrint('[TEST ENERGIA] [Iteración $k] T_iter_s = ${tIter.toStringAsFixed(3)} s');

        // -----------------------------------------------------------------
        // GUARDADO INCREMENTAL EN CSV (Append + Flush)
        // -----------------------------------------------------------------
        final int videoSizeBytes = await videoFile.length();
        final double tamTransfMb = videoSizeBytes / (1024.0 * 1024.0);
        final double velTransfMb = tTransf > 0 ? (tamTransfMb / tTransf) : 0.0;

        if (k < widget.totalIterations) {
          final String row =
              '$k,$videoId,${tGrab.toStringAsFixed(3)},${tProc.toStringAsFixed(3)},${tTransf.toStringAsFixed(3)},${tIter.toStringAsFixed(3)},$framesProc,${fps.toStringAsFixed(2)},${tamTransfMb.toStringAsFixed(2)},${velTransfMb.toStringAsFixed(2)},${widget.battStart},-,-\n';
          await widget.csvFile.writeAsString(row, mode: FileMode.append, flush: true);
          debugPrint('[TEST ENERGIA] [Iteración $k] Fila registrada en CSV (parcial).');
        } else {
          // ---------------------------------------------------------------
          // ESTADO 4: Finalización en la última iteración
          // ---------------------------------------------------------------
          _battEnd = await _battery.batteryLevel;
          _battLevelDrops = widget.battStart - _battEnd;

          final String finalRow =
              '$k,$videoId,${tGrab.toStringAsFixed(3)},${tProc.toStringAsFixed(3)},${tTransf.toStringAsFixed(3)},${tIter.toStringAsFixed(3)},$framesProc,${fps.toStringAsFixed(2)},${tamTransfMb.toStringAsFixed(2)},${velTransfMb.toStringAsFixed(2)},${widget.battStart},$_battEnd,$_battLevelDrops\n';
          await widget.csvFile.writeAsString(finalRow, mode: FileMode.append, flush: true);
          debugPrint('[TEST ENERGIA] [Iteración $k] Fila final registrada en CSV. batt_start=${widget.battStart}, batt_end=$_battEnd, battLevelDrops=$_battLevelDrops');
        }
      }

      // Limpieza final post-prueba: se eliminan los frames temporales habiendo ya registrado batt_end
      // para dejar el almacenamiento limpio sin alterar las métricas de consumo de la prueba.
      await _frameChecker.cleanTempFrames();

      // Restaurar brillo y finalizar Estado 3 -> Estado 4
      await _screenBrightness.resetScreenBrightness();
      await WakelockPlus.disable();

      if (mounted) {
        setState(() {
          _isRunning = false;
        });
      }
    } catch (e, stack) {
      debugPrint('[TEST ENERGIA] ERROR FATAL EN BUCLE: $e\n$stack');

      // Salvaguarda: registrar batt_end y battLevelDrops en la última iteración completada del CSV
      try {
        _battEnd = await _battery.batteryLevel;
        _battLevelDrops = widget.battStart - _battEnd;
        if (await widget.csvFile.exists()) {
          final List<String> lines = await widget.csvFile.readAsLines();
          if (lines.length > 1) {
            final String lastLine = lines.last;
            if (lastLine.endsWith(',-,-')) {
              lines[lines.length - 1] =
                  '${lastLine.substring(0, lastLine.length - 4)},$_battEnd,$_battLevelDrops';
              await widget.csvFile.writeAsString('${lines.join('\n')}\n',
                  mode: FileMode.write, flush: true);
              debugPrint(
                  '[TEST ENERGIA] Salvaguarda aplicada en CSV: batt_end=$_battEnd, battLevelDrops=$_battLevelDrops');
            }
          }
        }
      } catch (salvaguardaErr) {
        debugPrint('[TEST ENERGIA] Error en salvaguarda de CSV: $salvaguardaErr');
      }

      await _frameChecker.cleanTempFrames();
      await _screenBrightness.resetScreenBrightness();
      await WakelockPlus.disable();

      if (mounted) {
        setState(() {
          _isRunning = false;
          _errorMessage = e.toString();
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    return PopScope(
      canPop: !_isRunning, // Solo permite salir si terminó o falló
      child: Scaffold(
        backgroundColor: Colors.black, // #000000 absoluto
        body: Center(
          child: _isRunning
              ? Text(
                  'Iteración $_currentIteration/${widget.totalIterations}',
                  style: const TextStyle(
                    color: Color(0xFF222222), // Gris oscuro minimalista OLED
                    fontSize: 24,
                    fontWeight: FontWeight.bold,
                    letterSpacing: 1.2,
                  ),
                )
              : _buildSummaryView(),
        ),
      ),
    );
  }

  /// Estado 4: Vista de Resumen Final
  Widget _buildSummaryView() {
    if (_errorMessage != null) {
      return Padding(
        padding: const EdgeInsets.all(24.0),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            const Icon(Icons.error_outline, color: Colors.redAccent, size: 56),
            const SizedBox(height: 14),
            const Text(
              'Error durante la prueba',
              style: TextStyle(color: Colors.white, fontSize: 20, fontWeight: FontWeight.bold),
            ),
            const SizedBox(height: 10),
            Text(
              _errorMessage!,
              textAlign: TextAlign.center,
              style: const TextStyle(color: Colors.white70, fontSize: 13),
            ),
            const SizedBox(height: 24),
            ElevatedButton(
              onPressed: () => Navigator.of(context).pop(),
              child: const Text('Volver'),
            ),
          ],
        ),
      );
    }

    return SingleChildScrollView(
      padding: const EdgeInsets.all(28.0),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.center,
        children: [
          const Icon(Icons.verified, color: Colors.greenAccent, size: 64),
          const SizedBox(height: 16),
          Text(
            'Prueba Finalizada (${widget.totalIterations}/${widget.totalIterations})',
            textAlign: TextAlign.center,
            style: const TextStyle(color: Colors.white, fontSize: 22, fontWeight: FontWeight.bold),
          ),
          const SizedBox(height: 24),
          Container(
            padding: const EdgeInsets.all(16),
            decoration: BoxDecoration(
              color: const Color(0xFF1E1E1E),
              borderRadius: BorderRadius.circular(12),
              border: Border.all(color: Colors.white12),
            ),
            child: Column(
              children: [
                _buildMetricRow('Batería inicial (batt_start):', '${widget.battStart}%'),
                const Divider(color: Colors.white24),
                _buildMetricRow('Batería final (batt_end):', '$_battEnd%'),
                const Divider(color: Colors.white24),
                _buildMetricRow('Caída de batería (battLevelDrops):', '$_battLevelDrops%', highlight: true),
              ],
            ),
          ),
          const SizedBox(height: 20),
          Container(
            padding: const EdgeInsets.all(14),
            decoration: BoxDecoration(
              color: const Color(0xFF1E1E1E),
              borderRadius: BorderRadius.circular(12),
              border: Border.all(color: Colors.white12),
            ),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                const Text(
                  'Archivo CSV generado:',
                  style: TextStyle(color: Colors.grey, fontSize: 12),
                ),
                const SizedBox(height: 4),
                SelectableText(
                  widget.csvFile.path,
                  style: const TextStyle(color: Colors.lightBlueAccent, fontSize: 13),
                ),
              ],
            ),
          ),
          const SizedBox(height: 28),
          ElevatedButton(
            onPressed: () => Navigator.of(context).pop(),
            style: ElevatedButton.styleFrom(
              backgroundColor: Colors.white24,
              padding: const EdgeInsets.symmetric(horizontal: 32, vertical: 12),
            ),
            child: const Text('Volver a Configuración', style: TextStyle(color: Colors.white)),
          ),
        ],
      ),
    );
  }

  Widget _buildMetricRow(String label, String value, {bool highlight = false}) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 6.0),
      child: Row(
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          Text(label, style: const TextStyle(color: Colors.white70, fontSize: 14)),
          Text(
            value,
            style: TextStyle(
              color: highlight ? Colors.amberAccent : Colors.white,
              fontSize: 16,
              fontWeight: FontWeight.bold,
            ),
          ),
        ],
      ),
    );
  }
}
