package arc.samples

import arc.input.CameraActions

/**
 * One simulation step. Store resolved actions so a replay needs no window, layout or clock.
 */
internal data class CameraFrame(val deltaNanos: Long, val actions: CameraActions) {

    init {
        require(deltaNanos >= 0)
        require(actions.move.x.isFinite() && actions.move.y.isFinite())
        require(actions.look.x.isFinite() && actions.look.y.isFinite())
    }
}
