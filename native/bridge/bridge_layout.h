/* Byte layouts of the ChairPlay game bridge files (version 1), little-endian.
   Local\ChairPlay.Bridge.v1 is written by ChairPlay; Local\ChairPlay.Telemetry.v1 by a game's source.
   Over 300 lines: one file an app copies whole, with a check of every field's place. */
#ifndef CHAIRPLAY_BRIDGE_LAYOUT_H
#define CHAIRPLAY_BRIDGE_LAYOUT_H

#include <assert.h>
#include <stddef.h>
#include <stdint.h>

#define CPB_FILE_SIZE 256u
/* The telemetry file: the first 256 bytes as in every version, then the displays' safe areas and the AltScreen's. */
#define CPB_TELEMETRY_SIZE 512u
#define CPB_STATUS_MAGIC 0x52425043u
#define CPB_TELEMETRY_MAGIC 0x54435043u
#define CPB_VERSION 1u
#define CPB_DXGI_FORMAT_B8G8R8A8_UNORM 87u

#define CPB_TELEMETRY_RPM 1u
#define CPB_TELEMETRY_GEAR 2u
#define CPB_TELEMETRY_PAUSED 4u
#define CPB_TELEMETRY_REDLINE 8u
#define CPB_TELEMETRY_THROTTLE 16u
#define CPB_TELEMETRY_BRAKE 32u
#define CPB_TELEMETRY_STEER 64u
#define CPB_TELEMETRY_TOP_SPEED 128u
#define CPB_TELEMETRY_POSITION 256u
#define CPB_TELEMETRY_CONTROLS 512u
#define CPB_TELEMETRY_DISPLAY 1024u
#define CPB_TELEMETRY_THEME 2048u
#define CPB_TELEMETRY_DARK 4096u
#define CPB_TELEMETRY_TOUCH 8192u
/* speed (and the gauges' inputs) given without a place: the gauges follow the game, the GPS car stays */
#define CPB_TELEMETRY_GAUGES 16384u
/* profile is given: ChairPlay uses that input profile's bindings while the app sends it */
#define CPB_TELEMETRY_PROFILE 32768u
/* the car is switched on, for its music: as it turns on, ChairPlay plays the iPhone's music if it isn't playing */
#define CPB_TELEMETRY_PLAY 65536u
/* the player's head: head_x to head_up_z, for the music in headphones */
#define CPB_TELEMETRY_HEAD 131072u
/* the cab's box: cab_left to cab_high_step, past whose sides the head is in the street */
#define CPB_TELEMETRY_CAB 262144u
/* the cab's screen is off, the car switched off, or the app's window is not in front: ChairPlay lets no key of the app's profile act */
#define CPB_TELEMETRY_SCREEN_OFF 524288u
/* the car's speakers: speaker_left and speaker_right, without which the head changes nothing */
#define CPB_TELEMETRY_SPEAKERS 1048576u
/* the app has a screen of its own for the car's display, which cpb_status.screen can turn to */
#define CPB_TELEMETRY_APP_SCREEN 2097152u

/* cpb_telemetry.buttons: held while set. The first seven hold CarPlay's knob, the rest act as they turn on. */
#define CPB_BUTTON_LEFT 1u
#define CPB_BUTTON_RIGHT 2u
#define CPB_BUTTON_UP 4u
#define CPB_BUTTON_DOWN 8u
#define CPB_BUTTON_SELECT 16u
#define CPB_BUTTON_BACK 32u
#define CPB_BUTTON_HOME 64u
#define CPB_BUTTON_MUTE 128u
#define CPB_BUTTON_PREVIOUS 256u
#define CPB_BUTTON_PLAY_PAUSE 512u
#define CPB_BUTTON_NEXT 1024u
#define CPB_BUTTON_ANSWER 2048u
#define CPB_BUTTON_END_CALL 4096u
#define CPB_BUTTON_SIRI 8192u
#define CPB_BUTTON_CARPLAY 16384u
#define CPB_BUTTON_CAR 32768u
#define CPB_BUTTON_APP 65536u

/* cpb_telemetry.display_options, read in a record of 144 bytes or more: bit 0 the driver side, bits 1-2 the dock,
   bit 3 rounded corners (without it the game says nothing of them), bit 4 black outside the safe area (without it
   CarPlay's wallpaper and map), bits 5-6 the touchscreen CarPlay is told of (0: the game says nothing of it). */
