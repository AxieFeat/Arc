package arc.demo

import arc.input.KeyCode
import arc.window.FocusEvent
import arc.window.KeyAction
import arc.window.KeyboardEvent
import arc.window.PointerButton
import arc.window.PointerMotion
import arc.window.PointerWheel
import arc.window.WindowEvent
import arc.window.WindowEvents
import kotlin.math.cos
import kotlin.math.sin
import korlibs.math.geom.Vector3F as V

/**
 * Orbit follows the requested subject. Flight retains the last world-space pose independently of animation.
 */
class SceneCamera internal constructor(private val events: WindowEvents) {

    private var anchorX = 0.0
    private var anchorY = 0.0
    private var dragging = false
    private var initialized = false
    private var manual = false
    private var scale = 1f
    private var dolly = 0f
    private var direction = V(0f, 0f, 1f)
    private var baseDistance = 1f

    var yaw = 0f
        private set
    var pitch = 0f
        private set
    var eye = V(0f, 0f, 0f)
        private set
    internal val orbitDistance get() = baseDistance * scale
    val backward get() = direction
    val right get() = V(cos(yaw), 0f, -sin(yaw))
    val vertical get() = V(-sin(yaw) * sin(pitch), cos(pitch), -cos(yaw) * sin(pitch))

    var free = false
        private set
    var subjectKeys = false
    var player = false
        private set
    private var playerControl: ((Boolean) -> Unit)? = null

    fun playerMode(control: (Boolean) -> Unit) {
        playerControl = control
        player = true
        control(true)
    }

    fun toggle() {
        dragging = false
        when {
            player -> {
                player = false
                playerControl?.invoke(false)
                reset()
            }
            free && playerControl != null -> {
                free = false
                player = true
                playerControl?.invoke(true)
            }
            else -> {
                free = !free
                if (!free) reset()
            }
        }
    }

    fun reset() {
        manual = false
        initialized = false
        scale = 1f
        dolly = 0f
        dragging = false
    }

    fun track(azimuth: Float, elevation: Float, distance: Float, target: V) {
        if (free && initialized) return
        baseDistance = distance
        if (!manual || !initialized) {
            yaw = azimuth
            pitch = elevation
        }

        initialized = true
        orient()
        eye = target + direction * orbitDistance
    }

    internal fun receive(event: WindowEvent): Boolean {
        if (event is KeyboardEvent && event.action == KeyAction.PRESS) {
            when (event.physicalCode) {
                KeyCode.KEY_F.id -> toggle()
                KeyCode.KEY_R.id -> if (!player) reset() else return false
                else -> return false
            }

            return true
        }
        if (player) return false
        when (event) {
            is FocusEvent -> dragging = false
            is PointerButton -> if (event.button == KeyCode.MOUSE_LEFT.id) {
                dragging = event.action == KeyAction.PRESS
                anchorX = event.x
                anchorY = event.y
            }
            is PointerMotion -> if (dragging && events.gameplayButtonDown(KeyCode.MOUSE_LEFT.id)) {
                manual = true
                yaw -= (event.x - anchorX).toFloat() * 0.006f
                val delta = (event.y - anchorY).toFloat() * 0.006f
                pitch = (pitch + delta).coerceIn(-LIMIT, LIMIT)
                anchorX = event.x
                anchorY = event.y
            }
            is PointerWheel -> dolly += event.deltaY.toFloat()
        }

        return false
    }

    internal fun update(delta: Float) {
        if (player || !initialized) return
        val dt = delta.coerceIn(0f, 0.1f)
        val lateral = axis(KeyCode.KEY_D, KeyCode.KEY_A)
        val forward = axis(KeyCode.KEY_W, KeyCode.KEY_S)
        if (free) {
            orient()
            val lift = axis(KeyCode.KEY_E, KeyCode.KEY_Q)
            val velocity = right * lateral - direction * forward + V(0f, lift, 0f)
            val speed = if (events.gameplayKeyDown(KeyCode.KEY_LSHIFT.id)) 1.8f else 0.45f
            if (velocity.lengthSquared > 0f) eye += velocity.normalized() * (dt * baseDistance * speed)
            if (dolly != 0f) eye -= direction * (baseDistance * dolly * 0.06f)
        } else {
            if (!subjectKeys) {
                if (lateral != 0f) manual = true
                yaw += lateral * dt * 1.6f
                dolly += forward * dt * 10f
            }
            scale = (scale * kotlin.math.exp(-0.08f * dolly)).coerceIn(0.08f, 4f)
        }

        dolly = 0f
    }

    private fun axis(positive: KeyCode, negative: KeyCode): Float {
        val a = if (events.gameplayKeyDown(positive.id)) 1f else 0f
        return if (events.gameplayKeyDown(negative.id)) a - 1f else a
    }

    private fun orient() {
        pitch = pitch.coerceIn(-LIMIT, LIMIT)
        direction = V(sin(yaw) * cos(pitch), sin(pitch), cos(yaw) * cos(pitch))
    }

    companion object {

        private const val LIMIT = 1.552f
    }
}
