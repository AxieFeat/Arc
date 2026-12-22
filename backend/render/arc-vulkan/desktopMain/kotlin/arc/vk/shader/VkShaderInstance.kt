package arc.vk.shader

import arc.asset.StringAsset
import arc.graphics.BufferUsage
import arc.graphics.EmptyShaderInstance
import arc.graphics.GraphicsBuffer
import arc.shader.BinaryShader
import arc.shader.ShaderInstance
import arc.shader.ShaderSettings
import arc.shader.UniformBuffer
import arc.shader.UniformProvider
import arc.vk.graphics.VkGraphicsBuffer
import arc.vk.graphics.VkResource
import java.nio.ByteBuffer
import korlibs.math.geom.Matrix3
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector2F
import korlibs.math.geom.Vector3F
import korlibs.math.geom.Vector4F

@Suppress("MethodOverloading") // Each uniform type implements a separate shader API overload.
internal class VkShaderInstance(
    override val vertex: String,
    override val fragment: String,
    override val settings: ShaderSettings
) : VkResource(), ShaderInstance, BinaryShader {

    private val providers = mutableListOf<UniformProvider>()
    private var compiled: VulkanProgram? = null

    val program: VulkanProgram
        get() {
            checkOpen()
            return checkNotNull(compiled) { "Shader is not compiled" }
        }

    init {
        device.track(this)
    }

    override fun load(vertexCode: ByteArray, fragmentCode: ByteArray, pushLimit: Int) {
        checkOpen()
        require(pushLimit in 0..device.physical.limits.maxPushConstantsSize())
        val source = VulkanShaderSource(vertex, fragment, pushLimit)
        val replacement = VulkanProgram(device, source, vertexCode to fragmentCode)
        compiled?.let { device.defer(it::cleanup) }
        compiled = replacement
    }

    override fun compileShaders() {
        checkOpen()
        val source = VulkanShaderSource(vertex, fragment, device.physical.limits.maxPushConstantsSize())
        val replacement = VulkanProgram(device, source)
        compiled?.let { device.defer(it::cleanup) }
        compiled = replacement
    }

    override fun bind() {
        checkOpen()
        check(compiled != null) { "Shader is not compiled" }
        context.shader = this
        providers.forEach { it.provide(this) }
    }

    override fun unbind() {
        checkOpen()
        context.shader = EmptyShaderInstance
    }

    override fun addProvider(provider: UniformProvider) {
        providers.add(provider)
    }

    override fun bindStorage(name: String, buffer: GraphicsBuffer) {
        val current = program
        val binding = current.source.buffers[name] ?: error("Unknown storage block $name")
        require(buffer is VkGraphicsBuffer && buffer.device === context.device && BufferUsage.STORAGE in buffer.usage)
        require(buffer.size <= context.capabilities.maxStorageBufferRange)
        current.storage[binding - current.units.size - current.blocks.size] = buffer
    }

    override fun uploadUniformBuffer(name: String, buffer: UniformBuffer) {
        val current = program
        val binding = current.source.blocks[name] ?: return
        require(buffer is VkUniformBuffer) { "Uniform buffer belongs to a different backend" }
        buffer.checkOpen()
        current.blocks[binding - current.units.size] = buffer
    }

    private inline fun uniform(name: String, type: String, write: ByteBuffer.(Int) -> Unit) {
        val current = program
        val member = current.source.members[name] ?: return
        require(member.type == type || type == "int" && member.type == "bool") { "Uniform $name expects ${member.type}" }
        checkNotNull(current.values).edit { write(member.offset) }
    }

    override fun setUniform(name: String, value: Boolean) {
        setUniform(name, if (value) 1 else 0)
    }

    override fun setUniform(name: String, value: Int) {
        val current = program
        val sampler = current.source.samplers[name]
        if (sampler != null) {
            require(value in context.textureUnits) { "Invalid texture unit $value" }
            current.units[sampler] = value
        } else {
            uniform(name, "int") { putInt(it, value) }
        }
    }

    override fun setUniform(name: String, value: Float) {
        uniform(name, "float") { putFloat(it, value) }
    }

    override fun setUniform(name: String, value: Vector2F) {
        uniform(name, "vec2") { putFloat(it, value.x).putFloat(it + 4, value.y) }
    }

    override fun setUniform(name: String, value: Vector3F) {
        uniform(name, "vec3") { putFloat(it, value.x).putFloat(it + 4, value.y).putFloat(it + 8, value.z) }
    }

    override fun setUniform(name: String, value: Vector4F) {
        uniform(name, "vec4") { column(it, value.x, value.y, value.z, value.w) }
    }

    override fun setUniform(name: String, value: Matrix3) {
        uniform(name, "mat3") {
            column(it, value.v00, value.v10, value.v20, 0f)
            column(it + COLUMN_BYTES, value.v01, value.v11, value.v21, 0f)
            column(it + COLUMN_BYTES * 2, value.v02, value.v12, value.v22, 0f)
        }
    }

    override fun setUniform(name: String, value: Matrix4) {
        uniform(name, "mat4") {
            column(it, value.v00, value.v10, value.v20, value.v30)
            column(it + COLUMN_BYTES, value.v01, value.v11, value.v21, value.v31)
            column(it + COLUMN_BYTES * 2, value.v02, value.v12, value.v22, value.v32)
            column(it + COLUMN_BYTES * 3, value.v03, value.v13, value.v23, value.v33)
        }
    }

    private fun ByteBuffer.column(offset: Int, x: Float, y: Float, z: Float, w: Float) {
        putFloat(offset, x).putFloat(offset + 4, y).putFloat(offset + 8, z).putFloat(offset + 3 * Float.SIZE_BYTES, w)
    }

    override fun destroy() {
        compiled?.cleanup()
        compiled = null
    }

    object Factory : ShaderInstance.Factory {

        override fun create(vertexShader: StringAsset, fragmentShader: StringAsset, shaderSettings: ShaderSettings): ShaderInstance {
            return VkShaderInstance(vertexShader.text, fragmentShader.text, shaderSettings)
        }
    }

    companion object {

        private const val COLUMN_BYTES = 4 * Float.SIZE_BYTES
    }
}
