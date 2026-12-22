package arc.demo.entity

import arc.demo.VoxelGame
import arc.demo.screen.TerrainScreen.breakBlock
import arc.demo.screen.TerrainScreen.placeBlock
import arc.demo.world.World
import arc.demo.world.chunk.Chunk
import arc.graphics.Camera
import arc.input.CameraControls
import arc.input.InputEngine
import arc.input.KeyCode
import arc.input.keyboard
import arc.input.mouse
import korlibs.math.geom.Vector3F
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.floor

class Player(
    val world: World,
    val camera: Camera,
) : AutoCloseable {

    var position: Vector3F = Vector3F(0f, 0f, 0f)
        set(value) {
            field = value
            camera.position = Vector3F(value.x, value.y + EYE_HEIGHT, value.z)
        }

    private var velocity = Vector3F(0f, 0f, 0f)

    var viewDistance = 8

    // The sample has no persistence. Evict distant chunks to bound resident memory.
    var memoryDistance = 32

    var fly = false

    var looking = false
        private set
    var sensitivity = 0.15f
    var flightSpeed = 10f
    var fov = 77f

    private var controls: CameraControls? = null
    var active: Boolean
        get() = controls != null
        set(value) {
            if (value == active) return
            if (value) {
                controls = CameraControls(InputEngine.find(), captured = false) { captured ->
                    looking = captured
                    VoxelGame.application.window.isShowCursor = !captured
                }
            } else {
                controls?.close()
                controls = null
                looking = false
                VoxelGame.application.window.isShowCursor = true
            }
        }

    private var speed = 0f

    private val fovModifier = 1.1f
    private var targetFov = 0f
    private var currentFov = fov
    private val fovLerpSpeed = 10f

    private var breakCooldown = 0f
    private val breakInterval = 0.2f

    private var placeCooldown = 0f
    private val placeInterval = 0.2f

    private var isGrounded = false

    private val collision = VoxelCollision { x, y, z -> world.getBlock(x, y, z) != null }
    private val gravity = -20f
    private val jumpVelocity = 8f
    private val terminalVelocity = -50f

    fun handleInput(delta: Float) {
        val mouse = VoxelGame.application.mouse
        val keyboard = VoxelGame.application.keyboard

        speed = if (keyboard.isPressed(KeyCode.KEY_LCONTROL)) 7f else 4f
        speed *= if (fly) flightSpeed else 1f
        targetFov = if (keyboard.isPressed(KeyCode.KEY_LCONTROL)) fov * fovModifier else fov
        currentFov += (targetFov - currentFov) * min(1f, fovLerpSpeed * delta)
        camera.fov = currentFov

        val actions = checkNotNull(controls).read()
        var moveDir = actions.horizontal(camera.ray.direction)

        if (fly) {
            if (keyboard.isPressed(KeyCode.KEY_SPACE)) moveDir = moveDir.copy(y = moveDir.y + 1f)
            if (keyboard.isPressed(KeyCode.KEY_LSHIFT)) moveDir = moveDir.copy(y = moveDir.y - 1f)

            if (moveDir.lengthSquared > 0f) {
                moveDir = moveDir.normalized() * speed
            }

            position += moveDir * delta
        } else {
            moveDir *= speed
            velocity = velocity.copy(x = moveDir.x, z = moveDir.z)

            if (isGrounded && keyboard.isPressed(KeyCode.KEY_SPACE)) {
                velocity = velocity.copy(y = jumpVelocity)
                isGrounded = false
            }

            val maxStep = 1f / MAX_STEPS_PER_SECOND
            var remainingTime = delta
            while (remainingTime > 0f) {
                val step = min(remainingTime, maxStep)
                remainingTime -= step

                velocity = velocity.copy(y = (velocity.y + gravity * step).coerceAtLeast(terminalVelocity))

                val movement = velocity * step
                val next = collision.move(position, movement)
                isGrounded = movement.y < 0f && next.y > position.y + movement.y
                if (next.y != position.y + movement.y) velocity = velocity.copy(y = 0f)
                position = next
            }
        }

        actions.rotate(camera, sensitivity)

        if (looking && mouse.isPressed(KeyCode.MOUSE_LEFT)) {
            breakCooldown -= delta
            if (breakCooldown <= 0f) {
                breakBlock()
                breakCooldown = breakInterval
            }
        } else breakCooldown = 0f

        if (looking && mouse.isPressed(KeyCode.MOUSE_RIGHT)) {
            placeCooldown -= delta
            if (placeCooldown <= 0f) {
                placeBlock()
                placeCooldown = placeInterval
            }
        } else placeCooldown = 0f

        camera.update()
    }

    fun shouldRender(chunk: Chunk, distance: Int = viewDistance): Boolean {
        val playerChunkX = floor(camera.position.x).toInt() shr 4
        val playerChunkZ = floor(camera.position.z).toInt() shr 4

        val dx = chunk.x - playerChunkX
        val dz = chunk.z - playerChunkZ

        return abs(dx) <= distance && abs(dz) <= distance
    }

    fun shouldDelete(chunk: Chunk, distance: Int = memoryDistance): Boolean {
        return !shouldRender(chunk, distance)
    }

    override fun close() {
        active = false
    }

    private companion object {

        const val EYE_HEIGHT = 1.65f
        const val MAX_STEPS_PER_SECOND = 100f
    }
}
