package arc.window.egl

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

private const val UNSIGNED_INT_MAX = 0xFFFFFFFFL
private const val UNSIGNED_INT_OVERFLOW = 0x100000000L

class EglNativePlatformTest {

    @Test
    fun preservesNonMacHandlesWithoutLoadingTheLibrary() {
        for (platform in listOf(EglNativePlatform.WINDOWS, EglNativePlatform.LINUX)) {
            for (handle in listOf(0L, 1L, -1L, Long.MIN_VALUE)) {
                assertEquals(handle, platform.resolveLayer(handle) { error("Unexpected native library load") })
            }
        }
        val host = EglNativePlatform.fromOsName(System.getProperty("os.name"))
        if (host != EglNativePlatform.MACOS) {
            assertEquals(Long.MIN_VALUE, NativeEGLBridge.getNativeLayer(Long.MIN_VALUE))
        }
    }

    @Test
    fun requiresNonNullMacInputAndResult() {
        val mac = EglNativePlatform.MACOS
        assertThrows(IllegalArgumentException::class.java) {
            mac.resolveLayer(0L) { error("Unexpected null native call") }
        }
        assertThrows(IllegalStateException::class.java) { mac.resolveLayer(1L) { 0L } }
        assertEquals(2L, mac.resolveLayer(1L) { handle ->
            assertEquals(1L, handle)
            2L
        })
    }

    @Test
    fun selectsOnlySupportedHostsAndMacArchitectures() {
        assertEquals(EglNativePlatform.MACOS, EglNativePlatform.fromOsName("Mac OS X"))
        assertEquals(EglNativePlatform.MACOS, EglNativePlatform.fromOsName("Darwin"))
        assertEquals(EglNativePlatform.WINDOWS, EglNativePlatform.fromOsName("Windows 11"))
        assertEquals(EglNativePlatform.LINUX, EglNativePlatform.fromOsName("Linux"))
        assertThrows(UnsupportedOperationException::class.java) { EglNativePlatform.fromOsName("FreeBSD") }

        for (architecture in listOf("arm64", "aarch64", "amd64", "x86_64")) {
            EglNativeLibrary.requireMacArchitecture(architecture)
        }
        assertThrows(IllegalStateException::class.java) { EglNativeLibrary.requireMacArchitecture("x86") }
    }

    @Test
    fun convertsUnsignedWordsWithoutTruncation() {
        assertEquals(EglNativeWord.WORD32, EglNativeWord.forPointerWidth(4L))
        assertEquals(EglNativeWord.WORD64, EglNativeWord.forPointerWidth(8L))
        assertThrows(UnsupportedOperationException::class.java) { EglNativeWord.forPointerWidth(16L) }
        assertEquals(-1, EglNativeWord.narrow(UNSIGNED_INT_MAX))
        assertEquals(UNSIGNED_INT_MAX, EglNativeWord.widen(-1))
        assertThrows(IllegalArgumentException::class.java) { EglNativeWord.narrow(UNSIGNED_INT_OVERFLOW) }
        assertThrows(IllegalArgumentException::class.java) { EglNativeWord.narrow(-1L) }
    }
}
