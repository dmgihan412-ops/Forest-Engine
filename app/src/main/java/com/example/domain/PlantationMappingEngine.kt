package com.example.domain

import com.example.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.*

data class OutOfRegionDepotSpec(
    val name: String,
    val lat: Double,
    val lng: Double
)

enum class MappingSheetTab(val label: String) {
    FULL_PLANTATION("01. Full Plantation Map"),
    COUPE_WISE("02. Coupe-Wise Map"),
    ROADS_DEPOTS("03. Coupes, Roads & Depots")
}

data class EcologicalTerrainPalette(
    val baseColorArgb: Int,
    val shadeColorArgb: Int,
    val highlightColorArgb: Int,
    val contourMajorArgb: Int,
    val contourMinorArgb: Int
)

/**
 * Pure geometric and cartographic helpers for user-driven manual plantation & coupe mapping.
 * All auto-generated roads, depots, breaks, streams, and OSM place guesses have been removed.
 */
object PlantationMappingEngine {

    val OUT_OF_REGION_DEPOTS: List<OutOfRegionDepotSpec> = listOf(
        OutOfRegionDepotSpec("Peliyagoda", 6.9614, 79.8825),
        OutOfRegionDepotSpec("Kaldemulla Timber Complex", 6.8096, 79.8878),
        OutOfRegionDepotSpec("Rathmalana", 6.8211, 79.8742),
        OutOfRegionDepotSpec("Egodauyana", 6.7595, 79.8975),
        OutOfRegionDepotSpec("Willorawatta", 6.7740, 79.8850),
        OutOfRegionDepotSpec("Thalalla", 5.9362, 80.5858),
        OutOfRegionDepotSpec("Unawatuna", 6.0174, 80.2489),
        OutOfRegionDepotSpec("Boossa", 6.0585, 80.1753)
    )

    /**
     * Automatically classifies a coordinate set inside Sri Lanka into its climatic/ecological zone
     * (Wet Zone, Dry Zone, Intermediate Zone, or Montane / Hill Country).
     * Returns null when coords are empty or fall outside Sri Lanka bounds.
     */
    fun detectSriLankaEcologicalZone(coords: List<BoundaryCoord>): EcologicalZone? {
        if (coords.isEmpty()) return null
        val lat = coords.map { it.lat }.average()
        val lng = coords.map { it.lng }.average()
        if (lat !in 5.5..10.2 || lng !in 79.3..82.2) return null

        // 1. Montane / Central Highlands (Nuwara Eliya, Hatton, Haputale, Bandarawela massif, Knuckles)
        val inCentralHighlands =
            (lat in 6.72..7.18 && lng in 80.48..81.02) ||
            (lat in 6.76..6.98 && lng in 80.42..80.60) ||
            (lat in 7.36..7.54 && lng in 80.70..80.88)
        if (inCentralHighlands) return EcologicalZone.MONTANE

        // 2. South-West Wet Zone (Colombo, Kalutara, Galle, Matara West, Ratnapura, Kegalle, Kandy)
        val inWetZone =
            (lat in 5.90..6.25 && lng <= 80.68) ||
            (lat in 6.25..6.75 && lng <= 80.64) ||
            (lat in 6.75..7.15 && lng <= 80.72) ||
            (lat in 7.15..7.48 && lng <= 80.65 && (lat <= 7.38 || lng <= 80.22))
        if (inWetZone) return EcologicalZone.WET_ZONE

        // 3. Intermediate Zone (Badulla, Monaragala hills, Matale, Kurunegala, Chilaw transition)
        val inIntermediate =
            (lat in 6.42..6.68 && lng in 80.64..81.05) ||
            (lat in 6.68..7.35 && lng in 80.72..81.38) ||
            (lat in 7.30..7.76 && lng in 79.85..80.80)
        if (inIntermediate) return EcologicalZone.INTERMEDIATE

        // 4. Dry Zone (Anuradhapura, Polonnaruwa, Trincomalee, Jaffna, Puttalam, Ampara, Hambantota, Middeniya)
        return EcologicalZone.DRY_ZONE
    }

    fun formatTitleBlockPart(plantation: String, block: String): String {
        val p = plantation.trim()
        val b = block.trim()
        if (b.isBlank()) return p
        if (p.isBlank()) return b
        val pLow = p.lowercase(Locale.US)
        val bLow = b.lowercase(Locale.US)
        return when {
            bLow.startsWith(pLow) || bLow.contains(pLow) -> b
            pLow.contains(bLow) -> p
            else -> "$p $b"
        }
    }

    fun formatCoupeCodeOnly(plantation: String, block: String, letter: String): String {
        val p = plantation.trim()
        var b = block.trim()
        if (p.isNotBlank() && b.lowercase(Locale.US).startsWith(p.lowercase(Locale.US))) {
            b = b.substring(p.length).trim(' ', '-', ':')
        }
        val ltr = letter.trim().uppercase(Locale.US)
        val base = b.ifBlank { "01/001" }
        return if (ltr.isBlank()) base else "$base $ltr"
    }

    fun formatCoupeDisplayName(plantation: String, block: String, letter: String): String {
        val base = formatTitleBlockPart(plantation, block).ifBlank { "Plantation Block" }
        val ltr = letter.trim().uppercase(Locale.US)
        return if (ltr.isBlank()) base else "$base $ltr"
    }

    fun totalDepotDistanceFormatted(entry: DepotDistanceEntry): String {
        val vals = listOf(
            entry.forestRoadKm,
            entry.gravelRoadKm,
            entry.proposedForestRoadKm,
            entry.mainRoadKm
        ).mapNotNull { it.trim().toDoubleOrNull() }
        if (vals.isEmpty()) return ""
        val total = vals.sum()
        val roundedInt = total.roundToInt()
        return if (abs(total - roundedInt) < 0.05) {
            "$roundedInt Km"
        } else {
            String.format(Locale.US, "%.1f Km", total)
        }
    }

    fun terrainPalette(zone: EcologicalZone): EcologicalTerrainPalette = when (zone) {
        EcologicalZone.WET_ZONE -> EcologicalTerrainPalette(
            baseColorArgb = 0xFFDCE5D4.toInt(),
            shadeColorArgb = 0xFFC0D0B5.toInt(),
            highlightColorArgb = 0xFFEBF1E5.toInt(),
            contourMajorArgb = 0xFF91A782.toInt(),
            contourMinorArgb = 0xFFB2C5A5.toInt()
        )
        EcologicalZone.MONTANE -> EcologicalTerrainPalette(
            baseColorArgb = 0xFFD7E2DA.toInt(),
            shadeColorArgb = 0xFFB4C6BA.toInt(),
            highlightColorArgb = 0xFFE7EFE9.toInt(),
            contourMajorArgb = 0xFF7E988A.toInt(),
            contourMinorArgb = 0xFFA5BBB0.toInt()
        )
        EcologicalZone.INTERMEDIATE -> EcologicalTerrainPalette(
            baseColorArgb = 0xFFE5E3CD.toInt(),
            shadeColorArgb = 0xFFCCC8A4.toInt(),
            highlightColorArgb = 0xFFF0EFE0.toInt(),
            contourMajorArgb = 0xFFA19C79.toInt(),
            contourMinorArgb = 0xFFC1BD9C.toInt()
        )
        EcologicalZone.DRY_ZONE -> EcologicalTerrainPalette(
            baseColorArgb = 0xFFEDE2C6.toInt(),
            shadeColorArgb = 0xFFD6C39A.toInt(),
            highlightColorArgb = 0xFFF5EED9.toInt(),
            contourMajorArgb = 0xFFB29E74.toInt(),
            contourMinorArgb = 0xFFCEBE99.toInt()
        )
    }

    /**
     * Smooth deterministic relief field in geographic space so terrain hillshade and contours
     * look organic and cartographic for any polygon shape anywhere in Sri Lanka.
     */
    fun terrainElevationNorm(xM: Double, yM: Double, zone: EcologicalZone): Double {
        val freq = when (zone) {
            EcologicalZone.MONTANE -> 0.0085
            EcologicalZone.WET_ZONE -> 0.0068
            EcologicalZone.INTERMEDIATE -> 0.0058
            EcologicalZone.DRY_ZONE -> 0.0046
        }
        val amp = when (zone) {
            EcologicalZone.MONTANE -> 1.18
            EcologicalZone.WET_ZONE -> 1.00
            EcologicalZone.INTERMEDIATE -> 0.85
            EcologicalZone.DRY_ZONE -> 0.68
        }
        val sx = xM * freq
        val sy = yM * freq
        val ridge1 = sin(sx * 1.15 + sy * 0.65) * cos(sx * 0.42 - sy * 0.95)
        val ridge2 = 0.55 * sin(sx * 2.1 - sy * 1.4 + 0.9)
        val ridge3 = 0.30 * cos(sx * 3.4 + sy * 2.7 - 0.5)
        val ridge4 = 0.16 * sin(sx * 5.2 - sy * 4.6)
        return (ridge1 + ridge2 + ridge3 + ridge4) * amp
    }

