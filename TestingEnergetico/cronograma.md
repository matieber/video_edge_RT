# Cronograma de Tareas — Entorno de Pruebas Energéticas

Basado en [spec_entorno_pruebas.md](file:///home/tdicarlo/Documentos/Facultad/PPS/TestingEnergetico/spec_entorno_pruebas.md)

---

## Visión general

El proyecto tiene **3 entregables** que se pueden desarrollar en paralelo parcialmente:

```mermaid
flowchart LR
    A["🖥️ Servidor Go"] --> D["🔗 Integración"]
    B["📱 App Flutter"] --> D
    C["📱 App Java-MediaPipe"] --> D
    D --> E["📊 Post-procesamiento"]
    E --> F["🧪 Prueba completa en lab"]
```

---

## Tareas

### Fase 1 — Servidor Go (componente independiente)

| # | Tarea | Descripción | Entregable verificable |
|---|-------|-------------|----------------------|
| **1.1** | Scaffold del servidor Go | Crear el proyecto Go con `main.go`. Endpoint `POST /upload` que reciba un body binario, lo guarde en disco y devuelva `HTTP 200`. | Ejecutar `curl -X POST --data-binary @archivo.mp4 http://localhost:8080/upload` y ver el archivo guardado. |
| **1.2** | Sobrescritura inteligente por tipo | Discriminar por nombre/header si es `.mp4` o `.bin` y sobrescribir siempre el mismo archivo destino (`ultimo_video_recibido.mp4` o `ultimo_sesion_roi.bin`). Imprimir línea de auditoría en consola con timestamp, nombre y tamaño. | Enviar 2 archivos distintos y verificar que sólo queda 1 por tipo, con log en consola. |

> [!TIP]
> Esta fase se puede completar primero porque es la más simple y sirve como infraestructura para probar las apps móviles desde el inicio.

---

### Fase 2 — App Flutter/Dart (modo de prueba)

| # | Tarea | Descripción | Entregable verificable |
|---|-------|-------------|----------------------|
| **2.1** | Pantalla Pre-Test (Estado 1 y 2) | UI con campo de IP y botón "Comenzar Prueba". Al presionar: leer `batt_start`, crear CSV, activar `FLAG_KEEP_SCREEN_ON`, poner pantalla negra con brillo mínimo, mostrar "Iteración 1/32". | Abrir la app, presionar el botón, verificar pantalla negra con texto gris y CSV creado con headers. |
| **2.2** | Simulación de grabación (Etapa 1 — `T_grab`) | Implementar la lectura por chunks de 1s del video `Vi` y escritura a `temp_recording.mp4` durante exactamente 60s. Cronometrar `T_grab_s`. | Ejecutar 1 iteración y verificar que `T_grab_s ≈ 60.0` en el log. |
| **2.3** | Procesamiento IA diferido (Etapa 2 — `T_proc`) | Integrar el pipeline de inferencia del modelo IA existente sobre el archivo `Vi`. Cronometrar `T_proc_s`. | Ejecutar 1 iteración con procesamiento y verificar que produce resultado + tiempo registrado. |
| **2.4** | Transferencia HTTP (Etapa 3 — `T_transf`) | Enviar `Vi` completo por `HTTP POST` al servidor Go. Cronometrar `T_transf_s`. | Enviar al servidor, verificar recepción (`200 OK`) y tiempo registrado. |
| **2.5** | Bucle de 32 iteraciones + CSV + finalización | Encadenar las 3 etapas en un loop de 32 iteraciones con secuencia cíclica de videos. Escribir cada fila al CSV con append+flush. En iteración 32 registrar `batt_end` y `battLevelDrops`. Mostrar resumen final (Estado 4). | Ejecutar la prueba completa (o reducida a N=4 para dev) y verificar CSV con formato exacto de la spec. |

> [!IMPORTANT]
> Las tareas 2.2, 2.3 y 2.4 se pueden desarrollar/probar aisladamente (1 sola iteración) antes de armar el bucle completo en 2.5.

---

### Fase 3 — App Java-MediaPipe (modo de prueba)

| # | Tarea | Descripción | Entregable verificable |
|---|-------|-------------|----------------------|
| **3.1** | Pantalla Pre-Test (Estado 1 y 2) | Misma UI que Flutter: campo IP, botón, lectura de batería, CSV, pantalla negra. | Misma verificación que 2.1. |
| **3.2** | Inyección de frames + procesamiento en vivo (Etapa 2 — `T_proc`) | Decodificar `Vi` frame a frame, inyectar al pipeline MediaPipe a 30 FPS (1 frame cada 33.3ms) usando `ScheduledExecutorService`. Generar `sesion_roi.bin`. Cronometrar `T_proc_s`. Fijar `T_grab_s = 0.000`. | Ejecutar 1 iteración, verificar que se genera `sesion_roi.bin` y `T_proc_s ≈ 60s`. |
| **3.3** | Transferencia HTTP (Etapa 3 — `T_transf`) | Enviar `sesion_roi.bin` por `HTTP POST` al servidor Go. Cronometrar `T_transf_s`. | Enviar al servidor, verificar recepción y tiempo registrado. |
| **3.4** | Bucle de 32 iteraciones + CSV + finalización | Mismo esquema que 2.5: loop de 32, CSV con formato exacto, batería final, resumen. | Ejecutar prueba completa (o N=4) y verificar CSV. |

---

### Fase 4 — Post-procesamiento y validación

| # | Tarea | Descripción | Entregable verificable | Estado |
|---|-------|-------------|----------------------|--------|
| **4.1** | Script de cálculo de energía | Script (Python o similar) que lea un CSV de resultados, tome `battLevelDrops` de la fila 32, reciba `battMAh` y `battVoltage` como parámetros, y calcule $WSE_{Joules}$ con la fórmula de la spec. Soporta análisis individual, comparativa Flutter vs Java, exportación a Markdown/JSON y tests unitarios. | Ejecutar con datos de ejemplo y verificar resultado numérico correcto. (`calcular_energia.py` y `test_calcular_energia.py`). | ✅ **Completado y Verificado** |
| **4.2** | Prueba de integración en laboratorio | Seguir el checklist de la sección 6 de la spec: preparar videos, servidor, WiFi 5GHz, batería al 100%, ejecutar una corrida real con cada app. Documentado en `guia_laboratorio.md` y asistido por `traer_resultados.sh`. | Obtener 2 CSVs válidos (Flutter y Java) y calcular WSE para ambos. | ⏳ **Listo para toma de datos en dispositivo** |

---

## Orden sugerido de ejecución

```mermaid
flowchart TD
    T1_1["1.1 Scaffold servidor Go"] --> T1_2["1.2 Sobrescritura + log"]
    T1_2 --> T2_4["2.4 Transfer HTTP Flutter"]
    T1_2 --> T3_3["3.3 Transfer HTTP Java"]

    T2_1["2.1 UI Pre-Test Flutter"] --> T2_2["2.2 Sim. grabación"]
    T2_1 --> T2_3["2.3 Procesamiento IA"]
    T2_1 --> T2_4
    T2_2 --> T2_5["2.5 Bucle 32 + CSV Flutter"]
    T2_3 --> T2_5
    T2_4 --> T2_5

    T3_1["3.1 UI Pre-Test Java"] --> T3_2["3.2 Frames + MediaPipe"]
    T3_1 --> T3_3
    T3_2 --> T3_4["3.4 Bucle 32 + CSV Java"]
    T3_3 --> T3_4

    T2_5 --> T4_1["4.1 Script energía"]
    T3_4 --> T4_1
    T4_1 --> T4_2["4.2 Prueba en lab"]
```

> [!NOTE]
> **Total: 12 tareas**. Las fases 2 y 3 son paralelas entre sí. La fase 1 conviene hacerla primero porque es rápida (~1-2 horas) y desbloquea las pruebas de transferencia de ambas apps.

---

## Estimación tentativa

| Fase | Tareas | Esfuerzo estimado |
|------|--------|-------------------|
| Fase 1 — Servidor Go | 1.1, 1.2 | 1–2 horas |
| Fase 2 — Flutter | 2.1 a 2.5 | 2–4 días |
| Fase 3 — Java-MediaPipe | 3.1 a 3.4 | 2–3 días |
| Fase 4 — Post-proceso + lab | 4.1, 4.2 | 1 día |

> [!CAUTION]
> Las estimaciones asumen que los pipelines de IA (Flutter) y MediaPipe (Java) ya existen y sólo hay que integrarlos al modo de prueba. Si hay que desarrollarlos desde cero, las fases 2 y 3 serían significativamente más largas.
