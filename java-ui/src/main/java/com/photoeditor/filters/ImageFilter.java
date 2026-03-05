package com.photoeditor.filters;

import com.photoeditor.engine.ImageBuffer;

public interface ImageFilter {
    // Apply filter in-place to buffer
    void apply(ImageBuffer buffer);

    String getName();
}
