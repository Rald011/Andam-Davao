package com.example.andamdavao

import com.example.andamdavao.utils.EarthquakeParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EarthquakeParserTest {

    private fun feature(id: String, mag: String, lon: Double, lat: Double, time: Long, type: String = "earthquake") =
        """{"id":"$id","properties":{"mag":$mag,"place":"Test place $id","time":$time,"type":"$type","url":"https://example.org/$id"},
            "geometry":{"coordinates":[$lon,$lat,30.0]}}"""

    private val feed = """
        {"features":[
          ${feature("near_new", "4.8", 126.5, 6.5, 2000L)},
          ${feature("near_old", "5.4", 126.0, 6.9, 1000L)},
          ${feature("near_small", "3.1", 126.0, 6.9, 3000L)},
          ${feature("near_null", "null", 126.0, 6.9, 3000L)},
          ${feature("far_big", "6.5", 139.7, 35.7, 4000L)},
          ${feature("near_blast", "4.5", 126.0, 6.9, 5000L, "quarry blast")}
        ]}
    """.trimIndent()

    @Test
    fun keepsOnlyRealNearbyQuakesNewestFirst() {
        val events = EarthquakeParser.parse(feed)
        assertNotNull(events)
        assertEquals(listOf("near_new", "near_old"), events!!.map { it.id })
    }

    @Test
    fun fillsInDistanceFromDavao() {
        val first = EarthquakeParser.parse(feed)!!.first()
        assertTrue(first.distanceKm in 50.0..300.0)
        assertEquals(4.8, first.magnitude, 0.0)
    }

    @Test
    fun emptyFeedIsAnEmptyListNotAnError() {
        assertEquals(emptyList<Any>(), EarthquakeParser.parse("""{"features":[]}"""))
    }

    @Test
    fun garbageReturnsNull() {
        assertNull(EarthquakeParser.parse("not json"))
    }
}
