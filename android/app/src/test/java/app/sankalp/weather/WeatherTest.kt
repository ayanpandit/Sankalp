package app.sankalp.weather

import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherTest {
    @Test fun wmoCodesCoverCloudsFogPrecipitationAndStorms() {
        val groups = mapOf(
            Sky.Sun to listOf(0, 1), Sky.Cloud to listOf(2, 3), Sky.Fog to listOf(45, 48),
            Sky.Drizzle to listOf(51, 53, 55), Sky.Ice to listOf(56, 57, 66, 67),
            Sky.Rain to listOf(61, 63, 65, 80, 81, 82), Sky.Snow to listOf(71, 73, 75, 77, 85, 86),
            Sky.Storm to listOf(95), Sky.Hail to listOf(96, 99)
        )
        groups.forEach { (sky, codes) -> codes.forEach { assertEquals(sky, condition(it, true, 12.0)) } }
        assertEquals(Sky.Clear, condition(0, false, 0.0))
        assertEquals(Sky.Wind, condition(1, true, 40.0))
        assertEquals(Sky.Storm, condition(95, false, 70.0))
    }
}
