package arc.vk.graphics

import arc.graphics.EmptyShaderInstance
import arc.graphics.RenderTarget
import arc.graphics.TextureSampler
import arc.graphics.TextureSampling
import arc.shader.ShaderInstance
import arc.texture.EmptyTexture
import arc.texture.Texture
import arc.vk.device.VulkanDevice
import arc.vk.graphics.vertex.VkVertexBuffer
import arc.vk.shader.VkShaderInstance
import arc.vk.shader.VkUniformBuffer
import arc.vk.texture.VkSampledTexture

internal abstract class VkBindingContext(gpu: VulkanDevice) : VkRasterContext(gpu) {

    private val scopes = ArrayDeque<Snapshot>()
    private val linear = lazy { VkTextureSampler(TextureSampling.LINEAR) }
    private val nearest = lazy { VkTextureSampler(TextureSampling.NEAREST) }
    private val repeating = lazy { VkTextureSampler(TextureSampling.LINEAR, repeat = true) }

    val textureUnits = 0 until capabilities.maxTextureUnits
    private val textures = VulkanScopedUnits<VkSampledTexture>()
    private val samplers = VulkanScopedUnits<VkTextureSampler>()
    var vertexBuffer: VkVertexBuffer? = null
    var uniformBuffer: VkUniformBuffer? = null

    override var shader: ShaderInstance = EmptyShaderInstance
    override var texture: Texture = EmptyTexture

    var target: VkRenderTarget? = null
        protected set

    protected fun checkScopesClosed() {
        check(scopes.isEmpty()) { "Close all scoped passes before ending a frame" }
    }

    override fun beginScopedPass(textureUnits: Set<Int>?): AutoCloseable {
        gpu.checkThread()
        require(textureUnits == null || textureUnits.all { it in this.textureUnits }) { "Invalid texture unit" }
        return Snapshot().also { scopes.addLast(it) }
    }

    fun isBound(resource: VkRenderTarget): Boolean {
        return target === resource || scopes.any { it.savedTarget === resource }
    }

    override fun bindShader(shader: ShaderInstance) {
        gpu.checkThread()
        require(shader === EmptyShaderInstance || shader is VkShaderInstance) { "Shader belongs to a different backend" }
        shader.bind()
        this.shader = shader
    }

    override fun bindTexture(texture: Texture) {
        gpu.checkThread()
        require(texture === EmptyTexture || texture is VkSampledTexture) { "Texture belongs to a different backend" }
        texture.bind()
        this.texture = texture
    }

    override fun bindTexture(texture: Texture?, unit: Int) {
        gpu.checkThread()
        require(unit in textureUnits) { "Invalid texture unit $unit" }
        require(texture == null || texture is VkSampledTexture) { "Texture belongs to a different backend" }
        if (unit != 0) texture?.checkReadable()
        if (unit == 0) {
            bindTexture(texture ?: EmptyTexture)
        } else {
            textures.bind(unit, texture, scopes.lastOrNull()?.textureMark ?: -1)
        }
    }

    fun texture(unit: Int): VkSampledTexture {
        val selected = if (unit == 0) texture as? VkSampledTexture else textures[unit]
        return checkNotNull(selected) { "No texture bound to unit $unit" }
    }

    override fun createRgbaTexture(width: Int, height: Int, rgba: ByteArray): Texture =
        device.createRgbaTexture(width, height, rgba)

    override fun createSampler(sampling: TextureSampling): TextureSampler =
        device.createSampler(sampling)

    override fun bindSampler(sampler: TextureSampler?, unit: Int) {
        gpu.checkThread()
        require(unit in textureUnits) { "Invalid texture unit $unit" }
        require(sampler == null || sampler is VkTextureSampler) { "Sampler belongs to a different backend" }
        sampler?.checkOpen()
        samplers.bind(unit, sampler, scopes.lastOrNull()?.samplerMark ?: -1)
    }

    fun sampler(unit: Int, texture: VkSampledTexture): VkTextureSampler {
        val sampler = samplers[unit] ?: when {
            texture.depth -> nearest.value
            texture.repeat -> repeating.value
            else -> linear.value
        }
        require(!texture.depth || sampler.sampling == TextureSampling.NEAREST) { "Depth requires nearest filtering" }
        sampler.checkOpen()
        return sampler
    }

    override fun createRenderTarget(width: Int, height: Int, depthStencil: Boolean): RenderTarget =
        device.createRenderTarget(width, height, depthStencil)

    override fun bindTarget(target: RenderTarget?) {
        gpu.checkThread()
        require(target == null || target is VkRenderTarget) { "Target belongs to a different backend" }
        target?.checkOpen()
        if (this.target !== target) endPass()
        this.target = target
    }

    private inner class Snapshot : AutoCloseable {

        val savedTarget = target
        private val savedState = state
        private val savedViewport = viewport
        private val savedScissor = scissor
        private val savedShader = shader
        private val savedTexture = texture
        val textureMark = textures.mark
        val samplerMark = samplers.mark
        private val savedVertex = vertexBuffer
        private val savedUniform = uniformBuffer
        private val red = clearValue[0]
        private val green = clearValue[1]
        private val blue = clearValue[2]
        private val alpha = clearValue[3]
        private var closed = false

        override fun close() {
            if (closed) return

            gpu.checkThread()
            check(scopes.lastOrNull() === this) { "Render passes must close in reverse creation order" }
            scopes.removeLast()
            closed = true

            bindTarget(savedTarget)
            state = savedState
            viewport = savedViewport
            setScissor(savedScissor)
            shader = savedShader
            texture = savedTexture
            textures.restore(textureMark)
            samplers.restore(samplerMark)
            vertexBuffer = savedVertex
            uniformBuffer = savedUniform
            clearValue[0] = red
            clearValue[1] = green
            clearValue[2] = blue
            clearValue[3] = alpha
        }
    }
}
