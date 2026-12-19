package arc.gles

import android.opengl.GLES30 as GL

class AndroidProgram(vertex: String, fragment: String) : AutoCloseable {

    private var program = GL.glCreateProgram()

    init {
        check(program != 0)
        try {
            attach(GL.GL_VERTEX_SHADER, vertex)
            attach(GL.GL_FRAGMENT_SHADER, fragment)
            GL.glLinkProgram(program)
            val linked = IntArray(1)
            GL.glGetProgramiv(program, GL.GL_LINK_STATUS, linked, 0)
            check(linked[0] == GL.GL_TRUE) { GL.glGetProgramInfoLog(program) }
        } catch (failure: Throwable) {
            close()
            throw failure
        }
    }

    private fun attach(type: Int, code: String) {
        val stage = GL.glCreateShader(type)
        check(stage != 0)
        try {
            GL.glShaderSource(stage, code)
            GL.glCompileShader(stage)
            val compiled = IntArray(1)
            GL.glGetShaderiv(stage, GL.GL_COMPILE_STATUS, compiled, 0)
            check(compiled[0] == GL.GL_TRUE) { GL.glGetShaderInfoLog(stage) }
            GL.glAttachShader(program, stage)
        } finally {
            GL.glDeleteShader(stage)
        }
    }

    fun bind() = GL.glUseProgram(program)

    fun uniform(name: String) = GL.glGetUniformLocation(program, name).also { check(it >= 0) { "Missing uniform $name" } }

    override fun close() {
        if (program != 0) GL.glDeleteProgram(program)
        program = 0
    }
}
