#define VK_USE_PLATFORM_ANDROID_KHR
#include <android/native_window_jni.h>
#include <vulkan/vulkan.h>
#include <array>
#include <cstring>
#include <memory>
#include <stdexcept>
#include <string>
#include <vector>

namespace {
    void check(VkResult result, const char* stage) {
        if (result != VK_SUCCESS) throw std::runtime_error(std::string(stage) + ": VkResult " + std::to_string(result));
    }

    #define VK(call) check((call), #call)

    struct Buffer {
        VkBuffer handle{};
        VkDeviceMemory memory{};
    };

    struct Target {
        VkImageView view{};
        VkFramebuffer framebuffer{};
        VkSemaphore complete{};
    };

    struct Renderer {
        ANativeWindow* window{};
        VkInstance instance{};
        VkSurfaceKHR surface{};
        VkPhysicalDevice physical{};
        VkDevice device{};
        uint32_t family{};
        VkQueue queue{};
        VkExtent2D extent{};
        VkExtent3D textureSize{};
        uint32_t vertexCount{};
        std::string rejection = "No Vulkan physical device";
        VkFormat format{};
        VkSwapchainKHR swapchain{};
        VkRenderPass pass{};
        std::vector<Target> targets;
        VkCommandPool pool{};
        VkCommandBuffer command{};
        VkSemaphore available{};
        VkFence submitted{};

        VkDescriptorSetLayout bindings{};
        VkDescriptorPool descriptors{};
        VkDescriptorSet set{};
        VkPipelineLayout layout{};
        VkPipeline pipeline{};
        VkShaderModule vertex{}, fragment{};
        Buffer stream, upload;
        VkDeviceMemory memory{};
        VkImage texture{};
        VkImageView view{};
        VkSampler sampler{};
        bool initialized = false;

        ~Renderer() {
            if (device) {
                vkDeviceWaitIdle(device);
                vkDestroyCommandPool(device, pool, nullptr);
                vkDestroyFence(device, submitted, nullptr);
                vkDestroySemaphore(device, available, nullptr);
                vkDestroyPipeline(device, pipeline, nullptr);
                vkDestroyPipelineLayout(device, layout, nullptr);
                vkDestroyShaderModule(device, fragment, nullptr);
                vkDestroyShaderModule(device, vertex, nullptr);
                vkDestroyDescriptorPool(device, descriptors, nullptr);
                vkDestroyDescriptorSetLayout(device, bindings, nullptr);
                vkDestroySampler(device, sampler, nullptr);
                vkDestroyImageView(device, view, nullptr);
                vkDestroyImage(device, texture, nullptr);
                vkFreeMemory(device, memory, nullptr);
                for (auto buffer : {stream, upload}) {
                    vkDestroyBuffer(device, buffer.handle, nullptr);
                    vkFreeMemory(device, buffer.memory, nullptr);
                }
                for (auto target : targets) {
                    vkDestroyFramebuffer(device, target.framebuffer, nullptr);
                    vkDestroyImageView(device, target.view, nullptr);
                    vkDestroySemaphore(device, target.complete, nullptr);
                }
                vkDestroyRenderPass(device, pass, nullptr);
                vkDestroySwapchainKHR(device, swapchain, nullptr);
                vkDestroyDevice(device, nullptr);
            }
            if (surface) vkDestroySurfaceKHR(instance, surface, nullptr);
            if (instance) vkDestroyInstance(instance, nullptr);
            if (window) ANativeWindow_release(window);
        }

