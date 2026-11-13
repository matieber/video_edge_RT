# Especificación Técnica: Entorno de Pruebas de Rendimiento y Consumo Energético (Edge AI Video Processing)

## 1. Propósito y Alcance

El objetivo de esta especificación es definir la arquitectura, el flujo de ejecución, el control de hardware y el formato de salida de datos para evaluar y comparar el consumo energético y el rendimiento temporal de dos implementaciones móviles Android (Flutter/Dart vs. Java-MediaPipe) durante la ejecución continua de $N = 32$ iteraciones de procesamiento y transmisión de video.

El diseño es agnóstico al modelo de smartphone: las aplicaciones registran únicamente las métricas temporales y los niveles porcentuales de batería al inicio y al final de la prueba, delegando el cálculo físico en Joules a una etapa de post-procesamiento externo basada en las especificaciones de fábrica de cada dispositivo.

## 2. Casos de Uso Bajo Prueba (Versiones de la Aplicación)

Ambas versiones tienen como finalidad procesar un video de $60\text{ s}$ y enviar el resultado a un servidor local (PC) mediante una red WiFi de $5\text{ GHz}$:

1. **Versión A — Flutter/Dart (Enfoque de Procesamiento Diferido):**

   * En su flujo nominal, la aplicación graba un video de $60\text{ s}$ en almacenamiento secundario, lo analiza mediante un modelo de IA en el borde (*Edge AI*) y, al finalizar, transmite el archivo de video completo (`.mp4`) al servidor.

2. **Versión B — Java-MediaPipe (Enfoque de Procesamiento en Vivo):**

   * En su flujo nominal, la aplicación captura y procesa los cuadros (*frames*) en tiempo real durante $60\text{ s}$ a medida que ingresan, genera un archivo binario con los resultados del procesamiento (`sesion_roi.bin`) y transmite únicamente dicho archivo al servidor.

## 3. Estandarización del Conjunto de Datos y Secuencia de Ejecución

Para garantizar la reproducibilidad entre corridas y entre ambas tecnologías, se prescinde de la captura óptica mediante la lente física de la cámara y se estandariza la entrada con archivos pregrabados:

* **Videos de entrada:** Se deben precargar en el almacenamiento local del dispositivo móvil $4$ archivos de video de $60\text{ s}$ de duración a una tasa de $30\text{ FPS}$: `V1.mp4`, `V2.mp4`, `V3.mp4` y `V4.mp4`.

* **Validez de las muestras:** Los $4$ videos contemplan variabilidad en condiciones de iluminación y distancia, siendo todos válidos para el caso de uso. El código del modo de prueba debe forzar siempre el envío del resultado al servidor en las $32$ iteraciones.

* **Secuencia cíclica intercalada:** Las $32$ iteraciones se ejecutan de manera continua e ininterrumpida siguiendo un orden rotativo de $8$ ciclos completos sobre los $4$ videos:
  

  $$
  \text{Secuencia} = (V_1, V_2, V_3, V_4, V_1, V_2, V_3, V_4, \dots) \quad \text{hasta } k = 32
  $$

  
  Para cualquier iteración $k \in \{1, \dots, 32\}$, el índice del video a utilizar responde a la operación $((k - 1) \bmod 4) + 1$.

## 4. Requerimientos Funcionales por Componente

### 4.1. Interfaz de Usuario y Control de Hardware (Ambas Versiones Móviles)

#### Estado 1: Configuración Previa (Pre-Test)

* La pantalla inicial del modo de prueba debe operar con el brillo normal del sistema.

* Debe presentar:

  1. Un campo de texto editable para la dirección IP del servidor local (con un valor por defecto configurable, utilizando siempre el puerto fijo `8080`).

  2. Un botón principal con la etiqueta **"Comenzar Prueba"**.

#### Estado 2: Inicialización y Aislamiento (Al presionar "Comenzar Prueba")

Al activar el botón, la aplicación debe ejecutar secuencialmente las siguientes acciones antes de iniciar la Iteración $1$:

1. Consultar al sistema operativo Android el porcentaje entero de batería actual (`BatteryManager.BATTERY_PROPERTY_CAPACITY` o `EXTRA_LEVEL`) y almacenarlo en memoria en la variable `batt_start`.

2. Crear el archivo CSV de salida en el almacenamiento accesible del dispositivo y escribir la fila de encabezados.

3. Activar el flag de ventana `WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON` para impedir que el sistema operativo suspenda la CPU o apague la pantalla.

