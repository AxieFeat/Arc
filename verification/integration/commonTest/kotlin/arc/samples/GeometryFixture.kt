package arc.samples

import arc.ArcObjectProvider
import arc.graphics.AbstractGraphicsBuffer
import arc.graphics.AbstractGraphicsDevice
import arc.graphics.BufferDescription
import arc.graphics.GeometryCapabilities
import arc.graphics.RenderCapabilities
import arc.graphics.TextureSampling
import com.ditchoom.buffer.PlatformBuffer
import kotlin.test.BeforeTest

@Suppress("MagicNumber") // Literal test vectors make the expected values explicit.
internal abstract class GeometryFixture {

    protected val context = Context()
    protected val device = context.device

    @BeforeTest
    fun bootstrap() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
    }

    protected class Context : TestRenderContext() {

        var limits = GeometryCapabilities(4096, 2, 8, 128, 127, indexed = true, instancing = true)
            set(value) {
                field = value
                capabilities = RenderCapabilities(geometry = value)
            }
        override var capabilities = RenderCapabilities(geometry = limits)
            private set
        override val device = Device(this)
    }

    protected class Device(context: Context) : AbstractGraphicsDevice(context) {

        var commands = 0

        override fun allocate(description: BufferDescription): Memory {
            commands++
            return Memory(this, description)
        }

        override fun allocateTexture(width: Int, height: Int, rgba: ByteArray) = error("Unexpected texture")
        override fun allocateTarget(description: arc.graphics.Attachment) = error("Unexpected target")
        override fun allocateSampler(sampling: TextureSampling) = error("Unexpected sampler")
    }

    protected class Memory(private val owner: Device, description: BufferDescription) : AbstractGraphicsBuffer(owner, description) {

        val data = ByteArray(size.toInt())
        override val isReady = true

        override fun upload(data: PlatformBuffer, offset: Int, bytes: Int) {
            owner.commands++
            val position = data.position()
            data.readByteArray(bytes).copyInto(this.data, offset)
            data.position(position)
        }

        override fun transfer(destination: AbstractGraphicsBuffer, bytes: Long, sourceOffset: Long, destinationOffset: Long) {
            error("Unexpected transfer")
        }

        override fun download(offset: Int, bytes: Int) = error("Unexpected readback")
        override fun destroy() = Unit
    }
}
