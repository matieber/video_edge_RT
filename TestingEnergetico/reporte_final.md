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
- **Iteraciones:** 3
- **Batería Inicial / Final:** 100% $\rightarrow$ 98% (Caída: **2%**)
- **Energía Total Consumida ($WSE_{Joules}$):** **1389.60 J** (0.386 Wh)
- **Potencia Promedio:** 1.561 W (1561 mW)
- **Energía por Iteración:** 463.20 J/iter
- **Energía por Frame:** 254.65 mJ/frame
- **Tiempo Total:** 890.03 s (14.83 min)

### Desglose Temporal y Throughput

| Etapa | Tiempo Promedio (s) | Tiempo Total (s) | % del Tiempo Total |
| --- | ---: | ---: | ---: |
| Grabación ($T_{grab}$) | 60.042 s | 180.13 s | 20.2% |
| Procesamiento ($T_{proc}$) | 219.022 s | 657.07 s | 73.8% |
| Transferencia Red ($T_{transf}$) | 17.612 s | 52.84 s | 5.9% |
| **Iteración Completa ($T_{iter}$)** | **296.676 s** | **890.03 s** | **100.0%** |

- **FPS Promedio:** 8.32 FPS (Total frames: 5457)
- **Tamaño Promedio Transferido:** 88.67 MB (Total: 266.00 MB)
- **Velocidad de Transferencia Media:** 5.03 MB/s (40.28 Mbps)

### Métricas por Video de Entrada

| Video | Iteraciones | $T_{proc}$ Prom (s) | $T_{transf}$ Prom (s) | Tamaño Prom (MB) | Vel Red (MB/s) | FPS Prom |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| V1 | 1 | 232.238 s | 27.860 s | 88.70 MB | 3.18 MB/s | 7.83 |
| V2 | 1 | 215.975 s | 12.566 s | 88.72 MB | 7.06 MB/s | 8.43 |
| V3 | 1 | 208.852 s | 12.410 s | 88.58 MB | 7.14 MB/s | 8.70 |

## 2. Resultados: Java-MediaPipe (En Vivo)

- **Archivo CSV:** `resultados_java.csv`
- **Iteraciones:** 3
- **Batería Inicial / Final:** 100% $\rightarrow$ 99% (Caída: **1%**)
- **Energía Total Consumida ($WSE_{Joules}$):** **694.80 J** (0.193 Wh)
- **Potencia Promedio:** 2.847 W (2847 mW)
- **Energía por Iteración:** 231.60 J/iter
- **Energía por Frame:** 127.32 mJ/frame
- **Tiempo Total:** 244.06 s (4.07 min)

### Desglose Temporal y Throughput

| Etapa | Tiempo Promedio (s) | Tiempo Total (s) | % del Tiempo Total |
| --- | ---: | ---: | ---: |
| Grabación ($T_{grab}$) | 0.000 s | 0.00 s | 0.0% |
| Procesamiento ($T_{proc}$) | 61.938 s | 185.81 s | 76.1% |
| Transferencia Red ($T_{transf}$) | 19.416 s | 58.25 s | 23.9% |
| **Iteración Completa ($T_{iter}$)** | **81.354 s** | **244.06 s** | **100.0%** |

- **FPS Promedio:** 29.37 FPS (Total frames: 5457)
- **Tamaño Promedio Transferido:** 128.01 MB (Total: 384.02 MB)
- **Velocidad de Transferencia Media:** 6.59 MB/s (52.74 Mbps)

### Métricas por Video de Entrada

| Video | Iteraciones | $T_{proc}$ Prom (s) | $T_{transf}$ Prom (s) | Tamaño Prom (MB) | Vel Red (MB/s) | FPS Prom |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| V1 | 1 | 62.234 s | 15.180 s | 102.39 MB | 6.75 MB/s | 29.23 |
| V2 | 1 | 61.884 s | 25.040 s | 158.59 MB | 6.33 MB/s | 29.41 |
| V3 | 1 | 61.695 s | 18.029 s | 123.04 MB | 6.82 MB/s | 29.47 |

## 3. Comparativa: Flutter vs Java-MediaPipe

| Métrica | Flutter / Dart | Java-MediaPipe | Diferencia (Java vs Flut) |
| --- | ---: | ---: | ---: |
| Batería consumida | 2% | 1% | -1% |
| **Energía Total ($WSE_{Joules}$)** | **1389.60 J** | **694.80 J** | **-694.80 J (-50.0%)** |
| Energía Total (Wh) | 0.386 Wh | 0.193 Wh | -0.193 Wh |
| Potencia Promedio (W) | 1.561 W | 2.847 W | +1.286 W |
| Energía por Frame | 254.65 mJ | 127.32 mJ | -127.32 mJ |
| Tiempo Total | 890.03 s | 244.06 s | -645.97 s |
| $T_{proc}$ Promedio | 219.022 s | 61.938 s | -157.084 s |
| $T_{transf}$ Promedio | 17.612 s | 19.416 s | +1.804 s |
| FPS Promedio | 8.32 | 29.37 | +21.05 |
| **Tamaño Payload Promedio** | **88.67 MB** | **128.01 MB** | **+39.34 MB (+44.4%)** |
| Tamaño Total Transferido | 266.00 MB | 384.02 MB | +118.02 MB |
| **Velocidad de Red (MB/s)** | **5.03 MB/s** | **6.59 MB/s** | **+1.56 MB/s** |
| Velocidad de Red (Mbps) | 40.28 Mbps | 52.74 Mbps | +12.46 Mbps |

### Conclusiones

- **Consumo Energético:** Java-MediaPipe presenta un consumo de 694.80 J frente a 1389.60 J de Flutter (-50.0%).
- **Transferencia de Red y Payload:** Java transmite un payload mayor en formato binario crudo (128.01 MB vs 88.67 MB de Flutter, +44.4%), alcanzando una tasa promedio de 6.59 MB/s (52.74 Mbps) frente a 5.03 MB/s (40.28 Mbps) de Flutter. Esto aclara que el tiempo de red responde estrictamente a la mayor cantidad de información cruda transmitida por las ROIs y no a una degradación del enlace.
