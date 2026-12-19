package arc.gl.shader

import arc.asset.StringAsset
import arc.gl.graphics.GlContextResource
import arc.gl.graphics.GlRenderContext
import arc.graphics.EmptyShaderInstance
import arc.graphics.matrixBuffer
import arc.shader.ShaderInstance
import arc.shader.ShaderSettings
import arc.shader.UniformBuffer
import arc.shader.UniformProvider
import korlibs.math.geom.Matrix3
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector2F
import korlibs.math.geom.Vector3F
import korlibs.math.geom.Vector4F
import org.lwjgl.opengl.ARBUniformBufferObject.GL_INVALID_INDEX
import org.lwjgl.opengl.ARBUniformBufferObject.GL_UNIFORM_BUFFER
import org.lwjgl.opengl.ARBUniformBufferObject.glBindBufferBase
import org.lwjgl.opengl.ARBUniformBufferObject.glGetUniformBlockIndex
import org.lwjgl.opengl.ARBUniformBufferObject.glUniformBlockBinding
import org.lwjgl.opengl.GL20
import org.lwjgl.system.MemoryStack

@Suppress("MethodOverloading") // Each uniform type implements a separate shader API overload.
internal class GlShaderInstance(
    override val vertex: String,
    override val fragment: String,
    override val settings: ShaderSettings
) : GlContextResource(), ShaderInstance {

    private var id = 0
    private var vertexShaderId = 0
    private var fragmentShaderId = 0

    private val providers = mutableListOf<UniformProvider>()
    private val uniformBlocks = mutableMapOf<String, Int>()
    private val uniformLocations = mutableMapOf<String, Int>()

    override fun compileShaders() {
        requireCurrentContext()
        cleanup()
        id = GL20.glCreateProgram()
        try {
            vertexShaderId = createShader(vertex, GL20.GL_VERTEX_SHADER)
            fragmentShaderId = createShader(fragment, GL20.GL_FRAGMENT_SHADER)
            link()
        } catch (failure: Throwable) {
            if (vertexShaderId != 0) GL20.glDeleteShader(vertexShaderId)
            if (fragmentShaderId != 0) GL20.glDeleteShader(fragmentShaderId)
            cleanup()
            throw failure
        } finally {
            vertexShaderId = 0
            fragmentShaderId = 0
        }
    }

    override fun bind() {
        requireCurrentContext()
        check(id != 0) { "Shader is not compiled or is closed" }
        GL20.glUseProgram(id)
        GlRenderContext.shader = this

        providers.forEach { it.provide(this) }
    }

    override fun unbind() {
        requireCurrentContext()
        GL20.glUseProgram(0)

        GlRenderContext.shader = EmptyShaderInstance
    }

    override fun cleanup() {
        if (id != 0) {
            if (isCurrentContext()) GL20.glDeleteProgram(id)
            id = 0
        }
        uniformLocations.clear()
        uniformBlocks.clear()
    }

    override fun addProvider(provider: UniformProvider) {
        providers.add(provider)
    }

    override fun setUniform(name: String, value: Boolean) {
        setUniform(name, if (value) 1 else 0)
    }

    override fun setUniform(name: String, value: Int) {
        uniform(name) { GL20.glUniform1i(this, value) }
    }

    override fun setUniform(name: String, value: Float) {
        uniform(name) { GL20.glUniform1f(this, value) }
    }

    override fun setUniform(name: String, value: Matrix3) {
        uniform(name) {
            MemoryStack.stackPush().use { stack ->
                GL20.glUniformMatrix3fv(this, false, stack.matrixBuffer(value))
            }
        }
    }

    override fun setUniform(name: String, value: Matrix4) {
        uniform(name) {
            MemoryStack.stackPush().use { stack ->
                GL20.glUniformMatrix4fv(this, false, stack.matrixBuffer(value))
            }
        }
    }

    override fun setUniform(name: String, value: Vector4F) {
        uniform(name) {
            GL20.glUniform4f(this, value.x, value.y, value.z, value.w)
        }
    }

    override fun setUniform(name: String, value: Vector3F) {
        uniform(name) {
            GL20.glUniform3f(this, value.x, value.y, value.z)
        }
    }

    override fun setUniform(name: String, value: Vector2F) {
        uniform(name) {
            GL20.glUniform2f(this, value.x, value.y)
        }
    }

    override fun uploadUniformBuffer(name: String, buffer: UniformBuffer) {
        requireCurrentContext()
        require(buffer is GlUniformBuffer && buffer.id != 0) { "Invalid uniform buffer" }
        check(buffer.resourceGeneration == resourceGeneration) { "Uniform buffer belongs to an old context" }
        val blockIndex = uniformBlocks.getOrPut(name) { glGetUniformBlockIndex(id, name) }
        if (blockIndex != GL_INVALID_INDEX) {
            glUniformBlockBinding(id, blockIndex, 0)
            glBindBufferBase(GL_UNIFORM_BUFFER, 0, buffer.id)
        }
    }

    private inline fun uniform(name: String, value: Int.() -> Unit) {
        requireCurrentContext()
        check(id != 0) { "Shader is not compiled or is closed" }
        val location: Int = uniformLocations.getOrPut(name) { GL20.glGetUniformLocation(id, name) }

        if (location != -1) value.invoke(location)
    }

    private fun createShader(shaderCode: String, shaderType: Int): Int {
        val shaderId = GL20.glCreateShader(shaderType)
        check(shaderId != 0) { "Error creating shader of type $shaderType" }

        GL20.glShaderSource(shaderId, shaderCode)
        GL20.glCompileShader(shaderId)

        if (GL20.glGetShaderi(shaderId, GL20.GL_COMPILE_STATUS) == 0) {
            val message = GL20.glGetShaderInfoLog(shaderId, MAX_LOG_LENGTH)
            GL20.glDeleteShader(shaderId)
            error("Error compiling Shader code: $message")
        }

        GL20.glAttachShader(id, shaderId)

        return shaderId
    }

    private fun link() {
        GL20.glLinkProgram(id)

        check(GL20.glGetProgrami(id, GL20.GL_LINK_STATUS) != 0) {
            "Error linking Shader code: ${GL20.glGetProgramInfoLog(id, MAX_LOG_LENGTH)}"
        }

        GL20.glDetachShader(id, vertexShaderId)
        GL20.glDetachShader(id, fragmentShaderId)
        GL20.glDeleteShader(vertexShaderId)
        GL20.glDeleteShader(fragmentShaderId)
    }

    object Factory : ShaderInstance.Factory {

        override fun create(
            vertexShader: StringAsset,
            fragmentShader: StringAsset,
            shaderSettings: ShaderSettings
        ): ShaderInstance {
            return GlShaderInstance(vertexShader.text, fragmentShader.text, shaderSettings)
        }
    }

    private companion object {

        const val MAX_LOG_LENGTH = 1024
    }
}
