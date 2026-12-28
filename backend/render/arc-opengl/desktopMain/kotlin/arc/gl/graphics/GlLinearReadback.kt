package arc.gl.graphics

import arc.graphics.LinearReadback
import arc.graphics.LinearReadback.Clamp

internal class GlLinearReadback(
    override val samples: FloatArray,
    override val clampBefore: Clamp,
    override val clampDuring: Clamp,
    override val clampAfter: Clamp,
    override val isPackRestored: Boolean,
) : LinearReadback
