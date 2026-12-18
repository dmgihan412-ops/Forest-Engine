package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.domain.PlantationMappingEngine
import kotlin.math.*

// Official STC Cartographic Sheet Palette matching reference plan
val StcMapRoadBg = Color.White
val StcMapBoundaryMaroon = Color(0xFF8B1E1E)
val StcMapCoupeGreen = Color(0xFF578E5F)
val StcMapCoupeLightGreen = Color(0xFF6B9E72)
val StcMapCoupeFillActive = Color(0xFF578E5F).copy(alpha = 0.56f)
val StcMapCoupeFillInactive = Color(0xFF578E5F).copy(alpha = 0.30f)
val StcMapDividerYellow = Color(0xFFEAB308)
val StcMapDividerYellowHalo = Color(0xFF854D0E)
val StcMapMainRoadBlack = Color(0xFF1F2937)
val StcMapMainRoadHalo = Color(0xFFCBD5E1)
val StcMapGravelCasing = Color(0xFF57534E)
val StcMapGravelFill = Color(0xFFEAE2CE)
val StcMapWaysideAmber = Color(0xFFF59E0B)
val StcMapForestRoadGrey = Color(0xFF475569)
val StcMapProposedCasing = Color(0xFF9A3412)
val StcMapProposedFill = Color(0xFFFDBA74)
val StcMapSelectionBlue = Color(0xFF0284C7)

@Composable
fun NorthScaleBadge(
    scaleText: String = "",
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.padding(4.dp)
    ) {
        Text("N", color = Color(0xFF0F172A), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
        Canvas(modifier = Modifier.size(width = 20.dp, height = 34.dp)) {
            val w = size.width
            val h = size.height
            val head = Path().apply {
                moveTo(w / 2f, 0f)
                lineTo(w * 0.85f, h * 0.45f)
                lineTo(w / 2f, h * 0.36f)
                lineTo(w * 0.15f, h * 0.45f)
                close()
            }
            drawPath(head, Color(0xFF0F172A), style = Stroke(width = 1.5.dp.toPx(), join = StrokeJoin.Round))
            drawLine(
                color = Color(0xFF0F172A),
                start = Offset(w / 2f, h * 0.36f),
                end = Offset(w / 2f, h),
                strokeWidth = 1.5.dp.toPx()
            )
        }
        if (scaleText.isNotBlank()) {
            Text(scaleText, color = Color(0xFF0F172A), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private data class LegendSpec(
    val title: String,
    val subtitle: String,
    val kind: String
)

@Composable
fun StandardMapLegendBox(
    modifier: Modifier = Modifier,
    compact: Boolean = true,
    namedMainRoad: String? = null
) {
    val entries = listOf(
        LegendSpec("Coupe", "", "box"),
        LegendSpec("Plantation Boundary", "", "boundary_rect"),
        LegendSpec("Main Road", namedMainRoad?.takeIf { it.isNotBlank() }?.let { "(${it.take(26)})" } ?: "", "thick_solid"),
        LegendSpec("Gravel Road", "(with Road Break Symbol)", "gravel_break"),
        LegendSpec("Wayside Depot", "", "dot"),
        LegendSpec("Forest Road", "", "dotted"),
        LegendSpec("Coupe Boundaries", "", "yellow_solid"),
        LegendSpec("Proposed Forest Road", "", "proposed_double")
    )
    val swatchW = if (compact) 28.dp else 36.dp
    val baseRowH = if (compact) 17.dp else 21.dp
    val subRowH = if (compact) 24.dp else 28.dp
    val labelSize = if (compact) 8.2.sp else 9.8.sp
    val subSize = if (compact) 7.1.sp else 8.4.sp
    val labelLineH = if (compact) 9.5.sp else 11.5.sp

    Surface(
        color = Color.White,
        border = BorderStroke(1.dp, Color(0xFF0F172A)),
        shape = RoundedCornerShape(1.dp),
        modifier = modifier
    ) {
        Column {
            Text(
                text = "Legends",
                color = Color(0xFF0F172A),
                fontSize = if (compact) 10.sp else 11.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
            HorizontalDivider(color = Color(0xFF0F172A), thickness = 0.8.dp)
            entries.forEachIndexed { idx, spec ->
                val rowH = if (spec.subtitle.isNotBlank()) subRowH else baseRowH
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.heightIn(min = rowH)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .width(swatchW)
                            .height(rowH)
                            .background(Color.White)
                            .border(0.4.dp, Color(0xFF0F172A))
                    ) {
                        when (spec.kind) {
                            "box" -> Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.72f)
                                    .height(10.dp)
                                    .background(StcMapRoadBg)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(StcMapCoupeGreen.copy(alpha = 0.72f))
                                        .border(0.8.dp, Color(0xFF0F172A))
                                )
                            }
                            "boundary_rect" -> Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.72f)
                                    .height(10.dp)
                                    .background(Color.White)
                                    .border(2.0.dp, StcMapBoundaryMaroon)
                            )
                            "thick_solid" -> Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.76f)
                                    .height(3.6.dp)
                                    .background(StcMapMainRoadBlack)
                            )
                            "gravel_break" -> Canvas(modifier = Modifier.fillMaxWidth(0.82f).height(10.dp)) {
                                val cy = size.height / 2f
                                drawLine(StcMapGravelCasing, Offset(0f, cy), Offset(size.width, cy), strokeWidth = 3.0.dp.toPx())
                                drawLine(StcMapGravelFill, Offset(0f, cy), Offset(size.width, cy), strokeWidth = 1.4.dp.toPx())
                                val mx = size.width / 2f
                                drawLine(Color.White, Offset(mx - 3.6.dp.toPx(), cy), Offset(mx + 3.6.dp.toPx(), cy), strokeWidth = 4.5.dp.toPx())
                                drawLine(StcMapGravelCasing, Offset(mx - 2.3.dp.toPx(), cy + 3.2.dp.toPx()), Offset(mx + 0.1.dp.toPx(), cy - 3.2.dp.toPx()), strokeWidth = 1.2.dp.toPx())
                                drawLine(StcMapGravelCasing, Offset(mx + 0.1.dp.toPx(), cy + 3.2.dp.toPx()), Offset(mx + 2.4.dp.toPx(), cy - 3.2.dp.toPx()), strokeWidth = 1.2.dp.toPx())
                            }
                            "dot" -> Canvas(modifier = Modifier.size(10.dp)) {
                                drawCircle(color = Color.White, radius = size.minDimension / 2f)
                                drawCircle(color = StcMapWaysideAmber, radius = size.minDimension / 2.6f)
                                drawCircle(color = Color(0xFF0F172A), radius = size.minDimension / 2.6f, style = Stroke(width = 1.0.dp.toPx()))
                                drawCircle(color = Color(0xFF0F172A), radius = size.minDimension / 7f)
                            }
                            "dotted" -> Canvas(modifier = Modifier.fillMaxWidth(0.74f).height(4.dp)) {
                                drawLine(
                                    color = StcMapForestRoadGrey,
                                    start = Offset(0f, size.height / 2f),
                                    end = Offset(size.width, size.height / 2f),
                                    strokeWidth = 1.5.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 3f))
                                )
                            }
                            "yellow_solid" -> Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.76f)
                                    .height(2.2.dp)
                                    .background(StcMapDividerYellow)
                            )
                            "proposed_double" -> Canvas(modifier = Modifier.fillMaxWidth(0.76f).height(6.dp)) {
                                val cy = size.height / 2f
                                drawLine(StcMapProposedCasing, Offset(0f, cy), Offset(size.width, cy), strokeWidth = 3.2.dp.toPx())
                                drawLine(StcMapProposedFill, Offset(0f, cy), Offset(size.width, cy), strokeWidth = 1.4.dp.toPx())
                            }
                        }
                    }
                    Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)) {
                        Text(
                            text = spec.title,
                            color = Color(0xFF0F172A),
                            fontSize = labelSize,
                            lineHeight = labelLineH,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (spec.subtitle.isNotBlank()) {
                            Text(
                                text = spec.subtitle,
                                color = Color(0xFF0F172A),
                                fontSize = subSize,
                                lineHeight = subSize
                            )
                        }
                    }
                }
                if (idx < entries.lastIndex) {
                    HorizontalDivider(color = Color(0xFF0F172A), thickness = 0.5.dp)
                }
            }
        }
    }
}

