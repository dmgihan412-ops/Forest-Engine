package com.example

import com.example.data.*
import com.example.domain.ForestryMath
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class ForestryMathTest {

    @Test
    fun epsg5234RoundTripConversion_isAccurate() {
        val lat = 6.45382
        val lon = 80.40215
        val (e, n) = ForestryMath.convertWgs84ToEpsg5234(lat, lon)
        val (latBack, lonBack) = ForestryMath.convertEpsg5234ToWgs84(e.toDouble(), n.toDouble())
        assertTrue(abs(lat - latBack) < 0.0001)
        assertTrue(abs(lon - lonBack) < 0.0001)
    }

    @Test
    fun demoBoundaryPolygon_computesPositiveAreaAndOptimalPlots() {
        val metrics = ForestryMath.calculatePolygonMetrics(ForestryMath.DEMO_BOUNDARY)
        assertEquals(6, metrics.pointCount)
        assertTrue(metrics.areaHa > 10.0)
        val plots = ForestryMath.generateOptimalInteriorPlots(ForestryMath.DEMO_BOUNDARY, 4)
        assertEquals(4, plots.size)
        val route = ForestryMath.computeShortestRoute(plots, 1, null)
        assertEquals(4, route.orderedPlots.size)
        assertTrue(route.totalDistanceM > 0.0)
    }

    @Test
    fun plotCalculations_computeBaVolumeAndMeanHeight() {
        val plot = ForestryMath.createEmptyPlot(1).let { base ->
            val updatedTrees = base.trees.map { t ->
                when (t.treeNo) {
                    1 -> t.copy(dbhCm = 30.0, heightM = 20.0)
                    2 -> t.copy(dbhCm = 40.0, heightM = 24.0, isDamaged = true)
                    else -> t
                }
            }
            base.copy(trees = updatedTrees)
        }
        val (_, calc) = ForestryMath.recalculatePlotTrees(plot)
        assertEquals(2, calc.totalTrees)
        assertEquals(1, calc.damagedTrees)
        assertEquals(22.0, calc.calculatedMeanHeightM, 0.01)
        assertTrue(calc.totalBasalAreaM2 > 0.19)
        assertTrue(calc.totalTimberVolumeM3 > 2.0)
    }

    @Test
    fun coupeOfficerRole_isStrictlyRestrictedFromArmAndAdmin() {
        assertEquals("Coupe Officer", OfficerRole.COUPE_OFFICER.designation)
        assertFalse(OfficerRole.COUPE_OFFICER.canAccessArm)
        assertFalse(OfficerRole.COUPE_OFFICER.canAccessAdmin)

        assertTrue(OfficerRole.ASSISTANT_REGIONAL_MANAGER.canAccessArm)
        assertFalse(OfficerRole.ASSISTANT_REGIONAL_MANAGER.canAccessAdmin)

        assertTrue(OfficerRole.ADMIN.canAccessArm)
        assertTrue(OfficerRole.ADMIN.canAccessAdmin)
    }

    @Test
    fun parseKmlBoundaryDetails_preservesExactConcaveSequenceAndExtractsPointMarkers() {
        val kml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <kml xmlns="http://www.opengis.net/kml/2.2">
              <Document>
                <Placemark>
                  <name>13F</name>
                  <Point><coordinates>80.40450,6.45350,115</coordinates></Point>
                </Placemark>
                <Placemark>
                  <name>Plantation Compartment</name>
                  <Polygon>
                    <outerBoundaryIs>
                      <LinearRing>
                        <coordinates>
                          80.40200,6.45300,0
                          80.40500,6.45300,0
                          80.40500,6.45600,0
                          80.40350,6.45450,0
                          80.40200,6.45600,0
                          80.40200,6.45300,0
                        </coordinates>
                      </LinearRing>
                    </outerBoundaryIs>
                  </Polygon>
                </Placemark>
              </Document>
            </kml>
        """.trimIndent()

        val parsed = ForestryMath.parseKmlBoundaryDetails(kml)
        assertNull(parsed.error)
        assertEquals(5, parsed.coords.size)
        // Exact concave notch vertex #4 preserved in sequence (never convex-hulled or sorted)
        assertEquals(6.45450, parsed.coords[3].lat, 1e-6)
        assertEquals(80.40350, parsed.coords[3].lng, 1e-6)
        // Named Point marker preserved separately
        assertEquals(1, parsed.pointMarkers.size)
        assertEquals("13F", parsed.pointMarkers[0].name)
        assertEquals(6.45350, parsed.pointMarkers[0].lat, 1e-6)
        assertEquals(80.40450, parsed.pointMarkers[0].lng, 1e-6)

        val validation = ForestryMath.validateBoundaryGeometry(parsed.coords)
        assertTrue(validation.valid)
        assertTrue(validation.areaM2 > 1.0)
    }

    @Test
    fun parseKmlBoundaryDetails_rejectsCollinearVertices() {
        val collinearKml = """
            <kml><Document><Placemark><Polygon><outerBoundaryIs><LinearRing>
              <coordinates>
                80.40000,6.45000,0 80.40100,6.45000,0 80.40200,6.45000,0 80.40000,6.45000,0
              </coordinates>
            </LinearRing></outerBoundaryIs></Polygon></Placemark></Document></kml>
        """.trimIndent()

        val parsed = ForestryMath.parseKmlBoundaryDetails(collinearKml)
        assertNotNull(parsed.error)
        assertTrue(parsed.error!!.contains("collinear", ignoreCase = true) || parsed.error!!.contains("area", ignoreCase = true))
    }

    @Test
    fun parseKmlBoundaryDetails_preservesOrderedPointPlacemarksSequence() {
        val kml = """
            <kml><Document>
              <Placemark><name>Corner 1</name><Point><coordinates>80.4020,6.4530,0</coordinates></Point></Placemark>
              <Placemark><name>Corner 2</name><Point><coordinates>80.4050,6.4530,0</coordinates></Point></Placemark>
              <Placemark><name>Corner 3</name><Point><coordinates>80.4050,6.4555,0</coordinates></Point></Placemark>
              <Placemark><name>Corner 4</name><Point><coordinates>80.4020,6.4555,0</coordinates></Point></Placemark>
            </Document></kml>
        """.trimIndent()

        val parsed = ForestryMath.parseKmlBoundaryDetails(kml)
        assertNull(parsed.error)
        assertEquals(4, parsed.coords.size)
        assertEquals(6.4530, parsed.coords[0].lat, 1e-6)
        assertEquals(80.4050, parsed.coords[2].lng, 1e-6)
        assertEquals(4, parsed.pointMarkers.size)
        assertEquals("Corner 1", parsed.pointMarkers[0].name)
    }
}
