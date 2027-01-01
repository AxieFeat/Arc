package arc.d3d11

import arc.d3d.D3dBridge
import arc.d3d.D3dDriver
import java.lang.foreign.Arena
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.ref.Reference
import java.nio.ByteBuffer

/**
 * Explicit transition profile: the native device and retained JNI operations share the same DLL/TLS.
 * Every native call runs on a platform render thread; failure never retries through JNI.
 */
internal object PanamaBridge : D3dBridge {

    private const val MAX_GROUPS = 65535
    private const val SLOT_WORDS = 3
    private const val MAX_SLOTS = 8
    private const val MAX_CONSTANT_WORDS = 48
    private const val SUCCESS = 0
    private const val FAILURE = 1
    private const val ERROR_CAPACITY = 1024
    private const val PROFILE_CAPACITY = 1024

    private val bindings by lazy {
        check(PanamaBindings::class.java.classLoader === D3dDriver::class.java.classLoader) {
            "Direct3D 11 Panama requires the bridge and driver in the same class loader"
        }
        // D3dDriver has already loaded the selected packaged Windows x64 DLL.
        PanamaBindings(SymbolLookup.loaderLookup())
    }

    private fun checkThread() {
        check(!Thread.currentThread().isVirtual) { "Direct3D 11 Panama requires a platform render thread" }
    }

    private fun requireSuccess(status: Int) {
        if (status == SUCCESS) return
        check(status == FAILURE) { "Unexpected Direct3D 11 Panama status $status" }
        Arena.ofConfined().use { arena ->
            val diagnostic = arena.allocate(ERROR_CAPACITY.toLong())
            check(bindings.device.lastError(diagnostic, ERROR_CAPACITY) == SUCCESS) { "Direct3D 11 Panama diagnostic unavailable" }
            error(diagnostic.getString(0))
        }
    }

    /** Borrow one confined output word for the call and accept only an explicit zero or one on success. */
    internal inline fun readFlag(operation: (MemorySegment) -> Int): Boolean {
        Arena.ofConfined().use { arena ->
            val value = arena.allocate(JAVA_INT)
            // Zero is a valid result. Set every byte so a missing or partial write cannot look like false.
            value.set(JAVA_INT, 0, -1)
            requireSuccess(operation(value))
            return when (value.get(JAVA_INT, 0)) {
                0 -> false
                1 -> true
                else -> error("Invalid or unwritten Direct3D 11 Panama boolean")
            }
        }
    }

    override fun open(hwnd: Long, debug: Boolean): String {
        checkThread()
        val limit = featureLevelLimit()
        Arena.ofConfined().use { arena ->
            val profile = arena.allocate(PROFILE_CAPACITY.toLong())
            requireSuccess(bindings.device.open(hwnd, if (debug) 1 else 0, limit, profile, PROFILE_CAPACITY))
            return try {
                profile.getString(0)
            } catch (failure: Throwable) {
                runCatching { close() }.onFailure(failure::addSuppressed)
                throw failure
            }
        }
    }

    override fun downlevel(): Boolean {
        checkThread()
        return readFlag(bindings.device::downlevel)
    }

    override fun close() {
        checkThread()
        requireSuccess(bindings.device.close())
    }

    override fun begin(width: Int, height: Int) {
        checkThread()
        requireSuccess(bindings.device.begin(width, height))
    }

    override fun present(vsync: Boolean) {
        checkThread()
        requireSuccess(bindings.device.present(if (vsync) 1 else 0))
    }

    override fun clear(target: Int, flags: Int, red: Float, green: Float, blue: Float, alpha: Float) {
        checkThread()
        requireSuccess(bindings.device.clear(target, flags, PanamaFloatPair.of(red, green), PanamaFloatPair.of(blue, alpha)))
    }

    override fun buffer(id: Int, size: Int, flags: Int) {
        checkThread()
        requireSuccess(bindings.buffers.buffer(id, size, flags))
    }

    override fun write(id: Int, offset: Int, data: ByteBuffer) {
        checkThread()
        // Match JNI GetDirectBufferCapacity, not remaining(): Arc's upload code passes bounded slices.
        val segment = directUploadSegment(data)
        try {
            requireSuccess(bindings.buffers.write(id, offset, segment, data.capacity()))
        } finally {
            // UpdateSubresource borrows CPU data only for this synchronous downcall.
            Reference.reachabilityFence(data)
        }
    }

    override fun copy(source: Int, destination: Int, bytes: Int, from: Int, to: Int) {
        checkThread()
        requireSuccess(bindings.buffers.copy(source, destination, bytes, from, to))
    }

    override fun ready(id: Int): Boolean {
        checkThread()
        return readFlag { result -> bindings.buffers.ready(id, result) }
    }

    override fun read(id: Int, offset: Int, size: Int): ByteArray {
        checkThread()
        check(offset >= 0 && size >= 0) { "Invalid readback range" }
        val destination = ByteArray(size)
        readNative(id, offset, destination, 0, size)
        return destination
    }

    override fun readInto(id: Int, offset: Int, destination: ByteArray, destinationOffset: Int, size: Int) {
        checkThread()
        check(offset >= 0 && size >= 0 && destinationOffset >= 0 && destinationOffset <= destination.size - size) {
            "Invalid destination or source range"
        }
        // As in the original JNI readInto, size zero is a validated no-op.
        if (size == 0) return
        readNative(id, offset, destination, destinationOffset, size)
    }

    private fun readNative(id: Int, offset: Int, destination: ByteArray, destinationOffset: Int, size: Int) {
        Arena.ofConfined().use { arena ->
            val output = if (size == 0) MemorySegment.NULL else arena.allocate(size.toLong())
            requireSuccess(bindings.buffers.read(id, offset, output, size, size))
            if (size != 0) MemorySegment.copy(output, 0, MemorySegment.ofArray(destination), destinationOffset.toLong(), size.toLong())
        }
    }

    override fun dispatch(id: Int, groups: IntArray, bindings: IntArray, constants: IntArray) {
        checkThread()
        check(groups.size == 3 && groups.all { it in 1..MAX_GROUPS }) { "Invalid dispatch groups" }
        check(bindings.size in SLOT_WORDS..MAX_SLOTS * SLOT_WORDS && bindings.size % SLOT_WORDS == 0) { "Invalid dispatch bindings" }
        check(constants.size <= MAX_CONSTANT_WORDS) { "Invalid dispatch constants" }
        requireSuccess(this.bindings.dispatch(id, groups, bindings, constants))
    }

    override fun release(id: Int) {
        checkThread()
        requireSuccess(bindings.buffers.release(id))
    }

    // These packet/resource calls deliberately remain JNI in the first profile.
    override fun capture(): ByteArray {
        checkThread()
        return Native.capture()
    }

    override fun program(id: Int, vertex: ByteArray, pixel: ByteArray) {
        checkThread()
        Native.program(id, vertex, pixel)
    }

    override fun texture(id: Int, width: Int, height: Int, depth: Boolean, pixels: ByteArray?) {
        checkThread()
        Native.texture(id, width, height, depth, pixels)
    }

    override fun draw(command: IntArray, layout: IntArray, constants: FloatArray) {
        checkThread()
        Native.draw(command, layout, constants)
    }

    override fun kernel(id: Int, code: ByteArray) {
        checkThread()
        Native.kernel(id, code)
    }
}
