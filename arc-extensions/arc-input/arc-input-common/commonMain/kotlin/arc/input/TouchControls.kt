package arc.input

import arc.window.Contact
import arc.window.ContactPhase
import arc.window.FocusEvent
import arc.window.WindowEvents
import korlibs.math.geom.Vector2F

/**
 * The left contact controls movement. A simultaneous right contact controls the camera.
 */
class TouchControls(
    private val events: WindowEvents,
    private val radius: Float,
    private val split: () -> Float
) : AutoCloseable {

    private var stick: Contact? = null
    private var pointer: Contact? = null
    private var move = ZERO
    private var look = ZERO
    private val listener: AutoCloseable
    private val closing: AutoCloseable

    init {
        require(radius > 0f)
        listener = events.subscribe { event ->
            when (event) {
                is FocusEvent -> if (!event.focused) reset()
                is Contact -> if (events.focused) handle(event)
            }
            false
        }
        closing = events.onClose(::reset)
    }

    private fun handle(event: Contact) {
        val origin = stick
        val last = pointer
        when {
            event.phase == ContactPhase.DOWN -> {
                begin(event)
            }
            origin != null && origin.id == event.id -> {
                val axes = Vector2F((event.x - origin.x) / radius, (origin.y - event.y) / radius)
                move = when {
                    event.ended -> ZERO
                    axes.lengthSquared > 1f -> axes.normalized
                    else -> axes
                }
                if (event.ended) stick = null
            }
            last != null && last.id == event.id -> {
                if (event.phase == ContactPhase.CANCEL) look = ZERO
                else look += Vector2F(event.x - last.x, event.y - last.y)
                pointer = if (event.ended) null else event
            }
        }
    }

    private fun begin(event: Contact) {
        if (event.x < split()) {
            if (stick == null) stick = event
        } else if (pointer == null) pointer = event
    }

    fun read(): CameraActions {
        if (stick?.let { !events.gameplayContactDown(it.id) } == true) {
            move = ZERO
            stick = null
        }
        if (pointer?.let { !events.gameplayContactDown(it.id) } == true) {
            look = ZERO
            pointer = null
        }
        val actions = CameraActions(move, look, pointer != null || look != ZERO)
        look = ZERO
        return actions
    }

    fun reset() {
        stick = null
        pointer = null
        move = ZERO
        look = ZERO
    }

    override fun close() {
        listener.close()
        closing.close()
        reset()
    }

    private companion object {

        val ZERO = Vector2F(0f, 0f)
    }
}
