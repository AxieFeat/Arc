package arc.demo

import pixzel.component.Element
import pixzel.dsl.ContentScope
import pixzel.graphics.rgba
import pixzel.input.PointerAction
import pixzel.input.PointerEvent
import pixzel.input.PointerPolicy
import pixzel.input.WheelEvent
import pixzel.layout.unit.dp
import pixzel.layout.unit.sp

internal fun Element.blockSceneInput() {
    pointerPolicy = PointerPolicy.AUTO
    onEvent { routed ->
        val event = routed.event
        if (event is WheelEvent || event is PointerEvent && event.action == PointerAction.DOWN) routed.consume()
    }
}

internal fun ContentScope.navigation(camera: SceneCamera, output: SceneOutput, tip: String): () -> Unit {
    val mode = text("") {
        typography { size = 12.sp }
        text.color = 0x70E7D1FF.rgba
        layout { height = 20.dp }
    }
    val hint = text(tip) {
        typography { size = 12.sp }
        text.color = 0xC2D3E5FF.rgba
        layout { height = 23.dp }
    }
    val footer = text("") {
        typography { size = 11.sp }
        text.color = 0x8FA6C4FF.rgba
        layout { height = 18.dp }
    }

    return {
        val name = if (camera.player) "Player" else if (camera.free) "Free flight" else "Orbit"
        mode.value = "$name   /   ${output.width} x ${output.height}"
        hint.value = when {
            camera.player -> "WASD   Move     E   Mouse look"
            camera.free -> "WASD   Q/E   Shift   Drag"
            else -> tip
        }
        footer.value = when {
            camera.player -> "H   Hide    F2   Screenshot"
            camera.free -> "H   Hide    R   Reset    ·    Pixzel"
            else -> "Drag   Wheel   R   Reset   H   Hide"
        }
    }
}
