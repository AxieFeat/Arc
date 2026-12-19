package arc.gl.graphics

import arc.graphics.PolygonMode
import arc.graphics.RasterState
import arc.graphics.RenderCapabilities
import arc.graphics.requireRaster
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL13
import org.lwjgl.opengl.GL30
import org.lwjgl.opengl.GL32

internal fun applyGlRaster(supported: RenderCapabilities, state: RasterState) {
    supported.requireRaster(state)

    GL11.glPolygonMode(
        GL11.GL_FRONT_AND_BACK, when (state.polygonMode) {
            PolygonMode.FILL -> GL11.GL_FILL
            PolygonMode.LINE -> GL11.GL_LINE
            PolygonMode.POINT -> GL11.GL_POINT
        }
    )
    glToggle(GL30.GL_RASTERIZER_DISCARD, state.discard)
    glToggle(GL11.GL_COLOR_LOGIC_OP, state.logicOperation)
    glToggle(GL13.GL_SAMPLE_ALPHA_TO_COVERAGE, state.alphaToCoverage)
    glToggle(GL13.GL_SAMPLE_COVERAGE, state.sampleCoverage)
    glToggle(GL32.GL_SAMPLE_MASK, state.sampleMask)
    for (index in 0 until supported.maxClipDistances) {
        glToggle(GL30.GL_CLIP_DISTANCE0 + index, index in state.clipDistances)
    }
}
