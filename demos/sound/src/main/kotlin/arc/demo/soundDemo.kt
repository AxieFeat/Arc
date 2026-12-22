package arc.demo

import arc.ArcObjectProvider
import arc.audio.AlAudioExtension
import arc.audio.Sound
import arc.audio.SoundEngine
import arc.audio.SoundLoader
import arc.window.KeySymbol
import kotlin.math.pow
import kotlin.math.sin
import korlibs.math.geom.Vector3F as V

private const val OCTAVE = 12

fun main() {
    runDemo {
        AlAudioExtension.bootstrap(ArcObjectProvider)
        val audio = SoundEngine.find()
        audio.start()
        defer { audio.stop() }

        val tone = own(SoundLoader.WAV.load(toneWav()))
        tone.volume = if (verifying) 0f else 0.18f
        tone.isLoop = true
        var note = 0
        onKey { key ->
            when (key) {
                KeySymbol.SPACE -> if (tone.isPlaying) audio.pause(tone) else audio.play(tone)
                KeySymbol.ENTER -> audio.stop(tone)
                KeySymbol.LEFT -> note = maxOf(0, note - 1)
                KeySymbol.RIGHT -> note = minOf(OCTAVE, note + 1)
                else -> Unit
            }
        }

        val stage = Stage(this)
        stage.skyTop = 0x311C45
        stage.horizon = 0xB55856
        val cabinet = turntable()
        val driver = woofer()
        val vinyl = sculpt {
            polish = 0.95f
            pillar(0f, 0.055f, 1.33f, 0x121628)
            repeat(17) { i ->
                ring(up * 0.055f, 0.46f + i * 0.05f, 0.007f, if (i % 5 == 0) 0x536178 else 0x252A3A)
            }
            pillar(0.055f, 0.02f, 0.42f, 0xE94B34)
            pillar(0.075f, 0.06f, 0.066f, 0xFFDE91)
            ball(V(0.29f, 0.078f, 0f), 0.062f, 0xF5D882)
        }
        val led = sculpt {
            glow = 0.85f
            ball(origin, 0.055f, 0x5FF9DA, 10)
        }

        var pan = 0f
        var angle = 0f
        var last = 0f
        panel.scene("Side A", "SPATIAL AUDIO", "Arrows   Pitch     Enter   Stop")
        panel.slider("Gain", 0.18f, 0f, 0.5f) { tone.volume = it }
        panel.slider("Source X", pan, -2f, 2f) { pan = it }
        panel.slider("Semitones", 0f, 0f, 12f, 1f, read = { note.toFloat() }) { note = it.toInt() }
        panel.button("Play / pause") { if (tone.isPlaying) audio.pause(tone) else audio.play(tone) }
        panel.button("Stop") { audio.stop(tone) }

        onFrame { time ->
            if (verifying) {
                note = frame
                verifyPlayback(audio, tone)
            }

            val pitch = 2f.pow(note.toFloat() / OCTAVE)
            if (pitch != tone.pitch) tone.pitch = pitch
            tone.position = V(pan, 0f, -1f)
            val state = when {
                tone.isPlaying -> "Playing"
                tone.isPaused -> "Paused"
                else -> "Stopped"
            }
            if (tone.isPlaying) angle += (time - last) * pitch * 3.5f
            last = time

            stage.look(0.37f, 0.49f, 11.65f, up * -0.12f)
            stage.render {
                place(cabinet)
                place(vinyl, pose(V(-0.15f, -0.02f, 0.17f), angle))
                place(led, pose(V(pan, -0.32f, 1.94f)), false)
                place(led, pose(V(1.34f, 0.04f, 1.48f - note * 0.1f)), false)
                for (i in listOf(-1f, 1f)) {
                    val push = if (tone.isPlaying) (1f + sin(angle * 10)) * (0.055f + i * pan * 0.02f) else 0f
                    place(driver, pose(V(i * 2.85f, 0f, 0.63f + push)))
                }
            }

            panel.caption = "$state   /   +$note st"
        }
    }
}

private fun Demo.verifyPlayback(engine: SoundEngine, tone: Sound) {
    when (frame) {
        0, 2, 4 -> engine.play(tone)
        1 -> engine.pauseAll()
        3 -> engine.stopAll()
        5 -> engine.stop(tone)
    }

    check(tone.isPlaying == (frame % 2 == 0))
    check(tone.isPaused == (frame == 1))
    check((tone in engine.playing) == tone.isPlaying)
}
