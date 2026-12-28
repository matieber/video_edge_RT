# video_edge_RT

Desarrollo y optimización de arquitecturas de *Edge Computing* en Android para el preprocesamiento de video y extracción local de regiones de interés (ROIs) aplicadas a fotopletismografía por imagen (iPPG).

Cada rama del repositorio corresponde a una variante arquitectónica del informe (Capítulos 4, 5 y 6).

---

## Requisitos y ejecución general

- **Entorno:** Flutter SDK, Android SDK (dispositivo Android con depuración USB habilitada).
- **Ejecutar cualquier rama:**

```bash
git checkout <nombre-de-rama>
flutter pub get
flutter run
```

Para reducir ruido de consola en Android durante mediciones:

```bash
flutter run --profile | grep -v "updateAcquireFence"
```

> **Nota sobre `main`:** conserva el prototipo base inicial heredado de MOPE (con `ffmpeg_kit_flutter_min_gpl`, hoy discontinuado). Para ejecutar la línea base funcional utilizar la rama `Base-Flutter`.

---

## Ramas del proyecto

### Arquitecturas del informe (Cuadro 2)

| Rama | Estrategia / Motor ML | Cómo ejecutar y probar |
|---|---|---|
| `Base-Flutter` | Offline (`.mp4` → FFmpeg `.bmp`) con 8 *Dart Isolates* + Google ML Kit | Grabar video en la pestaña **Record** y aceptarlo en previsualización para ejecutar el preprocesamiento en Dart. |
| `Offline-Java-Est` | Offline con hilos nativos en Java (`ExecutorService`, asignación estática) + ML Kit | Grabar y aceptar en **Record**, o usar los botones de benchmark en **Configuration** (hilos configurables en `lib/test_runner.dart` / `lib/VideoPage.dart`). |
| `Offline-Java-Din` | Offline con banco dinámico en memoria compartida (`AtomicInteger`, lotes 5/10) + ML Kit | Igual que `Offline-Java-Est`. El tamaño de lote (`TAMANO_LOTE`) se ajusta en `MainActivity.java`. |
| `Online-MLKit-Perdida` | Online en RAM con CameraX (`STRATEGY_KEEP_ONLY_LATEST`, con descarte) + ML Kit | En la pestaña **Record**, pulsar el botón rojo para ejecutar la captura y procesamiento en vivo de 30 s. |
| `Online-MLKit-Bitmap` | Online sin pérdida (Productor-Consumidor, `LinkedBlockingQueue`, `Bitmap` ARGB_8888) + ML Kit | Pulsar el botón rojo en **Record** (captura en vivo de 60 s + vaciado). Hilos y lote (`TAMANO_LOTE`) se configuran en `NativeCameraView.java`. |
| `Online-MLKit-NV21` | Online sin pérdida operando directamente en arreglos crudos `byte[]` NV21 + ML Kit | Igual que `Online-MLKit-Bitmap`, con captura y vaciado desde **Record**. |
| `Online-MP-Rostro` | Online sin pérdida migrado a MediaPipe Face Landmarker (`RGBA_8888` + timestamp) | Igual que las anteriores: pulsar el botón rojo en **Record**. El modelo `face_landmarker.task` ya está empaquetado en los assets de Android. |
| `Online-MP-ROI` | Arquitectura final: MediaPipe + control fotométrico ISP (`Camera2Interop`) + extracción de 3 ROIs (frente y mejillas) + archivo binario `.bin` comprimido con GZIP Nivel 1 | Pulsar el botón rojo en **Record** (60 s). Al vaciar el buffer escribe `sesion_rois.bin` y registra métricas en `/storage/emulated/0/Download/dataset/`. |

### Ramas de evaluación energética (Sección 6.2)

| Rama | Descripción |
|---|---|
| `Base-Flutter-Testing` | Adaptación de `Base-Flutter` con `RecordingSimulator` (60 s), procesamiento en bucle (32 iteraciones) y envío HTTP del `.mp4` completo. |
| `Online-MP-ROI-Testing` | Adaptación de `Online-MP-ROI` con `SimuladorCamaraEnVivo` (60 s), inyección determinista a 30 FPS (`InyectorVideoMediaPipe`) y envío HTTP de `sesion_roi.bin`. |

---

## Requisitos adicionales para las ramas de testing energético

Además de compilar e instalar la app en el dispositivo Android, las ramas `Base-Flutter-Testing` y `Online-MP-ROI-Testing` requieren entorno externo para completar el ciclo de prueba:

1. **Servidor receptor Go en una PC (misma red WiFi):**
   ```bash
   cd server_go
   go run main.go
   ```
   Escucha en `0.0.0.0:8080` (`POST /upload`) y sobrescribe el archivo recibido en `server_go/uploads/`.
2. **Videos de entrada en el teléfono:** copiar los 4 videos de prueba (`V1.mp4`, `V2.mp4`, `V3.mp4`, `V4.mp4`) en `/storage/emulated/0/Download/dataset/vid_testing_energetico/` (aceptando permisos de almacenamiento y cámara en la app).
3. **Ejecución:** abrir la pestaña central (**Test Energia**), ingresar la IP local de la PC que corre el servidor Go, elegir la cantidad de iteraciones (32 para ensayo completo, o 1–4 para pruebas cortas) e iniciar la corrida. Al finalizar se genera el CSV de tiempos y batería en `/storage/emulated/0/Download/`.
