package arc.window

/**
 * Desktop OpenGL version requested before the window is created.
 */
data class OpenGLSurfaceRequest(val major: Int, val minor: Int) : SurfaceRequest
