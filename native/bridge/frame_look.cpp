// The shared picture's look (frame_look.h): the brightness scales B, G and R (alpha kept), then the pill goes over as
// premultiplied alpha does, dst = pill + dst * (255 - pill alpha) / 255, clipped to the picture.
#include "frame_look.h"

#include <string.h>

bool cpb_look_plain(const CpbLook& look) { return look.brightness >= 100 && look.pill.empty(); }

void cpb_compose(const uint8_t* src, int stride, int width, int height, const CpbLook& look, uint8_t* dst) {
    const unsigned scale = look.brightness >= 100 ? 256 : (unsigned)(look.brightness < 0 ? 0 : look.brightness) * 256 / 100;
    for (int y = 0; y < height; y++) {
        const uint8_t* s = src + (size_t)y * stride;
        uint8_t* d = dst + (size_t)y * width * 4;
        if (scale == 256) {
            memcpy(d, s, (size_t)width * 4);
            continue;
        }
        for (int x = 0; x < width * 4; x += 4) {
            d[x] = (uint8_t)(s[x] * scale >> 8);
            d[x + 1] = (uint8_t)(s[x + 1] * scale >> 8);
            d[x + 2] = (uint8_t)(s[x + 2] * scale >> 8);
            d[x + 3] = s[x + 3];
        }
    }
    if (look.pill.empty()) return;
    for (int py = 0; py < look.pill_h; py++) {
        const int y = look.pill_y + py;
        if (y < 0 || y >= height) continue;
        const uint8_t* p = look.pill.data() + (size_t)py * look.pill_w * 4;
        uint8_t* d = dst + (size_t)y * width * 4;
        for (int px = 0; px < look.pill_w; px++) {
            const int x = look.pill_x + px;
            if (x < 0 || x >= width) continue;
            const uint8_t* c = p + px * 4;
            const unsigned keep = 255 - c[3];
            uint8_t* o = d + x * 4;
            for (int i = 0; i < 3; i++) o[i] = (uint8_t)(c[i] + (o[i] * keep + 127) / 255);
        }
    }
}
