package arc.samples

import android.app.Activity
import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.Log
import android.view.Surface
import arc.graphics.RenderFrame
import arc.graphics.RgbaImage
import arc.input.TouchControls
import arc.vk.VulkanSurface
import arc.window.WindowEvents
import arc.window.android.AndroidRenderer
import arc.window.android.AndroidSurfaceView
import java.io.IOException
import java.nio.ByteBuffer

class ArcActivity : Activity() {

    private val view by lazy {
        AndroidSurfaceView(this, ::open) { failure ->
            Log.e(TAG, "Cannot render the sample", failure)
            if (!isDestroyed) setContentView(android.widget.TextView(this).apply {
                gravity = android.view.Gravity.CENTER
                text = getString(android.R.string.dialog_alert_title) + "\n" + failure.message
            })
        }
    }
    private val scene by lazy { PortableScene(intent.getStringExtra("sample") == "S35") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.getFloatArray(CAMERA)?.let { camera ->
            if (camera.size == CAMERA_COMPONENTS) camera.copyInto(scene.parameters)
        }
        setContentView(view)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        // Snapshot only the camera. GPU submission runs outside this lock.
        outState.putFloatArray(CAMERA, synchronized(scene) { scene.parameters.copyOf(CAMERA_COMPONENTS) })
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        view.resume()
    }

    override fun onPause() {
        view.pause()
        super.onPause()
    }

    override fun onDestroy() {
        view.close()
        super.onDestroy()
    }

    private fun open(surface: Surface, events: WindowEvents): AndroidRenderer {
        val requested = intent.getStringExtra("graphics") ?: if (scene.forest) "auto" else "gles"
        require(requested in setOf("auto", "gles", VULKAN))
        val pixels = texture()
        val driver = if (requested == "gles") null else {
            try {
                VulkanFrames(surface, pixels)
            } catch (failure: IllegalStateException) {
                if (requested == VULKAN) throw failure
                Log.w(TAG, "Vulkan unavailable, using GLES", failure)
                null
            } catch (failure: IOException) {
                if (requested == VULKAN) throw failure
                Log.w(TAG, "Vulkan shaders unavailable, using GLES", failure)
                null
            } catch (failure: LinkageError) {
                if (requested == VULKAN) throw failure
                Log.w(TAG, "Vulkan bridge unavailable, using GLES", failure)
                null
            }
        }
        val renderer = driver ?: GlesFrames(surface, scene, pixels)
        Log.i(TAG, if (driver == null) "Selected GLES" else "Selected Vulkan")
        return InteractiveFrames(renderer, events)
    }

    private fun texture(): ByteArray {
        val bitmap = assets.open("arc/samples/control.png").use { checkNotNull(BitmapFactory.decodeStream(it)) }
        try {
            check(bitmap.width == ControlFrame.WIDTH && bitmap.height == ControlFrame.HEIGHT)
            val buffer = ByteBuffer.allocate(bitmap.byteCount)
            bitmap.copyPixelsToBuffer(buffer)
            return buffer.array().also { check(it.contentEquals(scene.pixels)) }
        } finally {
            bitmap.recycle()
        }
    }

    private inner class InteractiveFrames(private val renderer: AndroidRenderer, events: WindowEvents) : AndroidRenderer by renderer {

        private val density = resources.displayMetrics.density
        private var split = resources.displayMetrics.widthPixels / density / 2f
        private val controls = TouchControls(events, STICK_RADIUS) { split }

        override fun draw(frame: RenderFrame) {
            split = frame.width / density / 2f
            val input = controls.read()
            synchronized(scene) { scene.step(input, frame.deltaSeconds) }
            renderer.draw(frame)
        }

        override fun close() {
            controls.close()
            renderer.close()
        }
    }

    private inner class VulkanFrames(surface: Surface, pixels: ByteArray) : AndroidRenderer {

        private val device = VulkanSurface(surface, shader("vert"), shader("frag"),
            RgbaImage(ControlFrame.WIDTH, ControlFrame.HEIGHT, pixels), scene.vertices)

        private fun shader(stage: String) = assets.open("arc/portable.$stage.spv").use { it.readBytes() }

        override fun draw(frame: RenderFrame) = scene.draw(device::triangles)

        override fun present() = device.present()

        override fun close() {
            device.close()
        }
    }

    private companion object {

        const val CAMERA = "arc.camera"
        const val CAMERA_COMPONENTS = 3
        const val VULKAN = "vulkan"
        const val TAG = "Arc"
        const val STICK_RADIUS = 64f
    }
}
