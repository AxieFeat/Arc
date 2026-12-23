package arc.raytracing

import korlibs.math.geom.Matrix4

/**
 * Instance IDs, masks and revisions are independent of the native acceleration structure layout.
 */
@Suppress("MagicNumber") // Indices follow the packed instance transform.
abstract class RayScene(private val limit: Int) : RayTracingScene {

    private val entries = linkedMapOf<Int, Instance>()
    private var topology = true
    private var dirty = true
    private var closed = false

    /** Live read-only view. Membership changes must use [add] and [remove]. */
    val instances: Collection<RayTracingInstance> = object : AbstractCollection<RayTracingInstance>() {

        override val size get() = entries.size

        override fun iterator(): Iterator<RayTracingInstance> {
            val source = entries.values.iterator()
            return object : Iterator<RayTracingInstance> {
                override fun hasNext() = source.hasNext()
                override fun next(): RayTracingInstance {
                    if (!hasNext()) throw NoSuchElementException()
                    return source.next()
                }
            }
        }
    }

    protected abstract fun revision(geometry: RayTracingGeometry): Long
    protected abstract fun record(refit: Boolean)
    protected abstract fun destroy()

    private inner class Instance(
        override val geometry: RayTracingGeometry,
        override val id: Int,
        transform: Matrix4,
        mask: Int
    ) : RayTracingInstance {

        var version = -1L
        override var transform = transform
            set(value) {
                check(!closed && entries[id] === this)
                if (field != value) {
                    value.requireRayTransform()
                    dirty = true
                    field = value
                }
            }
        override var mask = mask
            set(value) {
                check(!closed && entries[id] === this)
                require(value in 0..255)
                if (field != value) dirty = true
                field = value
            }
    }

    override fun add(geometry: RayTracingGeometry, transform: Matrix4, id: Int, mask: Int): RayTracingInstance {
        check(!closed)
        require(id in 0..0xffffff && mask in 0..255 && id !in entries && entries.size < limit)
        transform.requireRayTransform()
        revision(geometry)
        val instance = Instance(geometry, id, transform, mask)
        topology = true
        entries[id] = instance
        return instance
    }

    override fun remove(instance: RayTracingInstance) {
        check(!closed && entries[instance.id] === instance)
        entries.remove(instance.id)
        topology = true
    }

    override fun build() {
        check(!closed)
        record(false)
        commit()
    }

    override fun update() {
        check(!closed)
        if (topology) return build()
        if (!dirty && entries.values.none { it.version != revision(it.geometry) }) return
        record(true)
        commit()
    }

    private fun commit() {
        entries.values.forEach { it.version = revision(it.geometry) }
        topology = false
        dirty = false
    }

    fun checkBuilt() {
        check(!closed && !topology && !dirty && entries.values.all { it.version == revision(it.geometry) }) {
            "Update the ray scene before tracing"
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        entries.clear()
        destroy()
    }
}

/** Native acceleration structures store the upper 3x4 of an invertible affine transform. */
private fun Matrix4.requireRayTransform() {
    require(v30 == 0f && v31 == 0f && v32 == 0f && v33 == 1f) { "Expected an affine instance transform" }
    for (index in 0 until 16) {
        require(getAtIndex(index).isFinite()) { "Non-finite instance transform" }
    }
    // Evaluate the 3x3 determinant in Double to avoid overflow/underflow for finite Float scales.
    val determinant = v00.toDouble() * (v11.toDouble() * v22 - v12.toDouble() * v21) -
            v01.toDouble() * (v10.toDouble() * v22 - v12.toDouble() * v20) +
            v02.toDouble() * (v10.toDouble() * v21 - v11.toDouble() * v20)
    require(determinant != 0.0) { "Singular instance transform" }
}
