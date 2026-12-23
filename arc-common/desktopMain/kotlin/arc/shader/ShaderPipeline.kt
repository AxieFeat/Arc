package arc.shader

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
