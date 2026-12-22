package arc.renderer

import arc.graphics.RenderContext

class RenderGraph(private val context: RenderContext, private val setup: RenderGraphBuilder.() -> Unit) : AutoCloseable {

    private val features = mutableMapOf<RenderFeature, Boolean>()
    private var plan: GraphPlan? = null
    private var compose: RenderGraphBuilder.() -> Unit = {}
    private var dirty = true
    private var closed = false
    var compilations = 0
        private set
    val temporaryBytes get() = plan?.bytes ?: 0L
    val dump get() = plan?.passes.orEmpty().joinToString("\n") { "${it.name}: ${it.reads} -> ${it.output}" }

    fun install(feature: RenderFeature) {
        check(!closed && feature !in features)
        feature.initialize(context.device)
        features[feature] = true
        dirty = true
    }

    fun enable(feature: RenderFeature, enabled: Boolean) {
        require(feature in features)
        if (features.put(feature, enabled) != enabled) dirty = true
    }

    fun invalidate() {
        dirty = true
    }

    fun compose(block: RenderGraphBuilder.() -> Unit) {
        compose = block
        dirty = true
    }

    fun execute(frame: RenderFrame) {
        check(!closed)
        if (dirty) {
            val graph = RenderGraphBuilder().apply(setup)
            features.forEach { (feature, enabled) -> if (enabled) feature.setup(graph) }
            graph.compose()
            val next = GraphPlan(graph.compile(), graph, context.device::createRenderTarget)
            plan?.close()
            plan = next
            dirty = false
            compilations++
        }
        val current = checkNotNull(plan)
        features.forEach { (feature, enabled) -> if (enabled) feature.prepare(frame) }
        for (pass in current.passes) {
            context.beginScopedPass(pass.textureUnits).use {
                val target = current.resources.getValue(pass.output)
                if (pass.output !in current.external) {
                    context.bindTarget(target)
                    context.setViewport(0, 0, target?.width ?: frame.width, target?.height ?: frame.height)
                }
                pass.execute(PassScope(context, frame, pass, current))
            }
        }
    }

    override fun close() {
        if (closed) return
        plan?.close()
        features.keys.toList().asReversed().forEach { it.close() }
        closed = true
    }
}
