package arc.demo.screen

import arc.asset.asFileAsset
import arc.demo.entity.Player
import arc.demo.font.FontLoader
import arc.demo.input.ScreenshotBind
import arc.demo.shader.ShaderContainer
import arc.demo.shader.VertexFormatContainer
import arc.demo.world.TerrainGenerationBenchmark
import arc.demo.world.World
import arc.demo.world.verifyBoundary
import arc.files.classpath
import arc.graphics.DrawerMode
import arc.input.bind
import arc.input.keyboard
import arc.math.AABB
import arc.lighting.ForwardLights
import arc.lighting.Point
import arc.lighting.lighting
import arc.util.Color
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3F

object TerrainScreen : Screen("terrain") {

    private val world = World()
    private val player = Player(world, camera)

    private val drawer = application.renderContext.drawer

    private val font = FontLoader.load(classpath("arc/font/Monocraft.json").asFileAsset())
    private val matrix = Matrix4.ortho(0f, application.window.width.toFloat(), 0f, application.window.height.toFloat(), -1f, 1f)
    private val hello = font.prepare(matrix.translated(10f, 10f, 0f).scaled(5f, 5f, 5f), "Arc Engine")

    private val torch = Point(camera.ray.origin, 6f, Color.of(255, 190, 110))
    private val lighting = lighting {
        add(Point(Vector3F(0f, 5f, -5f), 10f, Color.RED))
        add(Point(Vector3F(0f, 1f, 5f), 10f, Color.GREEN))
        add(Point(Vector3F(5f, 1f, 0f), 10f, Color.BLUE))
        add(torch)
    }
    private val lights = ForwardLights(application.renderContext.device, ShaderContainer.positionTexColor)

    private val crosshairBuffer = drawer.begin(DrawerMode.LINES, VertexFormatContainer.positionColor).use { buffer ->
        val crossSize = 1f / 20f
        buffer.addVertex(0f - crossSize, 0f, 0f).setColor(Color.RED)
        buffer.addVertex(0f + crossSize, 0f, 0f).setColor(Color.RED)

        buffer.addVertex(0f, 0f - crossSize, 0f).setColor(Color.RED)
        buffer.addVertex(0f, 0f + crossSize, 0f).setColor(Color.RED)

        buffer.build()
    }

    private val starsBuffer = drawer.buildStars()
    private val outline = drawer.buildWireframe()

    init {
        application.keyboard.bind(ScreenshotBind)

        application.renderContext.enableCull()

        application.window.isVsync = true

        player.viewDistance = 8
        player.memoryDistance = 16

        player.position = Vector3F(0f, 15f, 0f)
        player.fly = true
        camera.rotate(-25f, 0f, 0f)
        camera.update()
    }

    override fun doRender() {
        player.handleInput(delta)

        renderSky()

        ShaderContainer.positionTexColor.bind()
        lighting[lighting.lights.lastIndex] = torch.copy(position = camera.ray.origin)
        lights.upload(lighting)
        world.render(ShaderContainer.positionTexColor, player)

        val aabb = generateAABBForHoveredBlock()
        if (aabb != null) {
            renderAABB(aabb)
        }

        application.renderContext.disableDepthTest()
        ShaderContainer.blitScreen.bind()
        font.bind()
        drawer.draw(hello)
        renderCrosshair()
        application.renderContext.enableDepthTest()

        name = "FPS: $fps, Frame time: $frameTime ms"
    }

    fun breakBlock() {
        val block = raycastForBlock()

        if (block != null) {
            world.setBlockAndUpdateChunk(block.x, block.y, block.z, null)
        }
    }

    fun placeBlock() {
        val hit = raycastForBlock() ?: return

        val (x, y, z) = hit

        val (nx, ny, nz) = hit.face.normal

        val targetX = x + nx
        val targetY = y + ny
        val targetZ = z + nz

        world.setBlockAndUpdateChunk(targetX.toInt(), targetY.toInt(), targetZ.toInt())
    }

    private fun renderCrosshair() {
        ShaderContainer.blitPositionColor.bind()
        drawer.draw(crosshairBuffer)
        ShaderContainer.blitPositionColor.unbind()
    }

    private fun generateAABBForHoveredBlock(maxDistance: Float = 5f): AABB? {
        val hit = raycastForBlock(maxDistance)
        return if (hit != null) {
            val blockMin = Vector3F(hit.x.toFloat() - 0.001f, hit.y.toFloat() - 0.001f, hit.z.toFloat() - 0.001f)
            val blockMax = Vector3F((hit.x + 1.001).toFloat(), (hit.y + 1.001).toFloat(), (hit.z + 1.001).toFloat())

            AABB.of(blockMin, blockMax)
        } else {
            null
        }
    }

    private fun renderAABB(aabb: AABB) {
        val min = aabb.min
        val size = aabb.max - min
        val transform = Matrix4.IDENTITY.translated(min.x, min.y, min.z).scaled(size.x, size.y, size.z)
        val shader = ShaderContainer.positionColor

        shader.bind()
        try {
            drawer.draw(transform, outline)
        } finally {
            shader.unbind()
        }
    }

    private fun raycastForBlock(maxDistance: Float = 6f): RaycastHit? {
        val ray = camera.ray
        return pickBlock(ray.origin, ray.direction, maxDistance) { x, y, z -> world.getBlock(x, y, z) != null }
    }

    private fun renderSky() {
        application.renderContext.disableDepthTest()
        renderStars()
        application.renderContext.enableDepthTest()
    }

    private fun renderStars() {
        ShaderContainer.sky.bind()

        drawer.draw(starsBuffer)

        ShaderContainer.sky.unbind()
    }

    fun verifyBoundary() = world.verifyBoundary()

    internal fun profileGeneration() {
        TerrainGenerationBenchmark.run(world)
    }

    override fun release() {
        player.close()
        outline.cleanup()
        starsBuffer.cleanup()
        crosshairBuffer.cleanup()
        hello.cleanup()
        font.cleanup()
        lights.close()
        world.close()
    }
}
