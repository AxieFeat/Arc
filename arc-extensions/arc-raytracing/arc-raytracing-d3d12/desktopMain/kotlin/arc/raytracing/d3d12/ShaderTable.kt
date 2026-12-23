package arc.raytracing.d3d12

import arc.raytracing.RayTracingShaderTable

internal object ShaderTable : RayTracingShaderTable {

    override val stride = 64
    override val alignment = 64
}
