package arc.graphics

import arc.annotations.InternalApi
import org.lwjgl.system.MemoryUtil
import java.nio.ByteBuffer

/**
 * Copy a validated native mapping into a borrowed array. The backend must map exactly [bytes]
 * initialized source bytes, return zero on failure and leave the address valid until [unmap].
 * The address is neither retained nor exposed outside the scoped copy.
 */
@InternalApi
inline fun copyReadbackAddress(
    destination: ByteArray,
    destinationOffset: Int,
    bytes: Int,
    map: () -> Long,
    unmap: () -> Boolean
) {
    if (!hasOutputBytes(destination, destinationOffset, bytes)) return
    val address = map()
    check(address != MemoryUtil.NULL) { "Could not map readback buffer" }
    finishReadMapping(unmap) { MemoryUtil.memCopy(address, destination, destinationOffset, bytes) }
}

internal inline fun copyReadbackView(
    destination: ByteArray,
    destinationOffset: Int,
    bytes: Int,
    map: () -> ByteBuffer?,
    unmap: () -> Boolean
) {
    if (!hasOutputBytes(destination, destinationOffset, bytes)) return
    val view = checkNotNull(map()) { "Could not map readback buffer" }
    finishReadMapping(unmap) { view.get(destination, destinationOffset, bytes) }
}

/** Returns a native byte count only after checking that the source interval is representable. */
@InternalApi
fun checkedReadbackLength(offset: Long, bytes: Int): Long {
    require(offset >= 0L && bytes >= 0 && offset <= Long.MAX_VALUE - bytes) { "Invalid readback source range" }
    return bytes.toLong()
}

@PublishedApi
internal fun hasOutputBytes(destination: ByteArray, destinationOffset: Int, bytes: Int): Boolean {
    require(bytes >= 0 && destinationOffset >= 0 && destinationOffset <= destination.size - bytes) { "Invalid readback destination range" }
    return bytes != 0
}

@PublishedApi
internal inline fun finishReadMapping(unmap: () -> Boolean, copy: () -> Unit) {
    var primary: Throwable? = null
    try {
        copy()
    } catch (failure: Throwable) {
        primary = failure
        throw failure
    } finally {
        if (primary == null) {
            check(unmap()) { "Invalid readback contents" }
        } else {
            try {
                check(unmap()) { "Invalid readback contents" }
            } catch (failure: Throwable) {
                if (primary !== failure) primary.addSuppressed(failure)
            }
        }
    }
}
