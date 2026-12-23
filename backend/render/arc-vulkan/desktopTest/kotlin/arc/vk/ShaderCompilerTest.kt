package arc.vk

import arc.shader.ShaderPackage
import arc.shader.spirvVertexLocations
import arc.vk.shader.main
import java.io.File
import java.nio.ByteBuffer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

@Suppress("MagicNumber") // Literal test vectors make the expected values explicit.
class ShaderCompilerTest {

    @Test
    fun vertexLocations(@TempDir root: File) {
        val sources = root.resolve("sources").apply { mkdirs() }
        sources.resolve("cube.vsh").writeText("""
            #version 410
            layout(location = 0) in vec3 position;
            layout(location = 3) in mat4 transform;
            void main() { gl_Position = transform * vec4(position, 1.0); }
        """.trimIndent())
        sources.resolve("cube.fsh").writeText("#version 410\nout vec4 color;\nvoid main() { color = vec4(1.0); }")
        main(arrayOf(root.path, sources.path))
        val shader = ShaderPackage.read(root.resolve("arc/shaders/cube.arc.shaders").inputStream())
        val code = ByteBuffer.wrap(shader.vertex.spirv)
        assertEquals(setOf(0, 3, 4, 5, 6), spirvVertexLocations(code))
        assertEquals(0, code.position())
    }

    @Test
    fun incrementalIncludes(@TempDir root: File) {
        val output = root.resolve("compiled")
        val sources = root.resolve("sources").apply { mkdirs() }
        val include = sources.resolve("position.glsl")
        val vertex = "void main() { gl_Position = vec4(1.0); }"
        include.writeText(vertex)
        for (name in listOf("cube", "sky")) {
            val body = if (name == "cube") "#include \"position.glsl\"" else vertex
            sources.resolve("$name.vsh").writeText("#version 410\n$body")
            sources.resolve("$name.fsh").writeText("#version 410\nout vec4 color;\nvoid main() { color = vec4(1.0); }")
        }

        compile(output, sources)
        val previous = ShaderPackage.read(artifact(output, "cube").inputStream())
        val old = 1_600_000_000_000L
        assertTrue(artifact(output, "sky").setLastModified(old))
        assertTrue(artifact(output, "cube").setLastModified(old))
        compile(output, sources)
        assertEquals(old, artifact(output, "cube").lastModified())
        include.writeText(vertex.replace("1.0", "0.5"))
        compile(output, sources)
        val next = ShaderPackage.read(artifact(output, "cube").inputStream())
        assertNotEquals(previous.hash, next.hash)
        assertEquals(old, artifact(output, "sky").lastModified())
        include.writeText("#include \"position.glsl\"")
        assertThrows(IllegalArgumentException::class.java) { compile(output, sources) }
        assertEquals(next.hash, ShaderPackage.read(artifact(output, "cube").inputStream()).hash)
    }

    private fun compile(output: File, sources: File) = main(arrayOf(output.path, sources.path))

    private fun artifact(output: File, name: String) = output.resolve("arc/shaders/$name.arc.shaders")
}
