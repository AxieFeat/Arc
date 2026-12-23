package arc.samples

import arc.graphics.RgbaImage
import arc.graphics.SurfaceProgram
import arc.graphics.SurfaceData
import arc.graphics.SurfaceStages

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
internal fun GeometrySample.stageVariants() {
    val caps = device.capabilities.stages
    report["stages"] = caps.toString()
    if (!caps.procedural) {
        report["fallback"] = "S21 ordinary geometry"
        return visibility()
    }

    val materials = 4
    val ordinary = SurfaceStages(stageFragment(false), vertex = SURFACE_VERTEX)
    val expected = variant("ordinary", ordinary)
    if (caps.subgroupArithmetic) variant("subgroup", ordinary, expected)
    if (caps.storageTable && device.capabilities.maxStorageBuffers > materials) {
        variant("table", ordinary.copy(fragment = stageFragment(true)), expected, true)
    }
    if (caps.textureTable && device.capabilities.maxTextureUnits >= materials) {
        variant("textures", ordinary.copy(fragment = stageFragment(false, textures = true)), expected)
    }
    if (caps.computeQueue) variant("queue", ordinary, expected)
    val changed = animated("dynamic", ordinary, expected)
    if (caps.subgroupArithmetic) animated("dynamicSubgroup", ordinary, expected, changed)
    if (caps.computeQueue) animated("dynamicQueue", ordinary, expected, changed)
    if (caps.geometry) variant("geometry", ordinary.copy(geometry = SURFACE_GEOMETRY), expected)
    if (caps.tessellation) variant("patch", ordinary.copy(control = SURFACE_CONTROL, evaluation = SURFACE_EVALUATE), expected)
    if (caps.taskMesh && caps.maxTaskGroups >= 128) {
        val mesh = SurfaceStages(stageFragment(false), task = SURFACE_TASK, mesh = SURFACE_MESH)
        variant("mesh", mesh, expected)
    }
}

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
private fun GeometrySample.variant(
    name: String,
    stages: SurfaceStages,
    expected: RgbaImage? = null,
    table: Boolean = false
): RgbaImage {
    val palette = palette()
    val colors = if (table) palette.map { intArrayOf(it) } else listOf(palette)
    val textures = if (name == "textures") palette.map { rgba ->
        RgbaImage(1, 1, ByteArray(4) { (rgba ushr (8 * it)).toByte() })
    } else emptyList()
    val data = SurfaceData(lighting(name == "subgroup"), 64, 64, colors, name == "queue", textures)
    val surface = own(device.createSurfaceProgram(stages, data))
    stats.reset()
    val image = render(name) { surface.draw(128) }
    check(image.pixels.indices.any { it % 4 == 0 && image.pixels[it] != 0.toByte() })
    if (expected != null) check(image.pixels.contentEquals(expected.pixels)) { "$name differs from vertex reference" }
    val frames = profileFrames(name) { surface.draw(128) }
    check(stats.draws == 1L + frames)
    report["$name.payloadBytes"] = ((data.words + palette.size + textures.size) * 4).toString()
    report["$name.allocatedBytes"] = surface.allocatedBytes.toString()
    report["$name.dispatches"] = "1"
    report["$name.draws"] = stats.draws.toString()
    return image
}

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
private fun palette() = intArrayOf(0xff339944.toInt(), 0xffca7641.toInt(), 0xff4088da.toInt(), 0xff71bdae.toInt())

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
private fun GeometrySample.animated(
    name: String,
    stages: SurfaceStages,
    expected: RgbaImage,
    changed: RgbaImage? = null
): RgbaImage {
    val data = SurfaceData(
        lighting(name == "dynamicSubgroup", dynamic = true), 64, 64, listOf(palette()),
        separateQueue = name == "dynamicQueue", parameterWords = 1
    )
    val surface = own(device.createSurfaceProgram(stages, data))
    val parameters = IntArray(1)
    var updates = 0

    stats.reset()
    val start = render(name) { updates += surface.drawRadius(parameters, 8f) }
    val next = render("$name-changed") { updates += surface.drawRadius(parameters, 4f) }
    val reset = render("$name-reset") { updates += surface.drawRadius(parameters, 8f) }
    check(start.pixels.contentEquals(expected.pixels) && reset.pixels.contentEquals(start.pixels))
    check(!next.pixels.contentEquals(start.pixels))
    check(changed == null || next.pixels.contentEquals(changed.pixels))

    val frames = profileFrames(name) { updates += surface.drawRadius(parameters, if (updates % 2 == 0) 8f else 4f) }
    check(stats.draws == 3L + frames && updates == frames + 3)
    report["$name.allocatedBytes"] = surface.allocatedBytes.toString()
    report["$name.draws"] = stats.draws.toString()
    report["$name.dispatches"] = updates.toString()
    return next
}

private const val SURFACE_COUNT = 128

private fun SurfaceProgram.drawRadius(parameters: IntArray, radiusSquared: Float): Int {
    parameters[0] = radiusSquared.toBits()
    update(parameters)
    draw(SURFACE_COUNT)
    return 1
}

private fun lighting(subgroup: Boolean, dynamic: Boolean = false) = """
    #version 460
    ${if (subgroup) "#extension GL_KHR_shader_subgroup_arithmetic : require" else ""}
    ${if (dynamic) "layout(push_constant) uniform Parameters { float radiusSquared; };" else "const float radiusSquared = 8.0;"}
    layout(local_size_x = 64) in;
    layout(std430, binding = 0) writeonly buffer Lighting { uint cells[]; };
    shared uint total;

    void main() {
        uint cell = gl_WorkGroupID.x;
        uint lane = gl_LocalInvocationID.x;
        if (lane == 0) total = 0;
        barrier();
        ivec2 delta = ivec2(cell % 8, cell / 8) - ivec2(lane % 8, lane / 8);
        uint contribution = uint(dot(vec2(delta), vec2(delta)) < radiusSquared);
        ${if (subgroup) "uint sum = subgroupAdd(contribution); if (subgroupElect()) atomicAdd(total, sum);" else "atomicAdd(total, contribution);"}
        barrier();
        if (lane == 0) cells[cell] = total & 3u;
    }
"""
