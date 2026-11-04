import 'dart:io';
import 'package:flutter/material.dart';
import 'package:permission_handler/permission_handler.dart';

class TestRunner {
  final String rutaCsvLive = "/storage/emulated/0/Download/dataset/resultados_live.csv";

  Future<void> procesarResultadosNativos(
      BuildContext context, 
      int hilos,
      int lotes,
      int duracion, 
      int hardwareTotales, 
      int enRam,
      int procesadosTotal,
      int caras,
      int procesadosStream,
      int procesadosVaciado,
      double tiempoVaciado,
      // Iteracion 1: Nuevos campos de telemetria
      double variacionExposicionMs,
      int variacionIso,
      int bytesTotalesRoi,
      double kbPorSegundoPorRegion,
      double tiempoPromedioExtraccionMs,
      // Iteracion 3: Metricas de escritura a disco
      double tiempoEscrituraDiscoMs,
      int framesEscritosDisco) async {
    
    double fpsCamaraReal = hardwareTotales / duracion;
    double fpsModeloStream = procesadosStream / duracion;
    double fpsVaciado = (tiempoVaciado > 0 && procesadosVaciado > 0)
        ? (procesadosVaciado / tiempoVaciado)
        : 0.0;

    String msjLog = """
    --- RESULTADOS EDGE RT ---
    Configuracion: FaceLandmarker MediaPipe $hilos Hilos $lotes Lotes
    Duracion Stream: ${duracion}s
    Tiempo Vaciado: ${tiempoVaciado.toStringAsFixed(2)}s
    Fotos Sensor: $hardwareTotales
    Guardadas RAM: $enRam
    Procesados Total: $procesadosTotal
    Rostros Detectados: $caras
    Proc. en Stream: $procesadosStream (FPS: ${fpsModeloStream.toStringAsFixed(2)})
    Proc. en Vaciado: $procesadosVaciado (FPS: ${fpsVaciado.toStringAsFixed(2)})
    --- TELEMETRIA ISP (Iteracion 1) ---
    Variacion Exposicion: ${variacionExposicionMs.toStringAsFixed(4)} ms
    Variacion ISO: $variacionIso
    Bytes Totales ROI: $bytesTotalesRoi
    KB/s por Region: ${kbPorSegundoPorRegion.toStringAsFixed(4)}
    Tiempo Prom. Extraccion: ${tiempoPromedioExtraccionMs.toStringAsFixed(4)} ms
    --- ESCRITURA DISCO (Iteracion 3) ---
    Frames Escritos a Disco: $framesEscritosDisco
    Tiempo Escritura Disco: ${tiempoEscrituraDiscoMs.toStringAsFixed(2)} ms
    -------------------------------------
    """;
    
    print(msjLog);

    await _guardarEnCsv(
        hilos,
        lotes,
        duracion, 
        hardwareTotales, 
        enRam, 
        procesadosTotal, 
        caras, 
        procesadosStream, 
        procesadosVaciado, 
        tiempoVaciado, 
        fpsCamaraReal, 
        fpsModeloStream,
        fpsVaciado,
        variacionExposicionMs,
        variacionIso,
        bytesTotalesRoi,
        kbPorSegundoPorRegion,
        tiempoPromedioExtraccionMs,
        tiempoEscrituraDiscoMs,
        framesEscritosDisco);
  }

  Future<void> _guardarEnCsv(
      int hilos, int lotes, int duracion, int hardTotales, int ram, int procTot, int caras, 
      int procStream, int procVaciado, double tiempoVac, double fpsCam, double fpsMod, double fpsVac,
      double varExposicionMs, int varIso, int bytesRoi, double kbsPorRegion, double tiempoPromExtMs,
      double tiempoEscrituraDiscoMs, int framesEscritosDisco) async {
    
    if (!await Permission.manageExternalStorage.isGranted) {
      await Permission.manageExternalStorage.request();
    }
    
    final archivoCsv = File(rutaCsvLive);
    if (!await archivoCsv.exists()) {
      // Cabecera con todos los campos incluyendo Iteracion 3
      await archivoCsv.writeAsString(
        "Configuracion,Duracion_s,Disp_Hardware,Guardados_RAM,Procesados_Total,Caras_Detectadas,"
        "Proc_Stream,Proc_Vaciado,Tiempo_Vaciado_s,FPS_Camara,FPS_Modelo_Stream,FPS_Vaciado,"
        "Var_Exposicion_ms,Var_ISO,Bytes_ROI,KB_s_por_Region,Tiempo_Prom_Extraccion_ms,"
        "Tiempo_Escritura_Disco_ms,Frames_Escritos_Disco\n"
      );
    }

    String configuracion = "FaceLandmarker $hilos Hilos $lotes Lotes";
    String lineaDatos = "$configuracion,$duracion,$hardTotales,$ram,$procTot,$caras,"
        "$procStream,$procVaciado,${tiempoVac.toStringAsFixed(2)},"
        "${fpsCam.toStringAsFixed(2)},${fpsMod.toStringAsFixed(2)},${fpsVac.toStringAsFixed(2)},"
        "${varExposicionMs.toStringAsFixed(4)},$varIso,$bytesRoi,"
        "${kbsPorRegion.toStringAsFixed(4)},${tiempoPromExtMs.toStringAsFixed(4)},"
        "${tiempoEscrituraDiscoMs.toStringAsFixed(2)},$framesEscritosDisco\n";

    await archivoCsv.writeAsString(lineaDatos, mode: FileMode.append);
  }
}