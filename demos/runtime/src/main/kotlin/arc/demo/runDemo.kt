package arc.demo

import arc.Application
import arc.DriverConfiguration
import arc.ArcObjectProvider
import arc.ArcRuntime
import arc.gl.OpenGL
import arc.gles.OpenGLES
import arc.graphics.RgbaImage
import arc.vk.Vulkan
import arc.window.defaultWindowDriver
import kotlin.time.TimeSource

private const val FRAME_STEP = 1f / 60f
private const val REFERENCE_TIME = 2.75f
private const val MAX_DELTA = 0.1f

fun runDemo(configure: DriverConfiguration.() -> Unit = {}, setup: Demo.() -> Unit) {
    val host = System.getProperty("arc.window", "sdl")
    val graphics = if (host == "egl") "opengles" else System.getProperty("arc.application", "vulkan")
    val count = System.getProperty("arc.demo.frames")?.toInt()
    val name = checkNotNull(System.getProperty("arc.scene"))
    require(count == null || count > 0) { "Frame count must be positive" }
    require(host in setOf("glfw", "sdl", "egl")) { "Unsupported demo window $host" }
    require(graphics in setOf("vulkan", "opengl", "opengles")) { "Unsupported demo renderer $graphics" }
    require(host != "glfw" || graphics != "opengles") { "Select SDL for the embedded profile" }

    ArcObjectProvider.install()
    ArcObjectProvider.bootstrap()
    if (host == "egl") {
        OpenGLES.preload()
    } else {
        ArcRuntime.configure {
            register(defaultWindowDriver(host))
            register(Vulkan)
            register(OpenGL)
            if (host == "sdl") register(OpenGLES)

            window(host)
            graphics(graphics)
            configure()
        }
    }

    val app = Application.find()
    app.init()
    try {
        app.window.name = "Arc   /   $name   ·   ${app.backend.name}"
        app.window.isHidden = count != null
        val probe = java.lang.Boolean.getBoolean("arc.demo.controls")
        when {
            probe -> app.window.resize(1019, 637)
            count == null -> app.window.resize(1280, 760)
            else -> app.window.resize(1024, 640)
        }

        Demo(app, name, graphics == "opengles").use { demo ->
            app.window.events.subscribe(listener = demo::receive).use {
                demo.setup()
                app.renderScene(demo, count)
            }
        }
    } finally {
        app.close()
    }
}

private fun Application.renderScene(scene: Demo, count: Int?) {
    val capture = System.getProperty("arc.demo.capture")
    var previous = TimeSource.Monotonic.markNow()
    var elapsed = 0f
    var drawn = 0
    val limit = count ?: Int.MAX_VALUE

    while (!window.shouldClose() && !scene.finished && drawn < limit) {
        if (!window.metrics.drawable) {
            window.waitEvents()
            previous = TimeSource.Monotonic.markNow()
            continue
        }

        val now = TimeSource.Monotonic.markNow()
        val delta = (now - previous).inWholeNanoseconds.toFloat() / NANOS_PER_SECOND
        previous = now
        if (capture == null) elapsed += minOf(delta, MAX_DELTA)
        else elapsed = REFERENCE_TIME + drawn * FRAME_STEP

        if (capture != null) scene.alternate = drawn in 2..3
        val destination = if (drawn + 1 == limit) capture else null
        if (drawFrame(scene, elapsed, destination)) drawn++
    }

    check(count == null || drawn == count) { "The demo closed before the last frame" }
}

private fun Application.drawFrame(scene: Demo, elapsed: Float, folder: String?): Boolean {
    var image: RgbaImage? = null
    renderContext.beginFrame()
    try {
        if (!window.metrics.drawable) return false

        scene.draw(elapsed)
        // The embedded profile exposes the back buffer until presentation.
        if (folder != null && scene.embedded) image = captureFrame()
    } finally {
        renderContext.endFrame()
    }

    scene.onSubmitted()
    if (folder != null) saveFrame(image ?: captureFrame(), folder)

    return true
}

private const val NANOS_PER_SECOND = 1_000_000_000f
