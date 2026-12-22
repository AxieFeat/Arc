package arc.samples

import arc.graphics.vertex.Mesh
import arc.graphics.vertex.VertexBinding
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.graphics.vertex.VertexLayout
import arc.graphics.vertex.VertexType
import arc.graphics.vertex.VertexUsage
import arc.renderer.ForwardRenderer
import arc.renderer.Material
import arc.util.Color
import korlibs.math.geom.Matrix4

/** Scalar reference for two legal interpretations of a physical cube stream: sparse locations and a padded position-only layout. */
@Suppress("MagicNumber") // Sample face indices and vertex record lengths match cubeVertices.
internal fun GeometrySample.verifyBatchLayouts() {
    val stream = cubeVertices(IntArray(FACE_INDICES.size) { 16 + FACE_INDICES[it] })
    val renderer = own(ForwardRenderer(context, embedded))
    val surface = own(Material.unlit())
    val left = Matrix4.IDENTITY.translated(-0.5f, 0f, 0f)
    val right = Matrix4.IDENTITY.translated(0.5f, 0f, 0f)

    fun verify(name: String, binding: VertexBinding) {
        val mesh = Mesh(listOf(stream), layout = VertexLayout(listOf(binding)))
        fun frame(useInstances: Boolean) = render("batch-layout-$name-$useInstances") {
            renderer.instancing = useInstances
            renderer.render {
                draw(mesh, surface, left, Color.RED)
                draw(mesh, surface, right, Color.GREEN)
            }
        }
        val reference = frame(false)
        check(reference.argb(reference.width / 4, reference.height / 2) != 0xff000000.toInt())
        if (instancing) check(reference.pixels.contentEquals(frame(true).pixels))
    }

    val collision = VertexBinding(stream.format, locations = mapOf(1 to stream.format.elements.size))
    verify("collision", collision)

    val padded = VertexFormat.builder()
        .add(VertexFormatElement.POSITION)
        .add(VertexFormatElement.of("Reserved", 0, VertexType.FLOAT, VertexUsage.PADDING, 3))
        .build()
    check(padded.nextOffset == stream.format.nextOffset)
    verify("padded", VertexBinding(padded))
}