    private fun lerpColorArgb(c0: Int, c1: Int, tIn: Float): Int {
        val t = tIn.coerceIn(0f, 1f)
        val a0 = (c0 ushr 24) and 0xFF
        val r0 = (c0 ushr 16) and 0xFF
        val g0 = (c0 ushr 8) and 0xFF
        val b0 = c0 and 0xFF
        val a1 = (c1 ushr 24) and 0xFF
        val r1 = (c1 ushr 16) and 0xFF
        val g1 = (c1 ushr 8) and 0xFF
        val b1 = c1 and 0xFF
        val a = (a0 + (a1 - a0) * t).roundToInt().coerceIn(0, 255)
        val r = (r0 + (r1 - r0) * t).roundToInt().coerceIn(0, 255)
        val g = (g0 + (g1 - g0) * t).roundToInt().coerceIn(0, 255)
        val b = (b0 + (b1 - b0) * t).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    /**
     * Generates an ARGB pixel array for NW-lit cartographic hillshade matching the zone palette.
     */
    fun generateHillshadePixels(
        widthPx: Int,
        heightPx: Int,
        minLat: Double,
        maxLat: Double,
        minLng: Double,
        maxLng: Double,
        zone: EcologicalZone
    ): IntArray {
        val w = widthPx.coerceAtLeast(16)
        val h = heightPx.coerceAtLeast(16)
        val out = IntArray(w * h)
        val pal = terrainPalette(zone)
        val cLat = 0.5 * (minLat + maxLat)
        val kLat = 111320.0
        val kLng = 111320.0 * cos(Math.toRadians(cLat)).coerceAtLeast(0.4)
        val spanXM = max(120.0, (maxLng - minLng) * kLng)
        val spanYM = max(120.0, (maxLat - minLat) * kLat)
        val eps = max(4.0, min(spanXM, spanYM) * 0.015)

        for (py in 0 until h) {
            val fy = py.toDouble() / (h - 1).coerceAtLeast(1)
            val yM = (1.0 - fy) * spanYM + minLat * kLat * 0.01
            for (px in 0 until w) {
                val fx = px.toDouble() / (w - 1).coerceAtLeast(1)
                val xM = fx * spanXM + minLng * kLng * 0.01
                val eL = terrainElevationNorm(xM - eps, yM, zone)
                val eR = terrainElevationNorm(xM + eps, yM, zone)
                val eD = terrainElevationNorm(xM, yM - eps, zone)
                val eU = terrainElevationNorm(xM, yM + eps, zone)
                val dzdx = (eR - eL) / (2.0 * eps) * 18.0
                val dzdy = (eU - eD) / (2.0 * eps) * 18.0
                // NW illumination vector (-0.65, +0.65)
                val shade = (-dzdx * 0.65 + dzdy * 0.65).toFloat()
                val baseMix = if (shade >= 0f) {
                    lerpColorArgb(pal.baseColorArgb, pal.highlightColorArgb, shade * 1.45f)
                } else {
                    lerpColorArgb(pal.baseColorArgb, pal.shadeColorArgb, (-shade) * 1.75f)
                }
                out[py * w + px] = baseMix
            }
        }
        return out
    }

    /**
     * Generates smooth vector contour polylines (pairs of grid-normalized endpoints in 0..1)
     * matching the exact elevation field of [generateHillshadePixels].
     */
    fun generateContourSegmentsNormalized(
        cols: Int,
        rows: Int,
        minLat: Double,
        maxLat: Double,
        minLng: Double,
        maxLng: Double,
        zone: EcologicalZone
    ): List<Pair<Boolean, FloatArray>> {
        val c = cols.coerceIn(18, 96)
        val r = rows.coerceIn(18, 96)
        val cLat = 0.5 * (minLat + maxLat)
        val kLat = 111320.0
        val kLng = 111320.0 * cos(Math.toRadians(cLat)).coerceAtLeast(0.4)
        val spanXM = max(120.0, (maxLng - minLng) * kLng)
        val spanYM = max(120.0, (maxLat - minLat) * kLat)

        val grid = Array(r + 1) { row ->
            val fy = row.toDouble() / r
            val yM = (1.0 - fy) * spanYM + minLat * kLat * 0.01
            DoubleArray(c + 1) { col ->
                val fx = col.toDouble() / c
                val xM = fx * spanXM + minLng * kLng * 0.01
                terrainElevationNorm(xM, yM, zone)
            }
        }

        val step = if (zone == EcologicalZone.MONTANE) 0.24 else 0.28
        val levels = (-6..6).map { it * step }
        val result = ArrayList<Pair<Boolean, FloatArray>>(512)

        for ((idx, level) in levels.withIndex()) {
            val isMajor = (idx % 2 == 0)
            for (row in 0 until r) {
                val y0 = row.toFloat() / r
                val y1 = (row + 1).toFloat() / r
                for (col in 0 until c) {
                    val x0 = col.toFloat() / c
                    val x1 = (col + 1).toFloat() / c
                    val v00 = grid[row][col] - level
                    val v10 = grid[row][col + 1] - level
                    val v11 = grid[row + 1][col + 1] - level
                    val v01 = grid[row + 1][col] - level

                    val pts = ArrayList<Float>(8)
                    fun checkEdge(va: Double, vb: Double, ax: Float, ay: Float, bx: Float, by: Float) {
                        if ((va < 0.0 && vb >= 0.0) || (vb < 0.0 && va >= 0.0)) {
                            val d = va - vb
                            val t = if (abs(d) < 1e-9) 0.5f else (va / d).toFloat().coerceIn(0f, 1f)
                            pts.add(ax + (bx - ax) * t)
                            pts.add(ay + (by - ay) * t)
                        }
                    }
                    checkEdge(v00, v10, x0, y0, x1, y0)
                    checkEdge(v10, v11, x1, y0, x1, y1)
                    checkEdge(v11, v01, x1, y1, x0, y1)
                    checkEdge(v01, v00, x0, y1, x0, y0)

                    if (pts.size >= 4) {
                        result.add(isMajor to floatArrayOf(pts[0], pts[1], pts[2], pts[3]))
                        if (pts.size == 8) {
                            result.add(isMajor to floatArrayOf(pts[4], pts[5], pts[6], pts[7]))
                        }
                    }
                }
            }
        }
        return result
    }

    fun deriveBlockDisplayMeta(blockInfo: BlockInfo): Triple<String, String, String> {
        val divStr = blockInfo.division.trim().ifBlank { "-" }
        val rngStr = blockInfo.range.trim().ifBlank { "-" }
        val beatStr = blockInfo.beat.trim().ifBlank { "-" }
        return Triple(divStr, rngStr, beatStr)
    }

    fun cardinalDirectionLabel(dx: Double, dy: Double): String =
        if (abs(dx) >= abs(dy)) {
            if (dx >= 0.0) "Eastbound" else "Westbound"
        } else {
            if (dy >= 0.0) "Northbound" else "Southbound"
        }

    fun formatTownDirectionLabel(town: String): String {
        val t = town.trim()
        if (t.isBlank()) return ""
        val lower = t.lowercase(Locale.US)
        if (lower in setOf("northbound", "southbound", "eastbound", "westbound") ||
            lower.startsWith("to ")
        ) {
            return t
        }
        return "To $t"
    }

    /**
     * Returns strictly user-entered N/E/S/W boundary surroundings without auto-generated place guesses.
     */
    fun detectBlockSurroundings(blockInfo: BlockInfo): CoupeBoundariesSpec {
        val m = blockInfo.blockSurroundings
        return CoupeBoundariesSpec(
            north = m.north.trim(),
            east = m.east.trim(),
            south = m.south.trim(),
            west = m.west.trim()
        )
    }

    fun applyDepotUpdateWithCommonSync(
        depots: List<DepotDistanceEntry>,
        editedId: String,
        transform: (DepotDistanceEntry) -> DepotDistanceEntry
    ): List<DepotDistanceEntry> {
        val oldEntry = depots.find { it.id == editedId } ?: return depots
        val newEntry = transform(oldEntry)
        val changedForest = newEntry.forestRoadKm != oldEntry.forestRoadKm
        val changedGravel = newEntry.gravelRoadKm != oldEntry.gravelRoadKm
        val changedProposed = newEntry.proposedForestRoadKm != oldEntry.proposedForestRoadKm
        return depots.map { d ->
            val base = if (d.id == editedId) newEntry else d
            base.copy(
                forestRoadKm = if (changedForest) newEntry.forestRoadKm else base.forestRoadKm,
                gravelRoadKm = if (changedGravel) newEntry.gravelRoadKm else base.gravelRoadKm,
                proposedForestRoadKm = if (changedProposed) newEntry.proposedForestRoadKm else base.proposedForestRoadKm
            )
        }
    }

    fun commonRoadDefaultsFromBlock(depots: List<DepotDistanceEntry>): Triple<String, String, String> {
        val ref = depots.firstOrNull() ?: return Triple("", "", "1")
        return Triple(ref.forestRoadKm, ref.gravelRoadKm, ref.proposedForestRoadKm)
    }

    private data class Vec2(val x: Double, val y: Double)

    private fun toMetric(pt: BoundaryCoord, oLat: Double, oLng: Double): Vec2 {
        val kLat = 111320.0
        val kLng = 111320.0 * cos(Math.toRadians(oLat))
        return Vec2((pt.lng - oLng) * kLng, (pt.lat - oLat) * kLat)
    }

    private fun toBoundaryCoord(v: Vec2, oLat: Double, oLng: Double): BoundaryCoord {
        val kLat = 111320.0
        val kLng = 111320.0 * cos(Math.toRadians(oLat))
        val lat = oLat + v.y / kLat
        val lng = oLng + v.x / kLng
        val inLk = lat in 5.5..10.2 && lng in 79.2..82.2
        val grid = if (inLk) ForestryMath.convertWgs84ToEpsg5234(lat, lng) else null
        return BoundaryCoord(
            lat = (lat * 1_000_000.0).roundToInt() / 1_000_000.0,
            lng = (lng * 1_000_000.0).roundToInt() / 1_000_000.0,
            easting = grid?.first,
            northing = grid?.second
        )
    }

    private fun polySignedArea(pts: List<Vec2>): Double {
        if (pts.size < 3) return 0.0
        var s = 0.0
        for (i in pts.indices) {
            val a = pts[i]
            val b = pts[(i + 1) % pts.size]
            s += (a.x * b.y - b.x * a.y)
        }
        return 0.5 * s
    }

    private fun polyCentroid(pts: List<Vec2>): Vec2 {
        if (pts.isEmpty()) return Vec2(0.0, 0.0)
        val a = polySignedArea(pts)
        if (abs(a) < 1e-6) {
            return Vec2(pts.map { it.x }.average(), pts.map { it.y }.average())
        }
        var cx = 0.0
        var cy = 0.0
        for (i in pts.indices) {
            val p0 = pts[i]
            val p1 = pts[(i + 1) % pts.size]
            val cross = p0.x * p1.y - p1.x * p0.y
            cx += (p0.x + p1.x) * cross
            cy += (p0.y + p1.y) * cross
        }
        return Vec2(cx / (6.0 * a), cy / (6.0 * a))
    }

    /**
     * Sutherland-Hodgman clip against half-plane: dot(p, n) <= c (if keepLess) else >= c
     */
    private fun clipHalfPlane(
        pts: List<Vec2>,
        nx: Double,
        ny: Double,
        c: Double,
        keepLess: Boolean
    ): List<Vec2> {
        if (pts.isEmpty()) return emptyList()
        val out = mutableListOf<Vec2>()
        fun inside(p: Vec2): Boolean {
            val d = p.x * nx + p.y * ny
            return if (keepLess) d <= c + 1e-7 else d >= c - 1e-7
        }
        fun intersect(a: Vec2, b: Vec2): Vec2 {
            val da = a.x * nx + a.y * ny - c
            val db = b.x * nx + b.y * ny - c
            val denom = da - db
            val t = if (abs(denom) < 1e-12) 0.5 else (da / denom).coerceIn(0.0, 1.0)
            return Vec2(a.x + t * (b.x - a.x), a.y + t * (b.y - a.y))
        }
        for (i in pts.indices) {
            val curr = pts[i]
            val next = pts[(i + 1) % pts.size]
            val cIn = inside(curr)
            val nIn = inside(next)
            when {
                cIn && nIn -> out.add(next)
                cIn && !nIn -> out.add(intersect(curr, next))
                !cIn && nIn -> {
                    out.add(intersect(curr, next))
                    out.add(next)
                }
            }
        }
        return out
    }

    data class FocusedMapViewport(
        val minLat: Double,
        val maxLat: Double,
        val minLng: Double,
        val maxLng: Double
    )

    data class ZigzagBreakMarker(
        val pt: BoundaryCoord,
        val prevPt: BoundaryCoord,
        val nextPt: BoundaryCoord,
        val roadClass: RoadClass
    )

    data class CartographicMapProjection(
        val viewport: FocusedMapViewport,
        val compressedSides: Set<String>,
        val zigzagBreaks: List<ZigzagBreakMarker>,
        val projectCoord: (BoundaryCoord) -> BoundaryCoord
    ) {
        fun projectPolyline(pts: List<BoundaryCoord>, maxStepDeg: Double = 0.0007): List<BoundaryCoord> {
            if (pts.size < 2) return pts.map(projectCoord)
            val dense = PlantationMappingEngine.densifyPolyline(pts, maxStepDeg)
            return dense.map(projectCoord)
        }
    }

    internal fun densifyPolyline(pts: List<BoundaryCoord>, maxStepDeg: Double = 0.0007): List<BoundaryCoord> {
        if (pts.size < 2) return pts
        val out = ArrayList<BoundaryCoord>(pts.size * 2)
        for (i in 0 until pts.lastIndex) {
            val a = pts[i]
            val b = pts[i + 1]
            out.add(a)
            val d = hypot(b.lat - a.lat, b.lng - a.lng)
            val steps = (d / maxStepDeg).toInt().coerceIn(0, 48)
            for (k in 1..steps) {
                val t = k.toDouble() / (steps + 1).toDouble()
                out.add(
                    BoundaryCoord(
                        lat = a.lat + (b.lat - a.lat) * t,
                        lng = a.lng + (b.lng - a.lng) * t
                    )
                )
            }
        }
        out.add(pts.last())
        return out
    }

    private fun extractWindowedRoadPoints(
        pts: List<BoundaryCoord>,
        refLat: Double,
        refLng: Double,
        windowRadiusDeg: Double,
        maxReachDeg: Double
    ): List<BoundaryCoord> {
        if (pts.size < 2) return pts
        val dense = densifyPolyline(pts, maxStepDeg = max(0.00025, windowRadiusDeg * 0.2))
        var bestIdx = 0
        var bestD = Double.POSITIVE_INFINITY
        for (i in dense.indices) {
            val d = hypot(dense[i].lat - refLat, dense[i].lng - refLng)
            if (d < bestD) {
                bestD = d
                bestIdx = i
            }
        }
        if (bestD > maxReachDeg) return emptyList()
        val anchor = dense[bestIdx]
        val kept = mutableListOf<BoundaryCoord>()
        for (p in dense) {
            if (hypot(p.lat - anchor.lat, p.lng - anchor.lng) <= windowRadiusDeg) {
                kept.add(p)
            }
        }
        return if (kept.size >= 2) kept else listOf(anchor)
    }

    /**
     * Builds a non-destructive cartographic projection:
     * - Everything inside the core box around the plantation renders at exact 1:1 true scale.
     * - Long external approaches (e.g., 1.5–4 km gravel road down to a distant named Main Road)
     *   are monotonically compressed into an outer band inside the map frame so the Main Road
     *   & its junctions remain visible while the plantation stays prominent (~55–75% of frame).
     * - Places standard cartographic zigzag break markers along long compressed gravel stretches.
     */
    fun buildCartographicProjection(
        boundary: List<BoundaryCoord>,
        coupes: List<CoupePartition>,
        roads: List<MapRoadSegment>,
        depotGravelKm: Double = 0.0
    ): CartographicMapProjection {
        val visibleCoupes = coupes.filter { it.visible }
        val visibleRoads = roads.filter { it.visible }
        val allPts = mutableListOf<BoundaryCoord>().apply {
            addAll(boundary)
            visibleCoupes.forEach { addAll(it.polygon) }
            visibleRoads.forEach { addAll(it.points) }
        }
        val polyPts = boundary.takeIf { it.size >= 3 }
            ?: visibleCoupes.flatMap { it.polygon }.ifEmpty { allPts }
        if (polyPts.isEmpty()) {
            // Default clean Sri Lanka central metric workspace (~400m x 400m) for blank manual drawing
            val fallbackVp = FocusedMapViewport(6.9982, 7.0018, 80.4982, 80.5018)
            return CartographicMapProjection(fallbackVp, emptySet(), emptyList()) { it }
        }
        val pMinLat = polyPts.minOf { it.lat }
        val pMaxLat = polyPts.maxOf { it.lat }
        val pMinLng = polyPts.minOf { it.lng }
        val pMaxLng = polyPts.maxOf { it.lng }
        val dLat = max(1e-4, pMaxLat - pMinLat)
        val dLng = max(1e-4, pMaxLng - pMinLng)
        val spanDeg = max(dLat, dLng)
        val pCentLat = 0.5 * (pMinLat + pMaxLat)
        val pCentLng = 0.5 * (pMinLng + pMaxLng)

        // Core un-distorted region around plantation
        val corePadLat = max(spanDeg * 0.28, dLat * 0.26)
        val corePadLng = max(spanDeg * 0.28, dLng * 0.26)
        val coreMinLat = pMinLat - corePadLat
        val coreMaxLat = pMaxLat + corePadLat
        val coreMinLng = pMinLng - corePadLng
        val coreMaxLng = pMaxLng + corePadLng

        // Cover up to ~15 km external search radius for connecting gravel & arterial highways anywhere in Sri Lanka
        val maxExternalReachDeg = max(0.145, spanDeg * 14.0)

        val externalFocusPts = mutableListOf<BoundaryCoord>()
        val realGravels = roads.filter { !it.id.startsWith("osm-water-") && it.roadClass == RoadClass.GRAVEL_ROAD && it.points.size >= 2 }
        val realMains = roads.filter { !it.id.startsWith("osm-water-") && it.roadClass == RoadClass.MAIN_ROAD && it.points.size >= 2 }
        val primaryMain = realMains.firstOrNull()

        val gravelEndPts = realGravels.flatMap { it.points }
            .filter { hypot(it.lat - pCentLat, it.lng - pCentLng) <= maxExternalReachDeg }

        for (seg in roads) {
            if (seg.points.size < 2) continue
            val isWater = seg.id.startsWith("osm-water-")
            when {
                seg.roadClass == RoadClass.MAIN_ROAD && !isWater -> {
                    val refToPlant = extractWindowedRoadPoints(
                        seg.points, pCentLat, pCentLng,
                        windowRadiusDeg = max(spanDeg * 1.05, 0.0085),
                        maxReachDeg = maxExternalReachDeg
                    )
                    externalFocusPts.addAll(refToPlant)
                    if (gravelEndPts.isNotEmpty()) {
                        var bestG = gravelEndPts.first()
                        var bestGD = Double.POSITIVE_INFINITY
                        val denseM = densifyPolyline(seg.points, maxStepDeg = 0.0005)
                        for (gp in gravelEndPts) {
                            for (mp in denseM) {
                                val d = hypot(gp.lat - mp.lat, gp.lng - mp.lng)
                                if (d < bestGD) {
                                    bestGD = d
                                    bestG = mp
                                }
                            }
                        }
                        if (bestGD <= maxExternalReachDeg) {
                            externalFocusPts.add(bestG)
                            externalFocusPts.addAll(
                                extractWindowedRoadPoints(
                                    seg.points, bestG.lat, bestG.lng,
                                    windowRadiusDeg = max(spanDeg * 1.10, 0.009),
                                    maxReachDeg = maxExternalReachDeg
                                )
                            )
                        }
                    }
                }
                seg.roadClass == RoadClass.GRAVEL_ROAD && !isWater -> {
                    val maxGR = if (realMains.isNotEmpty()) maxExternalReachDeg else max(spanDeg * 2.2, 0.025)
                    for (p in densifyPolyline(seg.points, maxStepDeg = 0.0006)) {
                        if (hypot(p.lat - pCentLat, p.lng - pCentLng) <= maxGR) {
                            externalFocusPts.add(p)
                        }
                    }
                }
                else -> {
                    val reachLocal = spanDeg * 0.55
                    for (p in seg.points) {
                        val outLat = when {
                            p.lat < pMinLat -> pMinLat - p.lat
                            p.lat > pMaxLat -> p.lat - pMaxLat
                            else -> 0.0
                        }
                        val outLng = when {
                            p.lng < pMinLng -> pMinLng - p.lng
                            p.lng > pMaxLng -> p.lng - pMaxLng
                            else -> 0.0
                        }
                        if (hypot(outLat, outLng) <= reachLocal) {
                            externalFocusPts.add(p)
                        }
                    }
                }
            }
        }

        // Measure excess distances outside the 1:1 core box on each of the 4 cardinal sides
        val rawExcessS = max(0.0, externalFocusPts.minOfOrNull { it.lat }?.let { coreMinLat - it } ?: 0.0)
        val rawExcessN = max(0.0, externalFocusPts.maxOfOrNull { it.lat }?.let { it - coreMaxLat } ?: 0.0)
        val rawExcessW = max(0.0, externalFocusPts.minOfOrNull { it.lng }?.let { coreMinLng - it } ?: 0.0)
        val rawExcessE = max(0.0, externalFocusPts.maxOfOrNull { it.lng }?.let { it - coreMaxLng } ?: 0.0)

        val outerBandCap = spanDeg * 0.36
        val compressThresh = spanDeg * 0.24
        val compressedSides = linkedSetOf<String>()
        if (rawExcessS > compressThresh) compressedSides.add("S")
        if (rawExcessN > compressThresh) compressedSides.add("N")
        if (rawExcessW > compressThresh) compressedSides.add("W")
        if (rawExcessE > compressThresh) compressedSides.add("E")

        fun warpAxis(
            v: Double,
            cMin: Double,
            cMax: Double,
            exLow: Double,
            exHigh: Double
        ): Double {
            if (v in cMin..cMax) return v
            return if (v < cMin) {
                if (exLow <= compressThresh) {
                    val d = min(cMin - v, outerBandCap)
                    cMin - d
                } else {
                    val d = (cMin - v).coerceAtMost(exLow)
                    val frac = (d / exLow).coerceIn(0.0, 1.0)
                    cMin - frac * outerBandCap
                }
            } else {
                if (exHigh <= compressThresh) {
                    val d = min(v - cMax, outerBandCap)
                    cMax + d
                } else {
                    val d = (v - cMax).coerceAtMost(exHigh)
                    val frac = (d / exHigh).coerceIn(0.0, 1.0)
                    cMax + frac * outerBandCap
                }
            }
        }

        val projector: (BoundaryCoord) -> BoundaryCoord = { c ->
            BoundaryCoord(
                lat = warpAxis(c.lat, coreMinLat, coreMaxLat, rawExcessS, rawExcessN),
                lng = warpAxis(c.lng, coreMinLng, coreMaxLng, rawExcessW, rawExcessE),
                easting = c.easting,
                northing = c.northing
            )
        }

        // Compute tight viewport in projected space keeping plantation prominent while framing Gravel + Main Road
        var vMinLat = pMinLat - dLat * 0.10
        var vMaxLat = pMaxLat + dLat * 0.10
        var vMinLng = pMinLng - dLng * 0.10
        var vMaxLng = pMaxLng + dLng * 0.10

        externalFocusPts.forEach { rawPt ->
            val p = projector(rawPt)
            vMinLat = min(vMinLat, p.lat - spanDeg * 0.06)
            vMaxLat = max(vMaxLat, p.lat + spanDeg * 0.06)
            vMinLng = min(vMinLng, p.lng - spanDeg * 0.06)
            vMaxLng = max(vMaxLng, p.lng + spanDeg * 0.06)
        }

        val vp = FocusedMapViewport(
            minLat = max(vMinLat, coreMinLat - outerBandCap - spanDeg * 0.07),
            maxLat = min(vMaxLat, coreMaxLat + outerBandCap + spanDeg * 0.07),
            minLng = max(vMinLng, coreMinLng - outerBandCap - spanDeg * 0.07),
            maxLng = min(vMaxLng, coreMaxLng + outerBandCap + spanDeg * 0.07)
        )

        return CartographicMapProjection(
            viewport = vp,
            compressedSides = compressedSides,
            zigzagBreaks = emptyList(),
            projectCoord = projector
        )
    }

    data class OsmTileSpec(
        val tZ: Int,
        val tx: Int,
        val wx: Int,
        val ty: Int,
        val left: Float,
        val top: Float,
        val tilePx: Float,
        val url: String
    ) {
        val cacheKey: String get() = "osm-$tZ-$wx-$ty"
    }

    data class WebMercatorLayout(
        val effZ: Double,
        val tZ: Int,
        val zSc: Double,
        val mPerPx: Double,
        val cPxX: Double,
        val cPxY: Double,
        val vCX: Double,
        val vCY: Double,
        val viewL: Float,
        val viewT: Float,
        val viewW: Float,
        val viewH: Float,
        val minLat: Double,
        val maxLat: Double,
        val minLng: Double,
        val maxLng: Double
    ) {
        fun toPx(c: BoundaryCoord): Pair<Float, Float> {
            val (wx, wy) = latLngToWorldPx(c.lat, c.lng, tZ.toDouble())
            val sx = (viewL + vCX + (wx - cPxX) * zSc).toFloat()
            val sy = (viewT + vCY + (wy - cPxY) * zSc).toFloat()
            return sx to sy
        }
    }

    data class ScaleBarSpec(
        val meters: Double,
        val label: String,
        val barPx: Float
    )

    fun latLngToWorldPx(lat: Double, lng: Double, zoom: Double): Pair<Double, Double> {
        val scale = 256.0 * 2.0.pow(zoom)
        val clampedLat = lat.coerceIn(-85.05112878, 85.05112878)
        val sinLat = sin(Math.toRadians(clampedLat))
        val wx = ((lng + 180.0) / 360.0) * scale
        val wy = (0.5 - ln((1.0 + sinLat) / (1.0 - sinLat)) / (4.0 * Math.PI)) * scale
        return wx to wy
    }

    /**
     * Undistorted GPS projection aligned 1:1 with standard Google Maps / OpenStreetMap Web Mercator tiles.
     * Never warps or approximates plantation or road coordinates.
     */
    fun buildTrueGpsMapProjection(
        boundary: List<BoundaryCoord>,
        coupes: List<CoupePartition>,
        roads: List<MapRoadSegment>,
        depotGravelKm: Double = 0.0,
        activeCoupeLetter: String? = null
    ): CartographicMapProjection {
        val visibleCoupes = coupes.filter { it.visible && it.polygon.size >= 3 }
        val activeCoupe = activeCoupeLetter?.let { letter ->
            visibleCoupes.find { it.letter.equals(letter, ignoreCase = true) }
        }
        val focusCoupes = if (activeCoupe != null) listOf(activeCoupe) else visibleCoupes
        val manualRoads = roads.filter { it.visible && !it.isAutoGenerated && !it.id.startsWith("osm-") && it.points.size >= 2 }
        val allPts = mutableListOf<BoundaryCoord>().apply {
            if (activeCoupe != null) {
                addAll(activeCoupe.polygon)
            } else {
                addAll(boundary)
                focusCoupes.forEach { addAll(it.polygon) }
            }
            manualRoads.forEach { addAll(it.points) }
        }
        val polyPts = if (activeCoupe != null) {
            activeCoupe.polygon
        } else {
            boundary.takeIf { it.size >= 3 }
                ?: focusCoupes.flatMap { it.polygon }.ifEmpty { allPts }
        }
        if (polyPts.isEmpty()) {
            val fallbackVp = FocusedMapViewport(6.9982, 7.0018, 80.4982, 80.5018)
            return CartographicMapProjection(fallbackVp, emptySet(), emptyList()) { it }
        }
        val pMinLat = polyPts.minOf { it.lat }
        val pMaxLat = polyPts.maxOf { it.lat }
        val pMinLng = polyPts.minOf { it.lng }
        val pMaxLng = polyPts.maxOf { it.lng }
        val dLat = max(1e-4, pMaxLat - pMinLat)
        val dLng = max(1e-4, pMaxLng - pMinLng)
        val spanDeg = max(dLat, dLng)

        val isWiderOrSquare = dLng * 1.15 >= dLat
        val basePadLatTop = max(dLat * 0.10, spanDeg * 0.06)
        val basePadLatBot = max(dLat * 0.14, spanDeg * 0.09)
        val basePadLng = max(dLng * 0.07, spanDeg * 0.05)

        val maxOutLat = if (isWiderOrSquare) max(dLat * 0.62, spanDeg * 0.45) else max(dLat * 0.22, spanDeg * 0.15)
        val maxOutLng = if (isWiderOrSquare) max(dLng * 0.16, spanDeg * 0.12) else max(dLng * 0.55, spanDeg * 0.35)

        var vMinLat = pMinLat - basePadLatBot
        var vMaxLat = pMaxLat + basePadLatTop
        var vMinLng = pMinLng - basePadLng
        var vMaxLng = pMaxLng + basePadLng

        fun includeNearbyPt(pt: BoundaryCoord, outLatCap: Double = maxOutLat, outLngCap: Double = maxOutLng) {
            val outLat = when {
                pt.lat < pMinLat -> pMinLat - pt.lat
                pt.lat > pMaxLat -> pt.lat - pMaxLat
                else -> 0.0
            }
            val outLng = when {
                pt.lng < pMinLng -> pMinLng - pt.lng
                pt.lng > pMaxLng -> pt.lng - pMaxLng
                else -> 0.0
            }
            if (outLat <= outLatCap && outLng <= outLngCap) {
                vMinLat = min(vMinLat, pt.lat - spanDeg * 0.04)
                vMaxLat = max(vMaxLat, pt.lat + spanDeg * 0.04)
                vMinLng = min(vMinLng, pt.lng - spanDeg * 0.04)
                vMaxLng = max(vMaxLng, pt.lng + spanDeg * 0.04)
            }
        }

        manualRoads.forEach { seg ->
            val stepDeg = max(1e-4, spanDeg * 0.06)
            densifyPolyline(seg.points, maxStepDeg = stepDeg).forEach { pt ->
                includeNearbyPt(pt)
            }
        }
        focusCoupes.mapNotNull { it.waysideDepot }.forEach { wd ->
            includeNearbyPt(wd, outLatCap = maxOutLat * 1.1, outLngCap = maxOutLng * 1.1)
        }

        val vp = FocusedMapViewport(
            minLat = max(vMinLat, pMinLat - maxOutLat - spanDeg * 0.04),
            maxLat = min(vMaxLat, pMaxLat + maxOutLat + spanDeg * 0.04),
            minLng = max(vMinLng, pMinLng - maxOutLng - spanDeg * 0.04),
            maxLng = min(vMaxLng, pMaxLng + maxOutLng + spanDeg * 0.04)
        )

        return CartographicMapProjection(
            viewport = vp,
            compressedSides = emptySet(),
            zigzagBreaks = emptyList(),
            projectCoord = { it }
        )
    }

    fun computeWebMercatorLayout(
        vp: FocusedMapViewport,
        viewL: Float,
        viewT: Float,
        viewW: Float,
        viewH: Float,
        padPx: Float = 16f,
        zoomMul: Double = 1.0,
        panX: Double = 0.0,
        panY: Double = 0.0
    ): WebMercatorLayout {
        val safeW = max(32f, viewW)
        val safeH = max(32f, viewH)
        val cLat = 0.5 * (vp.minLat + vp.maxLat)
        val cLng = 0.5 * (vp.minLng + vp.maxLng)
        val pNW = latLngToWorldPx(vp.maxLat, vp.minLng, 0.0)
        val pSE = latLngToWorldPx(vp.minLat, vp.maxLng, 0.0)
        val spanWX = max(1e-7, abs(pSE.first - pNW.first))
        val spanWY = max(1e-7, abs(pSE.second - pNW.second))
        val innerW = max(16.0, safeW - padPx * 2.0)
        val innerH = max(16.0, safeH - padPx * 2.0)
        val baseZ = min(
            ln(innerW / spanWX) / ln(2.0),
            ln(innerH / spanWY) / ln(2.0)
        ).coerceIn(3.0, 18.5)
        val effZ = (baseZ + ln(zoomMul.coerceAtLeast(0.15)) / ln(2.0)).coerceIn(3.0, 22.5)
        val tZ = effZ.roundToInt().coerceIn(3, 21)
        val zSc = 2.0.pow(effZ - tZ)
        val (cPxX, cPxY) = latLngToWorldPx(cLat, cLng, tZ.toDouble())
        val vCX = safeW / 2.0 + panX
        val vCY = safeH / 2.0 + panY
        val metersPerWorldPx = (156543.03392 * cos(Math.toRadians(cLat)).coerceAtLeast(0.2)) / 2.0.pow(tZ)
        val mPerPx = metersPerWorldPx / zSc
        return WebMercatorLayout(
            effZ = effZ,
            tZ = tZ,
            zSc = zSc,
            mPerPx = mPerPx,
            cPxX = cPxX,
            cPxY = cPxY,
            vCX = vCX,
            vCY = vCY,
            viewL = viewL,
            viewT = viewT,
            viewW = safeW,
            viewH = safeH,
            minLat = vp.minLat,
            maxLat = vp.maxLat,
            minLng = vp.minLng,
            maxLng = vp.maxLng
        )
    }

    fun getVisibleOsmTileSpecs(layout: WebMercatorLayout): List<OsmTileSpec> {
        val wc = 1 shl layout.tZ
        val wl = layout.cPxX - layout.vCX / layout.zSc
        val wt = layout.cPxY - layout.vCY / layout.zSc
        val wr = wl + layout.viewW / layout.zSc
        val wb = wt + layout.viewH / layout.zSc
        val xStart = floor(wl / 256.0).toInt()
        val xEnd = floor(wr / 256.0).toInt()
        val yStart = max(0, floor(wt / 256.0).toInt())
        val yEnd = min(wc - 1, floor(wb / 256.0).toInt())
        val tilePx = (256.0 * layout.zSc).toFloat()
        val out = mutableListOf<OsmTileSpec>()
        for (tx in xStart..xEnd) {
            val wx = ((tx % wc) + wc) % wc
            for (ty in yStart..yEnd) {
                val left = (layout.viewL + layout.vCX + (tx * 256.0 - layout.cPxX) * layout.zSc).toFloat()
                val top = (layout.viewT + layout.vCY + (ty * 256.0 - layout.cPxY) * layout.zSc).toFloat()
                out.add(
                    OsmTileSpec(
                        tZ = layout.tZ,
                        tx = tx,
                        wx = wx,
                        ty = ty,
                        left = left,
                        top = top,
                        tilePx = tilePx,
                        url = "https://tile.openstreetmap.org/${layout.tZ}/$wx/$ty.png"
                    )
                )
            }
        }
        return out
    }

    fun formatDynamicScaleRatio(mPerPx: Double, isPdfPt: Boolean = false): String {
        val pxPerMeter = if (isPdfPt) 72.0 / 0.0254 else 160.0 / 0.0254
        val rawDenom = max(100.0, mPerPx * pxPerMeter)
        val steps = listOf(100, 200, 250, 500, 1000, 1500, 2000, 2500, 5000, 7500, 10000, 15000, 20000, 25000, 50000, 100000, 250000)
        val snapped = steps.minByOrNull { abs(it - rawDenom) } ?: rawDenom.roundToInt()
        return "1:$snapped"
    }

    fun pickAccurateScaleBar(mPerPx: Double, minBarPx: Float, maxBarPx: Float): ScaleBarSpec {
        val safeMPerPx = max(1e-4, mPerPx)
        val targetM = safeMPerPx * ((minBarPx + maxBarPx) * 0.5f)
        val steps = listOf(20.0, 50.0, 100.0, 200.0, 250.0, 500.0, 1000.0, 2000.0, 5000.0, 10000.0)
        val valid = steps.filter { val px = (it / safeMPerPx).toFloat(); px in minBarPx..maxBarPx }
        val chosenM = (valid.minByOrNull { abs(it - targetM) } ?: steps.minByOrNull { abs(it - targetM) } ?: 100.0)
        val barPx = (chosenM / safeMPerPx).toFloat().coerceIn(minBarPx, maxBarPx)
        val lbl = if (chosenM >= 1000.0) {
            val km = chosenM / 1000.0
            if (abs(km - km.roundToInt()) < 0.05) "${km.roundToInt()}km" else String.format(Locale.US, "%.1fkm", km)
        } else {
            "${chosenM.roundToInt()}m"
        }
        return ScaleBarSpec(chosenM, lbl, barPx)
    }

    /**
     * Computes a tight, plantation-focused viewport so the plantation fills ~55-75% of the frame
     * while preserving real nearby approach roads, rivers, and road junctions at true GPS scale.
     */
    fun computeFocusedViewport(
        boundary: List<BoundaryCoord>,
        coupes: List<CoupePartition>,
        roads: List<MapRoadSegment>,
        depotGravelKm: Double = 0.0
    ): FocusedMapViewport = buildTrueGpsMapProjection(boundary, coupes, roads, depotGravelKm).viewport

    private fun pointToSegmentDistSq(p: Vec2, a: Vec2, b: Vec2): Double {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val l2 = dx * dx + dy * dy
        if (l2 < 1e-9) return (p.x - a.x).pow(2) + (p.y - a.y).pow(2)
        val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / l2).coerceIn(0.0, 1.0)
        val px = a.x + t * dx
        val py = a.y + t * dy
        return (p.x - px).pow(2) + (p.y - py).pow(2)
    }

