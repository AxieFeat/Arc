package arc.renderer

import korlibs.math.geom.Matrix4

data class RenderFrame(val camera: Matrix4, val width: Int, val height: Int)
