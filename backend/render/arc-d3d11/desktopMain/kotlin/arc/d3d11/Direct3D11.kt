package arc.d3d11

import arc.d3d.D3dDriver
import arc.graphics.GraphicsDriver

object Direct3D11 : GraphicsDriver by D3dDriver("d3d11", Native)