        bool choose(VkPhysicalDevice candidate) {
            uint32_t count = 0;
            VK(vkEnumerateDeviceExtensionProperties(candidate, nullptr, &count, nullptr));
            std::vector<VkExtensionProperties> extensions(count);
            VK(vkEnumerateDeviceExtensionProperties(candidate, nullptr, &count, extensions.data()));
            bool present = false;
            for (auto& item : extensions) present |= !strcmp(item.extensionName, VK_KHR_SWAPCHAIN_EXTENSION_NAME);
            if (!present) {
                rejection = "Missing VK_KHR_swapchain";
                return false;
            }
            rejection = "No graphics queue can present this Android surface";

            vkGetPhysicalDeviceQueueFamilyProperties(candidate, &count, nullptr);
            std::vector<VkQueueFamilyProperties> families(count);
            vkGetPhysicalDeviceQueueFamilyProperties(candidate, &count, families.data());
            for (uint32_t i = 0; i < count; ++i) {
                VkBool32 supported = VK_FALSE;
                VK(vkGetPhysicalDeviceSurfaceSupportKHR(candidate, i, surface, &supported));
                if (!supported || !(families[i].queueFlags & VK_QUEUE_GRAPHICS_BIT)) continue;
                physical = candidate;
                family = i;
                return true;
            }
            return false;
        }

        void open(JNIEnv* env, jobject handle) {
            window = ANativeWindow_fromSurface(env, handle);
            if (!window) throw std::runtime_error("Missing native window");
            const char* extensions[] = {VK_KHR_SURFACE_EXTENSION_NAME, VK_KHR_ANDROID_SURFACE_EXTENSION_NAME};
            VkInstanceCreateInfo info{VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO};
            VkApplicationInfo app{VK_STRUCTURE_TYPE_APPLICATION_INFO};
            app.apiVersion = VK_API_VERSION_1_0;
            auto version = reinterpret_cast<PFN_vkEnumerateInstanceVersion>(vkGetInstanceProcAddr(nullptr, "vkEnumerateInstanceVersion"));
            if (version) VK(version(&app.apiVersion));
            info.pApplicationInfo = &app;
            info.enabledExtensionCount = 2;
            info.ppEnabledExtensionNames = extensions;
            VK(vkCreateInstance(&info, nullptr, &instance));
            VkAndroidSurfaceCreateInfoKHR android{VK_STRUCTURE_TYPE_ANDROID_SURFACE_CREATE_INFO_KHR};
            android.window = window;
            VK(vkCreateAndroidSurfaceKHR(instance, &android, nullptr, &surface));
            uint32_t count = 0;
            VK(vkEnumeratePhysicalDevices(instance, &count, nullptr));
            std::vector<VkPhysicalDevice> devices(count);
            VK(vkEnumeratePhysicalDevices(instance, &count, devices.data()));
            for (auto candidate : devices) if (choose(candidate)) break;
            if (!physical) throw std::runtime_error(rejection);

            const float priority = 1;
            VkDeviceQueueCreateInfo queues{VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO};
            queues.queueFamilyIndex = family;
            queues.queueCount = 1;
            queues.pQueuePriorities = &priority;
            const char* swap = VK_KHR_SWAPCHAIN_EXTENSION_NAME;
            VkDeviceCreateInfo logical{VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO};
            logical.queueCreateInfoCount = 1;
            logical.pQueueCreateInfos = &queues;
            logical.enabledExtensionCount = 1;
            logical.ppEnabledExtensionNames = &swap;
            VK(vkCreateDevice(physical, &logical, nullptr, &device));
            vkGetDeviceQueue(device, family, 0, &queue);

            VkCommandPoolCreateInfo commands{VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO};
            commands.flags = VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT;
            commands.queueFamilyIndex = family;
            VK(vkCreateCommandPool(device, &commands, nullptr, &pool));
            VkCommandBufferAllocateInfo allocation{VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO};
            allocation.commandPool = pool;
            allocation.commandBufferCount = 1;
            VK(vkAllocateCommandBuffers(device, &allocation, &command));
            VkSemaphoreCreateInfo semaphore{VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO};
            VK(vkCreateSemaphore(device, &semaphore, nullptr, &available));
            VkFenceCreateInfo fence{VK_STRUCTURE_TYPE_FENCE_CREATE_INFO};
            fence.flags = VK_FENCE_CREATE_SIGNALED_BIT;
            VK(vkCreateFence(device, &fence, nullptr, &submitted));
            createSwapchain();
        }

