package arc.window

/**
 * Keep legacy window handlers below UI and gameplay listeners.
 */
fun Window.forwardPointerEvents() {
    events.subscribe(priority = Int.MIN_VALUE) { event ->
        when (event) {
            is PointerMotion -> handler.cursorMove(event.x, event.y)
            is PointerWheel -> handler.scroll(event.deltaX, event.deltaY)
            is PointerBoundary -> if (event.entered) handler.cursorEntered() else handler.cursorLeaved()
        }
        false
    }
}
