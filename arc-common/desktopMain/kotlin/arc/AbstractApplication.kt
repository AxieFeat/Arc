package arc

import arc.OS.execSafe
import arc.files.SimpleLocationSpace
import arc.files.LocationSpace
import io.github.oshai.kotlinlogging.KLogger
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import java.awt.image.BufferedImage
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import javax.imageio.ImageIO
import kotlin.time.Clock
import kotlin.time.Instant

abstract class AbstractApplication : Application {

    override val locationSpace: LocationSpace = SimpleLocationSpace
    protected abstract val logger: KLogger
    private var initTime: Instant? = null

    override fun openURL(url: String) {
        Thread {
            val result = when (backend.device.os) {
                OSPlatform.MACOS -> execSafe("open", url)
                OSPlatform.LINUX -> execSafe("xdg-open", url)
                OSPlatform.WINDOWS -> execSafe("rundll32", "url.dll,FileProtocolHandler", url)

                else -> throw UnsupportedOperationException("Can not open URL on this platform.")
            }

            if(!result) throw UnsupportedOperationException("Occurred error in the opening URL.")
        }.also { it.isDaemon = true }.start()
    }

    override fun openFolder(folder: Path) {
        require(SystemFileSystem.metadataOrNull(folder)?.isDirectory == true) { "File is not a directory." }

        Thread {
            val result = when (backend.device.os) {
                OSPlatform.MACOS -> execSafe("open", SystemFileSystem.resolve(folder).toString())
                OSPlatform.LINUX -> execSafe("xdg-open", SystemFileSystem.resolve(folder).toString())
                OSPlatform.WINDOWS -> execSafe("explorer.exe /select," + SystemFileSystem.resolve(folder).toString().replace("/", "\\"))

                else -> throw UnsupportedOperationException("Can not open folder on this platform.")
            }

            if(!result) throw UnsupportedOperationException("Occurred error in the opening folder.")
        }.also { it.isDaemon = true }.start()
    }

    override fun init() {
        initTime = Clock.System.now()
        logger.info { "Initializing application..." }
        logger.info { "Running with Java ${backend.device.java}" }
    }

    /**
     * The first row in the buffer is the bottom row of the screen.
     */
    protected fun saveScreenshot(folder: Path, name: String, width: Int, height: Int, rgba: ByteBuffer) {
        val file = Path(folder, name)
        check(!SystemFileSystem.exists(file)) { "Can not take screenshot. File with name '$name' already exists!" }

        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val row = IntArray(width)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val offset = (y * width + x) * 4
                val red = rgba[offset].toInt() and 0xFF
                val green = rgba[offset + 1].toInt() and 0xFF
                val blue = rgba[offset + 2].toInt() and 0xFF
                val alpha = rgba[offset + 3].toInt() and 0xFF
                row[x] = (alpha shl ALPHA_SHIFT) or (red shl 16) or (green shl 8) or blue
            }
            image.setRGB(0, height - y - 1, width, 1, row, 0, width)
        }

        Files.newOutputStream(java.nio.file.Path.of(file.toString()), StandardOpenOption.CREATE_NEW).buffered().use {
            check(ImageIO.write(image, "png", it)) { "PNG writer is unavailable" }
        }
    }

    protected fun printStartedMessage() {
        logger.info { "Application started" }
        logger.info { "Selected platform: ${backend.device.os}" }
        logger.info { "CPU | GPU: [ ${backend.device.cpu} | ${backend.device.gpu} ]" }
        logger.info { "Render backend: ${backend.name.uppercase()} [${backend.version}]" }
        logger.info { "Window backend: ${window.backend.name.uppercase()} [${window.backend.version}]" }
        initTime?.let { time ->
            logger.info { "Started in ${Clock.System.now().minus(time).inWholeMilliseconds} ms" }
        }
    }

    companion object {

        private const val ALPHA_SHIFT = 24
    }
}
