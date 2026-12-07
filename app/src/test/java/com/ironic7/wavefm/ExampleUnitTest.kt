package com.ironic7.wavefm

import com.ironic7.wavefm.data.IndianRadioApiClient
import com.ironic7.wavefm.data.StationRepository
import com.ironic7.wavefm.model.FmBandConfig
import com.ironic7.wavefm.model.RadioBand
import com.ironic7.wavefm.model.RadioControllerState
import com.ironic7.wavefm.model.RadioMode
import com.ironic7.wavefm.model.RadioStation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
    fun `indian station directory preserves all curated stations and wraps next and previous`() {
        val fallback = StationRepository.fallbackStations
        val active = StationRepository.stations
        assertTrue(fallback.isNotEmpty())
        assertTrue(fallback.all { it.location.endsWith(", IN") })
        assertTrue(fallback.all { it.frequencyMhz in FmBandConfig.MIN_FREQ_MHZ..FmBandConfig.MAX_FREQ_MHZ })

        // Every original curated station must remain present in the merged directory
        fallback.forEach { original ->
            assertTrue(
                "Missing curated station ${original.id}",
                active.any { it.id == original.id },
            )
        }

        // ID-aware next/previous wraps cleanly across FM + AM stations without skipping
        val last = active.last()
        val first = active.first()
        assertEquals(first, StationRepository.nextStation(last.id, last.frequencyMhz))
        assertEquals(last, StationRepository.previousStation(first.id, first.frequencyMhz))
    }

    @Test
    fun `all 7 Bhopal stations are merged cleanly with exact metadata, AM 1593 kHz safety, and search support`() {
        val active = StationRepository.stations
        val expectedBhopalNames = listOf(
            "BIG 92.7 FM (Bhopal)",
            "93.5 Red FM (Bhopal)",
            "94.3 MY FM (Bhopal)",
            "Radio Mirchi 98.3 FM (Bhopal)",
            "Vividh Bharati (Akashvani)",
            "Gyan Vani 104.2 FM",
            "Akashvani Bhopal (All India Radio)",
        )

        val bhopalSearchResults = active.filter { station ->
            station.name.contains("Bhopal", ignoreCase = true) ||
                station.location.contains("Bhopal", ignoreCase = true) ||
                station.displaySubtitle.contains("Bhopal", ignoreCase = true)
        }

        expectedBhopalNames.forEach { expectedName ->
            val match = bhopalSearchResults.firstOrNull { it.name == expectedName }
            assertNotNull("Expected Bhopal station missing from search: $expectedName", match)
            assertEquals("Bhopal, IN", match!!.location)
            assertTrue(match.displaySubtitle.endsWith("Bhopal, IN"))
        }

        // Verify AM 1593 kHz station formatting & FM slider lock safety
        val amStation = active.first { it.id == "bhopal_akashvani_1593" }
        assertTrue(amStation.isAmStation)
        assertEquals(RadioBand.AM, amStation.band)
        assertEquals(1593, amStation.frequencyKhz)
        assertEquals("1593 kHz", amStation.frequencyLabel)
        assertEquals("1593", amStation.displayFrequencyNumber)
        assertEquals("kHz", amStation.displayFrequencyUnit)
        assertTrue(amStation.frequencyMhz in FmBandConfig.MIN_FREQ_MHZ..FmBandConfig.MAX_FREQ_MHZ)

        val amState = RadioControllerState(
            mode = RadioMode.ONLINE,
            currentStation = amStation,
            frequencyMhz = amStation.frequencyMhz,
        )
        assertTrue(amState.isCurrentStationAm)
        assertFalse(amState.isFmSliderEnabled)
        assertEquals("1593", amState.formattedFrequency)

        // Verify Offline FM tuning snaps/highlights all 6 Bhopal FM frequencies
        val expectedOfflineFm = mapOf(
            92.7f to "BIG 92.7 FM (Bhopal)",
            93.5f to "93.5 Red FM (Bhopal)",
            94.3f to "94.3 MY FM (Bhopal)",
            98.3f to "Radio Mirchi 98.3 FM (Bhopal)",
            103.5f to "Vividh Bharati (Akashvani)",
            104.2f to "Gyan Vani 104.2 FM",
        )
        expectedOfflineFm.forEach { (freq, expectedName) ->
            val matched = StationRepository.findOfflineFmStation(freq)
            assertNotNull("Offline FM match missing for $freq MHz", matched)
            assertEquals(expectedName, matched!!.name)
        }
    }

    @Test
    fun `dynamic Radio Browser stream matching and additive merge preserve existing and custom streams`() {
        val candidates = listOf(
            IndianRadioApiClient.LiveStreamCandidate(
                name = "Akashvani Bhopal Live",
                tags = "news,akashvani,bhopal",
                state = "Madhya Pradesh",
                streamUrl = "https://live.example.in/air_bhopal.m3u8",
                bitrateLabel = "64 kbps HLS",
                clickCount = 1200,
            ),
            IndianRadioApiClient.LiveStreamCandidate(
                name = "94.3 MY FM Bhopal",
                tags = "hindi,bollywood,bhopal",
                state = "Madhya Pradesh",
                streamUrl = "https://live.example.in/myfm_bhopal.mp3",
                bitrateLabel = "128 kbps MP3",
                clickCount = 950,
            ),
        )

        val resolvedBhopal = IndianRadioApiClient.resolveBhopalStreams(
            bhopalStations = StationRepository.bhopalStations,
            candidates = candidates,
        )
        assertEquals(
            "https://live.example.in/air_bhopal.m3u8",
            resolvedBhopal.first { it.id == "bhopal_akashvani_1593" }.streamUrl,
        )
        assertEquals(
            "https://live.example.in/myfm_bhopal.mp3",
            resolvedBhopal.first { it.id == "bhopal_my_fm_943" }.streamUrl,
        )

        val custom = RadioStation(
            id = "custom_1",
            name = "My Custom Stream",
            frequencyMhz = 107.9f,
            streamUrl = "https://custom.example.in/stream.mp3",
            genre = "Indie",
            location = "Custom, IN",
            bitrateLabel = "Custom Stream",
            language = "Custom",
        )
        val liveExtra = RadioStation(
            id = "live_extra_1",
            name = "Indore Classic FM",
            frequencyMhz = 96.7f,
            streamUrl = "https://live.example.in/indore.mp3",
            genre = "Retro",
            location = "Indore, IN",
            bitrateLabel = "128 kbps MP3",
            language = "Hindi",
        )

        val merged = StationRepository.mergeDirectory(
            existingOrLive = listOf(liveExtra),
            resolvedBhopal = resolvedBhopal,
            customs = listOf(custom),
        )
        assertTrue(merged.any { it.id == "custom_1" })
        assertTrue(merged.any { it.id == "live_extra_1" })
        assertTrue(merged.any { it.id == "radio_city_911" })
        assertTrue(merged.any { it.id == "bhopal_akashvani_1593" })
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

    @Test
    fun `all 28 Indian States and 8 Union Territories are supported with normalized regional coverage`() {
        assertEquals(28, com.ironic7.wavefm.data.IndianStates.states.size)
        assertEquals(8, com.ironic7.wavefm.data.IndianStates.unionTerritories.size)
        assertEquals(36, com.ironic7.wavefm.data.IndianStates.allRegionsSorted.size)

        // Verify alias & city normalization maps cleanly to canonical Indian state names
        assertEquals(
            "Odisha",
            com.ironic7.wavefm.data.IndianStates.normalizeIndianState("Orissa", "", "", ""),
        )
        assertEquals(
            "Tamil Nadu",
            com.ironic7.wavefm.data.IndianStates.normalizeIndianState("", "Hello FM Chennai", "", "tamil"),
        )
        assertEquals(
            "Madhya Pradesh",
            com.ironic7.wavefm.data.IndianStates.normalizeIndianState("MP", "Akashvani Bhopal", "", "hindi"),
        )
        assertEquals(
            "Puducherry",
            com.ironic7.wavefm.data.IndianStates.normalizeIndianState("Pondicherry", "", "", ""),
        )
        assertEquals(
            "Delhi",
            com.ironic7.wavefm.data.IndianStates.normalizeIndianState("New Delhi", "", "", ""),
        )

        // Verify every single one of the 28 States + 8 UTs has at least one playable station in the merged directory
        val merged = StationRepository.stations
        com.ironic7.wavefm.data.IndianStates.allRegionsSorted.forEach { region ->
            assertTrue(
                "Expected at least one station for region: $region",
                merged.any { it.state.equals(region, ignoreCase = true) },
            )
        }

        // Verify Regional subtitle formatting includes state cleanly
        val regionalStation = RadioStation(
            id = "test_regional_tn",
            name = "Akashvani Chennai",
            frequencyMhz = 101.4f,
            streamUrl = "https://example.in/chennai.m3u8",
            genre = StationRepository.GENRE_REGIONAL,
            location = "Chennai, IN",
            state = "Tamil Nadu",
            bitrateLabel = "64 kbps HLS",
            language = "Tamil",
        )
        assertEquals("Tamil • Chennai, Tamil Nadu", regionalStation.displaySubtitle)
    }

    @Test
    fun `strict regional filtering and circular activeQueue never leak stations from other regions`() {
        try {
            // 1. Select Madhya Pradesh -> MUST contain ONLY Madhya Pradesh stations (including all 7 Bhopal stations)
            val mpQueue = StationRepository.setSelectedRegion("Madhya Pradesh")
            assertTrue("Expected Madhya Pradesh queue to be non-empty", mpQueue.isNotEmpty())
            assertTrue(
                "Expected all 7 Bhopal stations in Madhya Pradesh activeQueue",
                mpQueue.count { it.location.contains("Bhopal", ignoreCase = true) } >= 7,
            )
            assertTrue(
                "Found non-Madhya Pradesh station leaked into Madhya Pradesh queue",
                mpQueue.all { StationRepository.matchesRegion(it, "Madhya Pradesh") },
            )
            assertFalse(
                "Maharashtra station must not appear in Madhya Pradesh queue",
                mpQueue.any { it.id == "radio_city_911" },
            )
            assertFalse(
                "Delhi station must not appear in Madhya Pradesh queue",
                mpQueue.any { it.id == "air_fm_gold" },
            )

            // 2. Verify circular looping (last -> first, first -> last) strictly inside Madhya Pradesh queue
            val mpFirst = mpQueue.first()
            val mpLast = mpQueue.last()
            assertEquals(mpFirst, StationRepository.nextInQueue(mpLast.id))
            assertEquals(mpLast, StationRepository.previousInQueue(mpFirst.id))

            // Walk an entire circular loop forward and ensure every step stays inside Madhya Pradesh
            var cursor = mpFirst
            repeat(mpQueue.size) {
                val next = StationRepository.nextInQueue(cursor.id)
                assertNotNull(next)
                assertTrue(StationRepository.matchesRegion(next!!, "Madhya Pradesh"))
                cursor = next
            }
            assertEquals("Full circular loop should return to start station", mpFirst.id, cursor.id)

            // 3. Switch immediately to Tamil Nadu -> activeQueue rebuilds strictly to Tamil Nadu only
            val tnQueue = StationRepository.setSelectedRegion("Tamil Nadu")
            assertTrue("Expected Tamil Nadu queue to be non-empty", tnQueue.isNotEmpty())
            assertTrue(tnQueue.all { StationRepository.matchesRegion(it, "Tamil Nadu") })
            assertFalse(tnQueue.any { it.location.contains("Bhopal", ignoreCase = true) })
            assertEquals(tnQueue.first(), StationRepository.nextInQueue(tnQueue.last().id))
            assertEquals(tnQueue.last(), StationRepository.previousInQueue(tnQueue.first().id))

            // 4. Verify city-based region matching (e.g. Indore/Ujjain with state="National" resolves to Madhya Pradesh)
            val indoreStation = RadioStation(
                id = "test_indore_city",
                name = "Indore Classic Hits",
                frequencyMhz = 96.7f,
                streamUrl = "https://example.in/indore.mp3",
                genre = "Bollywood",
                location = "Indore, IN",
                state = com.ironic7.wavefm.data.IndianStates.NATIONAL,
                bitrateLabel = "128 kbps MP3",
                language = "Hindi",
            )
            assertTrue(StationRepository.matchesRegion(indoreStation, "Madhya Pradesh"))
            assertFalse(StationRepository.matchesRegion(indoreStation, "Maharashtra"))
        } finally {
            StationRepository.setSelectedRegion(com.ironic7.wavefm.data.IndianStates.ALL_STATES)
        }
    }
}
