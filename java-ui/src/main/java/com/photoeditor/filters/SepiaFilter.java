package com.photoeditor.filters;

import com.photoeditor.engine.ImageBuffer;

public class SepiaFilter implements ImageFilter {

    @Override
    public void apply(ImageBuffer buffer) {
        for (int i = 0; i < buffer.data.length; i += 3) {
            float r = buffer.data[i];
            float g = buffer.data[i + 1];
            float b = buffer.data[i + 2];

            float tr = clamp((0.393f * r) + (0.769f * g) + (0.189f * b));
            float tg = clamp((0.349f * r) + (0.686f * g) + (0.168f * b));
            float tb = clamp((0.272f * r) + (0.534f * g) + (0.131f * b));

            buffer.data[i] = tr;
            buffer.data[i + 1] = tg;
            buffer.data[i + 2] = tb;
        }
    }

    private float clamp(float v) {
        if (v < 0f) return 0f;
        if (v > 1f) return 1f;
        return v;
    }

    @Override
    public String getName() { return "Sepia"; }
}
