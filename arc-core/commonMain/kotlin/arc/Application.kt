package arc

import arc.Arc.single
import arc.files.LocationSpace
import arc.graphics.RenderContext
import arc.graphics.RgbaImage
import arc.window.Window
import arc.annotations.InternalApi
import kotlin.jvm.JvmStatic
import kotlinx.io.files.Path

/**
 * This interface represents the Application of game engine.
 *
 * Sample of initializing application:
 * ```kotlin
 * // Preload factories.
 * ArcObjectProvider.install()
 * ArcObjectProvider.bootstrap()
 *
 * // Preload the selected rendering backend here.
 *
 * // Now we can find our application.
 * val application = Application.find()
 *
 * // Before any operations we need init all system via init().
 * application.init()
 * ```
 */
interface Application {

    /**
     * Provides access to information about backend implementation of application.
     */
    val backend: ApplicationBackend

    /**
     * Window of this application.
     */
    val window: Window

    /**
     * Render system of application.
     */
    val renderContext: RenderContext

    /**
     * Location space of application.
     */
    val locationSpace: LocationSpace

    /**
     * Initializes the application.
     */
    fun init()

    /**
     * Opens the specified URL.
     *
     * @param url The URL to be opened.
     *
     * @throws UnsupportedOperationException If any error occurs when trying to open a URL.
     */
    @Throws(UnsupportedOperationException::class)
    fun openURL(url: String)

    /**
     * Opens the specified folder in the file explorer.
     *
     * @param folder The folder to be opened. It must be a valid directory.
     *
     * @throws IllegalStateException If provided [folder] is not directory.
     * @throws UnsupportedOperationException If any error occurs when trying to open a directory.
     */
    @Throws(IllegalStateException::class, UnsupportedOperationException::class)
    fun openFolder(folder: Path)

    /**
     * Reads the frame into an independent image on the rendering thread.
     * The pixels remain valid after the next frame and after [close].
     *
     * @return Image read back from the rendering surface.
     *
     * @throws UnsupportedOperationException If this backend does not support frame capture.
     */
    @Throws(UnsupportedOperationException::class)
    fun captureFrame(): RgbaImage {
        throw UnsupportedOperationException("Frame capture is unavailable on this backend")
    }

    /**
     * Take a screenshot of screen.
     *
     * @param folder Folder, where save it.
     * @param name Name of screenshot (With extension).
     *
     * @throws IllegalStateException If screenshot with [name] already exist in [folder].
     */
    @Throws(IllegalStateException::class)
    fun screenshot(folder: Path, name: String)

    /**
     * Terminates the application and releases all associated resources.
     */
    fun close()

    @InternalApi
    interface Provider {

        fun provide(): Application
    }

    companion object {

        /**
         * Find specific implementation of [Application] in current context.
         *
         * @return Instance of [Application].
         */
        @JvmStatic
        fun find(): Application {
            return single<Provider>().provide()
        }
    }
}
