package com.example.domain

import com.example.data.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.*

/**
 * Exact mathematical & geospatial processing engine for State Timber Corporation (STC).
 * Includes Kandawala Grid (EPSG:5234) <-> WGS84 projection, Shoelace polygon area,
 * optimal interior sample plot placement, 2-opt TSP route optimization, and STC/F1/1 & STC/F1/2 formulas.
 */
object ForestryMath {

    const val WGS84_RADIUS_M = 6378137.0
    const val M3_TO_FT3 = 35.3146667

    fun currentYearString(): String = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR).toString()

    val DEMO_BOUNDARY = listOf(
        BoundaryCoord(6.45382, 80.40215, "158901", "139529"),
        BoundaryCoord(6.45565, 80.40482, "159197", "139731"),
        BoundaryCoord(6.45475, 80.40674, "159409", "139631"),
        BoundaryCoord(6.45218, 80.40618, "159347", "139347"),
        BoundaryCoord(6.45132, 80.40365, "159067", "139252"),
        BoundaryCoord(6.45245, 80.40182, "158865", "139377")
    )

    fun createEmptyPlot(plotNo: Int): PlotData {
        return PlotData(
            id = "plot-$plotNo-${System.currentTimeMillis()}-${(100..999).random()}",
            plotNo = plotNo,
            plotRadiusM = 12.62,
            slopeDegrees = 10.0,
            formFactor = 0.5,
            isNillPlot = false,
            easting = "",
            northing = "",
            stratumId = "",
            trees = (1..30).map { TreeMeasurement(treeNo = it) }
        )
    }

    fun createDefaultPinusStrata(extentHa: Double): List<PinusStratum> {
        val safeExt = max(1.0, extentHa)
        val half = ((safeExt / 2.0) * 100.0).roundToInt() / 100.0
        val rem = ((safeExt - half) * 100.0).roundToInt() / 100.0
        return listOf(
            PinusStratum(
                id = "stratum-a",
                name = "Stratum A: Straight / Flat Trees",
                areaHa = half,
                formFactor = 0.45,
                barkDeductionPct = 12.0,
                slopeDegrees = 0.0
            ),
            PinusStratum(
                id = "stratum-b",
                name = "Stratum B: Curved / Slope Trees",
                areaHa = rem,
                formFactor = 0.35,
                barkDeductionPct = 15.0,
                slopeDegrees = 20.0
            )
        )
    }

    // -------------------------------------------------------------------------
    // Kandawala Grid (EPSG:5234) <-> WGS84 Conversions
    // -------------------------------------------------------------------------

    fun convertWgs84ToEpsg5234(latDeg: Double, lonDeg: Double): Pair<String, String> {
        val d2r = PI / 180.0
        val aW = 6378137.0
        val fW = 1.0 / 298.257223563
        val e2W = 2 * fW - fW * fW

        val latW = latDeg * d2r
        val lonW = lonDeg * d2r
        val sW = sin(latW)
        val cW = cos(latW)
        val nuW = aW / sqrt(1.0 - e2W * sW * sW)

        val xK = nuW * cW * cos(lonW) + 97.0
        val yK = nuW * cW * sin(lonW) - 787.0
        val zK = nuW * (1.0 - e2W) * sW - 86.0

        val a = 6377276.345
        val f = 1.0 / 300.8017
        val e2 = 2 * f - f * f
        val p = hypot(xK, yK)
        val lon = atan2(yK, xK)
        var lat = atan2(zK, p * (1.0 - e2))
        repeat(10) {
            val s = sin(lat)
            val nu = a / sqrt(1.0 - e2 * s * s)
            lat = atan2(zK + e2 * nu * s, p)
        }

        val lat0 = (7.0 + 1.729 / 3600.0) * d2r
        val lon0 = (80.0 + 46.0 / 60.0 + 18.16 / 3600.0) * d2r
        val k0 = 0.9999238418

        fun mArc(phi: Double): Double {
            val e4 = e2 * e2
            val e6 = e4 * e2
            return a * (
                (1 - e2 / 4 - 3 * e4 / 64 - 5 * e6 / 256) * phi -
                    (3 * e2 / 8 + 3 * e4 / 32 + 45 * e6 / 1024) * sin(2 * phi) +
                    (15 * e4 / 256 + 45 * e6 / 1024) * sin(4 * phi) -
                    (35 * e6 / 3072) * sin(6 * phi)
                )
        }

        val ep2 = e2 / (1.0 - e2)
        val sL = sin(lat)
        val cL = cos(lat)
        val tL = tan(lat)
        val nVal = a / sqrt(1.0 - e2 * sL * sL)
        val tVal = tL * tL
        val cVal = ep2 * cL * cL
        val aVal = cL * (lon - lon0)

        val easting = 200000.0 + k0 * nVal * (
            aVal + ((1 - tVal + cVal) * aVal.pow(3)) / 6.0 +
                ((5 - 18 * tVal + tVal * tVal + 72 * cVal - 58 * ep2) * aVal.pow(5)) / 120.0
            )
        val northing = 200000.0 + k0 * (
            mArc(lat) - mArc(lat0) + nVal * tL * (
                aVal * aVal / 2.0 +
                    ((5 - tVal + 9 * cVal + 4 * cVal * cVal) * aVal.pow(4)) / 24.0 +
                    ((61 - 58 * tVal + tVal * tVal + 600 * cVal - 330 * ep2) * aVal.pow(6)) / 720.0
                )
            )
        return easting.roundToLong().toString() to northing.roundToLong().toString()
    }

    fun convertEpsg5234ToWgs84(eIn: Double, nIn: Double): Pair<Double, Double> {
        val d2r = PI / 180.0
        val a = 6377276.345
        val f = 1.0 / 300.8017
        val e2 = 2 * f - f * f
        val ep2 = e2 / (1.0 - e2)

        val lat0 = (7.0 + 1.729 / 3600.0) * d2r
        val lon0 = (80.0 + 46.0 / 60.0 + 18.16 / 3600.0) * d2r
        val k0 = 0.9999238418

        fun mArc(phi: Double): Double {
            val e4 = e2 * e2
            val e6 = e4 * e2
            return a * (
                (1 - e2 / 4 - 3 * e4 / 64 - 5 * e6 / 256) * phi -
                    (3 * e2 / 8 + 3 * e4 / 32 + 45 * e6 / 1024) * sin(2 * phi) +
                    (15 * e4 / 256 + 45 * e6 / 1024) * sin(4 * phi) -
                    (35 * e6 / 3072) * sin(6 * phi)
                )
        }

        val m = mArc(lat0) + (nIn - 200000.0) / k0
        val e1 = (1.0 - sqrt(1.0 - e2)) / (1.0 + sqrt(1.0 - e2))
        val mu = m / (a * (1.0 - e2 / 4 - 3 * e2 * e2 / 64 - 5 * e2 * e2 * e2 / 256))
        val phi1 = mu + (3 * e1 / 2 - 27 * e1.pow(3) / 32) * sin(2 * mu) +
            (21 * e1.pow(2) / 16 - 55 * e1.pow(4) / 32) * sin(4 * mu) +
            (151 * e1.pow(3) / 96) * sin(6 * mu) +
            (1097 * e1.pow(4) / 512) * sin(8 * mu)

        val s1 = sin(phi1)
        val c1 = cos(phi1)
        val t1 = tan(phi1)
        val n1 = a / sqrt(1.0 - e2 * s1 * s1)
        val r1 = a * (1.0 - e2) / (1.0 - e2 * s1 * s1).pow(1.5)
        val tSq = t1 * t1
        val cSq = ep2 * c1 * c1
        val d = (eIn - 200000.0) / (n1 * k0)

        val latK = phi1 - (n1 * t1 / r1) * (
            d * d / 2.0 -
                (5 + 3 * tSq + 10 * cSq - 4 * cSq * cSq - 9 * ep2) * d.pow(4) / 24.0 +
                (61 + 90 * tSq + 298 * cSq + 45 * tSq * tSq - 252 * ep2 - 3 * cSq * cSq) * d.pow(6) / 720.0
            )
        val lonK = lon0 + (
            d - (1 + 2 * tSq + cSq) * d.pow(3) / 6.0 +
                (5 - 2 * cSq + 28 * tSq - 3 * cSq * cSq + 8 * ep2 + 24 * tSq * tSq) * d.pow(5) / 120.0
            ) / c1

        val sK = sin(latK)
        val cK = cos(latK)
        val nuK = a / sqrt(1.0 - e2 * sK * sK)
        val xW = nuK * cK * cos(lonK) - 97.0
        val yW = nuK * cK * sin(lonK) + 787.0
        val zW = nuK * (1.0 - e2) * sK + 86.0

        val aW = 6378137.0
        val fW = 1.0 / 298.257223563
        val e2W = 2 * fW - fW * fW
        val pW = hypot(xW, yW)
        val lonW = atan2(yW, xW)
        var latW = atan2(zW, pW * (1.0 - e2W))
        repeat(10) {
            val s = sin(latW)
            val nu = aW / sqrt(1.0 - e2W * s * s)
            latW = atan2(zW + e2W * nu * s, pW)
        }

        val rLat = ((latW / d2r) * 1_000_000.0).roundToLong() / 1_000_000.0
        val rLon = ((lonW / d2r) * 1_000_000.0).roundToLong() / 1_000_000.0
        return rLat to rLon
    }

    fun enrichBoundaryFromWgs84(lat: Double, lng: Double): BoundaryCoord {
        val cLat = (lat * 1_000_000.0).roundToLong() / 1_000_000.0
        val cLng = (lng * 1_000_000.0).roundToLong() / 1_000_000.0
        val inLk = cLat in 5.5..10.2 && cLng in 79.2..82.2
        val grid = if (inLk) convertWgs84ToEpsg5234(cLat, cLng) else null
        return BoundaryCoord(cLat, cLng, grid?.first, grid?.second)
    }

    fun enrichBoundaryFromEpsg5234(eIn: Double, nIn: Double): BoundaryCoord? {
        val eInt = eIn.roundToLong()
        val nInt = nIn.roundToLong()
        if (eInt !in 10000..700000 || nInt !in 10000..700000) return null
        val (lat, lng) = convertEpsg5234ToWgs84(eInt.toDouble(), nInt.toDouble())
        if (lat.isNaN() || lng.isNaN()) return null
        return BoundaryCoord(lat, lng, eInt.toString(), nInt.toString())
    }

    fun formatBoundaryText(coords: List<BoundaryCoord>, mode: BoundaryCoordMode): String {
        return coords.joinToString("\n") { c ->
            if (mode == BoundaryCoordMode.EPSG5234 && !c.easting.isNullOrBlank() && !c.northing.isNullOrBlank()) {
                "${c.easting}, ${c.northing}"
            } else {
                "${c.lat}, ${c.lng}"
            }
        }
    }

    fun parseBoundaryCoordsText(raw: String): List<BoundaryCoord> {
        val out = mutableListOf<BoundaryCoord>()
        val labelRegex = Regex("(?:easting|northing|lat|lng|lon|e|n)\\s*[:=]?", RegexOption.IGNORE_CASE)
        val cardinalRegex = Regex("[°NSWEnswe]")
        val splitRegex = Regex("[,\\t;\\s/|]+")
        raw.lines().forEach { line ->
            val cleaned = line.replace(labelRegex, " ").replace(cardinalRegex, "").trim()
            val parts = cleaned.split(splitRegex).map { it.trim().trim('"', '\'') }.filter { it.isNotEmpty() }
            val nums = parts.mapNotNull { it.toDoubleOrNull() }
            // Accept either raw numeric pair or "Label, v1, v2" rows (e.g., CSV point tables)
            val v1 = nums.getOrNull(0)
            val v2 = nums.getOrNull(1)
            if (v1 != null && v2 != null) {
                if (abs(v1) > 90.0 || abs(v2) > 180.0) {
                    enrichBoundaryFromEpsg5234(v1, v2)?.let { out.add(it) }
                } else if (v1 in -90.0..90.0 && v2 in -180.0..180.0) {
                    out.add(enrichBoundaryFromWgs84(v1, v2))
                }
            }
        }
        return out
    }

    data class BoundaryImportResult(
        val coords: List<BoundaryCoord>,
        val formatLabel: String,
        val error: String? = null,
        val pointMarkers: List<KmlPointMarker> = emptyList()
    )

    data class BoundaryValidationResult(
        val valid: Boolean,
        val areaM2: Double,
        val coords: List<BoundaryCoord>,
        val error: String? = null
    )

    data class KmlParseResult(
        val coords: List<BoundaryCoord>,
        val pointMarkers: List<KmlPointMarker> = emptyList(),
        val error: String? = null
    )

    private fun deduplicateBoundaryRing(coords: List<BoundaryCoord>, closeRingDuplicate: Boolean = true): List<BoundaryCoord> {
        if (coords.isEmpty()) return emptyList()
        val deduped = mutableListOf<BoundaryCoord>()
        coords.forEach { pt ->
            if (!pt.lat.isFinite() || !pt.lng.isFinite() || pt.lat !in -90.0..90.0 || pt.lng !in -180.0..180.0) {
                return@forEach
            }
            val prev = deduped.lastOrNull()
            if (prev == null || haversineM(prev.lat, prev.lng, pt.lat, pt.lng) > 0.5) {
                deduped.add(pt)
            }
        }
        if (closeRingDuplicate && deduped.size > 3) {
            val first = deduped.first()
            val last = deduped.last()
            if (haversineM(first.lat, first.lng, last.lat, last.lng) < 1.0) {
                deduped.removeAt(deduped.lastIndex)
            }
        }
        return deduped
    }

    fun validateBoundaryGeometry(coords: List<BoundaryCoord>): BoundaryValidationResult {
        if (coords.isEmpty()) {
            return BoundaryValidationResult(
                valid = false,
                areaM2 = 0.0,
                coords = emptyList(),
                error = "No boundary GPS coordinates supplied."
            )
        }
        coords.forEachIndexed { idx, p ->
            if (!p.lat.isFinite() || !p.lng.isFinite() || p.lat !in -90.0..90.0 || p.lng !in -180.0..180.0) {
                return BoundaryValidationResult(
                    valid = false,
                    areaM2 = 0.0,
                    coords = emptyList(),
                    error = "Invalid GPS coordinate at vertex #${idx + 1}."
                )
            }
        }
        val clean = deduplicateBoundaryRing(coords, closeRingDuplicate = true)
        if (clean.size < 3) {
            return BoundaryValidationResult(
                valid = false,
                areaM2 = 0.0,
                coords = clean,
                error = "Boundary polygon requires at least 3 distinct GPS vertices (found ${clean.size} after deduplication)."
            )
        }
        val m = calculatePolygonMetrics(clean)
        if (!m.areaM2.isFinite() || m.areaM2 <= 1.0) {
            return BoundaryValidationResult(
                valid = false,
                areaM2 = 0.0,
                coords = clean,
                error = "Invalid boundary geometry: GPS coordinates are collinear or form zero area."
            )
        }
        return BoundaryValidationResult(valid = true, areaM2 = m.areaM2, coords = clean, error = null)
    }

    private fun parseKmlCoordTupleList(rawCoords: String, closeRingDuplicate: Boolean = true): List<BoundaryCoord> {
        val list = mutableListOf<BoundaryCoord>()
        val tokens = rawCoords.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        tokens.forEach { tok ->
            val parts = tok.split(',')
            if (parts.size >= 2) {
                val lon = parts[0].trim().toDoubleOrNull()
                val lat = parts[1].trim().toDoubleOrNull()
                if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
                    list.add(enrichBoundaryFromWgs84(lat, lon))
                }
            }
        }
        return deduplicateBoundaryRing(list, closeRingDuplicate)
    }

    /**
     * Parses KML <Polygon> (<outerBoundaryIs>), <LineString>, and <Point> Placemarks strictly in
     * original KML document sequence (never sorting or applying a convex hull), extracts named
     * point markers such as "13F", and validates polygon geometry.
     */
    fun parseKmlBoundaryDetails(kmlText: String): KmlParseResult {
        if (kmlText.isBlank()) {
            return KmlParseResult(emptyList(), emptyList(), "KML file is empty.")
        }
        val outerPolys = mutableListOf<List<BoundaryCoord>>()
        val lineRings = mutableListOf<List<BoundaryCoord>>()
        val orderedPoints = mutableListOf<BoundaryCoord>()
        val pointMarkers = mutableListOf<KmlPointMarker>()

        fun addUniqueMarker(name: String, lat: Double, lng: Double) {
            val cleanName = name.trim()
            if (cleanName.isBlank()) return
            val exists = pointMarkers.any {
                it.name.equals(cleanName, ignoreCase = true) && haversineM(it.lat, it.lng, lat, lng) < 1.0
            }
            if (!exists) pointMarkers.add(KmlPointMarker(name = cleanName, lat = lat, lng = lng))
        }

        // Primary XML DOM parser (namespace-safe, exact element order preserved)
        var xmlParsed = false
        try {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            }
            val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(kmlText.toByteArray(StandardCharsets.UTF_8)))
            xmlParsed = true

            fun localTag(node: org.w3c.dom.Node): String =
                (node.localName ?: node.nodeName).substringAfter(':').lowercase(Locale.US)

            fun elementsByLocalTag(root: org.w3c.dom.Element, target: String): List<org.w3c.dom.Element> {
                val res = mutableListOf<org.w3c.dom.Element>()
                val list = root.getElementsByTagName("*")
                for (i in 0 until list.length) {
                    val el = list.item(i) as? org.w3c.dom.Element ?: continue
                    if (localTag(el) == target) res.add(el)
                }
                return res
            }

            fun childText(parent: org.w3c.dom.Element, tag: String): String {
                val children = parent.childNodes
                for (i in 0 until children.length) {
                    val child = children.item(i) as? org.w3c.dom.Element ?: continue
                    if (localTag(child) == tag) return child.textContent ?: ""
                }
                return ""
            }

            val root = doc.documentElement
            if (root != null) {
                elementsByLocalTag(root, "placemark").forEach { pm ->
                    val pmName = childText(pm, "name").trim()
                    elementsByLocalTag(pm, "polygon").forEach { polyEl ->
                        val outers = elementsByLocalTag(polyEl, "outerboundaryis")
                        val coordEls = if (outers.isNotEmpty()) {
                            outers.flatMap { elementsByLocalTag(it, "coordinates") }
                        } else {
                            elementsByLocalTag(polyEl, "coordinates")
                        }
                        coordEls.forEach { ce ->
                            val pts = parseKmlCoordTupleList(ce.textContent ?: "", closeRingDuplicate = true)
                            if (pts.isNotEmpty()) outerPolys.add(pts)
                        }
                    }
                    elementsByLocalTag(pm, "linestring").forEach { lsEl ->
                        elementsByLocalTag(lsEl, "coordinates").forEach { ce ->
                            val pts = parseKmlCoordTupleList(ce.textContent ?: "", closeRingDuplicate = true)
                            if (pts.isNotEmpty()) lineRings.add(pts)
                        }
                    }
                    elementsByLocalTag(pm, "point").forEach { ptEl ->
                        elementsByLocalTag(ptEl, "coordinates").forEach { ce ->
                            val pts = parseKmlCoordTupleList(ce.textContent ?: "", closeRingDuplicate = false)
                            pts.forEach { p ->
                                orderedPoints.add(p)
                                if (pmName.isNotBlank()) addUniqueMarker(pmName, p.lat, p.lng)
                            }
                        }
                    }
                }
                // Handle KML geometry directly under <Document>/<Folder> without <Placemark>
                if (outerPolys.isEmpty() && lineRings.isEmpty()) {
                    elementsByLocalTag(root, "outerboundaryis").forEach { ob ->
                        elementsByLocalTag(ob, "coordinates").forEach { ce ->
                            val pts = parseKmlCoordTupleList(ce.textContent ?: "", closeRingDuplicate = true)
                            if (pts.isNotEmpty()) outerPolys.add(pts)
                        }
                    }
                }
            }
        } catch (_: Exception) {
            xmlParsed = false
        }

        // Regex fallback for loose/malformed XML fragments
        if (!xmlParsed || (outerPolys.isEmpty() && lineRings.isEmpty() && orderedPoints.isEmpty())) {
            val placemarkRe = Regex("<(?:[a-zA-Z0-9_]+:)?Placemark\\b[^>]*>([\\s\\S]*?)</(?:[a-zA-Z0-9_]+:)?Placemark>", RegexOption.IGNORE_CASE)
            val nameRe = Regex("<(?:[a-zA-Z0-9_]+:)?name\\b[^>]*>([\\s\\S]*?)</(?:[a-zA-Z0-9_]+:)?name>", RegexOption.IGNORE_CASE)
            val polyOuterRe = Regex("<(?:[a-zA-Z0-9_]+:)?outerBoundaryIs\\b[^>]*>[\\s\\S]*?<(?:[a-zA-Z0-9_]+:)?coordinates\\b[^>]*>([\\s\\S]*?)</(?:[a-zA-Z0-9_]+:)?coordinates>", RegexOption.IGNORE_CASE)
            val lineRe = Regex("<(?:[a-zA-Z0-9_]+:)?LineString\\b[^>]*>[\\s\\S]*?<(?:[a-zA-Z0-9_]+:)?coordinates\\b[^>]*>([\\s\\S]*?)</(?:[a-zA-Z0-9_]+:)?coordinates>", RegexOption.IGNORE_CASE)
            val pointRe = Regex("<(?:[a-zA-Z0-9_]+:)?Point\\b[^>]*>[\\s\\S]*?<(?:[a-zA-Z0-9_]+:)?coordinates\\b[^>]*>([\\s\\S]*?)</(?:[a-zA-Z0-9_]+:)?coordinates>", RegexOption.IGNORE_CASE)

            placemarkRe.findAll(kmlText).forEach { pmMatch ->
                val block = pmMatch.groupValues[1]
                val pmName = nameRe.find(block)?.groupValues?.getOrNull(1)?.replace(Regex("<[^>]+>"), "")?.trim().orEmpty()
                polyOuterRe.findAll(block).forEach { m ->
                    val pts = parseKmlCoordTupleList(m.groupValues[1], closeRingDuplicate = true)
                    if (pts.isNotEmpty()) outerPolys.add(pts)
                }
                lineRe.findAll(block).forEach { m ->
                    val pts = parseKmlCoordTupleList(m.groupValues[1], closeRingDuplicate = true)
                    if (pts.isNotEmpty()) lineRings.add(pts)
                }
                pointRe.findAll(block).forEach { m ->
                    val pts = parseKmlCoordTupleList(m.groupValues[1], closeRingDuplicate = false)
                    pts.forEach { p ->
                        orderedPoints.add(p)
                        if (pmName.isNotBlank()) addUniqueMarker(pmName, p.lat, p.lng)
                    }
                }
            }
        }

        if (outerPolys.isEmpty() && lineRings.isEmpty() && orderedPoints.isEmpty()) {
            val anyCoordRegex = Regex("<(?:[a-zA-Z0-9_]+:)?coordinates\\b[^>]*>([\\s\\S]*?)</(?:[a-zA-Z0-9_]+:)?coordinates>", RegexOption.IGNORE_CASE)
            val blocks = anyCoordRegex.findAll(kmlText).map { parseKmlCoordTupleList(it.groupValues[1], closeRingDuplicate = false) }.filter { it.isNotEmpty() }.toList()
            val multi = blocks.firstOrNull { it.size >= 3 }
            if (multi != null) outerPolys.add(deduplicateBoundaryRing(multi, closeRingDuplicate = true))
            else orderedPoints.addAll(blocks.flatten())
        }

        if (outerPolys.isEmpty() && lineRings.isEmpty() && orderedPoints.isEmpty()) {
            val gxCoordRegex = Regex(
                "<(?:[a-zA-Z0-9_]+:)?coord\\b[^>]*>\\s*([-+0-9.]+)\\s+([-+0-9.]+)(?:\\s+[-+0-9.]+)?\\s*</(?:[a-zA-Z0-9_]+:)?coord>",
                RegexOption.IGNORE_CASE
            )
            gxCoordRegex.findAll(kmlText).forEach { m ->
                val lon = m.groupValues[1].toDoubleOrNull()
                val lat = m.groupValues[2].toDoubleOrNull()
                if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
                    orderedPoints.add(enrichBoundaryFromWgs84(lat, lon))
                }
            }
        }

        val boundaryCandidate: List<BoundaryCoord> = when {
            outerPolys.isNotEmpty() -> outerPolys.maxByOrNull { calculatePolygonMetrics(it).areaM2 } ?: outerPolys.first()
            lineRings.isNotEmpty() -> deduplicateBoundaryRing(lineRings.maxByOrNull { it.size } ?: emptyList(), closeRingDuplicate = true)
            orderedPoints.isNotEmpty() -> deduplicateBoundaryRing(orderedPoints, closeRingDuplicate = true)
            else -> emptyList()
        }

        if (boundaryCandidate.isEmpty()) {
            return KmlParseResult(emptyList(), pointMarkers, "No valid <coordinates> found in KML file.")
        }
        val validation = validateBoundaryGeometry(boundaryCandidate)
        return KmlParseResult(
            coords = if (validation.valid) validation.coords else boundaryCandidate,
            pointMarkers = pointMarkers,
            error = if (validation.valid) null else validation.error
        )
    }

    fun parseKmlBoundaryText(kmlText: String): List<BoundaryCoord> = parseKmlBoundaryDetails(kmlText).coords

    private fun parseGpxBoundaryText(gpxText: String): List<BoundaryCoord> {
        fun extractTagPoints(tag: String): List<BoundaryCoord> {
            val tagRegex = Regex("<(?:[a-zA-Z0-9_]+:)?$tag\\b([^>]*)>", RegexOption.IGNORE_CASE)
            val latRegex = Regex("""lat\s*=\s*["']([-+0-9.]+)["']""", RegexOption.IGNORE_CASE)
            val lonRegex = Regex("""lon\s*=\s*["']([-+0-9.]+)["']""", RegexOption.IGNORE_CASE)
            val pts = mutableListOf<BoundaryCoord>()
            tagRegex.findAll(gpxText).forEach { m ->
                val attrs = m.groupValues[1]
                val lat = latRegex.find(attrs)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                val lon = lonRegex.find(attrs)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
                    pts.add(enrichBoundaryFromWgs84(lat, lon))
                }
            }
            return deduplicateBoundaryRing(pts)
        }
        val trk = extractTagPoints("trkpt")
        if (trk.isNotEmpty()) return trk
        val rte = extractTagPoints("rtept")
        if (rte.isNotEmpty()) return rte
        return extractTagPoints("wpt")
    }

    private fun extractGeoJsonCoords(arr: JSONArray?): List<BoundaryCoord> {
        if (arr == null) return emptyList()
        val pts = mutableListOf<BoundaryCoord>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONArray(i) ?: continue
            if (item.length() >= 2) {
                val lon = item.optDouble(0, Double.NaN)
                val lat = item.optDouble(1, Double.NaN)
                if (!lat.isNaN() && !lon.isNaN() && lat in -90.0..90.0 && lon in -180.0..180.0) {
                    pts.add(enrichBoundaryFromWgs84(lat, lon))
                }
            }
        }
        return deduplicateBoundaryRing(pts)
    }

    private fun extractGeoJsonGeometryRings(geom: JSONObject?): List<List<BoundaryCoord>> {
        if (geom == null) return emptyList()
        val type = geom.optString("type", "")
        val coords = geom.optJSONArray("coordinates") ?: return emptyList()
        return when (type.lowercase(Locale.US)) {
            "polygon" -> listOfNotNull(extractGeoJsonCoords(coords.optJSONArray(0)).takeIf { it.isNotEmpty() })
            "multipolygon" -> {
                val out = mutableListOf<List<BoundaryCoord>>()
                for (i in 0 until coords.length()) {
                    val poly = coords.optJSONArray(i)
                    val ring = extractGeoJsonCoords(poly?.optJSONArray(0))
                    if (ring.isNotEmpty()) out.add(ring)
                }
                out
            }
            "linestring", "multipoint" -> listOfNotNull(extractGeoJsonCoords(coords).takeIf { it.isNotEmpty() })
            "point" -> {
                val lon = coords.optDouble(0, Double.NaN)
                val lat = coords.optDouble(1, Double.NaN)
                if (!lat.isNaN() && !lon.isNaN() && lat in -90.0..90.0 && lon in -180.0..180.0) {
                    listOf(listOf(enrichBoundaryFromWgs84(lat, lon)))
                } else emptyList()
            }
            else -> emptyList()
        }
    }

    private fun parseGeoJsonBoundaryText(jsonText: String): List<BoundaryCoord> {
        return try {
            val obj = JSONObject(jsonText)
            val rings = mutableListOf<List<BoundaryCoord>>()
            when (obj.optString("type", "").lowercase(Locale.US)) {
                "featurecollection" -> {
                    val features = obj.optJSONArray("features")
                    val pointFeatures = mutableListOf<BoundaryCoord>()
                    if (features != null) {
                        for (i in 0 until features.length()) {
                            val feat = features.optJSONObject(i) ?: continue
                            val geom = feat.optJSONObject("geometry")
                            val gType = geom?.optString("type", "")?.lowercase(Locale.US)
                            val extracted = extractGeoJsonGeometryRings(geom)
                            if (gType == "point") {
                                extracted.firstOrNull()?.firstOrNull()?.let { pointFeatures.add(it) }
                            } else {
                                rings.addAll(extracted)
                            }
                        }
                    }
                    if (rings.isEmpty() && pointFeatures.isNotEmpty()) {
                        rings.add(deduplicateBoundaryRing(pointFeatures))
                    }
                }
                "feature" -> rings.addAll(extractGeoJsonGeometryRings(obj.optJSONObject("geometry")))
                else -> rings.addAll(extractGeoJsonGeometryRings(obj))
            }
            val best = rings.filter { it.size >= 3 }.maxByOrNull { calculatePolygonMetrics(it).areaM2 }
                ?: rings.maxByOrNull { it.size }
            best ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseBoundaryFromFileBytes(fileName: String?, bytes: ByteArray): BoundaryImportResult {
        if (bytes.isEmpty()) {
            return BoundaryImportResult(emptyList(), "Empty file", "Selected file is empty.")
        }
        val lowerName = (fileName ?: "").lowercase(Locale.US)
        val isZipHeader = bytes.size >= 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
        if (lowerName.endsWith(".kmz") || isZipHeader) {
            try {
                ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                    var entry = zis.nextEntry
                    var bestKmlText: String? = null
                    while (entry != null) {
                        val eName = entry.name.lowercase(Locale.US)
                        if (!entry.isDirectory && eName.endsWith(".kml")) {
                            val content = zis.readBytes().toString(StandardCharsets.UTF_8)
                            if (eName == "doc.kml" || eName.endsWith("/doc.kml")) {
                                bestKmlText = content
                                break
                            }
                            if (bestKmlText == null) bestKmlText = content
                        }
                        entry = zis.nextEntry
                    }
                    if (bestKmlText != null) {
                        val kmlRes = parseKmlBoundaryDetails(bestKmlText!!)
                        return if (kmlRes.coords.isNotEmpty() && kmlRes.error == null) {
                            BoundaryImportResult(kmlRes.coords, "KMZ", null, kmlRes.pointMarkers)
                        } else if (kmlRes.pointMarkers.isNotEmpty() && kmlRes.coords.isEmpty()) {
                            BoundaryImportResult(emptyList(), "KMZ", kmlRes.error, kmlRes.pointMarkers)
                        } else {
                            BoundaryImportResult(
                                if (kmlRes.coords.size >= 3 && kmlRes.error == null) kmlRes.coords else emptyList(),
                                "KMZ",
                                kmlRes.error ?: "No GPS coordinates found inside KMZ file.",
                                kmlRes.pointMarkers
                            )
                        }
                    }
                }
                return BoundaryImportResult(emptyList(), "KMZ", "No .kml layer found inside KMZ archive.")
            } catch (e: Exception) {
                return BoundaryImportResult(emptyList(), "KMZ", "Failed to read KMZ archive: ${e.message ?: "invalid zip"}")
            }
        }

        val text = bytes.toString(StandardCharsets.UTF_8).trimStart('\uFEFF')
        val trimmed = text.trimStart()
        val isKml = lowerName.endsWith(".kml") ||
            trimmed.contains("<kml", ignoreCase = true) ||
            (trimmed.contains("<coordinates", ignoreCase = true) && trimmed.contains("<placemark", ignoreCase = true)) ||
            trimmed.contains("<linearRing", ignoreCase = true)
        if (isKml) {
            val kmlRes = parseKmlBoundaryDetails(text)
            return if (kmlRes.coords.isNotEmpty() && kmlRes.error == null) {
                BoundaryImportResult(kmlRes.coords, "KML", null, kmlRes.pointMarkers)
            } else {
                BoundaryImportResult(
                    emptyList(),
                    "KML",
                    kmlRes.error ?: "No valid <coordinates> found in KML file.",
                    kmlRes.pointMarkers
                )
            }
        }

        val isGpx = lowerName.endsWith(".gpx") || trimmed.contains("<gpx", ignoreCase = true)
        if (isGpx) {
            val pts = parseGpxBoundaryText(text)
            return if (pts.isNotEmpty()) {
                BoundaryImportResult(pts, "GPX")
            } else {
                BoundaryImportResult(emptyList(), "GPX", "No valid <trkpt>, <rtept>, or <wpt> coordinates found in GPX file.")
            }
        }

        val isGeoJson = lowerName.endsWith(".geojson") || lowerName.endsWith(".json") || trimmed.startsWith("{")
        if (isGeoJson) {
            val pts = parseGeoJsonBoundaryText(text)
            if (pts.isNotEmpty()) {
                return BoundaryImportResult(pts, "GeoJSON")
            }
            if (lowerName.endsWith(".geojson")) {
                return BoundaryImportResult(emptyList(), "GeoJSON", "No valid coordinates found in GeoJSON file.")
            }
        }

        val csvPts = deduplicateBoundaryRing(parseBoundaryCoordsText(text))
        return if (csvPts.isNotEmpty()) {
            BoundaryImportResult(csvPts, if (lowerName.endsWith(".csv")) "CSV" else "Coordinate File")
        } else {
            BoundaryImportResult(
                emptyList(),
                "Coordinate File",
                "Could not read GPS coordinates from file. Supported: .kml, .kmz, .gpx, .geojson, .csv, .txt."
            )
        }
    }

    // -------------------------------------------------------------------------
    // Polygon Metrics, Plot Placement & TSP Routing
    // -------------------------------------------------------------------------

    fun getBoundaryCentroid(coords: List<BoundaryCoord>): Pair<Double, Double> {
        if (coords.isEmpty()) return 6.85 to 80.5
        return coords.map { it.lat }.average() to coords.map { it.lng }.average()
    }

    fun calculatePolygonMetrics(coords: List<BoundaryCoord>): PolygonMetrics {
        val n = coords.size
        val (cLat, cLng) = getBoundaryCentroid(coords)
        if (n < 3) return PolygonMetrics(0.0, 0.0, 0.0, 0.0, n, cLat, cLng)
        val d2r = PI / 180.0
        val latRad0 = cLat * d2r
        val lonRad0 = cLng * d2r
        val cosMeanLat = cos(latRad0)
        val pts = coords.map { c ->
            (WGS84_RADIUS_M * ((c.lng * d2r) - lonRad0) * cosMeanLat) to
                (WGS84_RADIUS_M * ((c.lat * d2r) - latRad0))
        }
        var twiceArea = 0.0
        var perimeterM = 0.0
        for (i in pts.indices) {
            val j = (i + 1) % pts.size
            twiceArea += (pts[i].first * pts[j].second) - (pts[j].first * pts[i].second)
            perimeterM += hypot(pts[j].first - pts[i].first, pts[j].second - pts[i].second)
        }
        val areaM2 = 0.5 * abs(twiceArea)
        val areaHa = areaM2 / 10000.0
        return PolygonMetrics(
            areaM2 = areaM2,
            areaHa = areaHa,
            areaAcres = areaHa * 2.47105381,
            perimeterM = perimeterM,
            pointCount = n,
            centroidLat = cLat,
            centroidLng = cLng
        )
    }

    private data class XY(val x: Double, val y: Double, val edgeDist: Double = 0.0)

    private fun latLngToXY(lat: Double, lng: Double, oLat: Double, oLng: Double): XY {
        val d2r = PI / 180.0
        return XY(
            WGS84_RADIUS_M * ((lng * d2r) - (oLng * d2r)) * cos(oLat * d2r),
            WGS84_RADIUS_M * ((lat * d2r) - (oLat * d2r))
        )
    }

    private fun xyToLatLng(xy: XY, oLat: Double, oLng: Double): Pair<Double, Double> {
        val d2r = PI / 180.0
        val lat = oLat + (xy.y / WGS84_RADIUS_M) * (180.0 / PI)
        val lng = oLng + (xy.x / (WGS84_RADIUS_M * max(1e-6, cos(oLat * d2r)))) * (180.0 / PI)
        return (((lat * 1_000_000.0).roundToLong() / 1_000_000.0) to ((lng * 1_000_000.0).roundToLong() / 1_000_000.0))
    }

    fun haversineM(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val d2r = PI / 180.0
        val dLat = (lat2 - lat1) * d2r
        val dLng = (lng2 - lng1) * d2r
        val h = sin(dLat / 2).pow(2) + cos(lat1 * d2r) * cos(lat2 * d2r) * sin(dLng / 2).pow(2)
        return 2 * WGS84_RADIUS_M * asin(min(1.0, sqrt(h)))
    }

    fun calcBearingDeg(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val d2r = PI / 180.0
        val rLat1 = lat1 * d2r
        val rLat2 = lat2 * d2r
        val dLng = (lng2 - lng1) * d2r
        val y = sin(dLng) * cos(rLat2)
        val x = cos(rLat1) * sin(rLat2) - sin(rLat1) * cos(rLat2) * cos(dLng)
        return ((atan2(y, x) * 180.0) / PI + 360.0) % 360.0
    }

    fun bearingToDir(deg: Double): String {
        val dirs = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        return dirs[((deg / 45.0).roundToInt()) % 8]
    }

    private fun isPointInPoly(pt: XY, poly: List<XY>): Boolean {
        var inside = false
        var j = poly.size - 1
        for (i in poly.indices) {
            val xi = poly[i].x
            val yi = poly[i].y
            val xj = poly[j].x
            val yj = poly[j].y
            if (((yi > pt.y) != (yj > pt.y)) &&
                (pt.x < ((xj - xi) * (pt.y - yi)) / (yj - yi + 1e-12) + xi)
            ) {
                inside = !inside
            }
            j = i
        }
        return inside
    }

    private fun distToEdges(pt: XY, poly: List<XY>): Double {
        var minD = Double.POSITIVE_INFINITY
        for (i in poly.indices) {
            val a = poly[i]
            val b = poly[(i + 1) % poly.size]
            val dx = b.x - a.x
            val dy = b.y - a.y
            val l2 = dx * dx + dy * dy
            val t = if (l2 > 1e-9) (((pt.x - a.x) * dx + (pt.y - a.y) * dy) / l2).coerceIn(0.0, 1.0) else 0.0
            val d = hypot(pt.x - (a.x + t * dx), pt.y - (a.y + t * dy))
            if (d < minD) minD = d
        }
        return minD
    }

    fun generateOptimalInteriorPlots(coords: List<BoundaryCoord>, count: Int): List<PlannedPlot> {
        if (coords.size < 3 || count <= 0) return emptyList()
        val n = count.coerceIn(1, 50)
        val (oLat, oLng) = getBoundaryCentroid(coords)
        val poly = coords.map { latLngToXY(it.lat, it.lng, oLat, oLng) }
        val minX = poly.minOf { it.x }
        val maxX = poly.maxOf { it.x }
        val minY = poly.minOf { it.y }
        val maxY = poly.maxOf { it.y }
        val w = max(1.0, maxX - minX)
        val h = max(1.0, maxY - minY)
        val steps = ceil(sqrt(n * 100.0)).toInt().coerceIn(32, 60)

        val candidates = mutableListOf<XY>()
        for (ix in 0..steps) {
            val x = minX + ((ix + 0.5) / (steps + 1)) * w
            for (iy in 0..steps) {
                val y = minY + ((iy + 0.5) / (steps + 1)) * h
                val pt = XY(x, y)
                if (isPointInPoly(pt, poly)) {
                    candidates.add(pt.copy(edgeDist = distToEdges(pt, poly)))
                }
            }
        }
        if (candidates.isEmpty()) candidates.add(XY(0.0, 0.0, 0.0))

        val buf12 = candidates.filter { it.edgeDist >= 12.62 }
        val pool = if (buf12.size >= n * 3) buf12 else candidates
        val sorted = pool.sortedByDescending { it.edgeDist }
        var centers = mutableListOf(XY(sorted[0].x, sorted[0].y))

        while (centers.size < min(n, pool.size)) {
            var best = pool[0]
            var bestD = -1.0
            for (cd in pool) {
                var md = Double.POSITIVE_INFINITY
                for (ct in centers) {
                    val d = hypot(cd.x - ct.x, cd.y - ct.y)
                    if (d < md) md = d
                }
                if (md > bestD) {
                    bestD = md
                    best = cd
                }
            }
            centers.add(XY(best.x, best.y))
        }
        while (centers.size < n) {
            val fallback = pool[centers.size % pool.size]
            centers.add(XY(fallback.x, fallback.y))
        }

        if (pool.size >= n * 2) {
            repeat(10) {
                val clusters = Array(n) { mutableListOf<XY>() }
                for (pt in pool) {
                    var bi = 0
                    var bd = Double.POSITIVE_INFINITY
                    for (i in centers.indices) {
                        val d = (pt.x - centers[i].x).pow(2) + (pt.y - centers[i].y).pow(2)
                        if (d < bd) {
                            bd = d
                            bi = i
                        }
                    }
                    clusters[bi].add(pt)
                }
                centers = centers.mapIndexed { i, prev ->
                    val cl = clusters[i]
                    if (cl.isEmpty()) prev
                    else {
                        val cx = cl.map { it.x }.average()
                        val cy = cl.map { it.y }.average()
                        val cand = XY(cx, cy)
                        if (isPointInPoly(cand, poly)) cand else XY(cl[0].x, cl[0].y)
                    }
                }.toMutableList()
            }
        }

        centers.sortWith { a, b ->
            if (abs(b.y - a.y) > 25.0) b.y.compareTo(a.y) else a.x.compareTo(b.x)
        }

        val rawPlots = centers.mapIndexed { idx, xy ->
            val (lat, lng) = xyToLatLng(xy, oLat, oLng)
            val inLk = lat in 5.5..10.2 && lng in 79.2..82.2
            val grid = if (inLk) convertWgs84ToEpsg5234(lat, lng) else null
            PlannedPlot(
                plotNo = idx + 1,
                lat = lat,
                lng = lng,
                easting = grid?.first ?: "",
                northing = grid?.second ?: "",
                visitOrder = idx + 1,
                distanceFromPrevM = 0.0
            )
        }
        return computeShortestRoute(rawPlots, 1, null).orderedPlots
    }

    fun computeShortestRoute(
        plots: List<PlannedPlot>,
        startPlotNo: Int,
        userStart: BoundaryCoord?
    ): RouteResult {
        if (plots.isEmpty()) {
            return RouteResult(emptyList(), 0.0, 0.0, null, "—", 0.0)
        }
        if (plots.size == 1) {
            val p = plots[0]
            val sLeg = if (userStart != null) haversineM(userStart.lat, userStart.lng, p.lat, p.lng) else 0.0
            val sBrg = if (userStart != null) calcBearingDeg(userStart.lat, userStart.lng, p.lat, p.lng) else null
            return RouteResult(
                orderedPlots = listOf(p.copy(visitOrder = 1, distanceFromPrevM = sLeg)),
                totalDistanceM = 0.0,
                startLegDistanceM = sLeg,
                startBearingDeg = sBrg,
                startCompassDir = sBrg?.let { bearingToDir(it) } ?: "—",
                totalWithUserM = sLeg
            )
        }

        val rem = plots.toMutableList()
        val tour = mutableListOf<PlannedPlot>()
        if (userStart != null) {
            var bi = 0
            var bd = Double.POSITIVE_INFINITY
            for (i in rem.indices) {
                val d = haversineM(userStart.lat, userStart.lng, rem[i].lat, rem[i].lng)
                if (d < bd) {
                    bd = d
                    bi = i
                }
            }
            tour.add(rem.removeAt(bi))
        } else {
            val sIdx = rem.indexOfFirst { it.plotNo == startPlotNo }.coerceAtLeast(0)
            tour.add(rem.removeAt(sIdx))
        }

        while (rem.isNotEmpty()) {
            val last = tour.last()
            var bi = 0
            var bd = Double.POSITIVE_INFINITY
            for (i in rem.indices) {
                val d = haversineM(last.lat, last.lng, rem[i].lat, rem[i].lng)
                if (d < bd) {
                    bd = d
                    bi = i
                }
            }
            tour.add(rem.removeAt(bi))
        }

        val minI = if (userStart != null) 0 else 1
        var improved = true
        var guard = 0
        while (improved && guard < 100) {
            improved = false
            guard++
            for (i in minI until tour.size - 1) {
                val prevLat = if (i == 0) userStart?.lat ?: continue else tour[i - 1].lat
                val prevLng = if (i == 0) userStart?.lng ?: continue else tour[i - 1].lng
                for (k in i + 1 until tour.size) {
                    val before = haversineM(prevLat, prevLng, tour[i].lat, tour[i].lng) +
                        if (k + 1 < tour.size) haversineM(tour[k].lat, tour[k].lng, tour[k + 1].lat, tour[k + 1].lng) else 0.0
                    val after = haversineM(prevLat, prevLng, tour[k].lat, tour[k].lng) +
                        if (k + 1 < tour.size) haversineM(tour[i].lat, tour[i].lng, tour[k + 1].lat, tour[k + 1].lng) else 0.0
                    if (after + 0.01 < before) {
                        val sub = tour.subList(i, k + 1).reversed()
                        for (idx in sub.indices) tour[i + idx] = sub[idx]
                        improved = true
                    }
                }
            }
        }

        val sLeg = if (userStart != null) haversineM(userStart.lat, userStart.lng, tour[0].lat, tour[0].lng) else 0.0
        val sBrg = if (userStart != null) calcBearingDeg(userStart.lat, userStart.lng, tour[0].lat, tour[0].lng) else null
        var tot = 0.0
        val ordered = tour.mapIndexed { idx, p ->
            val d = if (idx == 0) sLeg else haversineM(tour[idx - 1].lat, tour[idx - 1].lng, p.lat, p.lng)
            if (idx > 0) tot += d
            p.copy(visitOrder = idx + 1, distanceFromPrevM = d)
        }
        return RouteResult(
            orderedPlots = ordered,
            totalDistanceM = tot,
            startLegDistanceM = sLeg,
            startBearingDeg = sBrg,
            startCompassDir = sBrg?.let { bearingToDir(it) } ?: "—",
            totalWithUserM = tot + sLeg
        )
    }

    // -------------------------------------------------------------------------
    // Official STC Plot, Block & Stratified Pinus Calculations
    // -------------------------------------------------------------------------

    fun getSampleTreePositions(n: Int): List<Int> {
        if (n <= 0 || n <= 10) return (1..10).toList()
        val sel = mutableListOf<Int>()
        fun add(p: Int) {
            if (p in 1..n && !sel.contains(p) && sel.size < 10) sel.add(p)
        }
        val step = if (n <= 20) 2 else 3
        for (start in 1..step) {
            var p = start
            while (p <= n && sel.size < 10) {
                add(p)
                p += step
            }
        }
        for (p in 1..n) {
            if (sel.size >= 10) break
            add(p)
        }
        var f = 1
        while (sel.size < 10) {
            if (!sel.contains(f)) sel.add(f)
            f++
        }
        return sel
    }

    fun isPlotAssessed(p: PlotData): Boolean {
        return p.isNillPlot || p.trees.any { (it.dbhCm ?: 0.0) > 0.0 }
    }

    fun getPlotSheetCount(p: PlotData): Int {
        if (p.isNillPlot) return 1
        var maxT = 30
        p.trees.forEach { t ->
            if (t.treeNo > maxT && ((t.dbhCm ?: 0.0) > 0.0 || (t.heightM ?: 0.0) > 0.0 || t.isDamaged || t.remarks.isNotBlank())) {
                maxT = t.treeNo
            }
        }
        return max(1, ceil(maxT / 30.0).toInt())
    }

    fun recalculatePlotTrees(plot: PlotData): Pair<PlotData, PlotMetrics> {
        if (plot.isNillPlot) {
            val zeroTrees = plot.trees.map { it.copy(basalAreaM2 = 0.0, timberVolumeM3 = 0.0) }
            val metrics = PlotMetrics(
                totalTrees = 0,
                damagedTrees = 0,
                totalBasalAreaM2 = 0.0,
                totalTimberVolumeM3 = 0.0,
                meanDbhCm = 0.0,
                calculatedMeanHeightM = 0.0,
                domTrees = emptyList(),
                samplePositions = (1..10).toList()
            )
            return plot.copy(trees = zeroTrees) to metrics
        }

        val ff = if (plot.formFactor > 0.0) plot.formFactor else 0.5
        val valid = plot.trees.filter { (it.dbhCm ?: 0.0) > 0.0 }
        val n = valid.size
        val hMap = mutableMapOf<Int, Double>()
        plot.trees.forEach { t ->
            val h = t.heightM
            if (h != null && h > 0.0) hMap[t.treeNo] = h
        }

        val samplePositions = getSampleTreePositions(n)
        var meanH = 0.0
        if (hMap.isNotEmpty()) {
            if (n <= 10) {
                meanH = hMap.values.average()
            } else {
                val col = mutableListOf<Double>()
                val used = mutableListOf<Int>()
                samplePositions.forEach { pos ->
                    hMap[pos]?.let { h ->
                        col.add(h)
                        used.add(pos)
                    }
                }
                if (col.size < 10) {
                    hMap.forEach { (pos, h) ->
                        if (pos <= n && col.size < 10 && !used.contains(pos)) {
                            col.add(h)
                            used.add(pos)
                        }
                    }
                }
                if (col.isNotEmpty()) {
                    meanH = ((col.average()) * 10.0).roundToLong() / 10.0
                }
            }
        }

        val domTrees = mutableListOf<TreeMeasurement>()
        val seenDbh = mutableSetOf<Double>()
        valid.sortedByDescending { it.dbhCm ?: 0.0 }.forEach { t ->
            val d = t.dbhCm ?: 0.0
            if (domTrees.size < 5 && seenDbh.add(d)) {
                domTrees.add(t)
            }
        }

        var totBA = 0.0
        var totVol = 0.0
        var sumD = 0.0
        var dmg = 0
        val updatedTrees = plot.trees.map { t ->
            val d = t.dbhCm
            if (d != null && d > 0.0) {
                val dM = d / 100.0
                val ba = (PI * dM * dM) / 4.0
                val vol = ba * meanH * ff
                totBA += ba
                totVol += vol
                sumD += d
                if (t.isDamaged) dmg++
                t.copy(basalAreaM2 = ba, timberVolumeM3 = vol)
            } else {
                t.copy(basalAreaM2 = 0.0, timberVolumeM3 = 0.0)
            }
        }

        val metrics = PlotMetrics(
            totalTrees = n,
            damagedTrees = dmg,
            totalBasalAreaM2 = totBA,
            totalTimberVolumeM3 = totVol,
            meanDbhCm = if (n > 0) sumD / n else 0.0,
            calculatedMeanHeightM = meanH,
            domTrees = domTrees,
            samplePositions = samplePositions
        )
        return plot.copy(trees = updatedTrees) to metrics
    }

    fun calculateBlockSummary(blockInfo: BlockInfo, plots: List<PlotData>): BlockSummary {
        val assessedRaw = plots.filter(::isPlotAssessed)
        val plotResults = assessedRaw.map { p ->
            val (up, calc) = recalculatePlotTrees(p)
            PlotResult(up, calc)
        }
        val cnt = plotResults.size
        if (cnt == 0) {
            return BlockSummary(
                plotResults = emptyList(),
                assessedCount = 0,
                avgSlope = 0.0,
                avgTrees = 0.0,
                avgMeanDbh = 0.0,
                avgMeanHeight = 0.0,
                avgDamaged = 0.0,
                avgBA = 0.0,
                avgVol = 0.0,
                damagedPct = 0.0,
                treesPerHa = 0.0,
                baPerHa = 0.0,
                volPerHa = 0.0,
                totalHarvestVol = 0.0,
                totalHarvestTrees = 0
            )
        }

        val sSlp = plotResults.sumOf { it.plot.slopeDegrees }
        val sTr = plotResults.sumOf { it.calc.totalTrees }
        val sDbh = plotResults.sumOf { it.calc.meanDbhCm }
        val sH = plotResults.sumOf { it.calc.calculatedMeanHeightM }
        val sDmg = plotResults.sumOf { it.calc.damagedTrees }
        val sBA = plotResults.sumOf { it.calc.totalBasalAreaM2 }
        val sVol = plotResults.sumOf { it.calc.totalTimberVolumeM3 }

        val r = assessedRaw.firstOrNull()?.plotRadiusM?.takeIf { it > 0 }
            ?: plots.firstOrNull()?.plotRadiusM?.takeIf { it > 0 }
            ?: 12.62
        val mult = 10000.0 / (PI * r * r)
        val ext = blockInfo.extentHa.coerceAtLeast(0.0)
        val avgTrees = sTr.toDouble() / cnt
        val avgBA = sBA / cnt
        val avgVol = sVol / cnt
        val tHa = avgTrees * mult
        val baHa = avgBA * mult
        val vHa = avgVol * mult

        return BlockSummary(
            plotResults = plotResults,
            assessedCount = cnt,
            avgSlope = sSlp / cnt,
            avgTrees = avgTrees,
            avgMeanDbh = sDbh / cnt,
            avgMeanHeight = sH / cnt,
            avgDamaged = sDmg.toDouble() / cnt,
            avgBA = avgBA,
            avgVol = avgVol,
            damagedPct = if (sTr > 0) (sDmg.toDouble() / sTr) * 100.0 else 0.0,
            treesPerHa = tHa,
            baPerHa = baHa,
            volPerHa = vHa,
            totalHarvestVol = vHa * ext,
            totalHarvestTrees = (tHa * ext).roundToInt()
        )
    }

    fun calculateStratifiedPinusSummary(blockInfo: BlockInfo, plots: List<PlotData>): StratifiedPinusSummary? {
        if (!blockInfo.pinusStratificationEnabled || blockInfo.pinusStrata.isEmpty()) return null
        var totalAreaHa = 0.0
        var totalOverBarkM3 = 0.0
        var totalUnderBarkM3 = 0.0

        val results = blockInfo.pinusStrata.map { st ->
            val assigned = plots.filter { it.stratumId == st.id }
            val assessed = assigned.filter(::isPlotAssessed)
            val barkF = max(0.0, 1.0 - st.barkDeductionPct.coerceIn(0.0, 100.0) / 100.0)
            val f = if (st.formFactor > 0.0) st.formFactor else 0.45
            var sumPlotOB = 0.0
            var sumHaOB = 0.0
            assessed.forEach { p ->
                val (_, c) = recalculatePlotTrees(p)
                val rH = if (p.plotRadiusM > 0.0) p.plotRadiusM else 12.62
                val mult = 10000.0 / (PI * rH * rH)
                val ob = if (p.isNillPlot) 0.0 else c.totalBasalAreaM2 * c.calculatedMeanHeightM * f
                sumPlotOB += ob
                sumHaOB += ob * mult
            }
            val cnt = assessed.size
            val avgPlotUB = (if (cnt > 0) sumPlotOB / cnt else 0.0) * barkF
            val volPerHaUB = (if (cnt > 0) sumHaOB / cnt else 0.0) * barkF
            val areaHa = max(0.0, st.areaHa)
            val stOB = (if (cnt > 0) sumHaOB / cnt else 0.0) * areaHa
            val stUB = volPerHaUB * areaHa
            totalAreaHa += areaHa
            totalOverBarkM3 += stOB
            totalUnderBarkM3 += stUB
            StratumResult(
                stratum = st,
                assessedCount = cnt,
                plotNos = assigned.map { it.plotNo },
                avgPlotUB = avgPlotUB,
                volPerHaUB = volPerHaUB,
                stUB = stUB,
                stUBFt3 = stUB * M3_TO_FT3
            )
        }
        return StratifiedPinusSummary(
            results = results,
            totalAreaHa = totalAreaHa,
            totalOverBarkM3 = totalOverBarkM3,
            totalUnderBarkM3 = totalUnderBarkM3,
            totalUnderBarkFt3 = totalUnderBarkM3 * M3_TO_FT3
        )
    }

    fun getMissingItems(blockInfo: BlockInfo, plots: List<PlotData>): List<ValidationIssue> {
        val items = mutableListOf<ValidationIssue>()
        if (blockInfo.division.isBlank()) {
            items.add(ValidationIssue("Division Missing", "Division Name has not been entered.", SurveyStep.TOPICS, 0))
        }
        if (blockInfo.range.isBlank()) {
            items.add(ValidationIssue("Range Missing", "Range Name has not been entered.", SurveyStep.TOPICS, 0))
        }
        if (blockInfo.plantation.isBlank()) {
            items.add(ValidationIssue("Plantation Name Missing", "Plantation Name has not been entered.", SurveyStep.TOPICS, 0))
        }
        if (blockInfo.extentHa <= 0.0) {
            items.add(ValidationIssue("Extent (ha) Missing", "Plantation Extent in hectares is required.", SurveyStep.TOPICS, 0))
        }
        if (plots.none(::isPlotAssessed)) {
            items.add(ValidationIssue("Plot Measurements Missing", "Enter tree DBH measurements or mark a plot as Nill Plot.", SurveyStep.PLOTS, 0))
        }
        return items
    }

    fun getTotalPdfPageCount(blockInfo: BlockInfo, plots: List<PlotData>): Int {
        val summary = calculateBlockSummary(blockInfo, plots)
        val target = summary.plotResults.ifEmpty { plots.map { PlotResult(it, recalculatePlotTrees(it).second) } }
        val hasStrat = if (calculateStratifiedPinusSummary(blockInfo, plots) != null) 1 else 0
        return 1 + hasStrat + target.sumOf { getPlotSheetCount(it.plot) }
    }

    fun computeNearestNavigationPlan(
        blockInfo: BlockInfo,
        plots: List<PlotData>,
        currentPlotIdx: Int
    ): NearestNavigationPlan {
        val planned = blockInfo.plannedPlots
        if (planned.isEmpty()) {
            return NearestNavigationPlan(
                hasPlannedPlots = false,
                allPlannedAssessed = false,
                origin = blockInfo.userStartLocation,
                originLabel = "Not Set",
                targetPlot = null,
                nearestDistM = null,
                nearestBearingDeg = null,
                nearestCompassDir = "—",
                orderedRemaining = emptyList(),
                legs = emptyList(),
                completedPlotNos = emptySet(),
                totalShortestDistM = 0.0
            )
        }

        val currentPlot = plots.getOrNull(currentPlotIdx)
        val userLoc = blockInfo.userStartLocation
        var origin: BoundaryCoord? = userLoc
        var originLabel = if (userLoc != null) "Your Live GPS" else ""

        if (origin == null && currentPlot != null) {
            val eNum = currentPlot.easting.trim().toDoubleOrNull()
            val nNum = currentPlot.northing.trim().toDoubleOrNull()
            if (eNum != null && nNum != null && eNum > 0 && nNum > 0) {
                origin = enrichBoundaryFromEpsg5234(eNum, nNum)
                if (origin != null) originLabel = "Plot ${currentPlot.plotNo} Location"
            }
        }
        if (origin == null && currentPlot != null) {
            val curPlanned = planned.find { it.plotNo == currentPlot.plotNo }
            if (curPlanned != null) {
                origin = BoundaryCoord(curPlanned.lat, curPlanned.lng, curPlanned.easting, curPlanned.northing)
                originLabel = "Plot ${curPlanned.plotNo} Planned Anchor"
            }
        }
        val resolvedOrigin: BoundaryCoord = origin ?: run {
            val firstP = planned.first()
            originLabel = "Plot ${firstP.plotNo} Start (Capture GPS for Live Dist.)"
            BoundaryCoord(firstP.lat, firstP.lng, firstP.easting, firstP.northing)
        }

        val assessedNos = plots.filter(::isPlotAssessed).map { it.plotNo }.toSet()
        val unvisited = planned.filter { !assessedNos.contains(it.plotNo) }
        val allDone = unvisited.isEmpty()
        val pool = if (allDone) planned else unvisited

        val route = computeShortestRoute(pool, pool.first().plotNo, resolvedOrigin)
        val legs = mutableListOf<NavRouteLeg>()
        var prevPt: BoundaryCoord = resolvedOrigin
        var cumDist = 0.0
        route.orderedPlots.forEachIndexed { idx, p ->
            val d = haversineM(prevPt.lat, prevPt.lng, p.lat, p.lng)
            val b = calcBearingDeg(prevPt.lat, prevPt.lng, p.lat, p.lng)
            cumDist += d
            legs.add(
                NavRouteLeg(
                    plot = p,
                    legDistanceM = d,
                    legBearingDeg = b,
                    legCompassDir = bearingToDir(b),
                    cumulativeDistanceM = cumDist,
                    isNearestTarget = idx == 0
                )
            )
            prevPt = BoundaryCoord(p.lat, p.lng, p.easting, p.northing)
        }
        val firstLeg = legs.firstOrNull()
        return NearestNavigationPlan(
            hasPlannedPlots = true,
            allPlannedAssessed = allDone,
            origin = resolvedOrigin,
            originLabel = originLabel,
            targetPlot = firstLeg?.plot,
            nearestDistM = firstLeg?.legDistanceM,
            nearestBearingDeg = firstLeg?.legBearingDeg,
            nearestCompassDir = firstLeg?.legCompassDir ?: "—",
            orderedRemaining = route.orderedPlots,
            legs = legs,
            completedPlotNos = assessedNos,
            totalShortestDistM = cumDist
        )
    }
}
