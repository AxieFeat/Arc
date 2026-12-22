@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package arc.metal

import arc.FrameScheduler
import arc.graphics.RgbaImage
import arc.window.SurfaceHost
import kotlinx.cinterop.CValue
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGSize
import platform.Metal.MTLBufferProtocol
import platform.Metal.MTLClearColorMake
import platform.Metal.MTLCommandBufferProtocol
import platform.Metal.MTLCompareFunctionLessEqual
import platform.Metal.MTLCreateSystemDefaultDevice
import platform.Metal.MTLDepthStencilDescriptor
import platform.Metal.MTLPixelFormatBGRA8Unorm
import platform.Metal.MTLPixelFormatDepth32Float_Stencil8
import platform.Metal.MTLPrimitiveTypeTriangle
import platform.Metal.MTLRenderCommandEncoderProtocol
import platform.Metal.MTLRenderPassDescriptor
import platform.Metal.MTLRenderPipelineDescriptor
import platform.Metal.MTLRenderPipelineStateProtocol
import platform.Metal.MTLResourceStorageModeShared
import platform.Metal.MTLSamplerDescriptor
import platform.Metal.MTLSamplerMinMagFilterNearest
import platform.Metal.MTLTextureProtocol
import platform.MetalKit.MTKView
import platform.MetalKit.MTKViewDelegateProtocol
import platform.QuartzCore.CACurrentMediaTime
import platform.QuartzCore.CAMetalDrawableProtocol
import platform.darwin.NSObject

/**
 * One drawable and at most one submitted command buffer per MTKView callback, on the view's owning thread.
 * A callback that abandons an open frame releases its encoder without presenting partial content.
 * Closing this surface does not detach a delegate installed by a replacement surface.
 */
@Suppress("MagicNumber") // Slots and attribute widths follow the Metal shader interface.
class MetalSurface(private val view: MTKView) : SurfaceHost, FrameScheduler, AutoCloseable {

    private class Delegate(var host: MetalSurface?) : NSObject(), MTKViewDelegateProtocol {

        override fun mtkView(view: MTKView, drawableSizeWillChange: CValue<CGSize>) {
            host?.resize(drawableSizeWillChange)
        }

        override fun drawInMTKView(view: MTKView) {
            host?.draw()
        }
    }

    private val delegate = Delegate(this)
    private val device = checkNotNull(view.device ?: MTLCreateSystemDefaultDevice()) { "Metal is unavailable" }
    private val queue = checkNotNull(device.newCommandQueue())
    private val library = checkNotNull(device.newDefaultLibrary()) { "Missing default.metallib" }
    private val pipelines = mutableMapOf<Pair<String, String>, MTLRenderPipelineStateProtocol>()
    private val sampler = checkNotNull(device.newSamplerStateWithDescriptor(MTLSamplerDescriptor().apply {
        minFilter = MTLSamplerMinMagFilterNearest
        magFilter = MTLSamplerMinMagFilterNearest
    }))
    private val depth = checkNotNull(device.newDepthStencilStateWithDescriptor(MTLDepthStencilDescriptor().apply {
        depthCompareFunction = MTLCompareFunctionLessEqual
        depthWriteEnabled = true
    }))

    private val frames = MetalFrameLoop<MTLRenderPassDescriptor, CAMetalDrawableProtocol, MTLCommandBufferProtocol, MTLRenderCommandEncoderProtocol>(
        setPaused = { paused -> if (view.delegate === delegate) view.paused = paused },
        createBuffer = { checkNotNull(queue.commandBuffer()) { "Metal command buffer unavailable" } },
        createEncoder = { commands, pass ->
            checkNotNull(commands.renderCommandEncoderWithDescriptor(pass)) { "Metal render encoder unavailable" }
        },
        endEncoding = { it.endEncoding() },
        submit = { commands, target ->
            checkOwner()
            commands.presentDrawable(target)
            commands.commit()
        }
    )

    override var width = 0
        private set
    override var height = 0
        private set
    override var surfaceGeneration = 0L
        private set
    override val deviceGeneration = 1L
    override val isAvailable get() = frames.available && ownsView()

