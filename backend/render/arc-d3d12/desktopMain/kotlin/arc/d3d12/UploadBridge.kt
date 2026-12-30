package arc.d3d12

import arc.d3d.D3dDriver
import arc.d3d.DxrBridge
import java.lang.foreign.SymbolLookup
import java.lang.ref.Reference
import java.nio.ByteBuffer

/**
 * Replaces only the synchronous CPU upload; every other operation uses the previously selected bridge.
 * Native still owns the device and fence-retained GPU upload storage.
 */
internal class UploadBridge(bridge: DxrBridge) : DxrBridge by bridge {

    private val binding by lazy {
        check(javaClass.classLoader === D3dDriver::class.java.classLoader) {
            "D3D12 JNI and Panama must share the same class loader"
        }
        UploadBinding(SymbolLookup.loaderLookup())
    }

    override fun write(id: Int, offset: Int, data: ByteBuffer) {
        check(!Thread.currentThread().isVirtual) { "D3D12 upload requires a platform render thread" }
        val segment = uploadSegment(offset, data)
        try {
            binding.write(id, offset, segment)
        } finally {
            // Device::write has copied CPU bytes into its own mapped upload page before returning.
            Reference.reachabilityFence(data)
        }
    }
}
