package arc.demo.input

import arc.demo.VoxelGame
import arc.input.Binding
import arc.input.KeyCode
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem

object ScreenshotBind : Binding {

    override val id: String = "arc.demo.screenshot"
    override val key: KeyCode = KeyCode.KEY_F2

    override fun onPress(key: KeyCode) {
        val folder = Path("screenshots")
        SystemFileSystem.createDirectories(folder)

        VoxelGame.application.screenshot(folder, "arc-${System.nanoTime()}.png")
    }
}
