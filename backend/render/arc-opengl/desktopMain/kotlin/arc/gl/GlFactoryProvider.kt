package arc.gl

import arc.Application
import arc.gl.graphics.GlRenderContext
import arc.gl.graphics.vertex.GlVertexArrayBuffer
import arc.gl.graphics.vertex.GlVertexBuffer
import arc.gl.shader.GlShaderInstance
import arc.gl.shader.GlUniformBuffer
import arc.gl.texture.GlTextureAtlas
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

internal object GlFactoryProvider {

    fun bootstrap(provider: ObjectProvider) {
        provider.register<Application.Provider>(GlApplication.Provider, overwrite = false)

        provider.register<TextureLoader.Factory>(GlTextureAtlas.factory, overwrite = false)
        provider.register<TextureAtlasLoader.Factory>(GlTextureAtlas.factory, overwrite = false)

        provider.register<VertexBuffer.Factory>(GlVertexBuffer.Factory, overwrite = false)
        provider.register<VertexArrayBuffer.Factory>(GlVertexArrayBuffer.Factory, overwrite = false)

        provider.register<FrameBuffer.Factory>(SimpleFrameBuffer.Factory { GlRenderContext }, overwrite = false)
        provider.register<ShaderInstance.Factory>(GlShaderInstance.Factory, overwrite = false)
        provider.register<UniformBuffer.Factory>(GlUniformBuffer.Factory, overwrite = false)
    }
}
