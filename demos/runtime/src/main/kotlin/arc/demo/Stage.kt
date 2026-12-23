package arc.demo

import arc.graphics.TextureSampling
import arc.graphics.vertex.InstanceBuffer
import arc.graphics.vertex.Mesh
import arc.lighting.ShadowBudget
import arc.lighting.ShadowCaster
import arc.lighting.ShadowMaps
import arc.renderer.Fullscreen
import arc.renderer.program
import arc.shader.ShaderInstance
import arc.texture.Texture
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3F as V

/**
 * Small forward pass shared only by the examples. The scene owns every mesh and GPU resource.
 */
class Stage(private val demo: Demo, private val cascades: Int = 1, private val mapped: Boolean = false) {

    private val context = demo.context
    private val resolution = if (cascades == 1) 1024 else 768
    private val budget = ShadowBudget(resolution, cascades, point = false, spot = false)
    private val maps = demo.own(ShadowMaps(context, budget, demo.embedded))
    private val sky = demo.own(Fullscreen(context, demo.embedded))
    private val shader = demo.own(program(stageVertex(false), stageFragment(cascades, mapped), demo.embedded))
    private val forest by lazy { demo.own(program(stageVertex(true), stageFragment(cascades, false), demo.embedded)) }
    private val sampling = demo.own(demo.device.createSampler(TextureSampling.NEAREST))
    private val casters = mutableListOf<ShadowCaster>()
    private val units = (0..cascades).toSet()
    private var projections = emptyList<Matrix4>()

    var skyTop = 0x101833
    var horizon = 0x5D7697
    var stars = 0f
    var radius = 6f
    var sun = V(-0.55f, 0.83f, 0.4f).normalized()
    var lamp = origin
    var power = 0f
    var softness = 1f
    var texture: Texture? = null

    val updates get() = maps.updates
    var camera = Matrix4.IDENTITY
        private set
    var eye = origin
        private set

    fun look(yaw: Float, angle: Float, distance: Float, target: V = origin) {
        val control = demo.camera
        control.track(yaw, angle, distance, target)
        eye = control.eye
        camera = perspective(demo.output.aspect, demo.panel.offset) * view(eye, control.backward)
    }

    fun place(mesh: Mesh, transform: Matrix4 = Matrix4.IDENTITY, shadow: Boolean = true) {
        casters.add(ShadowCaster(mesh, transform, castsShadow = shadow))
    }

    fun render(revision: Long = demo.frame.toLong(), scene: Stage.() -> Unit) {
        casters.clear()
        scene()
        val light = view(origin, sun)
        projections = List(cascades) { index ->
            val extent = radius / (1 shl (cascades - index - 1))
            Matrix4.IDENTITY.scaled(1f / extent, 1f / extent, -0.33f / radius) * light
        }
        maps.update(projections, casters, { revision })

        sky.draw(SKY) {
            setUniform("zenith", rgb(skyTop))
            setUniform("mist", rgb(horizon))
            setUniform("stars", stars)
        }

        pass(shader) {
            for (caster in casters) {
                shader.setUniform("model", caster.transform)
                context.drawer.draw(caster.mesh)
            }
        }
    }

    fun instances(mesh: Mesh, stream: InstanceBuffer?, models: List<Matrix4>, count: Int) {
        if (stream != null) {
            pass(forest) {
                context.drawer.draw(mesh, instances = stream, count = count)
            }

            return
        }

        pass(shader) {
            repeat(count) { i ->
                shader.setUniform("model", models[i])
                context.drawer.draw(mesh)
            }
        }
    }

    private fun pass(program: ShaderInstance, draw: () -> Unit) {
        context.beginScopedPass(units).use {
            context.enableDepthTest()
            context.depthMask(true)
            context.disableBlend()
            context.disableCull()
            program.bind()
            program.setUniform("camera", camera)
            program.setUniform("eye", eye)
            program.setUniform("sun", sun)
            program.setUniform("mist", rgb(horizon))
            program.setUniform("lamp", lamp)
            program.setUniform("power", power)
            program.setUniform("softness", softness)
            for (i in projections.indices) {
                program.setUniform("light$i", projections[i])
                program.setUniform("depth$i", i)
                context.bindTexture(maps.depth(i), i)
                context.bindSampler(sampling, i)
            }
            if (mapped) {
                program.setUniform("cells", cascades)
                context.bindTexture(checkNotNull(texture), cascades)
                context.bindSampler(sampling, cascades)
            }

            draw()
            program.unbind()
        }
    }
}
