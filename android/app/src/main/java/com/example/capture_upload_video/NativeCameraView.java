package com.example.capture_upload_video;

import android.content.Context;
import android.graphics.Bitmap;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.util.Log;
import android.util.Range;
import android.view.View;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.camera.camera2.interop.Camera2CameraControl;
import androidx.camera.camera2.interop.Camera2Interop;
import androidx.camera.camera2.interop.CaptureRequestOptions;
import androidx.camera.camera2.interop.ExperimentalCamera2Interop;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LifecycleOwner;

import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.CaptureResult;
import android.hardware.camera2.TotalCaptureResult;

import com.google.common.util.concurrent.ListenableFuture;

import java.nio.ByteBuffer;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.HashMap;

import io.flutter.plugin.common.MethodChannel;
import io.flutter.plugin.platform.PlatformView;

import android.os.Handler;
import android.os.Looper;

@OptIn(markerClass = ExperimentalCamera2Interop.class)
public class NativeCameraView implements PlatformView {

    public static boolean isBenchmarking = false;
    public static int framesHardwareTotales = 0;
    public static int framesEnviadosAlBuffer = 0; 
    public static int framesProcesadosStream = 0;
    public static int framesCara = 0;

    public static MethodChannel.Result pendingResult;
    private static final int TAMANO_LOTE = 10; // Ajustado para aprovechar lotes con MediaPipe
    private final int cantidadHilos = 4;

    private final FrameLayout contenedor;
    private final PreviewView vistaPrevia;
    private final Context contexto;
    private final LifecycleOwner cicloDeVida;

    private ExecutorService ejecutorCamara;
    private ProcessCameraProvider proveedorCamara;

    private final BufferDeFrames buffer;
    private final PoolDeDetectores pool;

    private volatile boolean esPrimerFrameDelBenchmark = true;

    // --- Iteracion 1: referencia al objeto Camera para control de bloqueo ---
    private Camera camara;

    // --- Iteracion 1: Telemetria de fidelidad del sensor ---
    private volatile long exposicionMinNs = Long.MAX_VALUE;
    private volatile long exposicionMaxNs = Long.MIN_VALUE;
    private volatile int isoMin = Integer.MAX_VALUE;
    private volatile int isoMax = Integer.MIN_VALUE;
    private volatile int framesCapturadosParaTelemetria = 0;
    private static final int FRAMES_GRACIA_LOCK = 3;

    // --- Iteracion 1: Contadores preparatorios para Metricas 1 y 2 (se llenaran en Iteracion 2) ---
    public static final AtomicLong bytesTotalesRoi = new AtomicLong(0);
    public static final AtomicLong tiempoTotalExtraccionNs = new AtomicLong(0);

    // --- Iteracion 3: Ruta del archivo binario de salida ---
    private static final String RUTA_ARCHIVO_BIN = "/storage/emulated/0/Download/dataset/sesion_rois.bin";

    public NativeCameraView(@NonNull Context contexto, int id, Map<String, Object> params, LifecycleOwner cicloDeVida) {
        this.contexto = contexto;
        this.cicloDeVida = cicloDeVida;

        contenedor = new FrameLayout(contexto);
        vistaPrevia = new PreviewView(contexto);
        vistaPrevia.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        vistaPrevia.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        contenedor.addView(vistaPrevia);

        buffer = new BufferDeFrames();
        pool = new PoolDeDetectores(contexto, buffer, cantidadHilos, TAMANO_LOTE); 

        ejecutorCamara = Executors.newSingleThreadExecutor();
        iniciarCamara();
    }

