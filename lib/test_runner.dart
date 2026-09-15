import 'dart:io';
import 'dart:math';
import 'package:flutter/material.dart';
import 'package:permission_handler/permission_handler.dart';

import 'package:capture_upload_video/VideoPreProcessor.dart';
import 'ResultadoBenchmark.dart';

class TestRunner {
  final String rutaBase = "/storage/emulated/0/Download/dataset/";
  final String rutaCsv = "/storage/emulated/0/Download/bench.csv";

  // Se puede cambiar numThreads a 1, 4 u 8 segun la prueba que se este ejecutando
  Future<void> correrTestAleatorio(BuildContext context, {required String nombreCarpeta, int numThreads = 4}) async {
    print("Buscando videos en: $nombreCarpeta");

    if (!await Permission.manageExternalStorage.isGranted) {
      await Permission.manageExternalStorage.request();
    }

    final dir = Directory("$rutaBase$nombreCarpeta/");

    if (!await dir.exists()) {
      print("Error: La carpeta $nombreCarpeta no existe");
      ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text('No existe la carpeta $nombreCarpeta'))
      );
      return;
    }

    List<FileSystemEntity> videos = dir.listSync()
        .where((file) => file.path.endsWith('.mp4'))
        .toList();

    if (videos.isEmpty) {
      print("Error: Carpeta vacia");
      return;
    }

    // Cabecera exacta del bench.csv
    final archivoCsv = File(rutaCsv);
    if (!await archivoCsv.exists() || await archivoCsv.length() == 0) {
      await archivoCsv.writeAsString(
          "Video,Tecnologia,Tiempo_Extraccion_ms,Tiempo_ML_ms,Tiempo_Total_ms,#frames,Caras_Detectadas,FPS_Total\n",
          mode: FileMode.write,
          flush: true
      );
    }

    final random = Random();
    final archivoVideo = videos[random.nextInt(videos.length)];
    String nombreArchivo = archivoVideo.path.split('/').last;

    print("Video elegido: $nombreArchivo");
    ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('Procesando Java ($numThreads Threads): $nombreArchivo'))
    );

    final javaProcessor = VideoPreProcessor();

    // Pausa breve de enfriamiento termico
    await Future.delayed(const Duration(seconds: 2));

    print("--- Corriendo Java ($numThreads Threads) ---");
    final swJava = Stopwatch()..start();
    try {
      ResultadoBenchmark? resultado = await javaProcessor.preProcessVideo(
        archivoVideo.path,
        numThreads: numThreads,
      );
      if (resultado != null) {
        await _guardarEnCsv(archivoCsv, resultado);
      }
    } catch (e) {
      print("Fallo Java: $e");
    }
    swJava.stop();

    ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('Datos guardados en bench.csv'))
    );
  }

  Future<void> _guardarEnCsv(File archivo, ResultadoBenchmark resultado) async {
    await archivo.writeAsString("${resultado.generarLineaCsv()}\n", mode: FileMode.append, flush: true);
    print("Guardado en CSV: ${resultado.generarLineaCsv()}");
  }
}