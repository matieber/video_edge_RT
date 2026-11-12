# Reporte de Rendimiento y Consumo Energético (WSE)

> Generado automáticamente por `calcular_energia.py` según la especificación técnica de Edge AI Video Processing.

## 1. Parámetros de Medición

| Parámetro | Valor | Descripción |
| --- | --- | --- |
| Capacidad Batería | 5000 mAh | Capacidad nominal según fabricante |
| Voltaje Nominal | 3.85 V | Tensión nominal operativa |
| Fórmula de Energía | $WSE = (\Delta\% \times \text{mAh} \times 0.01) \times V \times 3.6$ | Fórmula Sección 5.3 |

## 2. Resultados: Flutter / Dart (IA Diferida)

- **Archivo CSV:** `TestingEnergetico/muestras_ejemplo/ejemplo_flutter.csv`
- **Iteraciones:** 32
- **Batería Inicial / Final:** 100% $\rightarrow$ 88% (Caída: **12%**)
- **Energía Total Consumida ($WSE_{Joules}$):** **8316.00 J** (2.310 Wh)
- **Potencia Promedio:** 3.337 W (3337 mW)
- **Energía por Iteración:** 259.88 J/iter
- **Energía por Frame:** 144.38 mJ/frame
- **Tiempo Total:** 2492.38 s (41.54 min)

### Desglose Temporal y Throughput

| Etapa | Tiempo Promedio (s) | Tiempo Total (s) | % del Tiempo Total |
| --- | ---: | ---: | ---: |
| Grabación ($T_{grab}$) | 60.002 s | 1920.08 s | 77.0% |
| Procesamiento ($T_{proc}$) | 14.491 s | 463.72 s | 18.6% |
| Transferencia Red ($T_{transf}$) | 3.393 s | 108.58 s | 4.4% |
| **Iteración Completa ($T_{iter}$)** | **77.887 s** | **2492.38 s** | **100.0%** |

- **FPS Promedio:** 124.22 FPS (Total frames: 57600)

### Métricas por Video de Entrada

| Video | Iteraciones | $T_{proc}$ Prom (s) | $T_{transf}$ Prom (s) | FPS Prom |
| --- | ---: | ---: | ---: | ---: |
| V1 | 8 | 14.332 s | 3.410 s | 125.59 |
| V2 | 8 | 14.509 s | 3.300 s | 124.06 |
| V3 | 8 | 14.435 s | 3.393 s | 124.70 |
| V4 | 8 | 14.689 s | 3.470 s | 122.55 |

## 2. Resultados: Java-MediaPipe (En Vivo)

- **Archivo CSV:** `TestingEnergetico/muestras_ejemplo/ejemplo_java.csv`
- **Iteraciones:** 32
- **Batería Inicial / Final:** 100% $\rightarrow$ 91% (Caída: **9%**)
- **Energía Total Consumida ($WSE_{Joules}$):** **6237.00 J** (1.732 Wh)
- **Potencia Promedio:** 3.215 W (3215 mW)
- **Energía por Iteración:** 194.91 J/iter
- **Energía por Frame:** 108.28 mJ/frame
- **Tiempo Total:** 1939.84 s (32.33 min)

### Desglose Temporal y Throughput

| Etapa | Tiempo Promedio (s) | Tiempo Total (s) | % del Tiempo Total |
| --- | ---: | ---: | ---: |
| Grabación ($T_{grab}$) | 0.000 s | 0.00 s | 0.0% |
| Procesamiento ($T_{proc}$) | 60.427 s | 1933.67 s | 99.7% |
| Transferencia Red ($T_{transf}$) | 0.193 s | 6.17 s | 0.3% |
| **Iteración Completa ($T_{iter}$)** | **60.620 s** | **1939.84 s** | **100.0%** |

- **FPS Promedio:** 29.79 FPS (Total frames: 57600)

### Métricas por Video de Entrada

| Video | Iteraciones | $T_{proc}$ Prom (s) | $T_{transf}$ Prom (s) | FPS Prom |
| --- | ---: | ---: | ---: | ---: |
| V1 | 8 | 60.410 s | 0.185 s | 29.80 |
| V2 | 8 | 60.402 s | 0.193 s | 29.80 |
| V3 | 8 | 60.434 s | 0.189 s | 29.78 |
| V4 | 8 | 60.463 s | 0.205 s | 29.77 |

## 3. Comparativa: Flutter vs Java-MediaPipe

| Métrica | Flutter / Dart | Java-MediaPipe | Diferencia (Java vs Flut) |
| --- | ---: | ---: | ---: |
| Batería consumida | 12% | 9% | -3% |
| **Energía Total ($WSE_{Joules}$)** | **8316.00 J** | **6237.00 J** | **-2079.00 J (-25.0%)** |
| Energía Total (Wh) | 2.310 Wh | 1.732 Wh | -0.578 Wh |
| Potencia Promedio (W) | 3.337 W | 3.215 W | -0.122 W |
| Energía por Frame | 144.38 mJ | 108.28 mJ | -36.09 mJ |
| Tiempo Total | 2492.38 s | 1939.84 s | -552.53 s |
| $T_{proc}$ Promedio | 14.491 s | 60.427 s | +45.936 s |
| $T_{transf}$ Promedio | 3.393 s | 0.193 s | -3.200 s |
| FPS Promedio | 124.22 | 29.79 | -94.43 |

### Conclusiones

- **Consumo Energético:** Java-MediaPipe presenta un consumo de 6237.00 J frente a 8316.00 J de Flutter (-25.0%).
- **Transferencia de Red:** Java transmite `sesion_roi.bin` en ~0.193 s vs `video.mp4` en Flutter en ~3.393 s.
