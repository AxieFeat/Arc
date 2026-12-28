package arc.window.egl

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.lang.foreign.ValueLayout
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

private const val STUB_VALUE = 42L
private const val TEST_TIMEOUT_SECONDS = 5L

class EglNativeBindingTest {

    @Test
    fun roundTripsNativeWidthAndRejectsUseAfterClose() {
        val binding = EglNativeBinding.open(fixture("stub"))
        binding.use {
            val boundary = if (ValueLayout.ADDRESS.byteSize() == Long.SIZE_BYTES.toLong()) Long.MIN_VALUE else 0x80000000L
            val maximum = if (ValueLayout.ADDRESS.byteSize() == Long.SIZE_BYTES.toLong()) -1L else 0xFFFFFFFFL
            for (handle in listOf(0L, 1L, boundary, maximum)) {
                assertEquals(handle, binding.getNativeLayer(handle))
            }
        }
        assertThrows(IllegalStateException::class.java) { binding.getNativeLayer(1L) }
    }

    @Test
    fun rejectsMissingLibraryAndAbsentAbiSymbol(@TempDir directory: Path) {
        assertThrows(IllegalArgumentException::class.java) { EglNativeBinding.open(Path.of("relative-library")) }
        assertThrows(IllegalArgumentException::class.java) { EglNativeBinding.open(directory.resolve("missing")) }
        assertThrows(IllegalArgumentException::class.java) { EglNativeBinding.open(directory) }
        val invalidBinary = Files.writeString(directory.resolve("not-a-library"), "invalid native library")
        assertThrows(IllegalArgumentException::class.java) { EglNativeBinding.open(invalidBinary) }

        val missing = assertThrows(UnsatisfiedLinkError::class.java) { EglNativeBinding.open(fixture("incompatible")) }
        assertTrue(missing.message.orEmpty().contains("arc_egl_get_native_layer_v1"))
        EglNativeBinding.open(fixture("stub")).use { assertEquals(STUB_VALUE, it.getNativeLayer(STUB_VALUE)) }
    }

    @Test
    fun loadsActualPackagedMacLibraryAndRejectsInvalidCallsBeforeDereference() {
        assumeTrue(EglNativePlatform.fromOsName(System.getProperty("os.name")) == EglNativePlatform.MACOS)
        val input = checkNotNull(javaClass.getResourceAsStream("/macos-universal/libArcEGLBridge.dylib"))
        EglNativeLibrary.openResource(input).use { binding ->
            assertEquals(0L, binding.getNativeLayer(0L))
            val offMainThread = FutureTask { binding.getNativeLayer(1L) }
            Thread(offMainThread).start()
            assertEquals(0L, offMainThread.get(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS))
        }
    }

    private fun fixture(name: String): Path = Path.of(checkNotNull(System.getProperty("arc.egl.test.$name")))
}
