// The look ChairPlay gives the shared picture (owner, 2026-12-12): darkened to a brightness, a pill (the volume or the
// brightness, drawn by ChairPlay) blended over. frame.cpp keeps the last picture and composes every publish from it.
#ifndef CHAIRPLAY_FRAME_LOOK_H
#define CHAIRPLAY_FRAME_LOOK_H

#include <stdint.h>

#include <vector>

struct CpbLook {
    int brightness = 100;           // percent
    std::vector<uint8_t> pill;      // premultiplied BGRA, w * h * 4; empty for none
    int pill_w = 0, pill_h = 0, pill_x = 0, pill_y = 0;
};

// Whether [look] leaves a picture as it is.
bool cpb_look_plain(const CpbLook& look);

// [src] (packed BGRA rows of [stride] bytes, [width] x [height]) into [dst] (rows of width * 4) under [look].
void cpb_compose(const uint8_t* src, int stride, int width, int height, const CpbLook& look, uint8_t* dst);

#endif
