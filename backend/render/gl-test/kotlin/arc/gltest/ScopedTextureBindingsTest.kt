package arc.gltest

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable

@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class ScopedTextureBindingsTest {

    @Test
    fun restoresDeclaredAndActiveUnits() = withPassContext {
        val texture = NativeGl.glGenTextures()
        val cube = NativeGl.glGenTextures()
        val sampler = NativeGl.glGenSamplers()
        try {
            val high = NativeGl.glGetInteger(NativeGl.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS) - 1
            for (unit in intArrayOf(0, 2, high)) {
                bind(unit, texture, cube, sampler)
            }
            NativeContext.beginScopedPass(setOf(2)).use {
                bind(high, 0, 0, 0)
                bind(2, 0, 0, 0)
                bind(0, 0, 0, 0)
            }
            assertEquals(NativeGl.GL_TEXTURE0 + high, NativeGl.glGetInteger(NativeGl.GL_ACTIVE_TEXTURE))
            assertBindings(0, 0, 0, 0)
            assertBindings(2, texture, cube, sampler)
            assertBindings(high, texture, cube, sampler)
            NativeContext.beginScopedPass().use {
                bind(high, 0, 0, 0)
                bind(2, 0, 0, 0)
                bind(0, texture, cube, sampler)
            }
            assertEquals(NativeGl.GL_TEXTURE0 + high, NativeGl.glGetInteger(NativeGl.GL_ACTIVE_TEXTURE))
            assertBindings(0, 0, 0, 0)
            assertBindings(2, texture, cube, sampler)
            assertBindings(high, texture, cube, sampler)
            assertThrows(IllegalArgumentException::class.java) { NativeContext.beginScopedPass(setOf(0, high + 1)) }
            assertEquals(NativeGl.GL_TEXTURE0 + high, NativeGl.glGetInteger(NativeGl.GL_ACTIVE_TEXTURE))
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            NativeGl.glDeleteTextures(texture)
            NativeGl.glDeleteTextures(cube)
            NativeGl.glDeleteSamplers(sampler)
        }
    }

    private fun bind(unit: Int, texture: Int, cube: Int, sampler: Int) {
        NativeGl.glActiveTexture(NativeGl.GL_TEXTURE0 + unit)
        NativeGl.glBindTexture(NativeGl.GL_TEXTURE_2D, texture)
        NativeGl.glBindTexture(NativeGl.GL_TEXTURE_CUBE_MAP, cube)
        NativeGl.glBindSampler(unit, sampler)
    }

    private fun assertBindings(unit: Int, texture: Int, cube: Int, sampler: Int) {
        NativeGl.glActiveTexture(NativeGl.GL_TEXTURE0 + unit)
        assertEquals(texture, NativeGl.glGetInteger(NativeGl.GL_TEXTURE_BINDING_2D))
        assertEquals(cube, NativeGl.glGetInteger(NativeGl.GL_TEXTURE_BINDING_CUBE_MAP))
        assertEquals(sampler, NativeGl.glGetInteger(NativeGl.GL_SAMPLER_BINDING))
    }
}