        VkImageView createView(VkImage image, VkFormat type) {
            VkImageViewCreateInfo desc{VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO};
            desc.image = image;
            desc.viewType = VK_IMAGE_VIEW_TYPE_2D;
            desc.format = type;
            desc.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
            VkImageView result{};
            VK(vkCreateImageView(device, &desc, nullptr, &result));
            return result;
        }

        void createSwapchain() {
            VkSurfaceCapabilitiesKHR caps{};
            VK(vkGetPhysicalDeviceSurfaceCapabilitiesKHR(physical, surface, &caps));
            extent = caps.currentExtent;
            if (extent.width == UINT32_MAX) {
                extent = {uint32_t(ANativeWindow_getWidth(window)), uint32_t(ANativeWindow_getHeight(window))};
            }
            uint32_t count = 0;
            VK(vkGetPhysicalDeviceSurfaceFormatsKHR(physical, surface, &count, nullptr));
            std::vector<VkSurfaceFormatKHR> formats(count);
            VK(vkGetPhysicalDeviceSurfaceFormatsKHR(physical, surface, &count, formats.data()));
            for (const auto& candidate : formats) {
                if (candidate.colorSpace != VK_COLOR_SPACE_SRGB_NONLINEAR_KHR) continue;
                if (candidate.format == VK_FORMAT_R8G8B8A8_UNORM || candidate.format == VK_FORMAT_B8G8R8A8_UNORM) {
                    format = candidate.format;
                    break;
                }
            }
            if (!format) throw std::runtime_error("No RGBA8 UNORM presentation format");
            VkSwapchainCreateInfoKHR swap{VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR};
            swap.surface = surface;
            swap.minImageCount = caps.minImageCount + (caps.minImageCount != caps.maxImageCount);
            swap.imageFormat = format;
            swap.imageColorSpace = VK_COLOR_SPACE_SRGB_NONLINEAR_KHR;
            swap.imageExtent = extent;
            swap.imageArrayLayers = 1;
            swap.imageUsage = VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT;
            swap.preTransform = caps.currentTransform;
            swap.compositeAlpha = VkCompositeAlphaFlagBitsKHR(caps.supportedCompositeAlpha & -caps.supportedCompositeAlpha);
            swap.presentMode = VK_PRESENT_MODE_FIFO_KHR;
            swap.clipped = VK_TRUE;
            VK(vkCreateSwapchainKHR(device, &swap, nullptr, &swapchain));

            VkAttachmentDescription color{};
            color.format = format;
            color.samples = VK_SAMPLE_COUNT_1_BIT;
            color.loadOp = VK_ATTACHMENT_LOAD_OP_CLEAR;
            color.storeOp = VK_ATTACHMENT_STORE_OP_STORE;
            color.stencilLoadOp = VK_ATTACHMENT_LOAD_OP_DONT_CARE;
            color.stencilStoreOp = VK_ATTACHMENT_STORE_OP_DONT_CARE;
            color.finalLayout = VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;
            VkAttachmentReference output{0, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL};
            VkSubpassDescription subpass{};
            subpass.colorAttachmentCount = 1;
            subpass.pColorAttachments = &output;
            VkSubpassDependency dependency{VK_SUBPASS_EXTERNAL, 0, VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT,
                VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT, 0, VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT, 0};
            VkRenderPassCreateInfo render{VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO};
            render.attachmentCount = render.subpassCount = render.dependencyCount = 1;
            render.pAttachments = &color;
            render.pSubpasses = &subpass;
            render.pDependencies = &dependency;
            VK(vkCreateRenderPass(device, &render, nullptr, &pass));

            VK(vkGetSwapchainImagesKHR(device, swapchain, &count, nullptr));
            std::vector<VkImage> images(count);
            VK(vkGetSwapchainImagesKHR(device, swapchain, &count, images.data()));
            targets.resize(count);
            for (uint32_t i = 0; i < count; ++i) {
                auto& target = targets[i];
                target.view = createView(images[i], format);
                VkFramebufferCreateInfo frame{VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO};
                frame.renderPass = pass;
                frame.layers = frame.attachmentCount = 1;
                frame.pAttachments = &target.view;
                frame.width = extent.width;
                frame.height = extent.height;
                VK(vkCreateFramebuffer(device, &frame, nullptr, &target.framebuffer));
                VkSemaphoreCreateInfo semaphore{VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO};
                VK(vkCreateSemaphore(device, &semaphore, nullptr, &target.complete));
            }
        }

