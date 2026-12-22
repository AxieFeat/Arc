package arc.raytracing.d3d12

import arc.graphics.GraphicsBuffer
import arc.graphics.StorageImage
import arc.raytracing.RayTracingPipeline
import arc.raytracing.RayTracingScene

private const val MAX_PARAMETER_WORDS = 32

internal class Program(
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
        require(parameters.size <= MAX_PARAMETER_WORDS) { "DXR accepts at most $MAX_PARAMETER_WORDS parameter words" }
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
