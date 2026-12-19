package arc.samples

import android.view.Surface
import arc.gles.AndroidBuffer
import arc.gles.AndroidEgl
import arc.gles.AndroidProgram
import arc.graphics.RenderFrame
import arc.window.android.AndroidRenderer
import java.nio.ByteBuffer
import android.opengl.GLES30 as GL

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
internal class GlesFrames(surface: Surface, private val scene: PortableScene, pixels: ByteArray) : AndroidRenderer {

    private val egl = AndroidEgl()
    private val program: AndroidProgram
    private val buffer: AndroidBuffer
    private val texture = IntArray(1)
    private val parameters: Int

    init {
        try {
            egl.attach(surface)
            program = AndroidProgram(PORTABLE_VERTEX, PORTABLE_FRAGMENT)
            program.bind()
            parameters = program.uniform("scene")
            GL.glUniform1i(program.uniform("image"), 0)
            buffer = AndroidBuffer(scene.vertices)
            GL.glEnableVertexAttribArray(0)
            GL.glVertexAttribPointer(0, 4, GL.GL_FLOAT, false, 16, 0)
            GL.glGenTextures(1, texture, 0)
            GL.glBindTexture(GL.GL_TEXTURE_2D, texture[0])
            GL.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_MIN_FILTER, GL.GL_NEAREST)
            GL.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_MAG_FILTER, GL.GL_NEAREST)
            val data = ByteBuffer.allocateDirect(pixels.size).put(pixels)
            data.rewind()
            GL.glTexImage2D(GL.GL_TEXTURE_2D, 0, GL.GL_RGBA8, ControlFrame.WIDTH, ControlFrame.HEIGHT, 0, GL.GL_RGBA, GL.GL_UNSIGNED_BYTE, data)
            GL.glDisable(GL.GL_DITHER)
            check(GL.glGetError() == GL.GL_NO_ERROR)
        } catch (failure: Throwable) {
            egl.close()
            throw failure
        }
    }

    override fun draw(frame: RenderFrame) {
        GL.glViewport(0, 0, frame.width, frame.height)
        GL.glClearColor(0.23f, 0.32f, 0.24f, 1f)
        GL.glClear(GL.GL_COLOR_BUFFER_BIT)
        scene.draw { first, count, instances, values ->
            GL.glUniform4fv(parameters, 1, values, 0)
            GL.glDrawArraysInstanced(GL.GL_TRIANGLES, first, count, instances)
        }
    }

    override fun present() = egl.present()

    override fun close() {
        buffer.close()
        GL.glDeleteTextures(1, texture, 0)
        program.close()
        egl.close()
    }
}
