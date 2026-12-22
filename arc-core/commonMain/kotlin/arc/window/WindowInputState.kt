package arc.window

/**
 * Keeps consumed gestures masked until release, even after their listener has closed.
 */
internal class WindowInputState {

    data class Boundary(val priority: Int, val order: Long) {

        fun allows(priority: Int, order: Long): Boolean = when {
            priority > this.priority -> true
            priority < this.priority -> false
            else -> order <= this.order
        }
    }

    private val contacts = mutableSetOf<Long>()
    private val blockedContacts = mutableMapOf<Long, Boundary>()
    private val keys = mutableSetOf<Int>()
    private val buttons = mutableSetOf<Int>()
    private val blockedKeys = mutableMapOf<Int, Boundary>()
    private val blockedButtons = mutableMapOf<Int, Boundary>()

    private var dragBoundary: Boundary? = null

    var focused = true
        private set

    fun beforeDelivery(event: WindowEvent) {
        if (event is FocusEvent) {
            focused = event.focused
            if (!focused) clear()
        }
        if (!focused) return

        when (event) {
            is Contact -> if (event.ended) {
                contacts.remove(event.id)
                blockedContacts.remove(event.id)
            } else if (event.phase == ContactPhase.DOWN) {
                contacts.add(event.id)
            }

            is KeyboardEvent -> if (event.action == KeyAction.RELEASE) {
                keys.remove(event.physicalCode)
                blockedKeys.remove(event.physicalCode)
            } else if (event.action == KeyAction.PRESS) {
                keys.add(event.physicalCode)
            }

            is PointerButton -> if (event.action == KeyAction.RELEASE) {
                buttons.remove(event.button)
                val previous = blockedButtons.remove(event.button)
                if (previous != null && previous == dragBoundary) {
                    dragBoundary = blockedButtons.values.reduceOrNull(::tighter)
                }
            } else if (event.action == KeyAction.PRESS) {
                buttons.add(event.button)
            }
        }
    }

    fun boundary(event: WindowEvent): Boundary? = when (event) {
        is Contact -> blockedContacts[event.id]
        is KeyboardEvent -> blockedKeys[event.physicalCode]
        is PointerButton -> blockedButtons[event.button]
        is PointerMotion -> dragBoundary
        else -> null
    }

    fun consumed(event: WindowEvent, consumer: Boundary) {
        if (!focused) return

        // A callback can tighten the mask while handling this event.
        when (event) {
            is Contact -> if (!event.ended) {
                blockedContacts[event.id] = tighter(blockedContacts[event.id], consumer)
            }

            is KeyboardEvent -> if (event.action != KeyAction.RELEASE) {
                blockedKeys[event.physicalCode] = tighter(blockedKeys[event.physicalCode], consumer)
            }

            is PointerButton -> if (event.action != KeyAction.RELEASE) {
                blockButton(event.button, consumer)
            }
        }
    }

    private fun blockButton(button: Int, boundary: Boundary) {
        val next = tighter(blockedButtons[button], boundary)
        blockedButtons[button] = next
        dragBoundary = tighter(dragBoundary, next)
    }

    fun gameplayContactDown(id: Long) = id in contacts && id !in blockedContacts

    fun gameplayKeyDown(physicalCode: Int) = physicalCode in keys && physicalCode !in blockedKeys

    fun gameplayButtonDown(button: Int) = button in buttons && button !in blockedButtons

    fun maskAll(priority: Int) {
        val boundary = Boundary(priority, Long.MAX_VALUE)
        contacts.forEach { blockedContacts[it] = tighter(blockedContacts[it], boundary) }
        keys.forEach { blockedKeys[it] = tighter(blockedKeys[it], boundary) }
        buttons.forEach { blockButton(it, boundary) }
    }

    fun clear() {
        contacts.clear()
        blockedContacts.clear()
        keys.clear()
        buttons.clear()
        blockedKeys.clear()
        blockedButtons.clear()
        dragBoundary = null
    }

    private fun tighter(first: Boundary?, second: Boundary): Boundary = when {
        first == null -> second
        first.priority > second.priority -> first
        first.priority < second.priority -> second
        first.order < second.order -> first
        else -> second
    }
}
