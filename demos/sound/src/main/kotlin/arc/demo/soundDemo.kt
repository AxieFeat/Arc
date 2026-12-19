package arc.demo

import arc.ArcObjectProvider
import arc.audio.AlAudioExtension
import arc.audio.Sound
import arc.audio.SoundEngine
import arc.audio.SoundLoader
import arc.renderer.ForwardRenderer
import arc.renderer.Material
import arc.util.Color
import arc.window.KeySymbol
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3F
import kotlin.math.pow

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

        val renderer = own(ForwardRenderer(context, embedded))
        val tile = rectangle()
        val material = own(Material.unlit())
        val active = Color.of(88, 225, 175)
        val inactive = Color.of(62, 94, 139)
        val indicator = Color.of(255, 175, 72)
        val keys = Array(OCTAVE + 1) { i ->
            Matrix4.IDENTITY.translated((i - OCTAVE / 2) * 0.14f, -0.15f, 0f).scaled(0.06f, 0.36f, 1f)
        }

        onFrame {
            if (verifying) {
                note = frame
                verifyPlayback(audio, tone)
            }

            val pitch = 2f.pow(note.toFloat() / OCTAVE)
            if (pitch != tone.pitch) tone.pitch = pitch
            tone.position = Vector3F(x * 2f, 0f, -1f)
            val state = when {
                tone.isPlaying -> "playing"
                tone.isPaused -> "paused"
                else -> "stopped"
            }

            renderer.render(Matrix4.IDENTITY) {
                for (i in keys.indices) {
                    val color = if (i != note) inactive else if (tone.isPlaying) active else indicator
                    draw(tile, material, keys[i], color)
                }

                val pan = Matrix4.IDENTITY.translated(x * 0.9f, 0.48f, 0f).scaled(0.035f, 0.06f, 1f)
                draw(tile, material, pan, indicator)
            }

            title("$state   /   Space play or pause   /   Enter stop   /   Left & Right pitch   /   Mouse pan")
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
