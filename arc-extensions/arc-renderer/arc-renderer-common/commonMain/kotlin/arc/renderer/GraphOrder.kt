package arc.renderer

internal class GraphOrder(
    private val writers: Map<String, GraphPass>,
    private val imports: Set<String>,
) {

    private class Visit(val pass: GraphPass, val inputs: Iterator<String> = pass.reads.iterator())

    val sorted = mutableListOf<GraphPass>()
    private val complete = mutableSetOf<GraphPass>()
    private val pending = mutableSetOf<GraphPass>()
    private val stack = ArrayDeque<Visit>()

    fun visit(pass: GraphPass) {
        if (pass in complete) return
        push(pass)
        while (stack.isNotEmpty()) {
            val current = stack.last()
            if (current.inputs.hasNext()) {
                val input = current.inputs.next()
                val producer = writers[input]
                if (producer == null) {
                    require(input in imports) { "${current.pass.name}: missing input $input" }
                } else if (producer !in complete) {
                    push(producer)
                }
            } else {
                stack.removeLast()
                pending.remove(current.pass)
                complete.add(current.pass)
                sorted.add(current.pass)
            }
        }
    }

    private fun push(pass: GraphPass) {
        require(pending.add(pass)) { "Cycle: ${stack.joinToString(" -> ") { it.pass.name }} -> ${pass.name}" }
        stack.addLast(Visit(pass))
    }
}
