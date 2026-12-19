package arc.gl.graphics

import arc.graphics.BlendEquation
import arc.graphics.BlendFactor
import arc.graphics.CompareFunction
import arc.graphics.StencilOperation
import org.lwjgl.opengl.GL11.GL_ALWAYS
import org.lwjgl.opengl.GL11.GL_DECR
import org.lwjgl.opengl.GL11.GL_DST_ALPHA
import org.lwjgl.opengl.GL11.GL_DST_COLOR
import org.lwjgl.opengl.GL11.GL_EQUAL
import org.lwjgl.opengl.GL11.GL_GEQUAL
import org.lwjgl.opengl.GL11.GL_GREATER
import org.lwjgl.opengl.GL11.GL_INCR
import org.lwjgl.opengl.GL11.GL_INVERT
import org.lwjgl.opengl.GL11.GL_KEEP
import org.lwjgl.opengl.GL11.GL_LEQUAL
import org.lwjgl.opengl.GL11.GL_LESS
import org.lwjgl.opengl.GL11.GL_NEVER
import org.lwjgl.opengl.GL11.GL_NOTEQUAL
import org.lwjgl.opengl.GL11.GL_ONE
import org.lwjgl.opengl.GL11.GL_ONE_MINUS_DST_ALPHA
import org.lwjgl.opengl.GL11.GL_ONE_MINUS_DST_COLOR
import org.lwjgl.opengl.GL11.GL_ONE_MINUS_SRC_ALPHA
import org.lwjgl.opengl.GL11.GL_ONE_MINUS_SRC_COLOR
import org.lwjgl.opengl.GL11.GL_REPLACE
import org.lwjgl.opengl.GL11.GL_SRC_ALPHA
import org.lwjgl.opengl.GL11.GL_SRC_COLOR
import org.lwjgl.opengl.GL11.GL_ZERO
import org.lwjgl.opengl.GL11.glDisable
import org.lwjgl.opengl.GL11.glEnable
import org.lwjgl.opengl.GL14.GL_DECR_WRAP
import org.lwjgl.opengl.GL14.GL_FUNC_ADD
import org.lwjgl.opengl.GL14.GL_FUNC_REVERSE_SUBTRACT
import org.lwjgl.opengl.GL14.GL_FUNC_SUBTRACT
import org.lwjgl.opengl.GL14.GL_INCR_WRAP
import org.lwjgl.opengl.GL14.GL_MAX
import org.lwjgl.opengl.GL14.GL_MIN

internal fun BlendFactor.glValue(): Int = when (this) {
    BlendFactor.ZERO -> GL_ZERO
    BlendFactor.ONE -> GL_ONE
    BlendFactor.SOURCE_COLOR -> GL_SRC_COLOR
    BlendFactor.ONE_MINUS_SOURCE_COLOR -> GL_ONE_MINUS_SRC_COLOR
    BlendFactor.DESTINATION_COLOR -> GL_DST_COLOR
    BlendFactor.ONE_MINUS_DESTINATION_COLOR -> GL_ONE_MINUS_DST_COLOR
    BlendFactor.SOURCE_ALPHA -> GL_SRC_ALPHA
    BlendFactor.ONE_MINUS_SOURCE_ALPHA -> GL_ONE_MINUS_SRC_ALPHA
    BlendFactor.DESTINATION_ALPHA -> GL_DST_ALPHA
    BlendFactor.ONE_MINUS_DESTINATION_ALPHA -> GL_ONE_MINUS_DST_ALPHA
}

internal fun BlendEquation.glValue(): Int = when (this) {
    BlendEquation.ADD -> GL_FUNC_ADD
    BlendEquation.SUBTRACT -> GL_FUNC_SUBTRACT
    BlendEquation.REVERSE_SUBTRACT -> GL_FUNC_REVERSE_SUBTRACT
    BlendEquation.MIN -> GL_MIN
    BlendEquation.MAX -> GL_MAX
}

internal fun CompareFunction.glValue(): Int = when (this) {
    CompareFunction.NEVER -> GL_NEVER
    CompareFunction.LESS -> GL_LESS
    CompareFunction.EQUAL -> GL_EQUAL
    CompareFunction.LESS_OR_EQUAL -> GL_LEQUAL
    CompareFunction.GREATER -> GL_GREATER
    CompareFunction.NOT_EQUAL -> GL_NOTEQUAL
    CompareFunction.GREATER_OR_EQUAL -> GL_GEQUAL
    CompareFunction.ALWAYS -> GL_ALWAYS
}

internal fun StencilOperation.glValue(): Int = when (this) {
    StencilOperation.KEEP -> GL_KEEP
    StencilOperation.ZERO -> GL_ZERO
    StencilOperation.REPLACE -> GL_REPLACE
    StencilOperation.INCREMENT_CLAMP -> GL_INCR
    StencilOperation.DECREMENT_CLAMP -> GL_DECR
    StencilOperation.INVERT -> GL_INVERT
    StencilOperation.INCREMENT_WRAP -> GL_INCR_WRAP
    StencilOperation.DECREMENT_WRAP -> GL_DECR_WRAP
}

internal fun glToggle(capability: Int, enabled: Boolean) {
    if (enabled) glEnable(capability) else glDisable(capability)
}
