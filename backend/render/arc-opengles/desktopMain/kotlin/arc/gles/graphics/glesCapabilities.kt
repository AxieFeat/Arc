package arc.gles.graphics

import arc.graphics.RenderCapabilities
import arc.graphics.TextureCapabilities
import org.lwjgl.opengles.GLES.getCapabilities
import org.lwjgl.opengles.GLES20.GL_MAX_TEXTURE_SIZE
import org.lwjgl.opengles.GLES20.glGetInteger
import org.lwjgl.opengles.GLES30.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS

internal fun glesCapabilities() = RenderCapabilities(
    textures = TextureCapabilities(
        rgba8 = true,
        targets = true,
        depthSampling = true,
        hdr = getCapabilities().GL_EXT_color_buffer_half_float || getCapabilities().GL_EXT_color_buffer_float,
        maxColors = minOf(
            glGetInteger(org.lwjgl.opengles.GLES30.GL_MAX_COLOR_ATTACHMENTS),
            glGetInteger(org.lwjgl.opengles.GLES30.GL_MAX_DRAW_BUFFERS)
        ),
        maxSamples = if (glGetInteger(org.lwjgl.opengles.GLES30.GL_MAX_SAMPLES) >= 4) 4 else 1
    ),
    geometry = GlesGraphicsDevice.limits(),
    scopedPass = true,
    scissor = true,
    typedState = true,
    renderTargets = true,
    stencilMasks = true,
    maxTextureDimension = glGetInteger(GL_MAX_TEXTURE_SIZE),
    maxUniformBlockSize = glGetInteger(org.lwjgl.opengles.GLES30.GL_MAX_UNIFORM_BLOCK_SIZE),
    maxTextureUnits = glGetInteger(GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS),
    sampleCoverage = true,
    sampleMask = getCapabilities().GLES31,
)
