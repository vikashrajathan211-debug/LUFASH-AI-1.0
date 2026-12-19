package com.example

import com.example.data.model.CinemaLens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CinemaLensTest {

    @Test
    fun supportedLensesMatchExpectedFilmFocalLengths() {
        assertEquals(
            setOf("14", "24", "35", "50", "85", "135"),
            CinemaLens.SUPPORTED_MM
        )
        assertTrue(CinemaLens.MM_14.fovDegrees > CinemaLens.MM_35.fovDegrees)
        assertTrue(CinemaLens.MM_35.fovDegrees > CinemaLens.MM_135.fovDegrees)
    }

    @Test
    fun safeFromMmResolvesKnownLensAndDefaultsTo35mm() {
        assertEquals(CinemaLens.MM_85, CinemaLens.safeFromMm("85"))
        assertEquals(CinemaLens.MM_14, CinemaLens.safeFromMm(" 14 "))
        assertEquals(CinemaLens.MM_35, CinemaLens.safeFromMm("99"))
        assertEquals(CinemaLens.MM_35, CinemaLens.safeFromMm(null))
    }
}
