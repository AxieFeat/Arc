package arc.samples

import arc.shader.ShaderInstance
import arc.shader.ShaderPackage
import arc.shader.ShaderPipeline
import arc.shader.UniformBuffer
import korlibs.math.geom.Matrix3

private fun shaderPackage(name: String): ShaderPackage {
    val stream = ShaderPackage::class.java.getResourceAsStream("/arc/shaders/$name.arc.shaders")
    return ShaderPackage.read(checkNotNull(stream) { "Missing shader package $name" })
}

internal fun GeometrySample.packagedMaterial() {
    PackagedMaterialFixture(this).verify()
}

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
private class PackagedMaterialFixture(private val sample: GeometrySample) {

    private val source = shaderPackage("material")
    private val pipeline = sample.own(ShaderPipeline(sample.embedded))
    private val cached = pipeline.reload(source)

    init {
        check(cached === pipeline.reload(source))
        check(source.layout.bindings.keys.containsAll(listOf("detail", "diffuse", "MaterialData")))
        check(source.layout.locations == mapOf("position" to 0, "uv" to 1, "normal" to 2))
        check(source.layout.offsets["Palette.tint"] == 0)
    }

    private val legacy = sample.own(source.create(sample.embedded, binary = false))
    private val cube = sample.cubeVertices(IntArray(36) { it / 6 * 4 + FACE_INDICES[it % 6] })
    private val texture = sample.own(sample.device.createRgbaTexture(2, 3, ControlFrame(0).texture()))
    private val detail = sample.own(sample.device.createRgbaTexture(2, 3, ControlFrame(1).texture()))
    private val palette = sample.own(UniformBuffer.of(16))

    init {
        palette.update { repeat(4) { writeFloat(1f) } }
    }

    fun verify() {
        val image = frame("packaged", cached)
        check(image.argb(image.width / 2, image.height / 2) != 0xff000000.toInt())
        check(image.pixels.contentEquals(frame("legacy", legacy).pixels))
        val failure = runCatching { pipeline.reload(shaderPackage("incompatible")) }.exceptionOrNull()
        check(failure?.message?.contains("incompatible.fsh:3:") == true) { failure.toString() }
        check(image.pixels.contentEquals(frame("rollback", pipeline.current).pixels))
        sample.report["reload"] = failure.message.orEmpty()
        sample.report["layout"] = source.layout.toString()
        for (demo in listOf("sky", "blit_position_color", "blit_screen", "position_color", "position_tex_color", "position_tex")) {
            shaderPackage(demo).create(sample.embedded).cleanup()
        }
    }

    private fun frame(name: String, shader: ShaderInstance) = sample.render(name) {
        sample.context.enableDepthTest()
        shader.bind()
        shader.setUniform("orientation", Matrix3.IDENTITY)
        shader.setUniform("diffuse", 0)
        shader.setUniform("detail", 1)
        shader.uploadUniformBuffer("MaterialData", palette)
        sample.context.bindTexture(texture, 0)
        sample.context.bindTexture(detail, 1)
        sample.context.drawer.draw(cube)
        shader.unbind()
    }
}
