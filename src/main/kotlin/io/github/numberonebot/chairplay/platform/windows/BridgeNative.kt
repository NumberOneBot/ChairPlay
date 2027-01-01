package io.github.numberonebot.chairplay.platform.windows

import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.ptr.IntByReference
import java.io.File
import java.nio.ByteBuffer

/**
 * chairplay_bridge.dll (native/bridge, bridge.h): publishes the picture as a named D3D11 shared texture and keeps
 * the status file. Pointers are direct buffers. The frame calls are serialised inside the DLL, and the telemetry calls
 * apart from them.
 */
@Suppress("FunctionName")
internal interface BridgeLibrary : Library {
    /**
     * Writes the local API's port and the version to the status file, creating it in state 0 if needed.
     *
     * The file then stays for the process' life. Returns 0, else negative ([cpb_last_error]).
     */
    fun cpb_status_open(uiPort: Int, appVersion: String): Int

    /** Creates the device (WARP when [warp] is 1) and, if needed, the status file in state 1; 0 or negative. */
    fun cpb_frame_open(warp: Int): Int

    /** Copies one BGRA picture into the shared texture; a new size makes a new texture and generation. 0 or negative. */
    fun cpb_frame_publish(
        bgra: ByteBuffer, width: Int, height: Int, stride: Int, safeX: Int, safeY: Int, safeW: Int, safeH: Int,
    ): Int

    fun cpb_frame_state(state: Int)

    /** Writes state 0 to the status file, which stays, then releases the device and textures. */
    fun cpb_frame_close()

    /** Writes whose screen a game shows to the status file: 0 CarPlay's, 1 the car's own; nothing when closed. */
    fun cpb_frame_screen(screen: Int)

    /**
     * Sets the look of every later picture, and publishes the last picture again with it. 0 or negative.
     *
     * Pictures are darkened to [brightness] percent. The premultiplied BGRA [pill] ([w] x [h], stride `w * 4`,
     * null for none) is blended over at [x], [y].
     */
    fun cpb_frame_look(brightness: Int, pill: ByteBuffer?, w: Int, h: Int, x: Int, y: Int): Int

    /** Writes the brightness ChairPlay holds, in percent, to the status file; nothing when there is none. */
    fun cpb_status_brightness(percent: Int)

    /** Writes the phone's signal, 0 to 4 bars, -1 while not known, to the status file; nothing when there is none. */
    fun cpb_status_signal(bars: Int)

    /** Adds the brightness keys' steps to those an app keeps its own screen's brightness by; nothing when there is no file. */
    fun cpb_status_app_brightness(steps: Int)

    /**
     * Creates the telemetry file (BridgeLayout.TELEMETRY_SIZE bytes) when no game has, else opens it without clearing
     * it; 0, else negative.
     */
    fun cpb_telemetry_open(): Int

    /** Copies the telemetry file into [out512]; 1 when consistent, 0 when closed or torn. */
    fun cpb_telemetry_read(out512: ByteBuffer): Int

    fun cpb_telemetry_close()

    /** For tests: writes [in512] into the telemetry file under its seqlock, as a game does; 0 or negative. */
    fun cpb_test_write_telemetry(in512: ByteBuffer): Int

    /** The calling thread's last failure with its HRESULT in hex. */
    fun cpb_last_error(): String

    /** For tests: copies the status file as a reader does; 1 when consistent, 0 when missing or torn. */
    fun cpb_test_read_status(out256: ByteBuffer): Int

    /** For tests: opens [name] on a second device and reads its size and the pixel at 0,0; 0 or negative. */
    fun cpb_test_open_texture(
        name: String, width: IntByReference, height: IntByReference, firstPixel: IntByReference,
    ): Int

    /** For tests: the next publish finds the device lost; with [failNewDevice] 1 no new one can be made either. */
    fun cpb_test_lose_device(failNewDevice: Int)

    /** For tests: runs [during] while holding the lock the frame calls take. */
    fun cpb_test_hold_frame_lock(during: Held)

    fun interface Held : Callback {
        fun invoke()
    }
}

internal object BridgeNative {
    private const val NAME = "chairplay_bridge"

    private val loaded: Result<BridgeLibrary> by lazy {
        System.getProperty("java.library.path").split(File.pathSeparator).forEach { NativeLibrary.addSearchPath(NAME, it) }
        try {
            Result.success(Native.load(NAME, BridgeLibrary::class.java))
        } catch (e: UnsatisfiedLinkError) {
            Result.failure(e)
        }
    }

    /** Null once the library has loaded, else why it could not. */
    val loadError: String? get() = loaded.exceptionOrNull()?.let { it.message ?: "$NAME.dll not found" }

    /** The loaded library; throws the load's error when [loadError] is set. */
    val lib: BridgeLibrary get() = loaded.getOrThrow()
}
