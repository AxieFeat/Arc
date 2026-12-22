@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgl

import arc.graphics.CanvasProgram

internal fun canvasTestProgram(image: JsAny) = CanvasProgram(
    floatArrayOf(-1f, -1f, 0f, 1f, 3f, -1f, 0f, 1f, -1f, 3f, 0f, 1f),
    intArrayOf(-1),
    image,
    "#version 300 es\nlayout(location=0) in vec4 point; void main(){gl_Position=point;}",
    "#version 300 es\nprecision highp float; uniform sampler2D image; uniform vec4 scene;" +
            "out vec4 color; void main(){color=texture(image,vec2(0.5))*scene;}",
)
