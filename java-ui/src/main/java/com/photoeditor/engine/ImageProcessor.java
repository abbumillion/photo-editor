package com.photoeditor.engine;

public class ImageProcessor {

    public static ImageBuffer apply(
            ImageBuffer input,
            ProcessingParameters params
    ) {

        ImageBuffer output =
                new ImageBuffer(input.width, input.height);

        float exposureMultiplier =
                (float) Math.pow(2, params.exposure);

        for (int i = 0; i < input.data.length; i += 3) {

            float r = input.data[i]     * exposureMultiplier;
            float g = input.data[i + 1] * exposureMultiplier;
            float b = input.data[i + 2] * exposureMultiplier;

            r += params.brightness;
            g += params.brightness;
            b += params.brightness;

            // Apply contrast around 0.5 (assuming linear 0..1 range)
            if (params.contrast != 1.0f) {
                float c = params.contrast;
                r = ((r - 0.5f) * c) + 0.5f;
                g = ((g - 0.5f) * c) + 0.5f;
                b = ((b - 0.5f) * c) + 0.5f;
            }

            // Apply saturation by lerping towards luminance
            if (params.saturation != 1.0f) {
                float gray = 0.299f * r + 0.587f * g + 0.114f * b;
                float s = params.saturation;
                r = gray + (r - gray) * s;
                g = gray + (g - gray) * s;
                b = gray + (b - gray) * s;
            }

            output.data[i]     = r;
            output.data[i + 1] = g;
            output.data[i + 2] = b;
        }

        return output;
    }
}