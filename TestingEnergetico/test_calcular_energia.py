#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Tests unitarios y de integración para calcular_energia.py
Fase 4 (Tarea 4.1) — Entorno de Pruebas Energéticas
"""

import unittest
import os
import sys
import tempfile
from pathlib import Path

BASE_DIR = Path(__file__).resolve().parent
if str(BASE_DIR) not in sys.path:
    sys.path.insert(0, str(BASE_DIR))

from calcular_energia import (
    calcular_wse_joules,
    calcular_stats,
    leer_y_analizar_csv,
    DEVICE_PRESETS,
)
MUESTRAS_DIR = BASE_DIR / "muestras_ejemplo"


class TestCalculoEnergia(unittest.TestCase):

    def test_formula_matematica_wse_joules(self):
        """Verifica la fórmula exacta: (drops * mAh * 0.01) * voltage * 3.6"""
        # Caso Flutter spec: 12% caída, 5000 mAh, 3.85 V
        res_flut = calcular_wse_joules(12.0, 5000.0, 3.85)
        self.assertAlmostEqual(res_flut, 8316.0, places=3)

        # Caso Java spec: 9% caída, 5000 mAh, 3.85 V
        res_java = calcular_wse_joules(9.0, 5000.0, 3.85)
        self.assertAlmostEqual(res_java, 6237.0, places=3)

        # Caso Samsung Galaxy A22 (SM-A225M/N): 12% caída, 5000 mAh, 3.86 V
        res_a22 = calcular_wse_joules(12.0, 5000.0, 3.86)
        esperado_a22 = (12.0 * 5000.0 * 0.01) * 3.86 * 3.6  # 8337.6 J
        self.assertAlmostEqual(res_a22, esperado_a22, places=3)
        self.assertIn("a22", DEVICE_PRESETS)
        self.assertEqual(DEVICE_PRESETS["a22"]["mah"], 5000.0)
        self.assertEqual(DEVICE_PRESETS["a22"]["voltage"], 3.86)

    def test_calcular_stats(self):
        """Verifica cálculo de media, suma, min, max y std."""
        vals = [10.0, 20.0, 30.0]
        stats = calcular_stats(vals)
        self.assertEqual(stats["total"], 60.0)
        self.assertEqual(stats["media"], 20.0)
        self.assertEqual(stats["min"], 10.0)
        self.assertEqual(stats["max"], 30.0)
        self.assertAlmostEqual(stats["std"], 8.1649, places=3)

    def test_leer_csv_flutter_muestra(self):
        """Lee el CSV de ejemplo de Flutter y valida todos los campos calculados."""
        csv_path = MUESTRAS_DIR / "ejemplo_flutter.csv"
        self.assertTrue(csv_path.exists(), f"No existe {csv_path}")

        res = leer_y_analizar_csv(str(csv_path), batt_mah=5000.0, batt_voltage=3.85)

        self.assertEqual(res["num_iteraciones"], 32)
        b = res["parametros_bateria"]
        self.assertEqual(b["batt_start"], 100)
        self.assertEqual(b["batt_end"], 88)
        self.assertEqual(b["batt_level_drops"], 12)

        e = res["energia"]
        self.assertAlmostEqual(e["wse_joules"], 8316.0, places=2)
        self.assertAlmostEqual(e["wse_wh"], 8316.0 / 3600.0, places=3)

        # T_grab promedio debe ser ~60s
        t = res["tiempos"]
        self.assertAlmostEqual(t["t_grab"]["media"], 60.002, places=2)

        # Rotación de 4 videos (8 iteraciones cada uno)
        self.assertEqual(len(res["por_video"]), 4)
        for vid in ["V1", "V2", "V3", "V4"]:
            self.assertIn(vid, res["por_video"])
            self.assertEqual(res["por_video"][vid]["iteraciones"], 8)

    def test_leer_csv_java_muestra(self):
        """Lee el CSV de ejemplo de Java y valida métricas (T_grab=0, WSE=6237 J)."""
        csv_path = MUESTRAS_DIR / "ejemplo_java.csv"
        self.assertTrue(csv_path.exists(), f"No existe {csv_path}")

        res = leer_y_analizar_csv(str(csv_path), batt_mah=5000.0, batt_voltage=3.85)

        self.assertEqual(res["num_iteraciones"], 32)
        b = res["parametros_bateria"]
        self.assertEqual(b["batt_start"], 100)
        self.assertEqual(b["batt_end"], 91)
        self.assertEqual(b["batt_level_drops"], 9)

        e = res["energia"]
        self.assertAlmostEqual(e["wse_joules"], 6237.0, places=2)

        # En Java T_grab_s es 0.000 siempre según spec
        t = res["tiempos"]
        self.assertEqual(t["t_grab"]["total"], 0.0)

        # Transferencia es mucho menor (envía ROI binario vs video completo)
        self.assertLess(t["t_transf"]["media"], 1.0)

    def test_comparativa_valores(self):
        """Compara Flutter vs Java verificando el ahorro energético de Java."""
        res_flut = leer_y_analizar_csv(str(MUESTRAS_DIR / "ejemplo_flutter.csv"), 5000.0, 3.85)
        res_java = leer_y_analizar_csv(str(MUESTRAS_DIR / "ejemplo_java.csv"), 5000.0, 3.85)

        wse_flut = res_flut["energia"]["wse_joules"]
        wse_java = res_java["energia"]["wse_joules"]

        delta = wse_java - wse_flut
        self.assertAlmostEqual(delta, -2079.0, places=1)
        self.assertAlmostEqual((delta / wse_flut) * 100, -25.0, places=1)

    def test_tam_transf_mb_metricas(self):
        """Valida la lectura y cálculo de throughput cuando tam_transf_mb está presente."""
        csv_path = BASE_DIR / "resultados_flutter.csv"
        if csv_path.exists():
            res = leer_y_analizar_csv(str(csv_path), 5000.0, 3.86)
            tr = res.get("transferencia_red", {})
            self.assertTrue(tr.get("disponible"))
            self.assertAlmostEqual(tr["tam_transf_prom_mb"], 88.58, places=2)
            self.assertGreater(tr["vel_media_mbs"], 0.0)
            self.assertGreater(tr["vel_media_mbps"], 0.0)

    def test_csv_faltan_columnas(self):
        """Valida que un CSV con columnas faltantes lance ValueError explícito."""
        with tempfile.NamedTemporaryFile("w", delete=False, suffix=".csv") as tmp:
            tmp.write("iteracion,video_id,T_grab_s\n1,V1,60.0\n")
            tmp_path = tmp.name

        try:
            with self.assertRaises(ValueError):
                leer_y_analizar_csv(tmp_path, 5000.0, 3.85)
        finally:
            os.remove(tmp_path)


if __name__ == "__main__":
    unittest.main()
