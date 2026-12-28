package arc.d3d11

import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemoryLayout
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_FLOAT
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.foreign.ValueLayout.JAVA_LONG
import java.lang.invoke.MethodHandle

/** Fixed-width Windows x64 ABI with one linker and cached device, buffer and dispatch calls. */
internal class PanamaBindings(lookup: SymbolLookup) {

    private val symbols = PanamaSymbols(lookup)

    init {
        val abi = symbols.function("panama_abi")
        check((abi.invokeExact() as Int) == ABI_VERSION) { "Unsupported Direct3D 11 Panama bridge ABI" }
    }

    val device: DeviceCalls = PanamaDeviceCalls(symbols)
    val buffers: BufferCalls = PanamaBufferCalls(symbols)

    private val dispatchHandle = symbols.function(
        "dispatch_v1",
        JAVA_INT,
        JAVA_INT,
        JAVA_INT,
        JAVA_INT,
        ADDRESS,
        JAVA_INT,
        ADDRESS,
        JAVA_INT,
    )

    fun dispatch(id: Int, groups: IntArray, slots: IntArray, constants: IntArray): Int {
        Arena.ofConfined().use { arena ->
            val resources = arena.copyWords(slots)
            val values = if (constants.isEmpty()) MemorySegment.NULL else arena.copyWords(constants)
            return dispatchHandle.invokeExact(id, groups[0], groups[1], groups[2], resources, slots.size, values, constants.size) as Int
        }
    }

    private fun Arena.copyWords(words: IntArray): MemorySegment {
        val segment = allocate(JAVA_INT, words.size.toLong())
        MemorySegment.copy(words, 0, segment, JAVA_INT, 0, words.size)
        return segment
    }

    internal interface DeviceCalls {

        fun lastError(destination: MemorySegment, capacity: Int): Int

        fun open(hwnd: Long, debug: Int, limit: Int, profile: MemorySegment, capacity: Int): Int

        fun close(): Int

        fun downlevel(result: MemorySegment): Int

        fun begin(width: Int, height: Int): Int

        fun present(vsync: Int): Int

        fun clear(target: Int, flags: Int, redGreen: PanamaFloatPair, blueAlpha: PanamaFloatPair): Int
    }

    internal interface BufferCalls {

        fun buffer(id: Int, size: Int, flags: Int): Int

        fun write(id: Int, offset: Int, data: MemorySegment, size: Int): Int

        fun copy(source: Int, destination: Int, bytes: Int, from: Int, to: Int): Int

        fun ready(id: Int, result: MemorySegment): Int

        fun read(id: Int, offset: Int, destination: MemorySegment, capacity: Int, size: Int): Int

        fun release(id: Int): Int
    }

    private companion object {

        const val ABI_VERSION = 1
    }
}

private class PanamaSymbols(private val lookup: SymbolLookup) {

    private val linker = Linker.nativeLinker()

    fun function(name: String, vararg parameters: MemoryLayout): MethodHandle {
        val symbol = "arc_d3d11_$name"
        val address = lookup.find(symbol).orElseThrow { IllegalStateException("Missing Direct3D 11 Panama export $symbol") }
        return linker.downcallHandle(address, FunctionDescriptor.of(JAVA_INT, *parameters))
    }
}

private class PanamaDeviceCalls(symbols: PanamaSymbols) : PanamaBindings.DeviceCalls {

    private val errorHandle = symbols.function("last_error", ADDRESS, JAVA_INT)
    private val openHandle = symbols.function("open", JAVA_LONG, JAVA_INT, JAVA_INT, ADDRESS, JAVA_INT)
    private val closeHandle = symbols.function("close")
    private val downlevelHandle = symbols.function("downlevel", ADDRESS)
    private val beginHandle = symbols.function("begin", JAVA_INT, JAVA_INT)
    private val presentHandle = symbols.function("present", JAVA_INT)
    private val clearHandle = symbols.function("clear", JAVA_INT, JAVA_INT, JAVA_FLOAT, JAVA_FLOAT, JAVA_FLOAT, JAVA_FLOAT)

    override fun lastError(destination: MemorySegment, capacity: Int): Int =
        errorHandle.invokeExact(destination, capacity) as Int

    override fun open(hwnd: Long, debug: Int, limit: Int, profile: MemorySegment, capacity: Int): Int =
        openHandle.invokeExact(hwnd, debug, limit, profile, capacity) as Int

    override fun close(): Int = closeHandle.invokeExact() as Int

    override fun downlevel(result: MemorySegment): Int = downlevelHandle.invokeExact(result) as Int

    override fun begin(width: Int, height: Int): Int = beginHandle.invokeExact(width, height) as Int

    override fun present(vsync: Int): Int = presentHandle.invokeExact(vsync) as Int

    override fun clear(target: Int, flags: Int, redGreen: PanamaFloatPair, blueAlpha: PanamaFloatPair): Int =
        clearHandle.invokeExact(target, flags, redGreen.first, redGreen.second, blueAlpha.first, blueAlpha.second) as Int
}

private class PanamaBufferCalls(symbols: PanamaSymbols) : PanamaBindings.BufferCalls {

    private val bufferHandle = symbols.function("buffer", JAVA_INT, JAVA_INT, JAVA_INT)
    private val writeHandle = symbols.function("write", JAVA_INT, JAVA_INT, ADDRESS, JAVA_INT)
    private val copyHandle = symbols.function("copy", JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT)
    private val readyHandle = symbols.function("ready", JAVA_INT, ADDRESS)
    private val readHandle = symbols.function("read", JAVA_INT, JAVA_INT, ADDRESS, JAVA_INT, JAVA_INT)
    private val releaseHandle = symbols.function("release", JAVA_INT)

    override fun buffer(id: Int, size: Int, flags: Int): Int = bufferHandle.invokeExact(id, size, flags) as Int

    override fun write(id: Int, offset: Int, data: MemorySegment, size: Int): Int =
        writeHandle.invokeExact(id, offset, data, size) as Int

    override fun copy(source: Int, destination: Int, bytes: Int, from: Int, to: Int): Int =
        copyHandle.invokeExact(source, destination, bytes, from, to) as Int

    override fun ready(id: Int, result: MemorySegment): Int = readyHandle.invokeExact(id, result) as Int

    override fun read(id: Int, offset: Int, destination: MemorySegment, capacity: Int, size: Int): Int =
        readHandle.invokeExact(id, offset, destination, capacity, size) as Int

    override fun release(id: Int): Int = releaseHandle.invokeExact(id) as Int
}
