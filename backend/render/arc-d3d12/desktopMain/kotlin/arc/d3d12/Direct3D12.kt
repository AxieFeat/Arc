package arc.d3d12

import arc.d3d.D3dDriver
import arc.d3d.DxrBridge
import arc.graphics.GraphicsDriver

object Direct3D12 : GraphicsDriver by D3dDriver(
    "d3d12",
    selectD3d12Bridge(java.lang.Boolean.getBoolean("arc.d3d12.panama.ready"))
)

internal fun selectD3d12Bridge(panamaReady: Boolean): DxrBridge = if (panamaReady) ReadyBridge else Native
