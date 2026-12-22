package arc.gl.graphics

import arc.graphics.IndexedBufferBindings
import arc.graphics.TextureUnitBindings
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL12
import org.lwjgl.opengl.GL13
import org.lwjgl.opengl.GL14
import org.lwjgl.opengl.GL15
import org.lwjgl.opengl.GL20
import org.lwjgl.opengl.GL21
import org.lwjgl.opengl.GL30
import org.lwjgl.opengl.GL31
import org.lwjgl.opengl.GL32
import org.lwjgl.opengl.GL33
import org.lwjgl.system.MemoryStack

/**
 * One native snapshot per lexical pass. Ordinary draws and state setters never query the driver.
 */
internal class GlRenderStateSnapshot private constructor(textureUnits: Set<Int>?, query: ScalarQueries) : AutoCloseable {

    private val viewport = integers(GL11.GL_VIEWPORT, 4)
    private val scissor = integers(GL11.GL_SCISSOR_BOX, 4)
    private val polygonMode = integers(GL11.GL_POLYGON_MODE, 2)
    private val logicMode = query.integer(GL11.GL_LOGIC_OP_MODE)
    private val sampleCoverage = GL11.glGetFloat(GL13.GL_SAMPLE_COVERAGE_VALUE)
    private val sampleInvert = query.integer(GL13.GL_SAMPLE_COVERAGE_INVERT) != 0
    private val sampleMasks = IntArray(query.integer(GL32.GL_MAX_SAMPLE_MASK_WORDS)) { query.indexed(GL32.GL_SAMPLE_MASK_VALUE, it) }
    private val offsetFactor = GL11.glGetFloat(GL11.GL_POLYGON_OFFSET_FACTOR)
    private val offsetUnits = GL11.glGetFloat(GL11.GL_POLYGON_OFFSET_UNITS)
    private val enabled = BooleanArray(CAPABILITIES.size) { GL11.glIsEnabled(CAPABILITIES[it]) }
    private val clipDistances = BooleanArray(query.integer(GL30.GL_MAX_CLIP_DISTANCES)) { GL11.glIsEnabled(GL30.GL_CLIP_DISTANCE0 + it) }
    private val program = query.integer(GL20.GL_CURRENT_PROGRAM)
    private val vertexArray = query.integer(GL30.GL_VERTEX_ARRAY_BINDING)
    private val arrayBuffer = query.integer(GL15.GL_ARRAY_BUFFER_BINDING)
    private val elementBuffer = query.integer(GL15.GL_ELEMENT_ARRAY_BUFFER_BINDING)
    private val uniformBuffer = query.integer(GL31.GL_UNIFORM_BUFFER_BINDING)
    private val uniformBindings = IndexedBufferBindings.capture(
        query.integer(GL31.GL_MAX_UNIFORM_BUFFER_BINDINGS),
        name = { query.indexed(GL31.GL_UNIFORM_BUFFER_BINDING, it) },
        start = { query.wide(GL31.GL_UNIFORM_BUFFER_START, it) },
        size = { query.wide(GL31.GL_UNIFORM_BUFFER_SIZE, it) },
    )
    private val pixelPackBuffer = query.integer(GL21.GL_PIXEL_PACK_BUFFER_BINDING)
    private val pixelUnpackBuffer = query.integer(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING)
    private val drawFramebuffer = query.integer(GL30.GL_DRAW_FRAMEBUFFER_BINDING)
    private val readFramebuffer = query.integer(GL30.GL_READ_FRAMEBUFFER_BINDING)
    private val renderbuffer = query.integer(GL30.GL_RENDERBUFFER_BINDING)
    private val blendSource = query.integer(GL14.GL_BLEND_SRC_RGB)
    private val blendDestination = query.integer(GL14.GL_BLEND_DST_RGB)
    private val blendSourceAlpha = query.integer(GL14.GL_BLEND_SRC_ALPHA)
    private val blendDestinationAlpha = query.integer(GL14.GL_BLEND_DST_ALPHA)
    private val blendEquation = query.integer(GL20.GL_BLEND_EQUATION_RGB)
    private val blendAlphaEquation = query.integer(GL20.GL_BLEND_EQUATION_ALPHA)
    private val blendColor = floats(GL14.GL_BLEND_COLOR, 4)
    private val depthMask = query.integer(GL11.GL_DEPTH_WRITEMASK) != 0
    private val depthFunction = query.integer(GL11.GL_DEPTH_FUNC)
    private val depthRange = DoubleArray(2).also { GL11.glGetDoublev(GL11.GL_DEPTH_RANGE, it) }
    private val cullFace = query.integer(GL11.GL_CULL_FACE_MODE)
    private val frontFace = query.integer(GL11.GL_FRONT_FACE)
    private val colorMask = integers(GL11.GL_COLOR_WRITEMASK, 4)
    private val clearColor = floats(GL11.GL_COLOR_CLEAR_VALUE, 4)
    private val clearDepth = GL11.glGetDouble(GL11.GL_DEPTH_CLEAR_VALUE)
    private val clearStencil = query.integer(GL11.GL_STENCIL_CLEAR_VALUE)
    private val stencilFront = query.integers(FRONT_STENCIL_PARAMETERS)
    private val stencilBack = query.integers(BACK_STENCIL_PARAMETERS)
    private val activeTexture = query.integer(GL13.GL_ACTIVE_TEXTURE)
    private val pixelStore = query.integers(PIXEL_STORE_PARAMETERS)
    private val textures = TextureUnitBindings.select(
        textureUnits, activeTexture - GL13.GL_TEXTURE0,
        available = query.integer(GL20.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS),
    ).capture(
        targets = TEXTURE_BINDINGS.size,
        select = { GL13.glActiveTexture(GL13.GL_TEXTURE0 + it) },
        texture = { query.integer(TEXTURE_BINDINGS[it].second) },
        sampler = { query.integer(GL33.GL_SAMPLER_BINDING) },
    )