    init {
        view.device = device
        view.colorPixelFormat = MTLPixelFormatBGRA8Unorm
        view.depthStencilPixelFormat = MTLPixelFormatDepth32Float_Stencil8
        view.clearColor = MTLClearColorMake(0.23, 0.32, 0.24, 1.0)
        view.paused = true
        view.delegate = delegate
        resize(view.drawableSize)
    }

    private fun ownsView() = view.delegate === delegate && view.device == device

    private fun checkOwner() {
        check(!frames.closed && ownsView()) { "Metal surface is closed or its view has been reconfigured" }
    }

    override fun schedule(callback: FrameScheduler.Callback): AutoCloseable {
        checkOwner()
        return frames.schedule(callback)
    }

    private fun resize(drawableSizeWillChange: CValue<CGSize>) {
        if (frames.closed) return
        drawableSizeWillChange.useContents {
            this@MetalSurface.width = width.toInt()
            this@MetalSurface.height = height.toInt()
        }
        surfaceGeneration++
    }

    private fun draw() {
        if (view.paused || !ownsView()) return
        frames.deliver(
            acquirePass = { view.currentRenderPassDescriptor },
            acquireDrawable = { view.currentDrawable },
            timeNanos = { (CACurrentMediaTime() * 1_000_000_000).toLong() }
        )
    }

    override fun beginFrame() {
        checkOwner()
        frames.begin()
    }

    override fun endFrame() {
        frames.end()
    }

    fun buffer(data: FloatArray): MTLBufferProtocol {
        checkOwner()
        require(data.isNotEmpty()) { "Cannot upload an empty Metal buffer" }
        return data.usePinned {
            checkNotNull(device.newBufferWithBytes(it.addressOf(0), data.size.toULong() * 4u, MTLResourceStorageModeShared))
        }
    }

    fun texture(image: RgbaImage): MTLTextureProtocol {
        checkOwner()
        return device.uploadTexture(image)
    }

    fun pipeline(vertex: String, fragment: String): MTLRenderPipelineStateProtocol {
        checkOwner()
        return pipelines.getOrPut(vertex to fragment) {
            val descriptor = MTLRenderPipelineDescriptor()
            descriptor.vertexFunction = checkNotNull(library.newFunctionWithName(vertex))
            descriptor.fragmentFunction = checkNotNull(library.newFunctionWithName(fragment))
            descriptor.colorAttachments.objectAtIndexedSubscript(0u).pixelFormat = view.colorPixelFormat
            descriptor.depthAttachmentPixelFormat = view.depthStencilPixelFormat
            descriptor.stencilAttachmentPixelFormat = view.depthStencilPixelFormat
            checkNotNull(device.newRenderPipelineStateWithDescriptor(descriptor, error = null))
        }
    }

    fun bind(pipeline: MTLRenderPipelineStateProtocol, vertices: MTLBufferProtocol, texture: MTLTextureProtocol) {
        val active = frames.activeEncoder
        active.setRenderPipelineState(pipeline)
        active.setDepthStencilState(depth)
        active.setVertexBuffer(vertices, 0u, 0u)
        active.setFragmentTexture(texture, 0u)
        active.setFragmentSamplerState(sampler, 0u)
    }

    fun triangles(first: Int, count: Int, instances: Int, constants: FloatArray) {
        require(first >= 0 && count >= 0 && instances >= 0 && constants.size in 1..1024)
        val active = frames.activeEncoder
        constants.usePinned { active.setVertexBytes(it.addressOf(0), constants.size.toULong() * 4u, 1u) }
        active.drawPrimitives(MTLPrimitiveTypeTriangle, first.toULong(), count.toULong(), instances.toULong())
    }

    override fun close() {
        if (frames.closed) return
        try {
            frames.close()
        } finally {
            if (frames.closed) {
                delegate.host = null
                pipelines.clear()
                if (view.delegate === delegate) view.delegate = null
            }
        }
    }
}
