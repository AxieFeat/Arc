package arc.samples

import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.MemoryUsage
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.VertexBufferView
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.raytracing.GeometryUsage
import arc.raytracing.RayTracingGeometry
import arc.raytracing.RayTracingInstance
import korlibs.math.geom.Matrix4

internal fun GeometrySample.queryComparison() {
    rayShadows()
    hybrid()
}

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
internal fun GeometrySample.rayMesh(xy: FloatArray): Mesh {
    val format = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
    val vertices = xy.size / 2
    val storage = buffer(vertices * 12, MemoryUsage.STATIC, BufferUsage.VERTEX, BufferUsage.ACCELERATION_STRUCTURE_INPUT)
    packed(vertices * 12) { data ->
        repeat(vertices) { i ->
            data[i * 12] = xy[i * 2]
            data[i * 12 + 4] = xy[i * 2 + 1]
            data[i * 12 + 8] = 0f
        }
        storage.write(data)
    }
    val stream = own(VertexBufferView(BufferRange(storage), format, vertices = vertices))
    return Mesh(listOf(stream), rayTracingInput = true)
}

internal fun GeometrySample.rayQuad() = rayMesh(floatArrayOf(-1f, -1f, 1f, -1f, 1f, 1f, 1f, 1f, -1f, 1f, -1f, -1f))

internal fun GeometrySample.rayStorage(bytes: Int) = buffer(
    bytes, MemoryUsage.DYNAMIC, BufferUsage.STORAGE, BufferUsage.TRANSFER_SOURCE
).also { buffer ->
    packed(bytes) { data ->
        while (data.remaining() > 0) {
            data.writeInt(0)
        }
        data.position(0)
        buffer.write(data)
    }
}

internal fun GeometrySample.rayShadows() {
    if (!device.capabilities.rayQuery) {
        report["fallback"] = "CSM: ray query unavailable"
        return shadows()
    }

    RayQueryFixture(this).verify()
}

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
private class RayQueryFixture(private val sample: GeometrySample) {

    private val rays = sample.rayDevice()
    private val scene = sample.own(rays.createScene())
    private val query = sample.own(rays.createQuery(sample.querySource(SHADOW_QUERY)))
    private val target = sample.own(sample.device.createStorageImage(128, 128))
    private val hits = sample.rayStorage(128 * 128 * 4)
    private val audit = sample.buffer(hits.size.toInt(), MemoryUsage.READBACK, BufferUsage.TRANSFER_DESTINATION)
    private val screen = sample.rayScreen()
    private val tree = sample.rayMesh(floatArrayOf(-1f, -1f, 1f, -1f, 0f, 1f))
    private val chunk = sample.rayQuad()
    private var third: RayTracingInstance? = null
    private var terrain: RayTracingGeometry? = null

    fun verify() {
        val initial = frame("query") {
            val trees = rays.createGeometry(tree)
            check(trees === rays.createGeometry(tree))
            terrain = rays.createGeometry(chunk, GeometryUsage.DYNAMIC)
            scene.add(trees, model(-0.65f), 1, 1)
            scene.add(trees, model(0f), 2, 1)
            third = scene.add(trees, model(0.65f), 3, 1)
            scene.add(checkNotNull(terrain), Matrix4.IDENTITY.translated(0f, -0.75f, 0.5f).scaled(0.85f, 0.13f, 1f), 4, 2)
            scene.build()
        }
        check(rays.stats.geometryBuilds == 2 && rays.stats.sceneBuilds == 1)

        check(initial.at(2, 2) == 0 && initial.at(64, 16) == 4)
        check(initial.at(22, 65) == 1 && initial.at(64, 65) == 2 && initial.at(105, 65) == 3)
        check(frame("mask", 1).at(64, 16) == 0)
        val opaque = frame("opaque", alpha = 0)
        check(opaque.at(64, 77) == 2 && initial.at(64, 77) == 0)

        val moved = frame("moved") { checkNotNull(third).transform = model(0.4f) }
        check(moved.at(105, 65) == 0 && rays.stats.refits == 1)
        val removed = frame("removed") { scene.remove(checkNotNull(third)) }
        check(removed.at(90, 65) == 0 && rays.stats.sceneBuilds == 2)
        val rebuilt = frame("rebuilt") { checkNotNull(terrain).rebuild() }
        check(rebuilt.contentEquals(removed) && rays.stats.geometryBuilds == 3)
        sample.report["query"] = rays.capabilities.toString()
        sample.report["scratchBytes"] = rays.stats.scratchBytes.toString()
        sample.report["accelerationBytes"] = rays.stats.accelerationBytes.toString()
    }

    private fun model(x: Float) = Matrix4.IDENTITY.translated(x, 0.2f, 0.35f).scaled(0.25f, 0.55f, 1f)

    private fun frame(name: String, mask: Int = 255, alpha: Int = 1, change: () -> Unit = {}): ByteArray {
        sample.render(name) {
            change()
            scene.update()
            query.traceRays(scene, target, hits, intArrayOf(mask, alpha))
            screen(target)
            hits.copyTo(audit, hits.size)
        }
        return audit.read().also { sample.report["$name-hit-hash"] = it.contentHashCode().toString() }
    }

    private fun ByteArray.at(x: Int, y: Int) = intAt((y * 128 + x) * 4)
}

private const val SHADOW_QUERY = """
    #version 460
    #extension GL_EXT_ray_query : require
    layout(local_size_x = 8, local_size_y = 8) in;
    layout(binding = 0) uniform accelerationStructureEXT scene;
    layout(binding = 1, rgba8) uniform writeonly image2D destination;
    layout(binding = 2, std430) writeonly buffer Hits { uint ids[]; };
    layout(push_constant) uniform Parameters { uint mask; uint alpha; };

    void main() {
        ivec2 pixel = ivec2(gl_GlobalInvocationID.xy);
        ivec2 extent = imageSize(destination);
        if (any(greaterThanEqual(pixel, extent))) return;
        vec2 p = (vec2(pixel) + 0.5) * 2.0 / vec2(extent) - 1.0;
        rayQueryEXT q;
        rayQueryInitializeEXT(q, scene, gl_RayFlagsNoneEXT, mask, vec3(p, 0.0), 0.001, vec3(0,0,1), 1.0);
        while (rayQueryProceedEXT(q)) {
            if (rayQueryGetIntersectionTypeEXT(q, false) != gl_RayQueryCandidateIntersectionTriangleEXT) continue;
            uint id = rayQueryGetIntersectionInstanceCustomIndexEXT(q, false);
            vec2 uv = rayQueryGetIntersectionBarycentricsEXT(q, false);
            if (id == 4 || alpha == 0 || abs(uv.y - 0.5) > 0.08) rayQueryConfirmIntersectionEXT(q);
        }
        uint id = rayQueryGetIntersectionTypeEXT(q, true) == gl_RayQueryCommittedIntersectionNoneEXT
            ? 0 : rayQueryGetIntersectionInstanceCustomIndexEXT(q, true);
        ids[pixel.y * extent.x + pixel.x] = id;
        vec3 color = id == 0 ? vec3(0.92,0.82,0.63) : vec3(0.08,0.15,0.18);
        imageStore(destination, pixel, vec4(color,1));
    }
"""
