@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package arc.metal

import platform.Metal.MTLPixelFormatDepth16Unorm
import platform.Metal.MTLPixelFormatDepth32Float
import platform.Metal.MTLPixelFormatDepth32Float_Stencil8
import platform.Metal.MTLPixelFormatInvalid
import platform.Metal.MTLPixelFormatStencil8
import platform.Metal.MTLRenderPassDescriptor
import platform.Metal.MTLRenderPipelineDescriptor

/** MTKView describes depth and stencil together; a pipeline describes each attachment separately. */
internal fun metalViewFormats(color: ULong, depthStencil: ULong, samples: ULong): MetalTargetFormats {
    require(color != MTLPixelFormatInvalid && samples > 0u) { "Invalid Metal color target or sample count" }
    val depth = when (depthStencil) {
        MTLPixelFormatDepth16Unorm, MTLPixelFormatDepth32Float, MTLPixelFormatDepth32Float_Stencil8 -> depthStencil
        MTLPixelFormatInvalid, MTLPixelFormatStencil8 -> MTLPixelFormatInvalid
        else -> throw UnsupportedOperationException("Unsupported iOS depth/stencil format $depthStencil")
    }
    val stencil = if (depthStencil == MTLPixelFormatStencil8 || depthStencil == MTLPixelFormatDepth32Float_Stencil8) {
        depthStencil
    } else {
        MTLPixelFormatInvalid
    }
    return MetalTargetFormats(color, depth, stencil, samples)
}

/** The multisampled attachment, not its single-sample resolve texture, determines the pipeline sample count. */
internal fun MTLRenderPassDescriptor.targetFormats(previous: MetalTargetFormats?): MetalTargetFormats {
    val texture = checkNotNull(colorAttachments.objectAtIndexedSubscript(0u).texture) { "Missing Metal color attachment" }
    val color = texture.pixelFormat
    val depth = depthAttachment.texture?.pixelFormat ?: MTLPixelFormatInvalid
    val stencil = stencilAttachment.texture?.pixelFormat ?: MTLPixelFormatInvalid
    val samples = texture.sampleCount
    return if (previous != null && previous.matches(color, depth, stencil, samples)) {
        previous
    } else {
        MetalTargetFormats(color, depth, stencil, samples)
    }
}

internal fun MTLRenderPipelineDescriptor.setTargets(formats: MetalTargetFormats) {
    colorAttachments.objectAtIndexedSubscript(0u).pixelFormat = formats.color
    depthAttachmentPixelFormat = formats.depth
    stencilAttachmentPixelFormat = formats.stencil
    rasterSampleCount = formats.samples
}
