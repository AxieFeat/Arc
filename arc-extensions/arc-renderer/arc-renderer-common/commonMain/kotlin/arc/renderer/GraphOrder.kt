package arc.renderer

internal class GraphOrder(
    private val writers: Map<String, GraphPass>,
    private val imports: Set<String>
) {

    val sorted = mutableListOf<GraphPass>()
    private val pending = mutableSetOf<GraphPass>()
    private val complete = mutableSetOf<GraphPass>()

    fun visit(pass: GraphPass) {
        if (pass in complete) return
        require(pending.add(pass)) { "Cycle: ${pending.joinToString(" -> ") { it.name }} -> ${pass.name}" }
        for (input in pass.reads) {
            val producer = writers[input]
            if (producer != null) visit(producer)
            else require(input in imports) { "${pass.name}: missing input $input" }
        }
        pending.remove(pass)
        complete.add(pass)
        sorted.add(pass)
    }

}
