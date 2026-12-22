package arc.demo.world.block

import arc.model.Model

/** Places a private instance at a world-space block coordinate without translating the caller's model. */
internal fun Model.placedAt(x: Int, y: Int, z: Int): Model {
    val placed = copy()
    placed.translate(x.toFloat(), y.toFloat(), z.toFloat())
    return placed
}
