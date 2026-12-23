@file:Suppress("DuplicatedCode") // This KDoc sample must make sense when displayed on its own.
package arc.sample

import arc.Application
import arc.graphics.DrawerMode
import arc.graphics.buildAndClose
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.util.Color

internal fun drawBufferSample() {
    // Preload the backend, initialize the application and bind a compatible shader first.
    val drawer = Application.find().renderContext.drawer
    val format = VertexFormat.builder()
        .add(VertexFormatElement.POSITION)
        .add(VertexFormatElement.COLOR)
        .build()

    // Three position floats and one packed color per vertex. The writer is closed even if an upload fails.
    val triangle = drawer.begin(DrawerMode.TRIANGLES, format, bufferSize = 12).buildAndClose {
        addVertex(0f, 0.5f, 0f).setColor(Color.BLUE)
        addVertex(-0.5f, -0.5f, 0f).setColor(Color.RED)
        addVertex(0.5f, -0.5f, 0f).setColor(Color.GREEN)
    }
    triangle.use { drawer.draw(it) }
}
