package arc.d3d11

import arc.d3d.D3dBridge
import arc.d3d.D3dDriver
import arc.graphics.GraphicsDriver

object Direct3D11 : GraphicsDriver by D3dDriver(
    "d3d11",
    selectD3d11Bridge(java.lang.Boolean.getBoolean("arc.d3d11.panama"))
)

internal fun selectD3d11Bridge(panama: Boolean): D3dBridge = if (panama) PanamaBridge else Native
