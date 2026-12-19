package arc.shader

data class ShaderModule(val file: String, val glsl: String, val embedded: String, val spirv: ByteArray)
