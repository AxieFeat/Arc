package arc.metal

/** Keeps owned pipelines distinct by target layout, including sample count and depth/stencil attachment presence. */
internal class MetalPipelineCache<Pipeline : Any>(private val build: (String, String, MetalTargetFormats) -> Pipeline) {

    private data class Key(val vertex: String, val fragment: String, val targets: MetalTargetFormats)

    private val pipelines = mutableMapOf<Key, Pipeline>()
    private val targetsByPipeline = mutableMapOf<Pipeline, MetalTargetFormats>()

    fun get(vertex: String, fragment: String, targets: MetalTargetFormats): Pipeline =
        pipelines.getOrPut(Key(vertex, fragment, targets)) {
            build(vertex, fragment, targets).also { targetsByPipeline[it] = targets }
        }

    fun requireCompatible(pipeline: Pipeline, targets: MetalTargetFormats) {
        // A caller-supplied native pipeline has no Arc descriptor; Metal validates its render-target formats.
        val expected = targetsByPipeline[pipeline] ?: return
        require(targets == expected) { "Metal attachments changed; request the pipeline for the current view configuration" }
    }

    fun clear() {
        pipelines.clear()
        targetsByPipeline.clear()
    }
}
