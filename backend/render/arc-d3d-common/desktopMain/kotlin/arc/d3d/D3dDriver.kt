package arc.d3d

import arc.Application
import arc.annotations.InternalApi
import arc.graphics.GraphicsDriver
import arc.util.provider.ObjectProvider
import arc.util.provider.register
import arc.window.Win32SurfaceRequest
import java.util.concurrent.atomic.AtomicLong

@InternalApi
class D3dDriver(override val id: String, private val bridge: D3dBridge) : GraphicsDriver {

    override val surface = Win32SurfaceRequest

    fun loadLibrary() {
        D3dLibraries.load(id)
    }

    override fun register(provider: ObjectProvider) {
        val application = D3dApplication(id, bridge, ::loadLibrary)
        provider.register<Application.Provider>(application, overwrite = false)
    }
}

internal val generations = AtomicLong()
