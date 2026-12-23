package arc.window.android

import arc.graphics.RenderFrame

/**
 * All callbacks, including disposal, run on the render looper.
 */
interface AndroidRenderer : AutoCloseable {

    fun draw(frame: RenderFrame)

    /**
     * Return false after surface or device loss.
     *
     * @return True if the frame was presented successfully.
     */
    fun present(): Boolean
}
