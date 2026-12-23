package arc.samples

import arc.graphics.vertex.Mesh
import arc.lighting.ShadowBudget
import arc.lighting.ShadowCaster
import arc.lighting.ShadowMaps
import arc.renderer.Fullscreen
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3F

internal fun GeometrySample.shadows() {
    ShadowFixture(this).verify()
}

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
private class ShadowFixture(private val sample: GeometrySample) {

    private val profile = ShadowBudget(128, 4, point = true, spot = true)
    private val small = profile.fit(128 * 1024, sample.device.capabilities.maxTextureUnits)

    init {
        check(small.bytes <= 128 * 1024 && small.maps < profile.maps)
        sample.report["small"] = small.toString()
    }

    private val shadows = sample.own(ShadowMaps(sample.context, profile, sample.embedded))
    private val screen = sample.own(Fullscreen(sample.context, sample.embedded))
    private val cube = Mesh(sample.cubeVertices(IntArray(36) { it / 6 * 4 + FACE_INDICES[it % 6] }))
    private val alpha = ByteArray(16) { if (it == 3 || it == 15) 0 else -1 }
    private val mask = sample.own(sample.device.createRgbaTexture(2, 2, alpha))
    private val leaf = ShadowCaster(cube, Matrix4.IDENTITY.scaled(0.65f, 0.65f, 0.1f), mask)
    private val outside = ShadowCaster(cube, Matrix4.IDENTITY.translated(1.4f, 0f, -0.8f).scaled(0.4f, 0.4f, 0.4f))
    private val lightView = Matrix4.fromRows(
        1f, 0f, 0.7f, 0f,
        0f, 1f, 0f, 0f,
        0f, 0f, 1f, 0f,
        0f, 0f, 0f, 1f
    )

    private val dynamic = projections(0f, 0f)

    fun verify() {
        val initial = frame("initial", 0f, 0f, 0)
        check(shadows.updates == 11)
        check(frame("cached", 0f, 0f, 0).pixels.contentEquals(initial.pixels) && shadows.updates == 0)
        val moved = frame("moved", 0.8f, 0f, 0)
        check(shadows.updates == 6 && !initial.pixels.contentEquals(moved.pixels))
        val shifted = frame("cascade", 0.8f, 0.2f, 0)
        check(shadows.updates == 4)
        val hidden = frame("hidden", 0.8f, 0.2f, 1, false)
        check(!shifted.pixels.contentEquals(hidden.pixels))

        val cutout = uncached("cutout", leaf)
        val opaque = uncached("opaque", leaf.copy(mask = null))
        check(!cutout.pixels.contentEquals(opaque.pixels))
        val translated = uncached("translated", leaf.copy(transform = leaf.transform.translated(0.7f, 0f, 0f)))
        check(!cutout.pixels.contentEquals(translated.pixels))
        sample.report["shadowMaps"] = "initial=11 cached=0 point=6 camera=4"
        checkViewLifetime()
    }

    private fun checkViewLifetime() {
        check(shadows.depth(0) === shadows.depth(0))
        check(runCatching { shadows.depth(profile.maps) }.exceptionOrNull() is IllegalArgumentException)
        shadows.close()
        check(runCatching { shadows.depth(0) }.exceptionOrNull() is IllegalStateException)
        check(runCatching { shadows.project(screen, Matrix4.IDENTITY) }.exceptionOrNull() is IllegalStateException)
    }

    private fun projections(x: Float, camera: Float): List<Matrix4> {
        val center = Vector3F(camera, 0f, 0f)
        val sun = List(4) { ShadowMaps.cascade(lightView, center, 0.25f * (1 shl it), profile.resolution) }
        val point = ShadowMaps.cube(Vector3F(x, 0f, -1.5f), 0.1f, 5f)
        val spot = ShadowMaps.cube(Vector3F(-0.5f, 0f, -1f), 0.1f, 4f)[4]
        return sun + spot + point
    }

    private fun frame(name: String, x: Float, camera: Float, stamp: Long, external: Boolean = true) = sample.render(name) {
        shadows.update(projections(x, camera), listOf(leaf, outside), { if (it < 4) stamp else 0L }) { slot, item ->
            item === leaf || external && slot < 4
        }
        shadows.project(screen, Matrix4.IDENTITY.translated(camera, 0f, 0.5f))
    }

    private fun uncached(name: String, caster: ShadowCaster) = sample.render(name) {
        shadows.update(dynamic, listOf(caster))
        check(shadows.updates == profile.maps)
        shadows.project(screen, Matrix4.IDENTITY.translated(0f, 0f, 0.5f))
    }
}
