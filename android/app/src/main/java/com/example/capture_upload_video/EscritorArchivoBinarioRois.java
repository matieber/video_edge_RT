package com.example.capture_upload_video;

import android.util.Log;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Comparator;
import java.util.List;
import java.util.zip.Deflater;
import java.util.zip.GZIPOutputStream;

/**
 * Clase utilitaria encargada de ordenar cronologicamente los frames con ROIs
 * extraidas y escribirlos en un archivo binario Big-Endian comprimido sin perdida
 * (GZIP Nivel 1 - BEST_SPEED) de una sola pasada secuencial al finalizar la sesion de captura.
 *
 * Protocolo binario por frame (dentro del flujo GZIP):
 *   8 bytes  - timestampMs (long, Big-Endian)
 *   Por cada una de las 3 regiones (en orden idRegion 0, 1, 2):
 *     1 byte  - idRegion
 *     2 bytes - coordenadaX (short)
 *     2 bytes - coordenadaY (short)
 *     2 bytes - anchoRegion (short)
 *     2 bytes - altoRegion  (short)
 *     4 bytes - tamanoBytesRgb (int)
 *     N bytes - bytesRgbCrudos (anchoRegion * altoRegion * 3)
 */
public class EscritorArchivoBinarioRois {

    private static final String TAG = "EscritorBinRois";

    /** Tamano del buffer interno de escritura: 64 KB */
    private static final int TAMANO_BUFFER_ESCRITURA = 65536;

    /**
     * Ordena la lista de frames por timestampMs (ascendente) y los escribe
     * en un archivo binario en la ruta indicada.
     *
     * @param listaFrames Lista de frames con ROIs extraidas (puede venir desordenada
     *                    porque los 4 hilos la llenan concurrentemente).
     * @param rutaArchivo Ruta absoluta del archivo binario de salida.
     * @return Cantidad de frames efectivamente escritos al archivo.
     * @throws IOException Si ocurre un error de I/O durante la escritura.
     */
    public static int guardarSesionEnDisco(List<FrameRoisExtraidos> listaFrames,
                                            String rutaArchivo) throws IOException {

        if (listaFrames == null || listaFrames.isEmpty()) {
            Log.w(TAG, "No hay frames para escribir en disco.");
            return 0;
        }

        // Ordenamiento cronologico estricto por timestamp ascendente
        listaFrames.sort(Comparator.comparingLong(f -> f.timestampMs));

        // Asegurar que el directorio padre exista
        File archivo = new File(rutaArchivo);
        File directorioPadre = archivo.getParentFile();
        if (directorioPadre != null && !directorioPadre.exists()) {
            boolean directorioCreado = directorioPadre.mkdirs();
            if (!directorioCreado) {
                Log.w(TAG, "No se pudo crear el directorio: " + directorioPadre.getAbsolutePath());
            }
        }

        int framesEscritos = 0;
        long bytesCrudosTotales = 0;

        // Escritura secuencial comprimida sin perdida (GZIP Nivel 1 - BEST_SPEED) con doble buffer de 64 KB
        try (DataOutputStream salida = new DataOutputStream(
                new BufferedOutputStream(
                        new GZIPOutputStream(
                                new BufferedOutputStream(new FileOutputStream(archivo), TAMANO_BUFFER_ESCRITURA),
                                TAMANO_BUFFER_ESCRITURA) {
                            {
                                this.def.setLevel(Deflater.BEST_SPEED);
                            }
                        },
                        TAMANO_BUFFER_ESCRITURA))) {

            for (FrameRoisExtraidos frame : listaFrames) {
                // Cabecera de frame: timestamp (8 bytes, Big-Endian)
                salida.writeLong(frame.timestampMs);

                // Escribir las 3 regiones en orden de idRegion (0, 1, 2)
                for (RegionExtraida region : frame.regiones) {
                    salida.writeByte(region.idRegion);
                    salida.writeShort(region.coordenadaX);
                    salida.writeShort(region.coordenadaY);
                    salida.writeShort(region.anchoRegion);
                    salida.writeShort(region.altoRegion);
                    salida.writeInt(region.tamanoBytesRgb);
                    salida.write(region.bytesRgbCrudos, 0, region.tamanoBytesRgb);
                }

                bytesCrudosTotales += frame.calcularPesoTotalEnBytes();
                framesEscritos++;
            }

            salida.flush();
        }

        long tamanoArchivoBytes = archivo.length();
        double porcentajeAhorro = (bytesCrudosTotales > 0)
                ? (1.0 - ((double) tamanoArchivoBytes / bytesCrudosTotales)) * 100.0
                : 0.0;
        Log.d(TAG, String.format(
                "Archivo binario GZIP(L1) escrito: %s | frames=%d | crudo=%d KB | comprimido=%d KB (ahorro=%.1f%%)",
                rutaArchivo, framesEscritos, bytesCrudosTotales / 1024, tamanoArchivoBytes / 1024, porcentajeAhorro));

        return framesEscritos;
    }
}
