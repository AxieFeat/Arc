package arc.demo

import arc.Application
import arc.DriverLifetime
import arc.graphics.DrawerMode
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.window.KeyAction
import arc.window.KeySymbol
import arc.window.KeyboardEvent
import arc.window.PointerMotion
import arc.window.WindowEvent

class Demo internal constructor(val app: Application, private val name: String, val embedded: Boolean) : AutoCloseable {

    private val lifetime = DriverLifetime()
    val context = app.renderContext
    val device = context.device
    val verifying = System.getProperty("arc.demo.capture") != null
    val metrics get() = app.window.metrics
    var x = 0f
        private set
    var y = 0f
        private set
    var alternate = false
        internal set
    var frame = 0
        private set
    internal var finished = false
        private set

    private var render: ((Float) -> Unit)? = null
    private var key: (KeySymbol) -> Unit = {}
    internal var onSubmitted: () -> Unit = {}
        private set
    private var label = ""

    fun onKey(action: (KeySymbol) -> Unit) {
        key = action
    }

    fun onFrame(action: (Float) -> Unit) {
        render = action
    }

    fun afterFrame(action: () -> Unit) {
        onSubmitted = action
    }

    fun title(value: String) {
        if (value == label) return
        label = value
        app.window.name = "Arc / $name / ${app.backend.name}     $value"
    }

    fun <T : AutoCloseable> own(value: T): T {
        lifetime.defer { value.close() }
        return value
    }

    fun defer(action: () -> Unit) {
        lifetime.defer(action)
    }

    internal fun receive(event: WindowEvent): Boolean {
        when (event) {
            is KeyboardEvent -> if (event.action == KeyAction.PRESS) {
                if (event.symbol == KeySymbol.ESCAPE) finished = true
                if (event.symbol == KeySymbol.SPACE) alternate = !alternate
                key(event.symbol)
            }
            is PointerMotion -> {
                x = (2 * event.x / metrics.logicalWidth.coerceAtLeast(1) - 1).toFloat().coerceIn(-1f, 1f)
                y = (1 - 2 * event.y / metrics.logicalHeight.coerceAtLeast(1)).toFloat().coerceIn(-1f, 1f)
            }
        }

        return false
    }

    internal fun draw(seconds: Float) {
        context.clearTarget(0.035f, 0.045f, 0.09f, 1f, depth = true)
        checkNotNull(render) { "A demo must register a frame callback" }.invoke(seconds)
        frame++
    }

    fun rectangle(): Mesh {
        val format = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
        val buffer = context.drawer.begin(DrawerMode.TRIANGLES, format).use { vertices ->
            vertices.addVertex(-1f, -1f, 0f).addVertex(1f, -1f, 0f).addVertex(1f, 1f, 0f)
            vertices.addVertex(-1f, -1f, 0f).addVertex(1f, 1f, 0f).addVertex(-1f, 1f, 0f)
            vertices.buildArray()
        }

        return Mesh(own(buffer))
    }

    override fun close() {
        lifetime.close()
    }
}
