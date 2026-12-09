package com.loveconnect.core.network.places

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenPlaceSearchClientTest {

    private val client = OpenPlaceSearchClient()

    @Test
    fun `parses Photon GeoJSON features into labeled place suggestions`() {
        val raw = """
            {
              "type": "FeatureCollection",
              "features": [
                {
                  "geometry": { "type": "Point", "coordinates": [121.0509, 14.5547] },
                  "properties": {
                    "name": "Harlan + Holden Coffee",
                    "street": "High Street South",
                    "city": "Taguig",
                    "country": "Philippines",
                    "osm_key": "amenity",
                    "osm_value": "cafe"
                  }
                },
                {
                  "geometry": { "type": "Point", "coordinates": [120.9842, 14.5995] },
                  "properties": {
                    "name": "Intramuros",
                    "city": "Manila",
                    "country": "Philippines",
                    "osm_key": "tourism",
                    "osm_value": "attraction"
                  }
                }
              ]
            }
        """.trimIndent()

        val results = client.parsePhotonFeatures(raw)
        assertEquals(2, results.size)

        val cafe = results[0]
        assertEquals("Harlan + Holden Coffee", cafe.name)
        assertEquals("Taguig", cafe.city)
        assertEquals("Philippines", cafe.country)
        assertEquals("Cafe", cafe.category)
        assertEquals(14.5547, cafe.latitude, 0.0001)
        assertEquals(121.0509, cafe.longitude, 0.0001)
        assertEquals("High Street South, Taguig, Philippines", cafe.subtitle)

        val spot = results[1]
        assertEquals("Date spot", spot.category)
    }

    @Test
    fun `handles missing fields malformed JSON and filters invalid geometries cleanly`() {
        val malformed = client.parsePhotonFeatures("not json at all")
        assertTrue(malformed.isEmpty())

        val partial = """
            {
              "features": [
                { "geometry": { "coordinates": [121.0] }, "properties": { "name": "Bad coord" } },
                { "geometry": { "coordinates": [121.02, 14.55] }, "properties": { "street": "Ayala Ave" } }
              ]
            }
        """.trimIndent()
        val parsed = client.parsePhotonFeatures(partial)
        assertEquals(1, parsed.size)
        assertEquals("Ayala Ave", parsed.first().name)
        assertEquals("Place", parsed.first().category)
    }
}
