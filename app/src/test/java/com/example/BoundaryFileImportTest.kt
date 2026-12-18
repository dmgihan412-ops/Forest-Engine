package com.example

import com.example.domain.ForestryMath
import com.example.domain.PlantationMappingEngine
import com.example.data.BlockInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BoundaryFileImportTest {

    private val sampleKml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <kml xmlns="http://www.opengis.net/kml/2.2">
          <Document>
            <Placemark>
              <name>Middeniya Block 1</name>
              <Polygon>
                <outerBoundaryIs>
                  <LinearRing>
                    <coordinates>
                      80.40215,6.45382,0 80.40482,6.45565,120
                      80.40674,6.45475,115 80.40618,6.45218,110
                      80.40365,6.45132,105 80.40215,6.45382,0
                    </coordinates>
                  </LinearRing>
                </outerBoundaryIs>
              </Polygon>
            </Placemark>
          </Document>
        </kml>
    """.trimIndent()

    @Test
    fun `parse KML polygon and run downstream plot and coupe steps`() {
        val res = ForestryMath.parseBoundaryFromFileBytes(
            "middeniya.kml",
            sampleKml.toByteArray(StandardCharsets.UTF_8)
        )
        assertEquals("KML", res.formatLabel)
        assertNull(res.error)
        assertEquals(5, res.coords.size)
        assertEquals(6.45382, res.coords[0].lat, 1e-5)
        assertEquals(80.40215, res.coords[0].lng, 1e-5)
        assertTrue(!res.coords[0].easting.isNullOrBlank())

        val metrics = ForestryMath.calculatePolygonMetrics(res.coords)
        assertTrue(metrics.areaHa in 10.0..30.0)

        val plots = ForestryMath.generateOptimalInteriorPlots(res.coords, 4)
        assertEquals(4, plots.size)

        val block = BlockInfo(boundaryCoords = res.coords, plannedPlots = plots, coupeCount = 3)
        val coupes = PlantationMappingEngine.partitionPlantationIntoCoupes(block, 3)
        assertEquals(3, coupes.size)
    }

    @Test
    fun `parse KMZ zipped archive`() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("doc.kml"))
            zos.write(sampleKml.toByteArray(StandardCharsets.UTF_8))
            zos.closeEntry()
        }
        val res = ForestryMath.parseBoundaryFromFileBytes("middeniya.kmz", baos.toByteArray())
        assertEquals("KMZ", res.formatLabel)
        assertNull(res.error)
        assertEquals(5, res.coords.size)
    }

    @Test
    fun `parse GPX GeoJSON and labeled CSV`() {
        val gpx = """<gpx><trk><trkseg><trkpt lat="6.45382" lon="80.40215"/><trkpt lat="6.45565" lon="80.40482"/><trkpt lat="6.45475" lon="80.40674"/></trkseg></trk></gpx>"""
        val gpxRes = ForestryMath.parseBoundaryFromFileBytes("walk.gpx", gpx.toByteArray())
        assertEquals("GPX", gpxRes.formatLabel)
        assertEquals(3, gpxRes.coords.size)

        val geojson = """{"type":"Polygon","coordinates":[[[80.40215,6.45382],[80.40482,6.45565],[80.40674,6.45475],[80.40215,6.45382]]]}"""
        val gjRes = ForestryMath.parseBoundaryFromFileBytes("block.geojson", geojson.toByteArray())
        assertEquals("GeoJSON", gjRes.formatLabel)
        assertEquals(3, gjRes.coords.size)

        val csv = "Point,Easting,Northing\nB1,158901,139529\nB2,159197,139731\nB3,159409,139631"
        val csvRes = ForestryMath.parseBoundaryFromFileBytes("corners.csv", csv.toByteArray())
        assertEquals("CSV", csvRes.formatLabel)
        assertEquals(3, csvRes.coords.size)
    }
}
