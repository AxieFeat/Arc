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
import platform.Metal.MTLPixelFormatRGBA8Unorm
import platform.Metal.MTLPrimitiveTypeTriangle
import platform.Metal.MTLRegionMake2D
import platform.Metal.MTLRenderCommandEncoderProtocol
import platform.Metal.MTLRenderPassDescriptor
import platform.Metal.MTLRenderPipelineDescriptor
import platform.Metal.MTLRenderPipelineStateProtocol
import platform.Metal.MTLResourceStorageModeShared
import platform.Metal.MTLSamplerDescriptor
import platform.Metal.MTLSamplerMinMagFilterNearest
import platform.Metal.MTLTextureDescriptor
import platform.Metal.MTLTextureProtocol
import platform.Metal.MTLTextureUsageShaderRead
import platform.MetalKit.MTKView
import platform.MetalKit.MTKViewDelegateProtocol
import platform.QuartzCore.CACurrentMediaTime
import platform.QuartzCore.CAMetalDrawableProtocol
import platform.darwin.NSObject

/** One drawable and command buffer per MTKView callback. The owner retains the delegate until close. */
@Suppress("MagicNumber")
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

    private var callback: FrameScheduler.Callback? = null
    private var target: CAMetalDrawableProtocol? = null
    private var pass: MTLRenderPassDescriptor? = null
    private var commands: MTLCommandBufferProtocol? = null
    private var encoder: MTLRenderCommandEncoderProtocol? = null
    private var closed = false

    override var width = 0
        private set
    override var height = 0
        private set
    override var surfaceGeneration = 0L
        private set
    override val deviceGeneration = 1L
    override val isAvailable get() = !closed && target != null && pass != null

    init {
        view.device = device
        view.colorPixelFormat = MTLPixelFormatBGRA8Unorm
        view.depthStencilPixelFormat = MTLPixelFormatDepth32Float_Stencil8
        view.clearColor = MTLClearColorMake(0.23, 0.32, 0.24, 1.0)
        view.paused = true
        view.delegate = delegate
        resize(view.drawableSize)
    }

    override fun schedule(callback: FrameScheduler.Callback): AutoCloseable {
        check(!closed && this.callback == null)
        this.callback = callback
        view.paused = false
        return AutoCloseable {
            if (this.callback === callback) {
                this.callback = null
                view.paused = true
            }
        }
    }

    private fun resize(drawableSizeWillChange: CValue<CGSize>) {
        if (closed) return
        drawableSizeWillChange.useContents {
            this@MetalSurface.width = width.toInt()
            this@MetalSurface.height = height.toInt()
        }
        surfaceGeneration++
    }

    private fun draw() {
        val frame = callback ?: return
        if (closed || view.paused) return
        pass = view.currentRenderPassDescriptor
        try {
            if (pass != null) target = view.currentDrawable
            frame.onFrame((CACurrentMediaTime() * 1_000_000_000).toLong())
        } finally {
            pass = null
            target = null
        }
    }

    override fun beginFrame() {
        check(isAvailable && encoder == null)
        val buffer = checkNotNull(queue.commandBuffer())
        encoder = checkNotNull(buffer.renderCommandEncoderWithDescriptor(checkNotNull(pass)))
        commands = buffer
    }

    override fun endFrame() {
        val buffer = checkNotNull(commands)
        checkNotNull(encoder).endEncoding()
        encoder = null
        commands = null
        buffer.presentDrawable(checkNotNull(target))
        buffer.commit()
    }

    fun buffer(data: FloatArray): MTLBufferProtocol {
        check(!closed && data.isNotEmpty())
        return data.usePinned {
            checkNotNull(device.newBufferWithBytes(it.addressOf(0), data.size.toULong() * 4u, MTLResourceStorageModeShared))
        }
    }

    fun texture(image: RgbaImage): MTLTextureProtocol {
        check(!closed)
        val descriptor = MTLTextureDescriptor.texture2DDescriptorWithPixelFormat(
            MTLPixelFormatRGBA8Unorm, image.width.toULong(), image.height.toULong(), false
        )
        descriptor.usage = MTLTextureUsageShaderRead
        val texture = checkNotNull(device.newTextureWithDescriptor(descriptor))
        val region = MTLRegionMake2D(0u, 0u, image.width.toULong(), image.height.toULong())
        image.pixels.usePinned { texture.replaceRegion(region, 0u, it.addressOf(0), image.width.toULong() * 4u) }
        return texture
    }

    fun pipeline(vertex: String, fragment: String): MTLRenderPipelineStateProtocol {
        check(!closed)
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
        val active = checkNotNull(encoder)
        active.setRenderPipelineState(pipeline)
        active.setDepthStencilState(depth)
        active.setVertexBuffer(vertices, 0u, 0u)
        active.setFragmentTexture(texture, 0u)
        active.setFragmentSamplerState(sampler, 0u)
    }

    fun triangles(first: Int, count: Int, instances: Int, constants: FloatArray) {
        require(first >= 0 && count >= 0 && instances >= 0 && constants.size in 1..1024)
        val active = checkNotNull(encoder)
        constants.usePinned { active.setVertexBytes(it.addressOf(0), constants.size.toULong() * 4u, 1u) }
        active.drawPrimitives(MTLPrimitiveTypeTriangle, first.toULong(), count.toULong(), instances.toULong())
    }

    override fun close() {
        if (closed) return
        check(encoder == null)
        closed = true
        callback = null
        view.paused = true
        view.delegate = null
        delegate.host = null
        pipelines.clear()
    }
}
