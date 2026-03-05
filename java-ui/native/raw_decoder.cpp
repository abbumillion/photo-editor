#include <libraw/libraw.h>
#include <cstdio>
#include <cstdlib>
#include <cstring>

int main(int argc, char** argv) {
    if (argc < 3) {
        fprintf(stderr, "usage: rawdecode <input.raw> <output.rgbraw>\n");
        return 2;
    }

    const char* inpath = argv[1];
    const char* outpath = argv[2];

    LibRaw processor;
    int ret = processor.open_file(inpath);
    if (ret != LIBRAW_SUCCESS) {
        fprintf(stderr, "libraw open_file failed: %s\n", libraw_strerror(ret));
        return 3;
    }

    ret = processor.unpack();
    if (ret != LIBRAW_SUCCESS) {
        fprintf(stderr, "libraw unpack failed: %s\n", libraw_strerror(ret));
        return 4;
    }

    // process with default parameters
    ret = processor.dcraw_process();
    if (ret != LIBRAW_SUCCESS) {
        fprintf(stderr, "libraw dcraw_process failed: %s\n", libraw_strerror(ret));
        return 5;
    }

    libraw_processed_image_t* image = processor.dcraw_make_mem_image(nullptr);
    if (!image) {
        fprintf(stderr, "libraw dcraw_make_mem_image failed\n");
        return 6;
    }

    int width = image->width;
    int height = image->height;
    int channels = image->colors; // usually 3

    FILE* f = fopen(outpath, "wb");
    if (!f) {
        fprintf(stderr, "failed to open output file\n");
        LibRaw::dcraw_clear_mem(image);
        return 8;
    }

    // write header: width (4 bytes), height (4 bytes) little-endian
    fwrite(&width, sizeof(int), 1, f);
    fwrite(&height, sizeof(int), 1, f);

    // write RGB8 data (ignore alpha if present)
    if (channels == 3) {
        fwrite(image->data, 1, width * height * 3, f);
    } else if (channels == 4) {
        // drop alpha
        unsigned char* src = (unsigned char*)image->data;
        for (int i = 0; i < width * height; i++) {
            unsigned char r = src[i * 4 + 0];
            unsigned char g = src[i * 4 + 1];
            unsigned char b = src[i * 4 + 2];
            unsigned char out[3] = { r, g, b };
            fwrite(out, 1, 3, f);
        }
    } else {
        // unsupported channel count
        fprintf(stderr, "unsupported channel count: %d\n", channels);
        fclose(f);
        LibRaw::dcraw_clear_mem(image);
        return 9;
    }

    fclose(f);
    LibRaw::dcraw_clear_mem(image);
    processor.recycle();
    return 0;
}
