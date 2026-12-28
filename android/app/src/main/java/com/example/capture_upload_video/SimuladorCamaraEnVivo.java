package com.example.capture_upload_video;

import android.content.Context;
import android.graphics.ImageFormat;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.media.Image;
import android.media.ImageReader;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.Log;
import android.util.Range;
import android.util.Size;
import android.view.Surface;

import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.camera.camera2.interop.Camera2CameraControl;
import androidx.camera.camera2.interop.Camera2Interop;
import androidx.camera.camera2.interop.CaptureRequestOptions;
import androidx.camera.camera2.interop.ExperimentalCamera2Interop;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.Preview;
import androidx.camera.core.resolutionselector.AspectRatioStrategy;
import androidx.camera.core.resolutionselector.ResolutionSelector;
import androidx.camera.core.resolutionselector.ResolutionStrategy;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LifecycleOwner;

import com.google.common.util.concurrent.ListenableFuture;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Mantiene la cámara frontal física encendida y transmitiendo con la misma sesión CameraX
 * de dos streams que NativeCameraView (Preview + ImageAnalysis a 1280x720 y 30 FPS con
 * configuración ISP equivalente) durante la ventana de inyección de video pregrabado,
 * descartando todos los cuadros de la cámara física sin procesarlos.
 *
 * El stream Preview se drena en una SurfaceTexture respaldada por un contexto EGL14 1x1
 * offscreen (con respaldo a ImageReader PRIVATE), conservando la pantalla en negro absoluto
 * (#000000) para mantener paridad de panel OLED con flut_testing.
 */
@OptIn(markerClass = ExperimentalCamera2Interop.class)
public class SimuladorCamaraEnVivo {
    private static final String TAG = "SimCamaraEnVivo";
    private static final int MAX_INTENTOS = 3;
    private static final long ESPERA_REINTENTO_MS = 2000L;
    private static final long TIMEOUT_OPERACION_MS = 8000L;
    private static final long TIMEOUT_PRIMER_FRAME_MS = 4000L;

    private final Context contexto;
    private final LifecycleOwner lifecycleOwner;

    private ProcessCameraProvider proveedorCamara;
    private Camera camara;
    private ExecutorService ejecutorAnalisis;

    private HandlerThread eglThread;
    private Handler eglHandler;

    // Recursos del consumidor offscreen del stream Preview
    private EGLDisplay eglDisplay = EGL14.EGL_NO_DISPLAY;
    private EGLContext eglContext = EGL14.EGL_NO_CONTEXT;
    private EGLSurface eglSurface = EGL14.EGL_NO_SURFACE;
    private final int[] texturaOes = new int[]{0};
    private SurfaceTexture surfaceTexturePreview;
    private Surface surfacePreview;
    private ImageReader imageReaderFallback;

    private final AtomicBoolean activo = new AtomicBoolean(false);
    private final AtomicBoolean detenido = new AtomicBoolean(false);
    private final AtomicInteger framesPreview = new AtomicInteger(0);
    private final AtomicInteger framesAnalisis = new AtomicInteger(0);
    private volatile CountDownLatch latchSurfaceLiberada;

    public SimuladorCamaraEnVivo(@NonNull Context contexto, @NonNull LifecycleOwner lifecycleOwner) {
        this.contexto = contexto.getApplicationContext();
        this.lifecycleOwner = lifecycleOwner;
    }

    public int obtenerFramesPreview() {
        return framesPreview.get();
    }

    public int obtenerFramesAnalisis() {
        return framesAnalisis.get();
    }

    /**
     * Inicia la cámara frontal física con reintentos ante fallos transitorios del HAL Camera2.
     */
    public void iniciar() throws Exception {
        Exception ultimoError = null;
        for (int intento = 1; intento <= MAX_INTENTOS; intento++) {
            try {
                iniciarUnIntento();
                Log.i(TAG, "Camara fisica frontal iniciada (intento " + intento + "/" + MAX_INTENTOS
                        + ") | framesIniciales preview=" + framesPreview.get()
                        + ", analisis=" + framesAnalisis.get());
                return;
            } catch (Exception e) {
                ultimoError = e;
                Log.w(TAG, "Error al iniciar camara fisica (intento " + intento + "/" + MAX_INTENTOS + "): " + e.getMessage());
                limpiarRecursosInternos();
                if (intento < MAX_INTENTOS) {
                    Thread.sleep(ESPERA_REINTENTO_MS);
                }
            }
        }
        throw new IllegalStateException("No se pudo iniciar la camara fisica tras " + MAX_INTENTOS + " intentos", ultimoError);
    }

    private void iniciarUnIntento() throws Exception {
        framesPreview.set(0);
        framesAnalisis.set(0);
        detenido.set(false);
        activo.set(true);

        ejecutorAnalisis = Executors.newSingleThreadExecutor();
        eglThread = new HandlerThread("SimCamaraPreviewEgl");
        eglThread.start();
        eglHandler = new Handler(eglThread.getLooper());

        CountDownLatch latchInicio = new CountDownLatch(1);
        AtomicReference<Throwable> errorInicio = new AtomicReference<>();

        ListenableFuture<ProcessCameraProvider> futuroProveedor = ProcessCameraProvider.getInstance(contexto);
        futuroProveedor.addListener(() -> {
            try {
                if (!activo.get()) {
                    latchInicio.countDown();
                    return;
                }

                proveedorCamara = futuroProveedor.get();

                ResolutionSelector selector720p = new ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                        .setResolutionStrategy(new ResolutionStrategy(
                                new Size(1280, 720),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                        ))
                        .build();

                // 1. Stream Preview real drenado fuera de pantalla (sin encender píxeles OLED)
                Preview preview = new Preview.Builder()
                        .setResolutionSelector(selector720p)
                        .build();

                preview.setSurfaceProvider(runnable -> {
                    Handler h = eglHandler;
                    if (h != null) {
                        h.post(runnable);
                    }
                }, request -> {
                    Size resolucion = request.getResolution();
                    Surface surface = crearSurfacePreviewOffscreen(resolucion.getWidth(), resolucion.getHeight());
                    if (surface == null) {
                        request.willNotProvideSurface();
                        return;
                    }
                    final CountDownLatch latchLocal = new CountDownLatch(1);
                    latchSurfaceLiberada = latchLocal;
                    request.provideSurface(surface, runnable -> {
                        Handler h = eglHandler;
                        if (h != null) {
                            h.post(runnable);
                        }
                    }, result -> {
                        liberarRecursosPreviewEnHiloEgl();
                        latchLocal.countDown();
                    });
                });

                // 2. Stream ImageAnalysis en YUV_420_888 descartando cada cuadro sin procesarlo
                ImageAnalysis.Builder builderAnalisis = new ImageAnalysis.Builder()
                        .setResolutionSelector(selector720p)
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST);

                aplicarConfiguracionIsp(builderAnalisis);

                ImageAnalysis analizador = builderAnalisis.build();
                analizador.setAnalyzer(ejecutorAnalisis, imageProxy -> {
                    if (activo.get()) {
                        framesAnalisis.incrementAndGet();
                    }
                    imageProxy.close();
                });

                proveedorCamara.unbindAll();
                camara = proveedorCamara.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_FRONT_CAMERA,
                        preview,
                        analizador
                );

                // Bloqueo fotométrico AE/AWB equivalente al de NativeCameraView durante la sesión
                configurarBloqueoFotometrico(true);

            } catch (Throwable t) {
                errorInicio.set(t);
            } finally {
                latchInicio.countDown();
            }
        }, ContextCompat.getMainExecutor(contexto));

        boolean completado = latchInicio.await(TIMEOUT_OPERACION_MS, TimeUnit.MILLISECONDS);
        if (!completado) {
            throw new IllegalStateException("Timeout esperando inicializacion de CameraX");
        }

        Throwable error = errorInicio.get();
        if (error != null) {
            if (error instanceof Exception) {
                throw (Exception) error;
            }
            throw new RuntimeException(error);
        }

        // Confirmar que el sensor físico comenzó a entregar cuadros antes de iniciar la inyección
        long limiteEspera = System.currentTimeMillis() + TIMEOUT_PRIMER_FRAME_MS;
        while (framesAnalisis.get() == 0 && System.currentTimeMillis() < limiteEspera) {
            Thread.sleep(25);
        }
        if (framesAnalisis.get() == 0) {
            throw new IllegalStateException("La camara frontal no entrego cuadros dentro de " + TIMEOUT_PRIMER_FRAME_MS + " ms");
        }
    }

    /**
     * Detiene y libera la cámara física y los recursos offscreen de forma idempotente y sincronizada.
     */
    public synchronized void detener() {
        if (!detenido.compareAndSet(false, true)) {
            return;
        }
        int totalPreview = framesPreview.get();
        int totalAnalisis = framesAnalisis.get();
        limpiarRecursosInternos();
        Log.i(TAG, "Camara fisica detenida | framesPreview=" + totalPreview
                + " | framesAnalisis=" + totalAnalisis + " (0 frames procesados)");
    }

    private void limpiarRecursosInternos() {
        activo.set(false);

        // 1. Desvincular CameraX en el hilo principal
        final ProcessCameraProvider proveedor = proveedorCamara;
        if (proveedor != null) {
            CountDownLatch latchUnbind = new CountDownLatch(1);
            new Handler(Looper.getMainLooper()).post(() -> {
                try {
                    configurarBloqueoFotometrico(false);
                    proveedor.unbindAll();
                } catch (Exception e) {
                    Log.w(TAG, "Error en unbindAll de camara fisica: " + e.getMessage());
                } finally {
                    camara = null;
                    latchUnbind.countDown();
                }
            });
            try {
                latchUnbind.await(TIMEOUT_OPERACION_MS, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        // 2. Esperar a que CameraX devuelva el Surface del Preview antes de destruir EGL
        final CountDownLatch latchSurface = latchSurfaceLiberada;
        if (latchSurface != null) {
            try {
                latchSurface.await(1500L, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            latchSurfaceLiberada = null;
        }

        // 3. Garantizar liberación de SurfaceTexture / EGL / ImageReader en su hilo propietario
        final Handler h = eglHandler;
        if (h != null) {
            CountDownLatch latchEgl = new CountDownLatch(1);
            boolean posted = h.post(() -> {
                try {
                    liberarRecursosPreviewEnHiloEgl();
                } finally {
                    latchEgl.countDown();
                }
            });
            if (posted) {
                try {
                    latchEgl.await(2000L, TimeUnit.MILLISECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }

        if (eglThread != null) {
            eglThread.quitSafely();
            eglThread = null;
            eglHandler = null;
        }

        if (ejecutorAnalisis != null) {
            ejecutorAnalisis.shutdownNow();
            ejecutorAnalisis = null;
        }
    }

    /**
     * Crea una Surface respaldada por EGL14 (1x1 Pbuffer) + SurfaceTexture para drenar
     * el stream Preview de CameraX sin renderizar en pantalla.
     * Si el dispositivo no permitiera EGL offscreen, usa ImageReader(PRIVATE) como respaldo.
     */
    private Surface crearSurfacePreviewOffscreen(int width, int height) {
        liberarRecursosPreviewEnHiloEgl();

        try {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            if (eglDisplay == EGL14.EGL_NO_DISPLAY) {
                throw new RuntimeException("EGL_NO_DISPLAY");
            }

            int[] version = new int[2];
            if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) {
                throw new RuntimeException("eglInitialize fallo");
            }

            int[] configAttribs = {
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_NONE
            };
            EGLConfig[] configs = new EGLConfig[1];
            int[] numConfigs = new int[1];
            if (!EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0)
                    || numConfigs[0] == 0) {
                throw new RuntimeException("eglChooseConfig sin configuracion valida");
            }

            int[] contextAttribs = {
                    EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
                    EGL14.EGL_NONE
            };
            eglContext = EGL14.eglCreateContext(eglDisplay, configs[0], EGL14.EGL_NO_CONTEXT, contextAttribs, 0);
            if (eglContext == EGL14.EGL_NO_CONTEXT) {
                throw new RuntimeException("eglCreateContext fallo");
            }

            int[] pbufferAttribs = {
                    EGL14.EGL_WIDTH, 1,
                    EGL14.EGL_HEIGHT, 1,
                    EGL14.EGL_NONE
            };
            eglSurface = EGL14.eglCreatePbufferSurface(eglDisplay, configs[0], pbufferAttribs, 0);
            if (eglSurface == EGL14.EGL_NO_SURFACE) {
                throw new RuntimeException("eglCreatePbufferSurface fallo");
            }

            if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                throw new RuntimeException("eglMakeCurrent fallo");
            }

            GLES20.glGenTextures(1, texturaOes, 0);
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texturaOes[0]);

            surfaceTexturePreview = new SurfaceTexture(texturaOes[0]);
            surfaceTexturePreview.setDefaultBufferSize(width, height);
            surfaceTexturePreview.setOnFrameAvailableListener(st -> {
                if (!activo.get()) return;
                try {
                    st.updateTexImage();
                    framesPreview.incrementAndGet();
                } catch (Exception ignored) {
                }
            }, eglHandler);

            surfacePreview = new Surface(surfaceTexturePreview);
            return surfacePreview;

        } catch (Exception e) {
            Log.w(TAG, "EGL offscreen no disponible para Preview (" + e.getMessage() + "), usando ImageReader PRIVATE");
            liberarRecursosPreviewEnHiloEgl();
            try {
                imageReaderFallback = ImageReader.newInstance(width, height, ImageFormat.PRIVATE, 3);
                imageReaderFallback.setOnImageAvailableListener(reader -> {
                    Image img = null;
                    try {
                        img = reader.acquireLatestImage();
                        if (img != null && activo.get()) {
                            framesPreview.incrementAndGet();
                        }
                    } catch (Exception ignored) {
                    } finally {
                        if (img != null) {
                            img.close();
                        }
                    }
                }, eglHandler);
                return imageReaderFallback.getSurface();
            } catch (Exception ex) {
                Log.e(TAG, "Tampoco se pudo crear ImageReader de respaldo para Preview: " + ex.getMessage());
                return null;
            }
        }
    }

    private void liberarRecursosPreviewEnHiloEgl() {
        if (surfaceTexturePreview != null) {
            try {
                surfaceTexturePreview.setOnFrameAvailableListener(null);
            } catch (Exception ignored) {}
        }
        if (surfacePreview != null) {
            try {
                surfacePreview.release();
            } catch (Exception ignored) {}
            surfacePreview = null;
        }
        if (surfaceTexturePreview != null) {
            try {
                surfaceTexturePreview.release();
            } catch (Exception ignored) {}
            surfaceTexturePreview = null;
        }
        if (texturaOes[0] != 0 && eglDisplay != EGL14.EGL_NO_DISPLAY && eglContext != EGL14.EGL_NO_CONTEXT) {
            try {
                GLES20.glDeleteTextures(1, texturaOes, 0);
            } catch (Exception ignored) {}
            texturaOes[0] = 0;
        }
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            try {
                EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
                if (eglSurface != EGL14.EGL_NO_SURFACE) {
                    EGL14.eglDestroySurface(eglDisplay, eglSurface);
                }
                if (eglContext != EGL14.EGL_NO_CONTEXT) {
                    EGL14.eglDestroyContext(eglDisplay, eglContext);
                }
                EGL14.eglTerminate(eglDisplay);
            } catch (Exception ignored) {}
            eglSurface = EGL14.EGL_NO_SURFACE;
            eglContext = EGL14.EGL_NO_CONTEXT;
            eglDisplay = EGL14.EGL_NO_DISPLAY;
        }
        if (imageReaderFallback != null) {
            try {
                imageReaderFallback.close();
            } catch (Exception ignored) {}
            imageReaderFallback = null;
        }
    }

    private void configurarBloqueoFotometrico(boolean bloquear) {
        if (camara == null) return;
        try {
            Camera2CameraControl cam2Control = Camera2CameraControl.from(camara.getCameraControl());
            CaptureRequestOptions opciones = new CaptureRequestOptions.Builder()
                    .setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, bloquear)
                    .setCaptureRequestOption(CaptureRequest.CONTROL_AWB_LOCK, bloquear)
                    .build();
            cam2Control.addCaptureRequestOptions(opciones);
        } catch (Exception e) {
            Log.w(TAG, "No se pudo aplicar bloqueo fotometrico: " + e.getMessage());
        }
    }

    private void aplicarConfiguracionIsp(ImageAnalysis.Builder builderAnalisis) {
        Camera2Interop.Extender<ImageAnalysis> ext = new Camera2Interop.Extender<>(builderAnalisis);

        CameraCharacteristics caracteristicasCamara = null;
        try {
            CameraManager cameraManager = (CameraManager) contexto.getSystemService(Context.CAMERA_SERVICE);
            if (cameraManager != null) {
                for (String id : cameraManager.getCameraIdList()) {
                    CameraCharacteristics cc = cameraManager.getCameraCharacteristics(id);
                    Integer facing = cc.get(CameraCharacteristics.LENS_FACING);
                    if (facing != null && facing == CameraCharacteristics.LENS_FACING_FRONT) {
                        caracteristicasCamara = cc;
                        break;
                    }
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "No se pudieron obtener CameraCharacteristics: " + e.getMessage());
        }

        if (caracteristicasCamara != null) {
            Range<Integer> rangoFps = resolverRangoFps(caracteristicasCamara);
            ext.setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, rangoFps);

            int modoNR = resolverModoNR(caracteristicasCamara);
            if (modoNR >= 0) {
                ext.setCaptureRequestOption(CaptureRequest.NOISE_REDUCTION_MODE, modoNR);
            }

            int modoEdge = resolverModoEdge(caracteristicasCamara);
            if (modoEdge >= 0) {
                ext.setCaptureRequestOption(CaptureRequest.EDGE_MODE, modoEdge);
            }
        } else {
            ext.setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, new Range<>(30, 30));
            ext.setCaptureRequestOption(CaptureRequest.NOISE_REDUCTION_MODE, CaptureRequest.NOISE_REDUCTION_MODE_OFF);
            ext.setCaptureRequestOption(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_OFF);
        }
    }

    private Range<Integer> resolverRangoFps(CameraCharacteristics caract) {
        Range<Integer>[] rangos = caract.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
        if (rangos == null || rangos.length == 0) {
            return new Range<>(30, 30);
        }
        for (Range<Integer> r : rangos) {
            if (r.getLower() == 30 && r.getUpper() == 30) {
                return r;
            }
        }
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
            return mejor;
        }
        mejor = rangos[0];
        int menorDistancia = Math.abs(rangos[0].getUpper() - 30);
        for (Range<Integer> r : rangos) {
            int dist = Math.abs(r.getUpper() - 30);
            if (dist < menorDistancia || (dist == menorDistancia && (r.getUpper() - r.getLower()) < (mejor.getUpper() - mejor.getLower()))) {
                menorDistancia = dist;
                mejor = r;
            }
        }
        return mejor;
    }

    private int resolverModoNR(CameraCharacteristics caract) {
        int[] modos = caract.get(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES);
        if (modos != null) {
            for (int m : modos) if (m == CaptureRequest.NOISE_REDUCTION_MODE_OFF) return CaptureRequest.NOISE_REDUCTION_MODE_OFF;
            for (int m : modos) if (m == CaptureRequest.NOISE_REDUCTION_MODE_MINIMAL) return CaptureRequest.NOISE_REDUCTION_MODE_MINIMAL;
            for (int m : modos) if (m == CaptureRequest.NOISE_REDUCTION_MODE_FAST) return CaptureRequest.NOISE_REDUCTION_MODE_FAST;
        }
        return -1;
    }

    private int resolverModoEdge(CameraCharacteristics caract) {
        int[] modos = caract.get(CameraCharacteristics.EDGE_AVAILABLE_EDGE_MODES);
        if (modos != null) {
            for (int m : modos) if (m == CaptureRequest.EDGE_MODE_OFF) return CaptureRequest.EDGE_MODE_OFF;
            for (int m : modos) if (m == CaptureRequest.EDGE_MODE_FAST) return CaptureRequest.EDGE_MODE_FAST;
        }
        return -1;
    }
}
