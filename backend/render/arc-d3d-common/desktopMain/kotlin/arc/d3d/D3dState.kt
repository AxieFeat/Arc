package arc.d3d

import arc.graphics.CullMode
import arc.graphics.DepthState
import arc.graphics.PixelRect

@Suppress("DataClassShouldBeImmutable") // Mutable state is copied once per pass.
internal data class D3dState(
    var target: D3dTarget? = null,
    var shader: D3dShader? = null,
    var texture: D3dTexture? = null,
    var sampler: D3dSampler? = null,
    var viewport: PixelRect? = null,
    var scissor: PixelRect? = null,
    var depth: DepthState = DepthState(writeEnabled = true),
    var blend: Boolean = false,
    var cull: CullMode = CullMode.NONE,
    var mask: Int = 15,
    var red: Float = 0f,
    var green: Float = 0f,
    var blue: Float = 0f,
    var alpha: Float = 0f
)
