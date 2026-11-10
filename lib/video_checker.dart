import 'dart:async';
import 'dart:io';
//import 'package:ffmpeg_kit_flutter_min_gpl/ffprobe_kit.dart';
import 'package:ffmpeg_kit_flutter_new/ffprobe_kit.dart';
//import 'package:image/image.dart' as img;

import 'package:flutter/services.dart'; // Para usar BackgroundIsolateBinaryMessenger
//import 'package:dartcv4/core.dart';
import 'package:camera/camera.dart';
import 'package:flutter/cupertino.dart';
import 'package:flutter/services.dart';
import 'package:google_ml_kit/google_ml_kit.dart';
import 'package:permission_handler/permission_handler.dart';
//import 'package:dartcv4/dartcv.dart' as cv;
//import 'package:ffmpeg_kit_flutter_min_gpl/ffmpeg_kit.dart';
//import 'package:ffmpeg_kit_flutter_min_gpl/return_code.dart';
import 'package:ffmpeg_kit_flutter_new/ffmpeg_kit.dart';
import 'package:ffmpeg_kit_flutter_new/return_code.dart';
import 'dart:developer' as developer;
import 'dart:isolate';

class ProcessingResult {
  final double tProcSeconds;
  final int totalFrames;
  final double fps;

  const ProcessingResult({
    required this.tProcSeconds,
    required this.totalFrames,
    required this.fps,
  });
}

class FrameChecker{

  //face detection filter: true indicates that the frame contains a face while
  // false indicates that the frame doesn't contain a face.
  List<bool> faceFilterPassValues = List.empty(growable: true);

  //TODO:
  // Blur filter: true indicates that the frame contains passes the blur
  // filter or equivalently that the blur value is under the configured
  // threshold. False indicates that the frame doesn't pass the blur filter.
  List<bool> blurFilterPass = List.empty(growable: true);

  final FaceMeshDetector _meshDetector =
  FaceMeshDetector(option: FaceMeshDetectorOptions.boundingBoxOnly);

  late InputImageRotation imageRotation;

  late String basePath;
  int currFrame = 0;
  final String FRAME_EXTENSION = "bmp";

  void dispose(){
    _meshDetector.close();
  }

  Future<void> setRotation() async {
    final cameras = await availableCameras();
    final frontCamera = cameras.firstWhere(
            (camera) => camera.lensDirection == CameraLensDirection.front);

    final cameraController = CameraController(
      frontCamera,
      // Set to ResolutionPreset.high. Do NOT set it to ResolutionPreset.max
      // because for some phones does NOT work.
      ResolutionPreset.high,
      enableAudio: false,
      imageFormatGroup: Platform.isAndroid
          ? ImageFormatGroup.nv21
          : ImageFormatGroup.bgra8888,
    );
    final sensorOrientation = frontCamera.sensorOrientation;
    InputImageRotation? rotation;
    if (Platform.isIOS) {
      rotation = InputImageRotationValue.fromRawValue(sensorOrientation);
    } else if (Platform.isAndroid) {
      var rotationCompensation =
      _orientations[cameraController.value.deviceOrientation];

      if (frontCamera.lensDirection == CameraLensDirection.front) {
        // front-facing
        rotationCompensation = (sensorOrientation + rotationCompensation!) % 360;
      } else {
        // back-facing
        rotationCompensation =
            (sensorOrientation - rotationCompensation! + 360) % 360;
      }
      imageRotation = InputImageRotationValue.fromRawValue(rotationCompensation)!;
    }
  }

  Future requestPermission(Permission permission) async {
    print("Requesting permission: $permission");
    PermissionStatus status = await permission.status;
    print("Permission status: $status");

    if (status.isPermanentlyDenied) {
      print("Permission is permanently denied");
    } else if (status.isDenied) {
      print("Permission is denied");
      status = await permission.request();
      print("Permission status on requesting again: $status");
    } else {
      print("Permission is not permanently denied");
      status = await permission.request();
    }
  }

  Future<String> getDownloadDirectory() async {
    bool dirDownloadExists = true;
    String directory;
    directory = "/storage/emulated/0/Download/";
    dirDownloadExists = await Directory(directory).exists();
    if(dirDownloadExists){
      directory = "/storage/emulated/0/Download/";
    }else{
      directory = "/storage/emulated/0/Downloads/";
    }
    return directory;
  }

