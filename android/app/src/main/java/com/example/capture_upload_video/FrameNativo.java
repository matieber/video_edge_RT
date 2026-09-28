package com.example.capture_upload_video;

import android.graphics.Bitmap;

public class FrameNativo {
    public final Bitmap bitmap;
    public final long timestamp;
    public final int rotacion;

    public FrameNativo(Bitmap bitmap, long timestamp, int rotacion) {
        this.bitmap = bitmap;
        this.timestamp = timestamp;
        this.rotacion = rotacion;
    }
}