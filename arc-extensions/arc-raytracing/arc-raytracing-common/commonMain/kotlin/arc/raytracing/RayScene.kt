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
    val instances: Collection<RayTracingInstance> get() = entries.values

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
                if (field != value) dirty = true
                field = value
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
