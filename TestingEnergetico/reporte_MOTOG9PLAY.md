# Reporte de Rendimiento y Consumo Energético (WSE)

> Generado automáticamente por `calcular_energia.py` según la especificación técnica de Edge AI Video Processing.

## 1. Parámetros de Medición

| Parámetro | Valor | Descripción |
| --- | --- | --- |
| Capacidad Batería | 5000 mAh | Capacidad nominal según fabricante |
| Voltaje Nominal | 3.85 V | Tensión nominal operativa |
| Fórmula de Energía | $WSE = (\Delta\% \times \text{mAh} \times 0.01) \times V \times 3.6$ | Fórmula Sección 5.3 |

## 2. Resultados: Flutter / Dart (IA Diferida)

- **Archivo CSV:** `resultados_flutter_MOTOG9PLAY.csv`
- **Iteraciones:** 32
- **Batería Inicial / Final:** 100% $\rightarrow$ 79% (Caída: **21%**)
- **Energía Total Consumida ($WSE_{Joules}$):** **14553.00 J** (4.043 Wh)
- **Potencia Promedio:** 1.305 W (1305 mW)
- **Energía por Iteración:** 454.78 J/iter
- **Energía por Frame:** 250.05 mJ/frame
- **Tiempo Total:** 11151.85 s (185.86 min)

### Desglose Temporal y Throughput

| Etapa | Tiempo Promedio (s) | Tiempo Total (s) | % del Tiempo Total |
| --- | ---: | ---: | ---: |
| Grabación ($T_{grab}$) | 61.184 s | 1957.88 s | 17.6% |
| Procesamiento ($T_{proc}$) | 275.764 s | 8824.44 s | 79.1% |
| Transferencia Red ($T_{transf}$) | 11.548 s | 369.53 s | 3.3% |
| **Iteración Completa ($T_{iter}$)** | **348.495 s** | **11151.85 s** | **100.0%** |

- **FPS Promedio:** 6.60 FPS (Total frames: 58200)
- **Tamaño Promedio Transferido:** 88.65 MB (Total: 2836.88 MB)
- **Velocidad de Transferencia Media:** 7.68 MB/s (61.42 Mbps)

### Métricas por Video de Entrada

| Video | Iteraciones | $T_{proc}$ Prom (s) | $T_{transf}$ Prom (s) | Tamaño Prom (MB) | Vel Red (MB/s) | FPS Prom |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| V1 | 8 | 273.502 s | 11.433 s | 88.70 MB | 7.88 MB/s | 6.66 |
| V2 | 8 | 274.632 s | 11.253 s | 88.72 MB | 7.95 MB/s | 6.64 |
| V3 | 8 | 277.243 s | 12.736 s | 88.58 MB | 7.18 MB/s | 6.56 |
| V4 | 8 | 277.678 s | 10.770 s | 88.61 MB | 8.28 MB/s | 6.55 |

## 2. Resultados: Java-MediaPipe (En Vivo)

- **Archivo CSV:** `resultados_java_MOTOG9PLAY.csv`
- **Iteraciones:** 32
- **Batería Inicial / Final:** 100% $\rightarrow$ 91% (Caída: **9%**)
- **Energía Total Consumida ($WSE_{Joules}$):** **6237.00 J** (1.732 Wh)
- **Potencia Promedio:** 2.485 W (2485 mW)
- **Energía por Iteración:** 194.91 J/iter
- **Energía por Frame:** 107.17 mJ/frame
- **Tiempo Total:** 2510.06 s (41.83 min)

### Desglose Temporal y Throughput

| Etapa | Tiempo Promedio (s) | Tiempo Total (s) | % del Tiempo Total |
| --- | ---: | ---: | ---: |
| Grabación ($T_{grab}$) | 0.000 s | 0.00 s | 0.0% |
| Procesamiento ($T_{proc}$) | 73.362 s | 2347.57 s | 93.5% |
| Transferencia Red ($T_{transf}$) | 5.078 s | 162.49 s | 6.5% |
| **Iteración Completa ($T_{iter}$)** | **78.439 s** | **2510.06 s** | **100.0%** |

- **FPS Promedio:** 24.79 FPS (Total frames: 58199)
- **Tamaño Promedio Transferido:** 44.69 MB (Total: 1430.14 MB)
- **Velocidad de Transferencia Media:** 8.80 MB/s (70.41 Mbps)

### Métricas por Video de Entrada

| Video | Iteraciones | $T_{proc}$ Prom (s) | $T_{transf}$ Prom (s) | Tamaño Prom (MB) | Vel Red (MB/s) | FPS Prom |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| V1 | 8 | 72.688 s | 4.533 s | 40.37 MB | 9.13 MB/s | 25.03 |
| V2 | 8 | 74.637 s | 6.371 s | 55.84 MB | 8.90 MB/s | 24.38 |
| V3 | 8 | 73.301 s | 5.161 s | 44.90 MB | 9.18 MB/s | 24.80 |
| V4 | 8 | 72.820 s | 4.247 s | 37.66 MB | 9.29 MB/s | 24.96 |

## 3. Comparativa: Flutter vs Java-MediaPipe

| Métrica | Flutter / Dart | Java-MediaPipe | Diferencia (Java vs Flut) |
| --- | ---: | ---: | ---: |
| Batería consumida | 21% | 9% | -12% |
| **Energía Total ($WSE_{Joules}$)** | **14553.00 J** | **6237.00 J** | **-8316.00 J (-57.1%)** |
| Energía Total (Wh) | 4.043 Wh | 1.732 Wh | -2.310 Wh |
| Potencia Promedio (W) | 1.305 W | 2.485 W | +1.180 W |
| Energía por Frame | 250.05 mJ | 107.17 mJ | -142.88 mJ |
| Tiempo Total | 11151.85 s | 2510.06 s | -8641.79 s |
| $T_{proc}$ Promedio | 275.764 s | 73.362 s | -202.402 s |
| $T_{transf}$ Promedio | 11.548 s | 5.078 s | -6.470 s |
| FPS Promedio | 6.60 | 24.79 | +18.19 |
| **Tamaño Payload Promedio** | **88.65 MB** | **44.69 MB** | **-43.96 MB (-49.6%)** |
| Tamaño Total Transferido | 2836.88 MB | 1430.14 MB | -1406.74 MB |
| **Velocidad de Red (MB/s)** | **7.68 MB/s** | **8.80 MB/s** | **+1.12 MB/s** |
| Velocidad de Red (Mbps) | 61.42 Mbps | 70.41 Mbps | +8.99 Mbps |

### Conclusiones

- **Consumo Energético:** Java-MediaPipe presenta un consumo de 6237.00 J frente a 14553.00 J de Flutter (-57.1%).
- **Transferencia de Red y Payload:** Java transmite un payload mayor en formato binario crudo (44.69 MB vs 88.65 MB de Flutter, -49.6%), alcanzando una tasa promedio de 8.80 MB/s (70.41 Mbps) frente a 7.68 MB/s (61.42 Mbps) de Flutter. Esto aclara que el tiempo de red responde estrictamente a la mayor cantidad de información cruda transmitida por las ROIs y no a una degradación del enlace.