        VkDeviceMemory allocate(VkMemoryRequirements requirements, VkMemoryPropertyFlags flags) {
            VkPhysicalDeviceMemoryProperties properties{};
            vkGetPhysicalDeviceMemoryProperties(physical, &properties);
            for (uint32_t i = 0; i < properties.memoryTypeCount; ++i) {
                if (!(requirements.memoryTypeBits & (1u << i))) continue;
                if ((properties.memoryTypes[i].propertyFlags & flags) != flags) continue;
                VkMemoryAllocateInfo info{VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO};
                info.allocationSize = requirements.size;
                info.memoryTypeIndex = i;
                VkDeviceMemory result{};
                VK(vkAllocateMemory(device, &info, nullptr, &result));
                return result;
            }
            throw std::runtime_error("No matching Vulkan memory type");
        }

        void buffer(Buffer& result, VkBufferUsageFlags usage, const void* data, size_t bytes) {
            VkBufferCreateInfo info{VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO};
            info.size = bytes;
            info.usage = usage;
            VK(vkCreateBuffer(device, &info, nullptr, &result.handle));
            VkMemoryRequirements requirements{};
            vkGetBufferMemoryRequirements(device, result.handle, &requirements);
            result.memory = allocate(requirements, VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT);
            VK(vkBindBufferMemory(device, result.handle, result.memory, 0));
            void* mapped{};
            VK(vkMapMemory(device, result.memory, 0, bytes, 0, &mapped));
            memcpy(mapped, data, bytes);
            vkUnmapMemory(device, result.memory);
        }

