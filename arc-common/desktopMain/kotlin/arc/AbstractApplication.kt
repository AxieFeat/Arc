package arc

import arc.OS.execSafe
import arc.files.SimpleLocationSpace
import arc.files.LocationSpace
import arc.graphics.PngSink
import arc.graphics.RgbaImage
import io.github.oshai.kotlinlogging.KLogger
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import java.nio.ByteBuffer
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

    override fun screenshot(folder: Path, name: String) {
        PngSink.write(captureFrame(), folder, name)
    }

    /**
     * The first row in the native buffer is the bottom row of the screen.
     *
     * @param width Width in pixels.
     * @param height Height in pixels.
     * @param rgba Pixels in red, green, blue and alpha order.
     *
     * @return CPU copy of the captured pixels.
     */
    protected fun copyFrame(width: Int, height: Int, rgba: ByteBuffer): RgbaImage {
        val size = RgbaImage.byteCount(width, height)
        require(rgba.remaining() >= size) { "Incomplete RGBA frame" }

        val pixels = ByteArray(size)
        val stride = width * 4
        for (y in 0 until height) {
            rgba.get(rgba.position() + y * stride, pixels, (height - y - 1) * stride, stride)
        }
        return RgbaImage(width, height, pixels)
    }

    protected fun saveScreenshot(folder: Path, name: String, width: Int, height: Int, rgba: ByteBuffer) {
        PngSink.write(copyFrame(width, height, rgba), folder, name)
    }

    protected fun printStartedMessage() {
        logger.info { "Application started" }
        logger.info { "Selected platform: ${backend.device.os}" }
        logger.info { "CPU | GPU: [ ${backend.device.cpu.name.trim()} | ${backend.device.usedGpu.name.trim()}] ]" }
        logger.info { "Render backend: ${backend.name.uppercase()} [${backend.version}]" }
        logger.info { "Window backend: ${window.backend.name.uppercase()} [${window.backend.version}]" }
        initTime?.let { time ->
            logger.info { "Started in ${Clock.System.now().minus(time).inWholeMilliseconds} ms" }
        }
    }
}
