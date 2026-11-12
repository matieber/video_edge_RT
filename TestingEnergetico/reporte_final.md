# Reporte de Rendimiento y Consumo Energético (WSE)

> Generado automáticamente por `calcular_energia.py` según la especificación técnica de Edge AI Video Processing.

## 1. Parámetros de Medición

| Parámetro | Valor | Descripción |
| --- | --- | --- |
| Capacidad Batería | 5000 mAh | Capacidad nominal según fabricante |
| Voltaje Nominal | 3.86 V | Tensión nominal operativa |
| Fórmula de Energía | $WSE = (\Delta\% \times \text{mAh} \times 0.01) \times V \times 3.6$ | Fórmula Sección 5.3 |

## 2. Resultados: Flutter / Dart (IA Diferida)

- **Archivo CSV:** `TestingEnergetico/resultados_flutter.csv`
- **Iteraciones:** 3
- **Batería Inicial / Final:** 100% $\rightarrow$ 98% (Caída: **2%**)
- **Energía Total Consumida ($WSE_{Joules}$):** **1389.60 J** (0.386 Wh)
- **Potencia Promedio:** 1.443 W (1443 mW)
- **Energía por Iteración:** 463.20 J/iter
- **Energía por Frame:** 254.65 mJ/frame
- **Tiempo Total:** 963.07 s (16.05 min)

### Desglose Temporal y Throughput

| Etapa | Tiempo Promedio (s) | Tiempo Total (s) | % del Tiempo Total |
| --- | ---: | ---: | ---: |
| Grabación ($T_{grab}$) | 60.043 s | 180.13 s | 18.7% |
| Procesamiento ($T_{proc}$) | 220.620 s | 661.86 s | 68.7% |
| Transferencia Red ($T_{transf}$) | 40.361 s | 121.08 s | 12.6% |
| **Iteración Completa ($T_{iter}$)** | **321.024 s** | **963.07 s** | **100.0%** |

- **FPS Promedio:** 8.27 FPS (Total frames: 5457)
- **Tamaño Promedio Transferido:** 88.58 MB (Total: 265.74 MB)
- **Velocidad de Transferencia Media:** 2.19 MB/s (17.56 Mbps)

### Métricas por Video de Entrada

| Video | Iteraciones | $T_{proc}$ Prom (s) | $T_{transf}$ Prom (s) | Tamaño Prom (MB) | Vel Red (MB/s) | FPS Prom |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| V1 | 1 | 237.861 s | 11.171 s | 88.58 MB | 7.93 MB/s | 7.65 |
| V2 | 1 | 213.848 s | 13.023 s | 88.58 MB | 6.80 MB/s | 8.51 |
| V3 | 1 | 210.150 s | 96.889 s | 88.58 MB | 0.91 MB/s | 8.65 |

## 2. Resultados: Java-MediaPipe (En Vivo)

- **Archivo CSV:** `TestingEnergetico/resultados_java.csv`
- **Iteraciones:** 3
- **Batería Inicial / Final:** 100% $\rightarrow$ 99% (Caída: **1%**)
- **Energía Total Consumida ($WSE_{Joules}$):** **694.80 J** (0.193 Wh)
- **Potencia Promedio:** 2.581 W (2581 mW)
- **Energía por Iteración:** 231.60 J/iter
- **Energía por Frame:** 127.32 mJ/frame
- **Tiempo Total:** 269.21 s (4.49 min)

### Desglose Temporal y Throughput

| Etapa | Tiempo Promedio (s) | Tiempo Total (s) | % del Tiempo Total |
| --- | ---: | ---: | ---: |
| Grabación ($T_{grab}$) | 0.000 s | 0.00 s | 0.0% |
| Procesamiento ($T_{proc}$) | 61.977 s | 185.93 s | 69.1% |
| Transferencia Red ($T_{transf}$) | 27.759 s | 83.28 s | 30.9% |
| **Iteración Completa ($T_{iter}$)** | **89.735 s** | **269.21 s** | **100.0%** |

- **FPS Promedio:** 29.35 FPS (Total frames: 5457)
- **Tamaño Promedio Transferido:** 123.04 MB (Total: 369.12 MB)
- **Velocidad de Transferencia Media:** 4.43 MB/s (35.46 Mbps)

### Métricas por Video de Entrada

| Video | Iteraciones | $T_{proc}$ Prom (s) | $T_{transf}$ Prom (s) | Tamaño Prom (MB) | Vel Red (MB/s) | FPS Prom |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| V1 | 1 | 62.357 s | 29.843 s | 123.04 MB | 4.12 MB/s | 29.17 |
| V2 | 1 | 61.910 s | 32.060 s | 123.04 MB | 3.84 MB/s | 29.40 |
| V3 | 1 | 61.663 s | 21.373 s | 123.04 MB | 5.76 MB/s | 29.48 |

## 3. Comparativa: Flutter vs Java-MediaPipe

| Métrica | Flutter / Dart | Java-MediaPipe | Diferencia (Java vs Flut) |
| --- | ---: | ---: | ---: |
| Batería consumida | 2% | 1% | -1% |
| **Energía Total ($WSE_{Joules}$)** | **1389.60 J** | **694.80 J** | **-694.80 J (-50.0%)** |
| Energía Total (Wh) | 0.386 Wh | 0.193 Wh | -0.193 Wh |
| Potencia Promedio (W) | 1.443 W | 2.581 W | +1.138 W |
| Energía por Frame | 254.65 mJ | 127.32 mJ | -127.32 mJ |
| Tiempo Total | 963.07 s | 269.21 s | -693.87 s |
| $T_{proc}$ Promedio | 220.620 s | 61.977 s | -158.643 s |
| $T_{transf}$ Promedio | 40.361 s | 27.759 s | -12.602 s |
| FPS Promedio | 8.27 | 29.35 | +21.08 |
| **Tamaño Payload Promedio** | **88.58 MB** | **123.04 MB** | **+34.46 MB (+38.9%)** |
| Tamaño Total Transferido | 265.74 MB | 369.12 MB | +103.38 MB |
| **Velocidad de Red (MB/s)** | **2.19 MB/s** | **4.43 MB/s** | **+2.24 MB/s** |
| Velocidad de Red (Mbps) | 17.56 Mbps | 35.46 Mbps | +17.90 Mbps |

### Conclusiones

- **Consumo Energético:** Java-MediaPipe presenta un consumo de 694.80 J frente a 1389.60 J de Flutter (-50.0%).
- **Transferencia de Red y Payload:** Java transmite un payload mayor en formato binario crudo (123.04 MB vs 88.58 MB de Flutter, +38.9%), alcanzando una tasa promedio de 4.43 MB/s (35.46 Mbps) frente a 2.19 MB/s (17.56 Mbps) de Flutter. Esto aclara que el tiempo de red responde estrictamente a la mayor cantidad de información cruda transmitida por las ROIs y no a una degradación del enlace.
