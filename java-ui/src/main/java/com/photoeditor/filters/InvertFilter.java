package com.photoeditor.filters;

import com.photoeditor.engine.ImageBuffer;

public class InvertFilter implements ImageFilter {

    @Override
    public void apply(ImageBuffer buffer) {
        for (int i = 0; i < buffer.data.length; i++) {
            buffer.data[i] = 1.0f - buffer.data[i];
        }
    }

    @Override
    public String getName() { return "Invert"; }
}
