package arc.d3d

import arc.shader.ShaderInstance
import arc.shader.ShaderSettings
import arc.shader.UniformBuffer
import arc.shader.UniformProvider
import korlibs.math.geom.Matrix3
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector2F
import korlibs.math.geom.Vector3F
import korlibs.math.geom.Vector4F

@Suppress("MagicNumber", "MethodOverloading") // Numeric slots match the Direct3D bridge and shader layout.
internal class D3dShader(
    val context: D3dContext,
    private val vs: ByteArray,
    private val ps: ByteArray,
    offsets: Map<String, Int>
) : ShaderInstance {

    private val locations = offsets.toMap()
    private val providers = mutableListOf<UniformProvider>()
    val words = FloatArray(48)
    val id = context.allocate()
    private var compiled = false
    private var closed = false

    override val resourceGeneration = context.resourceGeneration
    override val vertex get() = if (vs.isBinary()) "DXIL" else vs.decodeToString()
    override val fragment get() = if (ps.isBinary()) "DXIL" else ps.decodeToString()
    override val settings = ShaderSettings.of(locations.keys.toList())

    private fun ByteArray.isBinary() = size >= 4 && decodeToString(0, 4) == "DXBC"

    override fun compileShaders() {
        context.checkActive()
        check(!closed)
        if (compiled) return
        context.bridge.program(id, vs, ps)
        compiled = true
    }

    fun checkCompiled() {
        context.checkActive()
        check(compiled && !closed) { "Program is unavailable" }
    }

    override fun bind() {
        context.bindShader(this)
        providers.forEach { it.provide(this) }
    }

    override fun unbind() {
        context.checkActive()
        if (context.state.shader === this) context.state.shader = null
    }

    override fun addProvider(provider: UniformProvider) {
        providers.add(provider)
    }

    private inline fun store(name: String, size: Int, block: (Int) -> Unit) {
        checkCompiled()
        val offset = locations[name] ?: return
        require(offset in 0..words.lastIndex - size) { "Invalid b0 range for $name" }
        block(offset)
    }

    private fun column(offset: Int, x: Float, y: Float, z: Float, w: Float) {
        words[offset] = x
        words[offset + 1] = y
        words[offset + 2] = z
        words[offset + 3] = w
    }

    override fun setUniform(name: String, value: Boolean) {
        setUniform(name, if (value) 1 else 0)
    }

    override fun setUniform(name: String, value: Int) {
        setUniform(name, Float.fromBits(value))
    }

    override fun setUniform(name: String, value: Float) = store(name, 1) { words[it] = value }

    override fun setUniform(name: String, value: Vector2F) = store(name, 2) {
        words[it] = value.x
        words[it + 1] = value.y
    }

    override fun setUniform(name: String, value: Vector3F) = store(name, 3) {
        words[it] = value.x
        words[it + 1] = value.y
        words[it + 2] = value.z
    }

    override fun setUniform(name: String, value: Vector4F) = store(name, 4) {
        column(it, value.x, value.y, value.z, value.w)
    }

    override fun setUniform(name: String, value: Matrix3) = store(name, 12) {
        column(it, value.v00, value.v10, value.v20, 0f)
        column(it + 4, value.v01, value.v11, value.v21, 0f)
        column(it + 8, value.v02, value.v12, value.v22, 0f)
    }

    override fun setUniform(name: String, value: Matrix4) = store(name, 16) {
        column(it, value.v00, value.v10, value.v20, value.v30)
        column(it + 4, value.v01, value.v11, value.v21, value.v31)
        column(it + 8, value.v02, value.v12, value.v22, value.v32)
        column(it + 12, value.v03, value.v13, value.v23, value.v33)
    }

    override fun uploadUniformBuffer(name: String, buffer: UniformBuffer) {
        throw UnsupportedOperationException("Use b0 constants for $name")
    }

    override fun cleanup() {
        if (closed) return
        if (compiled) context.release(id)
        closed = true
    }
}
