package arc.gl

import arc.Application
import arc.ArcObjectProvider
import arc.gl.graphics.GlRenderContext
import arc.gl.graphics.vertex.GlVertexArrayBuffer
import arc.gl.graphics.vertex.GlVertexBuffer
import arc.gl.shader.GlShaderInstance
import arc.gl.shader.GlUniformBuffer
import arc.gl.texture.GlTextureAtlas
import arc.gl.window.GlfwGlWindow
import arc.graphics.vertex.VertexArrayBuffer
import arc.graphics.vertex.VertexBuffer
import arc.shader.FrameBuffer
import arc.shader.ShaderInstance
import arc.shader.SimpleFrameBuffer
import arc.shader.UniformBuffer
import arc.texture.TextureAtlasLoader
import arc.texture.TextureLoader
import arc.util.provider.register
import arc.window.Window

internal object GlFactoryProvider {

    private val provider = ArcObjectProvider

    @JvmStatic
    fun bootstrap(overwrite: Boolean = false) {
        try {
            provider.register<Application.Provider>(GlApplication.Provider, overwrite)

            provider.register<Window.Factory>(GlfwGlWindow.Factory)

            provider.register<TextureLoader.Factory>(GlTextureAtlas.factory, overwrite)
            provider.register<TextureAtlasLoader.Factory>(GlTextureAtlas.factory, overwrite)

            provider.register<VertexBuffer.Factory>(GlVertexBuffer.Factory, overwrite)
            provider.register<VertexArrayBuffer.Factory>(GlVertexArrayBuffer.Factory, overwrite)

            provider.register<FrameBuffer.Factory>(SimpleFrameBuffer.Factory { GlRenderContext }, overwrite)
            provider.register<ShaderInstance.Factory>(GlShaderInstance.Factory, overwrite)
            provider.register<UniformBuffer.Factory>(GlUniformBuffer.Factory, overwrite)
        } catch (e: IllegalStateException) {
            throw RuntimeException("Can not initialize OpenGL Application, because some application already initialized!", e)
        }
    }
}
