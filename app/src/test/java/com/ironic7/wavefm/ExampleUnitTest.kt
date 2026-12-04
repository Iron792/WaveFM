package com.ironic7.wavefm

import com.ironic7.wavefm.data.IndianRadioApiClient
import com.ironic7.wavefm.data.StationRepository
import com.ironic7.wavefm.model.FmBandConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `frequency snapping clamps and rounds cleanly to 0_1 MHz steps`() {
        assertEquals(87.5f, FmBandConfig.snapFrequency(80.0f), 0.001f)
        assertEquals(108.0f, FmBandConfig.snapFrequency(115.2f), 0.001f)
        assertEquals(98.3f, FmBandConfig.snapFrequency(98.34f), 0.001f)
        assertEquals("98.3", FmBandConfig.formatFrequency(98.300003f))
    }

    @Test
    fun `indian station fallback spans FM band and wraps next and previous`() {
        val stations = StationRepository.fallbackStations
        assertTrue(stations.isNotEmpty())
        assertTrue(stations.all { it.location.endsWith(", IN") })
        assertTrue(stations.all { it.frequencyMhz in FmBandConfig.MIN_FREQ_MHZ..FmBandConfig.MAX_FREQ_MHZ })
        assertEquals(stations.first(), StationRepository.nextStation(stations.last().frequencyMhz))
        assertEquals(stations.last(), StationRepository.previousStation(stations.first().frequencyMhz))
    }

    @Test
    fun `indian genre classifier and stream filter handle Radio Browser entries cleanly`() {
        assertEquals("Devotional", IndianRadioApiClient.classifyIndianGenre("Gurbani Kirtan Live", "sikh,spiritual", "punjabi"))
        assertEquals("News", IndianRadioApiClient.classifyIndianGenre("AIR FM Gold Delhi", "news,akashvani", "hindi"))
        assertEquals("Retro", IndianRadioApiClient.classifyIndianGenre("Vividh Bharati", "oldies,classic", "hindi"))
        assertEquals("Bollywood", IndianRadioApiClient.classifyIndianGenre("Radio Mirchi 98.3", "bollywood,hits", "hindi"))

        assertTrue(IndianRadioApiClient.isSupportedAudioStream("https://air.pc.cdn.bitgravity.com/air/live/pbaudio001/playlist.m3u8", "AAC", true))
        assertTrue(IndianRadioApiClient.isSupportedAudioStream("https://prclive1.listenon.in/Hindi", "MP3", false))
        assertFalse(IndianRadioApiClient.isSupportedAudioStream("mms://legacy.radio.in/stream", "WMA", false))
        assertFalse(IndianRadioApiClient.isSupportedAudioStream("https://example.com/playlist.pls", "MP3", false))
    }
}
