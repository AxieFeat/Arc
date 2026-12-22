package arc.samples

import arc.graphics.vertex.InstanceFormat
import arc.graphics.vertex.VertexBinding
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.graphics.vertex.VertexLayout

private const val LOOKUPS_PER_ROUND = 2_000_000
private const val LAYOUT_VARIANTS = 8

internal fun measureLayoutLookups() {
    val retained = Array(LAYOUT_VARIANTS, ::lookupKey)
    val equivalent = Array(LAYOUT_VARIANTS, ::lookupKey)
    val table = retained.withIndex().associate { it.value to it.index }
    check(table.size == retained.size)
    repeat(8) { round ->
        measureLookups(round, "retained", table, retained)
        measureLookups(round, "equivalent", table, equivalent)
    }
}

private fun lookupKey(mask: Int): VertexLayout {
    val builder = VertexFormat.builder().add(VertexFormatElement.POSITION)
    if (mask and 1 != 0) builder.add(VertexFormatElement.COLOR)
    if (mask and 2 != 0) builder.add(VertexFormatElement.UV)
    if (mask and 4 != 0) builder.add(VertexFormatElement.NORMAL).add(VertexFormatElement.PADDING)
    val base = VertexLayout(listOf(VertexBinding(builder.build())))
    return base.withInstances(InstanceFormat.TRANSFORM_COLOR)
}

private fun measureLookups(round: Int, label: String, table: Map<VertexLayout, Int>, keys: Array<VertexLayout>) {
    var sum = 0L
    val started = System.nanoTime()
    repeat(LOOKUPS_PER_ROUND) { index -> sum += table.getValue(keys[index and keys.lastIndex]) }
    val elapsed = System.nanoTime() - started
    check(sum == LOOKUPS_PER_ROUND / keys.size.toLong() * keys.indices.sum())
    println("round=$round keys=$label ns-per-layout-lookup=${elapsed.toDouble() / LOOKUPS_PER_ROUND}")
}