4. Ocultar los controles interactivos (botón y campo de texto) para evitar pulsaciones accidentales y renderizar un fondo en negro absoluto (`#000000`).

5. Fijar por código el brillo de la ventana actual al mínimo (`screenBrightness = 0.01f`, equivalente al $1\%$).

6. Mostrar únicamente en el centro de la pantalla un indicador de texto minimalista en color gris oscuro (`#222222`, de mínimo impacto energético en paneles OLED) con la leyenda `Iteración 1/32`.

#### Estado 3: Ejecución del Bucle ($k = 1 \dots 32$)

* Al inicio de cada iteración $k$, se actualiza el texto en pantalla a `Iteración k/32`.

* Se ejecutan las etapas de grabación/inyección, procesamiento y transferencia correspondientes a la versión de la aplicación.

* **Guardado incremental:** Inmediatamente después de recibir el código `HTTP 200 OK` del servidor confirmando la recepción de los datos de la iteración $k$, la aplicación escribe (*append* + *flush*) la fila de métricas de la iteración $k$ en el archivo CSV.

* Finalizado el registro en el CSV, si $k < 32$, se dispara de forma automática e inmediata la iteración $k + 1$.

#### Estado 4: Finalización y Cierre (Al completar la Iteración 32)

1. Apenas se recibe el código `HTTP 200 OK` correspondiente a la iteración $32$, la aplicación consulta nuevamente el nivel de batería del sistema y lo asigna a `batt_end`.

2. Calcula la caída porcentual de batería del escenario completo:
   

   $$
   \text{battLevelDrops} = \text{batt\_start} - \text{batt\_end}
   $$

3. Registra la fila número $32$ en el archivo CSV incluyendo los valores finales de `batt_start`, `batt_end` y `battLevelDrops`, y cierra el flujo del archivo.

4. Restaura el brillo de la pantalla a su valor normal del sistema, desactiva el fondo negro y muestra una vista de resumen con:

   * Mensaje de estado: **"Prueba Finalizada (32/32)"**.

   * Valores registrados: `batt_start`, `batt_end` y `battLevelDrops`.

   * Ruta completa del archivo CSV generado en el almacenamiento del dispositivo.

### 4.2. Lógica Específica para la Rama Flutter/Dart

En cada iteración $k \in \{1, \dots, 32\}$ con el video local $V_i$:

1. **Etapa 1 — Simulación de Grabación en Almacenamiento Secundario (`T_grab`):**

   * No se inicializa el sensor físico de la cámara. En su lugar, se simula la carga de escritura en almacenamiento secundario durante exactamente $60\text{ s}$.

   * Se obtiene el tamaño en bytes del archivo $V_i$ (`fileSize`) y se calcula el tamaño de bloque por segundo: $\text{chunkSize} = \lfloor \text{fileSize} / 60 \rfloor$.

   * Se inicia el cronómetro de `T_grab`, se abre un flujo de lectura sobre $V_i$ y un archivo temporal de escritura `temp_recording.mp4` en el directorio de almacenamiento secundario.

   * Mediante un temporizador periódico de $1\text{ s}$ de intervalo, se lee un bloque de tamaño `chunkSize` de $V_i$ y se escribe en `temp_recording.mp4`.

   * Al cumplirse un tope estricto de $60\,000\text{ ms}$ ($60.0\text{ s}$), se cancela el temporizador, se cierra y elimina `temp_recording.mp4`, y se detiene el cronómetro registrando `T_grab_s`.

2. **Etapa 2 — Procesamiento en el Borde (`T_proc`):**

   * Se inicia el cronómetro de `T_proc`.

   * Se ejecuta el pipeline de inferencia del modelo de IA sobre el archivo local $V_i$.

   * Al concluir el análisis del modelo, se detiene el cronómetro registrando `T_proc_s`.

3. **Etapa 3 — Transferencia al Servidor (`T_transf`):**

   * Se inicia el cronómetro de `T_transf`.

   * Se envía el archivo de video completo $V_i$ mediante una petición `HTTP POST` (multipart o flujo binario) hacia `http://<IP_SERVIDOR>:8080/upload`.

   * Al recibir la respuesta `HTTP 200 OK` del servidor, se detiene el cronómetro registrando `T_transf_s`.

### 4.3. Lógica Específica para la Rama Java-MediaPipe

En cada iteración $k \in \{1, \dots, 32\}$ con el video local $V_i$:

1. **Etapa 1 — Valor de `T_grab`:**

   * Dado que la captura y el procesamiento ocurren en simultáneo (en vivo), el campo `T_grab_s` se fija en `0.000` para mantener la compatibilidad estructural del archivo CSV.

