package arc.demo.world

import arc.demo.world.chunk.Chunk
import arc.model.Face
import arc.model.Model
import arc.model.cube.Cube
import arc.model.cube.CubeFace
import arc.demo.world.block.Blocks
import de.articdive.jnoise.core.api.functions.Interpolation
import de.articdive.jnoise.generators.noisegen.perlin.PerlinNoiseGenerator

internal class TerrainGenerator {

    private val noise = PerlinNoiseGenerator.newBuilder().setInterpolation(Interpolation.COSINE).build()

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
                    chunk.setBlock(localX, y, localZ, model())
                }
            }
        }
    }

    private fun perlin(x: Double, y: Double): Double {
        val value = noise.evaluateNoise(x, y)

        return (value + 1.0) / 2.0
    }

    fun model() = Model.builder()
        .addCube(
            Cube.builder()
                .setFrom(0f, 0f, 0f)
                .setTo(1f, 1f, 1f)
                .addFace(Face.NORTH, defaultFace())
                .addFace(Face.SOUTH, defaultFace())
                .addFace(Face.WEST, defaultFace())
                .addFace(Face.EAST, defaultFace())
                .addFace(Face.UP, defaultFace())
                .addFace(Face.DOWN, defaultFace())
                .build()
        )
        .setTexture(Blocks.texture)
        .build()

    private fun defaultFace(): CubeFace {
        return CubeFace.builder()
            .setUvMin(0, 0)
            .setUvMax(16, 16)
            .build()
    }
}
