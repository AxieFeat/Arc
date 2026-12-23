package arc.samples

import arc.Application
import arc.graphics.vertex.Mesh
import arc.renderer.ForwardRenderer
import arc.renderer.Material

internal fun verifyProfile(application: Application, frame: ControlFrame) {
    val context = application.renderContext
    val scene = CameraScene(application.window.width, application.window.height)
    val recording = CameraScenario.record(scene)
    val position = scene.camera.position
    scene.replay(recording)
    check(position == scene.camera.position && recording.any { it.actions.captured })

    ForwardRenderer(context).use { renderer ->
        frame.createVertices(context.drawer).use { stream ->
            Material.unlit().use { material ->
                context.beginFrame()
                try {
                    renderer.render { draw(Mesh(stream), material) }
                    check(renderer.statistics.draws == 1)
                } finally {
                    context.endFrame()
                }
            }
        }
    }
}
