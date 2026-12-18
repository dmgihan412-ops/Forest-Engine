package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.domain.ForestryMath
import com.example.ui.ForestryUiState
import com.example.ui.components.GoogleMapsSatelliteView
import com.example.ui.components.bringVisibleOnFocus
import com.example.ui.components.onEnterAdvance
import com.example.ui.theme.*
import java.util.Locale
import kotlin.math.*

/**
 * Step 2: Boundary Polygon Coordinates (EPSG:5234 & WGS84), Live Area Calculation,
 * Optimal Interior Plot Placement, Shortest TSP Route, and Live Field Navigation HUD.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BoundaryMapScreen(
    state: ForestryUiState,
    onSwitchMode: (BoundaryCoordMode) -> Unit,
    onBoundaryTextChange: (String) -> Unit,
    onApplyAndFit: () -> Unit,
    onLoadDemo: () -> Unit,
    onImportBoundaryFile: (Uri) -> Unit,
    onClearBoundary: () -> Unit,
    onAddManualPoint: (String, String) -> Boolean,
    onRemoveVertex: (Int) -> Unit,
    onCaptureGpsVertex: () -> Unit,
    onSyncAreaToExtent: () -> Unit,
    onFinishBoundaryPrompt: () -> Unit,
    onSetUserStartGps: () -> Unit,
    onSetUserStartManual: (String, String) -> Unit,
    onToggleLiveTrack: () -> Unit,
    onUpdatePlotCount: (Int) -> Unit,
    onUpdateStartPlotNo: (Int) -> Unit,
    onGenerateRoute: () -> Unit,
    onSelectMapPlot: (Int, Int?) -> Unit,
    onStepNav: (Int, List<PlannedPlot>) -> Unit,
    onSetMapLayer: (MapLayerMode) -> Unit,
    onAdjustZoom: (Float, Boolean) -> Unit,
    onZoomAt: (Float, Float, Float, Float, Float) -> Unit,
    onPanMap: (Float, Float) -> Unit,
    onUsePlotInSurvey: (Int) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onBackToMenu: () -> Unit,
    onNextToPlots: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val kmlImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportBoundaryFile(uri)
    }
    val b = state.blockInfo
    val boundary = b.boundaryCoords
    val polyMetrics = remember(boundary) { ForestryMath.calculatePolygonMetrics(boundary) }
    val userLoc = b.userStartLocation
    val routeResult = remember(b.plannedPlots, state.routeStartPlotNo, userLoc) {
        ForestryMath.computeShortestRoute(b.plannedPlots, state.routeStartPlotNo, userLoc)
    }
    val orderedPlots = routeResult.orderedPlots
    val activePlot = orderedPlots.getOrNull(state.navStepIdx.coerceIn(0, (orderedPlots.size - 1).coerceAtLeast(0)))
    val navOrigin = if (state.navStepIdx == 0) userLoc else (userLoc ?: orderedPlots.getOrNull(state.navStepIdx - 1)?.let { BoundaryCoord(it.lat, it.lng, it.easting, it.northing) })
    val navDist = if (activePlot != null && navOrigin != null) {
        ForestryMath.haversineM(navOrigin.lat, navOrigin.lng, activePlot.lat, activePlot.lng)
    } else null
    val navBrg = if (activePlot != null && navOrigin != null) {
        ForestryMath.calcBearingDeg(navOrigin.lat, navOrigin.lng, activePlot.lat, activePlot.lng)
    } else null
    val totalRouteDist = if (userLoc != null) routeResult.totalWithUserM else routeResult.totalDistanceM

    var manualV1 by remember { mutableStateOf("") }
    var manualV2 by remember { mutableStateOf("") }
    var convLat by remember { mutableStateOf("") }
    var convLng by remember { mutableStateOf("") }
    var userE by remember(userLoc) { mutableStateOf(userLoc?.easting ?: "") }
    var userN by remember(userLoc) { mutableStateOf(userLoc?.northing ?: "") }
    var plotCountText by remember(state.desiredPlotCount) { mutableStateOf(state.desiredPlotCount.toString()) }

    // Focus requesters for fast sequential coordinate entry (Coord 1 -> Enter -> Coord 2 -> Enter -> Add to Map)
    val manualV1Focus = remember { FocusRequester() }
    val manualV2Focus = remember { FocusRequester() }
    val convLatFocus = remember { FocusRequester() }
    val convLngFocus = remember { FocusRequester() }
    val userEFocus = remember { FocusRequester() }
    val userNFocus = remember { FocusRequester() }

    val v1Bring = remember { BringIntoViewRequester() }
    val v2Bring = remember { BringIntoViewRequester() }
    val bulkBring = remember { BringIntoViewRequester() }
    val convLatBring = remember { BringIntoViewRequester() }
    val convLngBring = remember { BringIntoViewRequester() }
    val userEBring = remember { BringIntoViewRequester() }
    val userNBring = remember { BringIntoViewRequester() }
    val plotCountBring = remember { BringIntoViewRequester() }

    fun submitManualPoint() {
        val added = onAddManualPoint(manualV1, manualV2)
        if (added) {
            manualV1 = ""
            manualV2 = ""
            manualV1Focus.requestFocus()
        }
    }

    fun convertWgsToManualFields() {
        val la = convLat.trim().toDoubleOrNull()
        val lo = convLng.trim().toDoubleOrNull()
        if (la != null && lo != null) {
            val (e, n) = ForestryMath.convertWgs84ToEpsg5234(la, lo)
            manualV1 = e
            manualV2 = n
            manualV1Focus.requestFocus()
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MidnightNavyBg)
            .imePadding(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Map Viewport Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDarkSurface),
                border = BorderStroke(1.dp, CardDarkBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("PLANTATION BOUNDARY & ROUTE MAP", style = MaterialTheme.typography.titleMedium, color = TextOnDarkPrimary)
                            Text("EPSG:5234 Kandawala Grid & WGS84 live plotting", style = MaterialTheme.typography.bodySmall, color = TextOnDarkSecondary)
                        }
                        FilledTonalButton(
                            onClick = onLoadDemo,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = FieldDarkSurface,
                                contentColor = ForestMintBorder
                            ),
                            modifier = Modifier.testTag("load_demo_boundary_btn")
                        ) {
                            Text("Sample", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MapLayerMode.entries.forEach { layer ->
                            val selected = state.mapLayer == layer
                            FilterChip(
                                selected = selected,
                                onClick = { onSetMapLayer(layer) },
                                colors = stcFilterChipColors(),
                                border = stcFilterChipBorder(selected),
                                label = {
                                    Text(
                                        text = when (layer) {
                                            MapLayerMode.SATELLITE -> "Satellite"
                                            MapLayerMode.HYBRID -> "Hybrid"
                                        },
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            )
                        }
                    }

                    if (state.boundaryNotice.isNotBlank()) {
                        Surface(
                            color = DesignCardInner.copy(alpha = 0.75f),
                            border = BorderStroke(1.dp, DesignCardBorder),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = state.boundaryNotice,
                                color = Color(0xFFD1FAE5),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    // Interactive Google Maps Satellite Map Viewport
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(2.dp, CardDarkBorder, RoundedCornerShape(12.dp))
                            .background(MidnightNavyBg)
                    ) {
                        val boundaryTitle = remember(b.plantation, b.block) {
                            com.example.domain.PlantationMappingEngine.formatTitleBlockPart(b.plantation, b.block)
                        }
                        GoogleMapsSatelliteView(
                            boundary = boundary,
                            kmlPointMarkers = b.kmlPointMarkers,
                            coupes = b.coupes,
                            orderedPlots = orderedPlots,
                            selectedPlotNo = state.selectedMapPlotNo,
                            userLoc = userLoc,
                            boundaryLabel = boundaryTitle,
                            boundaryAreaHa = polyMetrics.areaHa.takeIf { boundary.size >= 3 },
                            mapLayer = state.mapLayer,
                            allowPartialBoundary = true,
                            onSetMapLayer = onSetMapLayer,
                            onLocateClick = {
                                if (!state.hasLocationPermission) onRequestLocationPermission()
                                onSetUserStartGps()
                            },
                            modifier = Modifier.fillMaxSize(),
                            testTagName = "boundary_google_satellite_map"
                        )

                        // Area badge top-right
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp),
                            color = DesignCardInner.copy(alpha = 0.95f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, EmeraldButton)
                        ) {
                            Text(
                                text = "Area: ${String.format(Locale.US, "%.1f", polyMetrics.areaHa)} ha (${polyMetrics.pointCount} pts)",
                                color = AmberGoldBright,
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }

                    // Live Field Navigation HUD
                    if (activePlot != null) {
                        Surface(
                            color = MidnightHeaderBg,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.5.dp, NavSkyBlue)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "LIVE FIELD NAVIGATION — STOP #${activePlot.visitOrder} OF ${orderedPlots.size}",
                                    color = Color(0xFF38BDF8),
                                    style = MaterialTheme.typography.labelMedium
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Navigate to Plot ${activePlot.plotNo}",
                                            color = Color.White,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        if (navDist != null && navBrg != null) {
                                            val distStr = if (navDist < 1000) "${navDist.roundToInt()} m" else "${String.format(Locale.US, "%.2f", navDist / 1000.0)} km"
                                            Text(
                                                text = "$distStr • ${navBrg.roundToInt()}° ${ForestryMath.bearingToDir(navBrg)}",
                                                color = AmberGoldBright,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        FilledTonalIconButton(
                                            onClick = { onStepNav(-1, orderedPlots) },
                                            enabled = state.navStepIdx > 0,
                                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                                containerColor = FieldDarkSurface,
                                                contentColor = Color.White
                                            )
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Previous stop")
                                        }
                                        FilledTonalIconButton(
                                            onClick = { onStepNav(1, orderedPlots) },
                                            enabled = state.navStepIdx < orderedPlots.size - 1,
                                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                                containerColor = FieldDarkSurface,
                                                contentColor = Color.White
                                            )
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next stop")
                                        }
                                    }
                                }

                                Text(
                                    text = "Target: ${if (activePlot.easting.isNotBlank()) "E ${activePlot.easting} / N ${activePlot.northing}" else "${activePlot.lat}, ${activePlot.lng}"}",
                                    color = ForestMintBorder,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.bodySmall
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = {
                                            val originPart = if (userLoc != null) "origin=${userLoc.lat},${userLoc.lng}&" else ""
                                            val uri = Uri.parse("https://www.google.com/maps/dir/?api=1&${originPart}destination=${activePlot.lat},${activePlot.lng}&travelmode=walking")
                                            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                        },
                                        border = BorderStroke(1.dp, NavSkyBlue),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Navigation, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Maps Nav", color = Color.White)
                                    }
                                    Button(
                                        onClick = { onUsePlotInSurvey(activePlot.plotNo) },
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White),
                                        modifier = Modifier.weight(1.2f)
                                    ) {
                                        Text("Arrived — Open Plot ${activePlot.plotNo}")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 1. Boundary Coordinates Input & Live Area Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDarkSurface),
                border = BorderStroke(1.dp, CardDarkBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("1. BOUNDARY COORDINATES", style = MaterialTheme.typography.titleSmall, color = TextOnDarkPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val epsgSelected = state.boundaryCoordMode == BoundaryCoordMode.EPSG5234
                            FilterChip(
                                selected = epsgSelected,
                                onClick = { onSwitchMode(BoundaryCoordMode.EPSG5234) },
                                colors = stcFilterChipColors(),
                                border = stcFilterChipBorder(epsgSelected),
                                label = { Text("EPSG:5234", fontWeight = FontWeight.Bold) }
                            )
                            val wgsSelected = state.boundaryCoordMode == BoundaryCoordMode.WGS84
                            FilterChip(
                                selected = wgsSelected,
                                onClick = { onSwitchMode(BoundaryCoordMode.WGS84) },
                                colors = stcFilterChipColors(),
                                border = stcFilterChipBorder(wgsSelected),
                                label = { Text("WGS84", fontWeight = FontWeight.Bold) }
                            )
                        }
                    }

                    // Single point entry with Enter -> Next Field -> Enter -> Add to Map
                    Text(
                        text = if (state.boundaryCoordMode == BoundaryCoordMode.EPSG5234)
                            "Quick Entry: Type Easting -> Enter -> Type Northing -> Enter to add"
                        else "Quick Entry: Type Lat -> Enter -> Type Lng -> Enter to add",
                        style = MaterialTheme.typography.labelSmall,
                        color = ForestMintBorder
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = manualV1,
                            onValueChange = { manualV1 = it },
                            label = { Text(if (state.boundaryCoordMode == BoundaryCoordMode.EPSG5234) "Easting" else "Lat") },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Decimal,
                                imeAction = ImeAction.Next
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { manualV2Focus.requestFocus() }
                            ),
                            singleLine = true,
                            colors = stcTextFieldColors(),
                            textStyle = LocalTextStyle.current.copy(fontFamily = JetBrainsMonoFontFamily),
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(manualV1Focus)
                                .bringVisibleOnFocus(v1Bring)
                                .onPreviewKeyEvent { keyEvent ->
                                    if (keyEvent.type == KeyEventType.KeyDown &&
                                        (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter)
                                    ) {
                                        manualV2Focus.requestFocus()
                                        true
                                    } else {
                                        false
                                    }
                                }
                                .testTag("boundary_manual_v1")
                        )
                        OutlinedTextField(
                            value = manualV2,
                            onValueChange = { manualV2 = it },
                            label = { Text(if (state.boundaryCoordMode == BoundaryCoordMode.EPSG5234) "Northing" else "Lng") },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Decimal,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { submitManualPoint() }
                            ),
                            singleLine = true,
                            colors = stcTextFieldColors(),
                            textStyle = LocalTextStyle.current.copy(fontFamily = JetBrainsMonoFontFamily),
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(manualV2Focus)
                                .bringVisibleOnFocus(v2Bring)
                                .onPreviewKeyEvent { keyEvent ->
                                    if (keyEvent.type == KeyEventType.KeyDown &&
                                        (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter)
                                    ) {
                                        submitManualPoint()
                                        true
                                    } else {
                                        false
                                    }
                                }
                                .testTag("boundary_manual_v2")
                        )
                        Button(
                            onClick = { submitManualPoint() },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White),
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("boundary_add_point_btn")
                        ) { Text("+ Add", fontWeight = FontWeight.Bold) }
                    }

                    OutlinedTextField(
                        value = state.boundaryCoordText,
                        onValueChange = onBoundaryTextChange,
                        label = {
                            Text(
                                if (state.boundaryCoordMode == BoundaryCoordMode.EPSG5234)
                                    "Easting, Northing pairs (one per line)"
                                else "Latitude, Longitude pairs (one per line)"
                            )
                        },
                        minLines = 3,
                        maxLines = 5,
                        colors = stcTextFieldColors(),
                        textStyle = LocalTextStyle.current.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = 13.sp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .bringVisibleOnFocus(bulkBring)
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = onApplyAndFit,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White),
                            modifier = Modifier.weight(1f)
                        ) { Text("Fit Map", fontWeight = FontWeight.Bold) }
                        Button(
                            onClick = {
                                if (!state.hasLocationPermission) onRequestLocationPermission()
                                onCaptureGpsVertex()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NavSkyBlue, contentColor = Color.White),
                            modifier = Modifier.weight(1.2f)
                        ) { Text("Capture GPS", fontWeight = FontWeight.Bold) }
                        if (boundary.isNotEmpty() || state.boundaryCoordText.isNotBlank()) {
                            OutlinedButton(
                                onClick = onClearBoundary,
                                border = BorderStroke(1.dp, AlertRed)
                            ) {
                                Text("Clear", color = AlertRed, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { kmlImportLauncher.launch(arrayOf("*/*")) },
                        border = BorderStroke(1.2.dp, AmberGoldBright),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MidnightSubNavBg,
                            contentColor = AmberGoldBright
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("import_kml_boundary_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.UploadFile,
                            contentDescription = "Import GPS coordinates file",
                            tint = AmberGoldBright,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Import KML / GPS File (.kml, .kmz, .gpx, .geojson, .csv)",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    if (state.boundaryCoordMode == BoundaryCoordMode.EPSG5234) {
                        Surface(
                            color = MidnightSubNavBg,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, CardDarkBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = convLat,
                                    onValueChange = { convLat = it },
                                    label = { Text("Lat") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                    keyboardActions = KeyboardActions(onNext = { convLngFocus.requestFocus() }),
                                    singleLine = true,
                                    colors = stcTextFieldColors(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(convLatFocus)
                                        .bringVisibleOnFocus(convLatBring)
                                        .onPreviewKeyEvent { ev ->
                                            if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) {
                                                convLngFocus.requestFocus()
                                                true
                                            } else false
                                        }
                                )
                                OutlinedTextField(
                                    value = convLng,
                                    onValueChange = { convLng = it },
                                    label = { Text("Lon") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { convertWgsToManualFields() }),
                                    singleLine = true,
                                    colors = stcTextFieldColors(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(convLngFocus)
                                        .bringVisibleOnFocus(convLngBring)
                                        .onPreviewKeyEvent { ev ->
                                            if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) {
                                                convertWgsToManualFields()
                                                true
                                            } else false
                                        }
                                )
                                Button(
                                    onClick = { convertWgsToManualFields() },
                                    colors = ButtonDefaults.buttonColors(containerColor = DesignCardInner, contentColor = Color.White)
                                ) { Text("-> E/N") }
                            }
                        }
                    }

                    if (boundary.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            boundary.forEachIndexed { idx, pt ->
                                Surface(
                                    color = FieldDarkSurface,
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, CardDarkBorder)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "B${idx + 1}: " + if (pt.easting != null) "E:${pt.easting} N:${pt.northing}" else "${pt.lat}, ${pt.lng}",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            color = TextOnDarkPrimary,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        IconButton(onClick = { onRemoveVertex(idx) }, modifier = Modifier.size(32.dp)) {
                                            Icon(Icons.Default.Close, contentDescription = "Remove point", tint = AlertRed, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Live Boundary Area Card
                    Surface(
                        color = DesignCardInner,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, EmeraldButton)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        "LIVE BOUNDARY AREA (WGS84 R = 6,378,137 m)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color(0xFFD1FAE5)
                                    )
                                    Text(
                                        text = "${String.format(Locale.US, "%.1f", polyMetrics.areaHa)} ha",
                                        color = AmberGoldBright,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                if (boundary.size >= 3) {
                                    Button(
                                        onClick = onSyncAreaToExtent,
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White)
                                    ) { Text("Use as Extent", fontWeight = FontWeight.Bold) }
                                } else {
                                    Text(
                                        text = "Add ${3 - boundary.size} more pts",
                                        color = AmberGoldBright,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                AreaSubTile("Area (m²)", String.format(Locale.US, "%,.1f m²", polyMetrics.areaM2), Modifier.weight(1f))
                                AreaSubTile("Points", "${polyMetrics.pointCount} pts", Modifier.weight(0.7f))
                                AreaSubTile("Acres / Perim", "${String.format(Locale.US, "%.2f", polyMetrics.areaAcres)} ac • ${polyMetrics.perimeterM.roundToInt()}m", Modifier.weight(1.2f))
                            }
                        }
                    }

                    if (boundary.size >= 3) {
                        Button(
                            onClick = onFinishBoundaryPrompt,
                            colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                        ) {
                            Text("Finish Boundary & Set Sample Plot Count", fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }

        // 2. Your Location & Sample Plot Route
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDarkSurface),
                border = BorderStroke(1.dp, CardDarkBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("2. YOUR LOCATION & SAMPLE PLOT ROUTE", style = MaterialTheme.typography.titleSmall, color = TextOnDarkPrimary)

                    Surface(
                        color = NavSkySoft,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, NavSkyBlue)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Starting Point (Your GPS)", style = MaterialTheme.typography.labelLarge, color = TextOnDarkPrimary)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilledTonalButton(
                                        onClick = {
                                            if (!state.hasLocationPermission) onRequestLocationPermission()
                                            onSetUserStartGps()
                                        },
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = FieldDarkSurface,
                                            contentColor = Color(0xFF7DD3FC)
                                        )
                                    ) { Text("Use My GPS") }
                                    Button(
                                        onClick = {
                                            if (!state.hasLocationPermission) onRequestLocationPermission()
                                            onToggleLiveTrack()
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (state.isLiveTracking) EmeraldButton else FieldDarkSurface,
                                            contentColor = Color.White
                                        )
                                    ) { Text(if (state.isLiveTracking) "Live ON" else "Live Track") }
                                }
                            }
                            if (userLoc != null) {
                                Text(
                                    text = "YOU: ${if (userLoc.easting != null) "E:${userLoc.easting} N:${userLoc.northing} | " else ""}${userLoc.lat}, ${userLoc.lng}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF7DD3FC)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = userE,
                                    onValueChange = { userE = it },
                                    label = { Text("My Easting") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                                    keyboardActions = KeyboardActions(onNext = { userNFocus.requestFocus() }),
                                    singleLine = true,
                                    colors = stcTextFieldColors(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(userEFocus)
                                        .bringVisibleOnFocus(userEBring)
                                        .onPreviewKeyEvent { ev ->
                                            if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) {
                                                userNFocus.requestFocus()
                                                true
                                            } else false
                                        }
                                )
                                OutlinedTextField(
                                    value = userN,
                                    onValueChange = { userN = it },
                                    label = { Text("My Northing") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { onSetUserStartManual(userE, userN) }),
                                    singleLine = true,
                                    colors = stcTextFieldColors(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(userNFocus)
                                        .bringVisibleOnFocus(userNBring)
                                        .onPreviewKeyEvent { ev ->
                                            if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) {
                                                onSetUserStartManual(userE, userN)
                                                true
                                            } else false
                                        }
                                )
                                Button(
                                    onClick = { onSetUserStartManual(userE, userN) },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White)
                                ) { Text("Set", fontWeight = FontWeight.Bold) }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = plotCountText,
                            onValueChange = { raw ->
                                plotCountText = raw
                                raw.toIntOrNull()?.let { onUpdatePlotCount(it) }
                            },
                            label = { Text("Plot Count (N)") },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { if (boundary.size >= 3) onGenerateRoute() }
                            ),
                            singleLine = true,
                            colors = stcTextFieldColors(),
                            textStyle = LocalTextStyle.current.copy(fontFamily = JetBrainsMonoFontFamily),
                            modifier = Modifier
                                .weight(1f)
                                .bringVisibleOnFocus(plotCountBring)
                                .onEnterAdvance { if (boundary.size >= 3) onGenerateRoute() }
                        )
                        OutlinedTextField(
                            value = if (userLoc != null) "Your GPS" else "Plot ${state.routeStartPlotNo}",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Start Anchor") },
                            colors = stcTextFieldColors(),
                            modifier = Modifier.weight(1f),
                            trailingIcon = {
                                if (userLoc == null) {
                                    IconButton(onClick = {
                                        val next = (state.routeStartPlotNo % state.desiredPlotCount.coerceAtLeast(1)) + 1
                                        onUpdateStartPlotNo(next)
                                    }) {
                                        Icon(Icons.Default.SwapVert, contentDescription = "Cycle start plot", tint = TextOnDarkPrimary)
                                    }
                                }
                            }
                        )
                    }

                    Button(
                        onClick = onGenerateRoute,
                        enabled = boundary.size >= 3,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldButton,
                            contentColor = Color.White,
                            disabledContainerColor = FieldDarkSurface,
                            disabledContentColor = TextOnDarkMuted
                        ),
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("generate_route_btn")
                    ) {
                        Text("Place Plots Inside & Shortest Route", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Ordered Visit Sequence List
        if (orderedPlots.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardDarkSurface),
                    border = BorderStroke(1.dp, CardDarkBorder),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("ORDERED VISIT SEQUENCE", style = MaterialTheme.typography.titleSmall, color = TextOnDarkPrimary)
                            Text(
                                text = "Total: ${String.format(Locale.US, "%.2f", totalRouteDist / 1000.0)} km (${totalRouteDist.roundToInt()} m)",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelMedium,
                                color = AmberGoldBright
                            )
                        }
                        orderedPlots.forEachIndexed { i, p ->
                            val isSelected = state.selectedMapPlotNo == p.plotNo
                            Surface(
                                color = if (isSelected) CursorBlueSoft else FieldDarkSurface,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (isSelected) CursorBlue else CardDarkBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectMapPlot(p.plotNo, i) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "#${p.visitOrder} • Plot ${p.plotNo} (${if (i == 0) (if (userLoc != null) "${p.distanceFromPrevM.roundToInt()} m from You" else "Start") else "${p.distanceFromPrevM.roundToInt()} m"})",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = TextOnDarkPrimary
                                        )
                                        Text(
                                            text = if (p.easting.isNotBlank()) "E:${p.easting} N:${p.northing}" else "${p.lat}, ${p.lng}",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextOnDarkSecondary
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = { onUsePlotInSurvey(p.plotNo) },
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = EmeraldButton,
                                            contentColor = Color.White
                                        )
                                    ) {
                                        Text("Open", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Menu / Next navigation bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onBackToMenu,
                    border = BorderStroke(1.dp, CardDarkBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = CardDarkSurface,
                        contentColor = TextOnDarkPrimary
                    ),
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Menu", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onNextToPlots,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White),
                    modifier = Modifier
                        .weight(1.3f)
                        .minimumInteractiveComponentSize()
                        .testTag("boundary_next_button")
                ) {
                    Text("Next", fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun AreaSubTile(title: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = DesignCardOuter.copy(alpha = 0.85f),
        shape = RoundedCornerShape(6.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(6.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = ForestMintBorder, fontSize = 9.sp)
            Text(value, fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}
