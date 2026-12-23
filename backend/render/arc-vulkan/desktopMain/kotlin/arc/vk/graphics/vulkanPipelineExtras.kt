package arc.vk.graphics

import arc.graphics.BlendEquation
import arc.graphics.BlendFactor
import arc.graphics.ColorWriteMask
import arc.graphics.CompareFunction
import arc.graphics.CullMode
import arc.graphics.DrawerMode
import arc.graphics.PolygonMode
import arc.graphics.StencilOperation
import org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_DST_ALPHA
import org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_DST_COLOR
import org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_ONE
import org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_ONE_MINUS_DST_ALPHA
import org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_ONE_MINUS_DST_COLOR
import org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA
import org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_ONE_MINUS_SRC_COLOR
import org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_SRC_ALPHA
import org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_SRC_COLOR
import org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_ZERO
import org.lwjgl.vulkan.VK10.VK_BLEND_OP_ADD
import org.lwjgl.vulkan.VK10.VK_BLEND_OP_MAX
import org.lwjgl.vulkan.VK10.VK_BLEND_OP_MIN
import org.lwjgl.vulkan.VK10.VK_BLEND_OP_REVERSE_SUBTRACT
import org.lwjgl.vulkan.VK10.VK_BLEND_OP_SUBTRACT
import org.lwjgl.vulkan.VK10.VK_COLOR_COMPONENT_A_BIT
import org.lwjgl.vulkan.VK10.VK_COLOR_COMPONENT_B_BIT
import org.lwjgl.vulkan.VK10.VK_COLOR_COMPONENT_G_BIT
import org.lwjgl.vulkan.VK10.VK_COLOR_COMPONENT_R_BIT
import org.lwjgl.vulkan.VK10.VK_COMPARE_OP_ALWAYS
import org.lwjgl.vulkan.VK10.VK_COMPARE_OP_EQUAL
import org.lwjgl.vulkan.VK10.VK_COMPARE_OP_GREATER
import org.lwjgl.vulkan.VK10.VK_COMPARE_OP_GREATER_OR_EQUAL
import org.lwjgl.vulkan.VK10.VK_COMPARE_OP_LESS
import org.lwjgl.vulkan.VK10.VK_COMPARE_OP_LESS_OR_EQUAL
import org.lwjgl.vulkan.VK10.VK_COMPARE_OP_NEVER
import org.lwjgl.vulkan.VK10.VK_COMPARE_OP_NOT_EQUAL
import org.lwjgl.vulkan.VK10.VK_CULL_MODE_BACK_BIT
import org.lwjgl.vulkan.VK10.VK_CULL_MODE_FRONT_AND_BACK
import org.lwjgl.vulkan.VK10.VK_CULL_MODE_FRONT_BIT
import org.lwjgl.vulkan.VK10.VK_CULL_MODE_NONE
import org.lwjgl.vulkan.VK10.VK_POLYGON_MODE_FILL
import org.lwjgl.vulkan.VK10.VK_POLYGON_MODE_LINE
import org.lwjgl.vulkan.VK10.VK_POLYGON_MODE_POINT
import org.lwjgl.vulkan.VK10.VK_PRIMITIVE_TOPOLOGY_LINE_LIST
import org.lwjgl.vulkan.VK10.VK_PRIMITIVE_TOPOLOGY_LINE_STRIP
import org.lwjgl.vulkan.VK10.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_FAN
import org.lwjgl.vulkan.VK10.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST
import org.lwjgl.vulkan.VK10.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_STRIP
import org.lwjgl.vulkan.VK10.VK_STENCIL_OP_DECREMENT_AND_CLAMP
import org.lwjgl.vulkan.VK10.VK_STENCIL_OP_DECREMENT_AND_WRAP
import org.lwjgl.vulkan.VK10.VK_STENCIL_OP_INCREMENT_AND_CLAMP
import org.lwjgl.vulkan.VK10.VK_STENCIL_OP_INCREMENT_AND_WRAP
import org.lwjgl.vulkan.VK10.VK_STENCIL_OP_INVERT
import org.lwjgl.vulkan.VK10.VK_STENCIL_OP_KEEP
import org.lwjgl.vulkan.VK10.VK_STENCIL_OP_REPLACE
import org.lwjgl.vulkan.VK10.VK_STENCIL_OP_ZERO

internal fun ColorWriteMask.bits(): Int {
    var mask = 0
    if (red) mask = mask or VK_COLOR_COMPONENT_R_BIT
    if (green) mask = mask or VK_COLOR_COMPONENT_G_BIT
    if (blue) mask = mask or VK_COLOR_COMPONENT_B_BIT
    if (alpha) mask = mask or VK_COLOR_COMPONENT_A_BIT
    return mask
}

