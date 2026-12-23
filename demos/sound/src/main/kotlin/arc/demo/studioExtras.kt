package arc.demo

import korlibs.math.geom.Vector3F as V

private val forward = V(0f, 0f, 1f)
private const val DARK = 0x1D2338
private const val COPPER = 0xE39349

internal fun Demo.woofer() = sculpt {
    polish = 0.53f
    tube(origin, forward * 0.15f, 0.69f, DARK, sides = 48)
    ring(forward * 0.15f, 0.67f, 0.063f, 0x101524, forward)
    tube(forward * 0.15f, forward * 0.19f, 0.57f, COPPER, 0.22f, 48)
    ball(forward * 0.17f, 0.22f, DARK, 32)
    repeat(5) { i ->
        ring(forward * 0.18f, 0.24f + 0.06f * i, 0.009f, 0xAC582F, forward)
    }
}

internal fun Demo.turntable() = sculpt {
    polish = 0.27f
    block(0f, -1.33f, 0f, 8.3f, 0.22f, 4.8f, 0x482843)
    block(0f, -1.19f, 0f, 8.2f, 0.1f, 4.72f, COPPER)
    block(0f, -1.05f, 0f, 8.3f, 0.2f, 4.8f, DARK)
    for (side in listOf(-1f, 1f)) {
        val x = side * 2.85f
        block(x, 0.5f, -0.25f, 1.88f, 2.9f, 1.7f, 0xA04B31)
        block(x, 0.5f, 0.6f, 1.72f, 2.74f, 0.09f, DARK)
        ring(V(x, 0f, 0.68f), 0.76f, 0.042f, COPPER, forward)
        val head = V(x, 1.3f, 0.69f)
        ring(head, 0.32f, 0.035f, COPPER, forward)
        ball(head, 0.28f, 0x121522, 24)
        ball(head + forward * 0.22f, 0.125f, 0xF5CB7C)
    }

    block(0f, -0.57f, 0.2f, 3.6f, 0.75f, 3.5f, 0xB96839)
    block(0f, -0.1f, 0.2f, 3.56f, 0.18f, 3.45f, DARK)
    block(0f, -0.33f, 1.96f, 3.3f, 0.05f, 0.06f, 0x291822)
    polish = 0.9f
    val joint = V(1.42f, 0.29f, -0.86f)
    tube(joint - up * 0.3f, joint, 0.17f, COPPER)
    tube(joint, V(0.73f, 0.18f, 0.49f), 0.042f, 0xF0D8B6)
    block(0.73f, 0.14f, 0.49f, 0.18f, 0.16f, 0.25f, 0xEE6135)
    repeat(13) { i ->
        block(1.34f, 0.01f, 1.48f - i * 0.1f, 0.25f, 0.024f, 0.042f, COPPER)
    }
}