    override fun close() {
        // Restore object bindings before the state that depends on those objects.
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFramebuffer)
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFramebuffer)
        GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, renderbuffer)
        GL20.glUseProgram(program)
        GL30.glBindVertexArray(vertexArray)
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, arrayBuffer)
        // Element binding belongs to a VAO. In a core context VAO zero has no element binding to change.
        if (vertexArray != 0 || elementBuffer != 0) GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, elementBuffer)
        uniformBindings.restore(
            bindBase = { slot, buffer -> GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, slot, buffer) },
            bindRange = { slot, buffer, start, size -> GL30.glBindBufferRange(GL31.GL_UNIFORM_BUFFER, slot, buffer, start, size) },
        )
        GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, uniformBuffer)
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pixelPackBuffer)
        GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, pixelUnpackBuffer)

        textures.restore(
            select = { GL13.glActiveTexture(GL13.GL_TEXTURE0 + it) },
            bindTexture = { target, name -> GL11.glBindTexture(TEXTURE_BINDINGS[target].first, name) },
            bindSampler = GL33::glBindSampler,
        )

        // Raster, blending, depth and stencil state belong to the caller's pass.
        GL11.glViewport(viewport[0], viewport[1], viewport[2], viewport[3])
        GL11.glScissor(scissor[0], scissor[1], scissor[2], scissor[3])
        enabled.forEachIndexed { index, flag -> glToggle(CAPABILITIES[index], flag) }
        clipDistances.forEachIndexed { index, flag -> glToggle(GL30.GL_CLIP_DISTANCE0 + index, flag) }
        // Core OpenGL applies polygon mode to both faces; compatibility contexts may store separate values.
        if (polygonMode[1] == 0 || polygonMode[0] == polygonMode[1]) GL11.glPolygonMode(GL11.GL_FRONT_AND_BACK, polygonMode[0])
        else {
            GL11.glPolygonMode(GL11.GL_FRONT, polygonMode[0])
            GL11.glPolygonMode(GL11.GL_BACK, polygonMode[1])
        }
        GL11.glLogicOp(logicMode)
        GL13.glSampleCoverage(sampleCoverage, sampleInvert)
        sampleMasks.forEachIndexed { index, value -> GL32.glSampleMaski(index, value) }
        GL11.glPolygonOffset(offsetFactor, offsetUnits)

        GL14.glBlendFuncSeparate(blendSource, blendDestination, blendSourceAlpha, blendDestinationAlpha)
        GL20.glBlendEquationSeparate(blendEquation, blendAlphaEquation)
        GL14.glBlendColor(blendColor[0], blendColor[1], blendColor[2], blendColor[3])

        GL11.glDepthMask(depthMask)
        GL11.glDepthFunc(depthFunction)
        GL11.glDepthRange(depthRange[0], depthRange[1])
        GL11.glCullFace(cullFace)
        GL11.glFrontFace(frontFace)
        GL11.glColorMask(colorMask[0] != 0, colorMask[1] != 0, colorMask[2] != 0, colorMask[3] != 0)

        GL11.glClearColor(clearColor[0], clearColor[1], clearColor[2], clearColor[3])
        GL11.glClearDepth(clearDepth)
        GL11.glClearStencil(clearStencil)
        restoreStencil(GL11.GL_FRONT, stencilFront)
        restoreStencil(GL11.GL_BACK, stencilBack)

        pixelStore.forEachIndexed { index, value -> GL11.glPixelStorei(PIXEL_STORE_PARAMETERS[index], value) }
    }

    /** Stack-backed scalar outputs are shared only while this snapshot is being constructed. */
    private class ScalarQueries(stack: MemoryStack) {

        private val scalar = stack.callocInt(1)
        private val range = stack.callocLong(1)

        fun integer(parameter: Int): Int {
            GL11.glGetIntegerv(parameter, scalar)
            return scalar[0]
        }

        fun indexed(parameter: Int, index: Int): Int {
            GL30.glGetIntegeri_v(parameter, index, scalar)
            return scalar[0]
        }

        fun wide(parameter: Int, index: Int): Long {
            GL32.glGetInteger64i_v(parameter, index, range)
            return range[0]
        }

        fun integers(parameters: IntArray) = IntArray(parameters.size) { integer(parameters[it]) }
    }

    companion object {

        private const val STENCIL_DEPTH_FAIL_INDEX = 5
        private const val STENCIL_PASS_INDEX = 6

        private val CAPABILITIES = intArrayOf(
            GL11.GL_BLEND, GL11.GL_DEPTH_TEST, GL11.GL_CULL_FACE, GL11.GL_SCISSOR_TEST,
            GL11.GL_STENCIL_TEST, GL11.GL_POLYGON_OFFSET_FILL, GL11.GL_DITHER, GL30.GL_RASTERIZER_DISCARD,
            GL11.GL_COLOR_LOGIC_OP, GL13.GL_SAMPLE_ALPHA_TO_COVERAGE, GL13.GL_SAMPLE_COVERAGE, GL32.GL_SAMPLE_MASK,
        )

        private val PIXEL_STORE_PARAMETERS = intArrayOf(
            GL11.GL_PACK_ALIGNMENT, GL11.GL_UNPACK_ALIGNMENT, GL11.GL_PACK_ROW_LENGTH, GL11.GL_UNPACK_ROW_LENGTH,
            GL11.GL_PACK_SKIP_PIXELS, GL11.GL_UNPACK_SKIP_PIXELS, GL11.GL_PACK_SKIP_ROWS, GL11.GL_UNPACK_SKIP_ROWS,
        )

        private val FRONT_STENCIL_PARAMETERS = intArrayOf(
            GL11.GL_STENCIL_FUNC, GL11.GL_STENCIL_REF, GL11.GL_STENCIL_VALUE_MASK, GL11.GL_STENCIL_WRITEMASK,
            GL11.GL_STENCIL_FAIL, GL11.GL_STENCIL_PASS_DEPTH_FAIL, GL11.GL_STENCIL_PASS_DEPTH_PASS,
        )

        private val BACK_STENCIL_PARAMETERS = intArrayOf(
            GL20.GL_STENCIL_BACK_FUNC, GL20.GL_STENCIL_BACK_REF, GL20.GL_STENCIL_BACK_VALUE_MASK,
            GL20.GL_STENCIL_BACK_WRITEMASK, GL20.GL_STENCIL_BACK_FAIL, GL20.GL_STENCIL_BACK_PASS_DEPTH_FAIL,
            GL20.GL_STENCIL_BACK_PASS_DEPTH_PASS,
        )

        private val TEXTURE_BINDINGS = arrayOf(
            GL11.GL_TEXTURE_1D to GL11.GL_TEXTURE_BINDING_1D,
            GL11.GL_TEXTURE_2D to GL11.GL_TEXTURE_BINDING_2D,
            GL12.GL_TEXTURE_3D to GL12.GL_TEXTURE_BINDING_3D,
            GL13.GL_TEXTURE_CUBE_MAP to GL13.GL_TEXTURE_BINDING_CUBE_MAP,
            GL30.GL_TEXTURE_1D_ARRAY to GL30.GL_TEXTURE_BINDING_1D_ARRAY,
            GL30.GL_TEXTURE_2D_ARRAY to GL30.GL_TEXTURE_BINDING_2D_ARRAY,
            GL31.GL_TEXTURE_RECTANGLE to GL31.GL_TEXTURE_BINDING_RECTANGLE,
            GL31.GL_TEXTURE_BUFFER to GL31.GL_TEXTURE_BINDING_BUFFER,
            GL32.GL_TEXTURE_2D_MULTISAMPLE to GL32.GL_TEXTURE_BINDING_2D_MULTISAMPLE,
            GL32.GL_TEXTURE_2D_MULTISAMPLE_ARRAY to GL32.GL_TEXTURE_BINDING_2D_MULTISAMPLE_ARRAY,
        )

        fun capture(textureUnits: Set<Int>?): GlRenderStateSnapshot = MemoryStack.stackPush().use { stack ->
            GlRenderStateSnapshot(textureUnits, ScalarQueries(stack))
        }

        private fun integers(parameter: Int, count: Int) = IntArray(count).also { GL11.glGetIntegerv(parameter, it) }

        private fun floats(parameter: Int, count: Int) = FloatArray(count).also { GL11.glGetFloatv(parameter, it) }

        private fun restoreStencil(face: Int, state: IntArray) {
            GL20.glStencilFuncSeparate(face, state[0], state[1], state[2])
            GL20.glStencilMaskSeparate(face, state[3])
            GL20.glStencilOpSeparate(face, state[4], state[STENCIL_DEPTH_FAIL_INDEX], state[STENCIL_PASS_INDEX])
        }
    }
}
