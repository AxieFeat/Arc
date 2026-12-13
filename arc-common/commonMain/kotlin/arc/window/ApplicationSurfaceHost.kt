package arc.window

import arc.Application

/**
 * Adapts an initialized application. Its owner closes the application after the session.
 */
class ApplicationSurfaceHost(private val application: Application) : SurfaceHost {

    private var lastDevice = 0L
    private var lastSurface = 0L
    private var lastWidth = 0
    private var lastHeight = 0
    private var attached = true

    override var surfaceGeneration = 0L
        private set

    override val deviceGeneration: Long
        get() = application.renderContext.resourceGeneration

    override val width: Int
        get() = application.window.width

    override val height: Int
        get() = application.window.height

    override val isAvailable: Boolean
        get() = attached && application.window.metrics.drawable

    /**
     * Stop acquiring frames while keeping the window and device alive. Call between frames.
     */
    fun detachSurface() {
        if (!attached) return
        application.renderContext.releaseSurface()
        attached = false
        lastWidth = 0
    }

    /**
     * Allow the next frame to acquire a new drawable, even when the size is unchanged.
     */
    fun attachSurface() {
        attached = true
    }

    override fun onIdle() {
        if (isAvailable) {
            application.window.pollEvents()
        } else {
            lastWidth = 0
            application.window.waitEvents()
        }
    }

    override fun beginFrame() {
        val context = application.renderContext
        context.beginFrame()

        // A focus change alone must not invalidate framebuffer attachments.
        val resized = lastWidth != width || lastHeight != height
        if (resized || lastDevice != deviceGeneration || lastSurface != context.surfaceGeneration) {
            lastDevice = deviceGeneration
            lastSurface = context.surfaceGeneration
            lastWidth = width
            lastHeight = height
            surfaceGeneration++
        }
    }

    override fun endFrame() {
        application.renderContext.endFrame()
    }
}