    /**
     * Extracts ONLY internal dividing edges separating adjacent Coupes (not outer Plantation Boundary edges)
     * so they can be rendered distinctly in Yellow.
     */
    fun extractInternalCoupeDividers(
        boundary: List<BoundaryCoord>,
        coupes: List<CoupePartition>
    ): List<Pair<BoundaryCoord, BoundaryCoord>> {
        if (coupes.size < 2) return emptyList()
        val refPts = if (boundary.size >= 3) boundary else coupes.flatMap { it.polygon }
        if (refPts.size < 3) return emptyList()
        val oLat = refPts.map { it.lat }.average()
        val oLng = refPts.map { it.lng }.average()
        val bPoly = boundary.map { toMetric(it, oLat, oLng) }
        val result = mutableListOf<Pair<BoundaryCoord, BoundaryCoord>>()
        val seenKeys = HashSet<String>()

        fun ptKey(v: Vec2): String = "${(v.x * 2.0).roundToInt()},${(v.y * 2.0).roundToInt()}"

        for (c in coupes) {
            val pts = c.polygon
            if (pts.size < 3) continue
            for (i in pts.indices) {
                val aCoord = pts[i]
                val bCoord = pts[(i + 1) % pts.size]
                val a = toMetric(aCoord, oLat, oLng)
                val b = toMetric(bCoord, oLat, oLng)
                if (hypot(b.x - a.x, b.y - a.y) < 3.0) continue
                val mid = Vec2(0.5 * (a.x + b.x), 0.5 * (a.y + b.y))
                var onOuter = false
                if (bPoly.size >= 3) {
                    for (j in bPoly.indices) {
                        val b0 = bPoly[j]
                        val b1 = bPoly[(j + 1) % bPoly.size]
                        if (pointToSegmentDistSq(mid, b0, b1) < 9.0) { // within 3m of outer boundary
                            onOuter = true
                            break
                        }
                    }
                }
                if (!onOuter) {
                    val ka = ptKey(a)
                    val kb = ptKey(b)
                    val pairKey = if (ka <= kb) "$ka|$kb" else "$kb|$ka"
                    if (seenKeys.add(pairKey)) {
                        result.add(aCoord to bCoord)
                    }
                }
            }
        }
        return result
    }

