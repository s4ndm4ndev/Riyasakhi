package com.rhythmcoders.riyasakhi.data

import com.rhythmcoders.riyasakhi.data.db.Converters
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConvertersTest {
    private val c = Converters()

    @Test fun dateRoundTrip() {
        val d = LocalDate.of(2026, 2, 28)
        assertEquals(d, c.epochDayToDate(c.dateToEpochDay(d)))
        assertNull(c.dateToEpochDay(null))
    }

    @Test fun instantRoundTrip() {
        val i = Instant.ofEpochMilli(1_780_000_000_123)
        assertEquals(i, c.millisToInstant(c.instantToMillis(i)))
    }

    @Test fun photoPathsRoundTripIncludingAwkwardCharacters() {
        val paths = listOf("photos/a.jpg", "photos/b \"quoted\", name.jpg")
        assertEquals(paths, c.jsonToStringList(c.stringListToJson(paths)))
        assertEquals(emptyList<String>(), c.jsonToStringList(c.stringListToJson(emptyList())))
    }
}
