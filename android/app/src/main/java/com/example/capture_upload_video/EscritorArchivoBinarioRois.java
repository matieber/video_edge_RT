package com.example.capture_upload_video;

import android.util.Log;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;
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
     * Agrupa las metricas resultantes de comprimir y volcar la sesion de ROIs a disco.
     */
    public static class ResultadoEscritura {
        public final int framesEscritos;
        public final long bytesSinCompresion;
        public final long bytesComprimido;
        public final double porcentajeAhorro;
        public final double tiempoCompresionMs;
        public final double tiempoEscrituraDiscoMs;

        public ResultadoEscritura(int framesEscritos,
                                  long bytesSinCompresion,
                                  long bytesComprimido,
                                  double porcentajeAhorro,
                                  double tiempoCompresionMs,
                                  double tiempoEscrituraDiscoMs) {
            this.framesEscritos = framesEscritos;
            this.bytesSinCompresion = bytesSinCompresion;
            this.bytesComprimido = bytesComprimido;
            this.porcentajeAhorro = porcentajeAhorro;
            this.tiempoCompresionMs = tiempoCompresionMs;
            this.tiempoEscrituraDiscoMs = tiempoEscrituraDiscoMs;
        }
    }

    /**
     * Wrapper de OutputStream que cronometra el tiempo real de escritura y cierre en disco.
     */
    private static class DiscoMedidorOutputStream extends FilterOutputStream {
        long tiempoTotalNs = 0;
        private boolean midiendo = false;

        DiscoMedidorOutputStream(OutputStream out) {
            super(out);
        }

        @Override
        public void write(int b) throws IOException {
            if (midiendo) {
                out.write(b);
                return;
            }
            midiendo = true;
            long inicio = System.nanoTime();
            try {
                out.write(b);
            } finally {
                tiempoTotalNs += (System.nanoTime() - inicio);
                midiendo = false;
            }
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            if (midiendo) {
                out.write(b, off, len);
                return;
            }
            midiendo = true;
            long inicio = System.nanoTime();
            try {
                out.write(b, off, len);
            } finally {
                tiempoTotalNs += (System.nanoTime() - inicio);
                midiendo = false;
            }
        }

        @Override
        public void flush() throws IOException {
            if (midiendo) {
                out.flush();
                return;
            }
            midiendo = true;
            long inicio = System.nanoTime();
            try {
                out.flush();
            } finally {
                tiempoTotalNs += (System.nanoTime() - inicio);
                midiendo = false;
            }
        }

        @Override
        public void close() throws IOException {
            if (midiendo) {
                out.close();
                return;
            }
            midiendo = true;
            long inicio = System.nanoTime();
            try {
                out.close();
            } finally {
                tiempoTotalNs += (System.nanoTime() - inicio);
                midiendo = false;
            }
        }
    }

    /**
     * Subclase de GZIPOutputStream (Nivel 1 - BEST_SPEED) que cronometra el tiempo total
     * invertido en la capa de compresion (incluyendo llamadas aguas abajo al stream de disco,
     * las cuales luego se descuentan para obtener el tiempo puro de CPU de GZIP).
     */
    private static class GzipMedidorOutputStream extends GZIPOutputStream {
        long tiempoTotalNs = 0;
        private boolean midiendo = false;

        GzipMedidorOutputStream(OutputStream out, int size) throws IOException {
            super(out, size);
            this.def.setLevel(Deflater.BEST_SPEED);
        }

        @Override
        public void write(int b) throws IOException {
            if (midiendo) {
                super.write(b);
                return;
            }
            midiendo = true;
            long inicio = System.nanoTime();
            try {
                super.write(b);
            } finally {
                tiempoTotalNs += (System.nanoTime() - inicio);
                midiendo = false;
            }
        }

        @Override
        public void write(byte[] buf, int off, int len) throws IOException {
            if (midiendo) {
                super.write(buf, off, len);
                return;
            }
            midiendo = true;
            long inicio = System.nanoTime();
            try {
                super.write(buf, off, len);
            } finally {
                tiempoTotalNs += (System.nanoTime() - inicio);
                midiendo = false;
            }
        }

        @Override
        public void flush() throws IOException {
            if (midiendo) {
                super.flush();
                return;
            }
            midiendo = true;
            long inicio = System.nanoTime();
            try {
                super.flush();
            } finally {
                tiempoTotalNs += (System.nanoTime() - inicio);
                midiendo = false;
            }
        }

        @Override
        public void finish() throws IOException {
            if (midiendo) {
                super.finish();
                return;
            }
            midiendo = true;
            long inicio = System.nanoTime();
            try {
                super.finish();
            } finally {
                tiempoTotalNs += (System.nanoTime() - inicio);
                midiendo = false;
            }
        }

        @Override
        public void close() throws IOException {
            if (midiendo) {
                super.close();
                return;
            }
            midiendo = true;
            long inicio = System.nanoTime();
            try {
                super.close();
            } finally {
                tiempoTotalNs += (System.nanoTime() - inicio);
                midiendo = false;
            }
        }
    }

    /**
     * Ordena la lista de frames por timestampMs (ascendente) y los escribe
     * en un archivo binario en la ruta indicada.
     *
     * @param listaFrames Lista de frames con ROIs extraidas (puede venir desordenada
     *                    porque los 4 hilos la llenan concurrentemente).
     * @param rutaArchivo Ruta absoluta del archivo binario de salida.
     * @return ResultadoEscritura con cantidad de frames, tamanos, ahorro y tiempos desglosados.
     * @throws IOException Si ocurre un error de I/O durante la escritura.
     */
    public static ResultadoEscritura guardarSesionEnDisco(List<FrameRoisExtraidos> listaFrames,
                                                          String rutaArchivo) throws IOException {

        if (listaFrames == null || listaFrames.isEmpty()) {
            Log.w(TAG, "No hay frames para escribir en disco.");
            return new ResultadoEscritura(0, 0, 0, 0.0, 0.0, 0.0);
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

        long inicioAperturaNs = System.nanoTime();
        DiscoMedidorOutputStream discoMedidor = null;
        GzipMedidorOutputStream gzipMedidor = null;
        long tiempoDiscoAntesDeGzipNs = 0;

        // Escritura secuencial comprimida sin perdida (GZIP Nivel 1 - BEST_SPEED) con doble buffer de 64 KB
        try (FileOutputStream fileOut = new FileOutputStream(archivo)) {
            long tiempoAperturaDiscoNs = System.nanoTime() - inicioAperturaNs;
            discoMedidor = new DiscoMedidorOutputStream(
                    new BufferedOutputStream(fileOut, TAMANO_BUFFER_ESCRITURA));
            discoMedidor.tiempoTotalNs += tiempoAperturaDiscoNs;

            try (GzipMedidorOutputStream gzipStream = new GzipMedidorOutputStream(
                    discoMedidor, TAMANO_BUFFER_ESCRITURA)) {
                gzipMedidor = gzipStream;
                tiempoDiscoAntesDeGzipNs = discoMedidor.tiempoTotalNs;

                try (DataOutputStream salida = new DataOutputStream(
                        new BufferedOutputStream(gzipStream, TAMANO_BUFFER_ESCRITURA))) {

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
            }
        }

        long tiempoDiscoDuranteGzipNs = discoMedidor.tiempoTotalNs - tiempoDiscoAntesDeGzipNs;
        long tiempoCompresionPuroNs = Math.max(0L, gzipMedidor.tiempoTotalNs - tiempoDiscoDuranteGzipNs);

        double tiempoCompresionMs = tiempoCompresionPuroNs / 1_000_000.0;
        double tiempoEscrituraDiscoMs = discoMedidor.tiempoTotalNs / 1_000_000.0;

        long tamanoArchivoBytes = archivo.length();
        double porcentajeAhorro = (bytesCrudosTotales > 0)
                ? (1.0 - ((double) tamanoArchivoBytes / bytesCrudosTotales)) * 100.0
                : 0.0;
        Log.d(TAG, String.format(
                "Archivo binario GZIP(L1) escrito: %s | frames=%d | crudo=%.2f MB | comprimido=%.2f MB (ahorro=%.2f%%) | tComp=%.2f ms | tDisco=%.2f ms",
                rutaArchivo, framesEscritos,
                bytesCrudosTotales / (1024.0 * 1024.0),
                tamanoArchivoBytes / (1024.0 * 1024.0),
                porcentajeAhorro,
                tiempoCompresionMs,
                tiempoEscrituraDiscoMs));

        return new ResultadoEscritura(
                framesEscritos,
                bytesCrudosTotales,
                tamanoArchivoBytes,
                porcentajeAhorro,
                tiempoCompresionMs,
                tiempoEscrituraDiscoMs);
    }
}
