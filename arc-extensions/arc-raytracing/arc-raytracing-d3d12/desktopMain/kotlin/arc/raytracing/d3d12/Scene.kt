package arc.raytracing.d3d12

import arc.raytracing.RayScene
import arc.raytracing.RayTracingGeometry

internal class Scene(val owner: DxrDevice) : RayScene(owner.capabilities.maxInstances) {

    val structure = Structure(owner, true)

    override fun revision(geometry: RayTracingGeometry): Long {
        require(geometry is Geometry && geometry.owner === owner && geometry.revision > 0) { "Foreign or closed geometry" }
        return geometry.revision
    }

    @Suppress("MagicNumber") // Instance records must match the DXR descriptor layout.
    override fun record(refit: Boolean) {
        val words = IntArray(instances.size * 14)
        var offset = 0
        for (instance in instances) {
            revision(instance.geometry)
            with(instance.transform) {
                words[offset++] = v00.toBits()
                words[offset++] = v01.toBits()
                words[offset++] = v02.toBits()
                words[offset++] = v03.toBits()
                words[offset++] = v10.toBits()
                words[offset++] = v11.toBits()
                words[offset++] = v12.toBits()
                words[offset++] = v13.toBits()
                words[offset++] = v20.toBits()
                words[offset++] = v21.toBits()
                words[offset++] = v22.toBits()
                words[offset++] = v23.toBits()
            }
            words[offset++] = instance.id or (instance.mask shl 24)
            words[offset++] = (instance.geometry as Geometry).structure.id
        }
        structure.build(words, refit)
    }

    override fun destroy() = structure.release(this)
}
