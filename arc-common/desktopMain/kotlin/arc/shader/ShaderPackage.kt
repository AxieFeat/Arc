package arc.shader

import arc.asset.asRuntimeAsset
import java.io.DataInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Optional binary path. The source pair remains available for legacy drivers and editing.
 */
interface BinaryShader {

    fun load(vertexCode: ByteArray, fragmentCode: ByteArray, pushLimit: Int)
}

data class ShaderModule(val file: String, val glsl: String, val embedded: String, val spirv: ByteArray)

data class ResourceLayout(
    val bindings: Map<String, Int>,
    val offsets: Map<String, Int>,
    val strides: Map<String, Int>,
    val locations: Map<String, Int>,
    val types: Map<String, String>
)

/**
 * The packed binary defines the ABI. Read OpName, OpMemberName and the corresponding decorations.
 */
@Suppress("MagicNumber")
private class Reflection {

    private val slots = mutableMapOf<String, Int>()
    private val members = mutableMapOf<String, Int>()
    private val strides = mutableMapOf<String, Int>()
    private val inputs = mutableMapOf<String, Int>()

    private val types = mutableMapOf<String, String>()

    fun read(module: ShaderModule, vertex: Boolean) {
        val stage = Stage(ByteBuffer.wrap(module.spirv), module.file)
        for ((variable, pointer) in stage.variables) {
            val type = stage.pointers.getValue(pointer)
            val name = stage.names[variable].orEmpty().ifEmpty { stage.names[type].orEmpty() }
            stage.bindings[variable]?.let { slots[name] = it }
            val input = vertex && variable in stage.inputVariables
            if (input) {
                stage.locations[variable]?.let { inputs[name] = it }
            }
            if (variable in stage.bindings || input || name == "ArcUniforms") {
                val signature = stage.signature(type)
                val previous = types.put(name, signature)
                require(previous == null || previous == signature) { "${module.file}: incompatible type for $name" }
            }
        }
        stage.offsets.forEach { (field, value) -> members[stage.fieldName(field)] = value }
        stage.matrixStrides.forEach { (field, value) -> strides[stage.fieldName(field)] = value }
        stage.arrayStrides.forEach { (id, value) -> strides[stage.signature(id)] = value }
    }

    fun layout() = ResourceLayout(slots.toMap(), members.toMap(), strides.toMap(), inputs.toMap(), types.toMap())

    class Stage(private val code: ByteBuffer, file: String) {

        private val words = code.slice().order(ByteOrder.LITTLE_ENDIAN).asIntBuffer()
        private val fields = mutableMapOf<Pair<Int, Int>, String>()
        private val declarations = mutableMapOf<Int, Int>()
        val variables = mutableMapOf<Int, Int>()
        val pointers = mutableMapOf<Int, Int>()
        val names = mutableMapOf<Int, String>()
        val bindings = mutableMapOf<Int, Int>()
        val inputVariables = mutableSetOf<Int>()
        val locations = mutableMapOf<Int, Int>()
        val offsets = mutableMapOf<Pair<Int, Int>, Int>()
        val matrixStrides = mutableMapOf<Pair<Int, Int>, Int>()
        val arrayStrides = mutableMapOf<Int, Int>()

        init {
            require(words.limit() >= 5 && words[0] == 0x07230203) { "Invalid SPIR-V in $file" }
            var i = 5
            while (i < words.limit()) {
                val end = i + (words[i] ushr 16)
                require(end in (i + 1)..words.limit()) { "Invalid SPIR-V instruction at $i" }
                if (i + 1 < end) instruction(i, end)
                i = end
            }
        }

        // Matrices occupy one location per column. Keep the complete layout for composite inputs.
        fun vertexLocations(): Set<Int>? {
            val result = mutableSetOf<Int>()
            for (variable in inputVariables) {
                val type = pointers.getValue(variables.getValue(variable))
                val index = declarations.getValue(type)
                val opcode = words[index] and 0xffff
                if (opcode !in 21..24) return null
                val location = locations[variable] ?: continue
                val columns = if (opcode == 24) words[index + 3] else 1
                val vector = if (opcode == 24) declarations.getValue(words[index + 2]) else index
                val scalar = if (opcode >= 23) declarations.getValue(words[vector + 2]) else index
                if (words[scalar + 2] > 32) return null
                repeat(columns) { result.add(location + it) }
            }
            return result
        }

