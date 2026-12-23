package arc.profiler.section

internal class SimpleSectionResult(
    override val name: String,
    override val child: List<SectionResult>,
    override val startTime: Long,
    override val endTime: Long,
) : SectionResult {

    override val duration = endTime - startTime
}
