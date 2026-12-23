package arc.samples

import arc.graphics.vertex.Mesh
import arc.lighting.Directional
import arc.lighting.ForwardLights
import arc.lighting.ForwardMaterial
import arc.lighting.pbr
import arc.renderer.Material
import arc.lighting.Point
import arc.lighting.Spot
import arc.lighting.lighting
import arc.util.Color
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3F

internal fun GeometrySample.forwardLights() {
    ForwardLightsFixture(this).verify()
}

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
private class ForwardLightsFixture(private val sample: GeometrySample) {

    private val pass = sample.own(ForwardMaterial(sample.context, sample.embedded, lightBudget = 4 * ForwardLights.STRIDE))

    init {
        check(pass.lights.capacity == 4)
    }

    private val cube = Mesh(sample.cubeVertices(IntArray(36) { it / 6 * 4 + FACE_INDICES[it % 6] }))
    private val normalMap = sample.own(sample.device.createRgbaTexture(1, 1, byteArrayOf(-96, -128, -1, -1)))
    private val grass = Material.pbr {
        color = Color.of(79, 205, 42)
        roughness = 0.95f
        normal = normalMap
    }
    private val gold = Material.pbr {
        color = Color.of(255, 215, 0)
        roughness = 0.35f
        metallic = 1f
    }
    private val eye = Vector3F(0f, 0f, -2f)
    private val direction = Vector3F(0f, 0f, 1f)
    private val scene = lighting {}
    private val torch = Point(Vector3F(0f, 0f, -1.5f), 4f, Color.GREEN, 3f)

    fun verify() {
        val dark = frame("dark")
        scene.add(Directional(direction, Color.RED, 4f))
        val sun = frame("sun")
        scene.add(Spot(eye, direction, 5f, 0.85f, Color.BLUE, 4f))
        val index = scene.add(torch)
        val all = frame("all")
        scene[index] = torch.copy(position = Vector3F(-0.8f, 0f, -1f))
        val moved = frame("torch")
        check(dark.argb(0, 0) == all.argb(0, 0))
        check(!dark.pixels.contentEquals(sun.pixels) && !sun.pixels.contentEquals(all.pixels))
        check(!all.pixels.contentEquals(moved.pixels))
        check(pass.lights.uploadedBytes == ForwardLights.STRIDE && pass.lights.offset == index * ForwardLights.STRIDE)
        sample.report["torch"] = "${pass.lights.offset}+${pass.lights.uploadedBytes}"
        sample.report["capacity"] = pass.lights.capacity.toString()
        repeat(pass.lights.capacity) { scene.add(torch.copy(intensity = 0f)) }
        frame("overflow")
        check(pass.lights.dropped == 3)
    }

    private fun frame(name: String) = sample.render(name) {
        sample.context.clearTarget(0.2f, 0.3f, 0.4f, 1f, depth = true)
        pass.render(scene, Matrix4.IDENTITY, eye) {
            draw(cube, grass, Matrix4.IDENTITY.translated(-0.5f, 0f, 0f))
            draw(cube, gold, Matrix4.IDENTITY.translated(0.5f, 0f, 0f))
        }
    }
}
