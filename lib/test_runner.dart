import 'dart:io';
import 'package:flutter/material.dart';
import 'package:permission_handler/permission_handler.dart';

class TestRunner {
  final String rutaCsvLive = "/storage/emulated/0/Download/dataset/resultados_live.csv";

  static const String _cabeceraCsv =
      "Configuracion,Duracion_s,Disp_Hardware,Guardados_RAM,Procesados_Total,Caras_Detectadas,"
      "Proc_Stream,Proc_Vaciado,Tiempo_Vaciado_s,FPS_Camara,FPS_Modelo_Stream,FPS_Vaciado,"
      "Var_Exposicion_ms,Var_ISO,Bytes_ROI,Bytes_ROI_SinCompresion_MB,Bytes_ROI_Comprimido_MB,"
      "Porcentaje_Ahorro,KB_s_por_Region,Tiempo_Prom_Extraccion_ms,"
      "Tiempo_Compresion_ms,Tiempo_Escritura_Disco_ms,Frames_Escritos_Disco\n";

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
      double bytesRoiSinCompresionMb,
      double bytesRoiComprimidoMb,
      double porcentajeAhorro,
      double kbPorSegundoPorRegion,
      double tiempoPromedioExtraccionMs,
      // Iteracion 3: Metricas de compresion y escritura a disco
      double tiempoCompresionMs,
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
    ROI Sin Compresion: ${bytesRoiSinCompresionMb.toStringAsFixed(4)} MB
    ROI Comprimido: ${bytesRoiComprimidoMb.toStringAsFixed(4)} MB
    Porcentaje Ahorro: ${porcentajeAhorro.toStringAsFixed(2)} %
    KB/s por Region: ${kbPorSegundoPorRegion.toStringAsFixed(4)}
    Tiempo Prom. Extraccion: ${tiempoPromedioExtraccionMs.toStringAsFixed(4)} ms
    --- COMPRESION Y ESCRITURA DISCO (Iteracion 3) ---
    Frames Escritos a Disco: $framesEscritosDisco
    Tiempo Compresion: ${tiempoCompresionMs.toStringAsFixed(2)} ms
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
        bytesRoiSinCompresionMb,
        bytesRoiComprimidoMb,
        porcentajeAhorro,
        kbPorSegundoPorRegion,
        tiempoPromedioExtraccionMs,
        tiempoCompresionMs,
        tiempoEscrituraDiscoMs,
        framesEscritosDisco);
  }

  Future<void> _guardarEnCsv(
      int hilos, int lotes, int duracion, int hardTotales, int ram, int procTot, int caras, 
      int procStream, int procVaciado, double tiempoVac, double fpsCam, double fpsMod, double fpsVac,
      double varExposicionMs, int varIso, int bytesRoi,
      double bytesRoiSinCompMb, double bytesRoiCompMb, double porcentajeAhorro,
      double kbsPorRegion, double tiempoPromExtMs,
      double tiempoCompresionMs, double tiempoEscrituraDiscoMs, int framesEscritosDisco) async {
    
    if (!await Permission.manageExternalStorage.isGranted) {
      await Permission.manageExternalStorage.request();
    }
    
    final archivoCsv = File(rutaCsvLive);
    await archivoCsv.parent.create(recursive: true);

    if (await archivoCsv.exists() && await archivoCsv.length() > 0) {
      final primeraLinea = (await archivoCsv.readAsLines()).first.trim();
      if (primeraLinea != _cabeceraCsv.trim()) {
        // Respaldar el CSV anterior si tenia otro esquema de columnas para no romper el formato
        final rutaBackup = "${archivoCsv.parent.path}/resultados_live_previo_${DateTime.now().millisecondsSinceEpoch}.csv";
        await archivoCsv.rename(rutaBackup);
      }
    }

    if (!await archivoCsv.exists() || await archivoCsv.length() == 0) {
      await archivoCsv.writeAsString(_cabeceraCsv);
    }

    String configuracion = "FaceLandmarker $hilos Hilos $lotes Lotes";
    String lineaDatos = "$configuracion,$duracion,$hardTotales,$ram,$procTot,$caras,"
        "$procStream,$procVaciado,${tiempoVac.toStringAsFixed(2)},"
        "${fpsCam.toStringAsFixed(2)},${fpsMod.toStringAsFixed(2)},${fpsVac.toStringAsFixed(2)},"
        "${varExposicionMs.toStringAsFixed(4)},$varIso,$bytesRoi,"
        "${bytesRoiSinCompMb.toStringAsFixed(4)},${bytesRoiCompMb.toStringAsFixed(4)},"
        "${porcentajeAhorro.toStringAsFixed(2)},${kbsPorRegion.toStringAsFixed(4)},${tiempoPromExtMs.toStringAsFixed(4)},"
        "${tiempoCompresionMs.toStringAsFixed(2)},${tiempoEscrituraDiscoMs.toStringAsFixed(2)},$framesEscritosDisco\n";

    await archivoCsv.writeAsString(lineaDatos, mode: FileMode.append);
  }
}