package arc.gles.graphics

import arc.graphics.IndexedBufferBindings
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
    private val sampleMasks = if (GLES.getCapabilities().GLES31)
        IntArray(GLES20.glGetInteger(GLES31.GL_MAX_SAMPLE_MASK_WORDS)) { GLES30.glGetIntegeri(GLES31.GL_SAMPLE_MASK_VALUE, it) } else IntArray(0)
    private val enabled = intArrayOf(
        GLES20.GL_BLEND, GLES20.GL_DEPTH_TEST, GLES20.GL_CULL_FACE, GLES20.GL_SCISSOR_TEST,
        GLES20.GL_STENCIL_TEST, GLES20.GL_POLYGON_OFFSET_FILL, GLES20.GL_DITHER, GLES30.GL_RASTERIZER_DISCARD,
        GLES20.GL_SAMPLE_ALPHA_TO_COVERAGE, GLES20.GL_SAMPLE_COVERAGE,
    ).toList().plus(if (GLES.getCapabilities().GLES31) listOf(GLES31.GL_SAMPLE_MASK) else emptyList()).associateWith(GLES20::glIsEnabled)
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
    private val stencilFront = stencil(false)
    private val stencilBack = stencil(true)
    private val activeTexture = GLES20.glGetInteger(GLES30.GL_ACTIVE_TEXTURE)
    private val pixelStore = intArrayOf(
        GLES20.GL_PACK_ALIGNMENT, GLES20.GL_UNPACK_ALIGNMENT, GLES30.GL_PACK_ROW_LENGTH, GLES30.GL_UNPACK_ROW_LENGTH,
        GLES30.GL_PACK_SKIP_PIXELS, GLES30.GL_UNPACK_SKIP_PIXELS, GLES30.GL_PACK_SKIP_ROWS, GLES30.GL_UNPACK_SKIP_ROWS,
    ).associateWith(GLES20::glGetInteger)
    private val textures = run {
        val count = GLES20.glGetInteger(GLES30.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS)
        val units = textureUnits?.also { requested ->
            require(requested.all { it in 0 until count }) { "Texture unit is outside 0 until $count" }
        }?.plus(activeTexture - GLES30.GL_TEXTURE0)?.sorted() ?: (0 until count).toList()
        try {
            units.map { unit ->
                GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
                TextureBindings(
                    unit, TEXTURE_BINDINGS.map { (target, binding) -> target to GLES20.glGetInteger(binding) },
                    GLES20.glGetInteger(GLES30.GL_SAMPLER_BINDING)
                )
            }
        } finally {
            GLES30.glActiveTexture(activeTexture)
        }
    }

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

        textures.forEach { bindings ->
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + bindings.unit)
            bindings.targets.forEach { (target, texture) -> GLES20.glBindTexture(target, texture) }
            GLES30.glBindSampler(bindings.unit, bindings.sampler)
        }
        GLES30.glActiveTexture(activeTexture)

        // Raster, blending, depth and stencil state belong to the caller's pass.
        GLES20.glViewport(viewport[0], viewport[1], viewport[2], viewport[3])
        GLES20.glScissor(scissor[0], scissor[1], scissor[2], scissor[3])
        enabled.forEach(::glesToggle)
        GLES20.glSampleCoverage(sampleCoverage, sampleInvert)
        sampleMasks.forEachIndexed { index, value -> GLES31.glSampleMaski(index, value) }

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

        pixelStore.forEach(GLES20::glPixelStorei)
    }

    private data class TextureBindings(val unit: Int, val targets: List<Pair<Int, Int>>, val sampler: Int)

    companion object {

        private const val STENCIL_DEPTH_FAIL_INDEX = 5
        private const val STENCIL_PASS_INDEX = 6

        private val TEXTURE_BINDINGS = listOf(
            GLES20.GL_TEXTURE_2D to GLES20.GL_TEXTURE_BINDING_2D,
            GLES30.GL_TEXTURE_3D to GLES30.GL_TEXTURE_BINDING_3D,
            GLES30.GL_TEXTURE_CUBE_MAP to GLES30.GL_TEXTURE_BINDING_CUBE_MAP,
            GLES30.GL_TEXTURE_2D_ARRAY to GLES30.GL_TEXTURE_BINDING_2D_ARRAY,
        )

        private fun integers(parameter: Int, count: Int) = IntArray(count).also { GLES20.glGetIntegerv(parameter, it) }

        private fun floats(parameter: Int, count: Int) = FloatArray(count).also { GLES20.glGetFloatv(parameter, it) }

        private fun stencil(back: Boolean): IntArray = if (back) intArrayOf(
            GLES30.GL_STENCIL_BACK_FUNC, GLES30.GL_STENCIL_BACK_REF, GLES30.GL_STENCIL_BACK_VALUE_MASK,
            GLES30.GL_STENCIL_BACK_WRITEMASK, GLES30.GL_STENCIL_BACK_FAIL, GLES30.GL_STENCIL_BACK_PASS_DEPTH_FAIL,
            GLES30.GL_STENCIL_BACK_PASS_DEPTH_PASS,
        ).map(GLES20::glGetInteger).toIntArray() else intArrayOf(
            GLES20.GL_STENCIL_FUNC, GLES20.GL_STENCIL_REF, GLES20.GL_STENCIL_VALUE_MASK, GLES20.GL_STENCIL_WRITEMASK,
            GLES20.GL_STENCIL_FAIL, GLES20.GL_STENCIL_PASS_DEPTH_FAIL, GLES20.GL_STENCIL_PASS_DEPTH_PASS,
        ).map(GLES20::glGetInteger).toIntArray()

        private fun restoreStencil(face: Int, state: IntArray) {
            GLES30.glStencilFuncSeparate(face, state[0], state[1], state[2])
            GLES30.glStencilMaskSeparate(face, state[3])
            GLES30.glStencilOpSeparate(face, state[4], state[STENCIL_DEPTH_FAIL_INDEX], state[STENCIL_PASS_INDEX])
        }
    }
}
