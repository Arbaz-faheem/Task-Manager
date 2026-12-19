package com.voicereminder.app.nlp

import org.junit.Assert.assertEquals
import org.junit.Test

class SentenceCorrectorTest {

    @Test
    fun fixesCommonSpeechDropoutsAndNumbers() {
        val raw = "remind to call call mom two morrow at seven thirty p m"
        val corrected = SentenceCorrector.correct(raw)
        assertEquals("Remind me to call mom tomorrow at 7:30 PM", corrected)
    }

    @Test
    fun appliesPersonalDictionaryReplacements() {
        val raw = "remind me to buy meta for men in twenty five minutes"
        val corrected = SentenceCorrector.correct(
            raw,
            mapOf("meta for men" to "Metformin")
        )
        assertEquals("Remind me to buy Metformin in 25 minutes", corrected)
    }
}
