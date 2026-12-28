package arc.d3d11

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

/** Fixed-width Windows x64 ABI. Resolve each handle once before touching the native device. */
internal class PanamaBindings(lookup: SymbolLookup) {

    private val linker = Linker.nativeLinker()
    private val abiHandle = function(lookup, "panama_abi")
    private val errorHandle = function(lookup, "last_error", ADDRESS, JAVA_INT)
    private val openHandle = function(lookup, "open", JAVA_LONG, JAVA_INT, JAVA_INT, ADDRESS, JAVA_INT)
    private val closeHandle = function(lookup, "close")
    private val downlevelHandle = function(lookup, "downlevel", ADDRESS)
    private val beginHandle = function(lookup, "begin", JAVA_INT, JAVA_INT)
    private val presentHandle = function(lookup, "present", JAVA_INT)
    private val clearHandle = function(lookup, "clear", JAVA_INT, JAVA_INT, JAVA_FLOAT, JAVA_FLOAT, JAVA_FLOAT, JAVA_FLOAT)
    private val bufferHandle = function(lookup, "buffer", JAVA_INT, JAVA_INT, JAVA_INT)
    private val writeHandle = function(lookup, "write", JAVA_INT, JAVA_INT, ADDRESS, JAVA_INT)
    private val copyHandle = function(lookup, "copy", JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT)
    private val readyHandle = function(lookup, "ready", JAVA_INT, ADDRESS)
    private val readHandle = function(lookup, "read", JAVA_INT, JAVA_INT, ADDRESS, JAVA_INT, JAVA_INT)
    private val releaseHandle = function(lookup, "release", JAVA_INT)

    init {
        check((abiHandle.invokeExact() as Int) == ABI_VERSION) { "Unsupported Direct3D 11 Panama bridge ABI" }
    }

    private fun function(lookup: SymbolLookup, name: String, vararg parameters: MemoryLayout): MethodHandle {
        val symbol = "arc_d3d11_$name"
        val address = lookup.find(symbol).orElseThrow { IllegalStateException("Missing Direct3D 11 Panama export $symbol") }
        return linker.downcallHandle(address, FunctionDescriptor.of(JAVA_INT, *parameters))
    }

    fun lastError(destination: MemorySegment, capacity: Int): Int = errorHandle.invokeExact(destination, capacity) as Int

    fun open(hwnd: Long, debug: Int, limit: Int, profile: MemorySegment, capacity: Int): Int =
        openHandle.invokeExact(hwnd, debug, limit, profile, capacity) as Int

    fun close(): Int = closeHandle.invokeExact() as Int

    fun downlevel(result: MemorySegment): Int = downlevelHandle.invokeExact(result) as Int

    fun begin(width: Int, height: Int): Int = beginHandle.invokeExact(width, height) as Int

    fun present(vsync: Int): Int = presentHandle.invokeExact(vsync) as Int

    fun clear(target: Int, flags: Int, red: Float, green: Float, blue: Float, alpha: Float): Int =
        clearHandle.invokeExact(target, flags, red, green, blue, alpha) as Int

    fun buffer(id: Int, size: Int, flags: Int): Int = bufferHandle.invokeExact(id, size, flags) as Int

    fun write(id: Int, offset: Int, data: MemorySegment, size: Int): Int =
        writeHandle.invokeExact(id, offset, data, size) as Int

    fun copy(source: Int, destination: Int, bytes: Int, from: Int, to: Int): Int =
        copyHandle.invokeExact(source, destination, bytes, from, to) as Int

    fun ready(id: Int, result: MemorySegment): Int = readyHandle.invokeExact(id, result) as Int

    fun read(id: Int, offset: Int, destination: MemorySegment, capacity: Int, size: Int): Int =
        readHandle.invokeExact(id, offset, destination, capacity, size) as Int

    fun release(id: Int): Int = releaseHandle.invokeExact(id) as Int

    private companion object {

        const val ABI_VERSION = 1
    }
}
