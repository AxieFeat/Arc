package arc.gltest

internal fun feedbackProgram(): Int {
    val program = NativeGl.glCreateProgram()
    try {
        linkFeedback(program)
        return program
    } catch (failure: Throwable) {
        NativeGl.glDeleteProgram(program)
        throw failure
    }
}

internal fun linkFeedback(program: Int) {
    val vertex = NativeGl.glCreateShader(NativeGl.GL_VERTEX_SHADER)
    val fragment = NativeGl.glCreateShader(NativeGl.GL_FRAGMENT_SHADER)
    try {
        attach(program, vertex, "out float sampleValue; void main() { sampleValue = 1.0; gl_Position = vec4(0.0,0.0,0.0,1.0); }")
        attach(program, fragment, "out vec4 color; void main() { color = vec4(1.0); }")
        NativeGl.glTransformFeedbackVaryings(program, "sampleValue", NativeGl.GL_INTERLEAVED_ATTRIBS)
        NativeGl.glLinkProgram(program)
        check(NativeGl.glGetProgrami(program, NativeGl.GL_LINK_STATUS) != 0) { NativeGl.glGetProgramInfoLog(program) }
        NativeGl.glDetachShader(program, vertex)
        NativeGl.glDetachShader(program, fragment)
    } finally {
        NativeGl.glDeleteShader(vertex)
        NativeGl.glDeleteShader(fragment)
    }
}

private fun attach(program: Int, shader: Int, body: String) {
    NativeGl.glShaderSource(shader, shaderProfile + body)
    NativeGl.glCompileShader(shader)
    check(NativeGl.glGetShaderi(shader, NativeGl.GL_COMPILE_STATUS) != 0) { NativeGl.glGetShaderInfoLog(shader) }
    NativeGl.glAttachShader(program, shader)
}