/**
 * Computes screen pixel -> WGS84 geographic coordinates from WebMercatorLayout.
 */
private fun pxToLatLng(
    px: Float,
    py: Float,
    layout: PlantationMappingEngine.WebMercatorLayout
): BoundaryCoord {
    val worldX = (px - layout.viewL - layout.vCX) / layout.zSc + layout.cPxX
    val worldY = (py - layout.viewT - layout.vCY) / layout.zSc + layout.cPxY
    val scale = 256.0 * 2.0.pow(layout.tZ.toDouble())
    val lng = (worldX / scale) * 360.0 - 180.0
    val n = Math.PI - (2.0 * Math.PI * worldY) / scale
    val lat = Math.toDegrees(atan(sinh(n)))
    return BoundaryCoord(lat = lat, lng = lng)
}

private data class DragHandleTarget(
    val featureKey: String,
    val vertexIndex: Int
)

/**
 * Adaptive ecological hillshade + manual vector cartography map frame supporting interactive
 * click-to-draw polygons/polylines/markers, snapping, vertex dragging, visibility toggles, and metric scale bar.
 */
@Composable
fun SnugPlantationMapFrame(
    boundary: List<BoundaryCoord>,
    coupes: List<CoupePartition>,
    roads: List<MapRoadSegment>,
    activeCoupeLetter: String?,
    ecologicalZone: EcologicalZone = EcologicalZone.WET_ZONE,
    showPlantationBoundary: Boolean = true,
    showCoupeDividers: Boolean = true,
    manualWaysideDepots: List<ManualWaysideDepotFeature> = emptyList(),
    manualRoadBreaks: List<ManualRoadBreakFeature> = emptyList(),
    manualCoupeDividers: List<ManualCoupeDividerFeature> = emptyList(),
    manualTextAnnotations: List<ManualTextAnnotation> = emptyList(),
    activeTool: MapDrawTool = MapDrawTool.SELECT_MOVE,
    snapEnabled: Boolean = true,
    sketchPoints: List<BoundaryCoord> = emptyList(),
    selectedFeatureKey: String? = null,
    editorZoom: Float = 1f,
    editorPanX: Float = 0f,
    editorPanY: Float = 0f,
    blockLabel: String = "",
    plantationLabel: String = "",
    expandToFill: Boolean = false,
    onCanvasTap: (coord: BoundaryCoord, hitFeatureKey: String?, hitRoadAngleDeg: Double) -> Unit = { _, _, _ -> },
    onBeginDragUndo: () -> Unit = {},
    onDragFeatureVertex: (featureKey: String, vertexIdx: Int, newCoord: BoundaryCoord) -> Unit = { _, _, _ -> },
    onZoomAt: (factor: Float, focalOffsetX: Float, focalOffsetY: Float) -> Unit = { _, _, _ -> },
    onPan: (dx: Float, dy: Float) -> Unit = { _, _ -> },
    onScaleTextChange: (String) -> Unit = {},
    testTagName: String = "plantation_map_canvas",
    modifier: Modifier = Modifier
) {
    // Combine all visible coordinates for viewport calculation
    val allExtraPts = remember(
        boundary, coupes, roads, manualWaysideDepots, manualRoadBreaks, manualCoupeDividers, manualTextAnnotations
    ) {
        buildList {
            addAll(boundary)
            coupes.filter { it.visible }.forEach { addAll(it.polygon) }
            roads.filter { it.visible }.forEach { addAll(it.points) }
            manualWaysideDepots.filter { it.visible }.forEach { add(BoundaryCoord(it.lat, it.lng)) }
            manualRoadBreaks.filter { it.visible }.forEach { add(BoundaryCoord(it.lat, it.lng)) }
            manualCoupeDividers.filter { it.visible }.forEach { addAll(it.points) }
            manualTextAnnotations.filter { it.visible }.forEach { add(BoundaryCoord(it.lat, it.lng)) }
        }
    }
    val effectiveBoundary = remember(boundary, allExtraPts) {
        boundary.ifEmpty { allExtraPts }
    }
    val visibleCoupes = remember(coupes) { coupes.filter { it.visible && it.polygon.size >= 3 } }
    val targetCoupe = remember(visibleCoupes, activeCoupeLetter) {
        activeCoupeLetter?.let { letter ->
            visibleCoupes.find { it.letter.equals(letter, ignoreCase = true) }
        }
    }
    val isBlockWise = targetCoupe != null
    val displayCoupes = remember(visibleCoupes, targetCoupe, isBlockWise) {
        if (isBlockWise) listOf(targetCoupe!!) else visibleCoupes
    }
    val proj = remember(effectiveBoundary, coupes, roads, activeCoupeLetter) {
        PlantationMappingEngine.buildTrueGpsMapProjection(
            boundary = effectiveBoundary,
            coupes = coupes,
            roads = roads,
            activeCoupeLetter = activeCoupeLetter
        )
    }
    val frameAspect = remember(proj) {
        PlantationMappingEngine.computeFocusedFrameAspect(proj.viewport).coerceIn(0.88f, 1.26f)
    }

    val density = LocalDensity.current
    val viewConfig = LocalViewConfiguration.current
    var canvasSizePx by remember { mutableStateOf(IntSize.Zero) }
    val padPxValue = with(density) { 8.dp.toPx() }
    val terrainBounds = remember(
        canvasSizePx, proj.viewport, editorZoom, editorPanX, editorPanY, padPxValue
    ) {
        if (canvasSizePx.width > 10 && canvasSizePx.height > 10) {
            val w = canvasSizePx.width.toFloat()
            val h = canvasSizePx.height.toFloat()
            val layout = PlantationMappingEngine.computeWebMercatorLayout(
                vp = proj.viewport,
                viewL = 0f,
                viewT = 0f,
                viewW = w,
                viewH = h,
                padPx = padPxValue,
                zoomMul = editorZoom.toDouble(),
                panX = editorPanX.toDouble(),
                panY = editorPanY.toDouble()
            )
            val nw = pxToLatLng(0f, 0f, layout)
            val se = pxToLatLng(w, h, layout)
            doubleArrayOf(se.lat, nw.lat, nw.lng, se.lng)
        } else {
            doubleArrayOf(
                proj.viewport.minLat,
                proj.viewport.maxLat,
                proj.viewport.minLng,
                proj.viewport.maxLng
            )
        }
    }

    // Terrain hillshade bitmap + vector contours anchored to visible geographic coordinates
    val terrainBitmap = remember(
        terrainBounds[0], terrainBounds[1], terrainBounds[2], terrainBounds[3], ecologicalZone
    ) {
        val w = 180
        val h = 180
        val pixels = PlantationMappingEngine.generateHillshadePixels(
            widthPx = w,
            heightPx = h,
            minLat = terrainBounds[0],
            maxLat = terrainBounds[1],
            minLng = terrainBounds[2],
            maxLng = terrainBounds[3],
            zone = ecologicalZone
        )
        Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    val terrainContours = remember(
        terrainBounds[0], terrainBounds[1], terrainBounds[2], terrainBounds[3], ecologicalZone
    ) {
        PlantationMappingEngine.generateContourSegmentsNormalized(
            cols = 40,
            rows = 40,
            minLat = terrainBounds[0],
            maxLat = terrainBounds[1],
            minLng = terrainBounds[2],
            maxLng = terrainBounds[3],
            zone = ecologicalZone
        )
    }
    val zonePalette = remember(ecologicalZone) {
        PlantationMappingEngine.terrainPalette(ecologicalZone)
    }

    var dragTarget by remember { mutableStateOf<DragHandleTarget?>(null) }

    val curProj by rememberUpdatedState(proj)
    val curTool by rememberUpdatedState(activeTool)
    val curSnap by rememberUpdatedState(snapEnabled)
    val curSelectedKey by rememberUpdatedState(selectedFeatureKey)
    val curCoupes by rememberUpdatedState(coupes)
    val curRoads by rememberUpdatedState(roads)
    val curBoundary by rememberUpdatedState(boundary)
    val curShowBoundary by rememberUpdatedState(showPlantationBoundary)
    val curDepots by rememberUpdatedState(manualWaysideDepots)
    val curBreaks by rememberUpdatedState(manualRoadBreaks)
    val curDividers by rememberUpdatedState(manualCoupeDividers)
    val curLabels by rememberUpdatedState(manualTextAnnotations)
    val curSketch by rememberUpdatedState(sketchPoints)
    val curZoom by rememberUpdatedState(editorZoom)
    val curPanX by rememberUpdatedState(editorPanX)
    val curPanY by rememberUpdatedState(editorPanY)
    val curOnTap by rememberUpdatedState(onCanvasTap)
    val curOnBeginUndo by rememberUpdatedState(onBeginDragUndo)
    val curOnDragVertex by rememberUpdatedState(onDragFeatureVertex)
    val curOnZoomAt by rememberUpdatedState(onZoomAt)
    val curOnPan by rememberUpdatedState(onPan)

    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = if (expandToFill) modifier.fillMaxSize() else modifier.fillMaxWidth()
    ) {
        val frameModifier = if (expandToFill) {
            Modifier.fillMaxSize()
        } else {
            val maxH = 400.dp
            val fitW = min(maxWidth.value, maxH.value * frameAspect).dp
            val fitH = (fitW.value / frameAspect).coerceIn(250f, maxH.value).dp
            Modifier.width(fitW).height(fitH)
        }

        Box(
            modifier = frameModifier
                .border(1.2.dp, Color(0xFF0F172A))
                .clipToBounds()
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { canvasSizePx = it }
                    .testTag(testTagName)
                    .pointerInput(Unit) {
                        val snapRadiusPx = 14.dp.toPx()
                        val pickRadius = 18.dp.toPx()
                        val hitRadius = 20.dp.toPx()
                        val edgeHitRadius = 16.dp.toPx()

                        fun currentLayout(): PlantationMappingEngine.WebMercatorLayout =
                            PlantationMappingEngine.computeWebMercatorLayout(
                                vp = curProj.viewport,
                                viewL = 0f,
                                viewT = 0f,
                                viewW = size.width.toFloat(),
                                viewH = size.height.toFloat(),
                                padPx = 8.dp.toPx(),
                                zoomMul = curZoom.toDouble(),
                                panX = curPanX.toDouble(),
                                panY = curPanY.toDouble()
                            )

                        fun snapCoordIfEnabled(
                            rawPx: Offset,
                            layout: PlantationMappingEngine.WebMercatorLayout
                        ): BoundaryCoord {
                            if (!curSnap) return pxToLatLng(rawPx.x, rawPx.y, layout)
                            val candCoords = buildList {
                                addAll(curBoundary)
                                curCoupes.filter { it.visible }.forEach { addAll(it.polygon) }
                                curRoads.filter { it.visible }.forEach { addAll(it.points) }
                                curDividers.filter { it.visible }.forEach { addAll(it.points) }
                                addAll(curSketch)
                            }
                            var bestPt: BoundaryCoord? = null
                            var bestDist = snapRadiusPx
                            for (c in candCoords) {
                                val (sx, sy) = layout.toPx(c)
                                val d = hypot((sx - rawPx.x).toDouble(), (sy - rawPx.y).toDouble()).toFloat()
                                if (d < bestDist) {
                                    bestDist = d
                                    bestPt = c
                                }
                            }
                            return bestPt ?: pxToLatLng(rawPx.x, rawPx.y, layout)
                        }

                        fun detectHitFeature(
                            tap: Offset,
                            layout: PlantationMappingEngine.WebMercatorLayout
                        ): Pair<String?, Double> {
                            var bestKey: String? = null
                            var bestDist = hitRadius
                            var bestAngle = 45.0

                            curDepots.filter { it.visible }.forEach { d ->
                                val (px, py) = layout.toPx(BoundaryCoord(d.lat, d.lng))
                                val dist = hypot((px - tap.x).toDouble(), (py - tap.y).toDouble()).toFloat()
                                if (dist < bestDist) {
                                    bestDist = dist
                                    bestKey = "depot:${d.id}"
                                }
                            }
                            curBreaks.filter { it.visible }.forEach { br ->
                                val (px, py) = layout.toPx(BoundaryCoord(br.lat, br.lng))
                                val dist = hypot((px - tap.x).toDouble(), (py - tap.y).toDouble()).toFloat()
                                if (dist < bestDist) {
                                    bestDist = dist
                                    bestKey = "break:${br.id}"
                                }
                            }
                            curLabels.filter { it.visible }.forEach { lbl ->
                                val (px, py) = layout.toPx(BoundaryCoord(lbl.lat, lbl.lng))
                                val dist = hypot((px - tap.x).toDouble(), (py - tap.y).toDouble()).toFloat()
                                if (dist < bestDist) {
                                    bestDist = dist
                                    bestKey = "label:${lbl.id}"
                                }
                            }

                            fun distPtToSeg(ax: Float, ay: Float, bx: Float, by: Float): Float {
                                val dx = bx - ax
                                val dy = by - ay
                                val l2 = dx * dx + dy * dy
                                val t = if (l2 < 1e-4f) 0f else (((tap.x - ax) * dx + (tap.y - ay) * dy) / l2).coerceIn(0f, 1f)
                                return hypot((tap.x - (ax + t * dx)).toDouble(), (tap.y - (ay + t * dy)).toDouble()).toFloat()
                            }

                            curRoads.filter { it.visible && !it.isAutoGenerated }.forEach { seg ->
                                val pxPts = seg.points.map { layout.toPx(it) }
                                for (i in 0 until pxPts.lastIndex) {
                                    val (ax, ay) = pxPts[i]
                                    val (bx, by) = pxPts[i + 1]
                                    val d = distPtToSeg(ax, ay, bx, by)
                                    if (d < bestDist) {
                                        bestDist = d
                                        bestKey = "road:${seg.id}"
                                        bestAngle = Math.toDegrees(atan2((by - ay).toDouble(), (bx - ax).toDouble()))
                                    }
                                }
                            }

                            curDividers.filter { it.visible }.forEach { div ->
                                val pxPts = div.points.map { layout.toPx(it) }
                                for (i in 0 until pxPts.lastIndex) {
                                    val d = distPtToSeg(pxPts[i].first, pxPts[i].second, pxPts[i + 1].first, pxPts[i + 1].second)
                                    if (d < bestDist) {
                                        bestDist = d
                                        bestKey = "divider:${div.id}"
                                    }
                                }
                            }

                            if (bestKey == null) {
                                curCoupes.filter { it.visible && it.polygon.size >= 3 }.forEach { c ->
                                    val polyPx = c.polygon.map { layout.toPx(it) }
                                    if (PlantationMappingEngine.pointInPolyPx(tap.x, tap.y, polyPx)) {
                                        bestKey = "coupe:${c.id}"
                                    }
                                }
                            }

                            if (bestKey == null && curShowBoundary && curBoundary.size >= 3) {
                                val bPx = curBoundary.map { layout.toPx(it) }
                                for (i in bPx.indices) {
                                    val a = bPx[i]
                                    val bPt = bPx[(i + 1) % bPx.size]
                                    if (distPtToSeg(a.first, a.second, bPt.first, bPt.second) < edgeHitRadius) {
                                        bestKey = "boundary"
                                        break
                                    }
                                }
                            }

                            return bestKey to bestAngle
                        }

                        fun findDragHandle(
                            pos: Offset,
                            layout: PlantationMappingEngine.WebMercatorLayout
                        ): DragHandleTarget? {
                            var best: DragHandleTarget? = null
                            var bestDist = pickRadius
                            fun checkPts(key: String, pts: List<BoundaryCoord>) {
                                pts.forEachIndexed { idx, c ->
                                    val (px, py) = layout.toPx(c)
                                    val d = hypot((px - pos.x).toDouble(), (py - pos.y).toDouble()).toFloat()
                                    if (d < bestDist) {
                                        bestDist = d
                                        best = DragHandleTarget(key, idx)
                                    }
                                }
                            }
                            val selKey = curSelectedKey
                            if (selKey == "boundary") {
                                checkPts("boundary", curBoundary)
                            } else if (selKey?.startsWith("coupe:") == true) {
                                val id = selKey.removePrefix("coupe:")
                                curCoupes.find { it.id == id }?.let { checkPts(selKey, it.polygon) }
                            } else if (selKey?.startsWith("road:") == true) {
                                val id = selKey.removePrefix("road:")
                                curRoads.find { it.id == id }?.let { checkPts(selKey, it.points) }
                            } else if (selKey?.startsWith("divider:") == true) {
                                val id = selKey.removePrefix("divider:")
                                curDividers.find { it.id == id }?.let { checkPts(selKey, it.points) }
                            }
                            curDepots.filter { it.visible }.forEach { d ->
                                checkPts("depot:${d.id}", listOf(BoundaryCoord(d.lat, d.lng)))
                            }
                            curBreaks.filter { it.visible }.forEach { br ->
                                checkPts("break:${br.id}", listOf(BoundaryCoord(br.lat, br.lng)))
                            }
                            curLabels.filter { it.visible }.forEach { lbl ->
                                checkPts("label:${lbl.id}", listOf(BoundaryCoord(lbl.lat, lbl.lng)))
                            }
                            return best
                        }

                        awaitEachGesture {
                            val firstDown = awaitFirstDown(requireUnconsumed = false)
                            val initialTarget = if (curTool == MapDrawTool.SELECT_MOVE) {
                                findDragHandle(firstDown.position, currentLayout())
                            } else null
                            dragTarget = initialTarget
                            var isMultiTouch = false
                            var isDragging = false
                            var hasBegunUndo = false
                            var prevCentroid = firstDown.position
                            var prevSpan = 0f
                            var lastPos = firstDown.position

                            while (true) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) {
                                    if (!isMultiTouch && !isDragging && curTool != MapDrawTool.PAN) {
                                        val lyt = currentLayout()
                                        val (hitKey, roadAngle) = detectHitFeature(firstDown.position, lyt)
                                        val coord = if (curTool == MapDrawTool.SELECT_MOVE) {
                                            pxToLatLng(firstDown.position.x, firstDown.position.y, lyt)
                                        } else {
                                            snapCoordIfEnabled(firstDown.position, lyt)
                                        }
                                        curOnTap(coord, hitKey, roadAngle)
                                    }
                                    dragTarget = null
                                    break
                                }

                                if (pressed.size >= 2) {
                                    isMultiTouch = true
                                    dragTarget = null
                                    var cx = 0f
                                    var cy = 0f
                                    pressed.forEach { cx += it.position.x; cy += it.position.y }
                                    cx /= pressed.size
                                    cy /= pressed.size
                                    val centroid = Offset(cx, cy)
                                    var span = 0f
                                    pressed.forEach {
                                        span += hypot((it.position.x - cx).toDouble(), (it.position.y - cy).toDouble()).toFloat()
                                    }
                                    span = (span / pressed.size) * 2f

                                    if (prevSpan <= 0f) {
                                        prevCentroid = centroid
                                        prevSpan = span
                                    } else {
                                        val dx = centroid.x - prevCentroid.x
                                        val dy = centroid.y - prevCentroid.y
                                        if (hypot(dx.toDouble(), dy.toDouble()) > 0.3) {
                                            curOnPan(dx, dy)
                                        }
                                        if (prevSpan > 12f && span > 12f) {
                                            val factor = (span / prevSpan).coerceIn(0.75f, 1.35f)
                                            if (abs(factor - 1f) > 0.002f) {
                                                curOnZoomAt(factor, centroid.x - size.width / 2f, centroid.y - size.height / 2f)
                                            }
                                        }
                                        prevCentroid = centroid
                                        prevSpan = span
                                    }
                                    pressed.forEach { it.consume() }
                                } else if (!isMultiTouch) {
                                    val p = pressed.first()
                                    val moveDist = hypot(
                                        (p.position.x - firstDown.position.x).toDouble(),
                                        (p.position.y - firstDown.position.y).toDouble()
                                    ).toFloat()
                                    if (!isDragging && moveDist > viewConfig.touchSlop) {
                                        isDragging = true
                                    }
                                    if (isDragging) {
                                        val delta = p.position - lastPos
                                        if (dragTarget != null && curTool == MapDrawTool.SELECT_MOVE) {
                                            if (!hasBegunUndo) {
                                                hasBegunUndo = true
                                                curOnBeginUndo()
                                            }
                                            val lyt = currentLayout()
                                            val newCoord = pxToLatLng(p.position.x, p.position.y, lyt)
                                            curOnDragVertex(dragTarget!!.featureKey, dragTarget!!.vertexIndex, newCoord)
                                            p.consume()
                                        } else if (curTool == MapDrawTool.PAN || (curTool == MapDrawTool.SELECT_MOVE && dragTarget == null)) {
                                            if (hypot(delta.x.toDouble(), delta.y.toDouble()) > 0.2) {
                                                curOnPan(delta.x, delta.y)
                                            }
                                            p.consume()
                                        }
                                    }
                                    lastPos = p.position
                                }
                            }
                        }
                    }
            ) {
                val layout = PlantationMappingEngine.computeWebMercatorLayout(
                    vp = proj.viewport,
                    viewL = 0f,
                    viewT = 0f,
                    viewW = size.width,
                    viewH = size.height,
                    padPx = 8.dp.toPx(),
                    zoomMul = editorZoom.toDouble(),
                    panX = editorPanX.toDouble(),
                    panY = editorPanY.toDouble()
                )
                val scaleText = PlantationMappingEngine.formatDynamicScaleRatio(layout.mPerPx, isPdfPt = false)
                onScaleTextChange(scaleText)

                // 1. Ecological terrain hillshade background
                drawImage(
                    image = terrainBitmap,
                    dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1))
                )

                // 2. Smooth organic topographic contour lines
                val majorContourColor = Color(zonePalette.contourMajorArgb).copy(alpha = 0.52f)
                val minorContourColor = Color(zonePalette.contourMinorArgb).copy(alpha = 0.36f)
                terrainContours.forEach { (isMajor, seg) ->
                    drawLine(
                        color = if (isMajor) majorContourColor else minorContourColor,
                        start = Offset(seg[0] * size.width, seg[1] * size.height),
                        end = Offset(seg[2] * size.width, seg[3] * size.height),
                        strokeWidth = if (isMajor) 1.0.dp.toPx() else 0.6.dp.toPx()
                    )
                }

                // 3. Visible Coupe Polygons (block-wise shows ONLY selected coupe in light green)
                displayCoupes.forEach { coupe ->
                    val path = Path().apply {
                        coupe.polygon.forEachIndexed { idx, c ->
                            val (px, py) = layout.toPx(c)
                            if (idx == 0) moveTo(px, py) else lineTo(px, py)
                        }
                        close()
                    }
                    val isSel = selectedFeatureKey == "coupe:${coupe.id}"
                    drawPath(path, StcMapCoupeFillActive)
                    drawPath(
                        path,
                        color = if (isSel) StcMapSelectionBlue else Color(0xFF1F2937),
                        style = Stroke(width = if (isSel) 2.2.dp.toPx() else 1.0.dp.toPx(), join = StrokeJoin.Round)
                    )
                }
                if (displayCoupes.isEmpty() && showPlantationBoundary && boundary.size >= 3) {
                    val path = Path().apply {
                        boundary.forEachIndexed { idx, c ->
                            val (px, py) = layout.toPx(c)
                            if (idx == 0) moveTo(px, py) else lineTo(px, py)
                        }
                        close()
                    }
                    drawPath(path, StcMapCoupeFillActive)
                }

                // 4. Red Plantation Boundary (#8B1E1E) — wraps active coupe only in block-wise mode
                val redOutlinePoly = if (isBlockWise) targetCoupe!!.polygon else boundary
                if ((isBlockWise || showPlantationBoundary) && redOutlinePoly.size >= 3) {
                    val bPath = Path().apply {
                        redOutlinePoly.forEachIndexed { idx, c ->
                            val (px, py) = layout.toPx(c)
                            if (idx == 0) moveTo(px, py) else lineTo(px, py)
                        }
                        close()
                    }
                    val isSel = !isBlockWise && selectedFeatureKey == "boundary"
                    drawPath(
                        bPath,
                        color = if (isSel) StcMapSelectionBlue else StcMapBoundaryMaroon,
                        style = Stroke(width = if (isSel) 3.4.dp.toPx() else 2.8.dp.toPx(), join = StrokeJoin.Round)
                    )
                }

                // 5. Coupe Boundaries (Yellow auto-extracted dividers + manual coupe divider lines)
                if (showCoupeDividers) {
                    if (!isBlockWise) {
                        val dividers = PlantationMappingEngine.extractInternalCoupeDividers(boundary, visibleCoupes)
                        dividers.forEach { (a, bPt) ->
                            val (ax, ay) = layout.toPx(a)
                            val (bx, by) = layout.toPx(bPt)
                            drawLine(StcMapDividerYellowHalo, Offset(ax, ay), Offset(bx, by), strokeWidth = 2.6.dp.toPx())
                            drawLine(StcMapDividerYellow, Offset(ax, ay), Offset(bx, by), strokeWidth = 1.6.dp.toPx())
                        }
                    }
                    manualCoupeDividers.filter { it.visible && it.points.size >= 2 }.forEach { div ->
                        val p = Path().apply {
                            div.points.forEachIndexed { idx, c ->
                                val (px, py) = layout.toPx(c)
                                if (idx == 0) moveTo(px, py) else lineTo(px, py)
                            }
                        }
                        val isSel = selectedFeatureKey == "divider:${div.id}"
                        drawPath(
                            p,
                            color = if (isSel) StcMapSelectionBlue else StcMapDividerYellowHalo,
                            style = Stroke(width = if (isSel) 3.8.dp.toPx() else 2.8.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)
                        )
                        drawPath(
                            p,
                            color = StcMapDividerYellow,
                            style = Stroke(width = 1.8.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)
                        )
                    }
                }

                // 6. Visible Manual Road Polylines
                val visibleRoads = roads.filter { it.visible && !it.isAutoGenerated && !it.id.startsWith("osm-") && it.points.size >= 2 }
                visibleRoads.forEach { seg ->
                    val rPath = Path().apply {
                        seg.points.forEachIndexed { idx, c ->
                            val (px, py) = layout.toPx(c)
                            if (idx == 0) moveTo(px, py) else lineTo(px, py)
                        }
                    }
                    val isSel = selectedFeatureKey == "road:${seg.id}"
                    if (isSel) {
                        drawPath(
                            rPath,
                            color = StcMapSelectionBlue.copy(alpha = 0.45f),
                            style = Stroke(width = 8.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)
                        )
                    }
                    when (seg.roadClass) {
                        RoadClass.MAIN_ROAD -> {
                            drawPath(rPath, StcMapMainRoadHalo, style = Stroke(width = 6.2.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round))
                            drawPath(rPath, StcMapMainRoadBlack, style = Stroke(width = 4.2.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round))
                        }
                        RoadClass.GRAVEL_ROAD -> {
                            drawPath(rPath, StcMapGravelCasing, style = Stroke(width = 4.4.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round))
                            drawPath(rPath, StcMapGravelFill, style = Stroke(width = 2.2.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round))
                        }
                        RoadClass.FOREST_TRACK -> {
                            drawPath(
                                rPath,
                                StcMapForestRoadGrey,
                                style = Stroke(
                                    width = 1.6.dp.toPx(),
                                    join = StrokeJoin.Round,
                                    cap = StrokeCap.Round,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                                )
                            )
                        }
                        RoadClass.PROPOSED_FOREST_ROAD -> {
                            drawPath(rPath, StcMapProposedCasing, style = Stroke(width = 4.4.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round))
                            drawPath(rPath, StcMapProposedFill, style = Stroke(width = 2.0.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round))
                        }
                    }
                }

                // 7. Manual Road Breaks (White break + '//' parallel bars + callout text)
                manualRoadBreaks.filter { it.visible }.forEach { br ->
                    val (bx, by) = layout.toPx(BoundaryCoord(br.lat, br.lng))
                    val rad = Math.toRadians(br.angleDeg)
                    val tx = cos(rad).toFloat()
                    val ty = sin(rad).toFloat()
                    val nx = -ty
                    val ny = tx
                    val isSel = selectedFeatureKey == "break:${br.id}"

                    val gapHalf = 5.5.dp.toPx()
                    drawLine(
                        color = Color.White,
                        start = Offset(bx - tx * gapHalf, by - ty * gapHalf),
                        end = Offset(bx + tx * gapHalf, by + ty * gapHalf),
                        strokeWidth = 7.5.dp.toPx()
                    )
                    val slashHalf = 5.5.dp.toPx()
                    val sep = 2.8.dp.toPx()
                    val colorSlash = if (isSel) StcMapSelectionBlue else StcMapGravelCasing
                    for (s in listOf(-sep, sep)) {
                        val cx = bx + tx * s
                        val cy = by + ty * s
                        drawLine(
                            color = colorSlash,
                            start = Offset(cx - nx * slashHalf - tx * 2.dp.toPx(), cy - ny * slashHalf - ty * 2.dp.toPx()),
                            end = Offset(cx + nx * slashHalf + tx * 2.dp.toPx(), cy + ny * slashHalf + ty * 2.dp.toPx()),
                            strokeWidth = 1.6.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                    drawBreakCalloutLabel(br.label, bx + 11.dp.toPx(), by - 1.dp.toPx(), isSel)
                }

                // 8. Manual Wayside Depots (+ legacy depot points if set)
                val allDepotsToDraw = buildList {
                    manualWaysideDepots.filter { it.visible }.forEach { add(Triple("depot:${it.id}", it.name, BoundaryCoord(it.lat, it.lng))) }
                    coupes.filter { it.visible && it.waysideDepot != null }.forEach { c ->
                        c.waysideDepot?.let { add(Triple("legacy-wd:${c.id}", "Wayside Depot", it)) }
                    }
                }
                allDepotsToDraw.forEach { (key, name, coord) ->
                    val (dx, dy) = layout.toPx(coord)
                    val isSel = selectedFeatureKey == key
                    drawCircle(color = Color.White, radius = 6.2.dp.toPx(), center = Offset(dx, dy))
                    drawCircle(color = StcMapWaysideAmber, radius = 4.6.dp.toPx(), center = Offset(dx, dy))
                    drawCircle(
                        color = if (isSel) StcMapSelectionBlue else Color(0xFF0F172A),
                        radius = 4.6.dp.toPx(),
                        center = Offset(dx, dy),
                        style = Stroke(width = if (isSel) 2.0.dp.toPx() else 1.1.dp.toPx())
                    )
                    drawCircle(color = Color(0xFF0F172A), radius = 1.5.dp.toPx(), center = Offset(dx, dy))
                    drawMapHaloText(name.ifBlank { "Wayside Depot" }, dx + 8.dp.toPx(), dy + 3.dp.toPx(), 9.sp.toPx(), bold = true, leftAlign = true)
                }

                // 9. Coupe Center Dots + Labels + Manual Road Labels
                val scaleSpec = PlantationMappingEngine.pickAccurateScaleBar(layout.mPerPx, 48.dp.toPx(), 104.dp.toPx())
                val sbRect = PlantationMappingEngine.MapBoxRect(
                    8.dp.toPx(),
                    size.height - 26.dp.toPx(),
                    16.dp.toPx() + scaleSpec.barPx,
                    size.height - 4.dp.toPx()
                )
                val measurePaint = Paint().apply {
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                val labelPlan = PlantationMappingEngine.planCartographicLabels(
                    frameL = 0f,
                    frameT = 0f,
                    frameR = size.width,
                    frameB = size.height,
                    densityScale = density.density,
                    boundary = boundary,
                    coupes = displayCoupes,
                    roads = visibleRoads,
                    activeCoupeLetter = activeCoupeLetter,
                    blockLabel = blockLabel,
                    plantationLabel = plantationLabel,
                    mainRoadTown1 = "",
                    mainRoadTown2 = "",
                    blockSurroundings = CoupeBoundariesSpec(),
                    proj = proj,
                    polyPx = redOutlinePoly.map { layout.toPx(it) },
                    depotPx = allDepotsToDraw.map { layout.toPx(it.third) },
                    scaleBarRect = sbRect,
                    toPx = { layout.toPx(it) },
                    toPxRaw = { layout.toPx(it) },
                    measureText = { t, px ->
                        measurePaint.textSize = px
                        measurePaint.measureText(t)
                    }
                )

                labelPlan.coupeLabels.forEach { cl ->
                    if (!cl.isBlockFallback) {
                        drawCircle(color = Color(0xFF0F172A), radius = 2.4.dp.toPx(), center = Offset(cl.x, cl.dotY))
                    }
                    val labelSp = if (cl.isBlockFallback) 11.sp else 10.sp
                    drawMapHaloText(cl.text, cl.x, cl.y, labelSp.toPx(), bold = true, leftAlign = false)
                    if (cl.areaText.isNotEmpty()) {
                        drawMapHaloText(cl.areaText, cl.x, cl.y + 10.dp.toPx(), 8.2.sp.toPx(), bold = false, leftAlign = false)
                    }
                }

                labelPlan.roadLabels.forEach { rl ->
                    val rad = Math.toRadians(rl.angleDeg.toDouble())
                    drawContext.canvas.nativeCanvas.save()
                    drawContext.canvas.nativeCanvas.translate(rl.x, rl.y)
                    drawContext.canvas.nativeCanvas.rotate(rl.angleDeg)
                    val pFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = if (rl.roadClass == RoadClass.PROPOSED_FOREST_ROAD) 0xFF7C2D12.toInt() else 0xFF0F172A.toInt()
                        textSize = 8.8.sp.toPx()
                        typeface = Typeface.create(
                            Typeface.SANS_SERIF,
                            if (rl.roadClass == RoadClass.PROPOSED_FOREST_ROAD) Typeface.BOLD_ITALIC else Typeface.BOLD
                        )
                        textAlign = Paint.Align.CENTER
                    }
                    val pHalo = Paint(pFill).apply {
                        color = 0xE6FFFFFF.toInt()
                        style = Paint.Style.STROKE
                        strokeWidth = 2.5.dp.toPx()
                    }
                    drawContext.canvas.nativeCanvas.drawText(rl.text, 0f, 0f, pHalo)
                    drawContext.canvas.nativeCanvas.drawText(rl.text, 0f, 0f, pFill)
                    drawContext.canvas.nativeCanvas.restore()
                    // Keep rad referenced cleanly if needed
                    if (rad.isNaN()) Unit
                }

                // 10. Manual Free Text Labels
                manualTextAnnotations.filter { it.visible && it.text.isNotBlank() }.forEach { lbl ->
                    val (lx, ly) = layout.toPx(BoundaryCoord(lbl.lat, lbl.lng))
                    val isSel = selectedFeatureKey == "label:${lbl.id}"
                    drawMapHaloText(
                        text = lbl.text,
                        x = lx,
                        y = ly,
                        sizePx = 9.2.sp.toPx(),
                        bold = !lbl.italic,
                        leftAlign = false,
                        textColor = if (isSel) 0xFF0284C7.toInt() else 0xFF0F172A.toInt(),
                        italic = lbl.italic
                    )
                }

                // 11. Selection Vertex Handles (in SELECT_MOVE mode)
                if (activeTool == MapDrawTool.SELECT_MOVE && selectedFeatureKey != null) {
                    val handlePts = when {
                        selectedFeatureKey == "boundary" -> boundary
                        selectedFeatureKey.startsWith("coupe:") -> {
                            val id = selectedFeatureKey.removePrefix("coupe:")
                            coupes.find { it.id == id }?.polygon.orEmpty()
                        }
                        selectedFeatureKey.startsWith("road:") -> {
                            val id = selectedFeatureKey.removePrefix("road:")
                            roads.find { it.id == id }?.points.orEmpty()
                        }
                        selectedFeatureKey.startsWith("divider:") -> {
                            val id = selectedFeatureKey.removePrefix("divider:")
                            manualCoupeDividers.find { it.id == id }?.points.orEmpty()
                        }
                        else -> emptyList()
                    }
                    handlePts.forEach { c ->
                        val (hx, hy) = layout.toPx(c)
                        drawCircle(color = Color.White, radius = 5.5.dp.toPx(), center = Offset(hx, hy))
                        drawCircle(color = StcMapSelectionBlue, radius = 3.8.dp.toPx(), center = Offset(hx, hy))
                    }
                }

                // 12. Active Sketch Preview Overlay
                if (sketchPoints.isNotEmpty()) {
                    val skPx = sketchPoints.map { layout.toPx(it) }
                    if (skPx.size >= 2) {
                        val sPath = Path().apply {
                            skPx.forEachIndexed { i, p ->
                                if (i == 0) moveTo(p.first, p.second) else lineTo(p.first, p.second)
                            }
                            if ((activeTool == MapDrawTool.COUPE || activeTool == MapDrawTool.PLANTATION_BOUNDARY) && skPx.size >= 3) {
                                close()
                            }
                        }
                        if ((activeTool == MapDrawTool.COUPE || activeTool == MapDrawTool.PLANTATION_BOUNDARY) && skPx.size >= 3) {
                            drawPath(sPath, StcMapSelectionBlue.copy(alpha = 0.16f))
                        }
                        drawPath(sPath, StcMapSelectionBlue, style = Stroke(width = 2.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))
                    }
                    skPx.forEachIndexed { idx, p ->
                        drawCircle(color = Color.White, radius = 5.dp.toPx(), center = Offset(p.first, p.second))
                        drawCircle(
                            color = if (idx == 0) Color(0xFF16A34A) else StcMapSelectionBlue,
                            radius = 3.5.dp.toPx(),
                            center = Offset(p.first, p.second)
                        )
                    }
                }

                // 13. Bottom-Left Crisp Cartographic Scale Bar (matching reference 0 ___ 100m)
                val barW = scaleSpec.barPx
                val barH = 4.dp.toPx()
                val bx0 = 10.dp.toPx()
                val by0 = size.height - 12.dp.toPx()
                drawRect(
                    color = Color.White.copy(alpha = 0.85f),
                    topLeft = Offset(bx0 - 4.dp.toPx(), by0 - 13.dp.toPx()),
                    size = Size(barW + 18.dp.toPx(), 20.dp.toPx())
                )
                drawRect(Color(0xFF0F172A), topLeft = Offset(bx0, by0), size = Size(barW * 0.5f, barH))
                drawRect(Color.White, topLeft = Offset(bx0 + barW * 0.5f, by0), size = Size(barW * 0.5f, barH))
                drawRect(Color(0xFF0F172A), topLeft = Offset(bx0, by0), size = Size(barW, barH), style = Stroke(0.9.dp.toPx()))
                drawMapHaloText("0", bx0, by0 - 3.dp.toPx(), 8.sp.toPx(), bold = true, leftAlign = false)
                drawMapHaloText(scaleSpec.label, bx0 + barW, by0 - 3.dp.toPx(), 8.sp.toPx(), bold = true, leftAlign = false)
            }
        }
    }
}

