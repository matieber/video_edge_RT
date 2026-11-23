#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Script de Post-Procesamiento y Cálculo de Consumo Energético (WSE_Joules)
Entorno de Pruebas: Edge AI Video Processing (Flutter vs Java-MediaPipe)
Referencia: TestingEnergetico/spec_entorno_pruebas.md (Sección 5.3)

Fórmula:
    WSE_Joules = (battLevelDrops * battMAh * 0.01) * battVoltage * 3.6

Donde:
    - battLevelDrops: Caída porcentual registrada al final de la prueba (batt_start - batt_end)
    - battMAh: Capacidad nominal de la batería en mAh (según fabricante)
    - 0.01: Factor algebraico porcentaje -> proporción
    - battVoltage: Voltaje nominal operativo de la batería en Voltios (V)
    - 3.6: Conversión de mAh a Coulombs (1 mAh = 3.6 C)
"""

import sys
import os
import csv
import math
import json
import argparse
from pathlib import Path
from typing import Dict, List, Any, Optional, Tuple

# Presets de dispositivos comunes (capacidad mAh, voltaje nominal V)
DEVICE_PRESETS = {
    "a22": {"name": "Samsung Galaxy A22 (SM-A225M/N)", "mah": 5000.0, "voltage": 3.86, "bateria": "EB-BA315ABY (4860-5000mAh)"},
    "motog9play": {"name": "Motorola Moto G9 Play (XT2083)", "mah": 5000.0, "voltage": 3.85, "bateria": "JK50 (4850-5000mAh)"},
    "a145g": {"name": "Samsung Galaxy A14 5G (SM-A146M/B)", "mah": 5000.0, "voltage": 3.85, "bateria": "EB-BA146ABY (4900-5000mAh)"},
    "a30": {"name": "Samsung Galaxy A30 (SM-A305G/F)", "mah": 4000.0, "voltage": 3.85, "bateria": "EB-BA505ABU (3900-4000mAh)"},
}

DEVICE_ALIASES = {
    # Samsung Galaxy A22
    "a22": "a22",
    "sm-a225m": "a22",
    "sm-a225n": "a22",
    "sm-a225f": "a22",
    "a225m": "a22",
    "a225n": "a22",
    "galaxy-a22": "a22",
    "galaxy_a22": "a22",
    "galaxya22": "a22",
    # Motorola Moto G9 Play
    "motog9play": "motog9play",
    "moto_g9_play": "motog9play",
    "moto-g9-play": "motog9play",
    "g9play": "motog9play",
    "g9_play": "motog9play",
    "g9-play": "motog9play",
    "xt2083": "motog9play",
    # Samsung Galaxy A14 5G
    "a145g": "a145g",
    "a14_5g": "a145g",
    "a14-5g": "a145g",
    "a14": "a145g",
    "sm-a146m": "a145g",
    "sm-a146b": "a145g",
    "a146m": "a145g",
    "galaxy-a14-5g": "a145g",
    "galaxy_a14_5g": "a145g",
    # Samsung Galaxy A30
    "a30": "a30",
    "sm-a305g": "a30",
    "sm-a305f": "a30",
    "a305g": "a30",
    "a305f": "a30",
    "galaxy-a30": "a30",
    "galaxy_a30": "a30",
    "galaxya30": "a30",
}

REQUIRED_COLUMNS = [
    "iteracion",
    "video_id",
    "T_grab_s",
    "T_proc_s",
    "T_transf_s",
    "T_iter_s",
    "frames_proc",
    "fps",
    "batt_start",
    "batt_end",
    "battLevelDrops"
]


def calcular_wse_joules(batt_level_drops: float, batt_mah: float, batt_voltage: float) -> float:
    """
    Calcula WSE_Joules según Sección 5.3:
    WSE_Joules = (battLevelDrops * battMAh * 0.01) * battVoltage * 3.6
    """
    return (batt_level_drops * batt_mah * 0.01) * batt_voltage * 3.6


def calcular_stats(valores: List[float]) -> Dict[str, float]:
    """Calcula suma, media, desviación estándar, min y max."""
    if not valores:
        return {"total": 0.0, "media": 0.0, "std": 0.0, "min": 0.0, "max": 0.0}
    n = len(valores)
    total = sum(valores)
    media = total / n
    varianza = sum((x - media) ** 2 for x in valores) / (n if n > 1 else 1)
    std = math.sqrt(varianza)
    return {
        "total": total,
        "media": media,
        "std": std,
        "min": min(valores),
        "max": max(valores)
    }


def leer_y_analizar_csv(
    ruta_csv: str,
    batt_mah: float,
    batt_voltage: float,
    etiqueta: Optional[str] = None
) -> Dict[str, Any]:
    """
    Lee un archivo CSV con las especificaciones de resultados_flutter.csv o resultados_java.csv
    y calcula todas las métricas temporales y energéticas.
    """
    path = Path(ruta_csv)
    if not path.is_file():
        raise FileNotFoundError(f"No se encontró el archivo CSV: {ruta_csv}")

    filas = []
    with open(path, "r", encoding="utf-8-sig") as f:
        reader = csv.DictReader(f)
        columnas_archivo = reader.fieldnames or []
        faltantes = [col for col in REQUIRED_COLUMNS if col not in columnas_archivo]
        if faltantes:
            raise ValueError(
                f"El archivo {ruta_csv} no tiene las columnas requeridas: {faltantes}\n"
                f"Columnas encontradas: {columnas_archivo}"
            )
        for num_linea, r in enumerate(reader, start=2):
            filas.append(r)

    if not filas:
        raise ValueError(f"El archivo {ruta_csv} está vacío o no contiene filas de datos.")

    num_iteraciones = len(filas)

    # Identificar tecnología si no fue provista
    if not etiqueta:
        nombre_lower = path.name.lower()
        if "flutter" in nombre_lower:
            etiqueta = "Flutter / Dart (IA Diferida)"
        elif "java" in nombre_lower:
            etiqueta = "Java-MediaPipe (En Vivo)"
        else:
            etiqueta = path.stem

    # Extraer valores numéricos
    t_grab_list: List[float] = []
    t_proc_list: List[float] = []
    t_transf_list: List[float] = []
    t_iter_list: List[float] = []
    frames_list: List[int] = []
    fps_list: List[float] = []
    videos_list: List[str] = []

    # Detección de columnas de tamaño y velocidad transferidos (opcional / retrocompatible)
    col_tam_transf = next((c for c in ["tam_transf_mb", "tam_transf", "size_mb", "tamano_mb"] if c in columnas_archivo), None)
    col_vel_transf = next((c for c in ["vel_transf_mb", "vel_transf_mbs", "vel_transf"] if c in columnas_archivo), None)
    tiene_tam_transf = col_tam_transf is not None
    tam_transf_list: List[float] = []
    vel_transf_mbs_list: List[float] = []

    batt_start_val: Optional[int] = None
    batt_end_val: Optional[int] = None
    batt_drops_val: Optional[int] = None

    por_video: Dict[str, Dict[str, List[float]]] = {}

    for idx, f in enumerate(filas):
        k = int(f["iteracion"])
        vid = f["video_id"].strip()
        videos_list.append(vid)

        t_grab = float(f["T_grab_s"])
        t_proc = float(f["T_proc_s"])
        t_transf = float(f["T_transf_s"])
        t_iter = float(f["T_iter_s"])
        frames = int(float(f["frames_proc"]))
        fps = float(f["fps"])

        t_grab_list.append(t_grab)
        t_proc_list.append(t_proc)
        t_transf_list.append(t_transf)
        t_iter_list.append(t_iter)
        frames_list.append(frames)
        fps_list.append(fps)

        if tiene_tam_transf and col_tam_transf:
            tam_val = float(f[col_tam_transf])
            tam_transf_list.append(tam_val)
            if col_vel_transf and f.get(col_vel_transf) not in (None, "", "-"):
                v_mbs = float(f[col_vel_transf])
            else:
                v_mbs = (tam_val / t_transf) if t_transf > 0 else 0.0
            vel_transf_mbs_list.append(v_mbs)

        if vid not in por_video:
            por_video[vid] = {"t_proc": [], "t_transf": [], "fps": []}
            if tiene_tam_transf:
                por_video[vid]["tam_transf"] = []
                por_video[vid]["vel_mbs"] = []

        por_video[vid]["t_proc"].append(t_proc)
        por_video[vid]["t_transf"].append(t_transf)
        por_video[vid]["fps"].append(fps)
        if tiene_tam_transf and col_tam_transf:
            tam_val = float(f[col_tam_transf])
            por_video[vid]["tam_transf"].append(tam_val)
            if col_vel_transf and f.get(col_vel_transf) not in (None, "", "-"):
                v_mbs = float(f[col_vel_transf])
            else:
                v_mbs = (tam_val / t_transf) if t_transf > 0 else 0.0
            por_video[vid]["vel_mbs"].append(v_mbs)

        # Leer valores de batería
        if batt_start_val is None and f["batt_start"] not in ("", "-"):
            try:
                batt_start_val = int(f["batt_start"])
            except ValueError:
                pass

        # La última fila o cualquier fila con batt_end / battLevelDrops
        if f["batt_end"] not in ("", "-"):
            try:
                batt_end_val = int(f["batt_end"])
            except ValueError:
                pass

        if f["battLevelDrops"] not in ("", "-"):
            try:
                batt_drops_val = int(f["battLevelDrops"])
            except ValueError:
                pass

    # Si battLevelDrops no estaba explícito pero tenemos batt_start y batt_end
    if batt_drops_val is None:
        if batt_start_val is not None and batt_end_val is not None:
            batt_drops_val = batt_start_val - batt_end_val
        else:
            batt_drops_val = 0

    if batt_start_val is None:
        batt_start_val = 100
    if batt_end_val is None:
        batt_end_val = batt_start_val - batt_drops_val

    # Cálculos estadísticos
    stats_grab = calcular_stats(t_grab_list)
    stats_proc = calcular_stats(t_proc_list)
    stats_transf = calcular_stats(t_transf_list)
    stats_iter = calcular_stats(t_iter_list)
    stats_fps = calcular_stats(fps_list)
    total_frames = sum(frames_list)

    tiempo_total_s = stats_iter["total"]

    # Porcentajes de tiempo por fase
    pct_grab = (stats_grab["total"] / tiempo_total_s * 100) if tiempo_total_s > 0 else 0
    pct_proc = (stats_proc["total"] / tiempo_total_s * 100) if tiempo_total_s > 0 else 0
    pct_transf = (stats_transf["total"] / tiempo_total_s * 100) if tiempo_total_s > 0 else 0

    # CÁLCULO ENERGÉTICO (Sección 5.3)
    wse_joules = calcular_wse_joules(batt_drops_val, batt_mah, batt_voltage)
    wse_wh = wse_joules / 3600.0  # 1 Wh = 3600 Joules
    potencia_promedio_w = (wse_joules / tiempo_total_s) if tiempo_total_s > 0 else 0.0
    joules_por_iter = (wse_joules / num_iteraciones) if num_iteraciones > 0 else 0.0
    mj_por_frame = (wse_joules / total_frames * 1000.0) if total_frames > 0 else 0.0
    fps_efectivo_global = (total_frames / stats_proc["total"]) if stats_proc["total"] > 0 else 0.0

    # Stats por video
    stats_por_video = {}
    for vid, datos in sorted(por_video.items()):
        vdict = {
            "iteraciones": len(datos["t_proc"]),
            "t_proc_prom": sum(datos["t_proc"]) / len(datos["t_proc"]),
            "t_transf_prom": sum(datos["t_transf"]) / len(datos["t_transf"]),
            "fps_prom": sum(datos["fps"]) / len(datos["fps"]),
        }
        if tiene_tam_transf and "tam_transf" in datos and datos["tam_transf"]:
            vdict["tam_transf_prom"] = sum(datos["tam_transf"]) / len(datos["tam_transf"])
            vdict["vel_mbs_prom"] = sum(datos["vel_mbs"]) / len(datos["vel_mbs"])
            vdict["vel_mbps_prom"] = vdict["vel_mbs_prom"] * 8.0
        stats_por_video[vid] = vdict

    # Métricas de transferencia de red (si se cuenta con tamaño en MB)
    if tiene_tam_transf and tam_transf_list:
        stats_tam = calcular_stats(tam_transf_list)
        vel_media_mbs = (stats_tam["total"] / stats_transf["total"]) if stats_transf["total"] > 0 else 0.0
        vel_media_mbps = vel_media_mbs * 8.0
        transferencia_red = {
            "disponible": True,
            "tam_transf_total_mb": round(stats_tam["total"], 2),
            "tam_transf_prom_mb": round(stats_tam["media"], 2),
            "tam_transf_stats": stats_tam,
            "vel_media_mbs": round(vel_media_mbs, 2),
            "vel_media_mbps": round(vel_media_mbps, 2),
        }
    else:
        transferencia_red = {
            "disponible": False,
            "tam_transf_total_mb": 0.0,
            "tam_transf_prom_mb": 0.0,
            "vel_media_mbs": 0.0,
            "vel_media_mbps": 0.0,
        }

    return {
        "archivo": str(path),
        "etiqueta": etiqueta,
        "num_iteraciones": num_iteraciones,
        "parametros_bateria": {
            "batt_mah": batt_mah,
            "batt_voltage": batt_voltage,
            "batt_start": batt_start_val,
            "batt_end": batt_end_val,
            "batt_level_drops": batt_drops_val,
        },
        "energia": {
            "wse_joules": round(wse_joules, 3),
            "wse_wh": round(wse_wh, 4),
            "potencia_promedio_w": round(potencia_promedio_w, 3),
            "potencia_promedio_mw": round(potencia_promedio_w * 1000.0, 1),
            "joules_por_iteracion": round(joules_por_iter, 3),
            "mj_por_frame": round(mj_por_frame, 3),
        },
        "transferencia_red": transferencia_red,
        "tiempos": {
            "tiempo_total_s": round(tiempo_total_s, 3),
            "tiempo_total_min": round(tiempo_total_s / 60.0, 2),
            "t_grab": stats_grab,
            "t_proc": stats_proc,
            "t_transf": stats_transf,
            "t_iter": stats_iter,
            "distribucion_porcentual": {
                "pct_grab": round(pct_grab, 2),
                "pct_proc": round(pct_proc, 2),
                "pct_transf": round(pct_transf, 2),
            }
        },
        "rendimiento": {
            "total_frames": total_frames,
            "fps_promedio_iter": round(stats_fps["media"], 2),
            "fps_efectivo_global": round(fps_efectivo_global, 2),
            "fps_stats": stats_fps,
        },
        "por_video": stats_por_video,
    }


def imprimir_resumen_individual(res: Dict[str, Any]) -> None:
    """Imprime en consola el resumen de una corrida individual."""
    b = res["parametros_bateria"]
    e = res["energia"]
    t = res["tiempos"]
    r = res["rendimiento"]
    d = t["distribucion_porcentual"]

    print("\n" + "=" * 78)
    print(f" RESULTADOS ENERGÉTICOS Y TEMPORALES: {res['etiqueta']}")
    print("=" * 78)
    print(f" Archivo:       {res['archivo']}")
    print(f" Iteraciones:   {res['num_iteraciones']} iteraciones analizadas")
    print("-" * 78)

    print(" 🔋 BALANCE DE BATERÍA Y ENERGÍA:")
    print(f"   • Capacidad batería:      {b['batt_mah']:.0f} mAh  |  Voltaje: {b['batt_voltage']:.2f} V")
    print(f"   • Nivel batería inicial:  {b['batt_start']} %")
    print(f"   • Nivel batería final:    {b['batt_end']} %")
    print(f"   • Caída porcentual:       {b['batt_level_drops']} % (battLevelDrops)")
    print(f"   • ENERGÍA TOTAL (WSE):    {e['wse_joules']:.2f} Joules  ({e['wse_wh']:.3f} Wh)")
    print(f"   • Potencia promedio:      {e['potencia_promedio_w']:.3f} W  ({e['potencia_promedio_mw']:.0f} mW)")
    print(f"   • Energía por iteración:  {e['joules_por_iteracion']:.2f} J/iter")
    print(f"   • Energía por frame:      {e['mj_por_frame']:.2f} mJ/frame")
    print("-" * 78)

    print(" ⏱️  MÉTRICAS TEMPORALES (segundos):")
    print(f"   • Tiempo total prueba:    {t['tiempo_total_s']:.2f} s ({t['tiempo_total_min']:.2f} min)")
    print(f"   • T_grab (grabación):     prom {t['t_grab']['media']:7.3f}s | total {t['t_grab']['total']:8.2f}s  ({d['pct_grab']:5.1f}%)")
    print(f"   • T_proc (procesamiento): prom {t['t_proc']['media']:7.3f}s | total {t['t_proc']['total']:8.2f}s  ({d['pct_proc']:5.1f}%)")
    print(f"   • T_transf (red HTTP):    prom {t['t_transf']['media']:7.3f}s | total {t['t_transf']['total']:8.2f}s  ({d['pct_transf']:5.1f}%)")
    print(f"   • T_iter (ciclo completo):prom {t['t_iter']['media']:7.3f}s (min: {t['t_iter']['min']:.3f}s, max: {t['t_iter']['max']:.3f}s)")
    print("-" * 78)

    tr = res.get("transferencia_red", {})
    if tr.get("disponible"):
        print(" 📶 TRANSFERENCIA DE RED (Payload y Rendimiento):")
        print(f"   • Tamaño por iteración:  prom {tr['tam_transf_prom_mb']:.2f} MB | total {tr['tam_transf_total_mb']:.2f} MB")
        print(f"   • Velocidad media subida: {tr['vel_media_mbs']:.2f} MB/s  ({tr['vel_media_mbps']:.2f} Mbps)")
        print("-" * 78)

    print(" ⚡ RENDIMIENTO (Throughput):")
    print(f"   • Frames totales:         {r['total_frames']} frames")
    print(f"   • FPS promedio:           {r['fps_promedio_iter']:.2f} FPS")
    print(f"   • FPS efectivo global:    {r['fps_efectivo_global']:.2f} FPS")
    print("-" * 78)

    print(" 📹 DESGLOSE POR VIDEO (Variabilidad de Muestra):")
    if tr.get("disponible"):
        print(f"   {'Video':<6} | {'Iter':<4} | {'T_proc prom':<12} | {'T_transf prom':<13} | {'Tamaño':<9} | {'Vel Red':<11} | {'FPS':<6}")
        print("   " + "-" * 74)
        for vid, datos in res["por_video"].items():
            print(f"   {vid:<6} | {datos['iteraciones']:<4} | {datos['t_proc_prom']:<10.3f} s | {datos['t_transf_prom']:<11.3f} s | {datos.get('tam_transf_prom', 0.0):<6.2f} MB | {datos.get('vel_mbs_prom', 0.0):<6.2f} MB/s | {datos['fps_prom']:<6.2f}")
    else:
        print(f"   {'Video':<8} | {'Iter':<6} | {'T_proc prom':<13} | {'T_transf prom':<15} | {'FPS prom':<10}")
        print("   " + "-" * 60)
        for vid, datos in res["por_video"].items():
            print(f"   {vid:<8} | {datos['iteraciones']:<6} | {datos['t_proc_prom']:<11.3f} s | {datos['t_transf_prom']:<13.3f} s | {datos['fps_prom']:<8.2f}")
    print("=" * 78 + "\n")


def imprimir_comparativa(res_flut: Dict[str, Any], res_java: Dict[str, Any]) -> None:
    """Imprime una tabla comparativa exhaustiva entre Flutter y Java."""
    ef = res_flut["energia"]
    ej = res_java["energia"]
    tf = res_flut["tiempos"]
    tj = res_java["tiempos"]
    rf = res_flut["rendimiento"]
    rj = res_java["rendimiento"]
    bf = res_flut["parametros_bateria"]
    bj = res_java["parametros_bateria"]

    # Diferencias relativas (Java vs Flutter: cuánto ahorra o difiere Java respecto a Flutter)
    delta_wse = ej["wse_joules"] - ef["wse_joules"]
    pct_wse = ((ej["wse_joules"] - ef["wse_joules"]) / ef["wse_joules"] * 100) if ef["wse_joules"] > 0 else 0

    delta_tiempo = tj["tiempo_total_s"] - tf["tiempo_total_s"]
    pct_tiempo = ((tj["tiempo_total_s"] - tf["tiempo_total_s"]) / tf["tiempo_total_s"] * 100) if tf["tiempo_total_s"] > 0 else 0

    delta_transf = tj["t_transf"]["total"] - tf["t_transf"]["total"]
    pct_transf = ((tj["t_transf"]["total"] - tf["t_transf"]["total"]) / tf["t_transf"]["total"] * 100) if tf["t_transf"]["total"] > 0 else 0

    delta_proc = tj["t_proc"]["total"] - tf["t_proc"]["total"]
    pct_proc = ((tj["t_proc"]["total"] - tf["t_proc"]["total"]) / tf["t_proc"]["total"] * 100) if tf["t_proc"]["total"] > 0 else 0

    print("\n" + "=" * 86)
    print(" 📊 TABLA COMPARATIVA: FLUTTER (IA DIFERIDA) vs JAVA-MEDIAPIPE (EN VIVO)")
    print("=" * 86)
    header = f" {'Métrica':<32} | {'Flutter / Dart':<16} | {'Java-MediaPipe':<16} | {'Diferencia (Java vs Flut)':<20}"
    print(header)
    print(" " + "-" * 84)

    filas_comp = [
        ("Iteraciones", f"{res_flut['num_iteraciones']}", f"{res_java['num_iteraciones']}", "-"),
        ("Batería consumida (%)", f"{bf['batt_level_drops']} %", f"{bj['batt_level_drops']} %", f"{bj['batt_level_drops'] - bf['batt_level_drops']:+d} %"),
        ("ENERGÍA TOTAL (WSE Joules)", f"{ef['wse_joules']:.2f} J", f"{ej['wse_joules']:.2f} J", f"{delta_wse:+.2f} J ({pct_wse:+.1f}%)"),
        ("Energía Total (Wh)", f"{ef['wse_wh']:.3f} Wh", f"{ej['wse_wh']:.3f} Wh", f"{ej['wse_wh'] - ef['wse_wh']:+.3f} Wh"),
        ("Potencia Promedio (W)", f"{ef['potencia_promedio_w']:.3f} W", f"{ej['potencia_promedio_w']:.3f} W", f"{ej['potencia_promedio_w'] - ef['potencia_promedio_w']:+.3f} W"),
        ("Energía por Iteración (J/iter)", f"{ef['joules_por_iteracion']:.2f} J", f"{ej['joules_por_iteracion']:.2f} J", f"{ej['joules_por_iteracion'] - ef['joules_por_iteracion']:+.2f} J"),
        ("Energía por Frame (mJ/frame)", f"{ef['mj_por_frame']:.2f} mJ", f"{ej['mj_por_frame']:.2f} mJ", f"{ej['mj_por_frame'] - ef['mj_por_frame']:+.2f} mJ"),
        ("Tiempo Total Corrida (s)", f"{tf['tiempo_total_s']:.2f} s", f"{tj['tiempo_total_s']:.2f} s", f"{delta_tiempo:+.2f} s ({pct_tiempo:+.1f}%)"),
        ("Tiempo Total Corrida (min)", f"{tf['tiempo_total_min']:.2f} min", f"{tj['tiempo_total_min']:.2f} min", f"{tj['tiempo_total_min'] - tf['tiempo_total_min']:+.2f} min"),
        ("T_grab Promedio (s)", f"{tf['t_grab']['media']:.3f} s", f"{tj['t_grab']['media']:.3f} s", f"{tj['t_grab']['media'] - tf['t_grab']['media']:+.3f} s"),
        ("T_proc Promedio (s)", f"{tf['t_proc']['media']:.3f} s", f"{tj['t_proc']['media']:.3f} s", f"{tj['t_proc']['media'] - tf['t_proc']['media']:+.3f} s ({pct_proc:+.1f}%)"),
        ("T_transf Promedio (s)", f"{tf['t_transf']['media']:.3f} s", f"{tj['t_transf']['media']:.3f} s", f"{tj['t_transf']['media'] - tf['t_transf']['media']:+.3f} s ({pct_transf:+.1f}%)"),
        ("T_iter Promedio (s)", f"{tf['t_iter']['media']:.3f} s", f"{tj['t_iter']['media']:.3f} s", f"{tj['t_iter']['media'] - tf['t_iter']['media']:+.3f} s"),
        ("FPS Promedio", f"{rf['fps_promedio_iter']:.2f}", f"{rj['fps_promedio_iter']:.2f}", f"{rj['fps_promedio_iter'] - rf['fps_promedio_iter']:+.2f}"),
        ("Frames Totales Procesados", f"{rf['total_frames']}", f"{rj['total_frames']}", f"{rj['total_frames'] - rf['total_frames']:+d}"),
    ]

    tr_f = res_flut.get("transferencia_red", {})
    tr_j = res_java.get("transferencia_red", {})
    if tr_f.get("disponible") and tr_j.get("disponible"):
        delta_tam = tr_j["tam_transf_prom_mb"] - tr_f["tam_transf_prom_mb"]
        pct_tam = (delta_tam / tr_f["tam_transf_prom_mb"] * 100) if tr_f["tam_transf_prom_mb"] > 0 else 0
        delta_vel = tr_j["vel_media_mbs"] - tr_f["vel_media_mbs"]
        delta_mbps = tr_j["vel_media_mbps"] - tr_f["vel_media_mbps"]
        filas_comp.extend([
            ("Tamaño Payload Prom (MB)", f"{tr_f['tam_transf_prom_mb']:.2f} MB", f"{tr_j['tam_transf_prom_mb']:.2f} MB", f"{delta_tam:+.2f} MB ({pct_tam:+.1f}%)"),
            ("Tamaño Total Transferido (MB)", f"{tr_f['tam_transf_total_mb']:.2f} MB", f"{tr_j['tam_transf_total_mb']:.2f} MB", f"{tr_j['tam_transf_total_mb'] - tr_f['tam_transf_total_mb']:+.2f} MB"),
            ("Velocidad de Red (MB/s)", f"{tr_f['vel_media_mbs']:.2f} MB/s", f"{tr_j['vel_media_mbs']:.2f} MB/s", f"{delta_vel:+.2f} MB/s"),
            ("Velocidad de Red (Mbps)", f"{tr_f['vel_media_mbps']:.2f} Mbps", f"{tr_j['vel_media_mbps']:.2f} Mbps", f"{delta_mbps:+.2f} Mbps"),
        ])

    for label, vf, vj, diff in filas_comp:
        print(f" {label:<32} | {vf:<16} | {vj:<16} | {diff:<20}")
    print("=" * 86)

    # Conclusiones automatizadas
    print("\n 💡 CONCLUSIONES CLAVE DEL ANÁLISIS:")
    if delta_wse < 0:
        ahorro_pct = abs(pct_wse)
        print(f"   • Ahorro Energético: Java-MediaPipe consumió {abs(delta_wse):.2f} Joules MENOS que Flutter ({ahorro_pct:.1f}% de reducción energética).")
    elif delta_wse > 0:
        print(f"   • Ahorro Energético: Flutter consumió {delta_wse:.2f} Joules MENOS que Java-MediaPipe ({abs(pct_wse):.1f}% de reducción energética).")
    else:
        print("   • Ahorro Energético: Ambas tecnologías consumieron la misma energía.")

    if tr_f.get("disponible") and tr_j.get("disponible"):
        print(f"   • Transferencia de Red: Java subió un payload mayor en formato binario crudo ({tr_j['tam_transf_prom_mb']:.2f} MB vs {tr_f['tam_transf_prom_mb']:.2f} MB de Flutter).")
        print(f"   • Velocidad de Red: Java alcanzó {tr_j['vel_media_mbs']:.2f} MB/s ({tr_j['vel_media_mbps']:.2f} Mbps) vs {tr_f['vel_media_mbs']:.2f} MB/s ({tr_f['vel_media_mbps']:.2f} Mbps) de Flutter.")
    elif abs(pct_transf) > 50:
        factor_transf = tf['t_transf']['total'] / (tj['t_transf']['total'] if tj['t_transf']['total'] > 0 else 0.001)
        print(f"   • Reducción de Red: La transferencia de sesion_roi.bin (Java) fue ~{factor_transf:.1f}x más rápida que el envío del video .mp4 (Flutter).")

    print(f"   • Eficiencia por Frame: Flutter consumió {ef['mj_por_frame']:.2f} mJ/frame vs Java {ej['mj_por_frame']:.2f} mJ/frame.")
    print("=" * 86 + "\n")


def generar_markdown_report(
    res_list: List[Dict[str, Any]],
    ruta_salida: str,
    comp: Optional[Tuple[Dict[str, Any], Dict[str, Any]]] = None
) -> None:
    """Genera un reporte detallado en formato Markdown."""
    lines = [
        "# Reporte de Rendimiento y Consumo Energético (WSE)",
        "",
        "> Generado automáticamente por `calcular_energia.py` según la especificación técnica de Edge AI Video Processing.",
        "",
        "## 1. Parámetros de Medición",
        "",
        "| Parámetro | Valor | Descripción |",
        "| --- | --- | --- |",
        f"| Capacidad Batería | {res_list[0]['parametros_bateria']['batt_mah']:.0f} mAh | Capacidad nominal según fabricante |",
        f"| Voltaje Nominal | {res_list[0]['parametros_bateria']['batt_voltage']:.2f} V | Tensión nominal operativa |",
        r"| Fórmula de Energía | $WSE = (\Delta\% \times \text{mAh} \times 0.01) \times V \times 3.6$ | Fórmula Sección 5.3 |",
        "",
    ]

    for res in res_list:
        b = res["parametros_bateria"]
        e = res["energia"]
        t = res["tiempos"]
        r = res["rendimiento"]
        d = t["distribucion_porcentual"]
        tr = res.get("transferencia_red", {})

        sec_lines = [
            f"## 2. Resultados: {res['etiqueta']}",
            "",
            f"- **Archivo CSV:** `{res['archivo']}`",
            f"- **Iteraciones:** {res['num_iteraciones']}",
            f"- **Batería Inicial / Final:** {b['batt_start']}% $\\rightarrow$ {b['batt_end']}% (Caída: **{b['batt_level_drops']}%**)",
            f"- **Energía Total Consumida ($WSE_{{Joules}}$):** **{e['wse_joules']:.2f} J** ({e['wse_wh']:.3f} Wh)",
            f"- **Potencia Promedio:** {e['potencia_promedio_w']:.3f} W ({e['potencia_promedio_mw']:.0f} mW)",
            f"- **Energía por Iteración:** {e['joules_por_iteracion']:.2f} J/iter",
            f"- **Energía por Frame:** {e['mj_por_frame']:.2f} mJ/frame",
            f"- **Tiempo Total:** {t['tiempo_total_s']:.2f} s ({t['tiempo_total_min']:.2f} min)",
            "",
            "### Desglose Temporal y Throughput",
            "",
            "| Etapa | Tiempo Promedio (s) | Tiempo Total (s) | % del Tiempo Total |",
            "| --- | ---: | ---: | ---: |",
            f"| Grabación ($T_{{grab}}$) | {t['t_grab']['media']:.3f} s | {t['t_grab']['total']:.2f} s | {d['pct_grab']:.1f}% |",
            f"| Procesamiento ($T_{{proc}}$) | {t['t_proc']['media']:.3f} s | {t['t_proc']['total']:.2f} s | {d['pct_proc']:.1f}% |",
            f"| Transferencia Red ($T_{{transf}}$) | {t['t_transf']['media']:.3f} s | {t['t_transf']['total']:.2f} s | {d['pct_transf']:.1f}% |",
            f"| **Iteración Completa ($T_{{iter}}$)** | **{t['t_iter']['media']:.3f} s** | **{t['tiempo_total_s']:.2f} s** | **100.0%** |",
            "",
            f"- **FPS Promedio:** {r['fps_promedio_iter']:.2f} FPS (Total frames: {r['total_frames']})",
        ]

        if tr.get("disponible"):
            sec_lines.extend([
                f"- **Tamaño Promedio Transferido:** {tr['tam_transf_prom_mb']:.2f} MB (Total: {tr['tam_transf_total_mb']:.2f} MB)",
                f"- **Velocidad de Transferencia Media:** {tr['vel_media_mbs']:.2f} MB/s ({tr['vel_media_mbps']:.2f} Mbps)",
            ])

        sec_lines.extend([
            "",
            "### Métricas por Video de Entrada",
            "",
        ])

        if tr.get("disponible"):
            sec_lines.append("| Video | Iteraciones | $T_{proc}$ Prom (s) | $T_{transf}$ Prom (s) | Tamaño Prom (MB) | Vel Red (MB/s) | FPS Prom |")
            sec_lines.append("| --- | ---: | ---: | ---: | ---: | ---: | ---: |")
            for vid, vdata in res["por_video"].items():
                sec_lines.append(f"| {vid} | {vdata['iteraciones']} | {vdata['t_proc_prom']:.3f} s | {vdata['t_transf_prom']:.3f} s | {vdata.get('tam_transf_prom', 0.0):.2f} MB | {vdata.get('vel_mbs_prom', 0.0):.2f} MB/s | {vdata['fps_prom']:.2f} |")
        else:
            sec_lines.append("| Video | Iteraciones | $T_{proc}$ Prom (s) | $T_{transf}$ Prom (s) | FPS Prom |")
            sec_lines.append("| --- | ---: | ---: | ---: | ---: |")
            for vid, vdata in res["por_video"].items():
                sec_lines.append(f"| {vid} | {vdata['iteraciones']} | {vdata['t_proc_prom']:.3f} s | {vdata['t_transf_prom']:.3f} s | {vdata['fps_prom']:.2f} |")
        sec_lines.append("")

        lines.extend(sec_lines)

    if comp:
        rf, rj = comp
        ef = rf["energia"]
        ej = rj["energia"]
        tf = rf["tiempos"]
        tj = rj["tiempos"]
        bf = rf["parametros_bateria"]
        bj = rj["parametros_bateria"]
        tr_f = rf.get("transferencia_red", {})
        tr_j = rj.get("transferencia_red", {})

        delta_wse = ej["wse_joules"] - ef["wse_joules"]
        pct_wse = ((ej["wse_joules"] - ef["wse_joules"]) / ef["wse_joules"] * 100) if ef["wse_joules"] > 0 else 0

        comp_lines = [
            "## 3. Comparativa: Flutter vs Java-MediaPipe",
            "",
            "| Métrica | Flutter / Dart | Java-MediaPipe | Diferencia (Java vs Flut) |",
            "| --- | ---: | ---: | ---: |",
            f"| Batería consumida | {bf['batt_level_drops']}% | {bj['batt_level_drops']}% | {bj['batt_level_drops'] - bf['batt_level_drops']:+d}% |",
            f"| **Energía Total ($WSE_{{Joules}}$)** | **{ef['wse_joules']:.2f} J** | **{ej['wse_joules']:.2f} J** | **{delta_wse:+.2f} J ({pct_wse:+.1f}%)** |",
            f"| Energía Total (Wh) | {ef['wse_wh']:.3f} Wh | {ej['wse_wh']:.3f} Wh | {ej['wse_wh'] - ef['wse_wh']:+.3f} Wh |",
            f"| Potencia Promedio (W) | {ef['potencia_promedio_w']:.3f} W | {ej['potencia_promedio_w']:.3f} W | {ej['potencia_promedio_w'] - ef['potencia_promedio_w']:+.3f} W |",
            f"| Energía por Frame | {ef['mj_por_frame']:.2f} mJ | {ej['mj_por_frame']:.2f} mJ | {ej['mj_por_frame'] - ef['mj_por_frame']:+.2f} mJ |",
            f"| Tiempo Total | {tf['tiempo_total_s']:.2f} s | {tj['tiempo_total_s']:.2f} s | {tj['tiempo_total_s'] - tf['tiempo_total_s']:+.2f} s |",
            f"| $T_{{proc}}$ Promedio | {tf['t_proc']['media']:.3f} s | {tj['t_proc']['media']:.3f} s | {tj['t_proc']['media'] - tf['t_proc']['media']:+.3f} s |",
            f"| $T_{{transf}}$ Promedio | {tf['t_transf']['media']:.3f} s | {tj['t_transf']['media']:.3f} s | {tj['t_transf']['media'] - tf['t_transf']['media']:+.3f} s |",
            f"| FPS Promedio | {rf['rendimiento']['fps_promedio_iter']:.2f} | {rj['rendimiento']['fps_promedio_iter']:.2f} | {rj['rendimiento']['fps_promedio_iter'] - rf['rendimiento']['fps_promedio_iter']:+.2f} |",
        ]

        if tr_f.get("disponible") and tr_j.get("disponible"):
            delta_tam = tr_j["tam_transf_prom_mb"] - tr_f["tam_transf_prom_mb"]
            pct_tam = (delta_tam / tr_f["tam_transf_prom_mb"] * 100) if tr_f["tam_transf_prom_mb"] > 0 else 0
            delta_vel = tr_j["vel_media_mbs"] - tr_f["vel_media_mbs"]
            comp_lines.extend([
                f"| **Tamaño Payload Promedio** | **{tr_f['tam_transf_prom_mb']:.2f} MB** | **{tr_j['tam_transf_prom_mb']:.2f} MB** | **{delta_tam:+.2f} MB ({pct_tam:+.1f}%)** |",
                f"| Tamaño Total Transferido | {tr_f['tam_transf_total_mb']:.2f} MB | {tr_j['tam_transf_total_mb']:.2f} MB | {tr_j['tam_transf_total_mb'] - tr_f['tam_transf_total_mb']:+.2f} MB |",
                f"| **Velocidad de Red (MB/s)** | **{tr_f['vel_media_mbs']:.2f} MB/s** | **{tr_j['vel_media_mbs']:.2f} MB/s** | **{delta_vel:+.2f} MB/s** |",
                f"| Velocidad de Red (Mbps) | {tr_f['vel_media_mbps']:.2f} Mbps | {tr_j['vel_media_mbps']:.2f} Mbps | {tr_j['vel_media_mbps'] - tr_f['vel_media_mbps']:+.2f} Mbps |",
            ])

        comp_lines.extend([
            "",
            "### Conclusiones",
            "",
            f"- **Consumo Energético:** Java-MediaPipe presenta un consumo de {ej['wse_joules']:.2f} J frente a {ef['wse_joules']:.2f} J de Flutter ({pct_wse:+.1f}%).",
        ])

        if tr_f.get("disponible") and tr_j.get("disponible"):
            delta_tam = tr_j["tam_transf_prom_mb"] - tr_f["tam_transf_prom_mb"]
            pct_tam = (delta_tam / tr_f["tam_transf_prom_mb"] * 100) if tr_f["tam_transf_prom_mb"] > 0 else 0
            comp_lines.append(
                f"- **Transferencia de Red y Payload:** Java transmite un payload mayor en formato binario crudo ({tr_j['tam_transf_prom_mb']:.2f} MB vs {tr_f['tam_transf_prom_mb']:.2f} MB de Flutter, {pct_tam:+.1f}%), alcanzando una tasa promedio de {tr_j['vel_media_mbs']:.2f} MB/s ({tr_j['vel_media_mbps']:.2f} Mbps) frente a {tr_f['vel_media_mbs']:.2f} MB/s ({tr_f['vel_media_mbps']:.2f} Mbps) de Flutter. Esto aclara que el tiempo de red responde estrictamente a la mayor cantidad de información cruda transmitida por las ROIs y no a una degradación del enlace."
            )
        else:
            comp_lines.append(f"- **Transferencia de Red:** Java transmite `sesion_roi.bin` en ~{tj['t_transf']['media']:.3f} s vs `video.mp4` en Flutter en ~{tf['t_transf']['media']:.3f} s.")

        comp_lines.append("")
        lines.extend(comp_lines)

    with open(ruta_salida, "w", encoding="utf-8") as f_out:
        f_out.write("\n".join(lines))
    print(f" [OK] Reporte Markdown guardado en: {ruta_salida}")


def main():
    parser = argparse.ArgumentParser(
        description="Cálculo de Consumo Energético (WSE_Joules) y Rendimiento para Edge AI Video Processing.",
        epilog="Ejemplos:\n"
               "  python3 calcular_energia.py resultados_flutter.csv\n"
               "  python3 calcular_energia.py resultados_flutter.csv resultados_java.csv --device a22\n"
               "  python3 calcular_energia.py --flutter res_flut.csv --java res_java.csv --mah 5000 --voltage 3.85\n"
               "  python3 calcular_energia.py resultados_flutter_A145G.csv resultados_java_A145G.csv --device a145g --markdown reporte_A145G.md",
        formatter_class=argparse.RawDescriptionHelpFormatter
    )

    parser.add_argument(
        "archivos",
        nargs="*",
        help="Uno o dos archivos CSV a procesar (ej: resultados_flutter.csv [resultados_java.csv])."
    )
    parser.add_argument(
        "--flutter", "-f",
        dest="csv_flutter",
        default=None,
        help="Ruta específica al CSV de la versión Flutter."
    )
    parser.add_argument(
        "--java", "-j",
        dest="csv_java",
        default=None,
        help="Ruta específica al CSV de la versión Java-MediaPipe."
    )
    parser.add_argument(
        "--mah",
        type=float,
        default=None,
        help="Capacidad nominal de la batería en mAh (por defecto: 5000 mAh o preset)."
    )
    parser.add_argument(
        "--voltage", "-v",
        type=float,
        default=None,
        help="Voltaje nominal operativo de la batería en Voltios (por defecto: 3.85 V o preset)."
    )
    parser.add_argument(
        "--device", "-d",
        default=None,
        help="Preset de smartphone para batería y voltaje (a22, motog9play, a145g, a30)."
    )
    parser.add_argument(
        "--list-devices", "-l",
        action="store_true",
        help="Muestra la lista de todos los presets de smartphones disponibles y sus especificaciones."
    )
    parser.add_argument(
        "--markdown", "--md",
        dest="md_out",
        default=None,
        help="Ruta de archivo para guardar el reporte en Markdown."
    )
    parser.add_argument(
        "--json",
        dest="json_out",
        default=None,
        help="Ruta de archivo para exportar todas las métricas en JSON."
    )

    args = parser.parse_args()

    if args.list_devices:
        print("\n" + "=" * 86)
        print(" PRESETS DE DISPOSITIVOS DISPONIBLES (Batería y Voltaje)")
        print("=" * 86)
        print(f" {'ID Preset':<12} | {'Modelo':<34} | {'Capacidad':<10} | {'Voltaje':<8} | {'Modelo Batería'}")
        print(" " + "-" * 84)
        for k, v in DEVICE_PRESETS.items():
            bat = v.get("bateria", "-")
            print(f" {k:<12} | {v['name']:<34} | {v['mah']:>4.0f} mAh   | {v['voltage']:>4.2f} V   | {bat}")
        print("=" * 86)
        print(" Aliases soportados:")
        print("   • Samsung Galaxy A22:    a22, sm-a225m, sm-a225n, a225m, galaxy_a22")
        print("   • Motorola Moto G9 Play: motog9play, moto_g9_play, g9play, xt2083")
        print("   • Samsung Galaxy A14 5G: a145g, a14_5g, a14-5g, a14, sm-a146m")
        print("   • Samsung Galaxy A30:    a30, sm-a305g, sm-a305f, a305g, galaxy_a30")
        print("\n Uso: python3 calcular_energia.py <archivos.csv> --device <ID Preset>")
        print(" Ejemplo: python3 calcular_energia.py resultados_flutter.csv resultados_java.csv --device a22\n")
        sys.exit(0)

    # Resolver capacidad y voltaje
    mah_final = 5000.0
    voltage_final = 3.85

    if args.device:
        dev_key = args.device.lower().strip()
        target_preset = DEVICE_ALIASES.get(dev_key, dev_key)
        if target_preset not in DEVICE_PRESETS:
            print(f" [ERROR] Preset de dispositivo desconocido: '{args.device}'.", file=sys.stderr)
            print(f" Presets válidos: {', '.join(DEVICE_PRESETS.keys())}", file=sys.stderr)
            print(" Consulta la lista completa con: python3 calcular_energia.py --list-devices", file=sys.stderr)
            sys.exit(1)
        preset = DEVICE_PRESETS[target_preset]
        mah_final = preset["mah"]
        voltage_final = preset["voltage"]
        bat_info = f" (Batería: {preset.get('bateria', '-')})" if "bateria" in preset else ""
        print(f" [INFO] Usando preset '{target_preset}' ({preset['name']}): {mah_final} mAh, {voltage_final} V{bat_info}")

    if args.mah is not None:
        mah_final = args.mah
    if args.voltage is not None:
        voltage_final = args.voltage

    # Resolver rutas de CSV
    rutas_csv: List[Tuple[str, Optional[str]]] = []

    if args.csv_flutter:
        rutas_csv.append((args.csv_flutter, "Flutter / Dart (IA Diferida)"))
    if args.csv_java:
        rutas_csv.append((args.csv_java, "Java-MediaPipe (En Vivo)"))

    for a in args.archivos:
        rutas_csv.append((a, None))

    if not rutas_csv:
        # Si no se pasó ningún archivo, buscar automáticamente si existen en el directorio actual o muestras
        ejemplos = [
            ("resultados_flutter.csv", "Flutter / Dart (IA Diferida)"),
            ("resultados_java.csv", "Java-MediaPipe (En Vivo)"),
            ("TestingEnergetico/muestras_ejemplo/ejemplo_flutter.csv", "Flutter / Dart (Muestra Ejemplo)"),
            ("TestingEnergetico/muestras_ejemplo/ejemplo_java.csv", "Java-MediaPipe (Muestra Ejemplo)"),
        ]
        encontrados = [(p, tag) for p, tag in ejemplos if os.path.exists(p)]
        if encontrados:
            print(" [INFO] No se indicaron archivos. Se detectaron automáticamente los siguientes:")
            for p, _ in encontrados:
                print(f"   -> {p}")
            rutas_csv = encontrados
        else:
            parser.print_help()
            sys.exit(1)

    # Procesar cada CSV
    resultados: List[Dict[str, Any]] = []
    for ruta, etiqueta in rutas_csv:
        try:
            res = leer_y_analizar_csv(ruta, mah_final, voltage_final, etiqueta)
            resultados.append(res)
            imprimir_resumen_individual(res)
        except Exception as ex:
            print(f" [ERROR] Error al procesar {ruta}: {ex}", file=sys.stderr)

    if not resultados:
        sys.exit(1)

    # Si hay 2 resultados y uno es Flutter y otro Java, imprimir comparativa
    comp_tuple = None
    if len(resultados) == 2:
        r1, r2 = resultados[0], resultados[1]
        if "flutter" in r1["archivo"].lower() or "flutter" in r1["etiqueta"].lower():
            comp_tuple = (r1, r2)
        elif "flutter" in r2["archivo"].lower() or "flutter" in r2["etiqueta"].lower():
            comp_tuple = (r2, r1)
        else:
            comp_tuple = (r1, r2)
        imprimir_comparativa(comp_tuple[0], comp_tuple[1])

    # Exportar Markdown si se solicitó
    if args.md_out:
        generar_markdown_report(resultados, args.md_out, comp=comp_tuple)

    # Exportar JSON si se solicitó
    if args.json_out:
        with open(args.json_out, "w", encoding="utf-8") as f_json:
            json.dump(resultados, f_json, indent=2, ensure_ascii=False)
        print(f" [OK] Métricas JSON guardadas en: {args.json_out}")


if __name__ == "__main__":
    main()