    // -----------------------------------------------------------------------
    //  Iteracion 1: Bloqueo fotometrico dinamico (AE_LOCK + AWB_LOCK)
    // -----------------------------------------------------------------------
    private void configurarBloqueoFotometrico(boolean bloquear) {
        if (camara == null) return;
        try {
            Camera2CameraControl cam2Control = Camera2CameraControl.from(camara.getCameraControl());
            CaptureRequestOptions opciones = new CaptureRequestOptions.Builder()
                    .setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, bloquear)
                    .setCaptureRequestOption(CaptureRequest.CONTROL_AWB_LOCK, bloquear)
                    .build();
            cam2Control.addCaptureRequestOptions(opciones);
            Log.d("EDGE_BENCH", "Bloqueo fotometrico: AE_LOCK=" + bloquear + " AWB_LOCK=" + bloquear);
        } catch (Exception e) {
            Log.w("EDGE_BENCH", "No se pudo aplicar bloqueo fotometrico: " + e.getMessage());
        }
    }

    // -----------------------------------------------------------------------
    //  Iteracion 1: Resolucion de rango FPS optimo
    // -----------------------------------------------------------------------
    private Range<Integer> resolverRangoFps(CameraCharacteristics caract) {
        Range<Integer>[] rangos = caract.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
        if (rangos == null || rangos.length == 0) {
            Log.w("EDGE_BENCH", "No se encontraron rangos FPS disponibles, usando [30,30] por defecto.");
            return new Range<>(30, 30);
        }
        // Buscar [30,30] exacto
        for (Range<Integer> r : rangos) {
            if (r.getLower() == 30 && r.getUpper() == 30) {
                Log.d("EDGE_BENCH", "Rango FPS exacto encontrado: " + r);
                return r;
            }
        }
        // Fallback: rango mas cerrado que termine en 30
        Range<Integer> mejor = null;
        int menorDelta = Integer.MAX_VALUE;
        for (Range<Integer> r : rangos) {
            if (r.getUpper() == 30) {
                int delta = r.getUpper() - r.getLower();
                if (delta < menorDelta) {
                    menorDelta = delta;
                    mejor = r;
                }
            }
        }
        if (mejor != null) {
            Log.d("EDGE_BENCH", "Rango FPS mas cerrado con upper=30: " + mejor);
            return mejor;
        }
        // Ultimo fallback: rango con upper mas cercano a 30
        mejor = rangos[0];
        int menorDistancia = Math.abs(rangos[0].getUpper() - 30);
        for (Range<Integer> r : rangos) {
            int dist = Math.abs(r.getUpper() - 30);
            if (dist < menorDistancia || (dist == menorDistancia && (r.getUpper() - r.getLower()) < (mejor.getUpper() - mejor.getLower()))) {
                menorDistancia = dist;
                mejor = r;
            }
        }
        Log.w("EDGE_BENCH", "Fallback FPS: usando rango " + mejor);
        return mejor;
    }

    // -----------------------------------------------------------------------
    //  Iteracion 1: Resolucion segura de modos NR y Edge
    // -----------------------------------------------------------------------
    private int resolverModoNR(CameraCharacteristics caract) {
        int[] modos = caract.get(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES);
        if (modos != null) {
            for (int m : modos) if (m == CaptureRequest.NOISE_REDUCTION_MODE_OFF) return CaptureRequest.NOISE_REDUCTION_MODE_OFF;
            for (int m : modos) if (m == CaptureRequest.NOISE_REDUCTION_MODE_MINIMAL) return CaptureRequest.NOISE_REDUCTION_MODE_MINIMAL;
            for (int m : modos) if (m == CaptureRequest.NOISE_REDUCTION_MODE_FAST) return CaptureRequest.NOISE_REDUCTION_MODE_FAST;
        }
        Log.w("EDGE_BENCH", "NR: ningun modo reducido disponible, no se configura.");
        return -1;
    }

    private int resolverModoEdge(CameraCharacteristics caract) {
        int[] modos = caract.get(CameraCharacteristics.EDGE_AVAILABLE_EDGE_MODES);
        if (modos != null) {
            for (int m : modos) if (m == CaptureRequest.EDGE_MODE_OFF) return CaptureRequest.EDGE_MODE_OFF;
            for (int m : modos) if (m == CaptureRequest.EDGE_MODE_FAST) return CaptureRequest.EDGE_MODE_FAST;
        }
        Log.w("EDGE_BENCH", "Edge: ningun modo reducido disponible, no se configura.");
        return -1;
    }

    private void iniciarCamara() {
        ListenableFuture<ProcessCameraProvider> futuroProveedor = ProcessCameraProvider.getInstance(contexto);

        futuroProveedor.addListener(() -> {
            try {
                proveedorCamara = futuroProveedor.get();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(vistaPrevia.getSurfaceProvider());

                // Se delega al framework la conversion a RGBA_8888 para evitar calculos manuales costosos o utilizar otra lib
                ImageAnalysis.Builder builderAnalisis = new ImageAnalysis.Builder()
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST);

                // --- Iteracion 1: Configuracion estatica del ISP ---
                Camera2Interop.Extender ext = new Camera2Interop.Extender(builderAnalisis);

                // Obtener CameraCharacteristics de la camara frontal
                CameraCharacteristics caracteristicasCamara = null;
                try {
                    CameraManager cameraManager = (CameraManager) contexto.getSystemService(Context.CAMERA_SERVICE);
                    String[] ids = cameraManager.getCameraIdList();
                    for (String id : ids) {
                        CameraCharacteristics cc = cameraManager.getCameraCharacteristics(id);
                        Integer facing = cc.get(CameraCharacteristics.LENS_FACING);
                        if (facing != null && facing == CameraCharacteristics.LENS_FACING_FRONT) {
                            caracteristicasCamara = cc;
                            break;
                        }
                    }
                } catch (Exception e) {
                    Log.w("EDGE_BENCH", "No se pudieron obtener CameraCharacteristics: " + e.getMessage());
                }

                if (caracteristicasCamara != null) {
                    // Rango de FPS constante
                    Range<Integer> rangoFps = resolverRangoFps(caracteristicasCamara);
                    ext.setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, rangoFps);
                    Log.d("EDGE_BENCH", "ISP: FPS fijado a " + rangoFps);

                    // Desactivar filtros espaciales del ISP (noise reduction)
                    int modoNR = resolverModoNR(caracteristicasCamara);
                    if (modoNR >= 0) {
                        ext.setCaptureRequestOption(CaptureRequest.NOISE_REDUCTION_MODE, modoNR);
                        Log.d("EDGE_BENCH", "ISP: NOISE_REDUCTION_MODE=" + modoNR);
                    }

                    // Desactivar filtros temporales del ISP (edge enhancement)
                    int modoEdge = resolverModoEdge(caracteristicasCamara);
                    if (modoEdge >= 0) {
                        ext.setCaptureRequestOption(CaptureRequest.EDGE_MODE, modoEdge);
                        Log.d("EDGE_BENCH", "ISP: EDGE_MODE=" + modoEdge);
                    }
                } else {
                    // Fallback sin verificacion de capacidades
                    Log.w("EDGE_BENCH", "ISP: CameraCharacteristics no disponibles, aplicando configuracion sin verificacion.");
                    ext.setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, new Range<>(30, 30));
                    ext.setCaptureRequestOption(CaptureRequest.NOISE_REDUCTION_MODE, CaptureRequest.NOISE_REDUCTION_MODE_OFF);
                    ext.setCaptureRequestOption(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_OFF);
                }

                // --- Iteracion 1: Callback de telemetria en onCaptureCompleted ---
                ext.setSessionCaptureCallback(new CameraCaptureSession.CaptureCallback() {
                    @Override
                    public void onCaptureCompleted(@NonNull CameraCaptureSession session,
                                                   @NonNull CaptureRequest request,
                                                   @NonNull TotalCaptureResult result) {
                        super.onCaptureCompleted(session, request, result);
                        if (isBenchmarking) {
                            framesHardwareTotales++;

                            // Auditoria de fidelidad del sensor
                            framesCapturadosParaTelemetria++;
                            if (framesCapturadosParaTelemetria > FRAMES_GRACIA_LOCK) {
                                Long exposicionNs = result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
                                Integer iso = result.get(CaptureResult.SENSOR_SENSITIVITY);

                                if (exposicionNs != null) {
                                    if (exposicionNs < exposicionMinNs) exposicionMinNs = exposicionNs;
                                    if (exposicionNs > exposicionMaxNs) exposicionMaxNs = exposicionNs;
                                }
                                if (iso != null) {
                                    if (iso < isoMin) isoMin = iso;
                                    if (iso > isoMax) isoMax = iso;
                                }
                            }
                        }
                    }
                });

                ImageAnalysis analizadorDeImagen = builderAnalisis.build();

                analizadorDeImagen.setAnalyzer(ejecutorCamara, new ImageAnalysis.Analyzer() {
                    @Override
                    public void analyze(@NonNull ImageProxy imagenProxy) {
                        if (isBenchmarking) {
                            if (esPrimerFrameDelBenchmark) { 
                                buffer.limpiarTodo();
                                Log.d("EDGE_BENCH", "START_TEST|1 consumidor continuo - buffering Bitmap");
                                framesHardwareTotales = 0;
                                framesEnviadosAlBuffer = 0;
                                framesProcesadosStream = 0;
                                framesCara = 0;

                                // Iteracion 1: Resetear telemetria del sensor
                                exposicionMinNs = Long.MAX_VALUE;
                                exposicionMaxNs = Long.MIN_VALUE;
                                isoMin = Integer.MAX_VALUE;
                                isoMax = Integer.MIN_VALUE;
                                framesCapturadosParaTelemetria = 0;

                                // Iteracion 1: Resetear contadores preparatorios Metricas 1 y 2
                                bytesTotalesRoi.set(0);
                                tiempoTotalExtraccionNs.set(0);

                                pool.iniciar();

                                // Iteracion 1: Activar bloqueo fotometrico
                                configurarBloqueoFotometrico(true);

                                esPrimerFrameDelBenchmark = false;
                            }

                            int rotacion = imagenProxy.getImageInfo().getRotationDegrees();
                            // El timestamp es vital para el algoritmo de tracking de MediaPipe
                            long timestamp = imagenProxy.getImageInfo().getTimestamp() / 1000000; 

                            ByteBuffer bufferRgba = imagenProxy.getPlanes()[0].getBuffer();
                            Bitmap bitmap = Bitmap.createBitmap(imagenProxy.getWidth(), imagenProxy.getHeight(), Bitmap.Config.ARGB_8888);
                            bitmap.copyPixelsFromBuffer(bufferRgba);

                            buffer.agregarFrame(new FrameNativo(bitmap, timestamp, rotacion));
                            framesEnviadosAlBuffer++;
                            
                        } else if (!esPrimerFrameDelBenchmark) {
                            esPrimerFrameDelBenchmark = true;

                            // Iteracion 1: Desactivar bloqueo fotometrico
                            configurarBloqueoFotometrico(false);

                            framesProcesadosStream = pool.framesProcesados.get();
                            long inicioVaciado = System.currentTimeMillis();
                            new Thread(() -> vaciarBufferYResponder(inicioVaciado)).start();
                        }
                        imagenProxy.close();
                    }
                });

                CameraSelector selectorCamara = CameraSelector.DEFAULT_FRONT_CAMERA;
                proveedorCamara.unbindAll();
                // Iteracion 1: Guardar referencia del objeto Camera
                camara = proveedorCamara.bindToLifecycle(cicloDeVida, selectorCamara, preview, analizadorDeImagen);

            } catch (Exception e) {
                e.printStackTrace();
            }
        }, ContextCompat.getMainExecutor(contexto));
    }

    private void vaciarBufferYResponder(long inicioVaciadoMillis) {
        // Logica de vaciado original sin cambios
        try {
            while (buffer.obtenerTamano() > 0) {
                Thread.sleep(100);              
            }
            Thread.sleep(300);

            pool.detener();
            long finVaciadoMillis = System.currentTimeMillis();

            float tiempoVaciadoSegundos = (finVaciadoMillis - inicioVaciadoMillis) / 1000f;
            int procesadosTotal = pool.framesProcesados.get();
            int procesadosVaciado = procesadosTotal - framesProcesadosStream;
            int carasTotales = pool.framesCara.get();

            // --- Iteracion 1: Calcular telemetria de fidelidad ---
            double variacionExposicionMs = 0.0;
            int variacionIso = 0;
            if (exposicionMaxNs != Long.MIN_VALUE && exposicionMinNs != Long.MAX_VALUE) {
                variacionExposicionMs = (exposicionMaxNs - exposicionMinNs) / 1_000_000.0;
            }
            if (isoMax != Integer.MIN_VALUE && isoMin != Integer.MAX_VALUE) {
                variacionIso = isoMax - isoMin;
            }
            Log.d("EDGE_BENCH", "Telemetria ISP: varExposicion=" + variacionExposicionMs + "ms, varISO=" + variacionIso
                    + " | expMin=" + exposicionMinNs + "ns, expMax=" + exposicionMaxNs + "ns"
                    + " | isoMin=" + isoMin + ", isoMax=" + isoMax);

            // --- Iteracion 1: Metricas preparatorias ---
            long bytesSinCompresion = bytesTotalesRoi.get();
            long bytesComprimido = 0;
            long bytesRoi = bytesSinCompresion;
            double kbPorSegundoPorRegion = (bytesRoi / 1024.0) / 60.0 / 3.0;
            double tiempoPromedioExtraccionMs = (carasTotales > 0)
                    ? (tiempoTotalExtraccionNs.get() / 1_000_000.0) / carasTotales
                    : 0.0;

            // --- Iteracion 3: Compresion y escritura del archivo binario a disco ---
            double tiempoCompresionMs = 0.0;
            double tiempoEscrituraDiscoMs = 0.0;
            double porcentajeAhorro = 0.0;
            int framesEscritosDisco = 0;
            try {
                List<FrameRoisExtraidos> framesParaEscribir = pool.obtenerFramesExtraidos();
                EscritorArchivoBinarioRois.ResultadoEscritura resultadoEscritura =
                        EscritorArchivoBinarioRois.guardarSesionEnDisco(framesParaEscribir, RUTA_ARCHIVO_BIN);

                framesEscritosDisco = resultadoEscritura.framesEscritos;
                if (resultadoEscritura.bytesSinCompresion > 0) {
                    bytesSinCompresion = resultadoEscritura.bytesSinCompresion;
                }
                bytesComprimido = resultadoEscritura.bytesComprimido;
                porcentajeAhorro = resultadoEscritura.porcentajeAhorro;
                tiempoCompresionMs = resultadoEscritura.tiempoCompresionMs;
                tiempoEscrituraDiscoMs = resultadoEscritura.tiempoEscrituraDiscoMs;

                if (bytesComprimido > 0) {
                    bytesRoi = bytesComprimido;
                    kbPorSegundoPorRegion = (bytesRoi / 1024.0) / 60.0 / 3.0;
                }
                Log.d("EDGE_BENCH", String.format(
                        "Escritura disco: %d frames | crudo=%.2f MB | comprimido=%.2f MB (ahorro=%.2f%%) | tComp=%.2f ms | tDisco=%.2f ms",
                        framesEscritosDisco,
                        bytesSinCompresion / (1024.0 * 1024.0),
                        bytesComprimido / (1024.0 * 1024.0),
                        porcentajeAhorro,
                        tiempoCompresionMs,
                        tiempoEscrituraDiscoMs));
            } catch (Exception e) {
                Log.e("EDGE_BENCH", "Error al escribir archivo binario: " + e.getMessage(), e);
            } finally {
                // Liberar la RAM de los frames extraidos inmediatamente despues de escribir
                pool.limpiarFramesExtraidos();
            }

            double bytesRoiSinCompresionMb = bytesSinCompresion / (1024.0 * 1024.0);
            double bytesRoiComprimidoMb = bytesComprimido / (1024.0 * 1024.0);

            Map<String, Object> stats = new HashMap<>();
            stats.put("hilos", cantidadHilos);      
            stats.put("lotes", TAMANO_LOTE);        
            stats.put("hardwareTotales", framesHardwareTotales);
            stats.put("enviadosRAM", framesEnviadosAlBuffer);
            stats.put("procesadosTotal", procesadosTotal);
            stats.put("caras", carasTotales);
            stats.put("procesadosStream", framesProcesadosStream);
            stats.put("procesadosVaciado", procesadosVaciado);
            stats.put("tiempoVaciado", tiempoVaciadoSegundos);

            // Iteracion 1: Nuevos campos de telemetria
            stats.put("variacionExposicionMs", variacionExposicionMs);
            stats.put("variacionIso", variacionIso);
            stats.put("bytesTotalesRoi", bytesRoi);
            stats.put("bytesRoiSinCompresionMb", bytesRoiSinCompresionMb);
            stats.put("bytesRoiComprimidoMb", bytesRoiComprimidoMb);
            stats.put("porcentajeAhorro", porcentajeAhorro);
            stats.put("kbPorSegundoPorRegion", kbPorSegundoPorRegion);
            stats.put("tiempoPromedioExtraccionMs", tiempoPromedioExtraccionMs);

            // Iteracion 3: Metricas de compresion y escritura a disco
            stats.put("tiempoCompresionMs", tiempoCompresionMs);
            stats.put("tiempoEscrituraDiscoMs", tiempoEscrituraDiscoMs);
            stats.put("framesEscritosDisco", framesEscritosDisco);
            
            Log.d("EDGE_BENCH", "END_TEST|1 consumidor Bitmap|" + framesHardwareTotales + "|" + carasTotales);

            if (pendingResult != null) {
                new Handler(Looper.getMainLooper()).post(() -> {
                    pendingResult.success(stats);
                    pendingResult = null;
                });
            }

        } catch (InterruptedException e) {
            e.printStackTrace();
        }
    }

    @NonNull @Override public View getView() { return contenedor; }

    @Override public void dispose() {
        isBenchmarking = false;
        if (ejecutorCamara != null) ejecutorCamara.shutdown();
        if (pool != null) pool.detener();
        if (proveedorCamara != null) proveedorCamara.unbindAll();
    }
}