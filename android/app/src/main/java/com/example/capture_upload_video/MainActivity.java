package com.example.capture_upload_video;

import androidx.annotation.NonNull;
import io.flutter.embedding.android.FlutterActivity;
import io.flutter.embedding.engine.FlutterEngine;
import io.flutter.plugin.common.MethodChannel;
import android.os.Handler;
import android.os.Looper;
import android.os.Trace;
import android.net.Uri;
import android.os.Environment;

import com.antonkarpenko.ffmpegkit.FFmpegKit;
import com.antonkarpenko.ffmpegkit.ReturnCode;
import com.antonkarpenko.ffmpegkit.Session;

import com.google.mlkit.vision.facemesh.FaceMeshDetection;
import com.google.mlkit.vision.facemesh.FaceMeshDetector;
import com.google.mlkit.vision.facemesh.FaceMeshDetectorOptions;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicInteger;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.facemesh.FaceMesh;
import com.google.android.gms.tasks.Tasks;

public class MainActivity extends FlutterActivity {
    private static final String CHANNEL = "video_preprocessor";
    private static final int TAMANO_LOTE = 5;

    @Override
    public void configureFlutterEngine(@NonNull FlutterEngine flutterEngine) {
        super.configureFlutterEngine(flutterEngine);

        new MethodChannel(flutterEngine.getDartExecutor().getBinaryMessenger(), CHANNEL)
                .setMethodCallHandler(
                        (call, result) -> {
                            if (call.method.equals("preProcessVideo")) {
                                String videoPath = call.argument("videoFilePath");
                                Integer numThreads = call.argument("numThreads");
                                if (numThreads == null || numThreads <= 0) {
                                    numThreads = 4;
                                }
                                iniciarProcesamientoVideo(videoPath, numThreads, result);
                            } else if (call.method.equals("setRotation")) {
                                result.success(null);
                            } else {
                                result.notImplemented();
                            }
                        }
                );
    }

    private boolean analizarFrame(FaceMeshDetector detector, String imagePath) {
        try {
            File file = new File(imagePath);
            if (!file.exists()) return false;
            InputImage image = InputImage.fromFilePath(this, Uri.fromFile(file));
            List<FaceMesh> cara = Tasks.await(detector.process(image));
            return cara != null && cara.size() == 1;
        } catch (Exception e) {
            return false;
        }
    }

    private List<String> extraerFrames(String videoPath) {
        List<String> rutasFrames = new ArrayList<>();
        File dir = new File(getCacheDir(), "frames");

        if (dir.exists()) {
            File[] files = dir.listFiles();
            if (files != null) {
                for (File f : files) f.delete();
            }
        }
        dir.mkdirs();

        String patronArchivo = new File(dir, "img-%04d.bmp").getAbsolutePath();
        String comando = "-i " + videoPath + " -f image2 " + patronArchivo;

        Session session = FFmpegKit.execute(comando);
        if (ReturnCode.isSuccess(session.getReturnCode())) {
            File[] archivos = dir.listFiles((directory, name) -> name.endsWith(".bmp"));
            if (archivos != null) {
                java.util.Arrays.sort(archivos);
                for (File f : archivos) rutasFrames.add(f.getAbsolutePath());
            }
        }

        System.out.println("---> JAVA: Frames extraidos: " + rutasFrames.size());
        return rutasFrames;
    }

    private List<Boolean> procesarFramesEnParalelo(List<String> todosLosFrames, int hilos) throws InterruptedException, ExecutionException {
        ExecutorService servicioEjecutor = Executors.newFixedThreadPool(hilos);
        List<Callable<List<Boolean>>> tareas = new ArrayList<>();
        int totalFrames = todosLosFrames.size();

        if (totalFrames == 0) return new ArrayList<>();

        AtomicInteger indiceGlobal = new AtomicInteger(0);

        for (int i = 0; i < hilos; i++) {
            tareas.add(() -> {
                FaceMeshDetectorOptions opciones = new FaceMeshDetectorOptions.Builder()
                        .setUseCase(FaceMeshDetectorOptions.FACE_MESH).build();
                FaceMeshDetector detectorLocal = FaceMeshDetection.getClient(opciones);
                List<Boolean> resultadosLocales = new ArrayList<>();

                while (true) {
                    int inicio = indiceGlobal.getAndAdd(TAMANO_LOTE);
                    if (inicio >= totalFrames) break;

                    int fin = Math.min(inicio + TAMANO_LOTE, totalFrames);
                    for (int k = inicio; k < fin; k++) {
                        String rutaFrame = todosLosFrames.get(k);
                        resultadosLocales.add(analizarFrame(detectorLocal, rutaFrame));
                    }
                }

                detectorLocal.close();
                return resultadosLocales;
            });
        }

        List<Future<List<Boolean>>> futuros = servicioEjecutor.invokeAll(tareas);
        List<Boolean> resultadosCombinados = new ArrayList<>();
        for (Future<List<Boolean>> futuro : futuros) {
            resultadosCombinados.addAll(futuro.get());
        }

        servicioEjecutor.shutdown();
        return resultadosCombinados;
    }

