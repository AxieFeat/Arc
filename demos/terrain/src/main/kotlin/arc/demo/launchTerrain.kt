package arc.demo

import arc.demo.screen.TerrainScreen

fun main() {
    launchVoxel {
        TerrainScreen.also { terrain ->
            if (java.lang.Boolean.getBoolean("arc.demo.boundary")) terrain.verifyBoundary()
            if (java.lang.Boolean.getBoolean("arc.demo.profileGeneration")) terrain.profileGeneration()
        }
    }
}
