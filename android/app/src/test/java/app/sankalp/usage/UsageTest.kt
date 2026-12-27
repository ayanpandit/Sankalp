package app.sankalp.usage

import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class UsageTest {
    private val rule = AppRule("video", "Video", limit = 25, interval = 10)
    private val noon = ZonedDateTime.parse("2026-12-27T12:00:00+05:30[Asia/Kolkata]")

    @Test fun excludesOtherAppsAndCombinesActivityChanges() {
        val day = DailyUsage(setOf("video", "games"), 0)
        day.foreground("video", 10)
        day.foreground("video", 12)
        day.background("video", 20)
        day.foreground("video", 35)
        day.foreground("other", 50)
        day.foreground("games", 75)
        day.background("other", 80)
        day.foreground("video", 95)
        val totals = day.finish(100)
        assertEquals(mapOf("video" to Usage(30, 2), "games" to Usage(20, 1)), totals)
    }

    @Test fun clipsSpanningSessionAtMidnightAndEndsOnLock() {
        val day = DailyUsage(setOf("video"), 100)
        day.foreground("video", 50)
        day.stop(170)
        day.foreground("video", 180)
        day.background("video", 190)
        assertEquals(Usage(80, 1), day.finish(300)["video"])
    }

    @Test fun thresholdIncludesLimitEvenWhenIntervalDoesNotDivideIt() {
        assertEquals(listOf(0, 10, 20, 25, 30),
            listOf(8, 10, 24, 25, 33).map { rule.threshold(it) })
        assertEquals(listOf(10, 20, 25, 30, 40),
            listOf(8, 10, 24, 25, 33).map { rule.nextThreshold(it) })
    }

    @Test fun guardAgainstIntervalsLongerThanLimit() {
        val short = rule.copy(limit = 5)
        assertEquals(5, short.nextThreshold(0))
        assertEquals(5, short.threshold(7))
        assertEquals(10, short.nextThreshold(7))
    }

    @Test fun ordinaryAndOvernightWindowsIncludeStartAndExcludeEnd() {
        val hours = rule.copy(from = 540, until = 720)
        val night = rule.copy(from = 1200, until = 360)
        assertEquals(noon.toInstant().toEpochMilli(), rule.nextWindow(noon))
        assertEquals(noon.minusHours(3).toInstant().toEpochMilli(), hours.nextWindow(noon.minusHours(3)))
        assertEquals(noon.plusHours(21).toInstant().toEpochMilli(), hours.nextWindow(noon))
        assertEquals(noon.plusHours(8).toInstant().toEpochMilli(), night.nextWindow(noon))
        assertEquals(noon.minusHours(8).toInstant().toEpochMilli(), night.nextWindow(noon.minusHours(8)))
    }
}
