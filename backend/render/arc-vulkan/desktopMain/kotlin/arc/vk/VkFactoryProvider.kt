package arc.vk

import arc.Application
import arc.graphics.vertex.VertexArrayBuffer
import arc.graphics.vertex.VertexBuffer
import arc.shader.FrameBuffer
import arc.shader.ShaderInstance
import arc.shader.SimpleFrameBuffer
import arc.shader.UniformBuffer
import arc.texture.TextureAtlasLoader
import arc.texture.TextureLoader
import arc.util.provider.ObjectProvider
import arc.util.provider.register
import arc.vk.graphics.vertex.VkVertexBuffer
import arc.vk.shader.VkShaderInstance
import arc.vk.shader.VkUniformBuffer
import arc.vk.texture.VkTexture

internal object VkFactoryProvider {

    fun bootstrap(provider: ObjectProvider) {
        provider.register<Application.Provider>(VkApplication.Provider, overwrite = false)

        provider.register<TextureLoader.Factory>(VkTexture.factory, overwrite = false)
        provider.register<TextureAtlasLoader.Factory>(VkTexture.factory, overwrite = false)

        provider.register<VertexBuffer.Factory>(VkVertexBuffer.Factory, overwrite = false)
        provider.register<VertexArrayBuffer.Factory>(VkVertexBuffer.Factory, overwrite = false)

        provider.register<FrameBuffer.Factory>(SimpleFrameBuffer.Factory { VkApplication.renderContext }, overwrite = false)
        provider.register<ShaderInstance.Factory>(VkShaderInstance.Factory, overwrite = false)
        provider.register<UniformBuffer.Factory>(VkUniformBuffer.Factory, overwrite = false)
    }
}