    /**
     * Returns an adaptive width/height aspect ratio matching the geographic subject so narrow/tall
     * plantations do not sit inside overly wide boxes with large blank horizontal wings.
     */
    fun computeFocusedFrameAspect(vp: FocusedMapViewport): Float {
        val midLat = 0.5 * (vp.minLat + vp.maxLat)
        val cosLat = cos(Math.toRadians(midLat)).coerceAtLeast(0.5)
        val geoW = max(1e-5, (vp.maxLng - vp.minLng) * cosLat)
        val geoH = max(1e-5, vp.maxLat - vp.minLat)
        return (geoW / geoH).toFloat().coerceIn(0.86f, 1.58f)
    }

    /**
     * Clips a polyline (e.g. Main Road) strictly to [minX..maxX, minY..maxY] in canvas pixels.
     * Returns null if the polyline never crosses the visible frame rectangle.
     */
    fun clipPolylineEndPointsToRect(
        pts: List<Pair<Float, Float>>,
        minX: Float,
        minY: Float,
        maxX: Float,
        maxY: Float
    ): Pair<Pair<Float, Float>, Pair<Float, Float>>? {
        if (pts.size < 2) return null
        fun clipSeg(a: Pair<Float, Float>, b: Pair<Float, Float>): Pair<Pair<Float, Float>, Pair<Float, Float>>? {
            var t0 = 0.0
            var t1 = 1.0
            val dx = (b.first - a.first).toDouble()
            val dy = (b.second - a.second).toDouble()
            val p = doubleArrayOf(-dx, dx, -dy, dy)
            val q = doubleArrayOf(
                (a.first - minX).toDouble(),
                (maxX - a.first).toDouble(),
                (a.second - minY).toDouble(),
                (maxY - a.second).toDouble()
            )
            for (k in 0..3) {
                if (abs(p[k]) < 1e-9) {
                    if (q[k] < 0) return null
                } else {
                    val t = q[k] / p[k]
                    if (p[k] < 0) {
                        if (t > t1) return null
                        if (t > t0) t0 = t
                    } else {
                        if (t < t0) return null
                        if (t < t1) t1 = t
                    }
                }
            }
            return (a.first + (t0 * dx).toFloat() to a.second + (t0 * dy).toFloat()) to
                (a.first + (t1 * dx).toFloat() to a.second + (t1 * dy).toFloat())
        }

        val visiblePts = mutableListOf<Pair<Float, Float>>()
        for (i in 0 until pts.lastIndex) {
            val clipped = clipSeg(pts[i], pts[i + 1])
            if (clipped != null) {
                visiblePts.add(clipped.first)
                visiblePts.add(clipped.second)
            }
        }
        if (visiblePts.isEmpty()) return null
        return visiblePts.first() to visiblePts.last()
    }

