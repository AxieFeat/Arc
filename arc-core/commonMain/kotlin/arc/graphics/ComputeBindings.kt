package arc.graphics

/**
 * Declares compute resource slots in shader binding order. Each call appends exactly one slot;
 * at dispatch time pass its [ComputeResource] at the same index. The receiver is valid only
 * during [computeBindings] or the corresponding [GraphicsDevice.createComputePipeline] block.
 */
class ComputeBindings internal constructor(bindings: MutableList<ComputeBinding>) {

    private var target: MutableList<ComputeBinding>? = bindings

    /**
     * Declare a [StorageBuffer] slot.
     *
     * @param access Whether the kernel reads, writes or updates the buffer.
     */
    fun storageBuffer(access: StorageAccess) {
        append(ComputeBinding(access))
    }

    /**
     * Declare a [StorageImage] slot without a sampler.
     *
     * @param access Whether the kernel reads, writes or updates the image.
     */
    fun storageImage(access: StorageAccess) {
        append(ComputeBinding(access, image = true))
    }

    /**
     * Declare a read-only [SampledImage] slot. At dispatch, supply both texture and sampler.
     */
    fun sampledTexture() {
        append(ComputeBinding(StorageAccess.READ, sampled = true))
    }

    internal fun finish() {
        target = null
    }

    private fun append(binding: ComputeBinding) {
        checkNotNull(target) { "Compute binding declaration has finished" }.add(binding)
    }
}

/**
 * Build a reusable, read-only binding layout without creating a GPU resource. Declaration order
 * and repeated slots are preserved. No binding may be added after [configure] returns or throws.
 * Device-specific limits and supported binding kinds are checked by the selected backend.
 *
 * @param configure Ordered declarations for a compute shader.
 * @return Immutable descriptor list ready to pass to [GraphicsDevice.createComputePipeline].
 */
fun computeBindings(configure: ComputeBindings.() -> Unit): List<ComputeBinding> = buildList {
    val declarations = ComputeBindings(this)
    try {
        declarations.configure()
    } finally {
        declarations.finish()
    }
}
