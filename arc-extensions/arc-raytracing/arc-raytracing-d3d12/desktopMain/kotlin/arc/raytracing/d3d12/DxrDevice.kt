package arc.raytracing.d3d12

import arc.d3d.D3dAccess
import arc.graphics.GraphicsBuffer
import arc.graphics.GraphicsDevice
import arc.graphics.StorageImage
import arc.graphics.vertex.Mesh
import arc.raytracing.GeometryUsage
import arc.raytracing.RayScene
import arc.raytracing.RayTracingCapabilities
import arc.raytracing.RayTracingDevice
import arc.raytracing.RayTracingGeometry
import arc.raytracing.RayTracingPipeline
import arc.raytracing.RayTracingPipelineDescription
import arc.raytracing.RayTracingScene
import arc.raytracing.RayTracingShaderTable
import arc.raytracing.RayTracingStats
import arc.raytracing.RayTriangles

fun GraphicsDevice.dxr(): RayTracingDevice {
    require(capabilities.accelerationStructures) { "DXR is unavailable or disabled" }
    return DxrDevice(D3dAccess(this, 1), capabilities.rayQuery, capabilities.rayPipeline)
}

@Suppress("MagicNumber")
private class DxrDevice(val driver: D3dAccess, query: Boolean, pipeline: Boolean) : RayTracingDevice {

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

    /** Generation uses the form /path/to/library.dxil#export. The other exports share that library. */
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

private class Structure(private val owner: DxrDevice, private val top: Boolean) {

    val id = owner.driver.allocate()
    private var bytes = 0L

    fun build(words: IntArray, refit: Boolean) {
        owner.driver.checkFrame()
        val values = owner.driver.bridge.acceleration(id, top, refit, words)
        val stats = owner.stats
        stats.accelerationBytes += values[0] - bytes
        bytes = values[0]
        stats.scratchBytes = values[1]
        when {
            values[2] == 1L -> stats.refits++
            top -> stats.sceneBuilds++
            else -> stats.geometryBuilds++
        }
    }

    fun release(resource: AutoCloseable) {
        owner.stats.accelerationBytes -= bytes
        owner.release(resource, id)
    }
}

private class Geometry(
    val owner: DxrDevice,
    override val mesh: Mesh,
    private val usage: GeometryUsage
) : RayTracingGeometry {

    val structure = Structure(owner, false)
    var revision = 0L
        private set

    override fun rebuild(topologyChanged: Boolean) {
        check(revision >= 0)
        val input = RayTriangles(mesh, owner.capabilities.maxTriangles)
        val vertices = owner.driver.geometry(input.range.buffer, input.range.offset, input.vertexBytes)
        val index = input.indices
        val indices = index?.let { owner.driver.geometry(it.range.buffer, it.offset, it.activeBytes) }
        structure.build(intArrayOf(
            vertices, input.offset.toInt(), input.layout.stride, input.stream.vertices - input.bias,
            indices ?: 0, index?.offset?.toInt() ?: 0, index?.type?.bytes ?: 0, index?.count ?: 0,
            if (usage == GeometryUsage.DYNAMIC) 1 else 0
        ), !topologyChanged)
        revision++
    }

    override fun close() {
        if (revision < 0) return
        revision = -1L
        structure.release(this)
    }
}

private class Scene(val owner: DxrDevice) : RayScene(owner.capabilities.maxInstances) {

    val structure = Structure(owner, true)

    override fun revision(geometry: RayTracingGeometry): Long {
        require(geometry is Geometry && geometry.owner === owner && geometry.revision > 0) { "Foreign or closed geometry" }
        return geometry.revision
    }

    @Suppress("MagicNumber")
    override fun record(refit: Boolean) {
        val words = IntArray(instances.size * 14)
        var offset = 0
        for (instance in instances) {
            revision(instance.geometry)
            with(instance.transform) {
                words[offset++] = v00.toBits()
                words[offset++] = v01.toBits()
                words[offset++] = v02.toBits()
                words[offset++] = v03.toBits()
                words[offset++] = v10.toBits()
                words[offset++] = v11.toBits()
                words[offset++] = v12.toBits()
                words[offset++] = v13.toBits()
                words[offset++] = v20.toBits()
                words[offset++] = v21.toBits()
                words[offset++] = v22.toBits()
                words[offset++] = v23.toBits()
            }
            words[offset++] = instance.id or (instance.mask shl 24)
            words[offset++] = (instance.geometry as Geometry).structure.id
        }
        structure.build(words, refit)
    }

    override fun destroy() = structure.release(this)
}

private object ShaderTable : RayTracingShaderTable {

    override val stride = 64
    override val alignment = 64
}

private class Program(
    private val owner: DxrDevice,
    path: String,
    exports: Array<String>,
    recursion: Int
) : RayTracingPipeline {

    private val driver = owner.driver
    private val id = driver.allocate()
    private var closed = false
    override val table = if (exports.isEmpty()) null else ShaderTable

    init {
        val code = checkNotNull(javaClass.getResourceAsStream(path)) { "Missing DXIL library $path" }.use { it.readBytes() }
        driver.bridge.rayProgram(id, code, exports, recursion)
    }

    override fun traceRays(scene: RayTracingScene, target: StorageImage, storage: GraphicsBuffer, parameters: IntArray) {
        check(!closed)
        driver.checkFrame()
        require(scene is Scene && scene.owner === owner)
        scene.checkBuilt()
        driver.bridge.trace(id, scene.structure.id, driver.storage(target), driver.storage(storage), parameters)
    }

    override fun close() {
        if (closed) return
        closed = true
        owner.release(this, id)
    }
}
