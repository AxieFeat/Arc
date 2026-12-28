package arc.window.egl

/**
 * Converts a desktop window handle into the native layer expected by EGL.
 *
 * The macOS implementation is backed by an internal Foreign Function & Memory binding. The
 * library is loaded only for macOS and retained for the lifetime of the process.
 */
object NativeEGLBridge {

    private val macBinding by lazy { EglNativeLibrary.openMac() }

    /**
     * Resolve the EGL native window or attach a layer to a live Cocoa window.
     *
     * @param windowPtr Native window handle from GLFW. On macOS this must be a non-null NSWindow
     * pointer, used on the first (AppKit main) thread. Linux and Windows preserve the input bits.
     * @return Borrowed CAMetalLayer pointer on macOS, valid while the view owns that layer;
     * on Linux (X11 Window or wl_surface pointer) and Windows (HWND), the input handle.
     * @throws IllegalArgumentException If a required native handle or explicit library path is invalid.
     * @throws IllegalStateException If the layer or required native access is unavailable.
     * @throws UnsupportedOperationException If the platform is unsupported.
     * @throws UnsatisfiedLinkError If the library does not export the expected C ABI.
     */
    @JvmStatic
    fun getNativeLayer(windowPtr: Long): Long {
        val platform = EglNativePlatform.fromOsName(System.getProperty("os.name"))
        return platform.resolveLayer(windowPtr) { macBinding.getNativeLayer(it) }
    }
}
