package arc.gltest

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable

@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class ScopedRasterStateTest {

    @Test
    fun restoresFacesAndPixelStore() = withPassContext {
        NativeGl.glEnable(NativeGl.GL_STENCIL_TEST)
        NativeGl.glDisable(NativeGl.GL_DITHER)
        NativeGl.glStencilFuncSeparate(NativeGl.GL_FRONT, NativeGl.GL_LESS, 1, 3)
        NativeGl.glStencilFuncSeparate(NativeGl.GL_BACK, NativeGl.GL_GREATER, 2, 8)
        NativeGl.glStencilMaskSeparate(NativeGl.GL_FRONT, 3)
        NativeGl.glStencilMaskSeparate(NativeGl.GL_BACK, 8)
        NativeGl.glStencilOpSeparate(NativeGl.GL_FRONT, NativeGl.GL_KEEP, NativeGl.GL_INCR, NativeGl.GL_REPLACE)
        NativeGl.glStencilOpSeparate(NativeGl.GL_BACK, NativeGl.GL_ZERO, NativeGl.GL_DECR, NativeGl.GL_INVERT)
        NativeGl.glPixelStorei(NativeGl.GL_PACK_ALIGNMENT, 1)
        NativeGl.glPixelStorei(NativeGl.GL_UNPACK_ALIGNMENT, 8)
        NativeGl.glPixelStorei(NativeGl.GL_UNPACK_ROW_LENGTH, 16)
        NativeGl.glPixelStorei(NativeGl.GL_PACK_SKIP_PIXELS, 2)
        val before = rasterState()
        NativeContext.beginScopedPass(emptySet()).use {
            NativeGl.glEnable(NativeGl.GL_DITHER)
            NativeGl.glDisable(NativeGl.GL_STENCIL_TEST)
            NativeGl.glStencilFunc(NativeGl.GL_ALWAYS, 0, 0)
            NativeGl.glStencilMask(0)
            NativeGl.glStencilOp(NativeGl.GL_REPLACE, NativeGl.GL_KEEP, NativeGl.GL_KEEP)
            NativeGl.glPixelStorei(NativeGl.GL_PACK_ALIGNMENT, 4)
            NativeGl.glPixelStorei(NativeGl.GL_UNPACK_ALIGNMENT, 4)
            NativeGl.glPixelStorei(NativeGl.GL_UNPACK_ROW_LENGTH, 0)
            NativeGl.glPixelStorei(NativeGl.GL_PACK_SKIP_PIXELS, 0)
        }
        assertEquals(before, rasterState())
        assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
    }

    @Test
    fun restoresPolygonOffset() = withPassContext {
        NativeGl.glEnable(NativeGl.GL_POLYGON_OFFSET_FILL)
        NativeGl.glPolygonOffset(OFFSET_FACTOR, -3f)
        NativeContext.beginScopedPass(emptySet()).use {
            NativeGl.glDisable(NativeGl.GL_POLYGON_OFFSET_FILL)
            NativeGl.glPolygonOffset(-1f, 4f)
        }
        assertEquals(OFFSET_FACTOR, NativeGl.glGetFloat(NativeGl.GL_POLYGON_OFFSET_FACTOR))
        assertEquals(-3f, NativeGl.glGetFloat(NativeGl.GL_POLYGON_OFFSET_UNITS))
        assertTrue(NativeGl.glIsEnabled(NativeGl.GL_POLYGON_OFFSET_FILL))
        assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
    }

    private fun rasterState(): List<Int> = listOf(
        NativeGl.GL_STENCIL_TEST, NativeGl.GL_DITHER,
        NativeGl.GL_STENCIL_FUNC, NativeGl.GL_STENCIL_REF, NativeGl.GL_STENCIL_VALUE_MASK, NativeGl.GL_STENCIL_WRITEMASK,
        NativeGl.GL_STENCIL_FAIL, NativeGl.GL_STENCIL_PASS_DEPTH_FAIL, NativeGl.GL_STENCIL_PASS_DEPTH_PASS,
        NativeGl.GL_STENCIL_BACK_FUNC, NativeGl.GL_STENCIL_BACK_REF, NativeGl.GL_STENCIL_BACK_VALUE_MASK, NativeGl.GL_STENCIL_BACK_WRITEMASK,
        NativeGl.GL_STENCIL_BACK_FAIL, NativeGl.GL_STENCIL_BACK_PASS_DEPTH_FAIL, NativeGl.GL_STENCIL_BACK_PASS_DEPTH_PASS,
        NativeGl.GL_PACK_ALIGNMENT, NativeGl.GL_UNPACK_ALIGNMENT, NativeGl.GL_UNPACK_ROW_LENGTH, NativeGl.GL_PACK_SKIP_PIXELS,
    ).map(NativeGl::glGetInteger)

    private companion object {

        const val OFFSET_FACTOR = 2.5f
    }
}
