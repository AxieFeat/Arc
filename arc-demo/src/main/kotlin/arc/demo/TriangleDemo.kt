package arc.demo

import arc.Application
import arc.ArcObjectProvider
import arc.asset.asRuntimeAsset
import arc.gles.OpenGLES
import arc.graphics.DrawBuffer
import arc.graphics.DrawerMode
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.shader.ShaderInstance
import arc.util.Color

fun main() {
    // Bootstrap the implementations
    ArcObjectProvider.install()
    ArcObjectProvider.bootstrap()

    OpenGLES.preload()
    runTriangle()
}

internal fun runTriangle() {
    val application = Application.find()
    application.init()
    try {
        var remaining = System.getProperty("arc.demo.frames")?.toInt()
        if (remaining != null) {
            require(remaining > 0) { "Frame count must be positive" }
            application.window.isHidden = true
        }

        val context = application.renderContext
        getShaderInstance().use { shader ->
            shader.compileShaders()
            createBuffer(application).use { buffer ->
                while (!application.window.shouldClose() && remaining != 0) {
                    context.beginFrame()
                    try {
                        shader.bind()
                        context.drawer.draw(buffer)
                        shader.unbind()
                    } finally {
                        context.endFrame()
                    }
                    remaining = remaining?.minus(1)
                }
            }
        }
    } finally {
        application.close()
    }
}

private fun getShaderInstance(): ShaderInstance {
    val vertexShader = """
        #version 300 es

        precision highp float;

        in vec3 Position;
        in vec4 Color;

        out vec4 vertexColor;

        void main()
        {
            gl_Position = vec4(Position, 1.0);

            vertexColor = Color;
        }
        """.trimIndent().asRuntimeAsset()

    val fragmentShader = """
        #version 300 es

        precision highp float;

        in vec4 vertexColor;
        out vec4 FragColor;

        void main()
        {
            FragColor = vertexColor;
        }
        """.trimIndent().asRuntimeAsset()

    return ShaderInstance.of(
        vertexShader,
        fragmentShader
    )
}

private fun createBuffer(application: Application): VertexBuffer {
    val buffer: DrawBuffer = application.renderContext.drawer.begin(
        DrawerMode.TRIANGLES,
        VertexFormat.builder()
            .add(VertexFormatElement.POSITION)
            .add(VertexFormatElement.COLOR)
            .build()
    )

    return buffer.use {
        it.addVertex(0f, 0.5f, 0f).setColor(Color.BLUE)
        it.addVertex(-0.5f, -0.5f, 0f).setColor(Color.RED)
        it.addVertex(0.5f, -0.5f, 0f).setColor(Color.GREEN)

        it.build()
    }
}

