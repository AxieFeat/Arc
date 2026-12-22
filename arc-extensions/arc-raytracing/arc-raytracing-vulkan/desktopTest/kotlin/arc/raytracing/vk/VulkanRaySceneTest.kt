package arc.raytracing.vk

import arc.Application
import arc.ArcObjectProvider
import arc.ArcRuntime
import arc.DriverLifetime
import arc.graphics.BufferDescription
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.FeaturePolicy
import arc.graphics.GraphicsBuffer
import arc.graphics.GraphicsDevice
import arc.graphics.MemoryUsage
import arc.graphics.RenderContext
import arc.graphics.StorageImage
import arc.graphics.vertex.IndexBuffer
import arc.graphics.vertex.IndexType
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.VertexBufferView
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.raytracing.GeometryUsage
import arc.raytracing.RayTracingPipeline
import arc.raytracing.RayTracingPipelineDescription
import arc.raytracing.RayTracingScene
import arc.raytracing.rayTracing
import arc.vk.Vulkan
import arc.window.defaultWindowDriver
import com.ditchoom.buffer.BufferFactory
import com.ditchoom.buffer.ByteOrder
import com.ditchoom.buffer.Default
import com.ditchoom.buffer.PlatformBuffer
import korlibs.math.geom.Matrix4
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfSystemProperty

/** Opt-in test requiring a real Vulkan ray-query implementation and a native surface. */
@EnabledIfSystemProperty(named = "arc.vulkan.rays.test", matches = "true")
@Suppress("MagicNumber") // Triangle positions, counts and readback bytes are explicit test vectors.
class VulkanRaySceneTest {

