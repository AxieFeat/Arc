package arc.vk.device

import arc.ArcRuntime
import arc.graphics.FeaturePolicy
import arc.graphics.StageCapabilities
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.EXTMeshShader as Mesh
import org.lwjgl.vulkan.VK12 as VK
import org.lwjgl.vulkan.VkPhysicalDevice
import org.lwjgl.vulkan.VkPhysicalDeviceFeatures2
import org.lwjgl.vulkan.VkPhysicalDeviceMeshShaderFeaturesEXT
import org.lwjgl.vulkan.VkPhysicalDeviceMeshShaderPropertiesEXT
import org.lwjgl.vulkan.VkPhysicalDeviceProperties2
import org.lwjgl.vulkan.VkPhysicalDeviceSubgroupProperties
import org.lwjgl.vulkan.VkPhysicalDeviceVulkan12Features

/**
 * Probe only explicit requests. Additional stages do not change the default device.
 *
 * @param api Vulkan API version selected for this device.
 * @param queues Queue flags for the selected family.
 * @param compute Whether the selected queue supports compute commands.
 * @param extensions Device extensions available to the backend.
 *
 * @return Procedural stages supported by the selected device and queues.
 */
internal fun VkPhysicalDevice.inspectStages(api: Int, queues: Int, compute: Boolean, extensions: Set<String>): StageCapabilities {
    if (!compute || api < VK.VK_API_VERSION_1_2 || ArcRuntime.requested("surfaceStages") == FeaturePolicy.DISABLED) {
        return StageCapabilities()
    }
    MemoryStack.stackPush().use { stack ->
        val core = VkPhysicalDeviceVulkan12Features.calloc(stack).`sType$Default`()
        val mesh = VkPhysicalDeviceMeshShaderFeaturesEXT.calloc(stack).`sType$Default`()
        val features = VkPhysicalDeviceFeatures2.calloc(stack).`sType$Default`().pNext(core)
        val subgroup = VkPhysicalDeviceSubgroupProperties.calloc(stack).`sType$Default`()
        val limits = VkPhysicalDeviceMeshShaderPropertiesEXT.calloc(stack).`sType$Default`()
        val properties = VkPhysicalDeviceProperties2.calloc(stack).`sType$Default`().pNext(subgroup)
        if (Mesh.VK_EXT_MESH_SHADER_EXTENSION_NAME in extensions) {
            features.pNext(mesh)
            properties.pNext(limits)
        }
        VK.vkGetPhysicalDeviceFeatures2(this, features)
        VK.vkGetPhysicalDeviceProperties2(this, properties)
        val arithmetic = subgroup.supportedOperations() and VK.VK_SUBGROUP_FEATURE_ARITHMETIC_BIT != 0
        return StageCapabilities(
            procedural = true,
            geometry = features.features().geometryShader(),
            tessellation = features.features().tessellationShader(),
            taskMesh = mesh.meshShader() && mesh.taskShader(),
            storageTable = core.runtimeDescriptorArray() && core.shaderStorageBufferArrayNonUniformIndexing(),
            textureTable = core.runtimeDescriptorArray() && core.shaderSampledImageArrayNonUniformIndexing(),
            subgroupArithmetic = arithmetic && subgroup.supportedStages() and VK.VK_SHADER_STAGE_COMPUTE_BIT != 0,
            computeQueue = queues > 1,
            maxTaskGroups = minOf(limits.maxTaskWorkGroupCount(0).toUInt(), limits.maxTaskWorkGroupTotalCount().toUInt(),
                Int.MAX_VALUE.toUInt()).toInt()
        )
    }
}
