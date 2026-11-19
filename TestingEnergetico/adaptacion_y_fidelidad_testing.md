# Diseño de Adaptación y Preservación de Fidelidad para el Entorno de Testing Energético

**Ramas analizadas:**
- `devsetup` $\rightarrow$ `flut_testing` (Enfoque **Flutter/Dart — Procesamiento Diferido**)
- `extraccion_roi` $\rightarrow$ `extraccion_roi_testing` (Enfoque **Java-MediaPipe — Procesamiento en Vivo**)

---

## 1. Motivación y Desafío Central: Reproducibilidad vs. Fidelidad

Para evaluar y comparar de manera científicamente válida el consumo energético ($WSE_{\text{Joules}}$) y el rendimiento temporal de ambas soluciones móviles, el protocolo definido en `TestingEnergetico/spec_entorno_pruebas.md` establece un escenario exigente:

- **32 iteraciones continuas e ininterrumpidas** ($8$ ciclos intercalados sobre $4$ videos estandarizados `V1.mp4`–`V4.mp4` de $60\text{ s}$ a $30\text{ FPS}$ con distinta iluminación y distancia).
- **Ejecución completamente autónoma y desatendida**, con el smartphone desconectado de cargador/USB, para medir la caída real de batería (`battLevelDrops = batt_start - batt_end`).
- **Aislamiento del entorno**: pantalla en negro absoluto (`#000000`), brillo fijado al mínimo (`0.01`, $1\%$), `WakelockPlus` (`FLAG_KEEP_SCREEN_ON`) y detención del sensor de luz ambiente.

Este escenario introduce una tensión técnica fundamental al adaptar las soluciones nominales (`devsetup` y `extraccion_roi`):

1. **Inviabilidad de la captura humana en vivo para 32 iteraciones:** Mantener una persona frente a la cámara frontal durante más de $2\text{ horas}$ (en Flutter) y $\sim 38\text{ minutos}$ (en Java) no solo es operativamente inviable, sino **irreproducible**: variaciones mínimas de encuadre, movimiento o iluminación alterarían la tasa de rostros detectados, el peso de las Regiones de Interés (ROIs) extraídas y la carga de CPU/red entre corridas.
2. **Riesgo de pérdida de fidelidad al automatizar:** Si para automatizar las pruebas con videos pregrabados (`V1`–`V4`) se simplifica en exceso alguna etapa o se omiten subsistemas reales de hardware/software (por ejemplo, el sensor de cámara y el codificador H.264 en Flutter, o la cadencia en tiempo real de $30\text{ FPS}$ y la compresión binaria en Java), las mediciones dejan de representar el comportamiento energético real de cada solución.

### Idea Rectora de la Adaptación

> **Desacoplar el origen determinista del contenido a analizar (dataset `V1.mp4`–`V4.mp4`) de la carga física y computacional del pipeline original**, conservando intacto el núcleo algorítmico de cada arquitectura e incorporando adaptadores específicos que reproduzcan fielmente su perfil de uso de hardware, CPU, memoria, almacenamiento y red.

En ambas ramas, además, la instrumentación de pruebas se integró de forma **no invasiva** reemplazando únicamente la pestaña secundaria `Light` de `lib/CameraPage.dart` por una pestaña dedicada de pruebas (`Test` / `Test Energía`), manteniendo operativa la estructura base de la aplicación y estandarizando la salida en un esquema común de $13$ columnas CSV y un servidor receptor único en Go (`server_go/main.go`).

---

## 2. Arquitectura Comparada de las Adaptaciones

