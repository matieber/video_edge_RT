package com.example.capture_upload_video;

/**
 * Agrupa las 3 regiones de interes (ROIs) extraidas de un frame facial,
 * junto con su timestamp original.
 *
 * El peso total en bytes para escritura binaria se calcula como:
 * 8 (long timestamp) + SUM(13 bytes cabecera + tamanoBytesRgb) por cada region.
 *
 * Cabecera por region (13 bytes):
 *   1 byte  idRegion
 *   2 bytes coordenadaX
 *   2 bytes coordenadaY
 *   2 bytes anchoRegion
 *   2 bytes altoRegion
 *   4 bytes tamanoBytesRgb
 */
public class FrameRoisExtraidos {

    /** Timestamp del frame original en milisegundos */
    public final long timestampMs;

    /** Array de las 3 regiones extraidas: Frente, Mejilla Izq, Mejilla Der */
    public final RegionExtraida[] regiones;

    /** Cantidad fija de bytes que ocupa la cabecera de cada region en el archivo binario */
    private static final int BYTES_CABECERA_POR_REGION = 13;

    /** Cantidad fija de bytes que ocupa el timestamp en el archivo binario */
    private static final int BYTES_TIMESTAMP = 8;

    public FrameRoisExtraidos(long timestampMs, RegionExtraida[] regiones) {
        this.timestampMs = timestampMs;
        this.regiones = regiones;
    }

    /**
     * Calcula el peso total que ocupara este frame en el archivo binario.
     * Formula: 8 (timestamp) + para cada region (13 cabecera + tamanoBytesRgb).
     */
    public int calcularPesoTotalEnBytes() {
        int pesoTotal = BYTES_TIMESTAMP;
        for (RegionExtraida region : regiones) {
            pesoTotal += BYTES_CABECERA_POR_REGION + region.tamanoBytesRgb;
        }
        return pesoTotal;
    }
}
