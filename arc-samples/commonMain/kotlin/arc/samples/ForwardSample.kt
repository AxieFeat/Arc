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

@Suppress("MagicNumber")
internal fun GeometrySample.forwardLights() {
    val pass = own(ForwardMaterial(context, embedded, lightBudget = 4 * ForwardLights.STRIDE))
    check(pass.lights.capacity == 4)
    val cube = Mesh(cubeVertices(IntArray(36) { it / 6 * 4 + FACE_INDICES[it % 6] }))
    val normalMap = own(device.createRgbaTexture(1, 1, byteArrayOf(-96, -128, -1, -1)))
    val grass = Material.pbr {
        color = Color.of(79, 205, 42)
        roughness = 0.95f
        normal = normalMap
    }
    val gold = Material.pbr {
        color = Color.of(255, 215, 0)
        roughness = 0.35f
        metallic = 1f
    }
    val eye = Vector3F(0f, 0f, -2f)
    val direction = Vector3F(0f, 0f, 1f)
    val scene = lighting {}
    val torch = Point(Vector3F(0f, 0f, -1.5f), 4f, Color.GREEN, 3f)
    fun frame(name: String) = render(name) {
        context.clearTarget(0.2f, 0.3f, 0.4f, 1f, depth = true)
        pass.render(scene, Matrix4.IDENTITY, eye) {
            draw(cube, grass, Matrix4.IDENTITY.translated(-0.5f, 0f, 0f))
            draw(cube, gold, Matrix4.IDENTITY.translated(0.5f, 0f, 0f))
        }
    }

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
    report["torch"] = "${pass.lights.offset}+${pass.lights.uploadedBytes}"
    report["capacity"] = pass.lights.capacity.toString()
    repeat(pass.lights.capacity) { scene.add(torch.copy(intensity = 0f)) }
    frame("overflow")
    check(pass.lights.dropped == 3)
}
