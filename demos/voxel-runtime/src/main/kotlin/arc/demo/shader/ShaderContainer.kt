package arc.demo.shader

import arc.asset.asFileAsset
import arc.demo.VoxelGame
import arc.files.classpath
import arc.shader.ShaderPackage
import arc.shader.ShaderInstance
import arc.shader.ShaderSettings

object ShaderContainer {

    @JvmField
    val positionTex = load("position_tex")

    @JvmField
    val positionTexColor = load("position_tex_color")

    @JvmField
    val positionColor = load("position_color")

    @JvmField
    val blitScreen = load("blit_screen")

    @JvmField
    val blitPositionColor = load("blit_position_color")

    @JvmField
    val sky = load("sky")

    private fun load(name: String): ShaderInstance {
        val path = "/arc/shaders/$name.arc.shaders"
        val stream = checkNotNull(javaClass.getResourceAsStream(path)) { "Missing $path" }
        val shader = ShaderPackage.read(stream)
        val settings = ShaderSettings.of(classpath("arc/shader/$name/$name.json").asFileAsset())
        return shader.create(VoxelGame.application.backend.name == "opengles", settings = settings).also {
            it.addProvider(DefaultUniformProvider)
        }
    }
}
