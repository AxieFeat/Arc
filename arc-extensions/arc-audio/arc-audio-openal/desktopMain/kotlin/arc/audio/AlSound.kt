package arc.audio

import korlibs.math.geom.Vector3F
import org.lwjgl.openal.AL10.AL_BUFFER
import org.lwjgl.openal.AL10.AL_FALSE
import org.lwjgl.openal.AL10.AL_GAIN
import org.lwjgl.openal.AL10.AL_LOOPING
import org.lwjgl.openal.AL10.AL_NO_ERROR
import org.lwjgl.openal.AL10.AL_PITCH
import org.lwjgl.openal.AL10.AL_POSITION
import org.lwjgl.openal.AL10.AL_SOURCE_STATE
import org.lwjgl.openal.AL10.AL_STOPPED
import org.lwjgl.openal.AL10.AL_TRUE
import org.lwjgl.openal.AL10.alBufferData
import org.lwjgl.openal.AL10.alDeleteBuffers
import org.lwjgl.openal.AL10.alDeleteSources
import org.lwjgl.openal.AL10.alGenBuffers
import org.lwjgl.openal.AL10.alGenSources
import org.lwjgl.openal.AL10.alGetError
import org.lwjgl.openal.AL10.alGetSourcei
import org.lwjgl.openal.AL10.alSource3f
import org.lwjgl.openal.AL10.alSourcePause
import org.lwjgl.openal.AL10.alSourcePlay
import org.lwjgl.openal.AL10.alSourceStop
import org.lwjgl.openal.AL10.alSourcef
import org.lwjgl.openal.AL10.alSourcei
import java.nio.ShortBuffer

internal class AlSound(pcm: ShortBuffer, format: Int, sampleRate: Int) : Sound {

    private var buffer = 0
    private var source = 0
    private var onEnd: (Sound.() -> Unit)? = null

    @Volatile
    override var isPaused = false
        private set

    @Volatile
    override var isPlaying = false
        private set

    override var volume = 1f
        set(value) {
            require(value.isFinite() && value >= 0f)
            update {
                alSourcef(source, AL_GAIN, value)
                field = value
            }
        }

    override var pitch = 1f
        set(value) {
            require(value.isFinite() && value > 0f)
            update {
                alSourcef(source, AL_PITCH, value)
                field = value
            }
        }

    override var position = Vector3F(0f, 0f, 0f)
        set(value) {
            require(value.x.isFinite() && value.y.isFinite() && value.z.isFinite())
            update {
                alSource3f(source, AL_POSITION, value.x, value.y, value.z)
                field = value
            }
        }

    override var isLoop = false
        set(value) {
            update {
                alSourcei(source, AL_LOOPING, if (value) AL_TRUE else AL_FALSE)
                field = value
            }
        }

    init {
        synchronized(AlSoundEngine) {
            check(AlSoundEngine.isLoaded) { "Start the sound engine before loading a sound" }

            try {
                buffer = alGenBuffers()
                check(buffer != 0) { "OpenAL buffer allocation failed: ${alGetError()}" }
                alBufferData(buffer, format, pcm, sampleRate)
                checkError()

                source = alGenSources()
                check(source != 0) { "OpenAL source allocation failed: ${alGetError()}" }
                alSourcei(source, AL_BUFFER, buffer)
                checkError()
                AlSoundEngine.register(this)
            } catch (failure: Throwable) {
                release()
                throw failure
            }
        }
    }

    private fun checkError() {
        val error = alGetError()
        check(error == AL_NO_ERROR) { "OpenAL error $error" }
    }

    private inline fun update(action: () -> Unit) {
        synchronized(AlSoundEngine) {
            check(source != 0) { "Sound is closed" }
            action()
            checkError()
        }
    }

    override fun play(volume: Float, pitch: Float, position: Vector3F, loop: Boolean, end: Sound.() -> Unit) {
        update {
            this.volume = volume
            this.pitch = pitch
            this.position = position
            this.isLoop = loop

            alSourcePlay(source)
            checkError()
            onEnd = end
            isPaused = false
            isPlaying = true
        }
    }

    override fun stop() {
        synchronized(AlSoundEngine) {
            if (!isPlaying && !isPaused) return

            alSourceStop(source)
            onEnd = null
            isPlaying = false
            isPaused = false
        }
    }

    override fun pause() {
        synchronized(AlSoundEngine) {
            if (!isPlaying) return

            alSourcePause(source)
            isPaused = true
            isPlaying = false
        }
    }

    fun completion(): (() -> Unit)? {
        if (!isPlaying || alGetSourcei(source, AL_SOURCE_STATE) != AL_STOPPED) return null

        isPlaying = false
        val callback = onEnd ?: return null
        onEnd = null

        return { callback(this) }
    }

    override fun close() {
        synchronized(AlSoundEngine) {
            if (source == 0) return

            stop()
            release()
            AlSoundEngine.unregister(this)
        }
    }

    private fun release() {
        if (source != 0) alDeleteSources(source)
        if (buffer != 0) alDeleteBuffers(buffer)
        source = 0
        buffer = 0
    }
}
