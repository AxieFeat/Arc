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

@Suppress("MagicNumber")
internal fun GeometrySample.packagedMaterial() {
    val source = shaderPackage("material")
    val pipeline = own(ShaderPipeline(embedded))
    val cached = pipeline.reload(source)
    check(cached === pipeline.reload(source))
    check(source.layout.bindings.keys.containsAll(listOf("detail", "diffuse", "MaterialData")))
    check(source.layout.locations == mapOf("position" to 0, "uv" to 1, "normal" to 2))
    check(source.layout.offsets["Palette.tint"] == 0)
    val legacy = own(source.create(embedded, binary = false))
    val cube = cubeVertices(IntArray(36) { it / 6 * 4 + FACE_INDICES[it % 6] })
    val texture = own(device.createRgbaTexture(2, 3, ControlFrame(0).texture()))
    val detail = own(device.createRgbaTexture(2, 3, ControlFrame(1).texture()))
    val palette = own(UniformBuffer.of(16))
    palette.update { repeat(4) { writeFloat(1f) } }

    fun frame(name: String, shader: ShaderInstance) = render(name) {
        context.enableDepthTest()
        shader.bind()
        shader.setUniform("orientation", Matrix3.IDENTITY)
        shader.setUniform("diffuse", 0)
        shader.setUniform("detail", 1)
        shader.uploadUniformBuffer("MaterialData", palette)
        context.bindTexture(texture, 0)
        context.bindTexture(detail, 1)
        context.drawer.draw(cube)
        shader.unbind()
    }

    val image = frame("packaged", cached)
    check(image.argb(image.width / 2, image.height / 2) != 0xff000000.toInt())
    check(image.pixels.contentEquals(frame("legacy", legacy).pixels))
    val failure = runCatching { pipeline.reload(shaderPackage("incompatible")) }.exceptionOrNull()
    check(failure?.message?.contains("incompatible.fsh:3:") == true) { failure.toString() }
    check(image.pixels.contentEquals(frame("rollback", pipeline.current).pixels))
    report["reload"] = failure.message.orEmpty()
    report["layout"] = source.layout.toString()
    for (demo in listOf("sky", "blit_position_color", "blit_screen", "position_color", "position_tex_color", "position_tex")) {
        shaderPackage(demo).create(embedded).cleanup()
    }
}
