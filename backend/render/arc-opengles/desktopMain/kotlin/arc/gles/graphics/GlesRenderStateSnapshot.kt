package arc.gles.graphics

import arc.graphics.IndexedBufferBindings
import arc.graphics.TextureUnitBindings
import org.lwjgl.opengles.GLES
import org.lwjgl.opengles.GLES20
import org.lwjgl.opengles.GLES30
import org.lwjgl.opengles.GLES31

/**
 * One native snapshot per lexical pass. Ordinary draws and state setters never query the driver.
 */
internal class GlesRenderStateSnapshot(textureUnits: Set<Int>?) : AutoCloseable {

    private val viewport = integers(GLES20.GL_VIEWPORT, 4)
    private val scissor = integers(GLES20.GL_SCISSOR_BOX, 4)
    private val sampleCoverage = GLES20.glGetFloat(GLES20.GL_SAMPLE_COVERAGE_VALUE)
    private val sampleInvert = GLES20.glGetInteger(GLES20.GL_SAMPLE_COVERAGE_INVERT) != 0
    private val hasSampleMask = GLES.getCapabilities().GLES31
    private val sampleMaskEnabled = hasSampleMask && GLES20.glIsEnabled(GLES31.GL_SAMPLE_MASK)
    private val sampleMasks = if (hasSampleMask) {
        IntArray(GLES20.glGetInteger(GLES31.GL_MAX_SAMPLE_MASK_WORDS)) { GLES30.glGetIntegeri(GLES31.GL_SAMPLE_MASK_VALUE, it) }
    } else null
    private val offsetFactor = GLES20.glGetFloat(GLES20.GL_POLYGON_OFFSET_FACTOR)
    private val offsetUnits = GLES20.glGetFloat(GLES20.GL_POLYGON_OFFSET_UNITS)
    private val enabled = BooleanArray(CAPABILITIES.size) { GLES20.glIsEnabled(CAPABILITIES[it]) }
    private val program = GLES20.glGetInteger(GLES30.GL_CURRENT_PROGRAM)
    private val vertexArray = GLES20.glGetInteger(GLES30.GL_VERTEX_ARRAY_BINDING)
    private val arrayBuffer = GLES20.glGetInteger(GLES30.GL_ARRAY_BUFFER_BINDING)
    private val elementBuffer = GLES20.glGetInteger(GLES30.GL_ELEMENT_ARRAY_BUFFER_BINDING)
    private val uniformBuffer = GLES20.glGetInteger(GLES30.GL_UNIFORM_BUFFER_BINDING)
    private val uniformBindings = IndexedBufferBindings.capture(
        GLES20.glGetInteger(GLES30.GL_MAX_UNIFORM_BUFFER_BINDINGS),
        name = { GLES30.glGetIntegeri(GLES30.GL_UNIFORM_BUFFER_BINDING, it) },
        start = { GLES30.glGetInteger64i(GLES30.GL_UNIFORM_BUFFER_START, it) },
        size = { GLES30.glGetInteger64i(GLES30.GL_UNIFORM_BUFFER_SIZE, it) },
    )
    private val pixelPackBuffer = GLES20.glGetInteger(GLES30.GL_PIXEL_PACK_BUFFER_BINDING)
    private val pixelUnpackBuffer = GLES20.glGetInteger(GLES30.GL_PIXEL_UNPACK_BUFFER_BINDING)
    private val drawFramebuffer = GLES20.glGetInteger(GLES30.GL_DRAW_FRAMEBUFFER_BINDING)
    private val readFramebuffer = GLES20.glGetInteger(GLES30.GL_READ_FRAMEBUFFER_BINDING)
    private val renderbuffer = GLES20.glGetInteger(GLES30.GL_RENDERBUFFER_BINDING)
    private val blendSource = GLES20.glGetInteger(GLES30.GL_BLEND_SRC_RGB)
    private val blendDestination = GLES20.glGetInteger(GLES30.GL_BLEND_DST_RGB)
    private val blendSourceAlpha = GLES20.glGetInteger(GLES30.GL_BLEND_SRC_ALPHA)
    private val blendDestinationAlpha = GLES20.glGetInteger(GLES30.GL_BLEND_DST_ALPHA)
    private val blendEquation = GLES20.glGetInteger(GLES30.GL_BLEND_EQUATION_RGB)
    private val blendAlphaEquation = GLES20.glGetInteger(GLES30.GL_BLEND_EQUATION_ALPHA)
    private val blendColor = floats(GLES30.GL_BLEND_COLOR, 4)
    private val depthMask = GLES20.glGetInteger(GLES20.GL_DEPTH_WRITEMASK) != 0
    private val depthFunction = GLES20.glGetInteger(GLES20.GL_DEPTH_FUNC)
    private val depthRange = floats(GLES20.GL_DEPTH_RANGE, 2)
    private val cullFace = GLES20.glGetInteger(GLES20.GL_CULL_FACE_MODE)
    private val frontFace = GLES20.glGetInteger(GLES20.GL_FRONT_FACE)
    private val colorMask = integers(GLES20.GL_COLOR_WRITEMASK, 4)
    private val clearColor = floats(GLES20.GL_COLOR_CLEAR_VALUE, 4)
    private val clearDepth = GLES20.glGetFloat(GLES20.GL_DEPTH_CLEAR_VALUE)
    private val clearStencil = GLES20.glGetInteger(GLES20.GL_STENCIL_CLEAR_VALUE)
    private val stencilFront = integers(FRONT_STENCIL_PARAMETERS)
    private val stencilBack = integers(BACK_STENCIL_PARAMETERS)
    private val activeTexture = GLES20.glGetInteger(GLES30.GL_ACTIVE_TEXTURE)
    private val pixelStore = integers(PIXEL_STORE_PARAMETERS)
    private val textures = TextureUnitBindings.select(
        textureUnits, activeTexture - GLES30.GL_TEXTURE0,
        available = GLES20.glGetInteger(GLES30.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS),
    ).capture(
        targets = TEXTURE_BINDINGS.size,
        select = { GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + it) },
        texture = { GLES20.glGetInteger(TEXTURE_BINDINGS[it].second) },
        sampler = { GLES20.glGetInteger(GLES30.GL_SAMPLER_BINDING) },
    )

    override fun close() {
        // Restore object bindings before the state that depends on those objects.
        GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, drawFramebuffer)
        GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, readFramebuffer)
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, renderbuffer)
        GLES30.glUseProgram(program)
        GLES30.glBindVertexArray(vertexArray)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, arrayBuffer)
        // Element binding belongs to a VAO. In a core context VAO zero has no element binding to change.
        if (vertexArray != 0 || elementBuffer != 0) GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, elementBuffer)
        uniformBindings.restore(
            bindBase = { slot, buffer -> GLES30.glBindBufferBase(GLES30.GL_UNIFORM_BUFFER, slot, buffer) },
            bindRange = { slot, buffer, start, size -> GLES30.glBindBufferRange(GLES30.GL_UNIFORM_BUFFER, slot, buffer, start, size) },
        )
        GLES30.glBindBuffer(GLES30.GL_UNIFORM_BUFFER, uniformBuffer)
        GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, pixelPackBuffer)
        GLES30.glBindBuffer(GLES30.GL_PIXEL_UNPACK_BUFFER, pixelUnpackBuffer)

        textures.restore(
            select = { GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + it) },
            bindTexture = { target, name -> GLES20.glBindTexture(TEXTURE_BINDINGS[target].first, name) },
            bindSampler = GLES30::glBindSampler,
        )

        // Raster, blending, depth and stencil state belong to the caller's pass.
        GLES20.glViewport(viewport[0], viewport[1], viewport[2], viewport[3])
        GLES20.glScissor(scissor[0], scissor[1], scissor[2], scissor[3])
        enabled.forEachIndexed { index, flag -> glesToggle(CAPABILITIES[index], flag) }
        if (hasSampleMask) glesToggle(GLES31.GL_SAMPLE_MASK, sampleMaskEnabled)
        GLES20.glSampleCoverage(sampleCoverage, sampleInvert)
        GLES20.glPolygonOffset(offsetFactor, offsetUnits)
        sampleMasks?.forEachIndexed { index, value -> GLES31.glSampleMaski(index, value) }

        GLES30.glBlendFuncSeparate(blendSource, blendDestination, blendSourceAlpha, blendDestinationAlpha)
        GLES30.glBlendEquationSeparate(blendEquation, blendAlphaEquation)
        GLES30.glBlendColor(blendColor[0], blendColor[1], blendColor[2], blendColor[3])

        GLES20.glDepthMask(depthMask)
        GLES20.glDepthFunc(depthFunction)
        GLES20.glDepthRangef(depthRange[0], depthRange[1])
        GLES20.glCullFace(cullFace)
        GLES20.glFrontFace(frontFace)
        GLES20.glColorMask(colorMask[0] != 0, colorMask[1] != 0, colorMask[2] != 0, colorMask[3] != 0)

        GLES20.glClearColor(clearColor[0], clearColor[1], clearColor[2], clearColor[3])
        GLES20.glClearDepthf(clearDepth)
        GLES20.glClearStencil(clearStencil)
        restoreStencil(GLES20.GL_FRONT, stencilFront)
        restoreStencil(GLES20.GL_BACK, stencilBack)

        pixelStore.forEachIndexed { index, value -> GLES20.glPixelStorei(PIXEL_STORE_PARAMETERS[index], value) }
    }

    companion object {

        private const val STENCIL_DEPTH_FAIL_INDEX = 5
        private const val STENCIL_PASS_INDEX = 6

        private val CAPABILITIES = intArrayOf(
            GLES20.GL_BLEND, GLES20.GL_DEPTH_TEST, GLES20.GL_CULL_FACE, GLES20.GL_SCISSOR_TEST,
            GLES20.GL_STENCIL_TEST, GLES20.GL_POLYGON_OFFSET_FILL, GLES20.GL_DITHER, GLES30.GL_RASTERIZER_DISCARD,
            GLES20.GL_SAMPLE_ALPHA_TO_COVERAGE, GLES20.GL_SAMPLE_COVERAGE,
        )

        private val PIXEL_STORE_PARAMETERS = intArrayOf(
            GLES20.GL_PACK_ALIGNMENT, GLES20.GL_UNPACK_ALIGNMENT, GLES30.GL_PACK_ROW_LENGTH, GLES30.GL_UNPACK_ROW_LENGTH,
            GLES30.GL_PACK_SKIP_PIXELS, GLES30.GL_UNPACK_SKIP_PIXELS, GLES30.GL_PACK_SKIP_ROWS, GLES30.GL_UNPACK_SKIP_ROWS,
        )

        private val FRONT_STENCIL_PARAMETERS = intArrayOf(
            GLES20.GL_STENCIL_FUNC, GLES20.GL_STENCIL_REF, GLES20.GL_STENCIL_VALUE_MASK, GLES20.GL_STENCIL_WRITEMASK,
            GLES20.GL_STENCIL_FAIL, GLES20.GL_STENCIL_PASS_DEPTH_FAIL, GLES20.GL_STENCIL_PASS_DEPTH_PASS,
        )

        private val BACK_STENCIL_PARAMETERS = intArrayOf(
            GLES30.GL_STENCIL_BACK_FUNC, GLES30.GL_STENCIL_BACK_REF, GLES30.GL_STENCIL_BACK_VALUE_MASK,
            GLES30.GL_STENCIL_BACK_WRITEMASK, GLES30.GL_STENCIL_BACK_FAIL, GLES30.GL_STENCIL_BACK_PASS_DEPTH_FAIL,
            GLES30.GL_STENCIL_BACK_PASS_DEPTH_PASS,
        )

        private val TEXTURE_BINDINGS = arrayOf(
            GLES20.GL_TEXTURE_2D to GLES20.GL_TEXTURE_BINDING_2D,
            GLES30.GL_TEXTURE_3D to GLES30.GL_TEXTURE_BINDING_3D,
            GLES30.GL_TEXTURE_CUBE_MAP to GLES30.GL_TEXTURE_BINDING_CUBE_MAP,
            GLES30.GL_TEXTURE_2D_ARRAY to GLES30.GL_TEXTURE_BINDING_2D_ARRAY,
        )

        private fun integers(parameters: IntArray) = IntArray(parameters.size) { GLES20.glGetInteger(parameters[it]) }

        private fun integers(parameter: Int, count: Int) = IntArray(count).also { GLES20.glGetIntegerv(parameter, it) }

        private fun floats(parameter: Int, count: Int) = FloatArray(count).also { GLES20.glGetFloatv(parameter, it) }

        private fun restoreStencil(face: Int, state: IntArray) {
            GLES30.glStencilFuncSeparate(face, state[0], state[1], state[2])
            GLES30.glStencilMaskSeparate(face, state[3])
            GLES30.glStencilOpSeparate(face, state[4], state[STENCIL_DEPTH_FAIL_INDEX], state[STENCIL_PASS_INDEX])
        }
    }
}
