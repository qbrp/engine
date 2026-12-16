package org.lain.engine.test.client.audio

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.lain.cyberia.ecs.EntityId
import org.lain.engine.client.chat.Syllable
import org.lain.engine.client.chat.VoiceBlip
import org.lain.engine.client.chat.VoiceBlipProperties
import org.lain.engine.client.chat.toChars
import org.lain.engine.client.util.AudioSource
import org.lain.engine.client.util.EngineAudioManager
import org.lain.engine.player.VoiceProperties
import org.lain.engine.util.math.ImmutableEVec3
import org.lain.engine.util.math.MutableEVec3
import org.lain.engine.util.math.Pos
import org.lain.engine.world.Location
import org.lain.engine.world.SoundEmissionParameters
import org.lain.engine.world.SoundEvent

class VoiceBlipTest {
    private val audioManager = RecordingAudioManager()
    private val location = Location(MutableEVec3(2f, 3f, 4f))

    @Test
    fun lastSyllableCompletesBeforeTheEffectSettles() {
        val syllables = listOf(
            Syllable("name ", 0, 1f, shake = false, playSound = false),
            Syllable("hi", 5, 1f, shake = true, playSound = true),
        )
        val blip = voiceBlip(syllables, processed = 1)

        assertTrue(blip.active)
        blip.step(0.25f, location)
        assertEquals(listOf(PlayedSound(blip.voice, ImmutableEVec3(location.position), 1f)), audioManager.played)
        assertEquals(6, blip.visibleSymbols())
        assertTrue(blip.active)

        blip.step(0.75f, location)
        assertEquals(1, audioManager.played.size)
        assertFalse(blip.active)
        assertEquals(7, blip.visibleSymbols())
        assertFalse(blip.settled)

        repeat(4) { blip.step(1f, location) }
        assertEquals(1, audioManager.played.size)
        assertTrue(blip.settled)
        assertEquals(7, blip.visibleSymbols())
    }

    @Test
    fun eachSpokenSyllableStartsOnceAndSeparatorsAreSilent() {
        val blip = voiceBlip(
            listOf(
                Syllable("a", 0, 1f, shake = true, playSound = true),
                Syllable(" ", 1, 1f, shake = true, playSound = false),
                Syllable("b", 2, 1f, shake = true, playSound = true),
            )
        )

        blip.step(0.5f, location)
        blip.step(0.5f, location)
        assertEquals(1, audioManager.played.size)
        location.position.x = 9f
        blip.step(1f, location)
        assertEquals(2, audioManager.played.size)
        assertEquals(ImmutableEVec3(9f, 3f, 4f), audioManager.played.last().pos)
        assertTrue(blip.active)
        blip.step(1f, location)

        assertEquals(2, audioManager.played.size)
        assertFalse(blip.active)
        assertEquals(3, blip.visibleSymbols())
    }

    @Test
    fun emptyAndAlreadyProcessedSequencesCanBeStepped() {
        val empty = voiceBlip(emptyList())
        val prefixOnly = voiceBlip(
            listOf(Syllable("name ", 0, 1f, shake = false, playSound = false)),
            processed = 1,
        )

        empty.step(1f, location)
        prefixOnly.step(1f, location)

        assertFalse(empty.active)
        assertTrue(empty.settled)
        assertEquals(0, empty.visibleSymbols())
        assertFalse(prefixOnly.active)
        assertTrue(prefixOnly.settled)
        assertEquals(5, prefixOnly.visibleSymbols())
        assertTrue(audioManager.played.isEmpty())
    }

    @Test
    fun zeroSoundFrequencyKeepsPlaybackSilent() {
        val blip = voiceBlip(
            listOf(Syllable("hi", 0, 1f, shake = true, playSound = true)),
            voice = VoiceProperties(volume = 1f, soundFrequency = 0f),
        )

        blip.step(0.5f, location)
        blip.step(0.5f, location)

        assertFalse(blip.active)
        assertEquals(2, blip.visibleSymbols())
        assertTrue(audioManager.played.isEmpty())
    }

    @Test
    fun visibleSymbolsAdvancesWithinTheCurrentSyllable() {
        val blip = voiceBlip(
            listOf(Syllable("abcd", 0, 1f, shake = false, playSound = false)),
        )

        blip.step(0.5f, location)

        assertTrue(blip.active)
        assertEquals(3, blip.visibleSymbols())
    }

    private fun voiceBlip(
        syllables: List<Syllable>,
        processed: Int = 0,
        voice: VoiceProperties = VoiceProperties(volume = 1f, soundFrequency = 1f),
    ) = VoiceBlip(
        VoiceBlipProperties(
            syllables = syllables,
            chars = syllables.toChars(processed),
            start = processed,
            voice = voice,
        ),
        audioManager,
    )

    private data class PlayedSound(val voice: VoiceProperties, val pos: ImmutableEVec3, val randomization: Float)

    private class RecordingAudioManager : EngineAudioManager {
        val played = mutableListOf<PlayedSound>()

        override fun playVoiceBlipSound(voiceProperties: VoiceProperties, pos: Pos, randomizationMultiplier: Float) {
            played += PlayedSound(voiceProperties, ImmutableEVec3(pos), randomizationMultiplier)
        }

        override fun playUiNotificationSound(): Unit = error("Неожиданный вызов playUiNotificationSound")
        override fun playPigScreamSound(): Unit = error("Неожиданный вызов playPigScreamSound")
        override fun playKickSound(): Unit = error("Неожиданный вызов playKickSound")
        override fun playSound(event: SoundEvent, parameters: SoundEmissionParameters): Unit = error("Неожиданный вызов playSound")
        override fun containsAudioSource(slot: String): Boolean = error("Неожиданный вызов containsAudioSource")
        override fun addAudioSource(audioSource: AudioSource, slot: String): Unit = error("Неожиданный вызов addAudioSource")
        override fun stopAudioSource(audioSource: AudioSource): Unit = error("Неожиданный вызов stopAudioSource")
        override fun invalidateCache(): Unit = error("Неожиданный вызов invalidateCache")
    }
}
