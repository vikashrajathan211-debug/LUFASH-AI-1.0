package com.example

import com.example.data.model.CinemaGearCatalog
import com.example.data.model.CinemaLens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CinemaGearCatalogTest {

    @Test
    fun lensCatalogContainsAllTwelveRequestedSeriesWithUniqueIds() {
        val lenses = CinemaGearCatalog.LENSES
        assertEquals(12, lenses.size)
        assertEquals(12, lenses.map { it.id }.toSet().size)

        val names = lenses.map { it.fullName }.toSet()
        val required = listOf(
            "ARRI Signature Prime",
            "ZEISS Supreme Prime",
            "ZEISS CP.3",
            "Cooke S4/i",
            "Cooke S7/i",
            "Canon CN-E",
            "Canon Sumire Prime",
            "Sony CineAlta",
            "Angénieux Optimo Prime",
            "Leica Summilux-C",
            "Atlas Orion Anamorphic",
            "RED Pro Prime"
        )
        required.forEach { expected ->
            assertTrue("Missing lens series: $expected", expected in names)
        }

        lenses.forEach { lens ->
            assertTrue("Empty brand for ${lens.id}", lens.brand.isNotBlank())
            assertTrue("Empty model for ${lens.id}", lens.model.isNotBlank())
            assertTrue("No focal lengths for ${lens.id}", lens.availableFocalLengthsMm.isNotEmpty())
            assertTrue(
                "Primary focal length not in list for ${lens.id}",
                lens.primaryFocalMm in lens.availableFocalLengthsMm
            )
            assertNotNull("Missing real photo resource for ${lens.id}", lens.photoResId)
        }
    }

    @Test
    fun cameraCatalogContainsAllRequestedBodiesAndImaxEmulationWithUniqueIds() {
        val cameras = CinemaGearCatalog.CAMERAS
        assertEquals(11, cameras.size)
        assertEquals(11, cameras.map { it.id }.toSet().size)

        val names = cameras.map { it.fullName }.toSet()
        val required = listOf(
            "ARRI Alexa 35",
            "ARRI Alexa Mini LF",
            "ARRI Alexa 65",
            "RED V-Raptor",
            "RED V-Raptor XL",
            "Sony VENICE 2",
            "Sony FX9",
            "Blackmagic URSA Cine 12K",
            "Blackmagic URSA Mini Pro 12K",
            "Panavision Millennium DXL2"
        )
        required.forEach { expected ->
            assertTrue("Missing camera body: $expected", expected in names)
        }
        assertTrue("Missing IMAX framing emulation profile", cameras.any { it.id == "imax_framing" })

        cameras.forEach { camera ->
            assertTrue("Empty sensor summary for ${camera.id}", camera.sensorSummary.isNotBlank())
            if (camera.id != "imax_framing") {
                assertNotNull("Missing real photo resource for ${camera.id}", camera.photoResId)
            }
        }
    }

    @Test
    fun closestCinemaLensMappingPreservesKnownFocalLengths() {
        val arri = CinemaGearCatalog.findLens("arri_signature_prime")!!
        assertEquals(CinemaLens.MM_35, arri.toClosestCinemaLens(35))
        assertEquals(CinemaLens.MM_14, arri.toClosestCinemaLens(15))
        assertEquals(CinemaLens.MM_85, arri.toClosestCinemaLens(95))
        assertEquals(CinemaLens.MM_135, arri.toClosestCinemaLens(200))
    }
}
