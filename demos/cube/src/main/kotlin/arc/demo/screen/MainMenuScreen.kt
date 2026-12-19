package arc.demo.screen

import arc.asset.FileAsset
import arc.demo.entity.CubeEntity
import arc.demo.shader.ShaderContainer
import arc.demo.shader.VertexFormatContainer
import arc.files.classpath
import arc.input.KeyCode
import arc.input.keyboard
import arc.input.mouse
import arc.texture.TextureAtlas
import korlibs.math.geom.Vector3F

object MainMenuScreen : Screen("main-menu") {

    private val grassAtlas = TextureAtlas.png(
        asset = FileAsset.from(
            classpath("arc/texture/grass.png"),
        )
    )

    private val cube = CubeEntity(application, grassAtlas, VertexFormatContainer.positionTex)

    private var sensitivity = 0f
    private var speed = 0f

    init {
        camera.fov = 65f
        camera.position = Vector3F(0f, 0f, 3f)
        camera.update()

        application.renderContext.enableCull()
    }

    override fun doRender() {
        handleInput()

        cube.render(ShaderContainer.positionTex)
    }

    override fun release() {
        cube.close()
        grassAtlas.cleanup()
    }

    private fun handleInput() {
        val rotation = camera.rotation
        val front = rotation.transform(Vector3F(0f, 0f, -1f)).normalized()
        val right = rotation.transform(Vector3F(1f, 0f, 0f)).normalized()
        val up = rotation.transform(Vector3F(0f, 1f, 0f)).normalized()

        var newX = camera.position.x
        var newY = camera.position.y
        var newZ = camera.position.z

        speed = if (application.keyboard.isPressed(KeyCode.KEY_LCONTROL)) {
            1f
        } else {
            5f
        } * delta

        if (application.keyboard.isPressed(KeyCode.KEY_W)) {
            newX += front.x * speed
            newY += front.y * speed
            newZ += front.z * speed
        }
        if (application.keyboard.isPressed(KeyCode.KEY_S)) {
            newX -= front.x * speed
            newY -= front.y * speed
            newZ -= front.z * speed
        }
        if (application.keyboard.isPressed(KeyCode.KEY_A)) {
            newX -= right.x * speed
            newY -= right.y * speed
            newZ -= right.z * speed
        }
        if (application.keyboard.isPressed(KeyCode.KEY_D)) {
            newX += right.x * speed
            newY += right.y * speed
            newZ += right.z * speed
        }
        if (application.keyboard.isPressed(KeyCode.KEY_SPACE)) {
            newX += up.x * speed
            newY += up.y * speed
            newZ += up.z * speed
        }
        if (application.keyboard.isPressed(KeyCode.KEY_LSHIFT)) {
            newX -= up.x * speed
            newY -= up.y * speed
            newZ -= up.z * speed
        }

        camera.position = Vector3F(newX, newY, newZ)

        if (application.mouse.isPressed(KeyCode.MOUSE_LEFT)) {
            this.sensitivity = 65f * delta
            camera.rotate(
                -application.mouse.displayVec.x * sensitivity,
                -application.mouse.displayVec.y * sensitivity,
                0f
            )
        }

        application.mouse.reset()
        camera.update()
    }

    override fun onFpsUpdate(fps: Int) {
        name = "FPS: $fps"
    }
}
