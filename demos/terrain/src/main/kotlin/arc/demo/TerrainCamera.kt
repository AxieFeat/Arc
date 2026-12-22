package arc.demo

import arc.demo.entity.Player
import arc.graphics.Camera
import kotlin.math.asin
import kotlin.math.atan2
import korlibs.math.geom.Vector3F

/**
 * Keep the player at the last playable position while the spectator moves across chunk boundaries.
 */
internal class TerrainCamera(private val player: Player, private val camera: Camera) {

    private var eye: Vector3F? = null
    private var target = camera.position
    private var pitch = 0f
    private var yaw = 0f

    fun activate(playing: Boolean) {
        if (playing) {
            eye?.let { apply(it, pitch, yaw) }
        } else {
            eye = camera.position
            val front = camera.ray.direction
            target = camera.position + front * DISTANCE
            pitch = asin(-front.y.coerceIn(-1f, 1f))
            yaw = atan2(-front.x, -front.z)
        }

        player.active = playing
    }

    fun update(control: SceneCamera, delta: Float) {
        if (control.player) {
            player.handleInput(delta)
        } else {
            control.track(yaw, pitch, DISTANCE, target)
            apply(control.eye, control.pitch, control.yaw)
        }
    }

    private fun apply(point: Vector3F, pitch: Float, yaw: Float) {
        camera.reset()
        camera.fov = player.fov
        camera.position = point
        camera.rotate(-Math.toDegrees(pitch.toDouble()).toFloat(), -Math.toDegrees(yaw.toDouble()).toFloat(), 0f)
        camera.update()
    }

    companion object {

        private const val DISTANCE = 24f
    }
}