    private synchronized void guardarEnCsv(String nombreVideo, String tecnologia, long extraccion, long ml, long total, int frames, long caras, double fps) {
        File downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        File csvFile = new File(downloadDir, "bench.csv");

        boolean existe = csvFile.exists() && csvFile.length() > 0;

        try (FileWriter writer = new FileWriter(csvFile, true)) {
            if (!existe) {
                writer.append("Video,Tecnologia,Tiempo_Extraccion_ms,Tiempo_ML_ms,Tiempo_Total_ms,#frames,Caras_Detectadas,FPS_Total\n");
            }
            String linea = String.format(Locale.US, "%s,%s,%d,%d,%d,%d,%d,%.2f\n",
                    nombreVideo, tecnologia, extraccion, ml, total, frames, caras, fps);
            writer.append(linea);
            writer.flush();
            System.out.println("---> JAVA: Fila guardada en bench.csv: " + linea);
        } catch (IOException e) {
            System.err.println("---> JAVA ERROR al escribir en bench.csv: " + e.getMessage());
        }
    }

    private void iniciarProcesamientoVideo(String videoPath, int numThreads, MethodChannel.Result result) {
        new Thread(() -> {
            try {
                Trace.beginSection("JAVA_PREPROCESAMIENTO");

                // 1. Extraccion nativa
                long tiempoExtraccionInicio = System.currentTimeMillis();
                List<String> frames = extraerFrames(videoPath);
                long tiempoExtraccionFin = System.currentTimeMillis();

                if (frames.isEmpty()) {
                    new Handler(Looper.getMainLooper()).post(() ->
                            result.error("SIN_FRAMES", "No se pudieron extraer frames", null)
                    );
                    return;
                }

                // 2. Procesamiento ML con balanceo dinámico
                long tiempoMLInicio = System.currentTimeMillis();
                List<Boolean> detecciones = procesarFramesEnParalelo(frames, numThreads);
                long tiempoMLFin = System.currentTimeMillis();

                // 3. Conteo de caras detectadas
                long carasDetectadas = 0;
                for (Boolean ok : detecciones) {
                    if (Boolean.TRUE.equals(ok)) {
                        carasDetectadas++;
                    }
                }

                long tiempoExtraccion = tiempoExtraccionFin - tiempoExtraccionInicio;
                long tiempoML = tiempoMLFin - tiempoMLInicio;
                long tiempoTotal = tiempoExtraccion + tiempoML;
                int totalFrames = frames.size();

                double fpsTotal = (tiempoTotal > 0 && totalFrames > 0)
                        ? (totalFrames * 1000.0 / tiempoTotal)
                        : 0.0;

                String nombreVideo = new File(videoPath).getName();
                String tecnologia = "Java SharedMemory (" + numThreads + " Threads)";

                // 4. Guardado directo en bench.csv
                guardarEnCsv(nombreVideo, tecnologia, tiempoExtraccion, tiempoML, tiempoTotal, totalFrames, carasDetectadas, fpsTotal);

                // 5. Respuesta a Flutter
                Map<String, Object> respuesta = new HashMap<>();
                respuesta.put("status", "OK");
                respuesta.put("total", tiempoTotal);

                new Handler(Looper.getMainLooper()).post(() -> result.success(respuesta));
                Trace.endSection();
            } catch (Exception e) {
                new Handler(Looper.getMainLooper()).post(() ->
                        result.error("ERROR_JAVA", e.getMessage(), null)
                );
                Trace.endSection();
            }
        }).start();
    }
}