package arc.raytracing.vk

import arc.graphics.GraphicsBuffer
import arc.graphics.StorageImage
import arc.raytracing.RayTracingPipeline
import arc.raytracing.RayTracingPipelineDescription
import arc.raytracing.RayTracingScene
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.KHRAccelerationStructure as AS
import org.lwjgl.vulkan.KHRRayTracingPipeline as RT
import org.lwjgl.vulkan.VK12 as VK
import org.lwjgl.vulkan.VkDescriptorBufferInfo
import org.lwjgl.vulkan.VkDescriptorImageInfo
import org.lwjgl.vulkan.VkDescriptorSetLayoutBinding
import org.lwjgl.vulkan.VkDescriptorSetLayoutCreateInfo
import org.lwjgl.vulkan.VkPipelineLayoutCreateInfo
import org.lwjgl.vulkan.VkPushConstantRange
import org.lwjgl.vulkan.VkWriteDescriptorSet
import org.lwjgl.vulkan.VkWriteDescriptorSetAccelerationStructureKHR

@Suppress("MagicNumber") // Binding indices must match the ray shader declarations.
internal class VkRayProgram(
    private val owner: VkRays,
    query: String?,
    pipeline: RayTracingPipelineDescription?
) : RayTracingPipeline {

    private val driver = owner.driver
    private val device = driver.handle
    private val point = if (query == null) RT.VK_PIPELINE_BIND_POINT_RAY_TRACING_KHR else VK.VK_PIPELINE_BIND_POINT_COMPUTE
    private val stages = if (query == null) {
        RT.VK_SHADER_STAGE_RAYGEN_BIT_KHR or RT.VK_SHADER_STAGE_MISS_BIT_KHR or
                RT.VK_SHADER_STAGE_CLOSEST_HIT_BIT_KHR or RT.VK_SHADER_STAGE_ANY_HIT_BIT_KHR
    } else VK.VK_SHADER_STAGE_COMPUTE_BIT
    private val types = intArrayOf(
        AS.VK_DESCRIPTOR_TYPE_ACCELERATION_STRUCTURE_KHR, VK.VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, VK.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER
    )
    private var descriptors = VK.VK_NULL_HANDLE
    private var layout = VK.VK_NULL_HANDLE
    private var handle = VK.VK_NULL_HANDLE
    private var closed = false
    private val bindings = RayDescriptorCache()
    override var table: RayTable? = null
        private set

    init {
        try {
            MemoryStack.stackPush().use { stack ->
                val bindings = VkDescriptorSetLayoutBinding.calloc(types.size, stack)
                for (i in types.indices) {
                    bindings[i].binding(i).descriptorCount(1).descriptorType(types[i]).stageFlags(stages)
                }
                val entries = VkDescriptorSetLayoutCreateInfo.calloc(stack).`sType$Default`().pBindings(bindings)
                val result = stack.mallocLong(1)
                checkStatus(VK.vkCreateDescriptorSetLayout(device, entries, null, result), "Create ray descriptors")
                descriptors = result[0]
                val constants = VkPushConstantRange.calloc(1, stack).stageFlags(stages).size(128)
                val info = VkPipelineLayoutCreateInfo.calloc(stack).`sType$Default`().pSetLayouts(stack.longs(descriptors))
                    .pPushConstantRanges(constants)
                checkStatus(VK.vkCreatePipelineLayout(device, info, null, result), "Create ray layout")
                layout = result[0]
                handle = RayStages(driver, layout).create(stack, query, pipeline)
                if (pipeline != null) table = RayTable(owner, handle)
            }
        } catch (failure: Throwable) {
            close()
            throw failure
        }
    }

    override fun traceRays(scene: RayTracingScene, target: StorageImage, storage: GraphicsBuffer, parameters: IntArray) {
        check(!closed)
        require(scene is VkScene && scene.owner === owner)
        scene.checkBuilt()
        require(parameters.size <= 32)
        val command = driver.command
        val (width, height) = driver.extent(target)
        MemoryStack.stackPush().use { stack ->
            val set = descriptorSet(stack, scene, target, storage)
            owner.barrier(stack, command)
            VK.vkCmdBindPipeline(command, point, handle)
            VK.vkCmdBindDescriptorSets(command, point, layout, 0, stack.longs(set), null)
            val values = stack.callocInt(32)
            values.put(0, parameters)
            VK.vkCmdPushConstants(command, layout, stages, 0, values)
            val groups = table
            if (groups == null) VK.vkCmdDispatch(command, (width + 7) / 8, (height + 7) / 8, 1)
            else groups.trace(stack, command, width, height)
            owner.barrier(stack, command)
            driver.publish(target)
        }
    }

    private fun descriptorSet(stack: MemoryStack, scene: VkScene, target: StorageImage, storage: GraphicsBuffer): Long {
        val serial = driver.recordingSerial
        val topHandle = scene.structure.handle
        // Still prepare every resource: image layout, buffer renaming and initialized ranges can change between dispatches.
        val image = driver.storage(target)
        val buffer = driver.storage(storage)
        val cached = bindings.find(serial, topHandle, image, buffer, storage.size)
        if (cached != VK.VK_NULL_HANDLE) return cached

        bindings.prepare(serial, topHandle, image, buffer, storage.size)
        val set = driver.descriptorSet(stack, descriptors)
        val writes = VkWriteDescriptorSet.calloc(types.size, stack)
        for (i in types.indices) {
            writes[i].`sType$Default`().dstSet(set).dstBinding(i).descriptorCount(1).descriptorType(types[i])
        }
        val top = VkWriteDescriptorSetAccelerationStructureKHR.calloc(stack).`sType$Default`()
            .pAccelerationStructures(stack.longs(topHandle))
        writes[0].pNext(top)
        writes[1].pImageInfo(VkDescriptorImageInfo.calloc(1, stack).imageView(image).imageLayout(VK.VK_IMAGE_LAYOUT_GENERAL))
        writes[2].pBufferInfo(VkDescriptorBufferInfo.calloc(1, stack).buffer(buffer).range(storage.size))
        VK.vkUpdateDescriptorSets(device, writes, null)
        bindings.publish(set)
        return set
    }

    override fun close() {
        if (closed) return
        closed = true
        table?.close()
        driver.retire {
            VK.vkDestroyPipeline(device, handle, null)
            VK.vkDestroyPipelineLayout(device, layout, null)
            VK.vkDestroyDescriptorSetLayout(device, descriptors, null)
        }
        owner.forget(this)
    }
}
