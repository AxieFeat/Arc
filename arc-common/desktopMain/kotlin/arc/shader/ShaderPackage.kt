package arc.shader

import arc.asset.asRuntimeAsset
import java.io.DataInputStream
import java.io.InputStream

class ShaderPackage(val hash: String, val vertex: ShaderModule, val fragment: ShaderModule) {

    val layout = Reflection().apply {
        read(vertex, true)
        read(fragment, false)
    }.layout()

    fun create(
        embedded: Boolean = false,
        binary: Boolean = true,
        settings: ShaderSettings = ShaderSettings.of()
    ): ShaderInstance {
        val vs = if (embedded) vertex.embedded else vertex.glsl
        val fs = if (embedded) fragment.embedded else fragment.glsl
        val shader = ShaderInstance.of(vs.asRuntimeAsset(), fs.asRuntimeAsset(), settings)
        try {
            if (binary && shader is BinaryShader) shader.load(vertex.spirv, fragment.spirv, PUSH_LIMIT)
            else shader.compileShaders()
            return shader
        } catch (failure: Throwable) {
            shader.cleanup()
            throw IllegalArgumentException("${vertex.file} + ${fragment.file}: ${failure.message}", failure)
        }
    }

    companion object {

        private const val MAX_STAGE_SIZE = 16 * 1024 * 1024
        const val PUSH_LIMIT = 128
        const val VERSION = "arc.shaders.1"

        fun read(input: InputStream): ShaderPackage = DataInputStream(input.buffered()).use { data ->
            require(data.readUTF() == VERSION) { "Unsupported shader package" }
            ShaderPackage(data.readUTF(), stage(data), stage(data))
        }

        private fun stage(data: DataInputStream): ShaderModule {
            val file = data.readUTF()
            val glsl = data.readUTF()
            val embedded = data.readUTF()
            val bytes = ByteArray(data.readInt().also { require(it in 1..MAX_STAGE_SIZE) })
            data.readFully(bytes)
            return ShaderModule(file, glsl, embedded, bytes)
        }
    }
}
