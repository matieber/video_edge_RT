/*package com.example.capture_upload_video;

import android.util.Log;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.facemesh.FaceMesh;
import com.google.mlkit.vision.facemesh.FaceMeshDetection;
import com.google.mlkit.vision.facemesh.FaceMeshDetector;
import com.google.mlkit.vision.facemesh.FaceMeshDetectorOptions;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public class PoolDeDetectores {
    
    private ExecutorService ejecutorConsumidor;
    private final BufferDeFrames buffer;
    private FaceMeshDetector detector;
    private final int tamanoLote;
    
    private volatile boolean estaCorriendo = false;
    
    public final AtomicInteger framesProcesados = new AtomicInteger(0);
    public final AtomicInteger framesCara = new AtomicInteger(0);

    public PoolDeDetectores(BufferDeFrames buffer, int tamanoLote) {
        this.buffer = buffer;
        this.tamanoLote = tamanoLote;
    }

    public void iniciar() {
        estaCorriendo = true;
        framesProcesados.set(0);
        framesCara.set(0);
        
        this.ejecutorConsumidor = Executors.newSingleThreadExecutor();

        FaceMeshDetectorOptions opciones = new FaceMeshDetectorOptions.Builder()
                .setUseCase(FaceMeshDetectorOptions.FACE_MESH)
                .build();

        this.detector = FaceMeshDetection.getClient(opciones);

        ejecutorConsumidor.execute(this::procesarCiclo);
    }

    private void procesarCiclo() {
        while (estaCorriendo) {
            try {
                FrameNativo frame = buffer.extraerSiguiente();

                long t0 = System.currentTimeMillis();

                InputImage imagen = InputImage.fromByteArray(
                        frame.datosNv21,
                        frame.ancho,
                        frame.alto,
                        frame.rotacion,
                        InputImage.IMAGE_FORMAT_NV21
                );

                // Ahora ExecutionException está explícitamente declarada en los catch
                List<FaceMesh> rostros = Tasks.await(detector.process(imagen));
                long tiempoInferencia = System.currentTimeMillis() - t0;

                framesProcesados.incrementAndGet();

                if (rostros != null && !rostros.isEmpty()) {
                    framesCara.incrementAndGet();
                }

                if (framesProcesados.get() % 25 == 0) {
                    Log.d("EDGE_RT", "Consumidor: Procesados " + framesProcesados.get() + 
                            " frames | Inferencia: " + tiempoInferencia + " ms");
                }

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (java.util.concurrent.ExecutionException e) {
                Log.e("PoolDetectores", "Error de ejecución en la inferencia de ML Kit", e);
            } catch (Exception e) {
                Log.e("PoolDetectores", "Error inesperado durante el pipeline", e);
            }
        }
    }

    public void detener() {
        estaCorriendo = false;
        if (ejecutorConsumidor != null) {
            ejecutorConsumidor.shutdownNow(); 
        }
        if (detector != null) {
            detector.close();
        }
    }
}*/

package com.example.capture_upload_video;

import android.util.Log;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.facemesh.FaceMesh;
import com.google.mlkit.vision.facemesh.FaceMeshDetection;
import com.google.mlkit.vision.facemesh.FaceMeshDetector;
import com.google.mlkit.vision.facemesh.FaceMeshDetectorOptions;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public class PoolDeDetectores {
    
    private ExecutorService poolDeHilos;
    private final BufferDeFrames buffer;
    private List<FaceMeshDetector> detectores;
    private final int cantidadHilos;
    
    private volatile boolean estaCorriendo = false;
    
    public final AtomicInteger framesProcesados = new AtomicInteger(0);
    public final AtomicInteger framesCara = new AtomicInteger(0);

    public PoolDeDetectores(BufferDeFrames buffer, int cantidadHilos) {
        this.buffer = buffer;
        this.cantidadHilos = cantidadHilos;
    }

    public void iniciar() {
        estaCorriendo = true;
        framesProcesados.set(0);
        framesCara.set(0);
        
        this.poolDeHilos = Executors.newFixedThreadPool(cantidadHilos);
        this.detectores = new ArrayList<>();

        FaceMeshDetectorOptions opciones = new FaceMeshDetectorOptions.Builder()
                .setUseCase(FaceMeshDetectorOptions.FACE_MESH)
                .build();

        for (int i = 0; i < cantidadHilos; i++) {
            FaceMeshDetector detector = FaceMeshDetection.getClient(opciones);
            detectores.add(detector);
            final int idHilo = i;
            poolDeHilos.execute(() -> procesarCiclo(detector, idHilo));
        }
    }

    private void procesarCiclo(FaceMeshDetector detector, int idHilo) {
        while (estaCorriendo) {
            try {
                FrameNativo frame = buffer.extraerSiguiente();

                InputImage imagen = InputImage.fromByteArray(
                        frame.datosNv21,
                        frame.ancho,
                        frame.alto,
                        frame.rotacion,
                        InputImage.IMAGE_FORMAT_NV21
                );

                List<FaceMesh> rostros = Tasks.await(detector.process(imagen));

                framesProcesados.incrementAndGet();
                if (rostros != null && !rostros.isEmpty()) {
                    framesCara.incrementAndGet();
                }

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (ExecutionException e) {
                Log.e("PoolDetectores", "Error de ejecución en hilo " + idHilo, e);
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
            for (FaceMeshDetector d : detectores) {
                d.close();
            }
        }
    }
}