#define CPB_DISPLAY_RIGHT_HAND_DRIVE 1u
#define CPB_DISPLAY_DOCK_AUTO 0u
#define CPB_DISPLAY_DOCK_DRIVER 2u
#define CPB_DISPLAY_DOCK_BOTTOM 4u
#define CPB_DISPLAY_ROUNDED 8u
#define CPB_DISPLAY_SAFE_BLACK 16u
#define CPB_DISPLAY_TOUCH_SWIPE 32u
#define CPB_DISPLAY_TOUCH_TAP 64u
#define CPB_DISPLAY_TOUCH_NONE 96u
#define CPB_DISPLAY_SAFES_MAX 4u

/* cpb_status.screen */
#define CPB_SCREEN_CARPLAY 0u
#define CPB_SCREEN_CAR 1u
#define CPB_SCREEN_APP 2u

struct cpb_status {
    uint32_t magic;             /*   0 */
    uint16_t version;           /*   4 */
    uint16_t size;              /*   6: 172 */
    uint32_t seq;               /*   8: odd while being written */
    uint32_t state;             /*  12: 0 none, 1 waiting, 2 flowing, 3 frozen */
    uint32_t generation;        /*  16 */
    uint32_t width;             /*  20 */
    uint32_t height;            /*  24 */
    int32_t safe_x;             /*  28 */
    int32_t safe_y;             /*  32 */
    int32_t safe_w;             /*  36 */
    int32_t safe_h;             /*  40 */
    uint32_t dxgi_format;       /*  44 */
    uint32_t adapter_luid_low;  /*  48 */
    int32_t adapter_luid_high;  /*  52 */
    uint64_t frame_counter;     /*  56 */
    uint32_t stream_fps;        /*  64 */
    uint32_t producer_pid;      /*  68 */
    char texture_name[64];      /*  72 */
    uint32_t screen;            /* 136: whose screen to show: 0 CarPlay's (the texture), 1 the car's own */
    uint32_t ui_port;           /* 140: ChairPlay's local API, http://127.0.0.1:<ui_port>/api/ */
    char app_version[16];       /* 144: ChairPlay's version, X.Y.Z; empty for a development build */
    uint32_t brightness;        /* 160: the brightness ChairPlay draws the texture at, percent; 0 before any (telemetry's) */
    uint32_t signal;            /* 164: the phone's cellular signal: its bars plus one, 1 to 5; 0 not known */
    int32_t app_brightness;     /* 168: the brightness keys' steps while the app's own screen showed, summed: up 1, down -1 */
    uint8_t reserved[84];       /* 172 */
};

