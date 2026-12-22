package arc.gl.graphics

import arc.graphics.RenderCapabilities
import arc.graphics.TextureCapabilities
import org.lwjgl.opengl.GL11.GL_MAX_TEXTURE_SIZE
import org.lwjgl.opengl.GL11.glGetInteger
import org.lwjgl.opengl.GL20.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS
import org.lwjgl.opengl.GL30.GL_MAX_CLIP_DISTANCES

internal fun glCapabilities() = RenderCapabilities(
    textures = TextureCapabilities(
        rgba8 = true,
        targets = true,
        depthSampling = true,
        hdr = true,
        maxColors = minOf(
            glGetInteger(org.lwjgl.opengl.GL33C.GL_MAX_COLOR_ATTACHMENTS),
            glGetInteger(org.lwjgl.opengl.GL33C.GL_MAX_DRAW_BUFFERS)
        ),
        maxSamples = if (glGetInteger(org.lwjgl.opengl.GL33C.GL_MAX_SAMPLES) >= 4) 4 else 1
    ),
    geometry = GlGraphicsDevice.limits(),
    timestamps = GlGraphicsDevice.timestampBits() > 0,
    scopedPass = true,
    scissor = true,
    typedState = true,
    renderTargets = true,
    stencilMasks = true,
    maxTextureDimension = glGetInteger(GL_MAX_TEXTURE_SIZE),
    nonSolidFill = true,
    logicOperations = true,
    maxUniformBlockSize = glGetInteger(org.lwjgl.opengl.GL31.GL_MAX_UNIFORM_BLOCK_SIZE),
    maxTextureUnits = glGetInteger(GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS),
    sampleCoverage = true,
    sampleMask = true,
    maxClipDistances = glGetInteger(GL_MAX_CLIP_DISTANCES),
)