```mermaid
flowchart LR
    subgraph FLUT["Adaptación 1: devsetup -> flut_testing (Diferido)"]
        direction TB
        F1["Etapa 1: T_grab<br/>Grabación REAL 60s con cámara frontal<br/>(Camera2 + H.264 + disco)<br/>y descarte post-cronómetro"]
        F2["Etapa 2: T_proc<br/>Video estandarizado V_i.mp4<br/>FFmpeg a BMP (-y en temp_frames/)<br/>+ 8 Dart Isolates (ML Kit FaceMesh)"]
        F3["Etapa 3: T_transf<br/>HTTP POST streaming de V_i.mp4<br/>(~88.65 MB) al servidor Go"]
        F1 --> F2 --> F3
    end

    subgraph JAVA["Adaptación 2: extraccion_roi -> extraccion_roi_testing (En Vivo)"]
        direction TB
        J1["Etapa 1: T_grab = 0.000 s<br/>(Captura y procesamiento simultáneos)"]
        J2["Etapa 2: T_proc<br/>InyectorVideoMediaPipe sobre V_i.mp4<br/>MediaExtractor + MediaCodec HW + YUV->ARGB<br/>Cadencia estricta 30 FPS (33.333 ms)<br/>-> BufferDeFrames -> PoolDeDetectores (4H/10L)<br/>-> Vaciado + EscritorArchivoBinarioRois (GZIP L1)"]
        J3["Etapa 3: T_transf<br/>HTTP POST streaming de sesion_roi.bin<br/>(~51.58 MB) al servidor Go"]
        J1 --> J2 --> J3
    end
```

---

## 3. Adaptación 1: De `devsetup` a `flut_testing` (Flutter/Dart)

### 3.1. Comportamiento de la Solución Original (`devsetup`)

En la rama `devsetup`, el flujo nominal es **secuencial y diferido**:
1. **Grabación (`lib/CameraPage.dart`):** Abre la cámara frontal con `CameraController(frontCamera, ResolutionPreset.high, enableAudio: false, imageFormatGroup: ImageFormatGroup.nv21)` y graba un archivo `.mp4` durante $60\text{ s}$ (`RECORDING_MAX_SECS = 60`).
2. **Procesamiento diferido (`lib/VideoPage.dart` + `lib/video_checker.dart`):** Una vez finalizada la grabación, extrae todos los cuadros del `.mp4` a disco en formato `.bmp` mediante `FFmpegKit` (`-i <video> -f image2 <dir>img-%04d.bmp`) y los distribuye en **8 Dart Isolates concurrentes** (`parts = 8`), donde cada Isolate ejecuta `FaceMeshDetector(option: FaceMeshDetectorOptions.faceMesh)` de Google ML Kit.
3. **Transferencia (`lib/VideoPage.dart`):** Sube el archivo de video `.mp4` completo al servidor vía `HTTP POST`.

### 3.2. Cambios Realizados para Mantener la Fidelidad en `flut_testing`

#### A. Etapa 1 (`T_grab`): De simulación en disco a grabación real con descarte (`lib/recording_simulator.dart`)

Este fue el cambio más importante para preservar la fidelidad energética de la rama Flutter:

