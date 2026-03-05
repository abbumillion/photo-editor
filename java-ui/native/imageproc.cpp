#include <cmath>
#include <cstdint>

extern "C" {

// process_image operates on an interleaved RGB float buffer (0..1)
// data: pointer to float array length = width*height*3
// width, height: dimensions
// exposure (stops), brightness (add), contrast (mult around 0.5), saturation (mult)
void process_image(float* data, int32_t width, int32_t height,
                   float exposure, float brightness,
                   float contrast, float saturation) {
    const int len = width * height * 3;
    float exposureMultiplier = std::pow(2.0f, exposure);

    for (int i = 0; i < len; i += 3) {
        float r = data[i]     * exposureMultiplier;
        float g = data[i + 1] * exposureMultiplier;
        float b = data[i + 2] * exposureMultiplier;

        r += brightness;
        g += brightness;
        b += brightness;

        if (contrast != 1.0f) {
            float c = contrast;
            r = ((r - 0.5f) * c) + 0.5f;
            g = ((g - 0.5f) * c) + 0.5f;
            b = ((b - 0.5f) * c) + 0.5f;
        }

        if (saturation != 1.0f) {
            float gray = 0.299f * r + 0.587f * g + 0.114f * b;
            float s = saturation;
            r = gray + (r - gray) * s;
            g = gray + (g - gray) * s;
            b = gray + (b - gray) * s;
        }

        // clamp
        data[i]     = r < 0.0f ? 0.0f : (r > 1.0f ? 1.0f : r);
        data[i + 1] = g < 0.0f ? 0.0f : (g > 1.0f ? 1.0f : g);
        data[i + 2] = b < 0.0f ? 0.0f : (b > 1.0f ? 1.0f : b);
    }
}

} // extern "C"
