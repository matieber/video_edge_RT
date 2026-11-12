# Guía de Ejecución de Pruebas en Laboratorio y Post-Procesamiento (Fase 4)

Esta guía detalla el procedimiento paso a paso para completar la **Fase 4** del entorno de pruebas energéticas, basada en la [especificación técnica](spec_entorno_pruebas.md) y el [cronograma](cronograma.md).

---

## 1. Resumen de Entregables de la Fase 4

| Tarea | Descripción | Estado |
|---|---|---|
| **4.1** | Script de cálculo de energía ($WSE_{Joules}$) con soporte individual y comparativo | ✅ **Completado** (`calcular_energia.py`) |
| **4.2** | Corrida experimental en laboratorio con ambas apps (Flutter y Java) | ⏳ **Listo para ejecutar en dispositivo** |

---

## 2. Preparación de la Infraestructura en PC

### 2.1. Obtener la IP de la PC en la Red WiFi 5 GHz
Ambos dispositivos (PC y smartphone) deben estar conectados a la **misma red WiFi de 5 GHz** para garantizar latencias mínimas y reproducibles.

```bash
# En Linux:
ip -brief address show
# Localiza la interfaz WiFi (ej: wlan0 o wlp3s0) y anota la IP (ej: 192.168.1.50)
```

### 2.2. Iniciar el Servidor Go
```bash
cd server_go
./server
# O compilarlo si hubo cambios:
# go build -o server && ./server
```

El servidor escucha en `0.0.0.0:8080` y sobreescribe de forma inteligente:
- `uploads/ultimo_video_recibido.mp4` (para peticiones de Flutter)
- `uploads/ultimo_sesion_roi.bin` (para peticiones de Java-MediaPipe)

---

## 3. Protocolo de Toma de Muestras en Smartphone (Checklist)

Para asegurar la validez científica y el aislamiento térmico/energético, sigue rigurosamente este orden:

```mermaid
flowchart TD
    P1["1. Verificar 4 videos en el celular\n(V1.mp4, V2.mp4, V3.mp4, V4.mp4)"] --> P2["2. Conectar a WiFi 5 GHz\ny cerrar apps en segundo plano"]
    P2 --> P3["3. Cargar batería al 100%"]
    P3 --> P4["4. Abrir app y configurar IP"]
    P4 --> P5["5. Desconectar cargador/USB"]
    P5 --> P6["6. Presionar 'Comenzar Prueba'"]
    P6 --> P7["7. Dejar celular en reposo (pantalla negra 1%)"]
    P7 --> P8["8. Esperar fin automático (32/32)\ny extraer CSV generado"]
```

### 📋 Checklist Detallado:
1. **Precarga de Videos:** Comprobar que en la carpeta accesible del teléfono (o Downloads) estén los videos `V1.mp4`, `V2.mp4`, `V3.mp4`, `V4.mp4` (60s cada uno a 30 FPS).
2. **Aislamiento del Dispositivo:**
   - Cerrar todas las apps en segundo plano (*Kill recent apps*).
   - Desactivar Bluetooth, GPS/Ubicación y sincronización en segundo plano si no son necesarios.
   - Conectar a la red WiFi de 5 GHz del laboratorio.
3. **Carga al 100%:** Cargar el smartphone al 100% para que la curva de descarga de batería sea comparable en ambas corridas.
4. **Inicio:**
   - Abrir la aplicación bajo prueba (primero Flutter o Java).
   - Verificar la IP del servidor Go (puerto 8080).
   - **Desconectar físicamente el cargador y el cable USB**.
   - Presionar **"Comenzar Prueba"**.
5. **Ejecución autónoma:**
   - La pantalla se pondrá negra con brillo mínimo (1%) y mostrará `Iteración 1/32`.
   - **No tocar ni interactuar** con el dispositivo durante la prueba.
   - Duración estimada:
     - Flutter: ~40–42 minutos ($32 \times \approx 78\text{ s}$).
     - Java-MediaPipe: ~32–33 minutos ($32 \times \approx 60.6\text{ s}$).
6. **Fin de la prueba:**
   - Al terminar la iteración 32, el teléfono restaurará el brillo y mostrará el resumen (`batt_start`, `batt_end`, `battLevelDrops`).
   - El CSV quedará guardado como `resultados_flutter.csv` o `resultados_java.csv` en `Downloads/`.
7. **Extracción inmediata:**
   - Conectar cable USB o transferir el CSV antes de reiniciar la prueba o descargar la batería.

---

## 4. Uso del Script de Post-Procesamiento (`calcular_energia.py`)

El script implementa la fórmula de la Sección 5.3:

$$WSE_{Joules} = (\text{battLevelDrops} \times \text{battMAh} \times 0.01) \times \text{battVoltage} \times 3.6$$

### 4.1. Análisis de un archivo individual
```bash
python3 TestingEnergetico/calcular_energia.py resultados_flutter.csv --mah 5000 --voltage 3.85
```

### 4.2. Análisis comparativo Flutter vs Java
```bash
python3 TestingEnergetico/calcular_energia.py resultados_flutter.csv resultados_java.csv --mah 5000 --voltage 3.85
```

### 4.3. Uso con presets de teléfonos
Si conoces el modelo del dispositivo, puedes usar `--device`:
- `--device a22` o `--device sm-a225m` (Samsung Galaxy A22 SM-A225M/N: 5000 mAh, 3.86 V, batería EB-BA315ABY)
- `--device edge30neo` (Motorola Edge 30 Neo: 4020 mAh, 3.87 V, batería MD40)
- `--device generic` (Genérico: 5000 mAh, 3.85 V)
- `--device pixel7` (Google Pixel 7: 4355 mAh, 3.85 V)
- `--device pixel6` (Google Pixel 6: 4614 mAh, 3.85 V)
- `--device s21` (Samsung Galaxy S21: 4000 mAh, 3.88 V)
- `--device s22` (Samsung Galaxy S22: 3700 mAh, 3.88 V)
- `--device s23` (Samsung Galaxy S23: 3900 mAh, 3.88 V)
- `--device a52` (Samsung Galaxy A52: 4500 mAh, 3.85 V)
- `--device moto_g` (Motorola Moto G: 5000 mAh, 3.80 V)
- `--device xiaomi_note` (Xiaomi Redmi Note: 5000 mAh, 3.87 V)

Ejemplo:
```bash
python3 TestingEnergetico/calcular_energia.py resultados_flutter.csv resultados_java.csv --device generic
```

### 4.4. Generación automática de reportes (Markdown y JSON)
```bash
python3 TestingEnergetico/calcular_energia.py resultados_flutter.csv resultados_java.csv \
  --markdown reporte_final_laboratorio.md \
  --json metricas_finales.json
```

---

## 5. Descarga de archivos con `traer_resultados.sh`

Si tienes el teléfono conectado por USB con ADB habilitado, puedes extraer los CSVs directamente a tu carpeta local:
```bash
./TestingEnergetico/traer_resultados.sh
```
El script únicamente descargará los archivos `resultados_flutter.csv` y/o `resultados_java.csv` que encuentre en el dispositivo (sin ejecutar cálculos posteriores).

Luego, cuando desees calcular las métricas:
```bash
python3 TestingEnergetico/calcular_energia.py resultados_flutter.csv resultados_java.csv --device sm-a225m
```
