package arc.audio

import org.lwjgl.openal.AL10.AL_NO_ERROR
import org.lwjgl.openal.AL10.alDeleteBuffers
import org.lwjgl.openal.AL10.alGenBuffers
import org.lwjgl.openal.AL10.alGetError

/** Immutable uploaded samples shared by voices; all ownership changes run under the engine lock. */
internal class AlSoundBuffer(upload: (Int) -> Unit) {

    val id = alGenBuffers()
    private var owners = 1

    init {
        check(id != 0) { "OpenAL buffer allocation failed: ${alGetError()}" }
        try {
            upload(id)
            val error = alGetError()
            check(error == AL_NO_ERROR) { "OpenAL sample upload failed: $error" }
        } catch (failure: Throwable) {
            alDeleteBuffers(id)
            throw failure
        }
    }

    fun retain(): AlSoundBuffer {
        check(owners in 1 until Int.MAX_VALUE)
        owners++
        return this
    }

    fun release() {
        check(owners > 0)
        owners--
        if (owners == 0) alDeleteBuffers(id)
    }
}