- **Enfoque inicial (descartado):** En la especificación inicial y en el primer prototipo funcional (`c709566`), `RecordingSimulator` no abría la cámara; en su lugar, leía bloques de tamaño $\lfloor \text{fileSize} / 60 \rfloor$ desde `V_i.mp4` y los escribía cada $1\text{ s}$ en un archivo temporal `temp_recording.mp4`. Aunque replicaba el volumen de escritura en almacenamiento secundario, **omitía el consumo eléctrico real del sensor CMOS frontal, el ISP y el codificador de video por hardware (H.264)**, subestimando artificialmente el costo energético de Flutter.
- **Solución implementada por fidelidad (`cda240a` $\rightarrow$ `2c5c449` $\rightarrow$ `f2081af`):** Se implementó una estrategia de **"Grabar en vivo – Medir – Liberar y Descartar"**:
  - Al cambiar a la pestaña `Test` en `lib/CameraPage.dart`, se detiene el sensor de luz (`stopListening()`) y se libera el `_cameraController` de la vista previa (`_cameraController.dispose()`). Así se evita cualquier conflicto con Camera2 y se impide que la cámara permanezca encendida en segundo plano.
  - En cada iteración $k$, `RecordingSimulator.simulate()` instancia una sesión limpia de `CameraController` con los **mismos parámetros exactos de `devsetup`** (`frontCamera`, `ResolutionPreset.high`, `enableAudio: false`, `ImageFormatGroup.nv21`), inicializa el hardware, inicia el `Stopwatch`, ejecuta `prepareForVideoRecording()` $\rightarrow$ `startVideoRecording()`, espera $60\text{ s}$, ejecuta `stopVideoRecording()` y detiene el cronómetro (`T_grab_s`).
  - **En el bloque `finally` (fuera del cronómetro)** se llama inmediatamente a `cameraController.dispose()` y se elimina el archivo temporal grabado.
  - **¿Qué logra este diseño?**
    1. **Fidelidad de hardware:** Durante los $60\text{ s}$ de `T_grab`, el dispositivo incurre en el consumo real de cámara + ISP + codificación H.264 + escritura a disco.
    2. **Aislamiento entre etapas:** Al liberar el `CameraController` al terminar `T_grab`, el sensor queda apagado durante `T_proc` ($\sim 167\text{ s}$) y `T_transf`, igual que ocurre en `devsetup` cuando el usuario pasa de `CameraPage` a `VideoPage`.
    3. **Reproducibilidad exacta de inferencia:** Aunque el video capturado por la lente se descarta (el teléfono permanece inmóvil en el laboratorio), la Etapa 2 procesa el archivo estandarizado `V_i.mp4`, garantizando que se analicen los mismos cuadros y rostros que en la rama Java.
    4. **Resiliencia en corridas prolongadas:** Se incorporó un bucle de reintentos (`maxAttempts = 3` con pausa de $2\text{ s}$) ante eventuales errores transitorios del HAL Android Camera2 tras decenas de aperturas/cierres consecutivos.

#### B. Etapa 2 (`T_proc`): Mismo motor FFmpeg + 8 Isolates sin overhead de borrado inter-iteración (`lib/video_checker.dart`)

- Se añadió `FrameChecker.processVideoForEnergyTest(String videoFilePath)` replicando **exactamente** el pipeline de `devsetup`: extracción completa a `.bmp` con `FFmpegKit` e inferencia `FaceMeshDetectorOptions.faceMesh` repartida en **8 Dart Isolates** en paralelo.
- El tiempo reportado `T_proc_s` suma estrictamente `tiempoExtraccionMs + tiempoMlMs`, devolviendo una estructura `ProcessingResult(tProcSeconds, totalFrames, fps)`.
- **Gestión fiel de `temp_frames/`:** Se adaptó `extractFrames()` para escribir en un subdirectorio dedicado `Download/temp_frames/` utilizando el flag `-y` de FFmpeg (`-y -i <video> -f image2 <dir>img-%04d.bmp`). En lugar de eliminar $\sim 1820$ archivos `.bmp` al finalizar cada iteración (lo que introduciría carga de borrado de filesystem ajena a una ejecución real de `devsetup`), FFmpeg sobrescribe continuamente los archivos existentes. La limpieza total (`cleanTempFrames()`) se realiza antes de medir `batt_start` y al concluir las $32$ iteraciones **después de haber registrado `batt_end`**, sin contaminar la medición energética.

#### C. Etapa 3 (`T_transf`): Transferencia robusta del `.mp4` completo (`lib/video_transfer_service.dart` y `server_go/main.go`)

- Transfiere el archivo `V_i.mp4` completo ($\sim 88.65\text{ MB}$ promedio) hacia `http://<IP>:8080/upload`, reflejando el costo de red del enfoque diferido (envío del video íntegro).
- Para soportar corridas de más de $2\text{ horas}$ sin cuelgues por micro-cortes Wi-Fi ni saturación de RAM (`f2081af`), se sustituyó `http.StreamedRequest` por `dart:io` `HttpClient` con:
  - `request.addStream(fileStream)` para aplicar *backpressure* TCP real.
  - Cierre estricto de sockets (`persistentConnection = false`, `Connection: close`, `httpClient.close(force: true)`), evitando reutilizar conexiones *keep-alive* muertas.
  - Timeout por inactividad de lectura ($30\text{ s}$), tope global ($6\text{ min}$) y reintentos con *backoff* (`3, 5, 8, 12, 15 s`) reiniciando el cronómetro `T_transf` en cada intento.
