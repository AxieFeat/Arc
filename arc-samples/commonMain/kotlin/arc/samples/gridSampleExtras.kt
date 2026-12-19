package arc.samples

import arc.graphics.RgbaImage
import arc.lighting.LightingRequest
import arc.lighting.LightingTechnique
import arc.lighting.select
import kotlin.math.abs

internal const val WIDTH = 193

internal const val HEIGHT = 113

internal const val LIGHTS = 2_000

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
internal fun GeometrySample.lightGrid(clustered: Boolean) {
    val mode = if (clustered) LightingTechnique.CLUSTERED else LightingTechnique.FORWARD_PLUS
    val request = LightingRequest(mode, capacity = 192, slices = 8)
    val profile = request.select(device.capabilities, WIDTH, HEIGHT, LIGHTS + 1)
    report["plan"] = profile.toString()
    val fixture = GridFixture(this)
    if (profile.technique == LightingTechnique.FORWARD) {
        fixture.forward()
        return
    }

    fixture.compare(request, false)
    fixture.compare(request.copy(capacity = 1), false, overflow = true)
    if (clustered) {
        fixture.compare(request, true)
        val auto = LightingRequest()
        check(auto.select(device.capabilities, WIDTH, HEIGHT, 3).technique == LightingTechnique.FORWARD)
        check(auto.select(device.capabilities, WIDTH, HEIGHT, LIGHTS).technique == LightingTechnique.CLUSTERED)
    }
}

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
internal fun RgbaImage.channelError(other: RgbaImage): Int {
    require(width == other.width && height == other.height)
    return pixels.indices.maxOf { abs((pixels[it].toInt() and 255) - (other.pixels[it].toInt() and 255)) }
}

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
internal fun ByteArray.intAt(offset: Int): Int {
    var result = 0
    repeat(4) { result = result or ((get(offset + it).toInt() and 255) shl (it * 8)) }
    return result
}
