package arc.gles.shader

import arc.asset.StringAsset
import arc.gles.graphics.GlesContextResource
import arc.gles.graphics.GlesRenderContext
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
import org.lwjgl.opengles.GLES20
import org.lwjgl.opengles.GLES31
import org.lwjgl.opengles.EXTSeparateShaderObjects as SeparateShaders
import org.lwjgl.system.MemoryStack

@Suppress("MethodOverloading") // Each uniform type implements a separate shader API overload.
internal class GlesShaderInstance(
    override val vertex: String,
    override val fragment: String,
    override val settings: ShaderSettings
) : GlesContextResource(), ShaderInstance {

    private var id = 0
    private var vertexShaderId = 0
    private var fragmentShaderId = 0

    private val providers = mutableListOf<UniformProvider>()
    private val uniformBlocks = GlesUniformBlocks()
    private val uniformTarget = GlesUniformTarget.current()
    private val supportsFeedback = supportsFeedbackPause()
    private val uniformLocations = mutableMapOf<String, Int>()

    override fun compileShaders() {
        requireCurrentContext()
        cleanup()
        id = GLES20.glCreateProgram()
        try {
            vertexShaderId = createShader(vertex, GLES20.GL_VERTEX_SHADER)
            fragmentShaderId = createShader(fragment, GLES20.GL_FRAGMENT_SHADER)
            link()
        } catch (failure: Throwable) {
            if (vertexShaderId != 0) GLES20.glDeleteShader(vertexShaderId)
            if (fragmentShaderId != 0) GLES20.glDeleteShader(fragmentShaderId)
            cleanup()
            throw failure
        } finally {
            vertexShaderId = 0
            fragmentShaderId = 0
        }
    }

    override fun bind() {
        requireLiveProgram()
        uniformBlocks.validateBorrows()
        selectProgram(id, GlesRenderContext.shader === this, supportsFeedback)
        uniformBlocks.bindValidated()
        GlesRenderContext.shader = this

        providers.forEach { it.provide(this) }
    }

    override fun unbind() {
        requireCurrentContext()
        releaseBinding()
    }

    override fun cleanup() {
        if (id != 0) {
            if (isCurrentContext()) {
                releaseBinding()
                GLES20.glDeleteProgram(id)
            }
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
        uniform(name) {
            uniformTarget.update(
                id,
                direct = { GLES31.glProgramUniform1i(id, this, value) },
                extension = { SeparateShaders.glProgramUniform1iEXT(id, this, value) },
                bound = { GLES20.glUniform1i(this, value) },
            )
        }
    }

    override fun setUniform(name: String, value: Float) {
        uniform(name) {
            uniformTarget.update(
                id,
                direct = { GLES31.glProgramUniform1f(id, this, value) },
                extension = { SeparateShaders.glProgramUniform1fEXT(id, this, value) },
                bound = { GLES20.glUniform1f(this, value) },
            )
        }
    }

    override fun setUniform(name: String, value: Matrix3) {
        uniform(name) {
            MemoryStack.stackPush().use { stack ->
                val data = stack.matrixBuffer(value)
                uniformTarget.update(
                    id,
                    direct = { GLES31.glProgramUniformMatrix3fv(id, this, false, data) },
                    extension = { SeparateShaders.glProgramUniformMatrix3fvEXT(id, this, false, data) },
                    bound = { GLES20.glUniformMatrix3fv(this, false, data) },
                )
            }
        }
    }

    override fun setUniform(name: String, value: Matrix4) {
        uniform(name) {
            MemoryStack.stackPush().use { stack ->
                val data = stack.matrixBuffer(value)
                uniformTarget.update(
                    id,
                    direct = { GLES31.glProgramUniformMatrix4fv(id, this, false, data) },
                    extension = { SeparateShaders.glProgramUniformMatrix4fvEXT(id, this, false, data) },
                    bound = { GLES20.glUniformMatrix4fv(this, false, data) },
                )
            }
        }
    }

    override fun setUniform(name: String, value: Vector4F) {
        uniform(name) {
            uniformTarget.update(
                id,
                direct = { GLES31.glProgramUniform4f(id, this, value.x, value.y, value.z, value.w) },
                extension = { SeparateShaders.glProgramUniform4fEXT(id, this, value.x, value.y, value.z, value.w) },
                bound = { GLES20.glUniform4f(this, value.x, value.y, value.z, value.w) },
            )
        }
    }

    override fun setUniform(name: String, value: Vector3F) {
        uniform(name) {
            uniformTarget.update(
                id,
                direct = { GLES31.glProgramUniform3f(id, this, value.x, value.y, value.z) },
                extension = { SeparateShaders.glProgramUniform3fEXT(id, this, value.x, value.y, value.z) },
                bound = { GLES20.glUniform3f(this, value.x, value.y, value.z) },
            )
        }
    }

    override fun setUniform(name: String, value: Vector2F) {
        uniform(name) {
            uniformTarget.update(
                id,
                direct = { GLES31.glProgramUniform2f(id, this, value.x, value.y) },
                extension = { SeparateShaders.glProgramUniform2fEXT(id, this, value.x, value.y) },
                bound = { GLES20.glUniform2f(this, value.x, value.y) },
            )
        }
    }

    override fun uploadUniformBuffer(name: String, buffer: UniformBuffer) {
        requireLiveProgram()
        require(buffer is GlesUniformBuffer) { "Uniform buffer belongs to a different backend" }
        check(buffer.resourceGeneration == resourceGeneration) { "Uniform buffer belongs to an old context" }
        uniformBlocks.upload(id, name, buffer)
    }

    private inline fun uniform(name: String, value: Int.() -> Unit) {
        requireLiveProgram()
        val location: Int = uniformLocations.getOrPut(name) { GLES20.glGetUniformLocation(id, name) }

        if (location != -1) value.invoke(location)
    }

    private fun releaseBinding() {
        val released = unbindProgram(id, supportsFeedback)
        // A host can change the native program directly. Clear only a stale reference to this
        // shader, unless we actually removed the current native program and no shader remains.
        if (released || GlesRenderContext.shader === this) GlesRenderContext.shader = EmptyShaderInstance
    }

    private fun requireLiveProgram() {
        requireCurrentContext()
        check(id != 0) { "Shader is not compiled or is closed" }
    }

    private fun createShader(shaderCode: String, shaderType: Int): Int {
        val shaderId = GLES20.glCreateShader(shaderType)
        check(shaderId != 0) { "Error creating shader of type $shaderType" }

        GLES20.glShaderSource(shaderId, shaderCode)
        GLES20.glCompileShader(shaderId)

        if (GLES20.glGetShaderi(shaderId, GLES20.GL_COMPILE_STATUS) == 0) {
            val message = GLES20.glGetShaderInfoLog(shaderId, MAX_LOG_LENGTH)
            GLES20.glDeleteShader(shaderId)
            error("Error compiling Shader code: $message")
        }

        GLES20.glAttachShader(id, shaderId)

        return shaderId
    }

    private fun link() {
        GLES20.glLinkProgram(id)

        check(GLES20.glGetProgrami(id, GLES20.GL_LINK_STATUS) != 0) {
            "Error linking Shader code: ${GLES20.glGetProgramInfoLog(id, MAX_LOG_LENGTH)}"
        }

        GLES20.glDetachShader(id, vertexShaderId)
        GLES20.glDetachShader(id, fragmentShaderId)
        GLES20.glDeleteShader(vertexShaderId)
        GLES20.glDeleteShader(fragmentShaderId)
    }

    object Factory : ShaderInstance.Factory {

        override fun create(
            vertexShader: StringAsset,
            fragmentShader: StringAsset,
            shaderSettings: ShaderSettings
        ): ShaderInstance {
            return GlesShaderInstance(vertexShader.text, fragmentShader.text, shaderSettings)
        }
    }

    private companion object {

        const val MAX_LOG_LENGTH = 1024
    }
}
