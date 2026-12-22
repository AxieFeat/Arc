package arc.vk.graphics.vertex

/** Project mesh layouts onto the shader interface once, retaining the actual indices of sparse streams. */
internal class VulkanVertexInputs(private val locations: Set<Int>) {

    private val layouts = HashMap<VulkanVertexLayout, VulkanVertexLayout>()
    private var previous: VulkanVertexLayout? = null
    private var active = VulkanVertexLayout.EMPTY

    fun resolve(source: VulkanVertexLayout): VulkanVertexLayout {
        if (locations.isEmpty()) return VulkanVertexLayout.EMPTY
        if (source !== previous) {
            active = layouts.getOrPut(source) { project(source) }
            previous = source
        }
        return active
    }

    private fun project(source: VulkanVertexLayout): VulkanVertexLayout {
        if (source.attributes.isEmpty()) return VulkanVertexLayout.EMPTY
        if (source.attributes.all { it.location in locations }) return source
        val attributes = source.attributes.filter { it.location in locations }
        if (attributes.isEmpty()) return VulkanVertexLayout.EMPTY
        val indices = attributes.mapTo(HashSet()) { it.binding }
        val bindings = source.bindings.filter { it.index in indices }
        return VulkanVertexLayout(bindings.first().stride, attributes, bindings)
    }
}