struct cpb_telemetry {
    uint32_t magic;             /*   0 */
    uint16_t version;           /*   4 */
    uint16_t size;              /*   6: 188 */
    uint32_t seq;               /*   8 */
    uint32_t counter;           /*  12 */
    uint32_t flags;             /*  16 */
    int32_t gear;               /*  20: -1 R, 0 N, 1... */
    double speed;               /*  24: m/s, negative = reverse */
    double heading;             /*  32: degrees clockwise from true north */
    double latitude;            /*  40 */
    double longitude;           /*  48 */
    float rpm;                  /*  56 */
    float redline;              /*  60: rpm where the red zone starts */
    char source[32];            /*  64 */
    float throttle;             /*  96: 0 released to 1 pressed */
    float brake;                /* 100: 0 released to 1 pressed */
    float steer_degrees;        /* 104: steering wheel angle, negative = left, past a turn too */
    float top_speed;            /* 108: m/s, the speedometer's scale */
    uint32_t buttons;           /* 112: CPB_BUTTON_* held now */
    int32_t knob_steps;         /* 116: the knob's turns so far, + forward */
    int32_t zoom_steps;         /* 120: the AltScreen map's zoom steps so far, + in */
    int32_t volume_steps;       /* 124: ChairPlay's volume steps so far, + up */
    uint32_t display_width;     /* 128: the car's display: CarPlay's picture width, px, even */
    uint32_t display_height;    /* 132: its height, px, even */
    uint32_t display_width_mm;  /* 136: the display's width, mm, for CarPlay's scale */
    uint32_t display_options;   /* 140: CPB_DISPLAY_RIGHT_HAND_DRIVE, one CPB_DISPLAY_DOCK_*, CPB_DISPLAY_ROUNDED, CPB_DISPLAY_SAFE_BLACK, one CPB_DISPLAY_TOUCH_* */
    float touch_x;              /* 144: the finger, 0 to 1 of CarPlay's picture from its left */
    float touch_y;              /* 148: 0 to 1 from its top */
    uint32_t touch_down;        /* 152: 1 while the finger is on the screen, 0 lifted */
    /* Profile names are Latin letters, digits, spaces, hyphens, and underscores, 15 at most (owner, 2026-12-13). */
    char profile[16];           /* 156: the input profile held while given (flag bit 15), ASCII, zero-ended */
    int32_t wheel_notches;      /* 172: a mouse wheel's notches over CarPlay so far, + down; with the controls (bit 9) */
    char profile_over[16];      /* 176: an input profile held over profile, its inputs first (bit 15), ASCII, zero-ended */
    uint32_t brightness;        /* 192: the game screens' brightness to take, percent, 1 to 100; 0: none given */
    uint32_t brightness_seq;    /* 196: changes with each brightness to take; ChairPlay takes one per change */
    /* The head from its default place, m, in the cab's axes: x to the right, y up, z to the back (flag bit 17). */
    float head_x;               /* 200 */
    float head_y;               /* 204 */
    float head_z;               /* 208 */
    /* Where the head looks and its top points, in the same axes, any length (owner, 2026-12-14: vectors, as the games'
       cameras and sound engines give them, not angles); (0, 0, -1) and (0, 1, 0) at rest. */
    float head_forward_x;       /* 212 */
    float head_forward_y;       /* 216 */
    float head_forward_z;       /* 220 */
    float head_up_x;            /* 224 */
    float head_up_y;            /* 228 */
    float head_up_z;            /* 232 */
    /* The cab's box, mm in the same axes from the head's default place, which it holds (flag bit 18): past any of its
       faces the head is in the street (owner, 2026-12-13). */
    int16_t cab_left;           /* 236: x, below 0 */
    int16_t cab_right;          /* 238: x, above 0 */
    int16_t cab_bottom;         /* 240: y, below 0 */
    int16_t cab_top;            /* 242: y, above 0 */
    int16_t cab_front;          /* 244: z, below 0 */
    int16_t cab_back;           /* 246: z, above 0 */
    /* How the cab colours a sound passing through it: a three-band equalizer, crossovers 24 dB an octave. */
    int8_t cab_low_db;          /* 248: below the low crossover, -80 to 10 dB */
    int8_t cab_mid_db;          /* 249: between the crossovers */
    int8_t cab_high_db;         /* 250: above the high crossover */
    uint8_t cab_low_step;       /* 251: the low crossover, 10 Hz * 2^(step/12), up to 22000 Hz */
    uint8_t cab_high_step;      /* 252: the high crossover, above the low */
    uint8_t reserved;           /* 253 */
    /* The display's height, mm, with display_width_mm: their shape is the pixels' on it, which need not be square (a
       game's screen texels, owner 2026-12-16); 0, or a record shorter than 256 bytes: as the pixels. */
    uint16_t display_height_mm; /* 254 */
    /* The display's safe area, read in a record of 264 bytes or more: px of CarPlay's picture at each edge that CarPlay
       keeps its controls out of, drawn as CPB_DISPLAY_SAFE_BLACK says; all 0: none. */
    uint16_t display_safe_left;   /* 256 */
    uint16_t display_safe_top;    /* 258 */
    uint16_t display_safe_right;  /* 260 */
    uint16_t display_safe_bottom; /* 262 */
    /* The car's second display, for ChairPlay's AltScreen, as the first's fields above; none while alt_width is 0.
       Laid out for a later version: no writer gives it and ChairPlay does not read it yet. */
    uint32_t alt_width;           /* 264 */
    uint32_t alt_height;          /* 268 */
    uint32_t alt_width_mm;        /* 272 */
    uint16_t alt_height_mm;       /* 276 */
    uint16_t alt_options;         /* 278: CPB_DISPLAY_* */
    uint16_t alt_safe_left;       /* 280 */
    uint16_t alt_safe_top;        /* 282 */
    uint16_t alt_safe_right;      /* 284 */
    uint16_t alt_safe_bottom;     /* 286 */
    /* The safe areas of the display's layouts of this same size, the shown one's among them, each as display_safe_left
       to display_safe_bottom: ChairPlay tells the iPhone of them all, and moves between them without a reconnect. */
    uint16_t display_safes_count; /* 288: 0 to CPB_DISPLAY_SAFES_MAX */
    uint16_t display_safes[CPB_DISPLAY_SAFES_MAX][4]; /* 290 */
    /* The second display's, the same way; laid out with the other alt_ fields. */
    uint16_t alt_safes_count;     /* 322 */
    uint16_t alt_safes[CPB_DISPLAY_SAFES_MAX][4]; /* 324 */
    /* Where the dock goes in each of display_safes: CPB_DISPLAY_DOCK_*. */
    uint8_t display_docks[CPB_DISPLAY_SAFES_MAX]; /* 356 */
    /* The frames a second the game takes of CarPlay's picture, 30 to 60, for ChairPlay to ask the iPhone for, read with
       the display in a record of 362 bytes or more; 0: ChairPlay's own setting. */
    uint16_t display_fps;         /* 360 */
    /* The car's two speakers, x, y and z in mm, in the head's axes from its default place (flag bit 20), read in a
       record of 374 bytes or more: the music in headphones sounds from them. */
    int16_t speaker_left[3];      /* 362 */
    int16_t speaker_right[3];     /* 368 */
    /* A second pair, the tweeters, the same way; all 0: none.
       Laid out for a later version: no writer gives it and ChairPlay does not read it yet. */
    int16_t tweeter_left[3];      /* 374 */
    int16_t tweeter_right[3];     /* 380 */
    uint8_t reserved_tail[126];   /* 386 */
};

