package arc.gles

import arc.Application
import arc.gles.graphics.GlesRenderContext
import arc.gles.graphics.vertex.GlesVertexArrayBuffer
import arc.gles.graphics.vertex.GlesVertexBuffer
import arc.gles.shader.GlesShaderInstance
import arc.gles.shader.GlesUniformBuffer
import arc.gles.texture.GlesTextureAtlas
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

internal object GlesFactoryProvider {

    fun bootstrap(provider: ObjectProvider) {
        provider.register<Application.Provider>(GlesApplication.Provider, overwrite = false)

        provider.register<TextureLoader.Factory>(GlesTextureAtlas.factory, overwrite = false)
        provider.register<TextureAtlasLoader.Factory>(GlesTextureAtlas.factory, overwrite = false)

        provider.register<VertexBuffer.Factory>(GlesVertexBuffer.Factory, overwrite = false)
        provider.register<VertexArrayBuffer.Factory>(GlesVertexArrayBuffer.Factory, overwrite = false)

        provider.register<FrameBuffer.Factory>(SimpleFrameBuffer.Factory { GlesRenderContext }, overwrite = false)
        provider.register<ShaderInstance.Factory>(GlesShaderInstance.Factory, overwrite = false)
        provider.register<UniformBuffer.Factory>(GlesUniformBuffer.Factory, overwrite = false)
    }
}
