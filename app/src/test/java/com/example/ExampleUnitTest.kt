package com.example

import com.example.data.StationRepository
import com.example.model.FmBandConfig
import org.junit.Assert.assertEquals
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
    fun `station repository spans FM band and wraps next and previous`() {
        val stations = StationRepository.stations
        assertTrue(stations.isNotEmpty())
        assertTrue(stations.all { it.frequencyMhz in FmBandConfig.MIN_FREQ_MHZ..FmBandConfig.MAX_FREQ_MHZ })
        assertEquals(stations.first(), StationRepository.nextStation(stations.last().frequencyMhz))
        assertEquals(stations.last(), StationRepository.previousStation(stations.first().frequencyMhz))
    }
}
