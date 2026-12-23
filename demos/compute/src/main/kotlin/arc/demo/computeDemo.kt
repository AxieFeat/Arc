package arc.demo

import arc.graphics.ComputeBinding
import arc.graphics.StorageAccess
import arc.window.KeySymbol
import kotlin.math.sin
import korlibs.math.geom.Vector3F as V

private const val WIDTH = 224
private const val HEIGHT = 128
private const val GROUP_SIZE = 8
private const val STEP = 1f / 15f

fun main() {
    runDemo {
        check(device.capabilities.compute && device.capabilities.storageImages) {
            "The compute demo needs a compute queue and RGBA8 storage images. Select Vulkan."
        }

        val first = own(device.createStorageImage(WIDTH, HEIGHT))
        val second = own(device.createStorageImage(WIDTH, HEIGHT))
        val read = ComputeBinding(StorageAccess.READ, image = true)
        val write = ComputeBinding(StorageAccess.WRITE, image = true)
        val seed = own(device.createComputePipeline(SEED, listOf(write), 1))
        val advance = own(device.createComputePipeline(ADVANCE, listOf(read, write), 0))
        val stage = Stage(this, mapped = true)
        stage.skyTop = 0x020E20
        stage.horizon = 0x1C4961
        stage.stars = 0.65f
        val globe = sculpt {
            glow = -1f
            ball(origin, 1.75f, 0x65FFFF, 96)
        }
        val chamber = sculpt {
            polish = 0.65f
            for (sign in listOf(-1f, 1f)) {
                val p = up * (2.24f * sign)
                tube(p, p + up * (0.25f * sign), 1.27f, 0x17304B, 1.63f, 64)
                ring(p, 1.26f, 0.052f, 0xFB8351)
                ring(p - up * (0.21f * sign), 0.82f, 0.038f, 0xFFBD53)
                repeat(24) { i ->
                    val r = radial(i * TAU / 24)
                    tube(p + r * 1.26f, p + up * (0.25f * sign) + r * 1.61f, 0.041f, 0x829CAF, sides = 6)
                }
            }
            ring(origin, 2.45f, 0.16f, 0x243650, V(0f, 0f, 1f))
            glow = 1f
            ring(V(0f, 0f, 0.15f), 2.45f, 0.031f, 0xFB8440, V(0f, 0f, 1f))
        }
        val buffers = arrayOf(listOf(first, second), listOf(second, first))
        var generation = -1
        var next = 0f
        var pattern = 42

        panel.scene("Biosphere", "COMPUTE", "Space   Pause     Enter   Seed")
        panel.animation()
        panel.button("Pause / resume") { alternate = !alternate }
        panel.button("New colony") {
            pattern++
            generation = -1
        }

        onKey { key ->
            if (key == KeySymbol.ENTER) {
                pattern++
                generation = -1
            }
        }

        onFrame { time ->
            if (generation == -1) {
                seed.dispatch(listOf(first), WIDTH / GROUP_SIZE, HEIGHT / GROUP_SIZE, constants = intArrayOf(pattern))
                generation = 0
                next = time + STEP
            } else if (!alternate && (time >= next || verifying)) {
                advance.dispatch(buffers[generation % 2], WIDTH / GROUP_SIZE, HEIGHT / GROUP_SIZE)
                generation++
                next = time + STEP
            }

            val current = buffers[generation % 2].first()
            stage.look(0.35f, 0.18f, 9.4f)
            stage.texture = current
            stage.render {
                place(globe, pose(yaw = time * 0.29f))
                place(chamber, pose(roll = 0.25f * sin(time)))
            }

            panel.caption = "Generation $generation   /   $WIDTH x $HEIGHT"
            if (verifying && frame == 3) check(generation == 1)
            title("Game of Life   /   generation $generation   /   Space pauses   /   Enter reseeds")
        }
    }
}

private const val SEED = """
    #version 450
    layout(local_size_x = 8, local_size_y = 8) in;
    layout(binding = 0, rgba8) uniform writeonly image2D cells;
    layout(push_constant) uniform Settings { uint seed; };

    void main() {
        ivec2 pixel = ivec2(gl_GlobalInvocationID.xy);
        uint value = uint(pixel.x + pixel.y * imageSize(cells).x) + seed;
        value = (value ^ (value >> 16)) * 0x7feb352du;
        value = (value ^ (value >> 15)) * 0x846ca68bu;
        bool alive = (value >> 24) < 70u;
        imageStore(cells, pixel, alive ? vec4(1,0.65,0.28,1) : vec4(0.03,0.08,0.15,1));
    }
"""

private const val ADVANCE = """
    #version 450
    layout(local_size_x = 8, local_size_y = 8) in;
    layout(binding = 0, rgba8) uniform readonly image2D previous;
    layout(binding = 1, rgba8) uniform writeonly image2D nextState;

    void main() {
        ivec2 pixel = ivec2(gl_GlobalInvocationID.xy);
        ivec2 size = imageSize(previous);
        bool alive = imageLoad(previous, pixel).g > 0.5;
        int neighbors = 0;
        for (int y = -1; y <= 1; ++y) {
            for (int x = -1; x <= 1; ++x) {
                if (x == 0 && y == 0) continue;
                ivec2 cell = (pixel + ivec2(x,y) + size) % size;
                if (imageLoad(previous, cell).g > 0.5) neighbors++;
            }
        }

        bool survives = neighbors == 3 || (alive && neighbors == 2);
        vec4 color = alive ? vec4(0.15,0.85,0.76,1) : vec4(1,0.65,0.28,1);
        imageStore(nextState, pixel, survives ? color : vec4(0.03,0.08,0.15,1));
    }
"""
