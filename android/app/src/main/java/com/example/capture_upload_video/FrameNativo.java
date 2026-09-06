package com.example.capture_upload_video;

public class FrameNativo {
    public final byte[] datosNv21;
    public final int ancho;
    public final int alto;
    public final int rotacion;

    public FrameNativo(byte[] datosNv21, int ancho, int alto, int rotacion) {
        this.datosNv21 = datosNv21;
        this.ancho = ancho;
        this.alto = alto;
        this.rotacion = rotacion;
    }
}