package arc.d3d12

import arc.d3d.D3dDriver
import arc.graphics.GraphicsDriver

object Direct3D12 : GraphicsDriver by D3dDriver("d3d12", Native)
