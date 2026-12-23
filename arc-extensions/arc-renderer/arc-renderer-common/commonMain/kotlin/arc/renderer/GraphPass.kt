package arc.renderer

internal class GraphPass(
    val name: String,
    val reads: Set<String>,
    val output: String,
    val textureUnits: Set<Int>?,
    val execute: PassScope.() -> Unit,
)
