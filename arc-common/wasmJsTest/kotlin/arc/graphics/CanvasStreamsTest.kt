@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.graphics

import kotlin.wasm.unsafe.UnsafeWasmMemoryApi
import kotlin.wasm.unsafe.withScopedMemoryAllocator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val BULK_WORDS = 32_768
private const val CHUNK_WORDS = 4_096

internal class CanvasStreamsTest {

    private val pattern = intArrayOf(
        0, Int.MIN_VALUE, 1, 0x7f7fffff, 0x7f800000, 0xff800000.toInt(), 0x7fc12345, 0x7f812345, 0xff812345.toInt(),
    )

    @Test
    fun preservesFloatBitsAndOwnership() {
        val sizes = intArrayOf(0, 1, 3, 4, BULK_WORDS - 1, BULK_WORDS, BULK_WORDS + 1, BULK_WORDS + CHUNK_WORDS + 3)
        for (size in sizes) {
            val source = FloatArray(size) { Float.fromBits(pattern[it % pattern.size]) }
            val packed = source.toJsFloats()
            assertTrue(isFloatArray(packed))
            val words = unsignedView(packed)
            assertEquals(size, length(words))
            source.fill(0f)
            if (size >= BULK_WORDS) source.toJsFloats() // Reuse every scratch slot before checking the previous result.
            for (index in 0 until size) {
                assertEquals(pattern[index % pattern.size], word(words, index))
            }
        }
    }

    @OptIn(UnsafeWasmMemoryApi::class)
    @Test
    fun keepsOuterScratchIntact() {
        val sentinel = 0x13572468
        val source = FloatArray(BULK_WORDS + 1) { it.toFloat() }
        withScopedMemoryAllocator { outer ->
            val start = outer.allocate(Int.SIZE_BYTES)
            start.storeInt(sentinel)
            val packed = unsignedView(source.toJsFloats())
            assertEquals(sentinel, start.loadInt())
            val next = outer.allocate(Int.SIZE_BYTES)
            next.storeInt(sentinel)
            assertEquals(source.last().toRawBits(), word(packed, BULK_WORDS))
            assertEquals(sentinel, next.loadInt())
        }
    }

    @Test
    fun preservesPackedColorTails() {
        for (size in 1 until 10) {
            val source = IntArray(size) { pattern[it % pattern.size] }
            val packed = CanvasProgram(FloatArray(4), source, image(), "", "").packedColors()
            assertTrue(isUnsignedArray(packed))
            assertEquals(size, length(packed))
            source.fill(0)
            for (index in 0 until size) {
                assertEquals(pattern[index % pattern.size], word(packed, index))
            }
        }
        val empty = CanvasProgram.computedColors(FloatArray(4), 1, image(), "", "", "kernel").packedColors()
        assertTrue(isUnsignedArray(empty))
        assertEquals(0, length(empty))
    }
}

private fun image(): JsAny = js("({})")

@Suppress("UnusedParameter")
private fun isFloatArray(data: JsAny): Boolean = js("data instanceof Float32Array")

@Suppress("UnusedParameter")
private fun isUnsignedArray(data: JsAny): Boolean = js("data instanceof Uint32Array")

@Suppress("UnusedParameter")
private fun unsignedView(data: JsAny): JsAny = js("new Uint32Array(data.buffer, data.byteOffset, data.length)")

@Suppress("UnusedParameter")
private fun length(data: JsAny): Int = js("data.length")

@Suppress("UnusedParameter")
private fun word(data: JsAny, index: Int): Int = js("data[index] | 0")
