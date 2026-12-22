package arc.profiler.section

internal class SimpleRootSection(nanoTime: () -> Long = ProfilerClock::nanoTime) : RootSection {

    private val active = SimpleActiveSection("root", nanoTime)

    override val name get() = active.name

    override val startTime get() = active.startTime

    override val child get() = active.child

    override var result: TreeSectionResult? = null
        private set

    override fun start(name: String): ActiveSection = active.start(name)

    override fun end(): TreeSectionResult {
        val frame = active.end()
        val snapshot = SimpleTreeSectionResult(frame)
        result = snapshot
        active.restart(frame.endTime)

        return snapshot
    }

    override fun reset() {
        active.reset()
        result = null
    }
}
