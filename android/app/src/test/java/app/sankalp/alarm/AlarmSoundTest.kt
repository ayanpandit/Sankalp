package app.sankalp.alarm

import app.sankalp.ui.quietUntil
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AlarmSoundTest {
    private val clip = AlarmClip("quiet-1.audio", "Morning song.mp3", 92_500)
    private val day = LocalDate.of(2026, 12, 27)
    private val zone = ZoneId.of("Asia/Kolkata")
    private val now = day.atTime(23, 30).atZone(zone).toInstant().toEpochMilli()

    @Test fun clockTimeRollsForwardOnceAndKeepsExplicitFutureDays() {
        assertEquals(now + 15 * 60_000L, quietUntil(now, day, 23, 45, zone))
        assertEquals(now + 7 * 3_600_000L, quietUntil(now, day, 6, 30, zone))
        assertEquals(now + 31 * 3_600_000L, quietUntil(now, day.plusDays(2), 6, 30, zone))
        assertEquals(now + 24 * 3_600_000L, quietUntil(now, day, 23, 30, zone))
    }

    @Test fun untilUsesRealElapsedTimeAcrossAClockChange() {
        val berlin = ZoneId.of("Europe/Berlin")
        val spring = LocalDate.of(2026, 3, 29)
        val midnight = spring.atStartOfDay(berlin).toInstant().toEpochMilli()
        assertEquals(midnight + 6 * 3_600_000L, quietUntil(midnight, spring, 7, 0, berlin))
    }

    @Test fun trimmingRespectsSourceAndMinimumLoopLength() {
        assertEquals(clip, clip.trim(-1000, 120_000))
        assertEquals(clip.copy(startMs = 91_500), clip.trim(92_500, 92_500))
        assertEquals(clip.copy(startMs = 11_000, endMs = 12_000), clip.trim(11_000, 11_012))
        assertThrows(IllegalArgumentException::class.java) { clip.copy(lengthMs = 990) }
        assertThrows(IllegalArgumentException::class.java) { AlarmSound(clip, 0) }
    }

    @Test fun aSavedSoundRetainsItsVolumeAndBothClipEdges() {
        val sound = AlarmSound(clip.trim(12_200, 26_700), 75)
        assertEquals(sound, Json.decodeFromString<AlarmSound>(Json.encodeToString(sound)))
    }

    @Test fun notificationWindowMovesAcrossTheWholeTrackWithoutPassingTheEnd() {
        assertEquals(clip.trim(61_000, 66_000), clip.noticeAt(61_000, 5_000))
        assertEquals(clip.trim(91_500, 92_500), clip.noticeAt(99_000, 5_000))
        assertEquals(clip.trim(0, 30_000), clip.noticeAt(-1, 120_000))
        assertEquals(clip.trim(100, 1_100), clip.noticeAt(100, 300))
    }
}
