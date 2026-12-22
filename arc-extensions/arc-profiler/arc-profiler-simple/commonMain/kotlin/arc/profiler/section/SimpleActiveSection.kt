package arc.profiler.section

internal class SimpleActiveSection(
    override val name: String,
    private val nanoTime: () -> Long,
) : ActiveSection {

    private val children = mutableListOf<ActiveSection>()

    override val child: List<ActiveSection> get() = children

    override var startTime = nanoTime()
        private set

    override var result: SectionResult? = null
        private set

    override fun start(name: String): ActiveSection {
        check(result == null) { "Reset a completed section before starting another child" }

        // Two calls with the same label are two measurements, not the same active scope.
        return SimpleActiveSection(name, nanoTime).also(children::add)
    }

    override fun end(): SectionResult {
        result?.let { return it }

        val completed = if (children.isEmpty()) emptyList() else buildList(children.size) {
            for (section in children) {
                add(requireNotNull(section.result) { "End child '${section.name}' before '$name'" })
            }
        }

        return SimpleSectionResult(name, completed, startTime, nanoTime()).also { result = it }
    }

    override fun reset() {
        restart(nanoTime())
    }

    fun restart(start: Long) {
        children.clear()
        result = null
        startTime = start
    }
}
