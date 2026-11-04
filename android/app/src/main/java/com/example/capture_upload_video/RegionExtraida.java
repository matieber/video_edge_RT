package com.example.capture_upload_video;

/**
 * Representa una region de interes (ROI) extraida de un frame facial.
 * Contiene las coordenadas del rectangulo, sus dimensiones y los bytes RGB crudos
 * sin comprimir en formato [R, G, B, R, G, B, ...].
 */
public class RegionExtraida {

    /** Identificador de la region: 0 = Frente, 1 = Mejilla Izquierda, 2 = Mejilla Derecha */
    public final byte idRegion;

    /** Coordenada X (columna) del vertice superior izquierdo del rectangulo */
    public final short coordenadaX;

    /** Coordenada Y (fila) del vertice superior izquierdo del rectangulo */
    public final short coordenadaY;

    /** Ancho del rectangulo en pixeles */
    public final short anchoRegion;

    /** Alto del rectangulo en pixeles */
    public final short altoRegion;

    /** Tamano total del array bytesRgbCrudos (anchoRegion * altoRegion * 3) */
    public final int tamanoBytesRgb;

    /** Datos RGB crudos sin comprimir: [R, G, B, R, G, B, ...] */
    public final byte[] bytesRgbCrudos;

    public RegionExtraida(byte idRegion,
                          short coordenadaX, short coordenadaY,
                          short anchoRegion, short altoRegion,
                          byte[] bytesRgbCrudos) {
        this.idRegion = idRegion;
        this.coordenadaX = coordenadaX;
        this.coordenadaY = coordenadaY;
        this.anchoRegion = anchoRegion;
        this.altoRegion = altoRegion;
        this.bytesRgbCrudos = bytesRgbCrudos;
        this.tamanoBytesRgb = bytesRgbCrudos.length;
    }
}
