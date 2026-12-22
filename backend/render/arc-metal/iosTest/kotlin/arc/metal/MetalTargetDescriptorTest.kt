@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package arc.metal

import platform.Metal.MTLPixelFormatBGRA8Unorm
import platform.Metal.MTLPixelFormatDepth32Float
import platform.Metal.MTLPixelFormatDepth32Float_Stencil8
import platform.Metal.MTLPixelFormatInvalid
import platform.Metal.MTLPixelFormatStencil8
import platform.Metal.MTLRenderPipelineDescriptor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Runs against the real Metal descriptor on an Apple test host; it does not allocate a device or GPU pipeline. */
internal class MetalTargetDescriptorTest {

    @Test
    fun descriptorMatchesEachDepthAndStencilAttachmentAndSampleCount() {
        val descriptor = MTLRenderPipelineDescriptor()
        val selections = listOf(
            MTLPixelFormatInvalid to MTLPixelFormatInvalid,
            MTLPixelFormatDepth32Float to MTLPixelFormatInvalid,
            MTLPixelFormatInvalid to MTLPixelFormatStencil8,
            MTLPixelFormatDepth32Float_Stencil8 to MTLPixelFormatDepth32Float_Stencil8
        )
        for ((depth, stencil) in selections) {
            val combined = if (depth == MTLPixelFormatInvalid) stencil else depth
            descriptor.setTargets(metalViewFormats(MTLPixelFormatBGRA8Unorm, combined, 4u))
            assertEquals(MTLPixelFormatBGRA8Unorm, descriptor.colorAttachments.objectAtIndexedSubscript(0u).pixelFormat)
            assertEquals(depth, descriptor.depthAttachmentPixelFormat)
            assertEquals(stencil, descriptor.stencilAttachmentPixelFormat)
            assertEquals(4uL, descriptor.rasterSampleCount)
        }
    }

    @Test
    fun invalidTargetIsRejectedBeforePipelineCompilation() {
        assertFailsWith<IllegalArgumentException> { metalViewFormats(MTLPixelFormatInvalid, MTLPixelFormatInvalid, 1u) }
        assertFailsWith<IllegalArgumentException> { metalViewFormats(MTLPixelFormatBGRA8Unorm, MTLPixelFormatInvalid, 0u) }
        assertFailsWith<UnsupportedOperationException> { metalViewFormats(MTLPixelFormatBGRA8Unorm, MTLPixelFormatBGRA8Unorm, 1u) }
    }
}