    @Test
    fun rebuildsAndTracesIndexedScene() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
        ArcRuntime.configure {
            window(defaultWindowDriver(System.getProperty("arc.vulkan.window", "glfw")))
            graphics(Vulkan)
            val policy = if (java.lang.Boolean.getBoolean("arc.vulkan.pipeline.test")) FeaturePolicy.REQUIRED else FeaturePolicy.AUTO
            rayTracing(query = FeaturePolicy.REQUIRED, pipeline = policy)
        }
        val application = Application.find()
        application.init()
        try {
            application.window.isHidden = true
            verify(application.renderContext)
        } finally {
            application.close()
        }
    }

    private fun verify(context: RenderContext) {
        val device = context.device
        DriverLifetime().use { lifetime ->
            val rays = lifetime.acquire { device.vulkanRayTracing() }
            val scene = lifetime.acquire { rays.createScene() }
            val pipeline = if (rays.capabilities.pipeline) {
                lifetime.acquire { rays.createPipeline(RayTracingPipelineDescription(RAYGEN, MISS, CLOSEST)) }
            } else null
            val query = lifetime.acquire { rays.createQuery(QUERY) }
            val output = lifetime.capture(device, pipeline != null)
            val mesh = lifetime.acquireMesh(context)
            val vertices = mesh.vertices.single() as VertexBufferView
            context.beginFrame()
            try {
                val geometry = rays.createGeometry(mesh, GeometryUsage.DYNAMIC)
                val instance = scene.add(geometry, Matrix4.IDENTITY, 7)
                scene.build()
                output.trace(query, scene, 0)

                instance.transform = Matrix4.translation(4f, 0f, 0f)
                scene.update()
                output.trace(query, scene, 4)
                instance.transform = Matrix4.IDENTITY
                scene.update()

                data(6 * 12) { values ->
                    writeTriangle(values)
                    writeTriangle(values)
                    values.position(0)
                    vertices.write(values, 6)
                }
                geometry.rebuild(topologyChanged = false)
                assertEquals(2, rays.stats.geometryBuilds)
                scene.update()
                output.trace(query, scene, 8)

                scene.remove(instance)
                scene.update()
                output.trace(query, scene, 12)

                if (pipeline != null) {
                    val table = checkNotNull(pipeline.table)
                    assertEquals(0, table.stride % table.alignment)
                    val traced = scene.add(geometry, Matrix4.IDENTITY, 9)
                    scene.update()
                    output.trace(pipeline, scene, 16)
                    traced.mask = 0
                    scene.update()
                    output.trace(pipeline, scene, 20)
                }
            } finally {
                context.endFrame()
            }
            val expected = byteArrayOf(7, 0, 0, 0, 0, 0, 0, 0, 7, 0, 0, 0, 0, 0, 0, 0)
            assertArrayEquals(if (pipeline == null) expected else expected + byteArrayOf(9, 0, 0, 0, 0, 0, 0, 0), output.read.read())
            verifyRecycledFrames(context, query, scene, output)
        }
    }

    private fun verifyRecycledFrames(context: RenderContext, query: RayTracingPipeline, scene: RayTracingScene, output: Capture) {
        repeat(3) {
            context.beginFrame()
            try {
                output.trace(query, scene, 0)
                output.trace(query, scene, 4)
            } finally {
                context.endFrame()
            }
            assertArrayEquals(ByteArray(8), output.read.read(0, 8))
        }
    }

    private class Capture(val image: StorageImage, val result: GraphicsBuffer, val read: GraphicsBuffer) {

        fun trace(pipeline: RayTracingPipeline, scene: RayTracingScene, offset: Long) {
            pipeline.traceRays(scene, image, result, intArrayOf())
            result.copyTo(read, 4, destinationOffset = offset)
        }
    }

    private fun DriverLifetime.capture(device: GraphicsDevice, pipeline: Boolean): Capture {
        val image = acquire { device.createStorageImage(1, 1) }
        val result = acquire {
            device.createBuffer(BufferDescription(4, setOf(BufferUsage.STORAGE, BufferUsage.TRANSFER_SOURCE)))
        }
        val read = acquire {
            val bytes = if (pipeline) 24L else 16L
            device.createBuffer(BufferDescription(bytes, setOf(BufferUsage.TRANSFER_DESTINATION), MemoryUsage.READBACK))
        }
        data(4) {
            it.writeInt(0)
            it.position(0)
            result.write(it)
        }
        return Capture(image, result, read)
    }

    private fun DriverLifetime.acquireMesh(context: RenderContext): Mesh {
        val device = context.device
        val vertex = acquire {
            device.createBuffer(BufferDescription(6 * 12L, setOf(BufferUsage.VERTEX, BufferUsage.ACCELERATION_STRUCTURE_INPUT)))
        }
        val index = acquire {
            device.createBuffer(BufferDescription(12, setOf(BufferUsage.INDEX, BufferUsage.ACCELERATION_STRUCTURE_INPUT)))
        }
        val format = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
        val view = acquire { VertexBufferView(BufferRange(vertex), format) }
        data(3 * 12) {
            writeTriangle(it)
            it.position(0)
            view.write(it, 3)
        }
        data(12) {
            it.writeInt(0)
            it.writeInt(1)
            it.writeInt(2)
            it.position(0)
            index.write(it)
        }
        return Mesh(listOf(view), IndexBuffer(BufferRange(index), IndexType.UINT32, 3), rayTracingInput = true)
    }

    private fun writeTriangle(data: PlatformBuffer) {
        for (coordinate in floatArrayOf(-1f, -1f, 0.5f, 1f, -1f, 0.5f, 0f, 1f, 0.5f)) {
            data.writeFloat(coordinate)
        }
    }

    private fun data(bytes: Int, block: (PlatformBuffer) -> Unit) {
        val buffer = BufferFactory.Default.allocate(bytes, ByteOrder.LITTLE_ENDIAN)
        try {
            block(buffer)
        } finally {
            buffer.freeNativeMemory()
        }
    }

    companion object {

        private const val QUERY = """
            #version 460
            #extension GL_EXT_ray_query : require
            layout(local_size_x = 8, local_size_y = 8) in;
            layout(binding = 0) uniform accelerationStructureEXT scene;
            layout(binding = 1, rgba8) uniform writeonly image2D destination;
            layout(binding = 2, std430) writeonly buffer Hit { uint id; };
            void main() {
                if (any(notEqual(gl_GlobalInvocationID, uvec3(0)))) return;
                rayQueryEXT query;
                rayQueryInitializeEXT(query, scene, gl_RayFlagsOpaqueEXT, 255, vec3(0), 0.001, vec3(0,0,1), 2.0);
                while (rayQueryProceedEXT(query)) { }
                uint hit = rayQueryGetIntersectionTypeEXT(query, true) == gl_RayQueryCommittedIntersectionNoneEXT
                    ? 0u : rayQueryGetIntersectionInstanceCustomIndexEXT(query, true);
                id = hit;
                imageStore(destination, ivec2(0), vec4(float(hit)/255.0, 0, 0, 1));
            }
        """

        private const val RAYGEN = """
            #version 460
            #extension GL_EXT_ray_tracing : require
            layout(binding = 0) uniform accelerationStructureEXT scene;
            layout(binding = 1, rgba8) uniform writeonly image2D destination;
            layout(binding = 2, std430) writeonly buffer Hit { uint id; };
            layout(location = 0) rayPayloadEXT uint hit;
            void main() {
                hit = 0u;
                traceRayEXT(scene, gl_RayFlagsOpaqueEXT, 255, 0, 0, 0,
                    vec3(0), 0.001, vec3(0,0,1), 2.0, 0);
                id = hit;
                imageStore(destination, ivec2(0), vec4(float(hit)/255.0, 0, 0, 1));
            }
        """

        private const val MISS = """
            #version 460
            #extension GL_EXT_ray_tracing : require
            layout(location = 0) rayPayloadInEXT uint hit;
            void main() { hit = 0u; }
        """

        private const val CLOSEST = """
            #version 460
            #extension GL_EXT_ray_tracing : require
            layout(location = 0) rayPayloadInEXT uint hit;
            hitAttributeEXT vec2 attributes;
            void main() { hit = gl_InstanceCustomIndexEXT; }
        """
    }
}
