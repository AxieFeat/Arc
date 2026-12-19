package arc.demo

import arc.graphics.Attachment
import arc.renderer.ForwardRenderer
import arc.renderer.Fullscreen
import arc.renderer.Material
import arc.renderer.RenderFrame
import arc.renderer.RenderGraph
import arc.util.Color
import korlibs.math.geom.Matrix4
import kotlin.math.cos
import kotlin.math.sin

private const val NEGATIVE = """
    #version 410
    uniform sampler2D source0;
    in vec2 uv;
    out vec4 result;

    void main() {
        vec3 color = texture(source0, uv).rgb;
        result = vec4(1.0 - color, 1.0);
    }
"""

fun main() {
    runDemo {
        val renderer = own(ForwardRenderer(context, embedded))
        val screen = own(Fullscreen(context, embedded))
        val tile = rectangle()
        val surface = own(Material.unlit())
        val spec = Attachment(512, 512)
        val colors = listOf(Color.RED, Color.BLUE, Color.GOLD, Color.GREEN)
        val graph = own(RenderGraph(context) {
            import("screen")
            transient("objects", spec)
            transient("negative", spec)
            pass("geometry", emptySet(), "objects") {
                context.clearTarget(0.08f, 0.12f, 0.22f, 1f, depth = true)
                renderer.render(frame.camera) {
                    for (i in colors.indices) {
                        val angle = i * 1.57f
                        val model = Matrix4.IDENTITY.translated(cos(angle) * 0.45f, sin(angle) * 0.45f, 0f)
                        draw(tile, surface, model.scaled(0.2f, 0.2f, 1f), colors[i])
                    }
                }
            }
            pass("invert", setOf("objects"), "negative") {
                screen.draw(NEGATIVE, get("objects").colorTexture)
            }
        })

        var previous: Boolean? = null
        onFrame { time ->
            if (previous != alternate) {
                val source = if (alternate) "objects" else "negative"
                graph.compose {
                    pass("present", setOf(source), "screen") { screen.draw(Fullscreen.COPY, get(source).colorTexture) }
                }
                previous = alternate
            }

            val motion = Matrix4.IDENTITY.translated(0.2f * sin(time), 0.2f * cos(time), 0f)
            graph.execute(RenderFrame(motion, metrics.framebufferWidth, metrics.framebufferHeight))
            val count = if (alternate) 2 else 3
            if (verifying) check(graph.dump.lines().size == count)
            title("$count passes   /   ${graph.temporaryBytes} temporary bytes   /   Space toggles inversion")
        }
    }
}
