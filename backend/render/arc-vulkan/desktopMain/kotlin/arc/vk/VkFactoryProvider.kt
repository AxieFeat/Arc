package arc.vk

import arc.Application
import arc.ArcObjectProvider
import arc.graphics.vertex.VertexArrayBuffer
import arc.graphics.vertex.VertexBuffer
import arc.shader.FrameBuffer
import arc.shader.ShaderInstance
import arc.shader.SimpleFrameBuffer
import arc.shader.UniformBuffer
import arc.texture.TextureAtlasLoader
import arc.texture.TextureLoader
import arc.util.provider.register
import arc.vk.graphics.vertex.VkVertexBuffer
import arc.vk.shader.VkShaderInstance
import arc.vk.shader.VkUniformBuffer
import arc.vk.texture.VkTexture
import arc.vk.window.GlfwVkWindow
import arc.window.Window

internal object VkFactoryProvider {

    private val provider = ArcObjectProvider

    @JvmStatic
    fun bootstrap(overwrite: Boolean = false) {
        try {
            provider.register<Application.Provider>(VkApplication.Provider, overwrite)

            provider.register<Window.Factory>(GlfwVkWindow.Factory, overwrite)

            provider.register<TextureLoader.Factory>(VkTexture.factory, overwrite)
            provider.register<TextureAtlasLoader.Factory>(VkTexture.factory, overwrite)

            provider.register<VertexBuffer.Factory>(VkVertexBuffer.Factory, overwrite)
            provider.register<VertexArrayBuffer.Factory>(VkVertexBuffer.Factory, overwrite)

            provider.register<FrameBuffer.Factory>(SimpleFrameBuffer.Factory { VkApplication.renderContext }, overwrite)
            provider.register<ShaderInstance.Factory>(VkShaderInstance.Factory, overwrite)
            provider.register<UniformBuffer.Factory>(VkUniformBuffer.Factory, overwrite)
        } catch (e: IllegalArgumentException) {
            throw RuntimeException("Can not initialize Vulkan Application, because some application already initialized!", e)
        }
    }
}
