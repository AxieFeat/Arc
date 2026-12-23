package arc.raytracing.vk

import arc.graphics.GraphicsDevice
import arc.graphics.vertex.Mesh
import arc.raytracing.GeometryUsage
import arc.raytracing.RayTracingDevice
import arc.raytracing.RayTracingGeometry
import arc.raytracing.RayTracingPipeline
import arc.raytracing.RayTracingPipelineDescription
import arc.raytracing.RayTracingScene
import arc.raytracing.RayTracingStats
import arc.util.pattern.Cleanable
import arc.vk.VulkanAccess
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK12 as VK
import org.lwjgl.vulkan.VkCommandBuffer
import org.lwjgl.vulkan.VkMemoryBarrier

fun GraphicsDevice.vulkanRayTracing(): RayTracingDevice {
    require(capabilities.accelerationStructures)
    return VkRays(VulkanAccess(this, 1), capabilities.rayQuery, capabilities.rayPipeline)
}

internal class VkRays(val driver: VulkanAccess, query: Boolean, pipeline: Boolean) : RayTracingDevice, Cleanable {

    val limits = RayLimits(driver, query, pipeline)
    override val capabilities = limits.capabilities
    override val stats = RayTracingStats()
    private val owned = linkedSetOf<AutoCloseable>()
    private val cache = mutableMapOf<Mesh, VkGeometry>()
    private var scratch: VulkanAccess.Allocation? = null
    private var closed = false

    init {
        driver.track(this)
    }

    override fun createGeometry(mesh: Mesh, usage: GeometryUsage): RayTracingGeometry {
        checkOpen()
        if (usage == GeometryUsage.STATIC) cache[mesh]?.let { return it }

        val geometry = VkGeometry(this, mesh, usage)
        try {
            geometry.rebuild()
        } catch (failure: Throwable) {
            geometry.close()
            throw failure
        }
        if (usage == GeometryUsage.STATIC) cache[mesh] = geometry
        owned.add(geometry)
        return geometry
    }

    override fun createScene(): RayTracingScene {
        checkOpen()
        return VkScene(this).also { owned.add(it) }
    }

    override fun createQuery(source: String): RayTracingPipeline {
        checkOpen()
        require(capabilities.query) { "Ray query is unavailable" }
        return VkRayProgram(this, source, null).also { owned.add(it) }
    }

    override fun createPipeline(description: RayTracingPipelineDescription): RayTracingPipeline {
        checkOpen()
        require(capabilities.pipeline) { "Ray tracing pipeline is unavailable" }
        require(description.recursion in 1..capabilities.maxRecursion)
        return VkRayProgram(this, null, description).also { owned.add(it) }
    }

    fun scratch(bytes: Long): Long {
        val alignment = capabilities.scratchAlignment
        val required = maxOf(1L, bytes) + alignment - 1
        if ((scratch?.size ?: 0) < required) {
            val next = driver.allocate(required, VK.VK_BUFFER_USAGE_STORAGE_BUFFER_BIT)
            scratch?.close()
            scratch = next
            stats.scratchBytes = required
        }
        return checkNotNull(scratch).address.align(alignment)
    }

    fun barrier(stack: MemoryStack, command: VkCommandBuffer) {
        val access = VK.VK_ACCESS_MEMORY_WRITE_BIT or VK.VK_ACCESS_MEMORY_READ_BIT
        val all = VK.VK_PIPELINE_STAGE_ALL_COMMANDS_BIT
        val memory = VkMemoryBarrier.calloc(1, stack).`sType$Default`().srcAccessMask(access).dstAccessMask(access)
        VK.vkCmdPipelineBarrier(command, all, all, 0, memory, null, null)
    }

    fun checkOpen() {
        check(!closed) { "Closed ray tracing device" }
    }

    fun forget(resource: AutoCloseable) {
        owned.remove(resource)
        if (resource is VkGeometry && cache[resource.mesh] === resource) cache.remove(resource.mesh)
    }

    override fun close() = cleanup()

    override fun cleanup() {
        if (closed) return
        closed = true
        owned.toList().asReversed().forEach { it.close() }
        scratch?.close()
        stats.scratchBytes = 0
        driver.release(this) {}
    }
}
