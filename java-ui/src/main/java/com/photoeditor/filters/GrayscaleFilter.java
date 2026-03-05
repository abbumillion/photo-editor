package com.photoeditor.filters;

import com.photoeditor.engine.ImageBuffer;

public class GrayscaleFilter implements ImageFilter {

    @Override
    public void apply(ImageBuffer buffer) {
        for (int i = 0; i < buffer.data.length; i += 3) {
            float r = buffer.data[i];
            float g = buffer.data[i + 1];
            float b = buffer.data[i + 2];
            float gray = 0.299f * r + 0.587f * g + 0.114f * b;
            buffer.data[i] = gray;
            buffer.data[i + 1] = gray;
            buffer.data[i + 2] = gray;
        }
    }

    @Override
    public String getName() { return "Grayscale"; }
}