static_assert(sizeof(struct cpb_status) == 256, "status size");
static_assert(offsetof(struct cpb_status, magic) == 0, "magic");
static_assert(offsetof(struct cpb_status, version) == 4, "version");
static_assert(offsetof(struct cpb_status, size) == 6, "size");
static_assert(offsetof(struct cpb_status, seq) == 8, "seq");
static_assert(offsetof(struct cpb_status, state) == 12, "state");
static_assert(offsetof(struct cpb_status, generation) == 16, "generation");
static_assert(offsetof(struct cpb_status, width) == 20, "width");
static_assert(offsetof(struct cpb_status, height) == 24, "height");
static_assert(offsetof(struct cpb_status, safe_x) == 28, "safe_x");
static_assert(offsetof(struct cpb_status, safe_y) == 32, "safe_y");
static_assert(offsetof(struct cpb_status, safe_w) == 36, "safe_w");
static_assert(offsetof(struct cpb_status, safe_h) == 40, "safe_h");
static_assert(offsetof(struct cpb_status, dxgi_format) == 44, "dxgi_format");
static_assert(offsetof(struct cpb_status, adapter_luid_low) == 48, "adapter_luid_low");
static_assert(offsetof(struct cpb_status, adapter_luid_high) == 52, "adapter_luid_high");
static_assert(offsetof(struct cpb_status, frame_counter) == 56, "frame_counter");
static_assert(offsetof(struct cpb_status, stream_fps) == 64, "stream_fps");
static_assert(offsetof(struct cpb_status, producer_pid) == 68, "producer_pid");
static_assert(offsetof(struct cpb_status, texture_name) == 72, "texture_name");
static_assert(offsetof(struct cpb_status, screen) == 136, "screen");
static_assert(offsetof(struct cpb_status, ui_port) == 140, "ui_port");
static_assert(offsetof(struct cpb_status, app_version) == 144, "app_version");
static_assert(offsetof(struct cpb_status, brightness) == 160, "status brightness");
static_assert(offsetof(struct cpb_status, signal) == 164, "signal");
static_assert(offsetof(struct cpb_status, app_brightness) == 168, "app_brightness");
static_assert(offsetof(struct cpb_status, reserved) == 172, "status reserved");

