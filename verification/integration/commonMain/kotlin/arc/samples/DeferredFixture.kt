package arc.samples

import arc.graphics.Attachment
import arc.graphics.DepthState
import arc.graphics.vertex.Mesh
import arc.lighting.DeferredLighting
import arc.lighting.Directional
import arc.lighting.ForwardMaterial
import arc.lighting.GBufferView
import arc.lighting.LightingRequest
import arc.lighting.LightingTechnique
import arc.lighting.PbrMaterial
import arc.lighting.Point
import arc.lighting.lighting
import arc.lighting.select
import arc.renderer.Fullscreen
import arc.renderer.RenderFrame
import arc.renderer.RenderGraph
import arc.util.Color
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3F

private const val G_BUFFER = "surface"

private const val FINAL_COLOR = "shaded"

internal fun GeometrySample.deferred(measure: (String, () -> Unit) -> Unit = { _, _ -> }) {
    DeferredFixture(this, measure).verify()
}

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
private class DeferredFixture(private val sample: GeometrySample, private val measure: (String, () -> Unit) -> Unit) {

    private val request = LightingRequest(LightingTechnique.DEFERRED)
    private val profile = request.select(sample.device.capabilities, sample.width, sample.height, 2)

    init {
        sample.report["plan"] = profile.toString()
    }

    private val frame = RenderFrame(Matrix4.IDENTITY.translated(0.06f, 0.04f, 0f), sample.width, sample.height)
    private val scene = lighting {
        add(Directional(Vector3F(0.3f, 0f, 1f), intensity = 1.4f))
        add(Point(Vector3F(-0.2f, 0f, -0.75f), 1.2f, Color.GREEN, 2f))
    }
    private val eye = Vector3F(0f, 0f, -2f)
    private val surface = PbrMaterial(Vector3F(0.6f, 0.35f, 0.12f), 0.55f, 0.25f)
    private val glass = PbrMaterial(Vector3F(0.1f, 0.55f, 1f))
    private val cube = Mesh(sample.cubeVertices(IntArray(36) { it / 6 * 4 + FACE_INDICES[it % 6] }))
    private val model = Matrix4.IDENTITY.scaled(1.4f, 1.5f, 0.4f)
    private val window = Matrix4.IDENTITY.translated(0.35f, 0f, -0.6f).scaled(1.1f, 0.8f, 0.1f)
    private val behind = Matrix4.IDENTITY.translated(-0.35f, 0f, 0.6f).scaled(1.1f, 0.8f, 0.1f)
    private val forward = sample.own(ForwardMaterial(sample.context, sample.embedded))
    private val screen = sample.own(Fullscreen(sample.context, sample.embedded))
    private val deferred = if (profile.technique == LightingTechnique.DEFERRED) {
        sample.own(DeferredLighting(sample.context, sample.embedded))
    } else null
    private var view = GBufferView.LIGHTING
    private var transparent = true

    fun verify() {
        val baseline = graph(null)
        val reference = sample.render("forward") { baseline.execute(frame) }
        check(reference.argb(sample.width / 2, sample.height / 2) == -1)
        if (deferred == null) return

        val stages = graph(deferred)
        val result = sample.render("deferred") { stages.execute(frame) }
        val difference = reference.channelError(result)
        check(difference <= 2) { "G-buffer reconstruction error $difference" }
        check(stages.temporaryBytes == baseline.temporaryBytes + profile.bytes)
        measure("forward") { baseline.execute(frame) }
        measure("deferred") { stages.execute(frame) }
        transparent = false
        val opaque = sample.render("opaque") { stages.execute(frame) }
        check(opaque.argb(sample.width / 3, sample.height / 2) == result.argb(sample.width / 3, sample.height / 2))
        check(!opaque.pixels.contentEquals(result.pixels))
        for (channel in GBufferView.entries.drop(1)) {
            view = channel
            check(!sample.render(channel.name) { stages.execute(frame) }.pixels.contentEquals(opaque.pixels))
        }
        sample.report["channelError"] = difference.toString()
        sample.report["bufferBytes"] = profile.bytes.toString()
        sample.report["fullCoverageReadWriteBytes"] = (profile.bytes * 2).toString()
    }

    private fun graph(renderer: DeferredLighting?) = sample.own(RenderGraph(sample.context) {
        import("screen")
        transient(FINAL_COLOR, Attachment(sample.width, sample.height))
        if (renderer != null) {
            transient(G_BUFFER, DeferredLighting.attachments(sample.width, sample.height))
            pass("geometry", emptySet(), G_BUFFER) {
                renderer.geometry(frame.camera) { draw(cube, surface, model) }
            }
        }

        val inputs = if (renderer == null) emptySet() else setOf(G_BUFFER)
        pass("lighting", inputs, FINAL_COLOR) {
            sample.context.setDepth(DepthState(true, true))
            sample.context.clearTarget(0f, 0f, 0f, 1f, depth = true)
            if (renderer != null) renderer.resolve(get(G_BUFFER), scene, frame.camera, eye, view)
            if (view == GBufferView.LIGHTING) {
                forward.render(scene, frame.camera, eye) {
                    if (renderer == null) draw(cube, surface, model)
                    if (transparent) {
                        draw(cube, glass, behind, 0.35f)
                        draw(cube, glass, window, 0.35f)
                    }
                }
            }
        }
        pass("overlay", setOf(FINAL_COLOR), "screen") { screen.draw(RETICLE, get(FINAL_COLOR).colorTexture) }
    })
}
