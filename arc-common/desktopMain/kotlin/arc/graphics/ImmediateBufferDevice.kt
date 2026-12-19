package arc.graphics

/**
 * Entry points for native buffer objects and synchronization.
 */
abstract class ImmediateBufferDevice(context: RenderContext) : AbstractGraphicsDevice(context) {

    protected abstract val transfers: ImmediateTransfers
    protected abstract fun createStorage(): Int
    protected abstract fun deleteStorage(id: Int)
    protected abstract fun fence(): Long
    protected abstract fun await(fence: Long, block: Boolean): Boolean
    protected abstract fun deleteFence(fence: Long)
}