        void resources(JNIEnv* env, jbyteArray pixels, jint width, jint height, jfloatArray vertices) {
            const auto bytes = env->GetArrayLength(pixels);
            const auto length = env->GetArrayLength(vertices);
            if (width <= 0 || height <= 0 || int64_t(width) * height != bytes / 4 || bytes % 4 || length < 4 || length % 4) {
                throw std::runtime_error("Expected RGBA8 rows and float4 vertices");
            }
            textureSize = {uint32_t(width), uint32_t(height), 1};
            vertexCount = length / 4;
            std::vector<jfloat> points(length);
            std::vector<jbyte> rgba(bytes);
            env->GetFloatArrayRegion(vertices, 0, length, points.data());
            env->GetByteArrayRegion(pixels, 0, bytes, rgba.data());
            buffer(stream, VK_BUFFER_USAGE_VERTEX_BUFFER_BIT, points.data(), length * sizeof(jfloat));
            buffer(upload, VK_BUFFER_USAGE_TRANSFER_SRC_BIT, rgba.data(), bytes);

            VkImageCreateInfo image{VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO};
            image.imageType = VK_IMAGE_TYPE_2D;
            image.format = VK_FORMAT_R8G8B8A8_UNORM;
            image.extent = textureSize;
            image.mipLevels = image.arrayLayers = 1;
            image.samples = VK_SAMPLE_COUNT_1_BIT;
            image.usage = VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_TRANSFER_DST_BIT;
            VK(vkCreateImage(device, &image, nullptr, &texture));
            VkMemoryRequirements requirements{};
            vkGetImageMemoryRequirements(device, texture, &requirements);
            memory = allocate(requirements, VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
            VK(vkBindImageMemory(device, texture, memory, 0));
            view = createView(texture, image.format);
            VkSamplerCreateInfo sampling{VK_STRUCTURE_TYPE_SAMPLER_CREATE_INFO};
            sampling.addressModeU = sampling.addressModeV = sampling.addressModeW = VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE;
            VK(vkCreateSampler(device, &sampling, nullptr, &sampler));

            VkDescriptorSetLayoutBinding binding{0, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1, VK_SHADER_STAGE_FRAGMENT_BIT, nullptr};
            VkDescriptorSetLayoutCreateInfo bindingsInfo{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO};
            bindingsInfo.bindingCount = 1;
            bindingsInfo.pBindings = &binding;
            VK(vkCreateDescriptorSetLayout(device, &bindingsInfo, nullptr, &bindings));
            VkDescriptorPoolSize size{binding.descriptorType, 1};
            VkDescriptorPoolCreateInfo poolInfo{VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO};
            poolInfo.poolSizeCount = poolInfo.maxSets = 1;
            poolInfo.pPoolSizes = &size;
            VK(vkCreateDescriptorPool(device, &poolInfo, nullptr, &descriptors));
            VkDescriptorSetAllocateInfo alloc{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO};
            alloc.descriptorPool = descriptors;
            alloc.descriptorSetCount = 1;
            alloc.pSetLayouts = &bindings;
            VK(vkAllocateDescriptorSets(device, &alloc, &set));
            VkDescriptorImageInfo sampled{sampler, view, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL};
            VkWriteDescriptorSet write{VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET};
            write.dstSet = set;
            write.descriptorCount = 1;
            write.descriptorType = binding.descriptorType;
            write.pImageInfo = &sampled;
            vkUpdateDescriptorSets(device, 1, &write, 0, nullptr);
        }

        VkShaderModule shader(JNIEnv* env, jbyteArray bytes) {
            auto length = env->GetArrayLength(bytes);
            if (length % 4 || length < 20) throw std::runtime_error("Invalid SPIR-V size");
            std::vector<uint32_t> code(length / 4);
            env->GetByteArrayRegion(bytes, 0, length, reinterpret_cast<jbyte*>(code.data()));
            VkShaderModuleCreateInfo info{VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO};
            info.codeSize = length;
            info.pCode = code.data();
            VkShaderModule result{};
            VK(vkCreateShaderModule(device, &info, nullptr, &result));
            return result;
        }

        void program(JNIEnv* env, jbyteArray vs, jbyteArray fs) {
            vertex = shader(env, vs);
            fragment = shader(env, fs);
            VkPushConstantRange range{VK_SHADER_STAGE_VERTEX_BIT, 0, 16};
            VkPipelineLayoutCreateInfo definition{VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO};
            definition.pushConstantRangeCount = definition.setLayoutCount = 1;
            definition.pPushConstantRanges = &range;
            definition.pSetLayouts = &bindings;
            VK(vkCreatePipelineLayout(device, &definition, nullptr, &layout));
            VkPipelineShaderStageCreateInfo stages[] = {
                {VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO, nullptr, 0, VK_SHADER_STAGE_VERTEX_BIT, vertex, "main", nullptr},
                {VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO, nullptr, 0, VK_SHADER_STAGE_FRAGMENT_BIT, fragment, "main", nullptr}
            };
            VkVertexInputBindingDescription binding{0, 16, VK_VERTEX_INPUT_RATE_VERTEX};
            VkVertexInputAttributeDescription attribute{0, 0, VK_FORMAT_R32G32B32A32_SFLOAT, 0};
            VkPipelineVertexInputStateCreateInfo inputs{VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO};
            inputs.vertexBindingDescriptionCount = inputs.vertexAttributeDescriptionCount = 1;
            inputs.pVertexBindingDescriptions = &binding;
            inputs.pVertexAttributeDescriptions = &attribute;
            VkPipelineInputAssemblyStateCreateInfo assembly{VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO};
            assembly.topology = VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST;
            VkViewport area{0, 0, float(extent.width), float(extent.height), 0, 1};
            VkRect2D clip{{0, 0}, extent};
            VkPipelineViewportStateCreateInfo viewport{VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO};
            viewport.viewportCount = viewport.scissorCount = 1;
            viewport.pViewports = &area;
            viewport.pScissors = &clip;
            VkPipelineRasterizationStateCreateInfo raster{VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO};
            raster.lineWidth = 1;
            VkPipelineMultisampleStateCreateInfo samples{VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO};
            samples.rasterizationSamples = VK_SAMPLE_COUNT_1_BIT;
            VkPipelineColorBlendAttachmentState rgba{};
            rgba.colorWriteMask = 15;
            VkPipelineColorBlendStateCreateInfo blend{VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO};
            blend.attachmentCount = 1;
            blend.pAttachments = &rgba;
            VkGraphicsPipelineCreateInfo info{VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO};
            info.layout = layout;
            info.renderPass = pass;
            info.stageCount = 2;
            info.pStages = stages;
            info.pVertexInputState = &inputs;
            info.pInputAssemblyState = &assembly;
            info.pViewportState = &viewport;
            info.pRasterizationState = &raster;
            info.pMultisampleState = &samples;
            info.pColorBlendState = &blend;
            VK(vkCreateGraphicsPipelines(device, VK_NULL_HANDLE, 1, &info, nullptr, &pipeline));
        }

        void transfer() {
            VkImageMemoryBarrier change{VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
            change.image = texture;
            change.srcQueueFamilyIndex = change.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
            change.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
            change.newLayout = VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL;
            change.dstAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT;
            vkCmdPipelineBarrier(command, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT, 0,
                0, nullptr, 0, nullptr, 1, &change);
            VkBufferImageCopy copy{};
            copy.imageSubresource = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 0, 1};
            copy.imageExtent = textureSize;
            vkCmdCopyBufferToImage(command, upload.handle, texture, change.newLayout, 1, &copy);
            change.oldLayout = change.newLayout;
            change.newLayout = VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;
            change.srcAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT;
            change.dstAccessMask = VK_ACCESS_SHADER_READ_BIT;
            vkCmdPipelineBarrier(command, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT, 0,
                0, nullptr, 0, nullptr, 1, &change);
        }

        bool draw(JNIEnv* env, jintArray draws, jint count) {
            if (count < 0 || count > env->GetArrayLength(draws) / 7) throw std::runtime_error("Invalid draw list");
            auto status = vkGetFenceStatus(device, submitted);
            if (status == VK_NOT_READY) return true;
            check(status, "vkGetFenceStatus");
            uint32_t index = 0;
            auto acquired = vkAcquireNextImageKHR(device, swapchain, 0, available, VK_NULL_HANDLE, &index);
            if (acquired == VK_NOT_READY || acquired == VK_TIMEOUT) return true;
            if (acquired == VK_ERROR_OUT_OF_DATE_KHR || acquired == VK_ERROR_SURFACE_LOST_KHR) return false;
            if (acquired != VK_SUBOPTIMAL_KHR) check(acquired, "vkAcquireNextImageKHR");
            auto target = targets.at(index);
            VK(vkResetCommandBuffer(command, 0));
            VkCommandBufferBeginInfo begin{VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO};
            begin.flags = VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
            VK(vkBeginCommandBuffer(command, &begin));
            if (!initialized) transfer();
            VkClearValue clear{};
            clear.color = {{0.23f, 0.32f, 0.24f, 1}};
            VkRenderPassBeginInfo render{VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO};
            render.renderPass = pass;
            render.framebuffer = target.framebuffer;
            render.renderArea.extent = extent;
            render.clearValueCount = 1;
            render.pClearValues = &clear;
            vkCmdBeginRenderPass(command, &render, VK_SUBPASS_CONTENTS_INLINE);
            vkCmdBindPipeline(command, VK_PIPELINE_BIND_POINT_GRAPHICS, pipeline);
            VkDeviceSize offset = 0;
            vkCmdBindVertexBuffers(command, 0, 1, &stream.handle, &offset);
            vkCmdBindDescriptorSets(command, VK_PIPELINE_BIND_POINT_GRAPHICS, layout, 0, 1, &set, 0, nullptr);
            for (jint i = 0; i < count; ++i) {
                jint draw[7];
                env->GetIntArrayRegion(draws, i * 7, 7, draw);
                if (draw[0] < 0 || draw[1] < 0 || draw[2] < 0 || uint32_t(draw[0]) + uint32_t(draw[1]) > vertexCount) {
                    throw std::runtime_error("Draw outside the vertex stream");
                }
                vkCmdPushConstants(command, layout, VK_SHADER_STAGE_VERTEX_BIT, 0, 16, draw + 3);
                vkCmdDraw(command, draw[1], draw[2], draw[0], 0);
            }
            vkCmdEndRenderPass(command);
            VK(vkEndCommandBuffer(command));

            VkPipelineStageFlags stage = VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
            VkSubmitInfo submit{VK_STRUCTURE_TYPE_SUBMIT_INFO};
            submit.waitSemaphoreCount = submit.signalSemaphoreCount = submit.commandBufferCount = 1;
            submit.pWaitSemaphores = &available;
            submit.pWaitDstStageMask = &stage;
            submit.pCommandBuffers = &command;
            submit.pSignalSemaphores = &target.complete;
            VK(vkResetFences(device, 1, &submitted));
            VK(vkQueueSubmit(queue, 1, &submit, submitted));
            initialized = true;
            VkPresentInfoKHR present{VK_STRUCTURE_TYPE_PRESENT_INFO_KHR};
            present.waitSemaphoreCount = present.swapchainCount = 1;
            present.pWaitSemaphores = &target.complete;
            present.pSwapchains = &swapchain;
            present.pImageIndices = &index;
            status = vkQueuePresentKHR(queue, &present);
            if (status == VK_ERROR_OUT_OF_DATE_KHR || status == VK_ERROR_SURFACE_LOST_KHR) return false;
            if (status != VK_SUBOPTIMAL_KHR) check(status, "vkQueuePresentKHR");
            return true;
        }
    };

    void fail(JNIEnv* env, const std::exception& failure) {
        env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), failure.what());
    }
}

extern "C" JNIEXPORT jlong JNICALL Java_arc_vk_AndroidVulkan_open(
    JNIEnv* env, jobject, jobject surface, jbyteArray vertex, jbyteArray fragment, jbyteArray pixels, jint width, jint height, jfloatArray points
) try {
    auto owner = std::make_unique<Renderer>();
    owner->open(env, surface);
    owner->resources(env, pixels, width, height, points);
    owner->program(env, vertex, fragment);
    return reinterpret_cast<jlong>(owner.release());
} catch (const std::exception& failure) {
    fail(env, failure);
    return 0;
}

extern "C" JNIEXPORT jboolean JNICALL Java_arc_vk_AndroidVulkan_draw(JNIEnv* env, jobject, jlong id, jintArray draws, jint count) try {
    return reinterpret_cast<Renderer*>(id)->draw(env, draws, count);
} catch (const std::exception& failure) {
    fail(env, failure);
    return false;
}

extern "C" JNIEXPORT void JNICALL Java_arc_vk_AndroidVulkan_close(JNIEnv*, jobject, jlong id) {
    delete reinterpret_cast<Renderer*>(id);
}
