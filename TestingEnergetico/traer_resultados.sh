#!/bin/bash
# Script para extraer los archivos CSV de resultados desde el celular hacia la carpeta local vía ADB.
# Solo transfiere los archivos CSV sin ejecutar cálculos adicionales.

set -e

# Directorio de destino local (por defecto el directorio actual donde se invoque el script)
DESTINO="${1:-.}"

echo "=========================================================="
echo "   EXTRACCIÓN DE RESULTADOS CSV (FLUTTER / JAVA) VÍA ADB"
echo "=========================================================="

# Comprobar si adb está disponible
if ! command -v adb &> /dev/null; then
    echo "⚠️  'adb' no se encuentra en el PATH."
    echo "   Verifica tener Android platform-tools en el PATH o copia los archivos manualmente."
    exit 1
fi

# Comprobar dispositivo conectado
echo "-> Verificando conexión de dispositivo..."
DISPOSITIVOS=$(adb devices | grep -v "List of devices" | grep "device$" || true)

if [ -z "$DISPOSITIVOS" ]; then
    echo "⚠️  No se detectó ningún dispositivo conectado con depuración USB habilitada."
    echo "   Conéctalo por cable USB y asegúrate de permitir la depuración."
    exit 1
fi

echo "-> Dispositivo detectado:"
echo "$DISPOSITIVOS"
echo ""

RUTAS_ORIGEN=(
    "/storage/emulated/0/Download"
    "/sdcard/Download"
    "/storage/emulated/0/Android/data/com.example.capture_upload_video/files"
)

PULLED_CANT=0

echo "-> Buscando y extrayendo archivos de resultados..."

for ARCHIVO in "resultados_flutter.csv" "resultados_java.csv"; do
    ENCONTRADO=0
    for RUTA in "${RUTAS_ORIGEN[@]}"; do
        if adb shell "[ -f $RUTA/$ARCHIVO ]" 2>/dev/null; then
            echo "   [OK] Descargando $ARCHIVO desde $RUTA..."
            adb pull "$RUTA/$ARCHIVO" "$DESTINO/$ARCHIVO"
            ENCONTRADO=1
            PULLED_CANT=$((PULLED_CANT + 1))
            break
        fi
    done
    if [ $ENCONTRADO -eq 0 ]; then
        echo "   [INFO] No se encontró $ARCHIVO en el dispositivo."
    fi
done

echo ""
if [ $PULLED_CANT -gt 0 ]; then
    echo "=========================================================="
    echo "✅ Extracción finalizada. Archivos actualizados en: $DESTINO"
    echo "=========================================================="
    echo "Para calcular la energía cuando lo desees, ejecuta por separado:"
    echo "  python3 TestingEnergetico/calcular_energia.py $DESTINO/resultados_flutter.csv $DESTINO/resultados_java.csv --device sm-a225m"
else
    echo "⚠️  No se encontró ningún archivo CSV en las rutas estándar del dispositivo."
fi
