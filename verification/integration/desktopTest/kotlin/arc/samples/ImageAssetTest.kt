package arc.samples

import arc.asset.ClasspathAssetSource
import arc.graphics.PngSink
import arc.graphics.RgbaImage
import arc.texture.NativeImageDecoder
import kotlinx.coroutines.test.runTest
import kotlinx.io.files.FileNotFoundException
import kotlinx.io.files.Path
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ImageAssetTest {

    @Test
    fun decodesSameAssetRepeatedly() = runTest {
        val source = ClasspathAssetSource()
        val encoded = source.read("arc/samples/control.png")
        val expected = ControlFrame(0).texture()
        repeat(16) {
            val image = NativeImageDecoder.decode(encoded)
            assertEquals(ControlFrame.WIDTH, image.width)
            assertEquals(ControlFrame.HEIGHT, image.height)
            assertContentEquals(expected, image.pixels)
        }
        assertFailsWith<FileNotFoundException> { source.read("arc/samples/missing.png") }
        assertFailsWith<IllegalStateException> { NativeImageDecoder.decode(byteArrayOf(1, 2)) }
    }

    @Test
    fun roundTripsRgba(@TempDir directory: File) = runTest {
        val image = RgbaImage(1, 2, byteArrayOf(-128, 1, -1, 0, 3, 2, 1, -1))
        val folder = Path(directory.absolutePath)
        val name = "frame.png"

        PngSink.write(image, folder, name)
        assertFailsWith<IllegalStateException> { PngSink.write(image, folder, name) }
        val result = NativeImageDecoder.decode(File(directory, name).readBytes())
        assertContentEquals(image.pixels, result.pixels)
    }
}
