package arc.window.egl

internal enum class EglNativePlatform {

    MACOS,
    WINDOWS,
    LINUX;

    fun resolveLayer(windowPtr: Long, macLayer: (Long) -> Long): Long {
        return when (this) {
            MACOS -> {
                require(windowPtr != 0L) { "A macOS EGL window pointer must not be null" }
                val layer = macLayer(windowPtr)
                check(layer != 0L) { "Unable to attach a CAMetalLayer to the live NSWindow on the macOS main thread" }
                layer
            }

            WINDOWS, LINUX -> {
                windowPtr
            }
        }
    }

    companion object {

        fun fromOsName(osName: String): EglNativePlatform {
            return when {
                osName.startsWith("Mac", ignoreCase = true) || osName.equals("Darwin", ignoreCase = true) -> MACOS
                osName.startsWith("Windows", ignoreCase = true) -> WINDOWS
                osName.startsWith("Linux", ignoreCase = true) -> LINUX
                else -> throw UnsupportedOperationException("Unsupported native EGL window platform: $osName")
            }
        }
    }
}