        private fun instruction(i: Int, end: Int) {
            val id = words[i + 1]
            when (words[i] and 0xffff) {
                5 -> { names[id] = name(i + 2, end) }
                6 -> { fields[id to words[i + 2]] = name(i + 3, end) }
                in 19..31 -> { declarations[id] = i }
                32 -> { pointers[id] = words[i + 3] }
                43 -> { declarations[words[i + 2]] = i }
                59 -> {
                    variables[words[i + 2]] = id
                    if (words[i + 3] == 1) inputVariables.add(words[i + 2])
                }
                71 -> { decorate(i, id) }
                72 -> {
                    val key = id to words[i + 2]
                    when (words[i + 3]) {
                        35 -> offsets[key] = words[i + 4]
                        7 -> matrixStrides[key] = words[i + 4]
                    }
                }
            }
        }

        private fun decorate(i: Int, id: Int) {
            when (words[i + 2]) {
                33 -> bindings[id] = words[i + 3]
                30 -> locations[id] = words[i + 3]
                6 -> arrayStrides[id] = words[i + 3]
            }
        }

        fun fieldName(key: Pair<Int, Int>) = "${names[key.first]}.${fields[key]}"

        // Type IDs vary between compilations, compare their structure instead.
        fun signature(id: Int, depth: Int = 0): String {
            require(depth < 32)
            val i = declarations.getValue(id)
            val opcode = words[i] and 0xffff
            val end = i + (words[i] ushr 16)
            val args = (i + 2 until end).joinToString(",") { j ->
                val operand = words[j]
                when {
                    opcode == 30 || opcode == 28 -> signature(operand, depth + 1)
                    opcode in 23..27 && j == i + 2 && opcode != 26 -> signature(operand, depth + 1)
                    opcode == 43 && j == i + 2 -> ""
                    else -> operand.toString()
                }
            }
            return "$opcode($args)"
        }

        private fun name(start: Int, end: Int): String {
            val bytes = code.slice(start * 4 + code.position(), (end - start) * 4)
            var limit = 0
            while (limit < bytes.limit() && bytes[limit] != 0.toByte()) limit++
            return Charsets.UTF_8.decode(bytes.limit(limit)).toString()
        }
    }
}

/** Active SPIR-V vertex inputs, or null when the full vertex layout is required. */
fun spirvVertexLocations(code: ByteBuffer): Set<Int>? = Reflection.Stage(code, "vertex").vertexLocations()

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
            fun stage(): ShaderModule {
                val file = data.readUTF()
                val glsl = data.readUTF()
                val embedded = data.readUTF()
                val bytes = ByteArray(data.readInt().also { require(it in 1..MAX_STAGE_SIZE) })
                data.readFully(bytes)
                return ShaderModule(file, glsl, embedded, bytes)
            }
            ShaderPackage(data.readUTF(), stage(), stage())
        }
    }
}

/**
 * Publish a replacement only after compilation and layout validation succeed.
 */
class ShaderPipeline(private val embedded: Boolean) : AutoCloseable {

    private var active: ShaderInstance? = null
    private var source: ShaderPackage? = null

    val current get() = checkNotNull(active) { "Shader pipeline is empty" }

    fun reload(candidate: ShaderPackage): ShaderInstance {
        val previous = source
        if (previous?.hash == candidate.hash) return current
        if (previous != null && previous.layout != candidate.layout) {
            val module = if (candidate.vertex.glsl == previous.vertex.glsl) candidate.fragment else candidate.vertex
            val old = if (module === candidate.fragment) previous.fragment else previous.vertex
            val lines = old.glsl.lines()
            val line = module.glsl.lines().withIndex().firstOrNull { it.value != lines.getOrNull(it.index) }?.index ?: 0
            error("${module.file}:${line + 1}: incompatible resource layout")
        }

        val next = candidate.create(embedded)
        val old = active
        active = next
        source = candidate
        old?.cleanup()
        return next
    }

    override fun close() {
        active?.cleanup()
        active = null
        source = null
    }
}
