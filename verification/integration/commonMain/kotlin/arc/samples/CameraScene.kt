package arc.samples

import arc.graphics.Camera
import arc.input.CameraActions
import korlibs.math.geom.Vector3F

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
internal class CameraScene(width: Int, height: Int) {

    val camera = Camera.of(60f, width.toFloat(), height.toFloat())

    init {
        reset()
    }

    fun reset() {
        camera.reset()
        camera.position = Vector3F(0f, 0f, 3f)
        camera.update()
    }

    fun step(actions: CameraActions, seconds: Float) {
        val direction = actions.horizontal(camera.ray.direction)
        camera.position += direction * (2.5f * seconds)
        actions.rotate(camera, 0.25f)
        camera.update()
    }

    fun replay(frames: List<CameraFrame>) {
        reset()
        for (frame in frames) {
            step(frame.actions, frame.deltaNanos / 1_000_000_000f)
        }
    }
}
