package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BoundaryCoord
import com.example.data.PlannedPlot
import com.example.domain.ForestryMath
import com.example.ui.ForestryUiState
import com.example.ui.theme.*
import java.util.Locale
import kotlin.math.*

/**
 * Full-screen detailed compass overlay shown over the blurred app interface.
 * Uses pure offline hardware sensors (Magnetometer / Rotation Vector + GPS_PROVIDER GNSS)
 * so zero mobile/Wi-Fi network coverage is required inside forest plantations.
 */
@Composable
fun FullScreenCompassOverlay(
    state: ForestryUiState,
    targetPlot: PlannedPlot,
    revealProgress: Float,
    onClose: () -> Unit,
    onConfirmArrived: (Int) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onAdjustManualAzimuth: (Float) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val currentPlot = state.plots.getOrNull(state.currentPlotIdx)
    val navPlan = remember(state.blockInfo, state.plots, state.currentPlotIdx) {
        ForestryMath.computeNearestNavigationPlan(state.blockInfo, state.plots, state.currentPlotIdx)
    }

    val origin: BoundaryCoord? = state.blockInfo.userStartLocation ?: navPlan.origin
    val distM: Double? = remember(origin, targetPlot) {
        origin?.let { ForestryMath.haversineM(it.lat, it.lng, targetPlot.lat, targetPlot.lng) }
    }
    val targetBearingDeg: Double = remember(origin, targetPlot) {
        origin?.let { ForestryMath.calcBearingDeg(it.lat, it.lng, targetPlot.lat, targetPlot.lng) } ?: 0.0
    }
    val targetCompassDir = remember(targetBearingDeg) { ForestryMath.bearingToDir(targetBearingDeg) }

    // Shortest-angle continuous rotation state so 359° -> 1° never spins backwards
    var continuousHeading by remember { mutableFloatStateOf(state.compassAzimuthDeg) }
    LaunchedEffect(state.compassAzimuthDeg) {
        val currentMod = ((continuousHeading % 360f) + 360f) % 360f
        var diff = state.compassAzimuthDeg - currentMod
        if (diff > 180f) diff -= 360f
        if (diff < -180f) diff += 360f
        continuousHeading += diff
    }
    val animatedHeading by animateFloatAsState(
        targetValue = continuousHeading,
        animationSpec = tween(durationMillis = 120),
        label = "compass_azimuth"
    )
    val displayHeadingMod = ((animatedHeading % 360f) + 360f) % 360f

    // Signed angular error: positive = target is clockwise (turn right), negative = turn left
    val rawTurnDelta = ((targetBearingDeg - displayHeadingMod + 540.0) % 360.0) - 180.0
    val absDelta = abs(rawTurnDelta)
    val isAligned = absDelta <= 12.0

    // Plot radius arrival threshold (slope-adjusted plot radius if set, default 12.62 m for 0.05 ha)
    val plotRadiusM = (currentPlot?.plotRadiusM ?: 12.62).let { if (it > 0.0) it else 12.62 }
    val arrivalThresholdM = max(10.0, plotRadiusM)
    val hasArrivedAuto = state.blockInfo.userStartLocation != null && distM != null && distM <= arrivalThresholdM
    var manualArrivalRequested by remember(targetPlot.plotNo) { mutableStateOf(false) }
    val isArrivedState = hasArrivedAuto || manualArrivalRequested

    LaunchedEffect(hasArrivedAuto) {
        if (hasArrivedAuto) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "compass_pulse")
    val pulseFraction by pulseTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse_scale"
    )

    // 2-second entrance scale + mechanical dial settle spin (-140° -> 0°) + details fade-in
    val dialScale = 0.24f + 0.76f * revealProgress
    val entranceSpinOffset = -140f * (1f - revealProgress)
    val detailsAlpha = ((revealProgress - 0.35f) / 0.65f).coerceIn(0f, 1f)

    val distText = when {
        distM == null -> "—"
        distM < 100.0 -> "${String.format(Locale.US, "%.1f", distM)} m"
        distM < 1000.0 -> "${distM.roundToInt()} m"
        else -> "${String.format(Locale.US, "%.2f", distM / 1000.0)} km"
    }
    val walkMin = distM?.let { max(1, (it / 66.67).roundToInt()) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF040B14).copy(alpha = 0.72f * revealProgress),
                        Color(0xFF061613).copy(alpha = 0.78f * revealProgress),
                        Color(0xFF050B14).copy(alpha = 0.84f * revealProgress)
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("full_screen_compass_overlay")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. Top Offline GNSS & Plot Header Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(detailsAlpha),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = if (state.gnssAccuracyM != null) DesignCardInner.copy(alpha = 0.92f) else MidnightHeaderBg.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(
                        1.dp,
                        if (state.gnssAccuracyM != null) ForestMintBorder else Color(0xFF38BDF8)
                    ),
                    onClick = { if (!state.hasLocationPermission) onRequestLocationPermission() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SatelliteAlt,
                            contentDescription = "Offline GNSS Status",
                            tint = if (state.gnssAccuracyM != null) ForestMintBorder else AmberGoldBright,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = when {
                                !state.hasLocationPermission -> "TAP TO ENABLE OFFLINE GPS"
                                state.gnssAccuracyM != null -> "OFFLINE GNSS • ±${state.gnssAccuracyM.roundToInt()}m"
                                else -> "OFFLINE SATELLITE GNSS"
                            },
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = EmeraldButton,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "TARGET: PLOT ${targetPlot.plotNo}",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }

                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(MidnightHeaderBg.copy(alpha = 0.85f))
                            .border(1.dp, CardDarkBorder, CircleShape)
                            .testTag("full_compass_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Full Compass",
                            tint = Color.White
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // 2. Arrival Notification Card (shown immediately on arrival)
            AnimatedVisibility(
                visible = isArrivedState,
                enter = fadeIn(tween(250)) + scaleIn(tween(250), initialScale = 0.9f)
            ) {
                Surface(
                    color = DesignCardInner.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(2.dp, ForestMintBorder),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(ForestMintBorder)
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = "Arrived",
                                tint = MidnightNavyBg,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ARRIVED AT PLOT ${targetPlot.plotNo}!",
                                color = ForestMintBorder,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = if (hasArrivedAuto && distM != null) {
                                    "You reached the target location (${distM.roundToInt()} m). Tap Ok to enter field data."
                                } else {
                                    "Location confirmed for Plot ${targetPlot.plotNo}. Tap Ok to record tree data."
                                },
                                color = Color.White,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            // 3. Full Detailed Live Compass Rose Centerpiece (2s scale/reveal animation)
            BoxWithConstraints(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = dialScale
                        scaleY = dialScale
                        alpha = revealProgress.coerceIn(0f, 1f)
                    }
                    .pointerInput(state.hasCompassSensor) {
                        detectHorizontalDragGestures { _, dragAmount ->
                            if (!state.hasCompassSensor) {
                                onAdjustManualAzimuth(dragAmount * 0.45f)
                            }
                        }
                    }
            ) {
                val compassSize = minOf(maxWidth, 340.dp).coerceAtLeast(240.dp)

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(compassSize)
                ) {
                    // Fixed top lubber triangle (shows phone's forward direction)
                    Icon(
                        imageVector = Icons.Default.Navigation,
                        contentDescription = "Forward Direction Indicator",
                        tint = if (isArrivedState || isAligned) ForestMintBorder else Color(0xFF38BDF8),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = (-4).dp)
                            .size(20.dp)
                    )

                    Canvas(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val radius = size.minDimension / 2f
                        val effectiveHeading = animatedHeading + entranceSpinOffset

                        // Subtle glow halo behind compass when aligned or arrived
                        if (isArrivedState || isAligned) {
                            drawCircle(
                                color = ForestMintBorder.copy(alpha = 0.20f * pulseFraction.coerceIn(0.8f, 1f)),
                                radius = radius * (if (isArrivedState) 1.04f else 0.99f),
                                center = center
                            )
                        }

                        // Outer instrument casing ring
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xFF0E1B2A), Color(0xFF08101A)),
                                center = center,
                                radius = radius
                            ),
                            radius = radius,
                            center = center
                        )
                        drawCircle(
                            color = if (isArrivedState) ForestMintBorder else Color(0xFF38BDF8),
                            radius = radius,
                            center = center,
                            style = Stroke(width = 3.dp.toPx())
                        )

                        // Inner dashed range rings
                        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                        drawCircle(
                            color = Color(0xFF28415A),
                            radius = radius * 0.72f,
                            center = center,
                            style = Stroke(width = 1.dp.toPx())
                        )
                        drawCircle(
                            color = Color(0xFF22364C),
                            radius = radius * 0.48f,
                            center = center,
                            style = Stroke(width = 1.dp.toPx(), pathEffect = dash)
                        )

                        // Crosshairs
                        drawLine(
                            color = Color(0xFF1F3347),
                            start = Offset(center.x - radius * 0.45f, center.y),
                            end = Offset(center.x + radius * 0.45f, center.y),
                            strokeWidth = 1.dp.toPx()
                        )
                        drawLine(
                            color = Color(0xFF1F3347),
                            start = Offset(center.x, center.y - radius * 0.45f),
                            end = Offset(center.x, center.y + radius * 0.45f),
                            strokeWidth = 1.dp.toPx()
                        )

                        // Rotating world-aligned Compass Card (-effectiveHeading so N stays True North)
                        rotate(degrees = -effectiveHeading, pivot = center) {
                            val cardinalPaint = Paint().apply {
                                isAntiAlias = true
                                textAlign = Paint.Align.CENTER
                                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                                textSize = 15.sp.toPx()
                            }
                            val degPaint = Paint().apply {
                                isAntiAlias = true
                                textAlign = Paint.Align.CENTER
                                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                                textSize = 10.sp.toPx()
                                color = android.graphics.Color.parseColor("#94A3B8")
                            }
                            val interPaint = Paint().apply {
                                isAntiAlias = true
                                textAlign = Paint.Align.CENTER
                                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                                textSize = 10.sp.toPx()
                                color = android.graphics.Color.parseColor("#7DD3FC")
                            }

                            // 2-degree, 10-degree, 30-degree precision tick marks
                            for (deg in 0 until 360 step 2) {
                                val rad = Math.toRadians(deg.toDouble() - 90.0)
                                val isMajor = deg % 30 == 0
                                val isMed = deg % 10 == 0
                                val innerFactor = when {
                                    isMajor -> 0.84f
                                    isMed -> 0.89f
                                    else -> 0.935f
                                }
                                val p1 = Offset(
                                    x = center.x + (radius * innerFactor * cos(rad)).toFloat(),
                                    y = center.y + (radius * innerFactor * sin(rad)).toFloat()
                                )
                                val p2 = Offset(
                                    x = center.x + (radius * 0.97f * cos(rad)).toFloat(),
                                    y = center.y + (radius * 0.97f * sin(rad)).toFloat()
                                )
                                drawLine(
                                    color = when {
                                        deg == 0 -> Color(0xFFEF4444)
                                        isMajor -> Color(0xFFE2E8F0)
                                        isMed -> Color(0xFF64748B)
                                        else -> Color(0xFF334155)
                                    },
                                    start = p1,
                                    end = p2,
                                    strokeWidth = if (isMajor) 2.2.dp.toPx() else if (isMed) 1.3.dp.toPx() else 0.8.dp.toPx()
                                )

                                if (isMajor) {
                                    val labelRadius = radius * 0.75f
                                    val lx = center.x + (labelRadius * cos(rad)).toFloat()
                                    val ly = center.y + (labelRadius * sin(rad)).toFloat()
                                    val cardinalText = when (deg) {
                                        0 -> "N"
                                        90 -> "E"
                                        180 -> "S"
                                        270 -> "W"
                                        else -> null
                                    }
                                    if (cardinalText != null) {
                                        cardinalPaint.color = if (deg == 0) {
                                            android.graphics.Color.parseColor("#EF4444")
                                        } else {
                                            android.graphics.Color.parseColor("#FFFFFF")
                                        }
                                        drawContext.canvas.nativeCanvas.drawText(
                                            cardinalText,
                                            lx,
                                            ly + 5.sp.toPx(),
                                            cardinalPaint
                                        )
                                    } else {
                                        drawContext.canvas.nativeCanvas.drawText(
                                            deg.toString().padStart(3, '0'),
                                            lx,
                                            ly + 3.5.sp.toPx(),
                                            degPaint
                                        )
                                    }
                                } else if (deg == 45 || deg == 135 || deg == 225 || deg == 315) {
                                    // Impossible directly in step 2; handled below!
                                }
                            }

                            // Intercardinal NE, SE, SW, NW markers
                            listOf(45 to "NE", 135 to "SE", 225 to "SW", 315 to "NW").forEach { (deg, txt) ->
                                val rad = Math.toRadians(deg.toDouble() - 90.0)
                                val lr = radius * 0.62f
                                val lx = center.x + (lr * cos(rad)).toFloat()
                                val ly = center.y + (lr * sin(rad)).toFloat()
                                drawContext.canvas.nativeCanvas.drawText(
                                    txt,
                                    lx,
                                    ly + 3.5.sp.toPx(),
                                    interPaint
                                )
                            }

                            // DEST-LOCKED ARROW: drawn inside world-rotated frame at exact targetBearingDeg,
                            // so it ALWAYS stays locked onto the next sample plot direction regardless of phone turn!
                            rotate(degrees = targetBearingDeg.toFloat(), pivot = center) {
                                // Locked sightline beam to target bearing rim
                                drawLine(
                                    color = if (isArrivedState || isAligned) ForestMintBorder else AmberGoldBright,
                                    start = Offset(center.x, center.y - radius * 0.44f),
                                    end = Offset(center.x, center.y - radius * 0.97f),
                                    strokeWidth = 3.dp.toPx(),
                                    cap = StrokeCap.Round
                                )

                                // Sculpted Destination Pointer Arrowhead near outer rim
                                val tipY = center.y - radius * 0.94f
                                val baseY = center.y - radius * 0.56f
                                val arrowColor = if (isArrivedState || isAligned) Color(0xFF10B981) else Color(0xFFFCD34D)
                                val arrowPath = Path().apply {
                                    moveTo(center.x, tipY)
                                    lineTo(center.x + radius * 0.095f, baseY + radius * 0.05f)
                                    lineTo(center.x, baseY - radius * 0.02f)
                                    lineTo(center.x - radius * 0.095f, baseY + radius * 0.05f)
                                    close()
                                }
                                drawPath(arrowPath, arrowColor)

                                // Tail counterweight indicator on opposite side (keeps arrow orientation unmistakable)
                                drawCircle(
                                    color = Color(0xFF38BDF8),
                                    radius = 5.dp.toPx(),
                                    center = Offset(center.x, center.y + radius * 0.58f)
                                )
                            }
                        }

                        // Central Digital Telemetry Core Ring
                        drawCircle(
                            color = Color(0xFF0A1420),
                            radius = radius * 0.43f,
                            center = center
                        )
                        drawCircle(
                            color = if (isArrivedState || isAligned) ForestMintBorder else Color(0xFF38BDF8),
                            radius = radius * 0.43f,
                            center = center,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }

                    // Digital Live Telemetry inside the Compass Hub
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 36.dp)
                    ) {
                        Text(
                            text = if (isArrivedState) "ARRIVED" else "LOCKED TARGET",
                            color = if (isArrivedState || isAligned) ForestMintBorder else Color(0xFF7DD3FC),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp
                        )
                        Text(
                            text = distText,
                            color = if (isArrivedState) ForestMintBorder else AmberGoldBright,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                        Text(
                            text = when {
                                isArrivedState -> "Plot ${targetPlot.plotNo} Reached"
                                isAligned -> "ON TRACK • STRAIGHT"
                                rawTurnDelta > 0 -> "TURN RIGHT ${absDelta.roundToInt()}°"
                                else -> "TURN LEFT ${absDelta.roundToInt()}°"
                            },
                            color = if (isArrivedState || isAligned) Color(0xFF6EE7B7) else Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )
                    }
                }
            }

            if (!state.hasCompassSensor) {
                Text(
                    text = "Tip: Drag compass dial if magnetometer is absent (${displayHeadingMod.roundToInt()}°)",
                    color = TextOnDarkSecondary,
                    fontSize = 10.sp,
                    modifier = Modifier.alpha(detailsAlpha)
                )
            }

            // 4. Compact Telemetry Strip Adjacent to Compass
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(detailsAlpha),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompassInfoTile(
                        label = "TARGET BEARING",
                        value = "${targetBearingDeg.roundToInt()}° $targetCompassDir",
                        sub = if (walkMin != null) "Walk ~$walkMin min" else "Plot ${targetPlot.plotNo}",
                        accent = AmberGoldBright,
                        modifier = Modifier.weight(1f)
                    )
                    CompassInfoTile(
                        label = "YOUR HEADING",
                        value = "${displayHeadingMod.roundToInt()}° ${ForestryMath.bearingToDir(displayHeadingMod.toDouble())}",
                        sub = if (isAligned) "Locked On Target" else "Δ ${absDelta.roundToInt()}°",
                        accent = if (isAligned) ForestMintBorder else Color(0xFF7DD3FC),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompassInfoTile(
                        label = "PLOT ${targetPlot.plotNo} (EPSG:5234)",
                        value = if (targetPlot.easting.isNotBlank()) "E ${targetPlot.easting} / N ${targetPlot.northing}" else "${String.format(Locale.US, "%.5f", targetPlot.lat)}, ${String.format(Locale.US, "%.5f", targetPlot.lng)}",
                        sub = "Radius ${String.format(Locale.US, "%.1f", plotRadiusM)} m",
                        accent = ForestMintBorder,
                        modifier = Modifier.weight(1f)
                    )
                    CompassInfoTile(
                        label = "YOUR POSITION",
                        value = origin?.let {
                            if (!it.easting.isNullOrBlank()) "E ${it.easting} / N ${it.northing}"
                            else "${String.format(Locale.US, "%.5f", it.lat)}, ${String.format(Locale.US, "%.5f", it.lng)}"
                        } ?: "Acquiring...",
                        sub = if (state.gnssSpeedMps > 0.2f) "${String.format(Locale.US, "%.1f", state.gnssSpeedMps)} m/s • Offline" else "Offline Ready",
                        accent = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                }

                // 5. Primary Action Bar: "Ok" confirmation upon arrival (+ canopy arrival fallback if stationary)
                if (isArrivedState) {
                    Button(
                        onClick = { onConfirmArrived(targetPlot.plotNo) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldButton,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("full_compass_ok_btn")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Ok",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onClose,
                            border = BorderStroke(1.dp, CardDarkBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text("Map & Route", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Button(
                            onClick = { manualArrivalRequested = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = DesignCardInner,
                                contentColor = ForestMintBorder
                            ),
                            border = BorderStroke(1.dp, ForestMintBorder.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .weight(1.25f)
                                .height(48.dp)
                                .testTag("full_compass_mark_arrived_btn")
                        ) {
                            Icon(Icons.Default.GpsFixed, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "At Plot Peg",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompassInfoTile(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MidnightHeaderBg.copy(alpha = 0.88f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, CardDarkBorder),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                color = TextOnDarkSecondary,
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                color = accent,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sub,
                color = Color(0xFFCBD5E1),
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
