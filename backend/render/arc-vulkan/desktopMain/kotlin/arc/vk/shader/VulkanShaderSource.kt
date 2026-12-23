package arc.vk.shader

/**
 * Arc shaders use named uniforms and a symmetric clip volume. Keep a single layout for
 * both stages so providers can update a value independently of the stage reading it.
 */
internal class VulkanShaderSource(vertex: String, fragment: String, pushLimit: Int) {

    data class Member(val type: String, val offset: Int)

    val members = linkedMapOf<String, Member>()
    val samplers = linkedMapOf<String, Int>()
    val blocks = linkedMapOf<String, Int>()
    val buffers = linkedMapOf<String, Int>()
    val vertexCode: String
    val fragmentCode: String
    val push: Boolean
    val size: Int
    val dynamic: Boolean get() = size > 0 && !push

    init {
        val vs = sanitize(vertex)
        val fs = sanitize(fragment)
        var offset = 0
        val types = mutableMapOf<String, String>()

        for (stage in listOf(vs, fs)) {
            for (match in uniform.findAll(stage)) {
                val (type, name) = match.destructured
                require(types.getOrPut(name) { type } == type) { "Uniform $name has conflicting types" }
                if (type == "sampler2D") {
                    samplers.getOrPut(name) { samplers.size }
                } else if (name !in members) {
                    offset = addMember(type, name, offset)
                }
            }
        }

        size = align(offset, 16)
        push = size in 1..pushLimit
        for (stage in listOf(vs, fs)) {
            for (match in block.findAll(stage)) {
                blocks.getOrPut(match.groupValues[1]) { samplers.size + blocks.size }
            }
        }

        for (stage in listOf(vs, fs)) {
            for (match in buffer.findAll(stage)) {
                buffers.getOrPut(match.groupValues[1]) { samplers.size + blocks.size + buffers.size }
            }
        }

        val fields = members.entries.joinToString("\n") { (name, member) ->
            "    layout(offset = ${member.offset}) ${member.type} $name;"
        }
        val storage = if (push) "push_constant" else "set = 0, binding = ${samplers.size + blocks.size + buffers.size}"
        val header = if (size == 0) "" else "layout(std140, $storage) uniform ArcUniforms {\n$fields\n};\n"

        val varyings = varyingLocations(vs, fs)
        vertexCode = translate(vs, header, true, varyings)
        fragmentCode = translate(fs, header, false, varyings)
    }

    private fun addMember(type: String, name: String, start: Int): Int {
        val bytes = when (type) {
            "bool", "int", "float" -> 4
            "vec2" -> 8
            "vec3", "vec4" -> 16
            "mat3" -> 3 * 16
            "mat4" -> 4 * 16
            else -> error("Unsupported uniform type $type. Use a uniform block for structured data")
        }

        val offset = align(start, minOf(bytes, 16))
        members[name] = Member(type, offset)
        return offset + bytes
    }

    private fun align(offset: Int, alignment: Int) = (offset + alignment - 1) and -alignment

    private fun sanitize(code: String): String {
        return comments.replace(code, " ").replace(version, "").trimStart()
    }

    private fun varyingLocations(vertex: String, fragment: String): Map<String, Int> {
        val outputs = varying.findAll(vertex).filter { it.groupValues[2] == "out" }
        val inputs = varying.findAll(fragment).filter { it.groupValues[2] == "in" }
        val locations = mutableMapOf<String, Int>()
        val widths = mutableMapOf<String, Int>()
        val reserved = mutableSetOf<Int>()

        // Reserve explicit locations from both stages before assigning the remaining ones by name.
        for (match in outputs + inputs) {
            val layout = match.groupValues[1]
            val type = match.groupValues[3]
            val name = match.groupValues[4]
            val columns = matrix.matchEntire(type)?.groupValues?.get(1)?.toInt() ?: 1
            widths[name] = columns
            val index = location.find(layout)?.groupValues?.get(1)?.toInt() ?: continue
            require(locations.getOrPut(name) { index } == index) { "Varying $name has conflicting locations" }
            reserved.addAll(index until index + columns)
        }

        var next = 0
        for ((name, columns) in widths) {
            if (name in locations) continue
            while ((next until next + columns).any { it in reserved }) {
                next++
            }
            locations[name] = next
            next += columns
        }
        return locations
    }

    private fun translate(code: String, header: String, vertex: Boolean, varyings: Map<String, Int>): String {
        var source = uniform.replace(code) {
            val name = it.groupValues[2]
            if (it.groupValues[1] == "sampler2D") {
                "layout(set = 0, binding = ${samplers.getValue(name)}) uniform sampler2D $name;"
            } else ""
        }

        source = block.replace(source) {
            val name = it.groupValues[1]
            "layout(std140, set = 0, binding = ${blocks.getValue(name)}) uniform $name {"
        }

        source = buffer.replace(source) {
            val name = it.groupValues[1]
            "layout(std430, set = 0, binding = ${buffers.getValue(name)}) readonly buffer $name {"
        }

        val direction = if (vertex) "out" else "in"
        source = varying.replace(source) {
            if (it.groupValues[2] != direction || location.containsMatchIn(it.groupValues[1])) return@replace it.value
            val index = varyings.getValue(it.groupValues[4])
            "layout(location = $index) ${it.value}"
        }

        if (vertex) {
            source = main.replaceFirst(source, "void arcVertex()")
            source += "\n" + """
                void main() {
                    arcVertex();
                    gl_Position.z = (gl_Position.z + gl_Position.w) * 0.5;
                }
            """.trimIndent()
        }

        source = source.replace("gl_VertexID", "gl_VertexIndex").replace("gl_InstanceID", "gl_InstanceIndex")
        return "#version 450\n$header$source"
    }

    companion object {

        private val comments = Regex("""//[^\n]*|/\*[\s\S]*?\*/""")
        private val version = Regex("""(?m)^\s*#\s*version[^\n]*""")
        private val main = Regex("""\bvoid\s+main\s*\(\s*(?:void\s*)?\)""")
        private const val LAYOUT = """(?:layout\s*\([^)]*\)\s*)"""
        private const val PRECISION = """(?:(?:lowp|mediump|highp)\s+)?"""
        private val uniform = Regex("""$LAYOUT?\buniform\s+$PRECISION(\w+)\s+(\w+)\s*;""")
        private val buffer = Regex("""$LAYOUT?\breadonly\s+buffer\s+(\w+)\s*\{""")
        private val block = Regex("""$LAYOUT?\buniform\s+(\w+)\s*\{""")
        private val varying = Regex("""($LAYOUT)?\b(?:flat\s+|smooth\s+|noperspective\s+)?(in|out)\s+$PRECISION(\w+)\s+(\w+)\s*;""")
        private val location = Regex("""\blocation\s*=\s*(\d+)""")
        private val matrix = Regex("""mat([234])(?:x[234])?""")
    }
}
