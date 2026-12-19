package arc.graphics

import arc.texture.Texture
import arc.util.pattern.Cleanable

/** A storage binding for a dispatch. */
sealed interface ComputeResource

/** Range accessible to the kernel at the binding's index. */
class StorageBuffer(
    /** Byte interval with [BufferUsage.STORAGE]. */
    val range: BufferRange
) : ComputeResource {

    init {
        require(BufferUsage.STORAGE in range.buffer.usage && range.size > 0)
    }
}

/** A texture sampled by a kernel. The sampler is borrowed for this dispatch. */
class SampledImage(
    /** Read-only color or depth view. */
    val texture: Texture,
    /** Explicit sampling state. Depth views require nearest sampling. */
    val sampler: TextureSampler
) : ComputeResource

/** A writable two-dimensional RGBA8 image, also usable as a texture after dispatch. */
interface StorageImage : ComputeResource, Texture

/** Direction of resource access in a compute invocation. */
enum class StorageAccess {

    /** Read previously initialized data. */
    READ,

    /** Fully initialize the supplied range. */
    WRITE,

    /** Modify previously initialized data. */
    READ_WRITE
}

/** One binding, in descriptor order. */
data class ComputeBinding(
    /** Direction of access. */
    val access: StorageAccess,
    /** Select a storage image instead of a buffer. */
    val image: Boolean = false,
    /** Read from a sampled texture with a sampler instead of storage. */
    val sampled: Boolean = false
) {

    init {
        require(!sampled || !image && access == StorageAccess.READ)
    }
}

/** A compiled kernel. Dispatch records dependencies in the current frame. */
interface ComputePipeline : Cleanable, ContextResource {

    /** Bind resources and constants for this dispatch only. A zero group count records no work. */
    fun dispatch(
        resources: List<ComputeResource>,
        groupsX: Int,
        groupsY: Int = 1,
        groupsZ: Int = 1,
        constants: IntArray = intArrayOf()
    )
}
