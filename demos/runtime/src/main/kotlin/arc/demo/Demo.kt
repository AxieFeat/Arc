package arc.demo

import arc.Application
import arc.DriverLifetime
import arc.window.KeyAction
import arc.window.KeySymbol
import arc.window.KeyboardEvent
import arc.window.WindowEvent

class Demo internal constructor(val app: Application, private val name: String, val embedded: Boolean) : AutoCloseable {

    private val lifetime = DriverLifetime()
    val context = app.renderContext
    val device = context.device
    val verifying = System.getProperty("arc.demo.capture") != null
    val panel = own(ScenePanel(app, embedded))
    val metrics get() = app.window.metrics
    val camera get() = panel.camera
    val output get() = panel.output
    var alternate = false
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
        }

        return false
    }

    var ownTarget = false
    private var sceneTime = 0f
    private var previous = 0f

    internal fun draw(seconds: Float) {
        panel.begin(seconds)
        sceneTime += (seconds - previous) * panel.speed
        previous = seconds
        val draw = checkNotNull(render) { "A demo must register a frame callback" }
        if (ownTarget) draw(sceneTime) else output.render { draw(sceneTime) }
        panel.draw(seconds)
        frame++
    }

    override fun close() {
        lifetime.close()
    }
}
