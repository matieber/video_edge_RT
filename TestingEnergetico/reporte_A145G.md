# Reporte de Rendimiento y Consumo Energético (WSE)

> Generado automáticamente por `calcular_energia.py` según la especificación técnica de Edge AI Video Processing.

## 1. Parámetros de Medición

| Parámetro | Valor | Descripción |
| --- | --- | --- |
| Capacidad Batería | 5000 mAh | Capacidad nominal según fabricante |
| Voltaje Nominal | 3.85 V | Tensión nominal operativa |
| Fórmula de Energía | $WSE = (\Delta\% \times \text{mAh} \times 0.01) \times V \times 3.6$ | Fórmula Sección 5.3 |

## 2. Resultados: Flutter / Dart (IA Diferida)

- **Archivo CSV:** `resultados_flutter_A145G.csv`
- **Iteraciones:** 32
- **Batería Inicial / Final:** 100% $\rightarrow$ 81% (Caída: **19%**)
- **Energía Total Consumida ($WSE_{Joules}$):** **13167.00 J** (3.658 Wh)
- **Potencia Promedio:** 2.121 W (2121 mW)
- **Energía por Iteración:** 411.47 J/iter
- **Energía por Frame:** 226.24 mJ/frame
- **Tiempo Total:** 6206.84 s (103.45 min)

### Desglose Temporal y Throughput

| Etapa | Tiempo Promedio (s) | Tiempo Total (s) | % del Tiempo Total |
| --- | ---: | ---: | ---: |
| Grabación ($T_{grab}$) | 61.869 s | 1979.82 s | 31.9% |
| Procesamiento ($T_{proc}$) | 128.839 s | 4122.85 s | 66.4% |
| Transferencia Red ($T_{transf}$) | 3.255 s | 104.17 s | 1.7% |
| **Iteración Completa ($T_{iter}$)** | **193.964 s** | **6206.84 s** | **100.0%** |

- **FPS Promedio:** 14.13 FPS (Total frames: 58200)
- **Tamaño Promedio Transferido:** 88.65 MB (Total: 2836.88 MB)
- **Velocidad de Transferencia Media:** 27.23 MB/s (217.87 Mbps)

### Métricas por Video de Entrada

| Video | Iteraciones | $T_{proc}$ Prom (s) | $T_{transf}$ Prom (s) | Tamaño Prom (MB) | Vel Red (MB/s) | FPS Prom |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| V1 | 8 | 127.162 s | 3.250 s | 88.70 MB | 27.31 MB/s | 14.32 |
| V2 | 8 | 127.867 s | 3.211 s | 88.72 MB | 27.63 MB/s | 14.25 |
| V3 | 8 | 130.332 s | 3.276 s | 88.58 MB | 27.05 MB/s | 13.96 |
| V4 | 8 | 129.997 s | 3.285 s | 88.61 MB | 27.02 MB/s | 13.99 |

## 2. Resultados: Java-MediaPipe (En Vivo)

- **Archivo CSV:** `resultados_java_A145G.csv`
- **Iteraciones:** 32
- **Batería Inicial / Final:** 100% $\rightarrow$ 94% (Caída: **6%**)
- **Energía Total Consumida ($WSE_{Joules}$):** **4158.00 J** (1.155 Wh)
- **Potencia Promedio:** 1.981 W (1981 mW)
- **Energía por Iteración:** 129.94 J/iter
- **Energía por Frame:** 71.44 mJ/frame
- **Tiempo Total:** 2099.04 s (34.98 min)

### Desglose Temporal y Throughput

| Etapa | Tiempo Promedio (s) | Tiempo Total (s) | % del Tiempo Total |
| --- | ---: | ---: | ---: |
| Grabación ($T_{grab}$) | 0.000 s | 0.00 s | 0.0% |
| Procesamiento ($T_{proc}$) | 63.356 s | 2027.39 s | 96.6% |
| Transferencia Red ($T_{transf}$) | 2.239 s | 71.65 s | 3.4% |
| **Iteración Completa ($T_{iter}$)** | **65.595 s** | **2099.04 s** | **100.0%** |

- **FPS Promedio:** 28.71 FPS (Total frames: 58200)
- **Tamaño Promedio Transferido:** 51.58 MB (Total: 1650.64 MB)
- **Velocidad de Transferencia Media:** 23.04 MB/s (184.30 Mbps)

### Métricas por Video de Entrada

| Video | Iteraciones | $T_{proc}$ Prom (s) | $T_{transf}$ Prom (s) | Tamaño Prom (MB) | Vel Red (MB/s) | FPS Prom |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| V1 | 8 | 63.177 s | 2.096 s | 47.70 MB | 22.78 MB/s | 28.79 |
| V2 | 8 | 63.956 s | 2.740 s | 63.76 MB | 23.30 MB/s | 28.46 |
| V3 | 8 | 63.365 s | 2.237 s | 52.46 MB | 23.45 MB/s | 28.69 |
| V4 | 8 | 62.926 s | 1.883 s | 42.41 MB | 22.57 MB/s | 28.89 |

## 3. Comparativa: Flutter vs Java-MediaPipe

| Métrica | Flutter / Dart | Java-MediaPipe | Diferencia (Java vs Flut) |
| --- | ---: | ---: | ---: |
| Batería consumida | 19% | 6% | -13% |
| **Energía Total ($WSE_{Joules}$)** | **13167.00 J** | **4158.00 J** | **-9009.00 J (-68.4%)** |
| Energía Total (Wh) | 3.658 Wh | 1.155 Wh | -2.503 Wh |
| Potencia Promedio (W) | 2.121 W | 1.981 W | -0.140 W |
| Energía por Frame | 226.24 mJ | 71.44 mJ | -154.79 mJ |
| Tiempo Total | 6206.84 s | 2099.04 s | -4107.80 s |
| $T_{proc}$ Promedio | 128.839 s | 63.356 s | -65.483 s |
| $T_{transf}$ Promedio | 3.255 s | 2.239 s | -1.016 s |
| FPS Promedio | 14.13 | 28.71 | +14.58 |
| **Tamaño Payload Promedio** | **88.65 MB** | **51.58 MB** | **-37.07 MB (-41.8%)** |
| Tamaño Total Transferido | 2836.88 MB | 1650.64 MB | -1186.24 MB |
| **Velocidad de Red (MB/s)** | **27.23 MB/s** | **23.04 MB/s** | **-4.19 MB/s** |
| Velocidad de Red (Mbps) | 217.87 Mbps | 184.30 Mbps | -33.57 Mbps |

### Conclusiones

- **Consumo Energético:** Java-MediaPipe presenta un consumo de 4158.00 J frente a 13167.00 J de Flutter (-68.4%).
- **Transferencia de Red y Payload:** Java transmite un payload mayor en formato binario crudo (51.58 MB vs 88.65 MB de Flutter, -41.8%), alcanzando una tasa promedio de 23.04 MB/s (184.30 Mbps) frente a 27.23 MB/s (217.87 Mbps) de Flutter. Esto aclara que el tiempo de red responde estrictamente a la mayor cantidad de información cruda transmitida por las ROIs y no a una degradación del enlace.
