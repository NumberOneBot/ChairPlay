/* chairplay_bridge.dll: the game bridge's exported C API (BridgeNative.kt mirrors it).
   The frame calls are serialised by one lock and the telemetry calls by another; none waits on a reader.
   Results: 0 ok, negative failure (cpb_last_error, read on the same thread). */
#ifndef CHAIRPLAY_BRIDGE_H
#define CHAIRPLAY_BRIDGE_H

#ifdef __cplusplus
#define CPB_API extern "C" __declspec(dllexport)
#else
#define CPB_API __declspec(dllexport)
#endif

/* Creates the status file Local\ChairPlay.Bridge.v1 when it is not there yet, zeroed, in state 0, and writes ChairPlay's
   local API port and version (UTF-8, cut to 15 bytes) into it. Once made, by this call or cpb_frame_open, the file stays
   for the process' life; cpb_frame_close leaves it in state 0. */
CPB_API int cpb_status_open(int ui_port, const char* app_version);

/* Creates the D3D11 device on the high-performance adapter (WARP when warp != 0), and the status file when needed,
   clears the picture's fields in it, then state 1. Generations go on past the newest one the file (when a game still
   holds it from an earlier run) or this process has seen; the process' first is 1. Already open: 0, unchanged. */
CPB_API int cpb_frame_open(int warp);

/* Copies one BGRA picture into the shared texture ChairPlay.Main.v1.<generation>. A new size makes a new texture and
   generation; the previous one is released on the first publish at least 1 s later. Then the status: state 2.
   A lost device (a driver reset) is made again once, on the same kind of adapter, and the picture goes on under a
   new generation; when no device can be made, the failure is returned and the bridge closes as cpb_frame_close does. */
CPB_API int cpb_frame_publish(const void* bgra, int width, int height, int stride,
                              int safe_x, int safe_y, int safe_w, int safe_h);

/* Writes state (0 none, 1 waiting, 2 flowing, 3 frozen) to the status; nothing when closed. */
CPB_API void cpb_frame_state(int state);

/* Writes whose screen a game's car display shows to the status: 0 CarPlay's (the texture), 1 the car's own. Each
   open starts at 0; nothing when closed. */
CPB_API void cpb_frame_screen(int screen);

/* The look of every picture from now on (owner, 2026-12-12): darkened to brightness percent, the premultiplied BGRA
   pill (w x h, stride w * 4; null for none) blended over at x, y; the last picture is published again under it. 0 or
   negative. */
CPB_API int cpb_frame_look(int brightness, const void* pill, int w, int h, int x, int y);

/* Writes the brightness ChairPlay holds, percent, to the status file for an app to keep; nothing when there is none. */
CPB_API void cpb_status_brightness(int percent);

/* Writes the phone's signal, 0 to 4 bars, -1 while not known, to the status file; nothing when there is none. */
CPB_API void cpb_status_signal(int bars);

/* Adds the brightness keys' steps to those an app keeps its own screen's brightness by; nothing when there is no file. */
CPB_API void cpb_status_app_brightness(int steps);

/* Writes state 0 and an empty texture name, then releases the device and the textures; the status file stays. */
CPB_API void cpb_frame_close(void);

/* The calling thread's last failure, with its HRESULT in hex; empty when none. */
CPB_API const char* cpb_last_error(void);

/* Test hooks. read_status: 1 when a consistent copy of the status file was taken, 0 when it is missing or torn.
   open_texture: opens name on a second device on the producer's adapter and reads its size and pixel 0,0.
   lose_device: the next publish finds the device lost (removed), and with fail_new_device != 0 cannot make another.
   hold_frame_lock: calls during while holding the frame calls' lock. */
CPB_API int cpb_test_read_status(void* out256);
CPB_API int cpb_test_open_texture(const char* name, int* width, int* height, unsigned* first_pixel);
CPB_API void cpb_test_lose_device(int fail_new_device);
CPB_API void cpb_test_hold_frame_lock(void (*during)(void));

/* Telemetry, Local\ChairPlay.Telemetry.v1 (CPB_TELEMETRY_SIZE bytes, written by a game's source). open creates the
   file zeroed when missing or opens the existing one, never clearing it; 0 or negative (cpb_last_error). Independent
   of the frame bridge. read: 1 when a consistent copy was taken into out512, 0 when closed or torn. close releases the
   mapping. */
CPB_API int cpb_telemetry_open(void);
CPB_API int cpb_telemetry_read(void* out512);
CPB_API void cpb_telemetry_close(void);

/* Test hook: writes in512 into the telemetry file under its seqlock, as a game's source does. 0 or negative. */
CPB_API int cpb_test_write_telemetry(const void* in512);

#endif
