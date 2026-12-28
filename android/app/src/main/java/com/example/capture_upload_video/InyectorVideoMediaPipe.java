package com.example.capture_upload_video;

import android.content.Context;
import android.graphics.Bitmap;
import android.media.Image;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.util.Log;

import androidx.lifecycle.LifecycleOwner;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Inyector de cuadros de video pregrabado para pruebas de consumo energético.
 * Utiliza decodificación nativa por hardware (MediaExtractor + MediaCodec) con
 * conversión matemática YUV420 a RGB ultrarrápida (bloques de memoria primitiva y aritmética entera BT.601),
 * manteniendo el 100% de fidelidad (sin pérdidas JPG) e inyectando los cuadros con cadencia
 * estricta de 30 FPS constantes (1 frame cada 33.333 ms) directamente al pipeline de MediaPipe.
 */
public class InyectorVideoMediaPipe {
    private static final String TAG = "InyectorVideoMP";

    private final Context contexto;
    private final LifecycleOwner lifecycleOwner;
    private final String videoPath;
    private final String outputBinPath;
    private final int cantidadHilos;
    private final int tamanoLote;

    // Buffer de frames nativo para MediaPipe
    private final BufferDeFrames buffer;
    private final PoolDeDetectores pool;

    // Tope máximo de frames decodificados acumulados en BufferDeFrames (40 frames = 4 lotes de 10 ~147 MB)
    // Evita que en dispositivos con menos RAM (ej. 3 GB) se acumulen cientos de Bitmaps sin reciclar y lmkd mate el proceso
    private static final int MAX_FRAMES_EN_BUFFER = 40;

    // Ventana exacta de cámara física activa (60.0 s), en simetría con RecordingSimulator (flut_testing)
    // y con la captura real de 60 s en extraccion_roi, evitando que el backpressure estire el encendido de cámara
    private static final long DURACION_CAMARA_FISICA_MS = 60_000L;

    // Cola acotada para pre-decodificar frames por hardware sin saturar la memoria RAM (máx 5 frames ~18 MB)
    private final BlockingQueue<FrameNativo> preCola;
    private final AtomicBoolean decodificacionTerminada = new AtomicBoolean(false);

    public InyectorVideoMediaPipe(Context contexto, LifecycleOwner lifecycleOwner, String videoPath, String outputBinPath, int cantidadHilos, int tamanoLote) {
        this.contexto = contexto;
        this.lifecycleOwner = lifecycleOwner;
        this.videoPath = videoPath;
        this.outputBinPath = outputBinPath;
        this.cantidadHilos = cantidadHilos;
        this.tamanoLote = tamanoLote;

        this.buffer = new BufferDeFrames();
        this.pool = new PoolDeDetectores(contexto, buffer, cantidadHilos, tamanoLote);
        this.preCola = new ArrayBlockingQueue<>(5); // Máximo 5 frames en RAM
    }

