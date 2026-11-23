package org.lain.engine.client.chat

import org.lain.cyberia.ecs.Component
import org.lain.cyberia.ecs.EntityId
import org.lain.cyberia.ecs.iterate
import org.lain.cyberia.ecs.removeComponent
import org.lain.engine.client.util.EngineAudioManager
import org.lain.engine.player.VoiceProperties
import org.lain.engine.world.Location
import org.lain.engine.world.World
import kotlin.math.ceil
import kotlin.random.Random

data class SyllableChar(
    val parent: Syllable,
    var delay: Float,
)

data class VoiceBlipProperties(
    val syllables: List<Syllable>,
    val chars: List<SyllableChar>,
    var processed: Int,
    var started: Int,
    val voice: VoiceProperties,
    val entity: EntityId,
)

data class VoiceBlipComponent(val handle: VoiceBlip, var playing: Boolean) : Component

fun World.tickVoiceBlipPlaybackSystem(dt: Float) {
    iterate<VoiceBlipComponent, Location> { entity, (handle, playing), location ->
        if (playing) handle.step(dt, location)
        if (handle.settled) entity.removeComponent<VoiceBlipComponent>()
    }
}

class VoiceBlip(
    val properties: VoiceBlipProperties,
    val audioManager: EngineAudioManager,
) {
    val voice: VoiceProperties = properties.voice
    val entity: EntityId = properties.entity

    val active: Boolean
        get() = properties.processed < properties.syllables.size

    var settled: Boolean = false
        private set

    fun step(dt: Float, location: Location) {
        if (active) {
            startActiveSyllable(location)
            val syllable = properties.syllables[properties.processed]

            syllable.delay -= dt
            if (syllable.delay <= 0f) {
                properties.processed++
                startActiveSyllable(location)
            }
        }

        var shakeStopped = true
        properties.chars.forEach { char ->
            if (char.delay > CHAR_SHAKE_STOP_DELAY) {
                char.delay -= dt
                shakeStopped = false
            }
        }
        settled = shakeStopped
    }

    private fun startActiveSyllable(location: Location) {
        if (!active || properties.started != properties.processed) return

        val syllable = properties.syllables[properties.processed]
        properties.started++
        if (syllable.playSound) {
            if (Random.nextFloat() < voice.soundFrequency) {
                audioManager.playVoiceBlipSound(
                    voice,
                    location.position,
                    1f
                )
            }
        }
    }

    fun visibleSymbols(): Int {
        if (!active) return properties.chars.size
        val syllable = properties.syllables[properties.processed]
        val remaining = ceil(syllable.delay / syllable.charDur).toInt()
        val visibleInSyllable = (syllable.charsCount - remaining + 1)
            .coerceIn(1, syllable.charsCount)
        return (syllable.startCharIndex + visibleInSyllable)
            .coerceAtMost(properties.chars.size)
    }
}

fun List<Syllable>.toChars(processed: Int = 0): List<SyllableChar> {
    require(processed in 0..size)

    var delay = 0f
    return flatMapIndexed { index, syllable ->
        List(syllable.charsCount) {
            if (index < processed) {
                SyllableChar(syllable, CHAR_SHAKE_STOP_DELAY)
            } else {
                delay += syllable.charDur
                SyllableChar(syllable, delay)
            }
        }
    }
}

const val CHAR_SHAKE_STOP_DELAY = -1.3f
const val MAX_CHAR_SHAKE = 0.8f
