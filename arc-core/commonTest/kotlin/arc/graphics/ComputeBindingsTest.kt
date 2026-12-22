package arc.graphics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

internal class ComputeBindingsTest {

    @Test
    fun keepsOrderedBindingKinds() {
        var retained: ComputeBindings? = null
        val bindings = computeBindings {
            retained = this
            storageBuffer(StorageAccess.READ_WRITE)
            sampledTexture()
            storageImage(StorageAccess.WRITE)
            storageImage(StorageAccess.WRITE)
        }
        assertFailsWith<IllegalStateException> { checkNotNull(retained).sampledTexture() }
        val expected = listOf(
            ComputeBinding(StorageAccess.READ_WRITE),
            ComputeBinding(StorageAccess.READ, sampled = true),
            ComputeBinding(StorageAccess.WRITE, image = true),
            ComputeBinding(StorageAccess.WRITE, image = true)
        )
        assertEquals(expected, bindings)
    }

    @Test
    fun delegatesCreationOnce() {
        val device = Device()
        val shader = "/shaders/kernel"
        assertSame(Pipeline, device.createComputePipeline(shader, words = 4) {
            storageImage(StorageAccess.READ)
            storageBuffer(StorageAccess.WRITE)
        })
        assertEquals(1, device.creations)
        assertEquals(shader, device.source)
        assertEquals(4, device.words)
        assertEquals(listOf(ComputeBinding(StorageAccess.READ, image = true), ComputeBinding(StorageAccess.WRITE)), device.bindings)
    }

    @Test
    fun rejectsBeforeAllocation() {
        val device = Device()
        var retained: ComputeBindings? = null
        val expected = IllegalStateException("Invalid layout")
        val failure = assertFailsWith<IllegalStateException> {
            device.createComputePipeline("kernel") {
                retained = this
                storageBuffer(StorageAccess.WRITE)
                throw expected
            }
        }
        assertSame(expected, failure)
        assertFailsWith<IllegalStateException> { checkNotNull(retained).sampledTexture() }
        for (invalid in listOf(-1, Int.MAX_VALUE)) {
            assertFailsWith<IllegalArgumentException> { device.createComputePipeline("kernel", invalid) { error("Not reached") } }
        }
        assertEquals(0, device.creations)
    }

    @Test
    fun forwardsDeviceRejection() {
        val expected = UnsupportedOperationException("Storage images unavailable")
        val device = Device(expected)
        val failure = assertFailsWith<UnsupportedOperationException> {
            device.createComputePipeline("kernel") { storageImage(StorageAccess.WRITE) }
        }
        assertSame(expected, failure)
        assertEquals(1, device.creations)
        assertEquals(0, device.words)
    }

    private class Device(private val failure: Throwable? = null) : GraphicsDevice {

        var creations = 0
        var source = ""
        var words = 0
        var bindings: List<ComputeBinding> = emptyList()
        override val capabilities get() = error("Unexpected capability query")
        override val statistics get() = error("Unexpected statistics query")

        override fun createComputePipeline(source: String, bindings: List<ComputeBinding>, words: Int): ComputePipeline {
            creations++
            this.source = source
            this.bindings = bindings
            this.words = words
            if (failure != null) throw failure
            return Pipeline
        }

        override fun createBuffer(description: BufferDescription) = error("Unexpected buffer")
        override fun createRgbaTexture(width: Int, height: Int, rgba: ByteArray) = error("Unexpected texture")
        override fun createSampler(sampling: TextureSampling) = error("Unexpected sampler")
        override fun createRenderTarget(width: Int, height: Int, depthStencil: Boolean) = error("Unexpected target")
    }

    private object Pipeline : ComputePipeline {

        override fun dispatch(resources: List<ComputeResource>, groupsX: Int, groupsY: Int, groupsZ: Int, constants: IntArray) {
            error("Unexpected dispatch")
        }
        override fun cleanup() = Unit
    }
}
