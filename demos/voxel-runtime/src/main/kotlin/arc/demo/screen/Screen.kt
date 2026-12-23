package arc.demo.screen

import arc.demo.VoxelGame
import arc.graphics.Camera
import kotlin.math.roundToInt
import kotlin.time.DurationUnit
import kotlin.time.TimeSource

/**
 * A voxel demo screen with its own camera and frame statistics.
 *
 * @param id Screen identifier within the demo.
 */
abstract class Screen(val id: String) {

    /** Application owned by the voxel game. */
    protected val application = VoxelGame.application

    /** Camera used by the player and the shader uniform providers. */
    val camera = Camera.of(INITIAL_FOV, application.window.width.toFloat(), application.window.height.toFloat())

    private val child = mutableSetOf<Screen>()
    private val clock = TimeSource.Monotonic.markNow()
    private val timing = FrameTiming()

    /** Seconds since the previous frame, or zero on the first frame after a pause. */
    protected val delta get() = timing.delta

    /** Average frames per second over the last completed sampling interval. */
    protected val fps get() = timing.fps

    /** Title of the shared application window. */
    protected var name: String
        get() = application.window.name
        set(value) {
            application.window.name = value
        }

    /** CPU time in milliseconds spent rendering the previous frame, including child screens. */
    protected var frameTime = 0.0
        private set

    /** Render [screen] after this screen. The caller retains ownership. */
    protected fun addChild(screen: Screen) {
        child.add(screen)
    }

    /** Stop rendering [screen] without releasing its resources. */
    protected fun removeChild(screen: Screen) {
        child.remove(screen)
    }

    internal fun pause() {
        timing.reset()
        child.forEach { it.pause() }
    }

    /** Update the camera viewport and render this screen and its children. */
    fun render() {
        val start = clock.elapsedNow()
        timing.begin(start)
        camera.updateAspect(application.window.width, application.window.height)

        doRender()
        child.forEach { it.render() }

        val elapsed = (clock.elapsedNow() - start).toDouble(DurationUnit.MILLISECONDS)
        frameTime = (elapsed * PRECISION).roundToInt() / PRECISION
    }

    /** Draw this screen inside the frame opened by the voxel game. */
    abstract fun doRender()

    /** Release resources owned by this screen before the application closes. */
    abstract fun release()

    private companion object {

        const val INITIAL_FOV = 45f
        const val PRECISION = 100.0
    }
}
