package arc.samples

import arc.graphics.StageCapabilities
import arc.graphics.SurfaceData
import arc.graphics.SurfaceStages
import kotlin.test.Test
import kotlin.test.assertFailsWith

class SurfaceStagesTest {

    @Test
    fun rejectsMixedStages() {
        val ordinary = SurfaceStages("frag", vertex = "vert")
        assertFailsWith<IllegalArgumentException> { ordinary.copy(control = "control") }
        assertFailsWith<IllegalArgumentException> { ordinary.copy(evaluation = "eval") }
        assertFailsWith<IllegalArgumentException> { ordinary.copy(task = "task", mesh = "mesh") }
        assertFailsWith<IllegalArgumentException> { SurfaceStages("frag", mesh = "mesh") }
        assertFailsWith<IllegalArgumentException> { SurfaceStages("frag", task = "task", mesh = "mesh", geometry = "geom") }
    }

    @Test
    fun disabledStagesAreUnavailable() {
        val base = StageCapabilities(procedural = true)
        val ordinary = SurfaceStages("frag", vertex = "vert")
        ordinary.validate(base)
        assertFailsWith<IllegalArgumentException> { ordinary.validate(StageCapabilities()) }
        assertFailsWith<IllegalArgumentException> { ordinary.copy(geometry = "geom").validate(base) }
        assertFailsWith<IllegalArgumentException> { SurfaceStages("frag", task = "task", mesh = "mesh").validate(base) }
        assertFailsWith<IllegalArgumentException> { SurfaceData("compute", 1, 1, listOf(intArrayOf())) }
        val table = listOf(intArrayOf(1))
        assertFailsWith<IllegalArgumentException> { SurfaceData("compute", 1, 1, table, parameterWords = -1) }
        assertFailsWith<IllegalArgumentException> { SurfaceData("compute", 1, 1, table, parameterWords = Int.MAX_VALUE) }
    }
}
