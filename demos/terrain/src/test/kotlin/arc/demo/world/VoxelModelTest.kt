package arc.demo.world

import arc.ArcObjectProvider
import arc.demo.world.block.VoxelModel
import arc.demo.world.block.placedAt
import arc.model.Face
import arc.model.Model
import arc.model.SimpleModelFactories
import arc.model.cube
import arc.model.faces
import arc.model.model
import arc.model.texture.ModelTexture
import korlibs.math.geom.Vector3F
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame

class VoxelModelTest {

    @BeforeTest
    fun bootstrap() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
        SimpleModelFactories.bootstrap(ArcObjectProvider)
    }

    private fun tile() = model(ModelTexture.builder().setImage("tile").build()) {
        cube {
            setTo(1f, 1f, 1f)
            faces { setUvMax(16, 16) }
        }
    }

    @Test
    fun fullSectionUsesOneModelSnapshotUntilACellIsEdited() {
        var copies = 0
        val original = tile()
        val template = VoxelModel.snapshot(CountingModel(original) { copies++ })
        val cells = Array(16 * 16 * 16) { index ->
            template.placedAt((index and 15) - 16, index shr 8, index shr 4 and 15) as VoxelModel
        }

        original.translate(7f, 11f, -3f)
        repeat(2) {
            for ((index, cell) in cells.withIndex()) {
                assertSame(template.geometry, cell.geometry)
                assertEquals(6, cell.geometry.cubes.single().faces.size)
                assertEquals(((index and 15) - 16).toFloat(), cell.offsetX)
                assertEquals((index shr 8).toFloat(), cell.offsetY)
                assertEquals((index shr 4 and 15).toFloat(), cell.offsetZ)
            }
        }
        assertEquals(1, copies)
        assertEquals(Vector3F.ZERO, template.geometry.cubes.single().from)

        val west = cells.first()
        west.cubes.single().removeFaceIf { it.key == Face.WEST }
        assertEquals(2, copies)
        assertNotSame(cells[1].geometry, west.geometry)
        assertEquals(Vector3F(-16f, 0f, 0f), west.cubes.single().from)
        assertEquals(0f, west.offsetX)
        assertEquals(5, west.geometry.cubes.single().faces.size)
        assertEquals(6, cells[1].geometry.cubes.single().faces.size)
        assertEquals(2, copies)
    }

    @Test
    fun customPlacementsAndEditedCopiesDoNotMoveTheirSource() {
        val original = tile()
        val west = original.placedAt(-16, 31, 8)
        val east = original.placedAt(16, -1, -8)
        assertEquals(Vector3F.ZERO, original.cubes.single().from)
        assertEquals(Vector3F(-16f, 31f, 8f), west.cubes.single().from)
        assertEquals(Vector3F(16f, -1f, -8f), east.cubes.single().from)

        val cell = VoxelModel.snapshot(original).placedAt(2, 3, 4)
        val edited = cell.cubes.single()
        edited.translate(1f, -1f, 0f)
        val duplicate = cell.copy()
        cell.translate(-3f, 1f, 3f)
        assertEquals(Vector3F(0f, 3f, 7f), edited.from)
        assertEquals(Vector3F(3f, 2f, 4f), duplicate.cubes.single().from)
    }

    private class CountingModel(private val original: Model, private val count: () -> Unit) : Model by original {

        override fun copy(): Model {
            count()
            return CountingModel(original.copy(), count)
        }
    }
}