internal fun DrawerMode.nativeValue(): Int = when (this) {
    DrawerMode.LINES -> VK_PRIMITIVE_TOPOLOGY_LINE_LIST
    DrawerMode.LINE_STRIP -> VK_PRIMITIVE_TOPOLOGY_LINE_STRIP
    DrawerMode.TRIANGLES -> VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST
    DrawerMode.TRIANGLE_STRIP -> VK_PRIMITIVE_TOPOLOGY_TRIANGLE_STRIP
    DrawerMode.TRIANGLE_FAN -> VK_PRIMITIVE_TOPOLOGY_TRIANGLE_FAN
}

internal fun CullMode.nativeValue(): Int = when (this) {
    CullMode.NONE -> VK_CULL_MODE_NONE
    CullMode.FRONT -> VK_CULL_MODE_FRONT_BIT
    CullMode.BACK -> VK_CULL_MODE_BACK_BIT
    CullMode.FRONT_AND_BACK -> VK_CULL_MODE_FRONT_AND_BACK
}

internal fun PolygonMode.nativeValue(): Int = when (this) {
    PolygonMode.FILL -> VK_POLYGON_MODE_FILL
    PolygonMode.LINE -> VK_POLYGON_MODE_LINE
    PolygonMode.POINT -> VK_POLYGON_MODE_POINT
}

internal fun CompareFunction.nativeValue(): Int = when (this) {
    CompareFunction.NEVER -> VK_COMPARE_OP_NEVER
    CompareFunction.LESS -> VK_COMPARE_OP_LESS
    CompareFunction.EQUAL -> VK_COMPARE_OP_EQUAL
    CompareFunction.LESS_OR_EQUAL -> VK_COMPARE_OP_LESS_OR_EQUAL
    CompareFunction.GREATER -> VK_COMPARE_OP_GREATER
    CompareFunction.NOT_EQUAL -> VK_COMPARE_OP_NOT_EQUAL
    CompareFunction.GREATER_OR_EQUAL -> VK_COMPARE_OP_GREATER_OR_EQUAL
    CompareFunction.ALWAYS -> VK_COMPARE_OP_ALWAYS
}

internal fun BlendFactor.nativeValue(): Int = when (this) {
    BlendFactor.ZERO -> VK_BLEND_FACTOR_ZERO
    BlendFactor.ONE -> VK_BLEND_FACTOR_ONE
    BlendFactor.SOURCE_COLOR -> VK_BLEND_FACTOR_SRC_COLOR
    BlendFactor.ONE_MINUS_SOURCE_COLOR -> VK_BLEND_FACTOR_ONE_MINUS_SRC_COLOR
    BlendFactor.DESTINATION_COLOR -> VK_BLEND_FACTOR_DST_COLOR
    BlendFactor.ONE_MINUS_DESTINATION_COLOR -> VK_BLEND_FACTOR_ONE_MINUS_DST_COLOR
    BlendFactor.SOURCE_ALPHA -> VK_BLEND_FACTOR_SRC_ALPHA
    BlendFactor.ONE_MINUS_SOURCE_ALPHA -> VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA
    BlendFactor.DESTINATION_ALPHA -> VK_BLEND_FACTOR_DST_ALPHA
    BlendFactor.ONE_MINUS_DESTINATION_ALPHA -> VK_BLEND_FACTOR_ONE_MINUS_DST_ALPHA
}

internal fun BlendEquation.nativeValue(): Int = when (this) {
    BlendEquation.ADD -> VK_BLEND_OP_ADD
    BlendEquation.SUBTRACT -> VK_BLEND_OP_SUBTRACT
    BlendEquation.REVERSE_SUBTRACT -> VK_BLEND_OP_REVERSE_SUBTRACT
    BlendEquation.MIN -> VK_BLEND_OP_MIN
    BlendEquation.MAX -> VK_BLEND_OP_MAX
}

internal fun StencilOperation.nativeValue(): Int = when (this) {
    StencilOperation.KEEP -> VK_STENCIL_OP_KEEP
    StencilOperation.ZERO -> VK_STENCIL_OP_ZERO
    StencilOperation.REPLACE -> VK_STENCIL_OP_REPLACE
    StencilOperation.INCREMENT_CLAMP -> VK_STENCIL_OP_INCREMENT_AND_CLAMP
    StencilOperation.DECREMENT_CLAMP -> VK_STENCIL_OP_DECREMENT_AND_CLAMP
    StencilOperation.INVERT -> VK_STENCIL_OP_INVERT
    StencilOperation.INCREMENT_WRAP -> VK_STENCIL_OP_INCREMENT_AND_WRAP
    StencilOperation.DECREMENT_WRAP -> VK_STENCIL_OP_DECREMENT_AND_WRAP
}
