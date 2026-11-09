import 'dart:io';
import 'package:flutter/material.dart';
import 'package:battery_plus/battery_plus.dart';
import 'package:screen_brightness/screen_brightness.dart';
import 'package:wakelock_plus/wakelock_plus.dart';
import 'package:path_provider/path_provider.dart';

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

  @override
  void dispose() {
    _ipController.dispose();
    super.dispose();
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

  Future<void> _startTest() async {
    setState(() {
      _isStarting = true;
      _statusMessage = 'Inicializando prueba...';
    });

    try {
      // 1. Consultar porcentaje entero de batería al sistema (batt_start)
      final int battStart = await _battery.batteryLevel;

      // 2. Crear archivo CSV de salida y escribir encabezados
      final String dirPath = await _getStorageDirectory();
      final File csvFile = File('$dirPath/resultados_flutter.csv');
      const String csvHeader =
          'iteracion,video_id,T_grab_s,T_proc_s,T_transf_s,T_iter_s,batt_start,batt_end,battLevelDrops\n';
      await csvFile.writeAsString(csvHeader, mode: FileMode.write, flush: true);

      // 3. Activar FLAG_KEEP_SCREEN_ON
      await WakelockPlus.enable();

      // 4 & 5. Fijar brillo de pantalla al mínimo (0.01 = 1%)
      await _screenBrightness.setScreenBrightness(0.01);

      debugPrint('[TEST ENERGIA] Estado 2 activado. batt_start=$battStart, CSV=${csvFile.path}');

      if (!mounted) return;

      // 6. Transición a la pantalla negra completa (Estado 2)
      await Navigator.of(context).push(
        MaterialPageRoute(
          builder: (context) => EnergyTestExecutionPage(
            serverIp: _ipController.text.trim(),
            battStart: battStart,
            csvPath: csvFile.path,
          ),
        ),
      );

      // Al regresar (cuando finalice la prueba o se cierre)
      await _screenBrightness.resetScreenBrightness();
      await WakelockPlus.disable();

      if (mounted) {
        setState(() {
          _isStarting = false;
          _statusMessage = 'Prueba finalizada o detenida.';
        });
      }
    } catch (e) {
      debugPrint('[TEST ENERGIA] Error en inicialización: $e');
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
              'Modo de evaluación: 32 iteraciones continuas (Edge AI + Transferencia).',
              textAlign: TextAlign.center,
              style: TextStyle(fontSize: 13, color: Colors.grey),
            ),
            const SizedBox(height: 28),
            TextField(
              controller: _ipController,
              keyboardType: TextInputType.text,
              decoration: const InputDecoration(
                labelText: 'Dirección IP del servidor',
                helperText: 'Puerto fijo: 8080 (http://<IP>:8080/upload)',
                border: OutlineInputBorder(),
                prefixIcon: Icon(Icons.computer),
              ),
            ),
            const SizedBox(height: 24),
            ElevatedButton.icon(
              onPressed: _isStarting ? null : _startTest,
              icon: const Icon(Icons.play_arrow),
              label: Text(
                _isStarting ? 'Iniciando...' : 'Comenzar Prueba',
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

/// Estado 2 y 3: Pantalla negra completa (#000000) con texto minimalista (#222222)
class EnergyTestExecutionPage extends StatefulWidget {
  final String serverIp;
  final int battStart;
  final String csvPath;

  const EnergyTestExecutionPage({
    super.key,
    required this.serverIp,
    required this.battStart,
    required this.csvPath,
  });

  @override
  State<EnergyTestExecutionPage> createState() => _EnergyTestExecutionPageState();
}

class _EnergyTestExecutionPageState extends State<EnergyTestExecutionPage> {
  int _currentIteration = 1;
  final int _totalIterations = 32;

  @override
  void initState() {
    super.initState();
    // En la etapa 2.1 el entregable es verificar la UI en Estado 2 y la creación del CSV con headers.
    // Las etapas 2.2 a 2.5 integrarán la simulación de grabación, procesamiento IA diferido,
    // transferencia HTTP y el bucle de 32 iteraciones.
  }

  @override
  Widget build(BuildContext context) {
    return PopScope(
      canPop: false, // Previene salir accidentalmente durante la prueba
      child: Scaffold(
        backgroundColor: Colors.black, // #000000 absoluto
        body: Center(
          child: Text(
            'Iteración $_currentIteration/$_totalIterations',
            style: const TextStyle(
              color: Color(0xFF222222), // Gris oscuro minimalista OLED
              fontSize: 24,
              fontWeight: FontWeight.bold,
              letterSpacing: 1.2,
            ),
          ),
        ),
      ),
    );
  }
}
