@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.graphics

import kotlin.wasm.unsafe.UnsafeWasmMemoryApi
import kotlin.wasm.unsafe.WebAssembly
import kotlin.wasm.unsafe.wasmMemory
import kotlin.wasm.unsafe.withScopedMemoryAllocator

private const val BULK_FLOAT_WORDS = 32_768
private const val SCRATCH_WORDS = 4_096

private val littleEndian: Boolean = js("new Uint8Array(new Uint16Array([1]).buffer)[0] === 1")

internal fun IntArray.toJsColorWords(): JsAny {
    val result = unsignedWords(size)
    packWords(result, size) { this[it] }
    return result
}

internal fun FloatArray.toCanvasFloatWords(): JsAny {
    val result = floatWords(size)
    if (isEmpty()) return result
    val bits = unsignedView(result)
    val copied = size >= BULK_FLOAT_WORDS && littleEndian && copyBulkFloats(bits)
    if (!copied) {
        packWords(bits, size) { this[it].toRawBits() }
    }
    return result
}

private inline fun packWords(target: JsAny, size: Int, read: (Int) -> Int) {
    var index = 0
    val end = size - size % 4
    while (index < end) {
        writeFour(target, index, read(index), read(index + 1), read(index + 2), read(index + 3))
        index += 4
    }
    while (index < size) {
        writeOne(target, index, read(index))
        ++index
    }
}

@OptIn(UnsafeWasmMemoryApi::class)
private fun FloatArray.copyBulkFloats(target: JsAny): Boolean {
    // The result owns its storage. The bounded, aligned scratch block lives only inside this allocator scope.
    var acquired = false
    return try {
        withScopedMemoryAllocator { allocator ->
            val scratch = allocator.allocate(SCRATCH_WORDS * Float.SIZE_BYTES)
            acquired = true
            var first = 0
            while (first < size) {
                val count = minOf(SCRATCH_WORDS, size - first)
                for (index in 0 until count) {
                    (scratch + index * Float.SIZE_BYTES).storeInt(this[first + index].toRawBits())
                }
                copyBlock(target, first, wasmMemory, scratch.address.toInt(), count)
                first += count
            }
        }
        true
    } catch (failure: IllegalStateException) {
        // The host may cap Wasm linear memory. Fall back only if acquiring scratch failed, never mask a transfer error.
        if (acquired) throw failure
        false
    }
}

@Suppress("UnusedParameter") // The native result is owned by the caller.
private fun floatWords(size: Int): JsAny = js("new Float32Array(size)")

@Suppress("UnusedParameter") // The native result is owned by the caller.
private fun unsignedWords(size: Int): JsAny = js("new Uint32Array(size)")

@Suppress("UnusedParameter") // Preserve float bits instead of round-tripping through JavaScript Number.
private fun unsignedView(target: JsAny): JsAny = js("new Uint32Array(target.buffer, target.byteOffset, target.length)")

@Suppress("UnusedParameter", "LongParameterList") // Send four independent words across a single Wasm/JS boundary.
private fun writeFour(target: JsAny, index: Int, first: Int, second: Int, third: Int, fourth: Int): Unit =
    js("{target[index] = first; target[index+1] = second; target[index+2] = third; target[index+3] = fourth;}")

@Suppress("UnusedParameter") // A stream need not end on a four-word boundary.
private fun writeOne(target: JsAny, index: Int, word: Int): Unit = js("{ target[index] = word; }")

@Suppress("UnusedParameter") // The linear view is copied synchronously, never retained across calls or memory growth.
private fun copyBlock(target: JsAny, index: Int, memory: WebAssembly.Memory, address: Int, count: Int): Unit =
    js("{ target.set(new Uint32Array(memory.buffer, address, count), index); }")
