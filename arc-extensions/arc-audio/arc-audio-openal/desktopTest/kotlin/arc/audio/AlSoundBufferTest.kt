package arc.audio

import org.lwjgl.openal.AL10.AL_FORMAT_MONO16
import org.lwjgl.openal.AL10.AL_NO_ERROR
import org.lwjgl.openal.AL10.AL_SIZE
import org.lwjgl.openal.AL10.alBufferData
import org.lwjgl.openal.AL10.alGetBufferi
import org.lwjgl.openal.AL10.alGetError
import org.lwjgl.openal.AL10.alIsBuffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class AlSoundBufferTest : AlSoundFixture() {

    @Test
    fun deletesSamplesAfterLastOwner() {
        synchronized(engine) {
            val samples = shortArrayOf(1, -1)
            val buffer = AlSoundBuffer { id -> alBufferData(id, AL_FORMAT_MONO16, samples, SAMPLE_RATE) }
            val shared = buffer.retain()
            assertSame(buffer, shared)
            buffer.release()
            assertTrue(alIsBuffer(shared.id))
            assertEquals(samples.size * Short.SIZE_BYTES, alGetBufferi(shared.id, AL_SIZE))
            shared.release()
            assertFalse(alIsBuffer(shared.id))
            assertFailsWith<IllegalStateException> { buffer.retain() }
            assertFailsWith<IllegalStateException> { buffer.release() }
            assertEquals(AL_NO_ERROR, alGetError())
        }
    }

    @Test
    fun rollsBackRejectedUpload() {
        synchronized(engine) {
            var generated = 0
            assertFailsWith<IllegalStateException> {
                AlSoundBuffer { id ->
                    generated = id
                    alBufferData(id, 0, shortArrayOf(1, -1), SAMPLE_RATE)
                }
            }
            assertTrue(generated != 0)
            assertFalse(alIsBuffer(generated))
            assertEquals(AL_NO_ERROR, alGetError())
        }
    }

    private companion object {

        const val SAMPLE_RATE = 8000
    }
}
