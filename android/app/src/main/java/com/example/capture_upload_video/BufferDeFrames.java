package com.example.capture_upload_video;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;

public class BufferDeFrames {

    private final LinkedBlockingQueue<FrameNativo> colaDeFrames;

    public BufferDeFrames() {
        this.colaDeFrames = new LinkedBlockingQueue<>();
    }

    public void agregarFrame(FrameNativo frame) {
        if (frame != null) {
            colaDeFrames.offer(frame);
        }
    }

    public List<FrameNativo> extraerLote(int tamanoLote) throws InterruptedException {
        List<FrameNativo> lote = new ArrayList<>();
        lote.add(colaDeFrames.take());
        colaDeFrames.drainTo(lote, tamanoLote - 1);
        return lote;
    }

    // Bloquea limpiamente si la cola está vacia hasta que CameraX ponga un frame nuevo
    public FrameNativo extraerSiguiente() throws InterruptedException {
        return colaDeFrames.take();
    }

    public int obtenerTamano() {
        return colaDeFrames.size();
    }

    public void limpiarTodo() {
        FrameNativo frame;
        while ((frame = colaDeFrames.poll()) != null) {
            if (frame.bitmap != null && !frame.bitmap.isRecycled()) {
                frame.bitmap.recycle();
            }
        }
    }
}