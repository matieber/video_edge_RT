#!/usr/bin/env bash
set -e

DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$DIR"

mkdir -p test_samples
echo "=== CONTENIDO VIDEO ITERACION 1 ===" > test_samples/video1.mp4
echo "=== CONTENIDO VIDEO ITERACION 2 (DEBE SOBRESCRIBIR) ===" > test_samples/video2.mp4
echo "DATOS_BINARIOS_ROI_ITERACION_1" > test_samples/roi1.bin
echo "DATOS_BINARIOS_ROI_ITERACION_2_SOBRESCRITOS" > test_samples/roi2.bin

echo "1. Enviando Video 1 (V1.mp4)..."
curl -s -w " -> HTTP %{http_code}\n" -X POST --data-binary @test_samples/video1.mp4 -H "X-Filename: V1.mp4" http://127.0.0.1:8080/upload

echo "2. Enviando Video 2 (V2.mp4)..."
curl -s -w " -> HTTP %{http_code}\n" -X POST --data-binary @test_samples/video2.mp4 -H "X-Filename: V2.mp4" http://127.0.0.1:8080/upload

echo "3. Enviando ROI 1 (sesion_roi.bin)..."
curl -s -w " -> HTTP %{http_code}\n" -X POST --data-binary @test_samples/roi1.bin -H "X-Filename: sesion_roi.bin" http://127.0.0.1:8080/upload

echo "4. Enviando ROI 2 (sesion_roi.bin)..."
curl -s -w " -> HTTP %{http_code}\n" -X POST --data-binary @test_samples/roi2.bin -H "X-Filename: sesion_roi.bin" http://127.0.0.1:8080/upload

echo ""
echo "=== Verificando archivos en uploads/ ==="
ls -lh uploads/

echo ""
echo "=== Contenido de uploads/ultimo_video_recibido.mp4 ==="
cat uploads/ultimo_video_recibido.mp4

echo ""
echo "=== Contenido de uploads/ultimo_sesion_roi.bin ==="
cat uploads/ultimo_sesion_roi.bin
