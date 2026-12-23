package arc.demo

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

private const val RATE = 44100
private const val FREQUENCY = 220
private const val HEADER = 44
private const val SIZE = RATE * Short.SIZE_BYTES

internal fun toneWav(): ByteArray {
    val wave = ByteBuffer.allocate(HEADER + SIZE).order(ByteOrder.LITTLE_ENDIAN)
    wave.put("RIFF".toByteArray()).putInt(wave.capacity() - 8)
    wave.put("WAVEfmt ".toByteArray()).putInt(16)
    wave.putShort(1).putShort(1).putInt(RATE).putInt(SIZE)
    wave.putShort(Short.SIZE_BYTES.toShort()).putShort(Short.SIZE_BITS.toShort())
    wave.put("data".toByteArray()).putInt(SIZE)

    // A whole number of periods keeps the loop continuous at every pitch.
    repeat(RATE) { sample ->
        val phase = sample * 2.0 * PI * FREQUENCY / RATE
        val value = sin(phase) * 0.8 + sin(phase * 2) * 0.2
        wave.putShort((value * Short.MAX_VALUE).toInt().toShort())
    }

    return wave.array()
}