    public Map<String, Object> ejecutar() throws Exception {
        File videoFile = new File(videoPath);
        if (!videoFile.exists()) {
            throw new IOException("El archivo de video no existe: " + videoPath);
        }

        // 0. Encender la cámara frontal física (Preview offscreen + ImageAnalysis descartado)
        // para contabilizar el consumo real del sensor CMOS + ISP durante exactamente 60.0 s,
        // sin procesar ningún fotograma proveniente de la cámara.
        SimuladorCamaraEnVivo simuladorCamara = new SimuladorCamaraEnVivo(contexto, lifecycleOwner);
        simuladorCamara.iniciar();

        ScheduledExecutorService temporizadorCamara = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "TemporizadorCorteCamara60s");
            t.setDaemon(true);
            return t;
        });

        try {
        // 1. Iniciar el pool de detectores de MediaPipe
        pool.iniciar();

        // 2. Cronometrar T_proc y programar el apagado estricto de la cámara física a los 60.0 s
        long inicioProc = System.currentTimeMillis();
        temporizadorCamara.schedule(() -> {
            Log.i(TAG, "Corte de cámara física a los 60.0 s exactos");
            simuladorCamara.detener();
        }, DURACION_CAMARA_FISICA_MS, TimeUnit.MILLISECONDS);

        // 3. Configurar decodificador nativo por hardware (MediaExtractor + MediaCodec)
        MediaExtractor extractor = new MediaExtractor();
        extractor.setDataSource(videoPath);

        int videoTrackIndex = -1;
        MediaFormat format = null;
        for (int i = 0; i < extractor.getTrackCount(); i++) {
            MediaFormat mf = extractor.getTrackFormat(i);
            String mime = mf.getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith("video/")) {
                videoTrackIndex = i;
                format = mf;
                break;
            }
        }

        if (videoTrackIndex < 0 || format == null) {
            extractor.release();
            throw new IOException("No se encontró pista de video en " + videoPath);
        }

        extractor.selectTrack(videoTrackIndex);

        int width = format.getInteger(MediaFormat.KEY_WIDTH);
        int height = format.getInteger(MediaFormat.KEY_HEIGHT);
        int rotation = format.containsKey(MediaFormat.KEY_ROTATION) ? format.getInteger(MediaFormat.KEY_ROTATION) : 0;
        String mime = format.getString(MediaFormat.KEY_MIME);

        MediaCodec codec = MediaCodec.createDecoderByType(mime);
        codec.configure(format, null, null, 0);
        codec.start();

        // 4. Hilo decodificador por hardware con conversión optimizada
        final int videoWidth = width;
        final int videoHeight = height;
        final int videoRotation = rotation;

        Thread hiloDecodificador = new Thread(() -> {
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean sawInputEOS = false;
            boolean sawOutputEOS = false;
            ConversorYuvFast conversor = new ConversorYuvFast(videoWidth, videoHeight);

            try {
                while (!sawOutputEOS && !Thread.currentThread().isInterrupted()) {
                    // Alimentar buffers de entrada al decodificador de hardware
                    if (!sawInputEOS) {
                        int inIndex = codec.dequeueInputBuffer(5000);
                        if (inIndex >= 0) {
                            ByteBuffer inBuffer = codec.getInputBuffer(inIndex);
                            if (inBuffer != null) {
                                int sampleSize = extractor.readSampleData(inBuffer, 0);
                                if (sampleSize < 0) {
                                    codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                    sawInputEOS = true;
                                } else {
                                    long ptsUs = extractor.getSampleTime();
                                    codec.queueInputBuffer(inIndex, 0, sampleSize, ptsUs, 0);
                                    extractor.advance();
                                }
                            }
                        }
                    }

                    // Extraer buffers decodificados por hardware
                    int outIndex = codec.dequeueOutputBuffer(info, 5000);
                    if (outIndex >= 0) {
                        if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            sawOutputEOS = true;
                        }
                        if (info.size > 0) {
                            Image image = codec.getOutputImage(outIndex);
                            if (image != null) {
                                Bitmap bitmap = conversor.convertir(image);
                                long timestampMs = info.presentationTimeUs / 1000L;
                                FrameNativo frame = new FrameNativo(bitmap, timestampMs, videoRotation);
                                preCola.put(frame); // Bloquea si hay 5 frames en RAM (backpressure)
                                image.close();
                            }
                        }
                        codec.releaseOutputBuffer(outIndex, false);
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                Log.e(TAG, "Error en decodificador nativo MediaCodec: " + e.getMessage(), e);
            } finally {
                decodificacionTerminada.set(true);
                try {
                    codec.stop();
                    codec.release();
                    extractor.release();
                } catch (Exception ignored) {}
            }
        }, "MediaCodecHardwareThread");
        hiloDecodificador.start();

        // 5. Pre-buffering: Esperar a que la preCola tenga al menos 3 frames listos
        while (preCola.size() < 3 && !decodificacionTerminada.get()) {
            Thread.sleep(10);
        }

        final java.util.concurrent.atomic.AtomicInteger framesInyectados = new java.util.concurrent.atomic.AtomicInteger(0);

        // 6. Inyección con cadencia de 30 FPS exactos (1 frame cada 33.333 ms, sin deriva acumulada)
        Thread hiloInyector = new Thread(() -> {
            try {
                long inicioInyeccionNs = System.nanoTime();
                long frameIndex = 0;
                final long periodoFrameNs = 33_333_333L; // 33.333333 ms por frame

                while (!decodificacionTerminada.get() || !preCola.isEmpty()) {
                    // Backpressure sobre BufferDeFrames para no superar el límite de RAM nativa en dispositivos de 3 GB
                    while (buffer.obtenerTamano() >= MAX_FRAMES_EN_BUFFER && !Thread.currentThread().isInterrupted()) {
                        Thread.sleep(5);
                    }
                    FrameNativo frame = preCola.poll(100, TimeUnit.MILLISECONDS);
                    if (frame != null) {
                        buffer.agregarFrame(frame);
                        frameIndex++;
                        framesInyectados.incrementAndGet();

                        // Cadencia temporal estricta para emular captura en vivo a 30 FPS
                        long tiempoObjetivoNs = inicioInyeccionNs + (frameIndex * periodoFrameNs);
                        long tiempoActualNs = System.nanoTime();
                        long descansoNs = tiempoObjetivoNs - tiempoActualNs;

                        if (descansoNs > 0) {
                            long millis = descansoNs / 1_000_000L;
                            int nanos = (int) (descansoNs % 1_000_000L);
                            Thread.sleep(millis, nanos);
                        }
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                Log.e(TAG, "Error en inyección a buffer: " + e.getMessage(), e);
            }
        }, "InyectorCadencia30FPS");

        hiloInyector.start();
        hiloInyector.join();

        // 6b. Asegurar el apagado de la cámara física si la inyección terminó antes de los 60.0 s
        // (si ya se apagó a los 60.0 s exactos por el temporizador, detener() es idempotente)
        temporizadorCamara.shutdownNow();
        simuladorCamara.detener();

        // 7. Vaciado del buffer: esperar a que los hilos de MediaPipe terminen de procesar todos los frames inyectados
        int totalInyectados = framesInyectados.get();
        long timeoutMs = System.currentTimeMillis() + 120000L;
        while (pool.framesProcesados.get() < totalInyectados && System.currentTimeMillis() < timeoutMs) {
            Thread.sleep(20);
        }
        Thread.sleep(100); // Margen para concluir la adición del último lote a la lista en RAM

        // 8. Detener el pool de MediaPipe
        pool.detener();

        // 9. Escritura del archivo binario sesion_roi.bin a disco
        List<FrameRoisExtraidos> framesExtraidos = pool.obtenerFramesExtraidos();
        int framesEscritosDisco = 0;
        try {
            framesEscritosDisco = EscritorArchivoBinarioRois.guardarSesionEnDisco(framesExtraidos, outputBinPath);
        } finally {
            pool.limpiarFramesExtraidos();
            buffer.limpiarTodo();
        }

        // 10. Detener cronómetro T_proc y generar estadísticas
        long finProc = System.currentTimeMillis();
        double tProcS = (finProc - inicioProc) / 1000.0;
        int framesProcTotal = pool.framesProcesados.get();
        double fps = tProcS > 0 ? (framesProcTotal / tProcS) : 0.0;
        int carasTotales = pool.framesCara.get();

        File binFile = new File(outputBinPath);
        long binSizeBytes = binFile.exists() ? binFile.length() : 0L;

        Map<String, Object> stats = new HashMap<>();
        stats.put("tProcS", tProcS);
        stats.put("framesProc", framesProcTotal);
        stats.put("fps", fps);
        stats.put("caras", carasTotales);
        stats.put("framesBin", framesEscritosDisco);
        stats.put("tamanoBinBytes", binSizeBytes);
        stats.put("rutaBin", outputBinPath);
        stats.put("framesCamaraPreview", simuladorCamara.obtenerFramesPreview());
        stats.put("framesCamaraAnalisis", simuladorCamara.obtenerFramesAnalisis());

        return stats;
        } finally {
            // Garantizar el cierre del temporizador y la liberación de la cámara física ante cualquier excepción
            temporizadorCamara.shutdownNow();
            simuladorCamara.detener();
        }
    }

    /**
     * Conversor matemático ultrarrápido YUV_420_888 a ARGB_8888 sin pérdida (ITU-R BT.601).
     * Reutiliza arrays primitivos en memoria para evitar llamadas JNI por píxel y presión sobre el GC.
     */
    private static class ConversorYuvFast {
        private final int width;
        private final int height;
        private final int[] argbBuffer;
        private byte[] yArray;
        private byte[] uArray;
        private byte[] vArray;

        public ConversorYuvFast(int width, int height) {
            this.width = width;
            this.height = height;
            this.argbBuffer = new int[width * height];
        }

        public Bitmap convertir(Image image) {
            Image.Plane[] planes = image.getPlanes();
            ByteBuffer yBuffer = planes[0].getBuffer();
            ByteBuffer uBuffer = planes[1].getBuffer();
            ByteBuffer vBuffer = planes[2].getBuffer();

            int yRemaining = yBuffer.remaining();
            int uRemaining = uBuffer.remaining();
            int vRemaining = vBuffer.remaining();

            if (yArray == null || yArray.length < yRemaining) {
                yArray = new byte[yRemaining];
            }
            if (uArray == null || uArray.length < uRemaining) {
                uArray = new byte[uRemaining];
            }
            if (vArray == null || vArray.length < vRemaining) {
                vArray = new byte[vRemaining];
            }

            yBuffer.rewind();
            yBuffer.get(yArray, 0, yRemaining);

            uBuffer.rewind();
            uBuffer.get(uArray, 0, uRemaining);

            vBuffer.rewind();
            vBuffer.get(vArray, 0, vRemaining);

            int yRowStride = planes[0].getRowStride();
            int uRowStride = planes[1].getRowStride();
            int uPixelStride = planes[1].getPixelStride();
            int vRowStride = planes[2].getRowStride();
            int vPixelStride = planes[2].getPixelStride();

            int argbIndex = 0;
            for (int y = 0; y < height; y++) {
                int yRowOffset = y * yRowStride;
                int uRowOffset = (y >> 1) * uRowStride;
                int vRowOffset = (y >> 1) * vRowStride;

                for (int x = 0; x < width; x += 2) {
                    int uvX = x >> 1;
                    int uIndex = uRowOffset + uvX * uPixelStride;
                    int vIndex = vRowOffset + uvX * vPixelStride;

                    int uVal = (uIndex < uRemaining) ? ((uArray[uIndex] & 0xFF) - 128) : 0;
                    int vVal = (vIndex < vRemaining) ? ((vArray[vIndex] & 0xFF) - 128) : 0;

                    // ITU-R BT.601 punto fijo (factor 1024)
                    int rOffset = (1436 * vVal) >> 10;
                    int gOffset = (352 * uVal + 731 * vVal) >> 10;
                    int bOffset = (1815 * uVal) >> 10;

                    // Primer pixel (x)
                    int yIdx1 = yRowOffset + x;
                    int yVal1 = (yIdx1 < yRemaining) ? (yArray[yIdx1] & 0xFF) : 0;
                    int r1 = yVal1 + rOffset;
                    int g1 = yVal1 - gOffset;
                    int b1 = yVal1 + bOffset;

                    if (r1 < 0) r1 = 0; else if (r1 > 255) r1 = 255;
                    if (g1 < 0) g1 = 0; else if (g1 > 255) g1 = 255;
                    if (b1 < 0) b1 = 0; else if (b1 > 255) b1 = 255;

                    argbBuffer[argbIndex++] = 0xFF000000 | (r1 << 16) | (g1 << 8) | b1;

                    // Segundo pixel (x + 1)
                    if (x + 1 < width) {
                        int yIdx2 = yRowOffset + x + 1;
                        int yVal2 = (yIdx2 < yRemaining) ? (yArray[yIdx2] & 0xFF) : 0;
                        int r2 = yVal2 + rOffset;
                        int g2 = yVal2 - gOffset;
                        int b2 = yVal2 + bOffset;

                        if (r2 < 0) r2 = 0; else if (r2 > 255) r2 = 255;
                        if (g2 < 0) g2 = 0; else if (g2 > 255) g2 = 255;
                        if (b2 < 0) b2 = 0; else if (b2 > 255) b2 = 255;

                        argbBuffer[argbIndex++] = 0xFF000000 | (r2 << 16) | (g2 << 8) | b2;
                    }
                }
            }

            return Bitmap.createBitmap(argbBuffer, width, height, Bitmap.Config.ARGB_8888);
        }
    }
}
