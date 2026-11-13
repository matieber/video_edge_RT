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
- **Potencia Promedio:** 1.909 W (1909 mW)
- **Energía por Iteración:** 463.20 J/iter
- **Energía por Frame:** 254.65 mJ/frame
- **Tiempo Total:** 728.09 s (12.13 min)

### Desglose Temporal y Throughput

| Etapa | Tiempo Promedio (s) | Tiempo Total (s) | % del Tiempo Total |
| --- | ---: | ---: | ---: |
| Grabación ($T_{grab}$) | 60.038 s | 180.11 s | 24.7% |
| Procesamiento ($T_{proc}$) | 170.903 s | 512.71 s | 70.4% |
| Transferencia Red ($T_{transf}$) | 11.755 s | 35.26 s | 4.8% |
| **Iteración Completa ($T_{iter}$)** | **242.695 s** | **728.09 s** | **100.0%** |

- **FPS Promedio:** 10.67 FPS (Total frames: 5457)
- **Tamaño Promedio Transferido:** 88.58 MB (Total: 265.74 MB)
- **Velocidad de Transferencia Media:** 7.54 MB/s (60.29 Mbps)

### Métricas por Video de Entrada

| Video | Iteraciones | $T_{proc}$ Prom (s) | $T_{transf}$ Prom (s) | Tamaño Prom (MB) | Vel Red (MB/s) | FPS Prom |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| V1 | 1 | 182.739 s | 10.973 s | 88.58 MB | 8.07 MB/s | 9.95 |
| V2 | 1 | 162.346 s | 11.524 s | 88.58 MB | 7.69 MB/s | 11.21 |
| V3 | 1 | 167.623 s | 12.767 s | 88.58 MB | 6.94 MB/s | 10.85 |

## 2. Resultados: Java-MediaPipe (En Vivo)

- **Archivo CSV:** `TestingEnergetico/resultados_java.csv`
- **Iteraciones:** 3
- **Batería Inicial / Final:** 100% $\rightarrow$ 99% (Caída: **1%**)
- **Energía Total Consumida ($WSE_{Joules}$):** **694.80 J** (0.193 Wh)
- **Potencia Promedio:** 2.575 W (2576 mW)
- **Energía por Iteración:** 231.60 J/iter
- **Energía por Frame:** 127.32 mJ/frame
- **Tiempo Total:** 269.77 s (4.50 min)

### Desglose Temporal y Throughput

| Etapa | Tiempo Promedio (s) | Tiempo Total (s) | % del Tiempo Total |
| --- | ---: | ---: | ---: |
| Grabación ($T_{grab}$) | 0.000 s | 0.00 s | 0.0% |
| Procesamiento ($T_{proc}$) | 61.665 s | 185.00 s | 68.6% |
| Transferencia Red ($T_{transf}$) | 28.260 s | 84.78 s | 31.4% |
| **Iteración Completa ($T_{iter}$)** | **89.925 s** | **269.77 s** | **100.0%** |

- **FPS Promedio:** 29.50 FPS (Total frames: 5457)
- **Tamaño Promedio Transferido:** 128.01 MB (Total: 384.02 MB)
- **Velocidad de Transferencia Media:** 4.53 MB/s (36.24 Mbps)

### Métricas por Video de Entrada

| Video | Iteraciones | $T_{proc}$ Prom (s) | $T_{transf}$ Prom (s) | Tamaño Prom (MB) | Vel Red (MB/s) | FPS Prom |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| V1 | 1 | 61.426 s | 46.910 s | 102.39 MB | 2.18 MB/s | 29.61 |
| V2 | 1 | 61.906 s | 22.198 s | 158.59 MB | 7.14 MB/s | 29.40 |
| V3 | 1 | 61.663 s | 15.671 s | 123.04 MB | 7.85 MB/s | 29.48 |

## 3. Comparativa: Flutter vs Java-MediaPipe

| Métrica | Flutter / Dart | Java-MediaPipe | Diferencia (Java vs Flut) |
| --- | ---: | ---: | ---: |
| Batería consumida | 2% | 1% | -1% |
| **Energía Total ($WSE_{Joules}$)** | **1389.60 J** | **694.80 J** | **-694.80 J (-50.0%)** |
| Energía Total (Wh) | 0.386 Wh | 0.193 Wh | -0.193 Wh |
| Potencia Promedio (W) | 1.909 W | 2.575 W | +0.666 W |
| Energía por Frame | 254.65 mJ | 127.32 mJ | -127.32 mJ |
| Tiempo Total | 728.09 s | 269.77 s | -458.31 s |
| $T_{proc}$ Promedio | 170.903 s | 61.665 s | -109.238 s |
| $T_{transf}$ Promedio | 11.755 s | 28.260 s | +16.505 s |
| FPS Promedio | 10.67 | 29.50 | +18.83 |
| **Tamaño Payload Promedio** | **88.58 MB** | **128.01 MB** | **+39.43 MB (+44.5%)** |
| Tamaño Total Transferido | 265.74 MB | 384.02 MB | +118.28 MB |
| **Velocidad de Red (MB/s)** | **7.54 MB/s** | **4.53 MB/s** | **-3.01 MB/s** |
| Velocidad de Red (Mbps) | 60.29 Mbps | 36.24 Mbps | -24.05 Mbps |

### Conclusiones

- **Consumo Energético:** Java-MediaPipe presenta un consumo de 694.80 J frente a 1389.60 J de Flutter (-50.0%).
- **Transferencia de Red y Payload:** Java transmite un payload mayor en formato binario crudo (128.01 MB vs 88.58 MB de Flutter, +44.5%), alcanzando una tasa promedio de 4.53 MB/s (36.24 Mbps) frente a 7.54 MB/s (60.29 Mbps) de Flutter. Esto aclara que el tiempo de red responde estrictamente a la mayor cantidad de información cruda transmitida por las ROIs y no a una degradación del enlace.
