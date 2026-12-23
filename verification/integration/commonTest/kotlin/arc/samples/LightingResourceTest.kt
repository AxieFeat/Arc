package arc.samples

import arc.Arc
import arc.asset.StringAsset
import arc.graphics.Drawer
import arc.graphics.DrawerMode
import arc.graphics.EmptyShaderInstance
import arc.graphics.GraphicsDevice
import arc.graphics.RenderContext
import arc.graphics.TextureSampling
import arc.graphics.vertex.VertexArrayBuffer
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexFormat
import arc.lighting.ForwardLights
import arc.lighting.ForwardMaterial
import arc.lighting.ShadowBudget
import arc.lighting.ShadowMaps
import arc.renderer.Fullscreen
import arc.shader.ShaderInstance
import arc.shader.ShaderSettings
import arc.shader.UniformBuffer
import arc.texture.Texture
import arc.util.provider.ObjectProvider
import com.ditchoom.buffer.PlatformBuffer
import korlibs.math.geom.Matrix4
import kotlin.reflect.KClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class LightingResourceTest : GeometryFixture() {

    @Test
    fun samplerFailureFreesTriangle() {
        val driver = Driver(context)
        driver.run { render ->
            val failure = assertFailsWith<IllegalStateException> { Fullscreen(render) }
            assertEquals("allocate sampler", failure.message)
        }
        assertEquals(listOf("triangle"), driver.released)
    }

    @Test
    fun rollsBackFallbackTextures() {
        val driver = Driver(context, failAllocation = 2)
        driver.run { render ->
            val failure = assertFailsWith<IllegalStateException> { ForwardMaterial(render) }
            assertEquals("allocate texture 2", failure.message)
        }
        assertEquals(listOf("texture 1", "lights", "shader"), driver.released)
    }

    @Test
    fun closesLayersAfterFailure() {
        val driver = Driver(context, failRelease = "texture 2")
        driver.run { render ->
            val material = ForwardMaterial(render)
            val failure = assertFailsWith<IllegalStateException> { material.close() }
            assertEquals("release texture 2", failure.message)
            material.close()
        }
        assertEquals(listOf("texture 2", "texture 1", "lights", "shader"), driver.released)
    }

    @Test
    fun failedShadowMapFreesCaster() {
        val driver = Driver(context, failAllocation = 1)
        driver.run { render ->
            val budget = ShadowBudget(resolution = 16, cascades = 1, point = false, spot = false)
            val failure = assertFailsWith<IllegalStateException> { ShadowMaps(render, budget) }
            assertEquals("allocate texture 1", failure.message)
        }
        assertEquals(listOf("shader"), driver.released)
    }

    private class Driver(base: RenderContext, private val failAllocation: Int? = null, private val failRelease: String? = null) {

        val released = mutableListOf<String>()
        private var textureCount = 0
        private val render = object : RenderContext by base {
            override val device = object : GraphicsDevice by base.device {
                override val capabilities = base.device.capabilities.copy(maxUniformBlockSize = ForwardLights.STRIDE)
                override fun createSampler(sampling: TextureSampling) = error("allocate sampler")
            }
            override val drawer = object : Drawer {
                override fun draw(buffer: VertexBuffer) = error("Unexpected draw")
                override fun draw(matrix: Matrix4, buffer: VertexBuffer) = error("Unexpected draw")
            }

            override fun createRgbaTexture(width: Int, height: Int, rgba: ByteArray): Texture {
                val index = ++textureCount
                check(index != failAllocation) { "allocate texture $index" }
                return object : Texture {
                    override fun bind() {
                        // This fake tracks lifetime without binding a GPU resource.
                    }
                    override fun unbind() {
                        // This fake tracks lifetime without binding a GPU resource.
                    }
                    override fun cleanup() = release("texture $index")
                }
            }
        }

        private val arrays = object : VertexArrayBuffer.Factory {
            override fun create(mode: DrawerMode, format: VertexFormat, buffer: PlatformBuffer, vertices: Int): VertexArrayBuffer {
                return object : VertexArrayBuffer {
                    override val mode = mode
                    override val format = format
                    override val vertices = vertices
                    override val size = vertices * format.nextOffset
                    override fun write(buffer: PlatformBuffer, vertices: Int) = error("Unexpected vertex upload")
                    override fun bind() {
                        // This fake tracks lifetime without binding a GPU resource.
                    }
                    override fun unbind() {
                        // This fake tracks lifetime without binding a GPU resource.
                    }
                    override fun cleanup() = release("triangle")
                }
            }
        }

        private val shaders = object : ShaderInstance.Factory {
            override fun create(vertexShader: StringAsset, fragmentShader: StringAsset, shaderSettings: ShaderSettings): ShaderInstance {
                return object : ShaderInstance by EmptyShaderInstance {
                    override val fragment = fragmentShader.text
                    override fun cleanup() = release("shader")
                    override fun close() = cleanup()
                }
            }
        }

        private val uniforms = object : UniformBuffer.Factory {
            override fun create(size: Int): UniformBuffer = object : UniformBuffer {
                override val size = size
                override fun bind() {
                    // This fake tracks lifetime without binding a GPU resource.
                }
                override fun unbind() {
                    // This fake tracks lifetime without binding a GPU resource.
                }
                override fun update(data: PlatformBuffer) = error("Unexpected uniform upload")
                override fun update(size: Int, data: PlatformBuffer.() -> Unit) = error("Unexpected uniform upload")
                override fun cleanup() = release("lights")
            }
        }

        fun run(block: (RenderContext) -> Unit) {
            val original = Arc.factoryProvider()
            val overrides = object : ObjectProvider by original {
                @Suppress("UNCHECKED_CAST") // Each replacement is selected by its exact factory class.
                override fun <T : Any> provideSingle(type: KClass<T>): T = when (type) {
                    VertexArrayBuffer.Factory::class -> arrays as T
                    ShaderInstance.Factory::class -> shaders as T
                    UniformBuffer.Factory::class -> uniforms as T
                    else -> original.provideSingle(type)
                }
            }
            Arc.install(overrides)
            try {
                block(render)
            } finally {
                Arc.install(original)
            }
        }

        private fun release(name: String) {
            released.add(name)
            check(name != failRelease) { "release $name" }
        }
    }
}
