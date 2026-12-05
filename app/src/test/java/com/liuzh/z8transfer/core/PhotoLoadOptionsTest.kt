package com.liuzh.z8transfer.core

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class PhotoLoadOptionsTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val clock = Clock.fixed(Instant.parse("2026-12-04T23:30:00Z"), zone)
    private fun millis(date: String) = LocalDateTime.parse(date).atZone(zone).toInstant().toEpochMilli()
    @Test fun todayUsesPhoneDayAndExcludesTheNextMidnight() {
        val filter = PhotoLoadOptions(PhotoLoadPeriod.TODAY).resolve(clock)
        assertTrue(filter.matches("A.JPG", millis("2026-12-05T00:00:00"), 0))
        assertTrue(filter.matches("B.NEF", millis("2026-12-05T23:59:59"), 0))
        assertFalse(filter.matches("C.JPG", millis("2026-12-04T23:59:59"), 0))
        assertFalse(filter.matches("D.JPG", millis("2026-12-06T00:00:00"), 0))
    }
    @Test fun yesterdayAndLastWeekHaveInclusiveCalendarDays() {
        val yesterday = PhotoLoadOptions(PhotoLoadPeriod.YESTERDAY).resolve(clock)
        assertTrue(yesterday.matches("A.JPG", millis("2026-12-04T12:00:00"), 0))
        assertFalse(yesterday.matches("A.JPG", millis("2026-12-05T12:00:00"), 0))
        val week = PhotoLoadOptions(PhotoLoadPeriod.LAST_WEEK).resolve(clock)
        assertTrue(week.matches("A.JPG", millis("2026-11-29T00:00:00"), 0))
        assertFalse(week.matches("A.JPG", millis("2026-11-28T23:59:59"), 0))
    }
    @Test fun dayBoundsRespectDaylightSavingRatherThanAdding24Hours() {
        val ny = ZoneId.of("America/New_York")
        val filter = PhotoLoadOptions(PhotoLoadPeriod.CUSTOM, firstDay = LocalDate.of(2026, 3, 8), lastDay = LocalDate.of(2026, 3, 8))
            .resolve(Clock.fixed(Instant.parse("2026-03-08T12:00:00Z"), ny))
        assertEquals(23 * 60 * 60 * 1000L, filter.until!! - filter.from!!)
    }
    @Test fun unknownDatesAreExcludedFromADateRangeAndModificationTimeIsAFallback() {
        val filter = PhotoLoadOptions(PhotoLoadPeriod.TODAY).resolve(clock)
        assertTrue(filter.matches("A.JPG", 0, millis("2026-12-05T12:00:00")))
        assertFalse(filter.matches("A.JPG", 0, 0))
        assertTrue(PhotoLoadOptions().resolve(clock).matches("A.JPG", 0, 0))
    }
    @Test fun formatFilenameAndStorageAreCombined() {
        val filter = PhotoLoadOptions(kind = PhotoLoadKind.RAW, storageId = 2, name = "dsc_").resolve(clock)
        assertTrue(filter.matches("DSC_0001.NEF", 0, 0))
        assertFalse(filter.matches("DSC_0001.JPG", 0, 0))
        assertFalse(filter.matches("OTHER.NEF", 0, 0))
        assertTrue(filter.acceptsStorage(2)); assertFalse(filter.acceptsStorage(1))
        assertTrue(PhotoLoadKind.PHOTOS.accepts(PhotoKind.HEIF))
        assertFalse(PhotoLoadKind.PHOTOS.accepts(PhotoKind.NEV))
        assertTrue(PhotoLoadKind.VIDEOS.accepts(PhotoKind.NEV))
    }
    @Test fun invalidOrReversedCustomDatesAreRejected() {
        assertTrue(runCatching { PhotoLoadOptions(PhotoLoadPeriod.CUSTOM) }.isFailure)
        assertTrue(runCatching { PhotoLoadOptions(PhotoLoadPeriod.CUSTOM, firstDay = LocalDate.of(2026,12,6), lastDay = LocalDate.of(2026,12,5)) }.isFailure)
    }
}
