package arc.demo.world

import arc.demo.world.block.Blocks
import arc.demo.world.block.VoxelModel
import arc.demo.world.chunk.Chunk
import arc.model.cube
import arc.model.faces
import arc.model.model
import de.articdive.jnoise.core.api.functions.Interpolation
import de.articdive.jnoise.generators.noisegen.perlin.PerlinNoiseGenerator

internal class TerrainGenerator {

    private val noise = PerlinNoiseGenerator.newBuilder().setInterpolation(Interpolation.COSINE).build()

    // Build the terrain tile once. Each cell only takes a translated placement of this template.
    val terrain = VoxelModel.snapshot(model(Blocks.texture) {
        cube {
            setFrom(0f, 0f, 0f)
            setTo(1f, 1f, 1f)
            faces {
                setUvMin(0, 0)
                setUvMax(16, 16)
            }
        }
    })

    fun populate(chunk: Chunk) {
        val scale = 0.05
        val maxHeight = 255

        for (localX in 0 until 16) {
            for (localZ in 0 until 16) {
                val worldX = chunk.x * 16 + localX
                val worldZ = chunk.z * 16 + localZ

                val height = (perlin(worldX * scale, worldZ * scale) * 10).toInt()
                    .coerceIn(1, maxHeight)

                for (y in 0 until height) {
                    chunk.setBlock(localX, y, localZ, terrain)
                }
            }
        }
    }

    private fun perlin(x: Double, y: Double): Double {
        val value = noise.evaluateNoise(x, y)

        return (value + 1.0) / 2.0
    }
}