  /*Future<void> processVideoOpenCV(String filePath) async {
    //final vc = cv.VideoCapture.fromFile(file.path);


    final vc = await cv.VideoCaptureAsync.fromFileAsync(filePath, apiPreference: cv.CAP_ANY);
    Mat frame = Mat.empty();
    if (!vc.isOpened) {
      print("cap is not open");
      return;
    }
    //(bool, cv.Mat) a = vc.read();
    //print(a.$1);
    //final  = await vc.readAsync();
  }*/

  Future<void> isolateFunction(List<dynamic> args) async {
    final SendPort sendPort = args[0];
    final list = args[1];
    final lower = args[2];
    final upper = args[3];
    BackgroundIsolateBinaryMessenger.ensureInitialized(args[4]);
    try {
      final FaceMeshDetector isolateDetector = FaceMeshDetector(option: FaceMeshDetectorOptions.faceMesh);
      final sublist = list.sublist(lower, upper + 1);
      final List<bool> results = List<bool>.empty(growable: true);
      for (final frame in sublist) {
        final InputImage inputImage = await _createImageInputFromFile(frame);
        final faces = await isolateDetector.processImage(inputImage);
        results.add(faces.length == 1);
      }
      isolateDetector.close();
      sendPort.send(results); // Enviar resultado al hilo principal
      /*
      developer.Timeline.startSync('Procesamiento frames [$lower - $upper]'); 
      final stopwatch = Stopwatch()..start();
      while (stopwatch.elapsed.inSeconds < 10) {
        // Perform a heavy computation
        for (int i = 0; i < 1000000; i++) {
          double x = i * i * i.toDouble();
        }
      }
      stopwatch.stop();
      sendPort.send(List<bool>.empty(growable: false));
      developer.Timeline.finishSync();*/
    } catch (e) {
      sendPort.send(List<bool>.empty(growable: false)); // Enviar -1 en caso de error
      print('PROCCESING FRAME ${currFrame} IN ISOLATE: 0  ${e.toString()}');
    }
  }

    Future<void> preProcessVideo(String videoFilePath) async {
    print("PREPROCESSING VIDEO: $videoFilePath");
    developer.Timeline.startSync('PREPROCESSING VIDEO');

    currFrame = 0;

    // 1. Tiempo de Extraccion (FFmpeg)
    final stopwatchExtraccion = Stopwatch()..start();
    var framesPaths = await extractFrames(videoFilePath);
    stopwatchExtraccion.stop();
    final int tiempoExtraccionMs = stopwatchExtraccion.elapsedMilliseconds;

    final int totalFrames = framesPaths.length;
    final List<Future<List<bool>>> futures = [];
    final rootIsolateToken = RootIsolateToken.instance!;

    int parts = 8; // 8 isolates para paralelizar en los núcleos de CPU
    int partSize = (framesPaths.length / parts).ceil();

    // 2. Tiempo de ML 
    final stopwatchML = Stopwatch()..start();

    for (int i = 0; i < parts; i++) {
      int lower = i * partSize;
      int upper = ((i + 1) * partSize).clamp(0, framesPaths.length) - 1;

      final completer = Completer<List<bool>>();
      final receivePort = ReceivePort();
      await Isolate.spawn(
        isolateFunction,
        [receivePort.sendPort, framesPaths, lower, upper, rootIsolateToken],
        debugName: 'Procesamiento-$i'
      );
      receivePort.listen((message) {
        completer.complete(message as List<bool>);
        receivePort.close();
      });
      futures.add(completer.future);
    }

  // Espera a todos los isolates y junta los resultados
    final List<List<bool>> resultadosPorIsolate = await Future.wait(futures);
    stopwatchML.stop();
    final int tiempoMlMs = stopwatchML.elapsedMilliseconds;

    // Conteo de caras detectadas
    int totalCarasDetectadas = 0;
    for (var lista in resultadosPorIsolate) {
      totalCarasDetectadas += lista.where((detectado) => detectado).length;
    }

    // 3. Cálculos de Tiempo Total y Promedios
    final int tiempoTotalMs = tiempoExtraccionMs + tiempoMlMs;
    final double tiempoPorFrame = totalFrames > 0 ? (tiempoTotalMs / totalFrames) : 0.0;
    final double tasaDeteccion = totalFrames > 0 ? (totalCarasDetectadas / totalFrames) * 100 : 0.0;
    final double framePorSegundo = (tiempoTotalMs > 0 && totalFrames > 0) ? (totalFrames * 1000.0 / tiempoTotalMs) : 0.0; 
    
    developer.Timeline.finishSync();

    // 4. Guardar en bench.csv
    final String videoNombre = videoFilePath.split('/').last;
    final String tecnologia = "Flutter ($parts Isolates)";

    await _guardarMetricasEnCsv(
      video: videoNombre,
      tecnologia: tecnologia,
      tiempoExtraccionMs: tiempoExtraccionMs,
      tiempoMlMs: tiempoMlMs,
      tiempoTotalMs: tiempoTotalMs,
      frames: totalFrames,
      carasDetectadas: totalCarasDetectadas,
      framePorSegundo: framePorSegundo,
    );

    print("====================== RESULTADOS ======================");
    print("Frames Totales: $totalFrames");
    print("Caras Detectadas: $totalCarasDetectadas (${tasaDeteccion.toStringAsFixed(1)}%)");
    print("Métricas guardadas exitosamente en bench.csv");
    print("========================================================");
  }

