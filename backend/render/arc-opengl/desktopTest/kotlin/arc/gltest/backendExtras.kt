package arc.gltest

import org.lwjgl.opengl.GL

internal typealias NativeGl = org.lwjgl.opengl.GL33C
internal typealias NativeContext = arc.gl.graphics.GlRenderContext
internal typealias NativeShader = arc.gl.shader.GlShaderInstance
internal typealias NativeUniformBuffer = arc.gl.shader.GlUniformBuffer
internal typealias AttachmentStore = arc.gl.graphics.GlAttachments
internal typealias TextureUpload = arc.gl.texture.TextureUtil

internal const val EMBEDDED = false

internal fun installCapabilities() {
    GL.createCapabilities()
}

internal fun clearCapabilities() {
    GL.setCapabilities(null)
}
