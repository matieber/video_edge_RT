package com.example.capture_upload_video;

import android.content.Context;
import android.util.Log;

import com.google.mediapipe.framework.image.BitmapImageBuilder;
import com.google.mediapipe.framework.image.MPImage;
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker;
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult;
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker.FaceLandmarkerOptions;
import com.google.mediapipe.tasks.core.Delegate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public class PoolDeDetectores {

    private static final String TAG = "PoolDetectores";

    // -----------------------------------------------------------------------
    //  Indices de landmarks de MediaPipe para cada Region de Interes (ROI)
    // -----------------------------------------------------------------------

    /** ROI 0 - Frente: union de bordes superior, inferior, izquierdo y derecho */
    private static final int[] LANDMARKS_FRENTE = {
            103, 104, 105, 332, 333, 334, 67, 109, 10, 338, 297, 66, 107, 9, 336, 296
    };

    /** ROI 1 - Mejilla Izquierda */
    private static final int[] LANDMARKS_MEJILLA_IZQUIERDA = {
            117, 50, 205, 36, 142, 100, 120, 119, 118
    };

    /** ROI 2 - Mejilla Derecha */
    private static final int[] LANDMARKS_MEJILLA_DERECHA = {
            346, 280, 425, 266, 371, 329, 349, 348, 347
    };

    /** Todos los conjuntos de landmarks agrupados por indice de region (0, 1, 2) */
    private static final int[][] LANDMARKS_POR_REGION = {
            LANDMARKS_FRENTE,
            LANDMARKS_MEJILLA_IZQUIERDA,
            LANDMARKS_MEJILLA_DERECHA
    };

    /** IDs de region correspondientes a cada conjunto de landmarks */
    private static final byte ID_REGION_FRENTE = 0;
    private static final byte ID_REGION_MEJILLA_IZQUIERDA = 1;
    private static final byte ID_REGION_MEJILLA_DERECHA = 2;
    private static final byte[] IDS_REGIONES = {
            ID_REGION_FRENTE, ID_REGION_MEJILLA_IZQUIERDA, ID_REGION_MEJILLA_DERECHA
    };

    /** Porcentaje de margen interno (inset) aplicado a cada lado del bounding box */
    private static final float PORCENTAJE_MARGEN_INTERNO = 0.12f;

    /** Cantidad de regiones de interes a extraer por frame */
    private static final int CANTIDAD_REGIONES = 3;

    // -----------------------------------------------------------------------
    //  Campos de instancia del pool
    // -----------------------------------------------------------------------

    private final Context contexto;
    private ExecutorService poolDeHilos;
    private final BufferDeFrames buffer;
    private List<FaceLandmarker> detectores;
    private final int cantidadHilos;
    private final int tamanoLote;

    private volatile boolean estaCorriendo = false;

    public final AtomicInteger framesProcesados = new AtomicInteger(0);
    public final AtomicInteger framesCara = new AtomicInteger(0);

    // --- Iteracion 3: Lista thread-safe para acumular ROIs extraidas en RAM ---
    private final List<FrameRoisExtraidos> framesExtraidosEnRam =
            Collections.synchronizedList(new ArrayList<>(1900));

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

        // Iteracion 3: Limpiar la lista de frames extraidos de la sesion anterior
        framesExtraidosEnRam.clear();

        this.poolDeHilos = Executors.newFixedThreadPool(cantidadHilos, r -> {
            return new Thread(r, "MP-Consumidor-" + Thread.currentThread().getId());
        });
        this.detectores = new ArrayList<>();

        // Configuracion base para cargar el modelo preentrenado localmente
        BaseOptions baseOptions = BaseOptions.builder()
                .setModelAssetPath("modelos/face_landmarker.task")
                .build();

        // El modo IMAGE permite deteccion frame a frame independiente entre hilos
        FaceLandmarkerOptions opciones = FaceLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.IMAGE)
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
        // Buffer de pixeles ARGB reutilizable por hilo para evitar presion sobre el GC.
        // Se redimensiona solo si alguna region supera el tamano inicial.
        int[] bufferPixelesArgbHilo = new int[200 * 200];

        while (estaCorriendo) {
            try {
                List<FrameNativo> lote = buffer.extraerLote(this.tamanoLote);
                
                Log.d(TAG, "Soy el hilo " + idHilo + " y agarre un lote de " + lote.size() + " frames.");

                // Se procesa la secuencia frame a frame
                for (FrameNativo frame : lote) {
                    MPImage mpImage = null;
                    try {
                        Log.d(TAG, "Hilo " + idHilo + " procesando frame timestamp: " + frame.timestamp);

                        mpImage = new BitmapImageBuilder(frame.bitmap).build();
                        FaceLandmarkerResult resultado = detector.detect(mpImage);

                        framesProcesados.incrementAndGet();

                        boolean hayCaraDetectada = resultado != null
                                && resultado.faceLandmarks() != null
                                && !resultado.faceLandmarks().isEmpty();

                        if (hayCaraDetectada) {
                            List<NormalizedLandmark> landmarksRostro = resultado.faceLandmarks().get(0);
                            int anchoBitmap = frame.bitmap.getWidth();
                            int altoBitmap = frame.bitmap.getHeight();

                            long inicioExtraccionNs = System.nanoTime();

                            // Calcular y validar las 3 regiones antes de extraer pixeles
                            RegionExtraida[] regionesExtraidas = new RegionExtraida[CANTIDAD_REGIONES];
                            boolean todasLasRegionesValidas = true;

                            // Primero: calcular geometria y validar que las 3 esten dentro del encuadre
                            short[][] geometrias = new short[CANTIDAD_REGIONES][4]; // [coordX, coordY, ancho, alto]

                            for (int indiceRegion = 0; indiceRegion < CANTIDAD_REGIONES; indiceRegion++) {
                                int[] indicesLandmarks = LANDMARKS_POR_REGION[indiceRegion];

                                // Encontrar bounding box del poligono de landmarks
                                float minXf = Float.MAX_VALUE;
                                float maxXf = Float.MIN_VALUE;
                                float minYf = Float.MAX_VALUE;
                                float maxYf = Float.MIN_VALUE;

                                for (int indiceLandmark : indicesLandmarks) {
                                    NormalizedLandmark landmark = landmarksRostro.get(indiceLandmark);
                                    float pixelX = landmark.x() * anchoBitmap;
                                    float pixelY = landmark.y() * altoBitmap;

                                    if (pixelX < minXf) minXf = pixelX;
                                    if (pixelX > maxXf) maxXf = pixelX;
                                    if (pixelY < minYf) minYf = pixelY;
                                    if (pixelY > maxYf) maxYf = pixelY;
                                }

                                // Aplicar margen interno de seguridad (inset bounding box)
                                float anchoBruto = maxXf - minXf;
                                float altoBruto = maxYf - minYf;
                                int recorteHorizontal = Math.round(anchoBruto * PORCENTAJE_MARGEN_INTERNO);
                                int recorteVertical = Math.round(altoBruto * PORCENTAJE_MARGEN_INTERNO);

                                int coordX = Math.round(minXf) + recorteHorizontal;
                                int coordY = Math.round(minYf) + recorteVertical;
                                int anchoRegion = Math.round(anchoBruto) - (2 * recorteHorizontal);
                                int altoRegion = Math.round(altoBruto) - (2 * recorteVertical);

                                // Validacion estricta: sin clamping, si alguna region
                                // se sale del frame, el frame completo es invalido
                                if (anchoRegion <= 0 || altoRegion <= 0
                                        || coordX < 0 || coordY < 0
                                        || (coordX + anchoRegion) > anchoBitmap
                                        || (coordY + altoRegion) > altoBitmap) {
                                    todasLasRegionesValidas = false;
                                    Log.d(TAG, "Hilo " + idHilo + " frame ts=" + frame.timestamp
                                            + " region " + indiceRegion + " fuera de encuadre"
                                            + " [x=" + coordX + " y=" + coordY
                                            + " w=" + anchoRegion + " h=" + altoRegion
                                            + " bmpW=" + anchoBitmap + " bmpH=" + altoBitmap + "]");
                                    break;
                                }

                                geometrias[indiceRegion][0] = (short) coordX;
                                geometrias[indiceRegion][1] = (short) coordY;
                                geometrias[indiceRegion][2] = (short) anchoRegion;
                                geometrias[indiceRegion][3] = (short) altoRegion;
                            }

                            if (todasLasRegionesValidas) {
                                // Segundo: extraer pixeles RGB de cada region validada
                                for (int indiceRegion = 0; indiceRegion < CANTIDAD_REGIONES; indiceRegion++) {
                                    short coordX = geometrias[indiceRegion][0];
                                    short coordY = geometrias[indiceRegion][1];
                                    short anchoRegion = geometrias[indiceRegion][2];
                                    short altoRegion = geometrias[indiceRegion][3];

                                    int totalPixelesRegion = anchoRegion * altoRegion;

                                    // Redimensionar buffer reutilizable si la region es mas grande que el actual
                                    if (totalPixelesRegion > bufferPixelesArgbHilo.length) {
                                        bufferPixelesArgbHilo = new int[totalPixelesRegion];
                                    }

                                    // Extraer pixeles ARGB directamente del bitmap original (sin sub-bitmap)
                                    frame.bitmap.getPixels(bufferPixelesArgbHilo, 0, anchoRegion,
                                            coordX, coordY, anchoRegion, altoRegion);

                                    // Convertir ARGB a RGB crudo descartando canal Alpha
                                    int totalBytesRgb = totalPixelesRegion * 3;
                                    byte[] bytesRgbCrudos = new byte[totalBytesRgb];
                                    int indiceByte = 0;

                                    for (int indicePixel = 0; indicePixel < totalPixelesRegion; indicePixel++) {
                                        int pixelArgb = bufferPixelesArgbHilo[indicePixel];
                                        bytesRgbCrudos[indiceByte++] = (byte) ((pixelArgb >> 16) & 0xFF); // Rojo
                                        bytesRgbCrudos[indiceByte++] = (byte) ((pixelArgb >> 8) & 0xFF);  // Verde
                                        bytesRgbCrudos[indiceByte++] = (byte) (pixelArgb & 0xFF);         // Azul
                                    }

                                    regionesExtraidas[indiceRegion] = new RegionExtraida(
                                            IDS_REGIONES[indiceRegion],
                                            coordX, coordY,
                                            anchoRegion, altoRegion,
                                            bytesRgbCrudos);
                                }

                                // Construir el objeto con las 3 ROIs del frame
                                FrameRoisExtraidos frameExtraido = new FrameRoisExtraidos(
                                        frame.timestamp, regionesExtraidas);

                                // Detener cronometro y actualizar metricas atomicas
                                long duracionExtraccionNs = System.nanoTime() - inicioExtraccionNs;
                                NativeCameraView.tiempoTotalExtraccionNs.addAndGet(duracionExtraccionNs);
                                NativeCameraView.bytesTotalesRoi.addAndGet(frameExtraido.calcularPesoTotalEnBytes());

                                // Iteracion 3: Acumular el frame en RAM para escritura posterior
                                framesExtraidosEnRam.add(frameExtraido);

                                // Solo se cuenta como frame con cara si las 3 ROIs fueron extraidas validamente
                                framesCara.incrementAndGet();
                            } else {
                                // Frame con cara pero ROIs fuera de encuadre: no se cuenta como framesCara
                                continue;
                            }
                        }
                        // Si no hay cara detectada, no se incrementa framesCara

                    } finally {
                        // Liberacion de memoria: cerrar MPImage y reciclar Bitmap nativo
                        if (mpImage != null) {
                            mpImage.close();
                        }
                        if (frame.bitmap != null && !frame.bitmap.isRecycled()) {
                            frame.bitmap.recycle();
                        }
                    }
                }

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                Log.e(TAG, "Error general en hilo " + idHilo, e);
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

    // -----------------------------------------------------------------------
    //  Iteracion 3: Acceso a los frames extraidos acumulados en RAM
    // -----------------------------------------------------------------------

    /** Devuelve la lista de frames con ROIs extraidas acumulados durante la sesion */
    public List<FrameRoisExtraidos> obtenerFramesExtraidos() {
        return framesExtraidosEnRam;
    }

    /** Libera la RAM ocupada por los frames extraidos tras escribir el archivo */
    public void limpiarFramesExtraidos() {
        framesExtraidosEnRam.clear();
    }
}