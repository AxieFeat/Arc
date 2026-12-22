package arc.gltest

import org.lwjgl.opengles.GLES

internal typealias NativeGl = org.lwjgl.opengles.GLES30
internal typealias HostedGraphics = arc.gles.OpenGLES
internal typealias NativeIdentity = arc.gles.graphics.GlesContextIdentity
internal typealias NativeContext = arc.gles.graphics.GlesRenderContext
internal typealias NativeShader = arc.gles.shader.GlesShaderInstance
internal typealias NativeUniformBuffer = arc.gles.shader.GlesUniformBuffer
internal typealias AttachmentStore = arc.gles.graphics.GlesAttachments
internal typealias TextureUpload = arc.gles.texture.TextureUtil

internal const val EMBEDDED = true

internal val hasBaseInstance: Boolean get() = GLES.getCapabilities().GL_EXT_base_instance

internal fun installCapabilities() {
    GLES.createCapabilities()
}

internal fun clearCapabilities() {
    GLES.setCapabilities(null)
}

internal fun savedCapabilities(): () -> Unit {
    val installed = GLES.getCapabilities()
    return { GLES.setCapabilities(installed) }
}
