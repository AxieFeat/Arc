package arc.renderer

internal class GraphPass(
    val name: String,
    val reads: Set<String>,
    val output: String,
    val execute: PassScope.() -> Unit
)
