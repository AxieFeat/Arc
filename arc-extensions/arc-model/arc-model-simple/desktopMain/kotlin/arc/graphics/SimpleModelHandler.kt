package arc.graphics

import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshProvider
import arc.graphics.vertex.PosedMeshProvider
import arc.math.AABB
import arc.model.Model
import arc.model.animation.AnimationClip
import arc.model.cube.Cube
import arc.shader.ShaderInstance
import arc.texture.TextureAtlas
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3F
import korlibs.math.geom.degrees
import kotlin.uuid.Uuid

internal class SimpleModelHandler(override val drawer: Drawer, override val model: Model) : ModelHandler, PosedMeshProvider {

    private class Part(val name: String?, val pivot: Vector3F, val cubes: List<Cube>) {

        val faceCount = cubes.sumOf { it.faces.size.toLong() }
    }

    private var matrix = Matrix4.IDENTITY
    private var cachedBounds: AABB? = null
    private var closed = false
    private val definitions = model.animations.toList()
    private val clips = mutableMapOf<String, AnimationClip>()
    private val texture: TextureAtlas?
    private val sections: ArrayList<SimpleModelSection>

    init {
        val parts = groupParts()
        sections = ArrayList(parts.size)
        texture = if (parts.any { it.faceCount > 0L }) model.texture.toAtlasTexture() else null
        try {
            for (part in parts) {
                sections.add(SimpleModelSection(drawer, part.name, texture, part.pivot, part.cubes, part.faceCount))
            }
        } catch (failure: Throwable) {
            release()?.let(failure::addSuppressed)
            throw failure
        }
    }

    override val aabb: AABB
        get() {
            checkOpen()
            cachedBounds?.let { return it }
            val bounds = ModelBounds()
            for (section in sections) {
                section.includeBounds(bounds, matrix)
            }
            return bounds.finish(matrix).also { cachedBounds = it }
        }

    private val drawableSections by lazy(LazyThreadSafetyMode.NONE) {
        if (sections.all { it.buffer != null }) sections else sections.filter { it.buffer != null }
    }

    private val restMeshes by lazy(LazyThreadSafetyMode.NONE) {
        buildList {
            for (section in drawableSections) {
                add(Mesh(checkNotNull(section.buffer)))
            }
        }
    }

    private val boundedView by lazy(LazyThreadSafetyMode.NONE) {
        val authored = buildList {
            for ((index, mesh) in meshes.withIndex()) {
                val bounds = drawableSections[index].authoredBounds
                val bounded = if (bounds == null) mesh else Mesh(
                    mesh.vertices, mesh.indices, mesh.sections, bounds, mesh.rayTracingInput, mesh.layout
                )
                add(bounded)
            }
        }
        object : PosedMeshProvider {
            override val meshes: List<Mesh>
                get() {
                    checkOpen()
                    return authored
                }

            override fun meshTransform(index: Int): Matrix4 = this@SimpleModelHandler.meshTransform(index)
        }
    }

    override val cullableGeometry: MeshProvider
        get() {
            checkOpen()
            return boundedView
        }

    override val meshes: List<Mesh>
        get() {
            checkOpen()
            return if (texture == null) emptyList() else restMeshes
        }

    override fun meshTransform(index: Int): Matrix4 {
        checkOpen()
        return drawableSections[index].world(matrix)
    }

    override fun tick(delta: Float) {
        checkOpen()
        require(delta.isFinite() && delta >= 0f) { "Animation delta must be finite and nonnegative" }
        for (section in sections) {
            if (section.tick(delta)) cachedBounds = null
        }
    }

    override fun render(shader: ShaderInstance) {
        checkOpen()
        val atlas = texture ?: return
        shader.bind()
        try {
            atlas.bind()
            try {
                for (section in drawableSections) {
                    section.render(matrix)
                }
            } finally {
                atlas.unbind()
            }
        } finally {
            shader.unbind()
        }
    }

    override fun playAnimation(name: String) {
        checkOpen()
        val clip = clips[name] ?: run {
            val source = definitions.firstOrNull { it.name == name } ?: return
            AnimationClip(source).also { clips[name] = it }
        }
        for (section in sections) {
            if (section.playAnimation(clip)) cachedBounds = null
        }
    }

    override fun stopAnimation(name: String) {
        checkOpen()
        for (section in sections) {
            if (section.stopAnimation(name)) cachedBounds = null
        }
    }

    override fun rotate(x: Float, y: Float, z: Float) {
        checkOpen()
        require(x.isFinite() && y.isFinite() && z.isFinite()) { "Nonfinite model rotation" }
        matrix = matrix.rotated(x.degrees, y.degrees, z.degrees)
        cachedBounds = null
    }

    override fun scale(x: Float, y: Float, z: Float) {
        checkOpen()
        require(x.isFinite() && y.isFinite() && z.isFinite()) { "Nonfinite model scale" }
        matrix = matrix.scaled(x, y, z)
        cachedBounds = null
    }

    override fun position(x: Float, y: Float, z: Float) {
        checkOpen()
        require(x.isFinite() && y.isFinite() && z.isFinite()) { "Nonfinite model position" }
        matrix = matrix.translated(x, y, z)
        cachedBounds = null
    }

    private fun checkOpen() {
        check(!closed) { "Model handler is closed" }
    }

    private fun groupParts(): List<Part> {
        if (model.cubes.isEmpty() && model.groups.isEmpty()) return emptyList()
        if (model.groups.isEmpty()) return listOf(Part("auto-generated", Vector3F.ZERO, model.cubes.toList()))
        val cubes = model.cubes.associateBy { it.uuid }
        require(cubes.size == model.cubes.size) { "Duplicate model cube ID" }
        val used = mutableSetOf<Uuid>()
        return buildList {
            for (group in model.groups) {
                val elements = group.cubes.map { id -> requireNotNull(cubes[id]) { "Unknown cube $id in group ${group.name}" } }
                used.addAll(group.cubes)
                add(Part(group.name, group.pivot, elements))
            }
            val ungrouped = model.cubes.filterNot { it.uuid in used }
            if (ungrouped.isNotEmpty()) add(Part(null, Vector3F.ZERO, ungrouped))
        }
    }

    override fun cleanup() {
        if (closed) return
        closed = true
        release()?.let { throw it }
    }

    private fun release(): Throwable? {
        var first: Throwable? = null
        fun close(resource: AutoCloseable) {
            try {
                resource.close()
            } catch (failure: Throwable) {
                val previous = first
                if (previous == null) first = failure else previous.addSuppressed(failure)
            }
        }
        for (index in sections.indices.reversed()) {
            sections[index].buffer?.let(::close)
        }
        texture?.let(::close)
        return first
    }

    object Factory : ModelHandler.Factory {

        override fun create(drawer: Drawer, model: Model): ModelHandler = SimpleModelHandler(drawer, model)
    }
}