    /**
     * Strictly preserves only user-drawn road segments. Auto-generated roads, OSM overlays,
     * and waterways are never synthesized automatically.
     */
    fun generateDefaultAccessRoadsIfNeeded(
        boundary: List<BoundaryCoord>,
        existingRoads: List<MapRoadSegment>,
        coupes: List<CoupePartition> = emptyList(),
        roadDesignMode: RoadDesignMode = RoadDesignMode.BOTH,
        userStartLocation: BoundaryCoord? = null
    ): List<MapRoadSegment> =
        existingRoads.filter { !it.isAutoGenerated && !it.id.startsWith("osm-") }

    /**
     * Exact chord length of intersection of line dot(p, n) = offset inside polygon poly.
     */
    private fun measureCutChordLength(poly: List<Vec2>, nx: Double, ny: Double, offset: Double): Double {
        if (poly.size < 3) return 0.0
        val tx = -ny
        val ty = nx
        val hits = ArrayList<Double>(8)
        for (i in poly.indices) {
            val a = poly[i]
            val b = poly[(i + 1) % poly.size]
            val da = a.x * nx + a.y * ny - offset
            val db = b.x * nx + b.y * ny - offset
            if ((da <= 0.0 && db > 0.0) || (db <= 0.0 && da > 0.0)) {
                val t = -da / (db - da)
                val qx = a.x + t * (b.x - a.x)
                val qy = a.y + t * (b.y - a.y)
                hits.add(qx * tx + qy * ty)
            }
        }
        if (hits.size < 2) return 0.0
        hits.sort()
        var len = 0.0
        var i = 0
        while (i + 1 < hits.size) {
            len += (hits[i + 1] - hits[i])
            i += 2
        }
        return len
    }

