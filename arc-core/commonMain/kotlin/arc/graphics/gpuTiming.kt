package arc.graphics

/**
 * Records a GPU timestamp interval around a block without stalling on a full timer.
 *
 * The block runs exactly once, even when [GpuTimer.begin] cannot reserve a slot.
 * A reserved interval ends on both success and failure. If rendering and ending
 * the interval both fail, the rendering failure remains primary. The caller owns
 * the timer and polls completed durations separately.
 *
 * @param T Result type of the measured block.
 * @param block Commands to record inside the current drawable frame.
 * @return Result of [block], whether or not a timestamp slot was available.
 */
inline fun <T> GpuTimer.measure(block: () -> T): T {
    if (!begin()) return block()
    var failure: Throwable? = null
    try {
        return block()
    } catch (error: Throwable) {
        failure = error
        throw error
    } finally {
        if (failure == null) {
            end()
        } else {
            try {
                end()
            } catch (error: Throwable) {
                failure.addSuppressed(error)
            }
        }
    }
}
