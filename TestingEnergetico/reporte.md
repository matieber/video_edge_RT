# Reporte de Rendimiento y Consumo Energético (WSE)

> Generado automáticamente por `calcular_energia.py` según la especificación técnica de Edge AI Video Processing.

## 1. Parámetros de Medición

| Parámetro | Valor | Descripción |
| --- | --- | --- |
| Capacidad Batería | 5000 mAh | Capacidad nominal según fabricante |
| Voltaje Nominal | 3.86 V | Tensión nominal operativa |
| Fórmula de Energía | $WSE = (\Delta\% \times \text{mAh} \times 0.01) \times V \times 3.6$ | Fórmula Sección 5.3 |

## 2. Resultados: Flutter / Dart (IA Diferida)

- **Archivo CSV:** `resultados_flutter.csv`
- **Iteraciones:** 32
- **Batería Inicial / Final:** 100% $\rightarrow$ 80% (Caída: **20%**)
- **Energía Total Consumida ($WSE_{Joules}$):** **13896.00 J** (3.860 Wh)
- **Potencia Promedio:** 1.847 W (1848 mW)
- **Energía por Iteración:** 434.25 J/iter
- **Energía por Frame:** 238.76 mJ/frame
- **Tiempo Total:** 7521.61 s (125.36 min)

### Desglose Temporal y Throughput

| Etapa | Tiempo Promedio (s) | Tiempo Total (s) | % del Tiempo Total |
| --- | ---: | ---: | ---: |
| Grabación ($T_{grab}$) | 60.804 s | 1945.74 s | 25.9% |
| Procesamiento ($T_{proc}$) | 166.687 s | 5333.98 s | 70.9% |
| Transferencia Red ($T_{transf}$) | 7.559 s | 241.89 s | 3.2% |
| **Iteración Completa ($T_{iter}$)** | **235.050 s** | **7521.61 s** | **100.0%** |

- **FPS Promedio:** 10.94 FPS (Total frames: 58200)
- **Tamaño Promedio Transferido:** 88.65 MB (Total: 2836.88 MB)
- **Velocidad de Transferencia Media:** 11.73 MB/s (93.82 Mbps)

### Métricas por Video de Entrada

| Video | Iteraciones | $T_{proc}$ Prom (s) | $T_{transf}$ Prom (s) | Tamaño Prom (MB) | Vel Red (MB/s) | FPS Prom |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| V1 | 8 | 170.201 s | 7.829 s | 88.70 MB | 11.44 MB/s | 10.75 |
| V2 | 8 | 163.468 s | 7.530 s | 88.72 MB | 11.94 MB/s | 11.14 |
| V3 | 8 | 168.066 s | 7.331 s | 88.58 MB | 12.15 MB/s | 10.84 |
| V4 | 8 | 165.012 s | 7.548 s | 88.61 MB | 11.97 MB/s | 11.02 |

## 2. Resultados: Java-MediaPipe (En Vivo)

- **Archivo CSV:** `resultados_java.csv`
- **Iteraciones:** 32
- **Batería Inicial / Final:** 100% $\rightarrow$ 89% (Caída: **11%**)
- **Energía Total Consumida ($WSE_{Joules}$):** **7642.80 J** (2.123 Wh)
- **Potencia Promedio:** 3.341 W (3341 mW)
- **Energía por Iteración:** 238.84 J/iter
- **Energía por Frame:** 131.32 mJ/frame
- **Tiempo Total:** 2287.48 s (38.12 min)

### Desglose Temporal y Throughput

| Etapa | Tiempo Promedio (s) | Tiempo Total (s) | % del Tiempo Total |
| --- | ---: | ---: | ---: |
| Grabación ($T_{grab}$) | 0.000 s | 0.00 s | 0.0% |
| Procesamiento ($T_{proc}$) | 65.102 s | 2083.27 s | 91.1% |
| Transferencia Red ($T_{transf}$) | 6.381 s | 204.21 s | 8.9% |
| **Iteración Completa ($T_{iter}$)** | **71.484 s** | **2287.48 s** | **100.0%** |

- **FPS Promedio:** 27.94 FPS (Total frames: 58200)
- **Tamaño Promedio Transferido:** 51.58 MB (Total: 1650.64 MB)
- **Velocidad de Transferencia Media:** 8.08 MB/s (64.67 Mbps)

### Métricas por Video de Entrada

| Video | Iteraciones | $T_{proc}$ Prom (s) | $T_{transf}$ Prom (s) | Tamaño Prom (MB) | Vel Red (MB/s) | FPS Prom |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| V1 | 8 | 64.893 s | 5.755 s | 47.70 MB | 8.32 MB/s | 28.03 |
| V2 | 8 | 66.003 s | 7.621 s | 63.76 MB | 8.41 MB/s | 27.58 |
| V3 | 8 | 65.104 s | 6.749 s | 52.46 MB | 7.96 MB/s | 27.93 |
| V4 | 8 | 64.410 s | 5.400 s | 42.41 MB | 7.89 MB/s | 28.23 |

## 3. Comparativa: Flutter vs Java-MediaPipe

| Métrica | Flutter / Dart | Java-MediaPipe | Diferencia (Java vs Flut) |
| --- | ---: | ---: | ---: |
| Batería consumida | 20% | 11% | -9% |
| **Energía Total ($WSE_{Joules}$)** | **13896.00 J** | **7642.80 J** | **-6253.20 J (-45.0%)** |
| Energía Total (Wh) | 3.860 Wh | 2.123 Wh | -1.737 Wh |
| Potencia Promedio (W) | 1.847 W | 3.341 W | +1.494 W |
| Energía por Frame | 238.76 mJ | 131.32 mJ | -107.44 mJ |
| Tiempo Total | 7521.61 s | 2287.48 s | -5234.13 s |
| $T_{proc}$ Promedio | 166.687 s | 65.102 s | -101.584 s |
| $T_{transf}$ Promedio | 7.559 s | 6.381 s | -1.178 s |
| FPS Promedio | 10.94 | 27.94 | +17.00 |
| **Tamaño Payload Promedio** | **88.65 MB** | **51.58 MB** | **-37.07 MB (-41.8%)** |
| Tamaño Total Transferido | 2836.88 MB | 1650.64 MB | -1186.24 MB |
| **Velocidad de Red (MB/s)** | **11.73 MB/s** | **8.08 MB/s** | **-3.65 MB/s** |
| Velocidad de Red (Mbps) | 93.82 Mbps | 64.67 Mbps | -29.15 Mbps |

### Conclusiones

- **Consumo Energético:** Java-MediaPipe presenta un consumo de 7642.80 J frente a 13896.00 J de Flutter (-45.0%).
- **Transferencia de Red y Payload:** Java transmite un payload mayor en formato binario crudo (51.58 MB vs 88.65 MB de Flutter, -41.8%), alcanzando una tasa promedio de 8.08 MB/s (64.67 Mbps) frente a 11.73 MB/s (93.82 Mbps) de Flutter. Esto aclara que el tiempo de red responde estrictamente a la mayor cantidad de información cruda transmitida por las ROIs y no a una degradación del enlace.
