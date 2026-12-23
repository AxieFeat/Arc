package arc.window.android

import android.os.Handler
import android.view.MotionEvent
import android.view.SurfaceView
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import arc.window.Contact
import arc.window.ContactDevice
import arc.window.ContactPhase
import arc.window.FocusEvent
import arc.window.UnicodeCommit
import arc.window.WindowEvents

internal class AndroidSurfaceInput(
    private val view: SurfaceView,
    private val render: Handler,
    private val events: WindowEvents,
    private val closed: () -> Boolean
) {

    fun focus(value: Boolean) {
        events.enqueue(FocusEvent(value, events.nextSequence(), System.nanoTime(), WINDOW))
        events.drainAutomatically()
    }

    fun onTouchEvent(event: MotionEvent): Boolean {
        if (closed()) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> contact(event, event.actionIndex, ContactPhase.DOWN)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> contact(event, event.actionIndex, ContactPhase.UP)
            MotionEvent.ACTION_MOVE -> repeat(event.pointerCount) { contact(event, it, ContactPhase.MOVE) }
            MotionEvent.ACTION_CANCEL -> repeat(event.pointerCount) { contact(event, it, ContactPhase.CANCEL) }
            else -> return false
        }
        return true
    }

    private fun contact(event: MotionEvent, index: Int, phase: ContactPhase) {
        // MotionEvent is recycled before the render thread receives the event.
        val id = event.getPointerId(index).toLong()
        val density = view.resources.displayMetrics.density
        val x = event.getX(index) / density
        val y = event.getY(index) / density
        val nanos = event.eventTime * NANOS_PER_MILLISECOND
        val device = if (event.getToolType(index) == MotionEvent.TOOL_TYPE_STYLUS) ContactDevice.PEN else ContactDevice.TOUCH
        render.post { events.enqueue(Contact(id, phase, x, y, events.nextSequence(), nanos, WINDOW, device)) }
    }

    fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.inputType = android.text.InputType.TYPE_CLASS_TEXT
        return object : BaseInputConnection(view, false) {

            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                if (closed() || text == null) return false
                val value = text.toString()
                render.post { events.enqueue(UnicodeCommit(value, events.nextSequence(), System.nanoTime(), WINDOW)) }
                return true
            }
        }
    }

    private companion object {

        const val WINDOW = 1L
        const val NANOS_PER_MILLISECOND = 1_000_000L
    }
}
