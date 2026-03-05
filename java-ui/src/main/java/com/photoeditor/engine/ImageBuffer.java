package com.photoeditor.engine;

public class ImageBuffer {

    public final int width;
    public final int height;

    // float HDR buffer: R,G,B interleaved
    public final float[] data;

    public ImageBuffer(int width, int height) {
        this.width = width;
        this.height = height;
        this.data = new float[width * height * 3];
    }
}