package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.DesignAndDevelopmentCard
import com.example.ui.theme.*

private enum class HubTileIcon {
    BOUNDARY_MAP,
    PLOT_ENTRY,
    MAPPING,
    A4_REPORT,
    ROLE_SECURITY
}

/**
 * Post-Topics Tile Navigation Screen styled in the app's Midnight Navy & Emerald theme.
 */
@Composable
fun TileMenuScreen(
    onOpenBoundaryMap: () -> Unit,
    onOpenPlotEntry: () -> Unit,
    onOpenMapping: () -> Unit,
    onOpenA4Report: () -> Unit,
    onOpenRoleSecurity: () -> Unit,
    onBackToTopics: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MidnightNavyBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(
            modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                MenuTileButton(
                    title = "GPS Boundary\nMapping",
                    icon = HubTileIcon.BOUNDARY_MAP,
                    onClick = onOpenBoundaryMap,
                    modifier = Modifier.weight(1f).testTag("tile_boundary_mapping")
                )
                MenuTileButton(
                    title = "Plot Data\nEntry",
                    icon = HubTileIcon.PLOT_ENTRY,
                    onClick = onOpenPlotEntry,
                    modifier = Modifier.weight(1f).testTag("tile_plot_entry")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                MenuTileButton(
                    title = "Mapping",
                    icon = HubTileIcon.MAPPING,
                    onClick = onOpenMapping,
                    modifier = Modifier.weight(1f).testTag("tile_mapping")
                )
                MenuTileButton(
                    title = "A4 Report\nGeneration",
                    icon = HubTileIcon.A4_REPORT,
                    onClick = onOpenA4Report,
                    modifier = Modifier.weight(1f).testTag("tile_a4_report")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                MenuTileButton(
                    title = "Role Security",
                    icon = HubTileIcon.ROLE_SECURITY,
                    onClick = onOpenRoleSecurity,
                    isWideTile = true,
                    modifier = Modifier.fillMaxWidth().testTag("tile_role_security")
                )
            }

            OutlinedButton(
                onClick = onBackToTopics,
                border = BorderStroke(1.dp, CardDarkBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = CardDarkSurface,
                    contentColor = TextOnDarkPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("tile_back_to_topics")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Back to General Topics", fontWeight = FontWeight.Bold)
            }
        }

        Box(modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth()) {
            DesignAndDevelopmentCard()
        }
    }
}

@Composable
private fun MenuTileButton(
    title: String,
    icon: HubTileIcon,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isWideTile: Boolean = false
) {
    Surface(
        onClick = onClick,
        color = DesignCardInner,
        contentColor = TextOnDarkPrimary,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.5.dp, EmeraldButton),
        shadowElevation = 4.dp,
        modifier = if (isWideTile) {
            modifier
                .height(114.dp)
                .minimumInteractiveComponentSize()
        } else {
            modifier
                .aspectRatio(0.84f)
                .minimumInteractiveComponentSize()
        }
    ) {
        if (isWideTile) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Canvas(modifier = Modifier.size(56.dp)) {
                    drawHubTileIcon(icon = icon, tint = Color.White, accent = ForestMintBorder)
                }
                Spacer(Modifier.width(16.dp))
                Text(
                    text = title,
                    color = TextOnDarkPrimary,
                    fontSize = 18.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Start
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Canvas(modifier = Modifier.size(64.dp)) {
                    drawHubTileIcon(icon = icon, tint = Color.White, accent = ForestMintBorder)
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = title,
                    color = TextOnDarkPrimary,
                    fontSize = 16.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

private fun DrawScope.drawHubTileIcon(icon: HubTileIcon, tint: Color, accent: Color) {
    val w = size.width
    val h = size.height
    val stroke = Stroke(width = w * 0.055f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val thin = Stroke(width = w * 0.042f, cap = StrokeCap.Round, join = StrokeJoin.Round)

    when (icon) {
        HubTileIcon.BOUNDARY_MAP -> {
            // 3-panel folded map outline
            val mapPath = Path().apply {
                moveTo(w * 0.12f, h * 0.28f)
                lineTo(w * 0.37f, h * 0.20f)
                lineTo(w * 0.63f, h * 0.28f)
                lineTo(w * 0.88f, h * 0.20f)
                lineTo(w * 0.88f, h * 0.72f)
                lineTo(w * 0.63f, h * 0.80f)
                lineTo(w * 0.37f, h * 0.72f)
                lineTo(w * 0.12f, h * 0.80f)
                close()
            }
            drawPath(mapPath, color = tint, style = stroke)
            drawLine(tint, Offset(w * 0.37f, h * 0.20f), Offset(w * 0.37f, h * 0.72f), strokeWidth = w * 0.042f)
            drawLine(tint, Offset(w * 0.63f, h * 0.28f), Offset(w * 0.63f, h * 0.80f), strokeWidth = w * 0.042f)

            // Dashed route inside map
            val routePath = Path().apply {
                moveTo(w * 0.24f, h * 0.60f)
                cubicTo(w * 0.36f, h * 0.42f, w * 0.52f, h * 0.66f, w * 0.74f, h * 0.52f)
            }
            drawPath(
                routePath,
                color = accent,
                style = Stroke(
                    width = w * 0.045f,
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(w * 0.08f, w * 0.06f))
                )
            )

            // Map pin on top-right
            val pinCx = w * 0.74f
            val pinCy = h * 0.32f
            val pinPath = Path().apply {
                moveTo(pinCx, h * 0.49f)
                cubicTo(pinCx - w * 0.11f, h * 0.38f, pinCx - w * 0.10f, h * 0.24f, pinCx, h * 0.24f)
                cubicTo(pinCx + w * 0.10f, h * 0.24f, pinCx + w * 0.11f, h * 0.38f, pinCx, h * 0.49f)
                close()
            }
            drawPath(pinPath, color = DesignCardInner)
            drawPath(pinPath, color = tint, style = thin)
            drawCircle(tint, radius = w * 0.032f, center = Offset(pinCx, pinCy))
        }

        HubTileIcon.PLOT_ENTRY -> {
            // Tablet / notepad outline
            drawRoundRect(
                color = tint,
                topLeft = Offset(w * 0.14f, h * 0.14f),
                size = Size(w * 0.56f, h * 0.72f),
                cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
                style = stroke
            )
            drawRoundRect(
                color = tint,
                topLeft = Offset(w * 0.22f, h * 0.22f),
                size = Size(w * 0.40f, h * 0.52f),
                cornerRadius = CornerRadius(w * 0.03f, w * 0.03f),
                style = thin
            )
            drawCircle(tint, radius = w * 0.028f, center = Offset(w * 0.42f, h * 0.80f))

            // Diagonal pencil on right
            val pencil = Path().apply {
                moveTo(w * 0.80f, h * 0.22f)
                lineTo(w * 0.89f, h * 0.31f)
                lineTo(w * 0.54f, h * 0.66f)
                lineTo(w * 0.42f, h * 0.69f)
                lineTo(w * 0.45f, h * 0.57f)
                close()
            }
            drawPath(pencil, color = DesignCardInner)
            drawPath(pencil, color = tint, style = stroke)
        }

        HubTileIcon.MAPPING -> {
            // Divided coupe polygon with access road & depot circle
            val poly = Path().apply {
                moveTo(w * 0.16f, h * 0.24f)
                lineTo(w * 0.54f, h * 0.14f)
                lineTo(w * 0.84f, h * 0.32f)
                lineTo(w * 0.78f, h * 0.76f)
                lineTo(w * 0.42f, h * 0.84f)
                lineTo(w * 0.14f, h * 0.64f)
                close()
            }
            drawPath(poly, color = accent.copy(alpha = 0.22f))
            drawPath(poly, color = tint, style = stroke)
            // Internal Coupe division lines (A / B / C)
            drawLine(tint, Offset(w * 0.44f, h * 0.18f), Offset(w * 0.40f, h * 0.82f), strokeWidth = w * 0.042f)
            drawLine(tint, Offset(w * 0.42f, h * 0.48f), Offset(w * 0.81f, h * 0.54f), strokeWidth = w * 0.042f)
            // Access road curve
            val road = Path().apply {
                moveTo(w * 0.42f, h * 0.48f)
                quadraticTo(w * 0.64f, h * 0.40f, w * 0.90f, h * 0.36f)
            }
            drawPath(road, color = accent, style = stroke)
            // Wayside depot dot
            drawCircle(Color(0xFFFACC15), radius = w * 0.06f, center = Offset(w * 0.42f, h * 0.48f))
            drawCircle(tint, radius = w * 0.06f, center = Offset(w * 0.42f, h * 0.48f), style = thin)
        }

        HubTileIcon.A4_REPORT -> {
            // Document with folded top-right corner
            val doc = Path().apply {
                moveTo(w * 0.18f, h * 0.14f)
                lineTo(w * 0.58f, h * 0.14f)
                lineTo(w * 0.74f, h * 0.30f)
                lineTo(w * 0.74f, h * 0.84f)
                lineTo(w * 0.18f, h * 0.84f)
                close()
            }
            drawPath(doc, color = tint, style = stroke)
            val fold = Path().apply {
                moveTo(w * 0.58f, h * 0.14f)
                lineTo(w * 0.58f, h * 0.30f)
                lineTo(w * 0.74f, h * 0.30f)
            }
            drawPath(fold, color = tint, style = thin)

            // Report text lines
            drawLine(tint, Offset(w * 0.30f, h * 0.42f), Offset(w * 0.56f, h * 0.42f), strokeWidth = w * 0.045f, cap = StrokeCap.Round)
            drawLine(tint, Offset(w * 0.30f, h * 0.53f), Offset(w * 0.50f, h * 0.53f), strokeWidth = w * 0.045f, cap = StrokeCap.Round)
            drawLine(tint, Offset(w * 0.30f, h * 0.64f), Offset(w * 0.46f, h * 0.64f), strokeWidth = w * 0.045f, cap = StrokeCap.Round)

            // Export / generate arrow curving right
            val arrow = Path().apply {
                moveTo(w * 0.50f, h * 0.73f)
                quadraticTo(w * 0.62f, h * 0.56f, w * 0.84f, h * 0.58f)
            }
            drawPath(arrow, color = accent, style = stroke)
            val head = Path().apply {
                moveTo(w * 0.75f, h * 0.49f)
                lineTo(w * 0.86f, h * 0.58f)
                lineTo(w * 0.75f, h * 0.68f)
            }
            drawPath(head, color = accent, style = stroke)
        }

        HubTileIcon.ROLE_SECURITY -> {
            // Shield outline
            val shield = Path().apply {
                moveTo(w * 0.50f, h * 0.13f)
                lineTo(w * 0.80f, h * 0.25f)
                lineTo(w * 0.80f, h * 0.48f)
                cubicTo(w * 0.80f, h * 0.68f, w * 0.65f, h * 0.81f, w * 0.50f, h * 0.87f)
                cubicTo(w * 0.35f, h * 0.81f, w * 0.20f, h * 0.68f, w * 0.20f, h * 0.48f)
                lineTo(w * 0.20f, h * 0.25f)
                close()
            }
            drawPath(shield, color = tint, style = stroke)

            // Inner padlock shackle & body
            drawArc(
                color = tint,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(w * 0.40f, h * 0.31f),
                size = Size(w * 0.20f, h * 0.22f),
                style = thin
            )
            drawRoundRect(
                color = tint,
                topLeft = Offset(w * 0.36f, h * 0.43f),
                size = Size(w * 0.28f, h * 0.22f),
                cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
            )
            drawCircle(DesignCardInner, radius = w * 0.030f, center = Offset(w * 0.50f, h * 0.52f))
            drawLine(DesignCardInner, Offset(w * 0.50f, h * 0.53f), Offset(w * 0.50f, h * 0.60f), strokeWidth = w * 0.032f, cap = StrokeCap.Round)
        }
    }
}
