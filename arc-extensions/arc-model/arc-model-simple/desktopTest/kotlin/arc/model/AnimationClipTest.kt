package arc.model

import arc.ArcObjectProvider
import arc.model.animation.AnimationBezier
import arc.model.animation.AnimationChannel
import arc.model.animation.AnimationClip
import arc.model.animation.AnimationLoopMode
import arc.model.animation.Keyframe
import arc.model.animation.ModelPose
import arc.model.animation.SimpleAnimation
import arc.model.animation.SimpleAnimator
import arc.model.animation.SimpleKeyframe
import arc.model.texture.SimpleModelTexture
import arc.util.InterpolationMode
import korlibs.math.geom.Vector3F
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

@Suppress("MagicNumber") // Explicit sample times and transform coordinates encode the regression expectations.
class AnimationClipTest {

    @BeforeTest
    fun bootstrap() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
        SimpleModelFactories.bootstrap(ArcObjectProvider)
    }

    @Test
    fun samplesSortedChannels() {
        val built = model(SimpleModelTexture()) {
            group("arm", Vector3F.ONE) { cube { setTo(1f, 1f, 1f) } }
            animation("wave", loop = AnimationLoopMode.HOLD_ON_LAST_FRAME) {
                track("arm") {
                    key(AnimationChannel.POSITION, 2f, Vector3F(4f, 0f, 0f))
                    key(AnimationChannel.POSITION, 1f, Vector3F(2f, 0f, 0f))
                    key(AnimationChannel.SCALE, 2f, Vector3F(3f, 1f, 1f), InterpolationMode.STEP)
                }
                track("head") { key(AnimationChannel.ROTATION, 0f, Vector3F(0f, 0f, 90f)) }
            }
        }
        assertEquals(setOf(built.cubes.single().uuid), built.groups.single().cubes)
        val clip = AnimationClip(built.animations.single())
        assertEquals(2f, clip.duration)
        assertEquals(setOf("arm", "head"), clip.targets)
        assertEquals(ModelPose.REST, clip.sample("arm", -1f))
        assertEquals(Vector3F(3f, 0f, 0f), clip.sample("arm", 1.5f)?.position)
        assertEquals(Vector3F.ONE, clip.sample("arm", 1.5f)?.scale)
        assertEquals(Vector3F(3f, 1f, 1f), clip.sample("arm", 2f)?.scale)
        assertEquals(clip.sample("arm", 2f), clip.sample("arm", 10f))
        assertEquals(Vector3F.ZERO, clip.sample("head", 1f)?.position)
        assertNull(clip.sample("absent", 1f))
        assertFailsWith<IllegalArgumentException> { clip.sample("arm", Float.NaN) }
    }

    @Test
    fun resolvesIncomingCurves() {
        val step = SimpleKeyframe(time = 1f, dataPoints = Vector3F.ONE, interpolation = InterpolationMode.STEP)
        fun sample(mode: InterpolationMode, time: Float, controls: AnimationBezier? = null): Vector3F {
            val key = step.copy(interpolation = mode, bezierControls = controls)
            return checkNotNull(clip(key).sample("part", time)).position
        }
        assertEquals(Vector3F.ZERO, sample(InterpolationMode.STEP, 0.99f))
        assertEquals(Vector3F.ONE, sample(InterpolationMode.STEP, 1f))
        assertEquals(0.25f, sample(InterpolationMode.LINEAR, 0.25f).x)
        assertEquals(0.15625f, sample(InterpolationMode.SMOOTH, 0.25f).x)
        val handles = AnimationBezier(Vector3F(0f, 2f, 0f), Vector3F(1f, 2f, 1f))
        assertEquals(Vector3F(0.5f, 1.625f, 0.5f), sample(InterpolationMode.BEZIER, 0.5f, handles))
        assertFailsWith<IllegalArgumentException> { AnimationBezier(Vector3F(Float.NaN, 0f, 0f), Vector3F.ZERO) }
    }

    @Test
    fun snapshotsAndRejectsBadKeys() {
        val key = SimpleKeyframe(time = 1f, dataPoints = Vector3F.ONE)
        var value = Vector3F.ONE
        val source = object : Keyframe by key {
            override val dataPoints get() = value
        }
        val frozen = clip(source)
        value = Vector3F.ZERO
        assertEquals(Vector3F.ONE, frozen.sample("part", 1f)?.position)
        assertFailsWith<IllegalArgumentException> { clip(key, key.copy(dataPoints = Vector3F.ZERO)) }
        assertFailsWith<IllegalArgumentException> { clip(key.copy(time = -1f)) }
        assertFailsWith<IllegalArgumentException> { clip(key.copy(time = Float.POSITIVE_INFINITY)) }
        assertFailsWith<IllegalArgumentException> { clip(key.copy(dataPoints = Vector3F(0f, Float.NaN, 0f))) }
        assertFailsWith<IllegalArgumentException> { clip(key, duration = 0.5f) }
        val builder = SimpleModel.Builder().setTexture(SimpleModelTexture())
        assertFailsWith<IllegalStateException> { builder.group("bad") { cube {}; error("stop") } }
        assertTrue(builder.build().cubes.isEmpty() && builder.build().groups.isEmpty())
        assertFailsWith<IllegalArgumentException> { builder.animation("bad") { track("part") { key(AnimationChannel.SCALE, -1f, value) } } }
        assertTrue(builder.build().animations.isEmpty())
    }

    @Test
    fun honorsGroupPivot() {
        val pose = ModelPose(Vector3F(3f, 0f, 0f), Vector3F(0f, 0f, 90f), Vector3F(2f, 1f, 1f))
        val transformed = pose.matrix(Vector3F(1f, 0f, 0f)).transform(Vector3F(2f, 0f, 0f))
        assertEquals(4f, transformed.x, 0.00001f)
        assertEquals(2f, transformed.y, 0.00001f)
    }

    private fun clip(vararg keys: Keyframe, duration: Float = 0f) = AnimationClip(
        SimpleAnimation(name = "clip", duration = duration, animators = listOf(SimpleAnimator("part", keys.toSet())))
    )
}