  /// Ejecuta el pipeline de inferencia para la prueba energética (Etapa 2.3):
  /// Extrae frames en temp_frames/ sobrescribiendo cíclicamente los archivos (-y),
  /// ejecuta inferencia FaceMesh en 8 isolates y cronometra de forma estricta (Extracción + ML = T_proc_s).
  /// No se realiza ningún borrado inter-iteración para no penalizar la batería ni los FPS.
  Future<ProcessingResult> processVideoForEnergyTest(String videoFilePath) async {
    print("[FrameChecker] Iniciando procesamiento para prueba energética: $videoFilePath");

    final String baseDir = await getDownloadDirectory();
    final String tempFramesDir = '${baseDir}temp_frames/';

    // 1. Extracción de frames con FFmpeg (sobrescritura continua -y)
    final stopwatchExtraccion = Stopwatch()..start();
    var framesPaths = await extractFrames(videoFilePath, targetDirectory: tempFramesDir);
    stopwatchExtraccion.stop();
    final int tiempoExtraccionMs = stopwatchExtraccion.elapsedMilliseconds;

    // 2. Inferencia ML en Isolate (cronometrada por separado)
    final int totalFrames = framesPaths.length;
    final List<Future<List<bool>>> futures = [];
    final rootIsolateToken = RootIsolateToken.instance!;

    final stopwatchML = Stopwatch()..start();
    int parts = 8; // 8 isolates en paralelo
    int partSize = totalFrames > 0 ? (totalFrames / parts).ceil() : 0;

    for (int i = 0; i < parts; i++) {
      int lower = i * partSize;
      if (lower >= totalFrames) break;
      int upper = ((i + 1) * partSize).clamp(0, totalFrames) - 1;
      if (lower > upper) break;

      final completer = Completer<List<bool>>();
      final receivePort = ReceivePort();
      await Isolate.spawn(
        isolateFunction,
        [receivePort.sendPort, framesPaths, lower, upper, rootIsolateToken],
        debugName: 'Procesamiento-$i',
      );
      receivePort.listen((message) {
        completer.complete(message as List<bool>);
        receivePort.close();
      });
      futures.add(completer.future);
    }

    final List<List<bool>> resultadosPorIsolate = await Future.wait(futures);
    stopwatchML.stop();
    final int tiempoMlMs = stopwatchML.elapsedMilliseconds;

    int totalCaras = 0;
    for (var lista in resultadosPorIsolate) {
      totalCaras += lista.where((d) => d).length;
    }

    // 3. T_proc estricto: Extracción + ML (idéntico a la app original de devsetup)
    final int tiempoTotalMs = tiempoExtraccionMs + tiempoMlMs;
    final double tProcSeconds = tiempoTotalMs / 1000.0;
    final double fps = tProcSeconds > 0 ? (totalFrames / tProcSeconds) : 0.0;

    print("====================== [FrameChecker] T_PROC ======================");
    print("Frames Totales:        $totalFrames");
    print("Caras Detectadas:      $totalCaras");
    print("Tiempo Extracción:     $tiempoExtraccionMs ms (${(tiempoExtraccionMs / 1000.0).toStringAsFixed(3)} s)");
    print("Tiempo ML:             $tiempoMlMs ms (${(tiempoMlMs / 1000.0).toStringAsFixed(3)} s)");
    print("T_proc Total (Ext+ML): $tiempoTotalMs ms (${tProcSeconds.toStringAsFixed(3)} s)");
    print("FPS Efectivo:          ${fps.toStringAsFixed(2)} FPS");
    print("Modo de almacenamiento: Sobrescritura continua en temp_frames/ (sin borrado inter-iteración)");
    print("===================================================================");

    return ProcessingResult(
      tProcSeconds: tProcSeconds,
      totalFrames: totalFrames,
      fps: fps,
    );
  }