- En el servidor Go (`server_go/main.go`), se incorporó exclusión mutua (`sync.Mutex` `uploadMu`) y cabecera `Connection: close` para evitar que un reintento pise el archivo `uploads/ultimo_video_recibido.mp4` mientras se cierra una conexión previa.

#### D. Orquestación y salvaguardas (`lib/energy_test_page.dart`)

- Implementa los $4$ estados de la especificación (`EnergyTestPage` + `EnergyTestExecutionPage`): lectura de `batt_start` y `batt_end` (`battery_plus`), `WakelockPlus.enable()`, brillo `0.01` (`screen_brightness`), pantalla `#000000` con contador `#222222`, secuencia rotativa `((k - 1) % 4) + 1` y persistencia incremental (`append + flush`) en `resultados_flutter.csv`.
- Incluye una **salvaguarda en el bloque `catch`** para registrar `batt_end` y `battLevelDrops` en la última fila completada del CSV en caso de error fatal, evitando perder la telemetría energética acumulada.

---

## 4. Adaptación 2: De `extraccion_roi` a `extraccion_roi_testing` (Java-MediaPipe)

### 4.1. Comportamiento de la Solución Original (`extraccion_roi`)

En la rama `extraccion_roi`, el flujo nominal es **en vivo (tiempo real)** y sigue una arquitectura **Productor – Buffer – Consumidor – Escritor Binario**:
1. **Productor (`NativeCameraView.java`):** Usa `CameraX` (`ImageAnalysis` en `OUTPUT_IMAGE_FORMAT_RGBA_8888`, `STRATEGY_KEEP_ONLY_LATEST`, FPS `[30, 30]`, `AE_LOCK`/`AWB_LOCK` y filtros ISP `NOISE_REDUCTION_MODE_OFF`/`EDGE_MODE_OFF`) para capturar frames a $30\text{ FPS}$, convertirlos a `Bitmap ARGB_8888` y encolarlos como `FrameNativo` en `BufferDeFrames`.
2. **Consumidor concurrente (`PoolDeDetectores.java`):** $4$ hilos trabajadores (`cantidadHilos = 4`) extraen lotes de hasta $10$ frames (`TAMANO_LOTE = 10`) de `BufferDeFrames`. Cada hilo ejecuta MediaPipe `FaceLandmarker` (`RunningMode.IMAGE`, `modelos/face_landmarker.task`, `numFaces = 1`), calcula las $3$ ROIs faciales (Frente, Mejilla Izquierda y Mejilla Derecha) con un margen interno de $12\%$ (`PORCENTAJE_MARGEN_INTERNO = 0.12f`), valida estrictamente que todas caigan dentro del encuadre, extrae sus píxeles RGB crudos (descartando canal Alpha) y los acumula en `framesExtraidosEnRam`.
3. **Vaciado y persistencia comprimida (`EscritorArchivoBinarioRois.java`):** Al finalizar los $60\text{ s}$, espera el vaciado completo de `BufferDeFrames`, detiene el pool, ordena cronológicamente los frames por `timestampMs` y escribe `sesion_roi.bin` en una sola pasada secuencial comprimida sin pérdida mediante **GZIP Nivel 1 (`Deflater.BEST_SPEED`)** con doble buffer de $64\text{ KB}$.

### 4.2. Cambios Realizados para Mantener la Fidelidad en `extraccion_roi_testing`

#### A. Reemplazo quirúrgico solo del productor mediante `InyectorVideoMediaPipe.java`

