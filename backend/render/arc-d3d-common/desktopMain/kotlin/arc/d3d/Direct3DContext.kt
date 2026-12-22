package arc.d3d

import arc.graphics.RenderContext
import arc.shader.ShaderInstance

/**
 * A program package contains HLSL for Direct3D 11 and precompiled DXIL for Direct3D 12.
 *
 * A mesh can use two per-vertex streams or one vertex stream plus one instance stream. Both drivers support
 * triangle lists, triangle strips, line lists and line strips. Convert triangle fans to indexed triangle lists before drawing.
 * All depth comparisons are available. Full typed raster and blend state is not advertised.
 */
interface Direct3DContext : RenderContext {

    /**
     * Byte offsets in b0 are expressed in 32-bit words.
     *
     * @param owner Class used to locate the packaged shader.
     * @param resource Path of the packaged shader.
     * @param constants Constant layout of the Direct3D program.
     *
     * @return Compiled shader instance for this Direct3D context.
     */
    fun program(owner: Class<*>, resource: String, constants: Map<String, Int>): ShaderInstance

    /**
     * Reopen the current HWND, invalidating all resources from the previous device.
     */
    fun recreateDevice()
}
