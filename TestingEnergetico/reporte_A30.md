# Reporte de Rendimiento y Consumo Energético (WSE)

> Generado automáticamente por `calcular_energia.py` según la especificación técnica de Edge AI Video Processing.

## 1. Parámetros de Medición

| Parámetro | Valor | Descripción |
| --- | --- | --- |
| Capacidad Batería | 4000 mAh | Capacidad nominal según fabricante |
| Voltaje Nominal | 3.85 V | Tensión nominal operativa |
| Fórmula de Energía | $WSE = (\Delta\% \times \text{mAh} \times 0.01) \times V \times 3.6$ | Fórmula Sección 5.3 |

## 2. Resultados: Flutter / Dart (IA Diferida)

- **Archivo CSV:** `resultados_flutter_A30.csv`
- **Iteraciones:** 32
- **Batería Inicial / Final:** 100% $\rightarrow$ 71% (Caída: **29%**)
- **Energía Total Consumida ($WSE_{Joules}$):** **16077.60 J** (4.466 Wh)
- **Potencia Promedio:** 1.741 W (1741 mW)
- **Energía por Iteración:** 502.43 J/iter
- **Energía por Frame:** 276.25 mJ/frame
- **Tiempo Total:** 9233.86 s (153.90 min)

### Desglose Temporal y Throughput

| Etapa | Tiempo Promedio (s) | Tiempo Total (s) | % del Tiempo Total |
| --- | ---: | ---: | ---: |
| Grabación ($T_{grab}$) | 61.175 s | 1957.59 s | 21.2% |
| Procesamiento ($T_{proc}$) | 221.783 s | 7097.04 s | 76.9% |
| Transferencia Red ($T_{transf}$) | 5.601 s | 179.23 s | 1.9% |
| **Iteración Completa ($T_{iter}$)** | **288.558 s** | **9233.86 s** | **100.0%** |

- **FPS Promedio:** 8.22 FPS (Total frames: 58200)
- **Tamaño Promedio Transferido:** 88.65 MB (Total: 2836.88 MB)
- **Velocidad de Transferencia Media:** 15.83 MB/s (126.62 Mbps)

### Métricas por Video de Entrada

| Video | Iteraciones | $T_{proc}$ Prom (s) | $T_{transf}$ Prom (s) | Tamaño Prom (MB) | Vel Red (MB/s) | FPS Prom |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| V1 | 8 | 221.859 s | 3.878 s | 88.70 MB | 22.88 MB/s | 8.22 |
| V2 | 8 | 219.504 s | 3.829 s | 88.72 MB | 23.17 MB/s | 8.30 |
| V3 | 8 | 221.626 s | 3.836 s | 88.58 MB | 23.09 MB/s | 8.21 |
| V4 | 8 | 224.142 s | 10.861 s | 88.61 MB | 19.98 MB/s | 8.13 |

## 2. Resultados: Java-MediaPipe (En Vivo)

- **Archivo CSV:** `resultados_java_A30.csv`
- **Iteraciones:** 32
- **Batería Inicial / Final:** 100% $\rightarrow$ 89% (Caída: **11%**)
- **Energía Total Consumida ($WSE_{Joules}$):** **6098.40 J** (1.694 Wh)
- **Potencia Promedio:** 2.146 W (2146 mW)
- **Energía por Iteración:** 190.57 J/iter
- **Energía por Frame:** 104.78 mJ/frame
- **Tiempo Total:** 2842.02 s (47.37 min)

### Desglose Temporal y Throughput

| Etapa | Tiempo Promedio (s) | Tiempo Total (s) | % del Tiempo Total |
| --- | ---: | ---: | ---: |
| Grabación ($T_{grab}$) | 0.000 s | 0.00 s | 0.0% |
| Procesamiento ($T_{proc}$) | 85.738 s | 2743.61 s | 96.5% |
| Transferencia Red ($T_{transf}$) | 3.075 s | 98.41 s | 3.5% |
| **Iteración Completa ($T_{iter}$)** | **88.813 s** | **2842.02 s** | **100.0%** |

- **FPS Promedio:** 21.22 FPS (Total frames: 58200)
- **Tamaño Promedio Transferido:** 44.69 MB (Total: 1430.16 MB)
- **Velocidad de Transferencia Media:** 14.53 MB/s (116.26 Mbps)

### Métricas por Video de Entrada

| Video | Iteraciones | $T_{proc}$ Prom (s) | $T_{transf}$ Prom (s) | Tamaño Prom (MB) | Vel Red (MB/s) | FPS Prom |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| V1 | 8 | 84.312 s | 2.883 s | 40.37 MB | 14.33 MB/s | 21.57 |
| V2 | 8 | 88.034 s | 3.649 s | 55.84 MB | 15.43 MB/s | 20.67 |
| V3 | 8 | 86.117 s | 3.020 s | 44.90 MB | 15.22 MB/s | 21.11 |
| V4 | 8 | 84.487 s | 2.749 s | 37.66 MB | 14.09 MB/s | 21.52 |

## 3. Comparativa: Flutter vs Java-MediaPipe

| Métrica | Flutter / Dart | Java-MediaPipe | Diferencia (Java vs Flut) |
| --- | ---: | ---: | ---: |
| Batería consumida | 29% | 11% | -18% |
| **Energía Total ($WSE_{Joules}$)** | **16077.60 J** | **6098.40 J** | **-9979.20 J (-62.1%)** |
| Energía Total (Wh) | 4.466 Wh | 1.694 Wh | -2.772 Wh |
| Potencia Promedio (W) | 1.741 W | 2.146 W | +0.405 W |
| Energía por Frame | 276.25 mJ | 104.78 mJ | -171.46 mJ |
| Tiempo Total | 9233.86 s | 2842.02 s | -6391.84 s |
| $T_{proc}$ Promedio | 221.783 s | 85.738 s | -136.045 s |
| $T_{transf}$ Promedio | 5.601 s | 3.075 s | -2.526 s |
| FPS Promedio | 8.22 | 21.22 | +13.00 |
| **Tamaño Payload Promedio** | **88.65 MB** | **44.69 MB** | **-43.96 MB (-49.6%)** |
| Tamaño Total Transferido | 2836.88 MB | 1430.16 MB | -1406.72 MB |
| **Velocidad de Red (MB/s)** | **15.83 MB/s** | **14.53 MB/s** | **-1.30 MB/s** |
| Velocidad de Red (Mbps) | 126.62 Mbps | 116.26 Mbps | -10.36 Mbps |

### Conclusiones

- **Consumo Energético:** Java-MediaPipe presenta un consumo de 6098.40 J frente a 16077.60 J de Flutter (-62.1%).
- **Transferencia de Red y Payload:** Java transmite un payload mayor en formato binario crudo (44.69 MB vs 88.65 MB de Flutter, -49.6%), alcanzando una tasa promedio de 14.53 MB/s (116.26 Mbps) frente a 15.83 MB/s (126.62 Mbps) de Flutter. Esto aclara que el tiempo de red responde estrictamente a la mayor cantidad de información cruda transmitida por las ROIs y no a una degradación del enlace.
