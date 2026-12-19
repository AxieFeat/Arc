package arc.raytracing.d3d12

import arc.d3d.D3dAccess
import arc.graphics.vertex.Mesh
import arc.raytracing.GeometryUsage
import arc.raytracing.RayTracingCapabilities
import arc.raytracing.RayTracingDevice
import arc.raytracing.RayTracingGeometry
import arc.raytracing.RayTracingPipeline
import arc.raytracing.RayTracingPipelineDescription
import arc.raytracing.RayTracingScene
import arc.raytracing.RayTracingStats

@Suppress("MagicNumber") // Field offsets are shared with the DXR bridge.
internal class DxrDevice(val driver: D3dAccess, query: Boolean, pipeline: Boolean) : RayTracingDevice {

    override val capabilities = RayTracingCapabilities(query, pipeline, if (pipeline) 31 else 0, 1 shl 24, 1 shl 29, 256)
    override val stats = RayTracingStats()
    private val cache = mutableMapOf<Mesh, Geometry>()
    private val owned = linkedSetOf<AutoCloseable>()
    private var closed = false

    override fun createGeometry(mesh: Mesh, usage: GeometryUsage): RayTracingGeometry {
        check(!closed)
        if (usage == GeometryUsage.STATIC) cache[mesh]?.let { return it }

        val geometry = Geometry(this, mesh, usage)
        try {
            geometry.rebuild()
        } catch (failure: Throwable) {
            geometry.close()
            throw failure
        }
        owned.add(geometry)
        if (usage == GeometryUsage.STATIC) cache[mesh] = geometry
        return geometry
    }

    override fun createScene(): RayTracingScene {
        check(!closed)
        return Scene(this).also { owned.add(it) }
    }

    override fun createQuery(source: String): RayTracingPipeline {
        check(!closed && capabilities.query) { "Inline ray query requires DXR 1.1 and SM 6.5" }
        return Program(this, source, emptyArray(), 0).also { owned.add(it) }
    }

    /**
     * Generation uses the form /path/to/library.dxil#export. The other exports share that library.
     *
     * @param description Resource layout and creation options.
     *
     * @return Ray tracing pipeline for the supplied shader configuration.
     */
    override fun createPipeline(description: RayTracingPipelineDescription): RayTracingPipeline {
        check(!closed && capabilities.pipeline) { "Ray tracing pipeline requires DXR 1.0 and SM 6.3" }
        require(description.recursion in 1..capabilities.maxRecursion && '#' in description.generation)
        val library = description.generation.substringBefore('#')
        val names = listOfNotNull(
            description.generation.substringAfter('#'), description.miss, description.closestHit, description.anyHit
        )
        require(names.all { it.isNotBlank() })
        return Program(this, library, names.toTypedArray(), description.recursion).also { owned.add(it) }
    }

    fun release(resource: AutoCloseable, id: Int) {
        driver.release(id)
        owned.remove(resource)
        if (resource is Geometry && cache[resource.mesh] === resource) cache.remove(resource.mesh)
    }

    override fun close() {
        if (closed) return
        closed = true
        owned.toList().asReversed().forEach { it.close() }
    }
}
