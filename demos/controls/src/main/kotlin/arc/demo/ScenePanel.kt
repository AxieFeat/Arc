package arc.demo

import arc.Application
import arc.DriverLifetime
import arc.input.KeyCode
import arc.window.KeyAction
import arc.window.KeyboardEvent
import pixzel.Ui
import pixzel.component.Text
import pixzel.component.Visibility
import pixzel.dsl.ContentScope
import pixzel.dsl.content
import pixzel.dsl.slider
import pixzel.graphics.Solid
import pixzel.graphics.rgba
import pixzel.layout.unit.dp
import pixzel.layout.unit.fillAvailable
import pixzel.layout.unit.sp
import pixzel.layout.unit.wrapContent
import pixzel.surface.Insets
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds

/**
 * One retained Pixzel tree per window. Arc owns the frame and presents after the last UI command.
 */
class ScenePanel(private val app: Application, embedded: Boolean) : AutoCloseable {

    val camera = SceneCamera(app.window.events)
    val output = SceneOutput(app, embedded)
    private val lifetime = DriverLifetime()
    private val probe = if (java.lang.Boolean.getBoolean("arc.demo.controls")) PanelProbe(app.window.events) else null
    private val view: Ui
    private val controls = mutableListOf<ContentScope.() -> Unit>()
    private val refresh = mutableListOf<() -> Unit>()
    private var status: Text? = null
    private var previous = 0f
    private var visible = true
    private var heading = "Scene"
    private var category = "RENDERING"
    private var tip = "Space   /   Switch mode"

    val offset get() = if (visible) (236f / app.window.metrics.logicalWidth.coerceAtLeast(1)).coerceAtMost(0.28f) else 0f
    var caption = ""
    var speed = 1f
        private set

    init {
        try {
            view = lifetime.createUi(app, embedded)
            lifetime.defer { output.close() }
            val navigation = app.window.events.subscribe(priority = 10, listener = camera::receive)
            lifetime.defer { navigation.close() }
            val listener = app.window.events.subscribe(priority = 200) { event ->
                val hotkey = event is KeyboardEvent && event.physicalCode == KeyCode.KEY_H.id
                if (hotkey && event.action == KeyAction.PRESS) {
                    visible = !visible
                    view.root.visibility = if (visible) Visibility.VISIBLE else Visibility.HIDDEN
                }

                hotkey
            }
            lifetime.defer { listener.close() }
        } catch (failure: Throwable) {
            lifetime.close()
            throw failure
        }
    }

    fun scene(title: String, section: String, hint: String) {
        heading = title
        category = section
        tip = hint
    }

    fun slider(
        label: String, initial: Float, low: Float, high: Float,
        increment: Float = 0f, read: (() -> Float)? = null,
        changed: (Float) -> Unit
    ) {
        controls.add {
            val valueText = text("$label     ${initial.display()}") {
                typography { size = 13.sp }
                text.color = 0xD6E4F6FF.rgba
                layout { height = 20.dp }
            }

            insert(ui.components.slider().apply {
                layout.width = fillAvailable
                layout.height = 24.dp
                setRange(low, high)
                step = increment
                value = initial
                if (read != null) refresh.add { value = read() }
                onValueChange { value ->
                    valueText.value = "$label     ${value.display()}"
                    changed(value)
                }
            })
        }
    }

    fun button(label: String, action: () -> Unit) {
        controls.add {
            button {
                layout {
                    width = fillAvailable
                    height = 34.dp
                }
                label(label)
                onClick(action)
            }
        }
    }

    fun animation() {
        slider("Time scale", speed, 0f, 2f) { speed = it }
    }

    private fun install() {
        slider("Render scale %", output.percent.toFloat(), 50f, 200f, 25f) { output.percent = it.toInt() }
        button("Switch camera    F") { camera.toggle() }
        view.content {
            column("settings", spacing = 4.dp) {
                placement { offset(22.dp, 22.dp) }
                layout {
                    width = 228.dp
                    height = wrapContent
                    padding = Insets.all(17.dp)
                }
                appearance {
                    corners = 17.dp
                    background = Solid(0x0C1424ED.rgba)
                }
                text("ARC    /    $category") {
                    typography { size = 11.sp }
                    text.color = 0x70E7D1FF.rgba
                    layout { height = 18.dp }
                }
                text(heading) {
                    typography { size = 21.sp }
                    text.color = 0xF5F7FFFF.rgba
                    layout { height = 34.dp }
                }
                status = text(caption) {
                    typography { size = 12.sp }
                    text.color = 0xF7C285FF.rgba
                    layout { height = 24.dp }
                }
                for (control in controls) {
                    control(this)
                }
                refresh.add(navigation(camera, output, tip))
            }.blockSceneInput()
        }
    }

    fun begin(time: Float) {
        app.window.events.drain()
        probe?.step(view, camera, output)
        camera.update(if (probe == null) time - previous else 1f / 60f)
        output.resize()
    }

    fun draw(time: Float) {
        if (status == null) install()
        val scale = minOf(1f, app.window.metrics.logicalHeight / 640f, app.window.metrics.logicalWidth / 800f).coerceAtLeast(0.5f)
        if (view.settings.uiScale != scale) view.settings = view.settings.copy(uiScale = scale)
        refresh.forEach { it() }
        if (status?.value != caption) status?.value = caption

        view.frame((time - previous).coerceIn(0f, 0.1f).toDouble().seconds)
        previous = time
    }

    override fun close() {
        lifetime.close()
    }

    private fun Float.display() = ((this * 100).roundToInt() / 100f).toString().removeSuffix(".0")
}