2. **Etapa 2 — Inyección de Frames en Tiempo Real y Procesamiento (`T_proc`):**

   * No se inicializa la lente física de la cámara. En su lugar, se instancia un decodificador/extractor de cuadros sobre el archivo de video local $V_i$.

   * Se inicia el cronómetro de `T_proc`.

   * Un programador de tareas (*timer* / `ScheduledExecutorService`) extrae e inyecta al pipeline de MediaPipe exactamente $1\text{ frame}$ cada $33.3\text{ ms}$ (emulando una tasa constante de $30\text{ FPS}$ a lo largo de los $60\text{ s}$ del video).

   * Durante la inyección, MediaPipe ejecuta el procesamiento en vivo y vuelca los resultados parciales.

   * Una vez procesado el último cuadro del video y cerrado en disco el archivo binario resultante `sesion_roi.bin`, se detiene el cronómetro registrando `T_proc_s`.

3. **Etapa 3 — Transferencia al Servidor (`T_transf`):**

   * Se inicia el cronómetro de `T_transf`.

   * Se envía el archivo `sesion_roi.bin` mediante una petición `HTTP POST` hacia `http://<IP_SERVIDOR>:8080/upload`.

   * Al recibir la respuesta `HTTP 200 OK` del servidor, se detiene el cronómetro registrando `T_transf_s`.

### 4.4. Especificación del Servidor Receptor (PC - Go)

* **Tecnología:** Aplicación de consola escrita en Go utilizando la librería estándar `net/http`.

* **Puerto de escucha:** `0.0.0.0:8080`.

* **Endpoint:** `POST /upload`.

* **Comportamiento de recepción y sobrescritura:**

  * El servidor recibe el cuerpo de la petición HTTP (sea el video `.mp4` proveniente de Flutter o el archivo `sesion_roi.bin` proveniente de Java-MediaPipe).

  * Para evitar almacenar $32$ copias en disco por cada corrida, el servidor debe truncar y sobrescribir siempre un único archivo destino por tipo de carga útil (por ejemplo, `ultimo_video_recibido.mp4` o `ultimo_sesion_roi.bin` según el nombre o encabezado enviado por el cliente).

  * Una vez consumido el flujo de red completo y cerrado el archivo en el sistema de archivos local de la PC, el servidor imprime en consola una línea de auditoría (`[Timestamp] Iteración recibida | Archivo sobrescrito | Tamaño en bytes`) y devuelve inmediatamente el código de estado `HTTP 200 OK`.

## 5. Especificación de Métricas y Formato de Salida (CSV)

### 5.1. Ubicación y Nomenclatura de los Archivos

Los archivos deben almacenarse en el directorio público de Descargas (`Downloads`) o en el directorio de archivos externos de la aplicación (`/Android/data/<package_name>/files/`) bajo los nombres:

* Versión Flutter/Dart: `resultados_flutter.csv`

* Versión Java-MediaPipe: `resultados_java.csv`

### 5.2. Esquema de Columnas del CSV

Ambas aplicaciones deben generar un archivo CSV separado por comas con exactamente las siguientes $13$ columnas (tiempos expresados en segundos con $3$ decimales, usando punto `.` como separador decimal):

| Columna | Tipo | Descripción | 
| ----- | ----- | ----- | 
| `iteracion` | Entero ($1 \dots 32$) | Número secuencial de la iteración ejecutada. | 
| `video_id` | Texto (`V1`..`V4`) | Identificador del archivo de video utilizado en la iteración. | 
| `T_grab_s` | Decimal (`0.000`) | Tiempo de grabación simulada en segundos (`~60.000` en Flutter; `0.000` en Java). | 
| `T_proc_s` | Decimal (`0.000`) | Tiempo de procesamiento en segundos (IA diferida en Flutter; captura + MediaPipe en vivo en Java). | 
| `T_transf_s` | Decimal (`0.000`) | Tiempo de transferencia de red en segundos hasta recibir `HTTP 200 OK`. | 
| `T_iter_s` | Decimal (`0.000`) | Tiempo total de la iteración: $T_{\text{iter}} = T_{\text{grab}} + T_{\text{proc}} + T_{\text{transf}}$. | 
| `frames_proc` | Entero | Cantidad de frames totales procesados en la etapa de inferencia. | 
| `fps` | Decimal (`0.00`) | Tasa efectiva de procesamiento en cuadros por segundo ($\text{frames\_proc} / T_{\text{proc}}$). | 
| `tam_transf_mb` | Decimal (`0.00`) | Tamaño del archivo entregado al servidor en Megabytes (MB). | 
| `vel_transf_mb` | Decimal (`0.00`) | Velocidad de transferencia de red en MB/s ($\text{tam\_transf\_mb} / T_{\text{transf}}$). | 
| `batt_start` | Entero ($0 \dots 100$) | Porcentaje de batería al iniciar la prueba (registrado en todas las filas como referencia). | 
| `batt_end` | Entero o `-` | En las filas $1$ a $31$ se escribe `-`. En la fila $32$ se escribe el porcentaje de batería final. | 
| `battLevelDrops` | Entero o `-` | En las filas $1$ a $31$ se escribe `-`. En la fila $32$ se escribe la diferencia $\text{batt\_start} - \text{batt\_end}$. | 