  /// Limpieza final de la carpeta temp_frames/ al concluir la totalidad de la prueba (Estado 4).
  /// Se ejecuta después de registrar batt_end en el CSV para no impactar en las mediciones de consumo.
  Future<void> cleanTempFrames() async {
    try {
      final String baseDir = await getDownloadDirectory();
      final dir = Directory('${baseDir}temp_frames/');
      if (await dir.exists()) {
        print("[FrameChecker] Limpieza final de temp_frames post-prueba...");
        await dir.delete(recursive: true);
        print("[FrameChecker] temp_frames eliminado con éxito.");
      }
    } catch (e) {
      print("[FrameChecker] Error al limpiar temp_frames en limpieza final: $e");
    }
  }

  Future<void> _guardarMetricasEnCsv({
    required String video,
    required String tecnologia,
    required int tiempoExtraccionMs,
    required int tiempoMlMs,
    required int tiempoTotalMs,
    required int frames,
    required int carasDetectadas,
    required double framePorSegundo,
  }) async {
    try {
      final String baseDir = await getDownloadDirectory();
      final File csvFile = File('${baseDir}bench.csv');

      if (!await csvFile.exists() || await csvFile.length() == 0) {
        const header = "Video,Tecnologia,Tiempo_Extraccion_ms,Tiempo_ML_ms,Tiempo_Total_ms,#frames,Caras_Detectadas,FPS_Total\n";
        await csvFile.writeAsString(header, mode: FileMode.write, flush: true);
      }

      final String row = "$video,$tecnologia,$tiempoExtraccionMs,$tiempoMlMs,$tiempoTotalMs,$frames,$carasDetectadas,${framePorSegundo.toStringAsFixed(2)}\n";
      await csvFile.writeAsString(row, mode: FileMode.append, flush: true);
      print("MÉTRICAS ESCRITAS EN DISCO EXITOSAMENTE");
    } catch (e) {
      print("ERROR AL ESCRIBIR EN DISCO: $e");
    }
}

  Future<void> preProcessVideoOld(String videoFilePath) async {
    currFrame = 0;
    var framesPaths = await extractFrames(videoFilePath);
    print("frames count: ${framesPaths.length}");
    final startTime = DateTime.now(); // Captura el tiempo inicial
    for (final frame in framesPaths) {
      await _faceDetector(frame, currFrame);
      currFrame++;
    }
    print("Face Filter pass: ${faceFilterPassValues}");
    final endTime = DateTime.now(); // Captura el tiempo final
    final duration = endTime.difference(startTime); // Diferencia en tiempo
    print("Duración: ${duration.inMilliseconds} ms");
    //_deleteFrames();
  }

  Future<void> _deleteFrames() async{
    List<Future> futures = <Future>[];
    new Directory('/storage/emulated/0/Download/').listSync().forEach((frame) async {

        if (frame.path.endsWith(FRAME_EXTENSION) &&
            FileSystemEntity.typeSync(frame.path) == FileSystemEntityType.file) {
            futures.add((frame as File).delete());
        }
    });
    print ("Wait for delete files");
    Future.wait(futures);
  }

  Future<void> _faceDetector(String framePath, int framenro) async {

      InputImage inputImage = await _createImageInputFromFile(framePath);
      bool faceCountFilterValue = false;

      final meshes = await _meshDetector.processImage(inputImage);
      /*if (inputImage.metadata?.size != null &&
          inputImage.metadata?.rotation != null) {*/
        //final FaceMeshPoint fir = meshes.first.triangles.first.points.first;
        //print('Primer punto de Triangulo: x:${fir.x} y:${fir.y} z:${fir.z}');
        if (meshes.length == 1) {
          faceCountFilterValue = true;
        }
      faceFilterPassValues.add(faceCountFilterValue);
      print('frame ${framenro}: ${faceCountFilterValue}');
    }

