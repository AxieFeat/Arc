package arc.renderer

import arc.DriverLifetime
import arc.graphics.RenderContext

/**
 * Compiles the live passes of a render-thread graph on demand. Installed features and transient
 * targets are owned by this graph; resources supplied to [RenderGraphBuilder.import] are borrowed.
 * Change the composition between frames, never from setup, prepare or pass callbacks.
 *
 * @param context Context used to allocate targets and execute passes.
 * @param setup Initial declarations applied on each compilation.
 */
class RenderGraph(private val context: RenderContext, private val setup: RenderGraphBuilder.() -> Unit) : AutoCloseable {

    private val owned = DriverLifetime()
    private val features = mutableMapOf<RenderFeature, Boolean>()
    private var plan: GraphPlan? = null
    private var compose: RenderGraphBuilder.() -> Unit = {}
    private var dirty = true
    private var busy = false
    private var closed = false
    var compilations = 0
        private set
    val temporaryBytes get() = plan?.bytes ?: 0L
    val dump get() = plan?.passes.orEmpty().joinToString("\n") { "${it.name}: ${it.reads} -> ${it.output}" }

    /**
     * Initialize a new feature. Ownership transfers only on success; a failed initializer must
     * roll back its own partial allocations. Installed features close in reverse installation order.
     *
     * @param feature Previously uninstalled feature.
     */
    fun install(feature: RenderFeature) {
        exclusively {
            check(feature !in features) { "Feature is already installed" }
            feature.initialize(context.device)
            features[feature] = true
            owned.defer(feature::close)
            dirty = true
        }
    }

    fun enable(feature: RenderFeature, enabled: Boolean) {
        checkIdle()
        require(feature in features)
        if (features.put(feature, enabled) != enabled) dirty = true
    }

    /** Request recompilation on the next frame, including when called inside a graph callback. */
    fun invalidate() {
        check(!closed) { "Render graph is closed" }
        dirty = true
    }

    fun compose(block: RenderGraphBuilder.() -> Unit) {
        checkIdle()
        compose = block
        dirty = true
    }

    fun execute(frame: RenderFrame) {
        exclusively {
            val current = if (dirty) recompile() else checkNotNull(plan)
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
    }

    private fun recompile(): GraphPlan {
        dirty = false
        val next = try {
            val graph = RenderGraphBuilder().apply(setup)
            features.forEach { (feature, enabled) -> if (enabled) feature.setup(graph) }
            graph.compose()
            GraphPlan(graph.compile(), graph, context.device::createRenderTarget)
        } catch (failure: Throwable) {
            dirty = true
            throw failure
        }
        val previous = plan
        plan = next
        compilations++
        previous?.close()
        return next
    }

    override fun close() {
        if (closed) return
        checkIdle()
        closed = true
        val current = plan
        plan = null
        features.clear()
        owned.use { current?.close() }
    }

    private fun checkIdle() {
        check(!closed) { "Render graph is closed" }
        check(!busy) { "Cannot modify or re-enter an active render graph" }
    }

    private inline fun exclusively(block: () -> Unit) {
        checkIdle()
        busy = true
        try {
            block()
        } finally {
            busy = false
        }
    }
}
