package arc.audio

import korlibs.math.geom.Vector3F
import org.lwjgl.openal.AL10.AL_FALSE
import org.lwjgl.openal.AL10.AL_ORIENTATION
import org.lwjgl.openal.AL10.AL_POSITION
import org.lwjgl.openal.AL10.AL_SOURCE_RELATIVE
import org.lwjgl.openal.AL10.AL_TRUE
import org.lwjgl.openal.AL10.alGetListenerfv
import org.lwjgl.openal.AL10.alGetSourcei
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class AlSpatialSoundTest : AlSoundFixture() {

    @Test
    fun updatesOnlyARunningContext() {
        val spatial = assertIs<SpatialSoundEngine>(engine)
        val pose = ListenerPose(Vector3F(1f, 2f, 3f), Vector3F(1f, 0f, 0f))
        spatial.setListener(pose)
        val position = FloatArray(3)
        val orientation = FloatArray(6)
        alGetListenerfv(AL_POSITION, position)
        alGetListenerfv(AL_ORIENTATION, orientation)
        assertContentEquals(floatArrayOf(1f, 2f, 3f), position)
        assertContentEquals(floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f), orientation)
        assertFailsWith<IllegalArgumentException> { spatial.setListener(ListenerPose(forward = Vector3F.ZERO)) }
        alGetListenerfv(AL_POSITION, position)
        alGetListenerfv(AL_ORIENTATION, orientation)
        assertContentEquals(floatArrayOf(1f, 2f, 3f), position)
        assertContentEquals(floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f), orientation)

        engine.stop()
        assertFailsWith<IllegalStateException> { spatial.setListener(pose) }
        engine.start()
        alGetListenerfv(AL_POSITION, position)
        alGetListenerfv(AL_ORIENTATION, orientation)
        assertContentEquals(FloatArray(3), position)
        assertContentEquals(floatArrayOf(0f, 0f, -1f, 0f, 1f, 0f), orientation)
    }

    @Test
    fun preservesEachVoiceFrameAcrossSourceReplacement() {
        engine.createPcm16(shortArrayOf(0, 0), sampleRate = 8000).use { sound ->
            val relative = assertIs<SpatialSound>(sound)
            relative.space = SoundSpace.LISTENER_RELATIVE
            relative.createVoice().use { sibling ->
                val world = assertIs<SpatialSound>(sibling)
                assertEquals(SoundSpace.WORLD, world.space)
                world.play(loop = true)
                relative.play(loop = true)
                assertEquals(AL_FALSE, relativeFlag(world))
                assertEquals(AL_TRUE, relativeFlag(relative))
                relative.space = SoundSpace.WORLD
                assertEquals(AL_FALSE, relativeFlag(relative))
                relative.pause()
                relative.space = SoundSpace.LISTENER_RELATIVE
                assertEquals(AL_TRUE, relativeFlag(relative))
                relative.stop()
                relative.play()
                assertEquals(AL_TRUE, relativeFlag(relative))
                assertEquals(AL_FALSE, relativeFlag(world))
            }
            relative.close()
            assertFailsWith<IllegalStateException> { relative.space = SoundSpace.WORLD }
        }
    }

    @Test
    fun rejectsStaleVoiceAfterContextRestart() {
        val stale = assertIs<SpatialSound>(engine.createPcm16(shortArrayOf(0, 0), sampleRate = 8000))
        stale.space = SoundSpace.LISTENER_RELATIVE
        stale.play(loop = true)

        engine.stop()
        engine.start()

        engine.createPcm16(shortArrayOf(0, 0), sampleRate = 8000).use { successor ->
            val world = assertIs<SpatialSound>(successor)
            world.play(loop = true)

            assertEquals(SoundSpace.WORLD, world.space)
            assertFailsWith<IllegalStateException> { stale.space = SoundSpace.WORLD }
            assertFailsWith<IllegalStateException> { stale.play() }
            stale.close()
            assertEquals(AL_FALSE, relativeFlag(world))
            assertTrue(world.isPlaying)
        }
    }

    // Inspect the driver without exposing native handles through Arc's API.
    private fun relativeFlag(sound: Sound): Int = synchronized(AlSoundEngine) {
        val field = AlSound::class.java.getDeclaredField("source")
        field.isAccessible = true
        alGetSourcei(field.getInt(sound), AL_SOURCE_RELATIVE)
    }
}
