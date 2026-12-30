package arc.d3d12

import arc.d3d.D3dDriver
import java.io.OutputStream
import java.lang.foreign.Arena
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout
import java.lang.invoke.MethodHandles
import java.lang.invoke.MethodType
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.HexFormat
import java.util.Optional

/**
 * Synthetic C callback with the actual FFM descriptor; it validates bytes without opening a device.
 * The resource digest is used separately by the real loaded-DLL no-owner test.
 */
internal object UploadBindingFixture {

    const val SOURCE_BYTES = 12
    const val SLICE_START = 3
    const val SLICE_BYTES = 5
    const val DESTINATION = 7
    const val VALID_BUFFER = 21
    const val INVALID_BUFFER = 22
    const val FAILED_BUFFER = 23
    const val UNKNOWN_BUFFER = 24
    const val UNTERMINATED_BUFFER = 25
    const val INVALID_STATUS = 1
    const val FAILED_STATUS = 2
    const val UNKNOWN_STATUS = 19
    const val INVALID_MESSAGE = "Invalid test upload"
    const val FAILED_MESSAGE = "Failed test upload"
    const val NO_OWNER = "No active Direct3D device on this thread"
    const val INVALID_ARGUMENTS = "Invalid D3D12 upload arguments"
    const val DLL = "/windows-x64/arc-d3d12.dll"
    const val MARKER = "D3D12_PANAMA_UPLOAD_LOADED_RESOURCE_SHA256"

    fun withBinding(verify: (UploadBinding) -> Unit) {
        Arena.ofConfined().use { arena ->
            val method = MethodHandles.lookup().findStatic(
                UploadBindingFixture::class.java,
                "probe",
                MethodType.methodType(
                    Integer.TYPE, Integer.TYPE, Integer.TYPE, MemorySegment::class.java,
                    Integer.TYPE, MemorySegment::class.java, Integer.TYPE
                )
            )
            val address = Linker.nativeLinker().upcallStub(method, UploadBinding.DESCRIPTOR, arena)
            verify(UploadBinding(lookup(address)))
        }
    }

    fun lookup(address: MemorySegment?): SymbolLookup = SymbolLookup { name ->
        if (name == UploadBinding.SYMBOL) Optional.ofNullable(address) else Optional.empty()
    }

    fun actualDigest(): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val resource = checkNotNull(D3dDriver::class.java.getResourceAsStream(DLL))
        DigestInputStream(resource, digest).use { it.transferTo(OutputStream.nullOutputStream()) }

        return HexFormat.of().formatHex(digest.digest())
    }

    @JvmStatic
    @Suppress("LongParameterList") // Exact six-argument C ABI and FFM upcall descriptor, not a Kotlin packet.
    fun probe(id: Int, offset: Int, data: MemorySegment, size: Int, error: MemorySegment, capacity: Int): Int {
        if (data.address() == 0L || size <= 0) return INVALID_STATUS
        if (error.address() == 0L || capacity != UploadBinding.ERROR_CAPACITY) return INVALID_STATUS
        val destination = error.reinterpret(capacity.toLong())
        return when (id) {
            VALID_BUFFER -> {
                if (size != SLICE_BYTES) return INVALID_STATUS
                val expected = ByteArray(SLICE_BYTES) { (SLICE_START + it).toByte() }
                val input = data.reinterpret(size.toLong()).toArray(ValueLayout.JAVA_BYTE)
                if (offset == DESTINATION && input.contentEquals(expected)) 0 else INVALID_STATUS
            }

            INVALID_BUFFER -> {
                destination.setString(0, INVALID_MESSAGE)
                INVALID_STATUS
            }

            FAILED_BUFFER -> {
                destination.setString(0, FAILED_MESSAGE)
                FAILED_STATUS
            }

            UNTERMINATED_BUFFER -> {
                destination.fill('x'.code.toByte())
                FAILED_STATUS
            }

            else -> {
                UNKNOWN_STATUS
            }
        }
    }
}