private fun DrawScope.drawBreakCalloutLabel(label: String, x: Float, y: Float, highlighted: Boolean) {
    val lines = label.split("\n").map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf("Road Break") }
    lines.forEachIndexed { idx, line ->
        drawMapHaloText(
            text = line,
            x = x,
            y = y + idx * 9.5.sp.toPx(),
            sizePx = if (idx == 0) 8.4.sp.toPx() else 7.4.sp.toPx(),
            bold = idx == 0,
            leftAlign = true,
            textColor = if (highlighted) 0xFF0284C7.toInt() else 0xFF0F172A.toInt()
        )
    }
}

private fun DrawScope.drawMapHaloText(
    text: String,
    x: Float,
    y: Float,
    sizePx: Float,
    bold: Boolean,
    leftAlign: Boolean,
    textColor: Int = 0xFF0F172A.toInt(),
    italic: Boolean = false
) {
    val tfStyle = when {
        bold && italic -> Typeface.BOLD_ITALIC
        bold -> Typeface.BOLD
        italic -> Typeface.ITALIC
        else -> Typeface.NORMAL
    }
    val pFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = textColor
        textSize = sizePx
        typeface = Typeface.create(Typeface.SANS_SERIF, tfStyle)
        textAlign = if (leftAlign) Paint.Align.LEFT else Paint.Align.CENTER
    }
    val pHalo = Paint(pFill).apply {
        color = 0xE8FFFFFF.toInt()
        this.style = Paint.Style.STROKE
        strokeWidth = 2.6.dp.toPx()
    }
    drawContext.canvas.nativeCanvas.drawText(text, x, y, pHalo)
    drawContext.canvas.nativeCanvas.drawText(text, x, y, pFill)
}
