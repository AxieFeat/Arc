package arc.renderer

import arc.graphics.vertex.Mesh
import korlibs.math.geom.Matrix4

data class Renderable(val mesh: Mesh, val material: Material, val transform: Matrix4 = Matrix4.IDENTITY)