static_assert(sizeof(struct cpb_telemetry) == CPB_TELEMETRY_SIZE, "telemetry size");
static_assert(offsetof(struct cpb_telemetry, magic) == 0, "magic");
static_assert(offsetof(struct cpb_telemetry, version) == 4, "version");
static_assert(offsetof(struct cpb_telemetry, size) == 6, "size");
static_assert(offsetof(struct cpb_telemetry, seq) == 8, "seq");
static_assert(offsetof(struct cpb_telemetry, counter) == 12, "counter");
static_assert(offsetof(struct cpb_telemetry, flags) == 16, "flags");
static_assert(offsetof(struct cpb_telemetry, gear) == 20, "gear");
static_assert(offsetof(struct cpb_telemetry, speed) == 24, "speed");
static_assert(offsetof(struct cpb_telemetry, heading) == 32, "heading");
static_assert(offsetof(struct cpb_telemetry, latitude) == 40, "latitude");
static_assert(offsetof(struct cpb_telemetry, longitude) == 48, "longitude");
static_assert(offsetof(struct cpb_telemetry, rpm) == 56, "rpm");
static_assert(offsetof(struct cpb_telemetry, redline) == 60, "redline");
static_assert(offsetof(struct cpb_telemetry, source) == 64, "source");
static_assert(offsetof(struct cpb_telemetry, throttle) == 96, "throttle");
static_assert(offsetof(struct cpb_telemetry, brake) == 100, "brake");
static_assert(offsetof(struct cpb_telemetry, steer_degrees) == 104, "steer_degrees");
static_assert(offsetof(struct cpb_telemetry, top_speed) == 108, "top_speed");
static_assert(offsetof(struct cpb_telemetry, buttons) == 112, "buttons");
static_assert(offsetof(struct cpb_telemetry, knob_steps) == 116, "knob_steps");
static_assert(offsetof(struct cpb_telemetry, zoom_steps) == 120, "zoom_steps");
static_assert(offsetof(struct cpb_telemetry, volume_steps) == 124, "volume_steps");
static_assert(offsetof(struct cpb_telemetry, display_width) == 128, "display_width");
static_assert(offsetof(struct cpb_telemetry, display_height) == 132, "display_height");
static_assert(offsetof(struct cpb_telemetry, display_width_mm) == 136, "display_width_mm");
static_assert(offsetof(struct cpb_telemetry, display_options) == 140, "display_options");
static_assert(offsetof(struct cpb_telemetry, touch_x) == 144, "touch_x");
static_assert(offsetof(struct cpb_telemetry, touch_y) == 148, "touch_y");
static_assert(offsetof(struct cpb_telemetry, touch_down) == 152, "touch_down");
static_assert(offsetof(struct cpb_telemetry, profile) == 156, "profile");
static_assert(offsetof(struct cpb_telemetry, wheel_notches) == 172, "wheel_notches");
static_assert(offsetof(struct cpb_telemetry, profile_over) == 176, "profile_over");
static_assert(offsetof(struct cpb_telemetry, brightness) == 192, "brightness");
static_assert(offsetof(struct cpb_telemetry, brightness_seq) == 196, "brightness_seq");
static_assert(offsetof(struct cpb_telemetry, head_x) == 200, "head_x");
static_assert(offsetof(struct cpb_telemetry, head_forward_x) == 212, "head_forward_x");
static_assert(offsetof(struct cpb_telemetry, head_up_z) == 232, "head_up_z");
static_assert(offsetof(struct cpb_telemetry, cab_left) == 236, "cab_left");
static_assert(offsetof(struct cpb_telemetry, cab_back) == 246, "cab_back");
static_assert(offsetof(struct cpb_telemetry, cab_low_db) == 248, "cab_low_db");
static_assert(offsetof(struct cpb_telemetry, cab_high_step) == 252, "cab_high_step");
static_assert(offsetof(struct cpb_telemetry, reserved) == 253, "telemetry reserved");
static_assert(offsetof(struct cpb_telemetry, display_height_mm) == 254, "display_height_mm");
static_assert(offsetof(struct cpb_telemetry, display_safe_left) == 256, "display_safe_left");
static_assert(offsetof(struct cpb_telemetry, display_safe_bottom) == 262, "display_safe_bottom");
static_assert(offsetof(struct cpb_telemetry, alt_width) == 264, "alt_width");
static_assert(offsetof(struct cpb_telemetry, alt_options) == 278, "alt_options");
static_assert(offsetof(struct cpb_telemetry, alt_safe_bottom) == 286, "alt_safe_bottom");
static_assert(offsetof(struct cpb_telemetry, display_safes_count) == 288, "display_safes_count");
static_assert(offsetof(struct cpb_telemetry, display_safes) == 290, "display_safes");
static_assert(offsetof(struct cpb_telemetry, alt_safes_count) == 322, "alt_safes_count");
static_assert(offsetof(struct cpb_telemetry, alt_safes) == 324, "alt_safes");
static_assert(offsetof(struct cpb_telemetry, display_docks) == 356, "display_docks");
static_assert(offsetof(struct cpb_telemetry, display_fps) == 360, "display_fps");
static_assert(offsetof(struct cpb_telemetry, speaker_left) == 362, "speaker_left");
static_assert(offsetof(struct cpb_telemetry, speaker_right) == 368, "speaker_right");
static_assert(offsetof(struct cpb_telemetry, tweeter_left) == 374, "tweeter_left");
static_assert(offsetof(struct cpb_telemetry, tweeter_right) == 380, "tweeter_right");
static_assert(offsetof(struct cpb_telemetry, reserved_tail) == 386, "telemetry reserved_tail");

#endif