Gracias al desacoplamiento nativo de `extraccion_roi`, **no fue necesario reescribir ni alterar el núcleo de procesamiento ni el formato de salida**:
- `InyectorVideoMediaPipe` reutiliza **exactamente las mismas clases de producción**: `BufferDeFrames`, `PoolDeDetectores` (configurado con `4 hilos` y `lotes de 10`) y `EscritorArchivoBinarioRois.guardarSesionEnDisco(...)`.
- Su única responsabilidad es reemplazar el flujo de entrada de `NativeCameraView` (cámara física) por la inyección cronometrada de los cuadros del archivo estandarizado `V_i.mp4`.

#### B. Decodificación por hardware y conversión YUV$\rightarrow$ARGB sin pérdidas (`MediaExtractor` + `MediaCodec` + `ConversorYuvFast`)

Para alimentar `BufferDeFrames` con `Bitmap ARGB_8888` sin introducir degradación visual ni cuellos de botella artificiales de memoria o CPU:
- Un hilo dedicado (`MediaCodecHardwareThread`) demultiplexa y decodifica `V_i.mp4` utilizando el decodificador de video por hardware de Android (`MediaExtractor` + `MediaCodec`).
- La clase interna `ConversorYuvFast` convierte los planos `YUV_420_888` a `ARGB_8888` utilizando **aritmética entera de punto fijo ITU-R BT.601** (factor $1024$) y **reutilizando buffers primitivos** (`yArray`, `uArray`, `vArray`, `argbBuffer`). Esto evita compresión intermedia con pérdidas (como JPEG), minimiza llamadas JNI por píxel y reduce la presión sobre el Garbage Collector.
- Se emplea una cola acotada `preCola = new ArrayBlockingQueue<>(5)` (máximo $5$ frames $\approx 18\text{ MB}$ en RAM) que regula mediante *backpressure* la velocidad del decodificador de hardware, junto con un *pre-buffering* inicial de $3$ frames para garantizar una entrega fluida desde el instante $t = 0$.

#### C. Emulación estricta de captura en vivo a 30 FPS sin deriva (`InyectorCadencia30FPS`)

Un aspecto crítico de fidelidad es que `extraccion_roi` es un sistema de **procesamiento en tiempo real**, no un procesador en ráfaga:
- Si se inyectaran los $\sim 1820$ cuadros a velocidad máxima de decodificación, cambiaría completamente la dinámica de concurrencia, ocupación de `BufferDeFrames`, planificación de CPU y perfil térmico/energético.
- Por ello, el hilo `InyectorCadencia30FPS` regula la inserción en `BufferDeFrames` usando un reloj monotónico de alta resolución (`System.nanoTime()`) con periodo exacto de `33_333_333 ns` ($30\text{ FPS}$). El instante objetivo del cuadro $n$ se calcula de forma absoluta respecto del inicio (`inicioInyeccionNs + frameIndex * periodoFrameNs`), eliminando la deriva acumulada.
- Al concluir la inyección, el flujo replica fielmente el cierre de `NativeCameraView.vaciarBufferYResponder()`:
  1. Espera a que el pool termine de procesar todos los frames inyectados (`pool.framesProcesados.get() < totalInyectados`, con timeout de seguridad de $10\text{ s}$ y margen de $100\text{ ms}$).
  2. Detiene el pool (`pool.detener()`).
  3. Ordena cronológicamente los frames y genera `sesion_roi.bin` en disco usando `EscritorArchivoBinarioRois` (**GZIP Nivel 1 `BEST_SPEED`**, sincronizado en ambas ramas mediante commits `4e65561` y `aca77b3`), liberando luego la RAM (`pool.limpiarFramesExtraidos()`).
- Todo este ciclo completo (inyección de $60\text{ s}$ + vaciado de cola + compresión y escritura a disco) se contabiliza dentro de `T_proc_s`, mientras que `T_grab_s` se fija en `0.000` en el CSV por tratarse de captura y procesamiento simultáneos.

#### D. Limpieza de logging en el camino crítico (`PoolDeDetectores.java`)