    /**
     * Evaluates candidate cut orientations across 0..177 deg to find the orientation that:
     * 1) Minimizes total dividing line length between the two outer plantation boundaries, AND
     * 2) Maximizes unobstructed frontage of sub-blocks onto the nearest existing road.
     */
    private fun computeOptimalCoupeNormalRad(
        poly: List<Vec2>,
        totalPolyAreaM2: Double,
        targetFractions: List<Double>,
        extRoadPts: List<Vec2>,
        span: Double
    ): Double {
        if (targetFractions.isEmpty() || poly.size < 3) return Math.toRadians(90.0)

        // Downsample very dense road point lists for fast angular search
        val sampledRoadPts = if (extRoadPts.size > 96) {
            val step = (extRoadPts.size / 96).coerceAtLeast(1)
            extRoadPts.filterIndexed { idx, _ -> idx % step == 0 }
        } else extRoadPts

        fun minDistToRoad(pts: List<Vec2>): Double {
            if (sampledRoadPts.isEmpty() || pts.isEmpty()) return 0.0
            var best = Double.POSITIVE_INFINITY
            for (i in pts.indices) {
                val a = pts[i]
                val b = pts[(i + 1) % pts.size]
                val mx = 0.5 * (a.x + b.x)
                val my = 0.5 * (a.y + b.y)
                for (r in sampledRoadPts) {
                    val d1 = hypot(a.x - r.x, a.y - r.y)
                    if (d1 < best) best = d1
                    val d2 = hypot(mx - r.x, my - r.y)
                    if (d2 < best) best = d2
                }
            }
            return best
        }

        val globalMinRoadDist = minDistToRoad(poly)
        var bestAngleRad = Math.toRadians(90.0)
        var bestScore = Double.POSITIVE_INFINITY
        var bestCutOffsets = emptyList<Double>()

        for (degStep in 0 until 180 step 3) {
            val rad = Math.toRadians(degStep.toDouble())
            val nx = cos(rad)
            val ny = sin(rad)
            var minT = Double.POSITIVE_INFINITY
            var maxT = Double.NEGATIVE_INFINITY
            for (p in poly) {
                val t = p.x * nx + p.y * ny
                if (t < minT) minT = t
                if (t > maxT) maxT = t
            }

            var totalCutLen = 0.0
            var maxCutLen = 0.0
            val cutOffsets = ArrayList<Double>(targetFractions.size)
            for (frac in targetFractions) {
                val targetArea = totalPolyAreaM2 * frac
                var lo = minT
                var hi = maxT
                repeat(18) {
                    val mid = 0.5 * (lo + hi)
                    val left = clipHalfPlane(poly, nx, ny, mid, keepLess = true)
                    if (abs(polySignedArea(left)) < targetArea) lo = mid else hi = mid
                }
                val c = 0.5 * (lo + hi)
                cutOffsets.add(c)
                val cLen = measureCutChordLength(poly, nx, ny, c)
                totalCutLen += cLen
                if (cLen > maxCutLen) maxCutLen = cLen
            }

            var avgExcessRoadDist = 0.0
            if (sampledRoadPts.isNotEmpty()) {
                var excessSum = 0.0
                val sliceCount = targetFractions.size + 1
                for (i in 0 until sliceCount) {
                    var slice = poly
                    if (i > 0) slice = clipHalfPlane(slice, nx, ny, cutOffsets[i - 1], keepLess = false)
                    if (i < sliceCount - 1) slice = clipHalfPlane(slice, nx, ny, cutOffsets[i], keepLess = true)
                    val d = if (slice.size >= 3) minDistToRoad(slice) else globalMinRoadDist + span
                    excessSum += max(0.0, d - globalMinRoadDist)
                }
                avgExcessRoadDist = excessSum / sliceCount.toDouble()
            }

            // Primary: minimize cut line distance between boundaries;
            // Secondary: orient slices so every sub-block has direct frontage onto nearest existing road.
            val score = totalCutLen + 0.12 * maxCutLen + 0.35 * avgExcessRoadDist
            if (score < bestScore) {
                bestScore = score
                bestAngleRad = rad
                bestCutOffsets = cutOffsets
            }
        }

        // Orient sweep direction so Coupe A is closest to nearest existing road entrance (when one end is closer)
        if (sampledRoadPts.isNotEmpty() && bestCutOffsets.isNotEmpty()) {
            val nx = cos(bestAngleRad)
            val ny = sin(bestAngleRad)
            val firstSlice = clipHalfPlane(poly, nx, ny, bestCutOffsets.first(), keepLess = true)
            val lastSlice = clipHalfPlane(poly, nx, ny, bestCutOffsets.last(), keepLess = false)
            val dFirst = if (firstSlice.size >= 3) minDistToRoad(firstSlice) else Double.POSITIVE_INFINITY
            val dLast = if (lastSlice.size >= 3) minDistToRoad(lastSlice) else Double.POSITIVE_INFINITY
            if (dLast + 4.0 < dFirst) {
                bestAngleRad += Math.PI
            }
        }
        return bestAngleRad
    }

    /**
     * Subdivides the plantation boundary polygon into N Coupes (A, B, C...) with equal-area
     * (or user-adjusted cumulative fractions) cuts oriented so dividing lines have minimum length
     * between outer boundaries and each Coupe faces the nearest existing or constructed road.
     */
    fun partitionPlantationIntoCoupes(
        blockInfo: BlockInfo,
        count: Int,
        angleOffsetDeg: Double = blockInfo.coupeCutAngleOffsetDeg,
        customFractions: List<Double> = blockInfo.coupeCustomCutFractions
    ): List<CoupePartition> {
        val boundary = blockInfo.boundaryCoords
        if (boundary.size < 3 || count < 1) return emptyList()
        val safeN = count.coerceIn(1, 16)

        val oLat = boundary.map { it.lat }.average()
        val oLng = boundary.map { it.lng }.average()
        val rawPoly = boundary.map { toMetric(it, oLat, oLng) }
        val poly = if (polySignedArea(rawPoly) < 0) rawPoly.reversed() else rawPoly
        val totalPolyAreaM2 = abs(polySignedArea(poly)).coerceAtLeast(1.0)
        val totalMetricHa = totalPolyAreaM2 / 10_000.0
        val displayTotalHa = if (blockInfo.extentHa > 0.0) blockInfo.extentHa else totalMetricHa
        val minX = poly.minOf { it.x }
        val maxX = poly.maxOf { it.x }
        val minY = poly.minOf { it.y }
        val maxY = poly.maxOf { it.y }
        val span = max(110.0, max(maxX - minX, maxY - minY))

        val targetFractions = if (customFractions.size == safeN - 1) {
            customFractions.sorted().map { it.coerceIn(0.02, 0.98) }
        } else {
            (1 until safeN).map { k -> k.toDouble() / safeN.toDouble() }
        }

        // Use real/external roads (excluding auto interior tracks & waterways) for road-frontage scoring
        val nonWaterRoads = blockInfo.roadSegments.filter { !it.id.startsWith("osm-water-") && it.points.size >= 2 }
        val fixedRoads = nonWaterRoads.filter { !it.isAutoGenerated }
        val extRoads = fixedRoads.ifEmpty {
            nonWaterRoads.filter { it.roadClass == RoadClass.MAIN_ROAD || it.roadClass == RoadClass.GRAVEL_ROAD }
        }
        val extRoadPts = extRoads.flatMap { r -> r.points.map { toMetric(it, oLat, oLng) } }

        val uniformFractions = (1 until safeN).map { k -> k.toDouble() / safeN.toDouble() }
        val baseNormalRad = computeOptimalCoupeNormalRad(
            poly = poly,
            totalPolyAreaM2 = totalPolyAreaM2,
            targetFractions = uniformFractions,
            extRoadPts = extRoadPts,
            span = span
        )
        val finalAngleRad = baseNormalRad + Math.toRadians(angleOffsetDeg)
        val nx = cos(finalAngleRad)
        val ny = sin(finalAngleRad)

        val projections = poly.map { it.x * nx + it.y * ny }
        val minT = projections.minOrNull() ?: 0.0
        val maxT = projections.maxOrNull() ?: 1.0

        val cutOffsets = mutableListOf<Double>()
        for (frac in targetFractions) {
            val targetArea = totalPolyAreaM2 * frac
            var lo = minT
            var hi = maxT
            repeat(30) {
                val mid = 0.5 * (lo + hi)
                val left = clipHalfPlane(poly, nx, ny, mid, keepLess = true)
                val area = abs(polySignedArea(left))
                if (area < targetArea) lo = mid else hi = mid
            }
            cutOffsets.add(0.5 * (lo + hi))
        }

        val existingByLetter = blockInfo.coupes.associateBy { it.letter }

        val partitions = mutableListOf<CoupePartition>()
        for (i in 0 until safeN) {
            var slice = poly
            if (i > 0) {
                slice = clipHalfPlane(slice, nx, ny, cutOffsets[i - 1], keepLess = false)
            }
            if (i < safeN - 1) {
                slice = clipHalfPlane(slice, nx, ny, cutOffsets[i], keepLess = true)
            }
            if (slice.size < 3) continue
            val areaRatio = (abs(polySignedArea(slice)) / totalPolyAreaM2).coerceIn(0.0, 1.0)
            val coupeHa = ((displayTotalHa * areaRatio) * 10.0).roundToInt() / 10.0
            val letter = ('A' + i).toString()
            val fullName = formatCoupeDisplayName(blockInfo.plantation, blockInfo.block, letter)

            val prevExisting = existingByLetter[letter]
            val prevManual = prevExisting?.manualBoundaries ?: CoupeBoundariesSpec()
            partitions.add(
                CoupePartition(
                    id = "coupe-$letter",
                    letter = letter,
                    fullName = fullName,
                    polygon = slice.map { toBoundaryCoord(it, oLat, oLng) },
                    areaHa = coupeHa,
                    waysideDepot = prevExisting?.waysideDepot,
                    manualBoundaries = prevManual,
                    visible = prevExisting?.visible ?: true
                )
            )
        }
        return partitions
    }

    private fun pointInPoly(pt: Vec2, poly: List<Vec2>): Boolean {
        var inside = false
        var j = poly.size - 1
        for (i in poly.indices) {
            val xi = poly[i].x
            val yi = poly[i].y
            val xj = poly[j].x
            val yj = poly[j].y
            val intersect = ((yi > pt.y) != (yj > pt.y)) &&
                (pt.x < (xj - xi) * (pt.y - yi) / ((yj - yi) + 1e-12) + xi)
            if (intersect) inside = !inside
            j = i
        }
        return inside
    }

    /**
     * Preserves strictly manual coupe boundaries entered by the user. No automatic place guessing.
     */
    fun detectAutoSurroundingsForCoupe(
        target: CoupePartition,
        allCoupes: List<CoupePartition>,
        roads: List<MapRoadSegment>,
        plantationName: String = ""
    ): CoupeBoundariesSpec = CoupeBoundariesSpec(
        north = target.manualBoundaries.north.trim(),
        east = target.manualBoundaries.east.trim(),
        south = target.manualBoundaries.south.trim(),
        west = target.manualBoundaries.west.trim()
    )

    private fun minDistBetweenPolys(a: List<Vec2>, b: List<Vec2>): Double {
        var md = Double.POSITIVE_INFINITY
        for (pa in a) {
            for (pb in b) {
                val d = hypot(pa.x - pb.x, pa.y - pb.y)
                if (d < md) md = d
            }
        }
        return md
    }

    /**
     * Offline Sri Lanka non-highway lorry road estimator (using road network winding tortuosity).
     * Avoids expressways/highways and rounds Main Road distance to nearest integer km.
     */
    fun estimateNonHighwayTruckKmOffline(
        fromLat: Double,
        fromLng: Double,
        toLat: Double,
        toLng: Double
    ): Int {
        val straightKm = ForestryMath.haversineM(fromLat, fromLng, toLat, toLng) / 1000.0
        val windingFactor = when {
            straightKm < 15.0 -> 1.36
            straightKm < 60.0 -> 1.32
            else -> 1.27
        }
        return max(1, (straightKm * windingFactor).roundToInt())
    }

