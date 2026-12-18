package arc.renderer

import arc.graphics.Attachment
import arc.graphics.GraphicsBuffer
import arc.graphics.StorageImage
import arc.graphics.GraphicsDevice
import arc.graphics.PixelFormat
import arc.graphics.RenderContext
import arc.graphics.RenderTarget
import korlibs.math.geom.Matrix4

interface RenderFeature : AutoCloseable {

    fun initialize(device: GraphicsDevice) = Unit

    fun setup(graph: RenderGraphBuilder)

    fun prepare(frame: RenderFrame) = Unit

    override fun close() = Unit
}

data class RenderFrame(val camera: Matrix4, val width: Int, val height: Int)

class PassScope internal constructor(
    val context: RenderContext,
    val frame: RenderFrame,
    private val inputs: Set<String>,
    private val targets: Map<String, RenderTarget?>
) {

    operator fun get(input: String): RenderTarget {
        require(input in inputs) { "Undeclared input $input" }
        return checkNotNull(targets[input]) { "Cannot sample $input as a texture" }
    }
}

internal class GraphPass(
    val name: String,
    val reads: Set<String>,
    val output: String,
    val execute: PassScope.() -> Unit
)

class RenderGraphBuilder {

    var color = "color"

    internal val passes = mutableListOf<GraphPass>()
    internal val imports = mutableMapOf<String, RenderTarget?>()
    internal val external = mutableMapOf<String, Any>()
    internal val descriptions = mutableMapOf<String, Attachment>()

    fun import(name: String, target: RenderTarget? = null) {
        require(name !in imports && name !in descriptions) { "Duplicate resource $name" }
        imports[name] = target
    }

    fun import(name: String, buffer: GraphicsBuffer) {
        import(name)
        external[name] = buffer
    }

    fun import(name: String, image: StorageImage) {
        import(name)
        external[name] = image
    }

    fun transient(name: String, description: Attachment) {
        require(name !in imports && name !in descriptions) { "Duplicate resource $name" }
        descriptions[name] = description
    }

    fun pass(name: String, reads: Set<String>, output: String, execute: PassScope.() -> Unit) {
        require(passes.none { it.name == name }) { "Duplicate pass $name" }
        passes.add(GraphPass(name, reads.toSet(), output, execute))
    }

    fun order(): List<String> = compile().map { it.name }

    internal fun compile(): List<GraphPass> {
        val writers = mutableMapOf<String, GraphPass>()
        for (pass in passes) {
            require(pass.output in descriptions || pass.output in imports) { "${pass.name}: unknown output ${pass.output}" }
            val other = writers.put(pass.output, pass)
            require(other == null) { "${pass.output}: writers ${other?.name} and ${pass.name}" }
        }

        val sorted = mutableListOf<GraphPass>()
        val pending = mutableSetOf<GraphPass>()
        val complete = mutableSetOf<GraphPass>()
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

        passes.filter { it.output in imports }.forEach { visit(it) }
        val reachable = sorted.size
        passes.forEach { visit(it) }
        return sorted.take(reachable)
    }
}

private class GraphPlan(val passes: List<GraphPass>, graph: RenderGraphBuilder, device: GraphicsDevice) : AutoCloseable {

    private class Slot(val spec: Attachment, val target: RenderTarget, var last: Int)

    private val pool = mutableListOf<Slot>()
    val resources = graph.imports.toMutableMap()
    val external = graph.external.toMap()
    val bytes get() = pool.sumOf {
        val color = if (it.spec.format == PixelFormat.RGBA16F) 8 else 4
        val stride = it.spec.colors * color + if (it.spec.depthStencil) 4 else 0
        val copies = if (it.spec.samples == 1) 1 else it.spec.samples + 1
        it.spec.width.toLong() * it.spec.height * stride * copies
    }

    init {
        try {
            passes.forEachIndexed { index, pass ->
                val spec = graph.descriptions[pass.output] ?: return@forEachIndexed
                val last = maxOf(index, passes.indexOfLast { pass.output in it.reads })
                val slot = pool.firstOrNull { it.spec == spec && it.last < index }
                    ?: Slot(spec, device.createRenderTarget(spec), last).also { pool.add(it) }
                slot.last = last
                resources[pass.output] = slot.target
            }
        } catch (failure: Throwable) {
            close()
            throw failure
        }
    }

    override fun close() {
        pool.forEach { it.target.cleanup() }
        pool.clear()
    }
}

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
            val next = GraphPlan(graph.compile(), graph, context.device)
            plan?.close()
            plan = next
            dirty = false
            compilations++
        }
        val current = checkNotNull(plan)
        features.forEach { (feature, enabled) -> if (enabled) feature.prepare(frame) }
        for (pass in current.passes) {
            context.beginScopedPass().use {
                val target = current.resources.getValue(pass.output)
                if (pass.output !in current.external) {
                    context.bindTarget(target)
                    context.setViewport(0, 0, target?.width ?: frame.width, target?.height ?: frame.height)
                }
                pass.execute(PassScope(context, frame, pass.reads, current.resources))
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
