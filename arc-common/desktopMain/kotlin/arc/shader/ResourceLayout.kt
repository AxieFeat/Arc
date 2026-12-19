package arc.shader

data class ResourceLayout(
    val bindings: Map<String, Int>,
    val offsets: Map<String, Int>,
    val strides: Map<String, Int>,
    val locations: Map<String, Int>,
    val types: Map<String, String>
)
