package arc.model

import arc.graphics.SimpleAnimationProcessor
import arc.model.animation.AnimationClip
import arc.model.animation.AnimationLoopMode
import arc.model.animation.ModelPose
import arc.model.animation.SimpleAnimation
import arc.model.animation.SimpleAnimator
import arc.model.animation.SimpleKeyframe
import korlibs.math.geom.Vector3F
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@Suppress("MagicNumber") // Explicit sample times and transform coordinates encode the regression expectations.
class AnimationPlaybackTest {

    @Test
    fun honorsDelaysAndLoopBoundary() {
        val player = playback(AnimationLoopMode.LOOP)
        assertEquals(ModelPose.REST, player.pose)
        player.update(0.25f)
        player.update(0.5f)
        assertEquals(0.5f, player.pose.position.x)
        player.update(0.5f)
        assertEquals(Vector3F.ONE, player.pose.position)
        assertFalse(player.update(0.25f))
        player.update(0.25f)
        assertEquals(ModelPose.REST, player.pose)
        player.update(150_000.5f)
        assertEquals(0.5f, player.pose.position.x)
    }

    @Test
    fun holdsOrResetsAtEnd() {
        val once = playback(AnimationLoopMode.PLAY_ONCE)
        val hold = playback(AnimationLoopMode.HOLD_ON_LAST_FRAME)
        for (player in listOf(once, hold)) {
            player.update(0.75f)
            assertEquals(0.5f, player.pose.position.x)
            player.update(0.5f)
            assertFalse(player.update(Float.MAX_VALUE))
        }
        assertEquals(ModelPose.REST, once.pose)
        assertEquals(Vector3F.ONE, hold.pose.position)
    }

    @Test
    fun handlesZeroLengthClips() {
        val clip = SimpleAnimation(animators = listOf(SimpleAnimator("arm", setOf(SimpleKeyframe(time = 0f, dataPoints = Vector3F.ONE)))))
        for (mode in AnimationLoopMode.entries) {
            val player = SimpleAnimationProcessor(AnimationClip(clip.copy(loop = mode)), "arm")
            val expected = if (mode == AnimationLoopMode.PLAY_ONCE) Vector3F.ZERO else Vector3F.ONE
            assertEquals(expected, player.pose.position)
            assertFalse(player.update(Float.MAX_VALUE))
        }
    }

    private fun playback(mode: AnimationLoopMode): SimpleAnimationProcessor {
        val key = SimpleKeyframe(time = 1f, dataPoints = Vector3F.ONE)
        val clip = SimpleAnimation(name = "move", loop = mode, duration = 1f, startDelay = 0.25f, loopDelay = 0.5f,
            animators = listOf(SimpleAnimator("arm", setOf(key))))
        return SimpleAnimationProcessor(AnimationClip(clip), "arm")
    }
}
