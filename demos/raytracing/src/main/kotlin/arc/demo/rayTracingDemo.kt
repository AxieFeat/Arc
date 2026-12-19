package arc.demo

import arc.graphics.BufferDescription
import arc.graphics.BufferUsage
import arc.graphics.FeaturePolicy
import arc.graphics.MemoryUsage
import arc.raytracing.RayTracingInstance
import arc.raytracing.rayTracing
import arc.raytracing.vk.vulkanRayTracing
import arc.renderer.Fullscreen
import korlibs.math.geom.Matrix4
import kotlin.math.sin

private const val SIDE = 384

fun main() {
    runDemo(configure = { rayTracing(query = FeaturePolicy.REQUIRED) }) {
        val rays = own(device.vulkanRayTracing())
        val scene = own(rays.createScene())
        val mesh = rayQuad()
        val query = own(rays.createQuery(QUERY))
        val image = own(device.createStorageImage(SIDE, SIDE))
        val hits = rayStorage(SIDE * SIDE * Int.SIZE_BYTES)
        val screen = own(Fullscreen(context, embedded))
        val mask = IntArray(1)
        val sample = if (verifying) {
            val usage = setOf(BufferUsage.TRANSFER_DESTINATION)
            own(device.createBuffer(BufferDescription(Int.SIZE_BYTES.toLong(), usage, MemoryUsage.READBACK)))
        } else null
        if (sample != null) {
            afterFrame {
                val hit = sample.read().first().toInt()
                check(hit == if (alternate) 1 else 2) { "Unexpected hit $hit for mask ${mask[0]}" }
            }
        }

        var moving: RayTracingInstance? = null

        onFrame { time ->
            val height = if (verifying) 0f else y * 0.6f
            val transform = Matrix4.IDENTITY.translated(sin(time) * 0.44f, height, 0.2f).scaled(0.18f, 0.3f, 1f)
            if (moving == null) {
                val quad = rays.createGeometry(mesh)
                scene.add(quad, Matrix4.IDENTITY.translated(-0.2f, 0.15f, 0.6f).scaled(0.55f, 0.45f, 1f), 1, 1)
                moving = scene.add(quad, transform, 2, 2)
                scene.build()
            } else {
                checkNotNull(moving).transform = transform
            }

            scene.update()
            mask[0] = if (alternate) 1 else 3
            query.traceRays(scene, image, hits, mask)
            if (sample != null) {
                val pixel = SIDE / 2 * SIDE + SIDE * 11 / 20
                hits.copyTo(sample, sample.size, pixel.toLong() * Int.SIZE_BYTES)
            }

            screen.draw(Fullscreen.COPY, image)
            title("Ray query   /   Space toggles the front layer   /   mask ${mask[0]}   /   ${rays.stats.geometryBuilds} BLAS")
        }
    }
}

private const val QUERY = """
    #version 460
    #extension GL_EXT_ray_query : require
    layout(local_size_x = 8, local_size_y = 8) in;
    layout(binding = 0) uniform accelerationStructureEXT scene;
    layout(binding = 1, rgba8) uniform writeonly image2D destination;
    layout(binding = 2, std430) writeonly buffer Hits { uint ids[]; };
    layout(push_constant) uniform Parameters { uint mask; };

    void main() {
        ivec2 pixel = ivec2(gl_GlobalInvocationID.xy);
        ivec2 extent = imageSize(destination);
        vec2 p = (vec2(pixel) + 0.5) * 2.0 / vec2(extent) - 1.0;
        rayQueryEXT ray;
        rayQueryInitializeEXT(ray, scene, gl_RayFlagsOpaqueEXT, mask, vec3(p, 0.0), 0.001, vec3(0,0,1), 1.0);
        while (rayQueryProceedEXT(ray)) {}
        uint id = rayQueryGetIntersectionTypeEXT(ray, true) == gl_RayQueryCommittedIntersectionNoneEXT
            ? 0u : rayQueryGetIntersectionInstanceCustomIndexEXT(ray, true);
        ids[pixel.y * extent.x + pixel.x] = id;
        vec3 color = id == 0u ? vec3(0.04,0.06,0.14) : id == 1u ? vec3(0.05,0.63,0.79) : vec3(1.0,0.59,0.17);
        imageStore(destination, pixel, vec4(color,1));
    }
"""