El único cambio efectuado sobre `PoolDeDetectores.java` respecto a `extraccion_roi` fue **remover 3 llamadas `Log.d(...)` ejecutadas por lote/frame** dentro de `procesarCiclo()`. A lo largo de $32\text{ iteraciones} \times \sim 1820\text{ frames} = 58\,200\text{ frames}$, mantener logging por frame saturaría `logcat` e introduciría sobrecarga artificial de CPU e I/O inexistente en producción. Toda la lógica de detección de landmarks, cálculo geométrico, validación sin *clamping* y extracción de píxeles RGB permaneció **100% idéntica**.

#### E. Puente nativo, orquestación y transferencia (`MainActivity.java`, `pagina_prueba_energia_java.dart`, `servicio_transferencia.dart`)

- **`MainActivity.java`:** Incorpora el método `procesarVideoEnergia` sobre el `MethodChannel('benchmark_channel')`, lanzando `InyectorVideoMediaPipe.ejecutar()` en un hilo de fondo para no bloquear el hilo principal de Android y devolviendo las métricas (`tProcS`, `framesProc`, `fps`, `caras`, `framesBin`, `tamanoBinBytes`).
- **`lib/pagina_prueba_energia_java.dart`:** Replica exactamente el mismo entorno controlado de $4$ estados que `EnergyTestPage` (brillo $1\%$, pantalla `#000000`, `WakelockPlus`, lectura de batería y escritura `append + flush` en `resultados_java.csv`).
- **`lib/servicio_transferencia.dart`:** Transfiere el archivo `sesion_roi.bin` generado en cada iteración mediante streaming `HTTP POST` (`X-Filename: sesion_roi.bin`, `Content-Type: application/octet-stream`) al servidor Go (`uploads/ultimo_sesion_roi.bin`).
- **Configuración de proyecto:** En `lib/CameraPage.dart` se pausa el sensor de luz al ingresar a `Test Energía`; en `AndroidManifest.xml` se añadieron `INTERNET` y `android:usesCleartextTraffic="true"`; y en `pubspec.yaml` se agregaron las mismas dependencias de control de entorno (`battery_plus`, `screen_brightness`, `wakelock_plus`).

---

## 5. Matriz Resumen de Cambios y Fidelidad

| Dimensión | `devsetup` $\rightarrow$ `flut_testing` | `extraccion_roi` $\rightarrow$ `extraccion_roi_testing` |
| --- | --- | --- |
| **Entrada de datos** | Dataset rotativo `V1`–`V4` ($32$ iter.) para inferencia y red; cámara real para carga de grabación. | Dataset rotativo `V1`–`V4` ($32$ iter.) decodificado por hardware e inyectado a $30\text{ FPS}$ exactos. |
| **Etapa `T_grab`** | Grabación real de $60\text{ s}$ con `CameraController` (`frontCamera`, `ResolutionPreset.high`, `nv21`), cronometrada y luego liberada/descartada fuera del cronómetro. | `0.000 s` (captura y procesamiento ocurren simultáneamente dentro de `T_proc`). |
| **Motor de inferencia** | **Idéntico:** `FFmpegKit` (a `.bmp` con `-y` en `temp_frames/`) + **8 Dart Isolates** con `ML Kit FaceMesh`. | **Idéntico:** `BufferDeFrames` + `PoolDeDetectores` (**4 hilos**, **lotes de 10**, MediaPipe `FaceLandmarker` `IMAGE` + 3 ROIs con inset $12\%$). |
| **Persistencia / Salida** | Video `.mp4` íntegro (frames temporales sobrescritos y limpiados solo tras medir `batt_end`). | **Idéntico:** `EscritorArchivoBinarioRois` con ordenamiento cronológico y compresión sin pérdida **GZIP Nivel 1 (`BEST_SPEED`)**. |
| **Transferencia `T_transf`** | `HTTP POST` streaming (`HttpClient` con backpressure TCP, `Connection: close` y reintentos) del `.mp4` completo ($\sim 88.65\text{ MB}$). | `HTTP POST` streaming del `sesion_roi.bin` generado en cada iteración ($\sim 51.58\text{ MB}$ promedio). |
| **Aislamiento energético** | Pantalla `#000000`, brillo `0.01`, `WakelockPlus`, sensor de luz detenido y cámara de preview liberada. | Pantalla `#000000`, brillo `0.01`, `WakelockPlus` y sensor de luz detenido. |
| **Modificación al núcleo** | Aditiva (`processVideoForEnergyTest` + `targetDirectory`/`-y` en `FrameChecker`). | Cero cambios funcionales (solo eliminación de 3 `Log.d` en el *hot path* de `PoolDeDetectores`). |