#### Ejemplo de salida CSV esperada (Versión Flutter):

```
iteracion,video_id,T_grab_s,T_proc_s,T_transf_s,T_iter_s,frames_proc,fps,tam_transf_mb,vel_transf_mb,batt_start,batt_end,battLevelDrops
1,V1,60.038,182.739,10.973,253.750,1819,9.95,88.58,8.07,100,-,-
2,V2,60.040,162.346,11.524,233.910,1820,11.21,88.58,7.69,100,-,-
3,V3,60.035,167.623,12.767,240.425,1818,10.85,88.58,6.94,100,98,2
```

#### Ejemplo de salida CSV esperada (Versión Java-MediaPipe):

```
iteracion,video_id,T_grab_s,T_proc_s,T_transf_s,T_iter_s,frames_proc,fps,tam_transf_mb,vel_transf_mb,batt_start,batt_end,battLevelDrops
1,V1,0.000,61.426,46.910,108.336,1819,29.61,102.39,2.18,100,-,-
2,V2,0.000,61.906,22.198,84.104,1820,29.40,158.59,7.14,100,-,-
3,V3,0.000,61.663,15.671,77.334,1818,29.48,123.04,7.85,100,99,1
```

### 5.3. Fórmula de Post-Procesamiento para Consumo Energético ($WSE_{Joules}$)

Una vez obtenido el archivo CSV de las $32$ iteraciones, el consumo energético total del escenario ejecutado ($WSE_{Joules}$) se calcula de forma externa utilizando el valor `battLevelDrops` de la fila $32$ y las especificaciones técnicas nominales de fábrica del smartphone utilizado:

$$
WSE_{Joules} = (\text{battLevelDrops} \times \text{battMAh} \times 0.01) \times \text{battVoltage} \times 3.6
$$

Donde:

* $\text{battLevelDrops}$: Caída porcentual de batería registrada al finalizar las $32$ iteraciones ($\text{batt\_start} - \text{batt\_end}$).

* $\text{battMAh}$: Capacidad nominal de la batería en miliamperios-hora ($\text{mAh}$) según la hoja de datos del fabricante.

* $0.01$: Factor algebraico para convertir el porcentaje de batería consumido en proporción de carga eléctrica ($\text{mAh}$).

* $\text{battVoltage}$: Voltaje nominal operativo de la batería en Voltios ($\text{V}$) según la hoja de datos del fabricante.

* $3.6$: Factor de conversión de miliamperios-hora ($\text{mAh}$) a Coulombs ($\text{C}$), dado que $1\text{ mAh} = 0.001\text{ A} \times 3600\text{ s} = 3.6\text{ C}$.

## 6. Protocolo Operativo para la Toma de Muestras (Checklist de Laboratorio)

1. Verificar que los $4$ videos (`V1.mp4` a `V4.mp4`) se encuentren alojados en la ruta local esperada del teléfono.

2. Iniciar el servidor Go en la PC (`go run server.go`), verificar su dirección IP local en la red WiFi de $5\text{ GHz}$ y comprobar que el firewall permita tráfico entrante en el puerto `8080`.

3. Cerrar todas las aplicaciones en segundo plano en el smartphone y conectarlo a la misma red WiFi de $5\text{ GHz}$.

4. Cargar el smartphone hasta que el sistema operativo indique $100\%$ de batería.

5. Abrir la aplicación bajo prueba, verificar la dirección IP del servidor en la pantalla inicial, desconectar físicamente el cable del cargador/USB y presionar de inmediato el botón **"Comenzar Prueba"**.

6. Dejar el dispositivo en reposo sin interacción táctil hasta que la pantalla restaure su brillo automáticamente tras completar la iteración `32/32`.

7. Extraer el archivo CSV generado hacia la PC antes de iniciar una nueva corrida experimental.