package arc.vk.graphics

import arc.graphics.Drawer
import arc.graphics.EmptyShaderInstance
import arc.texture.EmptyTexture
import arc.util.pattern.Cleanable
import arc.vk.VkApplication
import arc.vk.device.VulkanDevice
import arc.vk.util.VkUtils.vkCheck
import arc.vk.window.VulkanSwapchain
import java.nio.ByteBuffer
import org.lwjgl.vulkan.KHRSwapchain
import org.lwjgl.vulkan.VK10

internal class VkRenderContext(
    gpu: VulkanDevice,
    override val resourceGeneration: Long
) : VkBindingContext(gpu), Cleanable {

    private val windowDrawable get() = window.metrics.drawable
    override val device = VkGraphicsDevice(this)

    override var surfaceGeneration = 0L
        private set

    override val drawer: Drawer = VkDrawer(this)

    public override val encoder = VulkanEncoder(this)
    private val passes = mutableMapOf<PassFormat, VulkanPass>()
    private val clearPasses = mutableMapOf<PassFormat, VulkanPass>()
    private val frames = mutableListOf<VulkanFrame>()
    var frameIndex = 0
        private set
    private var previous: VulkanFrame? = null
    private var swapchain: VulkanSwapchain? = null
    private var invalid = false
    private var started = false
    val transferFrame: VulkanFrame
        get() {
            check(canDraw()) { "A drawable frame is required for buffer copies" }
            endPass()
            return frame
        }

    val frame get() = frames[frameIndex]

    val attachments: VulkanAttachments
        get() {
            target?.checkOpen()
            return target?.attachments ?: checkNotNull(screen)
        }

    fun initialize() {
        repeat(FRAMES_IN_FLIGHT) { frames.add(VulkanFrame(gpu)) }
    }

    fun pass(format: PassFormat) = passes.getOrPut(format) { VulkanPass(gpu, format) }

    fun clearPass(pass: VulkanPass) = clearPasses.getOrPut(pass.config) {
        VulkanPass(gpu, pass.config, clear = true)
    }

    public override fun canDraw(): Boolean {
        gpu.checkThread()
        check(started) { "Call beginFrame() before drawing" }
        return screen != null
    }

    override fun beginFrame() {
        gpu.checkThread()
        check(!started) { "A frame is already in progress" }
        window.pollEvents()
        if (!windowDrawable) {
            // No new submissions will retire resources while the window is minimized.
            if (gpu.retirement != null) {
                frames.forEach { it.waitForFrame() }
                gpu.retirement = null
            }
            window.waitEvents()
            if (!windowDrawable) {
                started = true
                return
            }
        }

        frame.waitForFrame()
        val chain = acquire()
        started = true
        if (chain == null) return

        screen = frame.begin(chain, pass(PassFormat.SCREEN))
        encoder.reset()
        resetViewport()
        clear(depth = true)
    }

    override fun releaseSurface() {
        gpu.checkThread()
        check(!started) { "Finish the frame before releasing the surface" }
        if (VkApplication.surface == VK10.VK_NULL_HANDLE) return

        if (swapchain != null) {
            vkCheck(VK10.vkDeviceWaitIdle(gpu.handle), "Wait for presentation before releasing the surface")
            swapchain?.cleanup()
            swapchain = null
        }
        previous = null
        VkApplication.destroySurface()
    }

    private fun acquire(): VulkanSwapchain? {
        var chain = swapchain
        while (windowDrawable) {
            if (invalid || chain == null || !chain.matches(window)) {
                if (chain != null) vkCheck(VK10.vkDeviceWaitIdle(gpu.handle), "Wait for swapchain resize")
                if (VkApplication.surface == VK10.VK_NULL_HANDLE) VkApplication.createSurface()
                val replacement = VulkanSwapchain(gpu, window, VkApplication.surface, chain?.handle ?: VK10.VK_NULL_HANDLE)
                chain?.cleanup()
                chain = replacement
                swapchain = replacement
                surfaceGeneration++
                invalid = false
            }

            when (val result = chain.acquire(frame.available)) {
                KHRSwapchain.VK_ERROR_OUT_OF_DATE_KHR -> {
                    invalid = true
                    window.pollEvents()
                    continue
                }
                KHRSwapchain.VK_SUBOPTIMAL_KHR -> {
                    invalid = true
                }
                else -> {
                    vkCheck(result, "Acquire swapchain image")
                }
            }
            return chain
        }
        return null
    }

    override fun endFrame() {
        gpu.checkThread()
        check(started) { "No frame is in progress" }
        checkScopesClosed()

        if (screen != null) {
            endPass()
            val chain = checkNotNull(swapchain)
            frame.submit(chain)
            previous = frame
            frameIndex = (frameIndex + 1) % frames.size

            when (val result = chain.present()) {
                KHRSwapchain.VK_ERROR_OUT_OF_DATE_KHR, KHRSwapchain.VK_SUBOPTIMAL_KHR -> invalid = true
                else -> vkCheck(result, "Present frame")
            }
        }

        shader = EmptyShaderInstance
        texture = EmptyTexture
        target = null
        screen = null
        started = false
    }

    /** Poll the owning submission without waiting, advancing a frame or accepting an old query result. */
    fun isSubmissionComplete(ticket: Long): Boolean {
        if (ticket <= gpu.completed) return true
        for (frame in frames) {
            if (frame.submitted == ticket) return frame.complete(ticket, wait = false)
        }
        // A ticket assigned by beginFrame does not have a fence until endFrame submits it.
        return false
    }

    fun readPixels(save: (Int, Int, ByteBuffer) -> Unit) {
        gpu.checkThread()
        checkNotNull(previous) { "Present a frame before taking a screenshot" }.readPixels(save)
    }

    override fun cleanup() {
        gpu.checkThread()
        VK10.vkDeviceWaitIdle(gpu.handle)
        gpu.retirement = null
        frames.forEach { it.cleanup() }
        gpu.releaseResources()
        encoder.cleanup()
        passes.values.forEach { it.cleanup() }
        clearPasses.values.forEach { it.cleanup() }
        swapchain?.cleanup()
    }

    companion object {

        const val FRAMES_IN_FLIGHT = 2
    }
}
