package com.photoeditor.engine;

import javafx.scene.image.*;
import javafx.scene.paint.Color;

public class FXImageConverter {

    public static ImageBuffer fromFX(Image image) {

        int width = (int) image.getWidth();
        int height = (int) image.getHeight();

        ImageBuffer buffer = new ImageBuffer(width, height);

        PixelReader reader = image.getPixelReader();

        int index = 0;

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {

                Color color = reader.getColor(x, y);

                buffer.data[index++] = (float) color.getRed();
                buffer.data[index++] = (float) color.getGreen();
                buffer.data[index++] = (float) color.getBlue();
            }
        }

        return buffer;
    }

    public static WritableImage toFX(ImageBuffer buffer) {

        WritableImage image =
                new WritableImage(buffer.width, buffer.height);

        PixelWriter writer = image.getPixelWriter();

        int index = 0;

        for (int y = 0; y < buffer.height; y++) {
            for (int x = 0; x < buffer.width; x++) {

                float r = clamp(buffer.data[index++]);
                float g = clamp(buffer.data[index++]);
                float b = clamp(buffer.data[index++]);

                writer.setColor(x, y,
                        new Color(r, g, b, 1.0));
            }
        }

        return image;
    }

    private static float clamp(float v) {
        return Math.max(0f, Math.min(1f, v));
    }
}