package arc.graphics

import kotlinx.io.files.Path
import java.awt.Transparency
import java.awt.color.ColorSpace
import java.awt.image.BufferedImage
import java.awt.image.ComponentColorModel
import java.awt.image.DataBuffer
import java.awt.image.DataBufferByte
import java.awt.image.Raster
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import javax.imageio.ImageIO

/**
 * Writes RGBA images to PNG files on desktop.
 */
object PngSink {

    private val colorModel = ComponentColorModel(
        ColorSpace.getInstance(ColorSpace.CS_sRGB), true, false, Transparency.TRANSLUCENT, DataBuffer.TYPE_BYTE
    )

    /**
     * Encodes an RGBA image without overwriting an existing file.
     *
     * @param image Pixels to encode in the output file.
     * @param folder Directory in which to create the image.
     * @param name Name of the output PNG file.
     *
     * @throws IllegalStateException If the file already exists or no PNG writer is available.
     */
    @Throws(IllegalStateException::class)
    fun write(image: RgbaImage, folder: Path, name: String) {
        val file = java.nio.file.Path.of(Path(folder, name).toString())
        val duplicate = "Can not take screenshot. File with name '$name' already exists!"
        check(!Files.exists(file)) { duplicate }

        // Wrap the original RGBA bytes without allocating a second frame.
        val buffer = DataBufferByte(image.pixels, image.pixels.size)
        val raster = Raster.createInterleavedRaster(
            buffer, image.width, image.height, image.width * 4, 4, intArrayOf(0, 1, 2, 3), null
        )
        val output = BufferedImage(colorModel, raster, false, null)

        try {
            Files.newOutputStream(file, StandardOpenOption.CREATE_NEW).buffered().use {
                check(ImageIO.write(output, "png", it)) { "PNG writer is unavailable" }
            }
        } catch (failure: FileAlreadyExistsException) {
            throw IllegalStateException(duplicate, failure)
        }
    }
}
