package com.example.capture_upload_video;

import android.content.Context;
import android.os.Trace;
import android.util.Log;

import com.google.mediapipe.framework.image.BitmapImageBuilder;
import com.google.mediapipe.framework.image.MPImage;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker;
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult;
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker.FaceLandmarkerOptions;
import com.google.mediapipe.tasks.core.Delegate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

public class PoolDeDetectores {
    
    private final Context contexto;
    private ExecutorService poolDeHilos;
    private final BufferDeFrames buffer;
    private List<FaceLandmarker> detectores;
    private final int cantidadHilos;
    private final int tamanoLote;
    
    private volatile boolean estaCorriendo = false;
    
    public final AtomicInteger framesProcesados = new AtomicInteger(0);
    public final AtomicInteger framesCara = new AtomicInteger(0);

    public PoolDeDetectores(Context contexto, BufferDeFrames buffer, int cantidadHilos, int tamanoLote) {
        this.contexto = contexto;
        this.buffer = buffer;
        this.cantidadHilos = cantidadHilos;
        this.tamanoLote = tamanoLote;
    }

    public void iniciar() {
        estaCorriendo = true;
        framesProcesados.set(0);
        framesCara.set(0);
        
        // Fabrica de hilos personalizada para identificar los hilos en la traza de Perfetto
        this.poolDeHilos = Executors.newFixedThreadPool(cantidadHilos, new ThreadFactory() {
            private int contador = 0;
            @Override
            public Thread newThread(Runnable r) {
                return new Thread(r, "MP-Consumidor-" + (contador++));
            }
        });
        this.detectores = new ArrayList<>();

        // Configuracion base para cargar el modelo preentrenado localmente
        BaseOptions baseOptions = BaseOptions.builder()
                .setModelAssetPath("modelos/face_landmarker.task")
                //.setDelegate(Delegate.GPU)
                .build();

        // El modo VIDEO activa el seguimiento temporal entre cuadros cercanos
        FaceLandmarkerOptions opciones = FaceLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.VIDEO)
                .setNumFaces(1)
                .build();

        for (int i = 0; i < cantidadHilos; i++) {
            FaceLandmarker detector = FaceLandmarker.createFromOptions(contexto, opciones);
            detectores.add(detector);
            final int idHilo = i;
            poolDeHilos.execute(() -> procesarCiclo(detector, idHilo));
        }
    }

    private void procesarCiclo(FaceLandmarker detector, int idHilo) {
        while (estaCorriendo) {
            try {
                // Bloque 1: Medicion de tiempo de espera del lote en el buffer
                Trace.beginSection("EsperaBuffer_Hilo_" + idHilo);
                List<FrameNativo> lote = buffer.extraerLote(this.tamanoLote);
                Trace.endSection();

                Log.d("PoolDetectores", "Soy el hilo " + idHilo + " y agarre un lote de " + lote.size() + " frames.");

                // Se procesa la secuencia para amortizar el costo de la red neuronal pesada
                for (FrameNativo frame : lote) {
                    
                    Log.d("PoolDetectores", "Hilo " + idHilo + " procesando frame timestamp: " + frame.timestamp);

                    // Bloque 2: Medicion de tiempo de inferencia de la red neuronal
                    Trace.beginSection("Inferencia_MP_Hilo_" + idHilo);
                    
                    MPImage mpImage = new BitmapImageBuilder(frame.bitmap).build();
                    FaceLandmarkerResult resultado = detector.detectForVideo(mpImage, frame.timestamp);

                    framesProcesados.incrementAndGet();
                    if (resultado != null && resultado.faceLandmarks() != null && !resultado.faceLandmarks().isEmpty()) {
                        framesCara.incrementAndGet();
                    }
                    
                    Trace.endSection();
                }

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                Log.e("PoolDetectores", "Error general en hilo " + idHilo, e);
            }
        }
    }

    public void detener() {
        estaCorriendo = false;
        if (poolDeHilos != null) {
            poolDeHilos.shutdownNow(); 
        }
        if (detectores != null) {
            for (FaceLandmarker d : detectores) {
                d.close();
            }
        }
    }
}