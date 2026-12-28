package arc.d3d12

import arc.d3d.D3dDriver
import arc.d3d.DxrBridge
import java.lang.foreign.SymbolLookup

/** Only pending readback queries change route. Native still owns the device and all resource operations. */
internal object ReadyBridge : DxrBridge by Native {

    private val binding by lazy {
        check(javaClass.classLoader === D3dDriver::class.java.classLoader) { "D3D12 JNI and Panama must share the same class loader" }
        ReadyBinding(SymbolLookup.loaderLookup())
    }

    override fun ready(id: Int): Boolean {
        check(!Thread.currentThread().isVirtual) { "D3D12 readiness requires a platform render thread" }
        return binding.ready(id)
    }
}
