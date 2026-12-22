package arc.vk.shader

import arc.shader.spirvVertexLocations
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.lwjgl.util.shaderc.Shaderc

/** Shaderc-only checks, independent of a window or Vulkan device. */
class VulkanShaderCompilerTest {

    /** Each mode retains its original target version, and only Arc graphics assign implicit locations. */
    @Test
    fun keepsProfilesIndependent() {
        VulkanShaderCompiler().use { compiler ->
            val implicit = "#version 450\nin vec4 position;\nvoid main() { gl_Position = position; }"
            val explicit = implicit.replace("in vec4", "layout(location = 0) in vec4")
            val graphics = compile(compiler, implicit, VulkanShaderCompiler.Profile.GRAPHICS)
            assertEquals(setOf(0), spirvVertexLocations(ByteBuffer.wrap(graphics)))
            assertEquals(SPIRV_1_3, version(graphics))
            assertEquals(SPIRV_1_5, version(compile(compiler, explicit, VulkanShaderCompiler.Profile.SURFACE)))
            assertEquals(SPIRV_1_0, version(compile(compiler, explicit, VulkanShaderCompiler.Profile.COMPUTE)))
            assertThrows(IllegalArgumentException::class.java) { compile(compiler, implicit, VulkanShaderCompiler.Profile.SURFACE) }
            assertThrows(IllegalStateException::class.java) { compile(compiler, "not a shader", VulkanShaderCompiler.Profile.GRAPHICS) }
            assertArrayEquals(graphics, compile(compiler, implicit, VulkanShaderCompiler.Profile.GRAPHICS))
        }
    }

    /** A failed consumer must not poison later compilations; a closed owner must never reinitialize. */
    @Test
    fun survivesConsumerFailure() {
        val compiler = VulkanShaderCompiler()
        val source = "#version 450\nvoid main() { gl_Position = vec4(1.0); }"
        try {
            assertThrows(IllegalStateException::class.java) {
                compiler.compile(source, Shaderc.shaderc_vertex_shader, "vertex", VulkanShaderCompiler.Profile.GRAPHICS) { error("consumer failed") }
            }
            assertEquals(SPIRV_1_3, version(compile(compiler, source, VulkanShaderCompiler.Profile.GRAPHICS)))
        } finally {
            compiler.cleanup()
            compiler.cleanup()
        }
        assertThrows(IllegalStateException::class.java) { compile(compiler, source, VulkanShaderCompiler.Profile.GRAPHICS) }
    }

    private fun compile(compiler: VulkanShaderCompiler, text: String, profile: VulkanShaderCompiler.Profile): ByteArray {
        return compiler.compile(text, Shaderc.shaderc_vertex_shader, "vertex", profile) { view ->
            ByteArray(view.remaining()).also { view.get(it) }
        }
    }

    private fun version(bytes: ByteArray) = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(Int.SIZE_BYTES)

    private companion object {

        const val SPIRV_1_0 = 0x00010000
        const val SPIRV_1_3 = 0x00010300
        const val SPIRV_1_5 = 0x00010500
    }
}
