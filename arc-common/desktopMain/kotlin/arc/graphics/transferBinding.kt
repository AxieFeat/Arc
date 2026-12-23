package arc.graphics

import arc.annotations.InternalApi
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil.memGetInt

/**
 * Read the actual host's current transfer binding into one zero-initialized, stack-owned integer.
 * [query] writes one native integer and must not retain its address after returning.
 */
@InternalApi
inline fun queryTransferBinding(query: (Long) -> Unit): Int = MemoryStack.stackPush().use { stack ->
    val address = stack.ncalloc(Int.SIZE_BYTES, 1, Int.SIZE_BYTES)
    query(address)
    memGetInt(address)
}
