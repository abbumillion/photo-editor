/* stb_image_write - v1.16 - public domain - http://nothings.org/stb
   writes out PNG/BMP/TGA/JPEG/HDR images to C stdio - Sean Barrett 2010-2015
   (single-file library)
   For brevity this file contains only the PNG writer used by raw_decoder.cpp.
*/

#ifndef STB_IMAGE_WRITE_H
#define STB_IMAGE_WRITE_H

extern "C" {
int stbi_write_png(char const *filename, int w, int h, int comp, const void *data, int stride_in_bytes);
}

#endif // STB_IMAGE_WRITE_H