  Future<List<String>> extractFrames(String videoFilePath, {String? targetDirectory}) async {
    List<String> ret = List.empty(growable: true);
    await requestPermission(Permission.manageExternalStorage);
    final String directory = targetDirectory ?? await getDownloadDirectory();
    final dirObj = Directory(directory);
    if (!await dirObj.exists()) {
      await dirObj.create(recursive: true);
    }

    var command = '-y -i ${videoFilePath} -f image2 ${directory}img-%04d.$FRAME_EXTENSION';

    await FFmpegKit.execute(command).then((session) async {
      final returnCode = await session.getReturnCode();

      String? logs = await session.getAllLogsAsString();

      if (ReturnCode.isSuccess(returnCode)) {
        //  _logger.info('Frame Export Success');
        var totalFrames = await _getFramesNumber(videoFilePath);
        for (var a = 1; a <= totalFrames; a++) {
          if (a < 10) {
            ret.add('${directory}img-000$a.$FRAME_EXTENSION');
          } else if (a < 100) {
            ret.add('${directory}img-00$a.$FRAME_EXTENSION');
          } else if (a < 1000) {
            ret.add('${directory}img-0$a.$FRAME_EXTENSION');
          } else {
            ret.add('${directory}img-$a.$FRAME_EXTENSION');
          }
        }
      }});
    return ret;
  }

  /*Future<int> _getFramesNumber(String videoFilePath) async {  ----------------------- Quedo obsoleto tras la actualizacion de ffmpeg_kit_flutter_new
    List<String> ffProbeVideoInfo = await _getVideoInfo(videoFilePath);
    String framesInfo = ffProbeVideoInfo[56];//56 is the position where nb_frames
    // information is supposed to be within the output of the ffprobe command.
    print("framesInfo: $framesInfo");
    return int.parse(framesInfo.split("=")[1]);
  }*/

  Future<int> _getFramesNumber(String videoFilePath) async {
    List<String> ffProbeVideoInfo = await _getVideoInfo(videoFilePath);
    // Busca la línea que contiene nb_frames
    String? framesInfo = ffProbeVideoInfo.firstWhere(
      (line) => line.contains("nb_frames"),
      orElse: () => ""
    );
    print("framesInfo: $framesInfo");
    if (framesInfo.isEmpty || !framesInfo.contains("=")) {
      throw Exception("No se encontró nb_frames en la info del video");
    }
    String value = framesInfo.split("=")[1];
    if (value == "N/A") {
      throw Exception("nb_frames no disponible para este video");
    }
    return int.parse(value);
  }

  Future<List<String>> _getVideoInfo(String videoFilePath) {
    final _completer = Completer<List<String>>();
    var videoInfo = '-i ${videoFilePath} -show_streams -hide_banner';
    FFprobeKit.executeAsync(videoInfo, (session) async {
      final returnCode = await session.getReturnCode();
      final output = await session.getOutput();
      if (ReturnCode.isSuccess(returnCode)) {
        _completer.complete(_parseVideoInfo(output));
      } else {
        _handleFailure(returnCode: returnCode, completer: _completer);
      }
    });
    return _completer.future;
  }

  FutureOr<List<String>>? _parseVideoInfo(String? output) {
    if (output == null || output.isEmpty) {
      throw Exception("No data");
    }
    try {
      return output.split('\n');
    } catch (e) {
          return null;
    }
  }

  void _handleFailure({
    required ReturnCode? returnCode,
    required Completer<List<String>?> completer,
  }) {
    if (ReturnCode.isCancel(returnCode)) {
      print("ffprobe commande canceled");
      completer.complete(null);
    } else {
      final e = Exception("command fail");
      completer.completeError(e);
    }
  }

  Future<InputImage> _createImageInputFromFile(String framePath) async {

    /*final cmd = img.Command();
    // Decode the image file at the given path
    cmd.decodeImageFile(framePath);

    var image = await cmd.getImage();
    var metadata = InputImageMetadata(size: Size(image!.width.toDouble(), image.height.toDouble()), format: _getInputImageFormat(), bytesPerRow: image.rowStride, rotation: imageRotation);
    return InputImage.fromBytes(bytes: image.toUint8List(), metadata: metadata);*/
    return InputImage.fromFilePath(framePath);
  }

  InputImageFormat _getInputImageFormat(){
    return Platform.isAndroid
        ? InputImageFormat.nv21
        : InputImageFormat.bgra8888;
  }

  final _orientations = {
    DeviceOrientation.portraitUp: 0,
    DeviceOrientation.landscapeLeft: 90,
    DeviceOrientation.portraitDown: 180,
    DeviceOrientation.landscapeRight: 270,
  };
}