    fun getOriginForDepotDistance(blockInfo: BlockInfo, coupe: CoupePartition? = null): BoundaryCoord? {
        return coupe?.waysideDepot
            ?: blockInfo.userStartLocation
            ?: blockInfo.plannedPlots.firstOrNull()?.let { BoundaryCoord(it.lat, it.lng, it.easting, it.northing) }
            ?: blockInfo.boundaryCoords.takeIf { it.isNotEmpty() }?.let { pts ->
                BoundaryCoord(pts.map { it.lat }.average(), pts.map { it.lng }.average())
            }
    }

    /**
     * Fetches non-highway lorry driving distance via OSRM (exclude=motorway) when internet is available,
     * falling back automatically to offline geodetic lorry road distance when offline.
     */
    suspend fun calculateNonHighwayTruckKm(
        fromLat: Double,
        fromLng: Double,
        toLat: Double,
        toLng: Double
    ): Pair<Int, String> = withContext(Dispatchers.IO) {
        val onlineKm = runCatching {
            val urlStr = String.format(
                Locale.US,
                "https://router.project-osrm.org/route/v1/driving/%.6f,%.6f;%.6f,%.6f?overview=false&exclude=motorway",
                fromLng, fromLat, toLng, toLat
            )
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                requestMethod = "GET"
            }
            if (conn.responseCode == 200) {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val routes = json.optJSONArray("routes")
                if (routes != null && routes.length() > 0) {
                    val distM = routes.getJSONObject(0).optDouble("distance", -1.0)
                    if (distM > 0.0) max(1, (distM / 1000.0).roundToInt()) else null
                } else null
            } else null
        }.getOrNull()

