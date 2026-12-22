package arc.demo.screen

import arc.demo.ScenePanel
import arc.demo.TerrainCamera
import arc.demo.entity.Player
import arc.demo.input.ScreenshotBind
import arc.demo.shader.ShaderContainer
import arc.demo.world.World
import arc.demo.world.verifyBoundary
import arc.input.bind
import arc.input.keyboard
import arc.math.AABB
import arc.renderer.Fullscreen
import arc.lighting.ForwardLights
import arc.lighting.Point
import arc.lighting.lighting
import arc.util.Color
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3F

object TerrainScreen : Screen("terrain") {

    private val world = World()
    private val player = Player(world, camera)
    private val navigation = TerrainCamera(player, camera)

    private val drawer = application.renderContext.drawer

    private var panel: ScenePanel? = null
    private val torch = Point(camera.ray.origin, 6f, Color.of(255, 190, 110))
    private val lighting = lighting {
        add(Point(Vector3F(0f, 5f, -5f), 10f, Color.RED))
        add(Point(Vector3F(0f, 1f, 5f), 10f, Color.GREEN))
        add(Point(Vector3F(5f, 1f, 0f), 10f, Color.BLUE))
        add(torch)
    }
    private val lights = ForwardLights(application.renderContext.device, ShaderContainer.positionTexColor)

    private val crosshairBuffer = drawer.buildCrosshair()

    private val sky = Fullscreen(application.renderContext, application.backend.name == "opengles")
    private var daylight = 1f
    private val starsBuffer = drawer.buildStars()
    private val outline = drawer.buildWireframe()

    init {
        application.keyboard.bind(ScreenshotBind)

        application.renderContext.enableCull()

        application.window.isVsync = true

        player.viewDistance = 8
        player.memoryDistance = 16

        player.position = Vector3F(0f, 12f, 0f)
        player.fly = true
        camera.rotate(-18f, 0f, 0f)
        camera.update()
    }

    override fun settings(panel: ScenePanel) {
        this.panel = panel
        panel.camera.playerMode(navigation::activate)
        panel.scene("Highlands", "VOXEL TERRAIN", "Drag   Orbit     Wheel   Zoom")
        panel.slider("Field of view", player.fov, 45f, 105f) { player.fov = it }
        panel.slider("Chunk radius", 8f, 2f, 12f, 1f) { player.viewDistance = it.toInt() }
        panel.slider("Flight speed", player.flightSpeed, 1f, 14f) { player.flightSpeed = it }
        panel.slider("Sensitivity", player.sensitivity, 0.03f, 0.4f) { player.sensitivity = it }
        panel.button("Day / night") { daylight = 1f - daylight }
        panel.button("Fly / walk") { player.fly = !player.fly }
    }

    override fun doRender() {
        navigation.update(checkNotNull(panel).camera, delta)

        renderSky()

        ShaderContainer.positionTexColor.bind()
        lighting[lighting.lights.lastIndex] = torch.copy(position = camera.ray.origin)
        ShaderContainer.positionTexColor.setUniform("daylight", daylight)
        lights.upload(lighting)
        world.render(ShaderContainer.positionTexColor, player)

        val aabb = if (player.active) generateAABBForHoveredBlock() else null
        if (aabb != null) {
            renderAABB(aabb)
        }

        application.renderContext.disableDepthTest()
        if (player.looking) renderCrosshair()
        val mode = if (player.fly) "Flight" else "Walk"
        panel?.caption = when {
            !player.active -> "Spectator    /    F to cycle"
            player.looking -> "$mode   /   E releases pointer"
            else -> "$mode   /   Settings"
        }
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
        sky.draw(HORIZON) {
            setUniform("view", camera.view)
            setUniform("projection", camera.projection)
            setUniform("daylight", daylight)
        }
        if (daylight == 0f) renderStars()
        application.renderContext.enableDepthTest()
    }

    private fun renderStars() {
        ShaderContainer.sky.bind()

        drawer.draw(starsBuffer)

        ShaderContainer.sky.unbind()
    }

    fun verifyBoundary() = world.verifyBoundary()

    override fun release() {
        player.close()
        outline.cleanup()
        sky.close()
        starsBuffer.cleanup()
        crosshairBuffer.cleanup()
        panel = null
        lights.close()
        world.close()
    }
}
