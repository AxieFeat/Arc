package arc.audio

import io.github.oshai.kotlinlogging.KotlinLogging
import org.lwjgl.openal.AL
import org.lwjgl.openal.ALC
import org.lwjgl.openal.ALC10.alcCloseDevice
import org.lwjgl.openal.ALC10.alcCreateContext
import org.lwjgl.openal.ALC10.alcDestroyContext
import org.lwjgl.openal.ALC10.alcMakeContextCurrent
import org.lwjgl.openal.ALC10.alcOpenDevice
import org.lwjgl.system.MemoryUtil.NULL
import java.nio.ByteBuffer
import java.nio.IntBuffer
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

internal object AlSoundEngine : SoundEngine {

    private val logger = KotlinLogging.logger {}
    private val sounds = mutableSetOf<AlSound>()
    private var device: Long = NULL
    private var context: Long = NULL
    private var monitor: ScheduledExecutorService? = null

    override val playing: Set<Sound>
        get() = synchronized(this) { sounds.filterTo(mutableSetOf()) { sound -> sound.isPlaying } }

    @Volatile
    override var isLoaded = false
        private set

    @Synchronized
    override fun start() {
        if (isLoaded) return

        device = alcOpenDevice(null as ByteBuffer?)
        check(device != NULL) { "Failed to open OpenAL device" }

        try {
            context = alcCreateContext(device, null as IntBuffer?)
            check(context != NULL && alcMakeContextCurrent(context)) { "Failed to activate OpenAL context" }
            AL.createCapabilities(ALC.createCapabilities(device))

            val executor = Executors.newSingleThreadScheduledExecutor { task ->
                Thread(task, "Arc OpenAL").apply { isDaemon = true }
            }
            monitor = executor
            executor.scheduleWithFixedDelay(::poll, POLL_MS, POLL_MS, TimeUnit.MILLISECONDS)
            isLoaded = true
        } finally {
            if (!isLoaded) release()
        }
    }

    private fun poll() {
        val completed = synchronized(this) {
            if (!isLoaded || sounds.isEmpty()) return
            sounds.mapNotNull(AlSound::completion)
        }

        // User callbacks may start another sound or close the device.
        for (callback in completed) {
            try {
                callback()
            } catch (failure: Exception) {
                logger.error(failure) { "Sound completion callback failed" }
            }
        }
    }

    fun register(sound: AlSound) {
        sounds.add(sound)
    }

    fun unregister(sound: AlSound) {
        sounds.remove(sound)
    }

    @Synchronized
    override fun stop() {
        if (!isLoaded) return

        for (sound in sounds.toList()) {
            sound.close()
        }

        isLoaded = false
        release()
    }

    private fun release() {
        monitor?.shutdown()
        monitor = null
        if (context != NULL) {
            alcMakeContextCurrent(NULL)
            alcDestroyContext(context)
            context = NULL
        }

        alcCloseDevice(device)
        device = NULL
    }

    @Synchronized
    override fun stopAll() {
        for (sound in sounds) {
            sound.stop()
        }
    }

    override fun stop(sound: Sound) {
        sound.stop()
    }

    override fun play(sound: Sound) {
        sound.play()
    }

    override fun pause(sound: Sound) {
        sound.pause()
    }

    private const val POLL_MS = 10L

    object Provider : SoundEngine.Provider {

        override fun provide(): SoundEngine {
            return AlSoundEngine
        }
    }
}