        if (onlineKm != null) {
            onlineKm to "Truck Route (No Highway)"
        } else {
            val offlineKm = estimateNonHighwayTruckKmOffline(fromLat, fromLng, toLat, toLng)
            offlineKm to "Estimated Lorry Route (No Highway)"
        }
    }

    // -------------------------------------------------------------------------
    // Shared Collision-Free Cartographic Label Planner (Live Canvas + PDF/PNG)
    // -------------------------------------------------------------------------

    data class MapBoxRect(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float
    ) {
        fun overlaps(other: MapBoxRect, pad: Float = 2f): Boolean =
            left < other.right + pad && right + pad > other.left &&
                top < other.bottom + pad && bottom + pad > other.top

        fun inside(frame: MapBoxRect, pad: Float = 2f): Boolean =
            left >= frame.left + pad && right <= frame.right - pad &&
                top >= frame.top + pad && bottom <= frame.bottom - pad
    }

    data class PlannedCoupeLabel(
        val text: String,
        val x: Float,
        val y: Float,
        val dotY: Float,
        val isBlockFallback: Boolean = false,
        val areaText: String = ""
    )

    data class PlannedDepotLabel(
        val text: String,
        val x: Float,
        val y: Float,
        val align: Int // 0=LEFT, 1=CENTER, 2=RIGHT
    )

    data class PlannedBreakLabel(
        val x: Float,
        val y: Float,
        val align: Int // 0=LEFT, 2=RIGHT
    )

    data class PlannedTownLabel(
        val text: String,
        val x: Float,
        val y: Float
    )

    data class PlannedRoadLabel(
        val text: String,
        val x: Float,
        val y: Float,
        val angleDeg: Float,
        val roadClass: RoadClass,
        val isWater: Boolean
    )

    data class PlannedPerimLabel(
        val text: String,
        val x: Float,
        val y: Float,
        val align: Int // 0=LEFT, 1=CENTER, 2=RIGHT
    )

    data class CartographicLabelPlan(
        val coupeLabels: List<PlannedCoupeLabel>,
        val depotLabels: List<PlannedDepotLabel>,
        val breakLabel: PlannedBreakLabel?,
        val townLabels: List<PlannedTownLabel>,
        val roadLabels: List<PlannedRoadLabel>,
        val perimLabels: List<PlannedPerimLabel>,
        val osmPlaceLabels: List<PlannedTownLabel> = emptyList()
    )

    private fun canonicalRoadKey(name: String): String {
        val cleaned = name.trim().lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
        return when {
            cleaned == "main road" || cleaned == "main rd" -> "main_road"
            cleaned.startsWith("gravel access road") || cleaned == "gravel road" -> "gravel_access_road"
            cleaned == "forest road" || cleaned == "forest track" -> "forest_road"
            else -> cleaned
        }
    }

    fun pointInPolyPx(px: Float, py: Float, polyPx: List<Pair<Float, Float>>): Boolean {
        if (polyPx.size < 3) return false
        var inside = false
        var j = polyPx.size - 1
        for (i in polyPx.indices) {
            val xi = polyPx[i].first
            val yi = polyPx[i].second
            val xj = polyPx[j].first
            val yj = polyPx[j].second
            val intersect = ((yi > py) != (yj > py)) &&
                (px < (xj - xi) * (py - yi) / ((yj - yi) + 1e-6f) + xi)
            if (intersect) inside = !inside
            j = i
        }
        return inside
    }

    private fun ptDistToSegSq(
        px: Float,
        py: Float,
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float
    ): Float {
        val dx = bx - ax
        val dy = by - ay
        val l2 = dx * dx + dy * dy
        if (l2 < 1e-6f) {
            val ex = px - ax
            val ey = py - ay
            return ex * ex + ey * ey
        }
        val t = (((px - ax) * dx + (py - ay) * dy) / l2).coerceIn(0f, 1f)
        val cx = ax + t * dx
        val cy = ay + t * dy
        val rx = px - cx
        val ry = py - cy
        return rx * rx + ry * ry
    }

    private fun segIntersectsSegPx(
        ax: Float, ay: Float, bx: Float, by: Float,
        cx: Float, cy: Float, dx: Float, dy: Float
    ): Boolean {
        fun orient(p1x: Float, p1y: Float, p2x: Float, p2y: Float, p3x: Float, p3y: Float): Float =
            (p2x - p1x) * (p3y - p1y) - (p2y - p1y) * (p3x - p1x)
        val o1 = orient(ax, ay, bx, by, cx, cy)
        val o2 = orient(ax, ay, bx, by, dx, dy)
        val o3 = orient(cx, cy, dx, dy, ax, ay)
        val o4 = orient(cx, cy, dx, dy, bx, by)
        if (((o1 > 0f && o2 < 0f) || (o1 < 0f && o2 > 0f)) &&
            ((o3 > 0f && o4 < 0f) || (o3 < 0f && o4 > 0f))
        ) return true
        return false
    }

    fun isPointInsideOrNearPolyPx(
        px: Float,
        py: Float,
        polyPx: List<Pair<Float, Float>>,
        marginPx: Float = 2f
    ): Boolean {
        if (polyPx.size < 3) return false
        if (pointInPolyPx(px, py, polyPx)) return true
        val m2 = marginPx * marginPx
        for (i in polyPx.indices) {
            val a = polyPx[i]
            val b = polyPx[(i + 1) % polyPx.size]
            if (ptDistToSegSq(px, py, a.first, a.second, b.first, b.second) <= m2) return true
        }
        return false
    }

    fun rectHitsPolyPx(
        box: MapBoxRect,
        polyPx: List<Pair<Float, Float>>,
        marginPx: Float = 2f
    ): Boolean {
        if (polyPx.size < 3) return false
        val l = box.left - marginPx
        val t = box.top - marginPx
        val r = box.right + marginPx
        val b = box.bottom + marginPx
        val cx = 0.5f * (l + r)
        val cy = 0.5f * (t + b)
        val testPts = listOf(
            l to t, cx to t, r to t,
            r to cy, r to b, cx to b,
            l to b, l to cy, cx to cy
        )
        if (testPts.any { (px, py) -> pointInPolyPx(px, py, polyPx) }) return true
        if (polyPx.any { (vx, vy) -> vx in l..r && vy in t..b }) return true
        val rectEdges = listOf(
            listOf(l, t, r, t),
            listOf(r, t, r, b),
            listOf(r, b, l, b),
            listOf(l, b, l, t)
        )
        for (i in polyPx.indices) {
            val p1 = polyPx[i]
            val p2 = polyPx[(i + 1) % polyPx.size]
            for (e in rectEdges) {
                if (segIntersectsSegPx(p1.first, p1.second, p2.first, p2.second, e[0], e[1], e[2], e[3])) {
                    return true
                }
            }
        }
        return false
    }

    fun rotatedRectHitsPolyPx(
        cx: Float,
        cy: Float,
        width: Float,
        height: Float,
        angleDeg: Float,
        polyPx: List<Pair<Float, Float>>,
        marginPx: Float = 2.5f
    ): Boolean {
        if (polyPx.size < 3) return false
        val rad = Math.toRadians(angleDeg.toDouble())
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()
        val hw = width * 0.5f + marginPx
        val hh = height * 0.5f + marginPx
        fun toWorld(lx: Float, ly: Float): Pair<Float, Float> =
            (cx + lx * cosA - ly * sinA) to (cy + lx * sinA + ly * cosA)
        val corners = listOf(
            toWorld(-hw, -hh),
            toWorld(hw, -hh),
            toWorld(hw, hh),
            toWorld(-hw, hh)
        )
        val samples = corners + listOf(
            cx to cy,
            toWorld(0f, -hh),
            toWorld(0f, hh),
            toWorld(-hw, 0f),
            toWorld(hw, 0f)
        )
        if (samples.any { (px, py) -> isPointInsideOrNearPolyPx(px, py, polyPx, marginPx) }) return true
        for (i in polyPx.indices) {
            val p1 = polyPx[i]
            val p2 = polyPx[(i + 1) % polyPx.size]
            for (cIdx in corners.indices) {
                val c1 = corners[cIdx]
                val c2 = corners[(cIdx + 1) % corners.size]
                if (segIntersectsSegPx(p1.first, p1.second, p2.first, p2.second, c1.first, c1.second, c2.first, c2.second)) {
                    return true
                }
            }
        }
        return false
    }

    fun planCartographicLabels(
        frameL: Float,
        frameT: Float,
        frameR: Float,
        frameB: Float,
        densityScale: Float,
        boundary: List<BoundaryCoord>,
        coupes: List<CoupePartition>,
        roads: List<MapRoadSegment>,
        activeCoupeLetter: String?,
        blockLabel: String,
        plantationLabel: String,
        mainRoadTown1: String,
        mainRoadTown2: String,
        blockSurroundings: CoupeBoundariesSpec,
        proj: CartographicMapProjection,
        polyPx: List<Pair<Float, Float>>,
        depotPx: List<Pair<Float, Float>>,
        scaleBarRect: MapBoxRect,
        toPx: (BoundaryCoord) -> Pair<Float, Float>,
        toPxRaw: (BoundaryCoord) -> Pair<Float, Float>,
        measureText: (text: String, textSizePx: Float) -> Float
    ): CartographicLabelPlan {
        val frame = MapBoxRect(frameL, frameT, frameR, frameB)
        val occupied = mutableListOf<MapBoxRect>()
        occupied.add(scaleBarRect)

        // Reserve all visible Wayside Depot points inside the frame so labels never overlap their dot symbols
        val visibleDepotPx = depotPx.filter { (dx, dy) ->
            dx in (frameL + 4f)..(frameR - 4f) && dy in (frameT + 4f)..(frameB - 4f)
        }
        val safeDepotPx = visibleDepotPx.filter { (dx, dy) ->
            !isPointInsideOrNearPolyPx(dx, dy, polyPx, 3.5f * densityScale)
        }
        val depotR = 6.5f * densityScale
        visibleDepotPx.forEach { (dx, dy) ->
            occupied.add(MapBoxRect(dx - depotR, dy - depotR, dx + depotR, dy + depotR))
        }
        // Reserve outside Zigzag symbol boxes
        val zigR = 9f * densityScale
        val outsideZigzags = proj.zigzagBreaks.filter { zb ->
            val (zx, zy) = toPxRaw(zb.pt)
            !isPointInsideOrNearPolyPx(zx, zy, polyPx, 4f * densityScale)
        }
        outsideZigzags.forEach { zb ->
            val (zx, zy) = toPxRaw(zb.pt)
            occupied.add(MapBoxRect(zx - zigR, zy - zigR, zx + zigR, zy + zigR))
        }

        val pMinX = polyPx.minOfOrNull { it.first } ?: (frameL + (frameR - frameL) * 0.25f)
        val pMaxX = polyPx.maxOfOrNull { it.first } ?: (frameL + (frameR - frameL) * 0.75f)
        val pMinY = polyPx.minOfOrNull { it.second } ?: (frameT + (frameB - frameT) * 0.2f)
        val pMaxY = polyPx.maxOfOrNull { it.second } ?: (frameT + (frameB - frameT) * 0.8f)

        fun textBox(text: String, x: Float, yBaseline: Float, sizePx: Float, align: Int): MapBoxRect {
            val w = measureText(text, sizePx)
            val h = sizePx * 1.15f
            val l = when (align) {
                0 -> x
                2 -> x - w
                else -> x - w * 0.5f
            }
            return MapBoxRect(l, yBaseline - h * 0.85f, l + w, yBaseline + h * 0.25f)
        }

        fun hasCollision(
            box: MapBoxRect,
            pad: Float = 2.5f * densityScale,
            forbidPolyHit: Boolean = true
        ): Boolean =
            !box.inside(frame, 2f * densityScale) ||
                occupied.any { it.overlaps(box, pad) } ||
                (forbidPolyHit && rectHitsPolyPx(box, polyPx, 2.5f * densityScale))

        // 1. Coupe Labels (COUPE A, B, C... with Area in ha) or Block Code fallback inside plantation
        val coupeLabels = mutableListOf<PlannedCoupeLabel>()
        val coupeFontPx = 8.8f * densityScale
        val minSep = 16f * densityScale
        val allVisibleCoupes = coupes.filter { it.visible && it.polygon.size >= 3 }
        val activeCoupeObj = activeCoupeLetter?.let { letter ->
            allVisibleCoupes.find { it.letter.equals(letter, ignoreCase = true) }
        }
        val visibleCoupes = if (activeCoupeObj != null) listOf(activeCoupeObj) else allVisibleCoupes
        val visibleRoads = roads.filter { it.visible && !it.isAutoGenerated && !it.id.startsWith("osm-") }
        if (visibleCoupes.isNotEmpty()) {
            visibleCoupes.forEach { coupe ->
                val cPts = coupe.polygon.map(toPx)
                var lx = cPts.map { it.first }.average().toFloat()
                var ly = cPts.map { it.second }.average().toFloat()
                val nearDepot = visibleDepotPx.minByOrNull { (dx, dy) -> hypot((dx - lx).toDouble(), (dy - ly).toDouble()) }
                if (nearDepot != null) {
                    val dist = hypot((lx - nearDepot.first).toDouble(), (ly - nearDepot.second).toDouble()).toFloat()
                    if (dist < minSep) {
                        val placeAbove = nearDepot.second > frameT + 28f * densityScale
                        lx = nearDepot.first
                        ly = if (placeAbove) nearDepot.second - minSep else nearDepot.second + minSep
                    }
                }
                val txt = "COUPE ${coupe.letter.uppercase(Locale.US)}"
                val areaStr = if (coupe.areaHa > 0.0) String.format(Locale.US, "%.1f ha", coupe.areaHa) else ""
                val halfW = max(measureText(txt, coupeFontPx), measureText(areaStr, 7.2f * densityScale)) * 0.5f + 4f * densityScale
                lx = lx.coerceIn(frameL + halfW, frameR - halfW)
                ly = ly.coerceIn(frameT + 16f * densityScale, frameB - 18f * densityScale)
                val dotY = ly - 7f * densityScale
                val baselineY = ly + 3.5f * densityScale
                coupeLabels.add(PlannedCoupeLabel(txt, lx, baselineY, dotY, false, areaStr))
                val cBox = textBox(txt, lx, baselineY, coupeFontPx, 1)
                val extraBottom = if (areaStr.isNotEmpty()) 11f * densityScale else 0f
                occupied.add(cBox.copy(top = min(cBox.top, dotY - 3f * densityScale), bottom = cBox.bottom + extraBottom))
            }
        } else if (boundary.size >= 3) {
            val insideLabel = plantationLabel.trim().ifBlank {
                blockLabel.trim().takeUnless { it == "01/001" }.orEmpty()
            }
            if (insideLabel.isNotBlank()) {
                val bPts = boundary.map(toPx)
                var area2 = 0.0
                var cxSum = 0.0
                var cySum = 0.0
                for (i in bPts.indices) {
                    val a = bPts[i]
                    val b = bPts[(i + 1) % bPts.size]
                    val cross = a.first.toDouble() * b.second.toDouble() - b.first.toDouble() * a.second.toDouble()
                    area2 += cross
                    cxSum += (a.first + b.first) * cross
                    cySum += (a.second + b.second) * cross
                }
                val (rawLx, rawLy) = if (abs(area2) > 1e-2) {
                    val cx = (cxSum / (3.0 * area2)).toFloat()
                    val cy = (cySum / (3.0 * area2)).toFloat()
                    if (pointInPolyPx(cx, cy, bPts)) cx to cy
                    else bPts.map { it.first }.average().toFloat() to bPts.map { it.second }.average().toFloat()
                } else {
                    bPts.map { it.first }.average().toFloat() to bPts.map { it.second }.average().toFloat()
                }
                val halfW = measureText(insideLabel, 10.0f * densityScale) * 0.5f + 4f * densityScale
                val lx = rawLx.coerceIn(frameL + halfW, (frameR - halfW).coerceAtLeast(frameL + halfW))
                val ly = rawLy.coerceIn(frameT + 14f * densityScale, (frameB - 14f * densityScale).coerceAtLeast(frameT + 14f * densityScale))
                val baselineY = ly + 3.5f * densityScale
                coupeLabels.add(PlannedCoupeLabel(insideLabel, lx, baselineY, ly, true))
                occupied.add(textBox(insideLabel, lx, baselineY, 10.0f * densityScale, 1))
            }
        }

        // 2. Manual Road Labels (for user-drawn visible roads with non-blank editable labels)
        val roadLabels = mutableListOf<PlannedRoadLabel>()
        val roadFontPx = 7.6f * densityScale
        val sortedRoads = visibleRoads.filter { it.points.size >= 2 }.sortedByDescending {
            when (it.roadClass) {
                RoadClass.MAIN_ROAD -> 5
                RoadClass.PROPOSED_FOREST_ROAD -> 4
                RoadClass.GRAVEL_ROAD -> 3
                RoadClass.FOREST_TRACK -> 2
            }
        }

        for (seg in sortedRoads) {
            val rawNm = seg.name.trim()
            if (rawNm.isBlank()) continue
            val txt = if (rawNm.length > 32) rawNm.take(30) + ".." else rawNm
            val txtW = measureText(txt, roadFontPx)

            val pxPts = proj.projectPolyline(seg.points).map(toPxRaw)
            data class CandidateSpot(val mx: Float, val my: Float, val angleDeg: Float, val score: Float)
            val spots = mutableListOf<CandidateSpot>()

            for (i in 0 until pxPts.lastIndex) {
                val a = pxPts[i]
                val bPt = pxPts[i + 1]
                val dxSeg = bPt.first - a.first
                val dySeg = bPt.second - a.second
                val segLen = hypot(dxSeg.toDouble(), dySeg.toDouble()).toFloat()
                if (segLen < 3.5f * densityScale) continue
                var ang = Math.toDegrees(atan2(dySeg.toDouble(), dxSeg.toDouble())).toFloat()
                if (ang > 90f) ang -= 180f
                if (ang < -90f) ang += 180f
                val nx = -dySeg / segLen
                val ny = dxSeg / segLen

                for (tFrac in listOf(0.5f, 0.3f, 0.7f)) {
                    val baseX = a.first + dxSeg * tFrac
                    val baseY = a.second + dySeg * tFrac
                    for (nOffRaw in listOf(0f, -8f, 8f, -15f, 15f)) {
                        val nOff = nOffRaw * densityScale
                        val mx = baseX + nx * nOff
                        val my = baseY + ny * nOff
                        if (mx in (frameL + 16f * densityScale)..(frameR - 16f * densityScale) &&
                            my in (frameT + 12f * densityScale)..(frameB - 12f * densityScale)
                        ) {
                            val score = segLen * (if (tFrac == 0.5f) 1.0f else 0.85f) - abs(nOffRaw) * 0.25f
                            spots.add(CandidateSpot(mx, my, ang, score))
                        }
                    }
                }
            }

            spots.sortByDescending { it.score }
            var placedSpot: CandidateSpot? = null
            for (sp in spots) {
                val rad = Math.toRadians(sp.angleDeg.toDouble())
                val cosA = abs(cos(rad)).toFloat()
                val sinA = abs(sin(rad)).toFloat()
                val halfSpanX = 0.5f * (txtW * cosA + roadFontPx * sinA)
                val halfSpanY = 0.5f * (txtW * sinA + roadFontPx * cosA)
                val ly = sp.my - 4f * densityScale
                val box = MapBoxRect(sp.mx - halfSpanX, ly - halfSpanY, sp.mx + halfSpanX, ly + halfSpanY)
                if (!hasCollision(box, 1.5f * densityScale, forbidPolyHit = false)) {
                    placedSpot = sp
                    occupied.add(box)
                    break
                }
            }
            if (placedSpot != null) {
                roadLabels.add(
                    PlannedRoadLabel(
                        text = txt,
                        x = placedSpot.mx,
                        y = placedSpot.my - 4f * densityScale,
                        angleDeg = placedSpot.angleDeg,
                        roadClass = seg.roadClass,
                        isWater = false
                    )
                )
            }
        }

        return CartographicLabelPlan(
            coupeLabels = coupeLabels,
            depotLabels = emptyList(),
            breakLabel = null,
            townLabels = emptyList(),
            roadLabels = roadLabels,
            perimLabels = emptyList(),
            osmPlaceLabels = emptyList()
        )
    }
}
