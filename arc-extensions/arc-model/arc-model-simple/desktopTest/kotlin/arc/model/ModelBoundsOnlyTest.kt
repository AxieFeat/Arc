package arc.model

import arc.ArcObjectProvider
import arc.graphics.Drawer
import arc.graphics.ModelHandler
import arc.graphics.vertex.VertexFormat
import arc.model.animation.AnimationChannel
import arc.model.animation.AnimationLoopMode
import arc.model.cube.SimpleCube
import arc.model.texture.ModelTexture
import arc.shader.ShaderInstance
import arc.util.provider.register
import korlibs.math.geom.Vector3F
import java.lang.reflect.Proxy
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ModelBoundsOnlyTest {

    @BeforeTest
    fun bootstrap() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
        SimpleModelExtension.bootstrap(ArcObjectProvider)
    }

    @Test
    fun keepsPosedBoundsWithoutGpu() {
        val invalidTexture = ModelTexture.builder().setImage("not a base64 atlas").build()
        val built = model(invalidTexture) {
            group("arm") {
                cube { setTo(1f, 1f, 1f); faces(Face.EAST) {} }
                cube { setFrom(1f, 0f, 0f); setTo(2f, 1f, 1f); faces(Face.WEST) {} }
            }
            animation("up", 1f, AnimationLoopMode.HOLD_ON_LAST_FRAME) {
                track("arm") { key(AnimationChannel.POSITION, 1f, Vector3F(0f, 2f, 0f)) }
            }
        }
        built.cullFaces()
        assertTrue(built.cubes.all { it.faces.isEmpty() })
        val shader = unused<ShaderInstance>()
        ArcObjectProvider.register<VertexFormat.Builder>({ error("Unexpected format allocation") }, true)
        try {
            ModelHandler.of(unused<Drawer>(), built).use { handler ->
                val rootX = 3f
                handler.position(rootX, 0f, 0f)
                handler.playAnimation("up")
                handler.tick(0.5f)
                assertEquals(Vector3F(rootX, 1f, 0f), handler.aabb.min)
                assertEquals(Vector3F(rootX + 2f, 2f, 1f), handler.aabb.max)
                assertTrue(handler.meshes.isEmpty())
                handler.render(shader)
            }
        } finally {
            ArcObjectProvider.bootstrap()
        }
    }

    @Test
    fun handlesEmptyModelBounds() {
        ModelHandler.of(unused<Drawer>(), model(ModelTexture.builder().setImage("unused").build()) {}).use { handler ->
            assertTrue(handler.meshes.isEmpty())
            handler.position(1f, 2f, 3f)
            assertEquals(Vector3F(1f, 2f, 3f), handler.aabb.min)
            assertEquals(handler.aabb.min, handler.aabb.max)
        }
    }

    @Test
    fun keepsRotatedCubeBounds() {
        val precision = 0.00001f
        val cube = SimpleCube(to = Vector3F(2f, 1f, 1f), rotation = Vector3F(0f, 0f, 90f))
        assertEquals(-1f, cube.aabb.min.x, precision)
        assertEquals(2f, cube.aabb.max.y, precision)
        cube.translate(3f, 0f, 0f)
        assertEquals(Vector3F(3f, 0f, 0f), cube.pivot)
        assertEquals(2f, cube.aabb.min.x, precision)
        assertEquals(3f, cube.aabb.max.x, precision)
        assertEquals(2f, cube.aabb.max.y, precision)
        val rotated = model(ModelTexture.builder().setImage("unused").build()) { addCube(cube) }
        ModelHandler.of(unused<Drawer>(), rotated).use { handler ->
            assertEquals(cube.aabb.min.x, handler.aabb.min.x, precision)
            assertEquals(cube.aabb.max.y, handler.aabb.max.y, precision)
        }
    }

    private inline fun <reified T> unused(): T {
        val type = T::class.java
        return type.cast(Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, _ -> error("Unexpected call: ${method.name}") })
    }
}
