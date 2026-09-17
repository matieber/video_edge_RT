import 'dart:io';
import 'dart:math';
import 'package:flutter/material.dart';
import 'package:permission_handler/permission_handler.dart';

import 'package:capture_upload_video/VideoPreProcessor.dart';

class TestRunner {
  final String rutaBase = "/storage/emulated/0/Download/dataset/";

  // Configura numThreads a 1, 4 u 8 segun la prueba a ejecutar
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

    final random = Random();
    final archivoVideo = videos[random.nextInt(videos.length)];
    String nombreArchivo = archivoVideo.path.split('/').last;

    print("Video elegido: $nombreArchivo");
    ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('Procesando Java SharedMemory ($numThreads Threads): $nombreArchivo'))
    );

    final javaProcessor = VideoPreProcessor();

    // Pausa breve de enfriamiento termico
    await Future.delayed(const Duration(seconds: 2));

    print("--- Corriendo Java SharedMemory ($numThreads Threads) ---");
    final swJava = Stopwatch()..start();
    try {
      // Invocamos Java, que procesa y guarda directamente en bench.csv
      await javaProcessor.preProcessVideo(
        archivoVideo.path,
        numThreads: numThreads,
      );
    } catch (e) {
      print("Fallo Java: $e");
    }
    swJava.stop();

    ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Datos guardados en bench.csv'))
    );
  }
}