---

## 6. Análisis Crítico de Compromisos (*Trade-offs*) y Validez Experimental

Con el fin de mantener rigor metodológico, es importante explicitar qué compromisos se asumieron y por qué no invalidan la comparativa:

1. **Neutralización simétrica de la pantalla:** En uso real, ambas aplicaciones muestran una vista previa de cámara con la pantalla encendida. Fijar el display en negro absoluto (`#000000`) al $1\%$ de brillo en ambas ramas elimina el ruido del panel OLED/LCD y permite aislar el consumo energético del pipeline de captura, cómputo, almacenamiento y red.
2. **Simulación de adquisición en Java vs. grabación real en Flutter:**
   - En **Flutter**, como `T_grab` y `T_proc` son fases **secuenciales e independientes**, es posible ejecutar una grabación física real de $60\text{ s}$ con `Camera2` y luego procesar `V_i.mp4` sin que ambos procesos compitan entre sí.
   - En **Java-MediaPipe**, captura y procesamiento son **concurrentes en tiempo real**. Reemplazar `CameraX` por `MediaExtractor` + `MediaCodec` (decodificador de hardware) + `ConversorYuvFast` permite inyectar los mismos $58\,200$ cuadros exactos a $30\text{ FPS}$ sin duplicar trabajo de captura. Como compromiso, el consumo eléctrico de decodificación por hardware + conversión YUV$\rightarrow$ARGB sustituye al consumo del sensor óptico CMOS + ISP de la cámara frontal; esta diferencia es inherente a cualquier benchmark reproducible con video pregrabado en pipelines *live*.
3. **Verificación empírica en las corridas de laboratorio (`TestingEnergetico/reporte.md`):**
   Los resultados obtenidos sobre Samsung Galaxy A22 ($5000\text{ mAh}$, $3.86\text{ V}$) confirman que las adaptaciones conservaron el comportamiento esperado de ambas arquitecturas:
   - **Idéntica carga de cuadros:** Ambas ramas procesaron exactamente **$58\,200$ frames** en $32$ iteraciones (`V1`: $1819$, `V2`: $1820$, `V3`: $1818$, `V4`: $1818$ $\times 8$ ciclos), demostrando paridad estricta de entrada.
   - **Tiempos coherentes con el comportamiento real:**
     - `flut_testing`: $T_{\text{grab}} = 60.804\text{ s}$ promedio (captura real de $60\text{ s}$ + inicialización/cierre de grabación), $T_{\text{proc}} = 166.687\text{ s}$ ($10.94\text{ FPS}$), $T_{\text{transf}} = 7.559\text{ s}$ ($88.65\text{ MB}$ a $11.73\text{ MB/s}$), consumo total de **$13\,896.00\text{ J}$** ($20\%$ de batería en $125.36\text{ min}$).
     - `extraccion_roi_testing`: $T_{\text{grab}} = 0.000\text{ s}$, $T_{\text{proc}} = 65.102\text{ s}$ promedio ($60\text{ s}$ de flujo a $30\text{ FPS}$ + $\sim 5.1\text{ s}$ de vaciado, compresión GZIP Nivel 1 y escritura a disco; $27.94\text{ FPS}$ efectivos), $T_{\text{transf}} = 6.381\text{ s}$ ($51.58\text{ MB}$ a $8.08\text{ MB/s}$), consumo total de **$7\,642.80\text{ J}$** ($11\%$ de batería en $38.12\text{ min}$, un ahorro energético de **$-45.0\%$**).
