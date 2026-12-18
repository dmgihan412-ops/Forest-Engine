package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.*
import com.example.domain.ForestryMath
import com.example.domain.MappingSheetTab
import com.example.domain.PlantationMappingEngine
import com.example.ui.ForestryUiState
import com.example.ui.components.NorthScaleBadge
import com.example.ui.components.SnugPlantationMapFrame
import com.example.ui.components.StcCapitalizedTextField
import com.example.ui.components.StandardMapLegendBox
import com.example.ui.components.bringVisibleOnFocus
import com.example.ui.components.capitalizeWordStarts
import com.example.ui.components.onEnterAdvance
import com.example.ui.components.sanitizeDecimalText
import com.example.ui.theme.*
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Manual Plantation & Coupe Mapping, Interactive Legend Feature Drawing Toolbar,
 * Adaptive Ecological Terrain Background, Exact A4 Plan Sheet Layout, and Depot Distance Matrix.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlantationMappingScreen(
    state: ForestryUiState,
    onUpdateBlockInfo: ((BlockInfo) -> BlockInfo) -> Unit,
    onSelectEcologicalZone: (EcologicalZone) -> Unit,
    onSelectMapTool: (MapDrawTool) -> Unit,
    onToggleMapSnap: () -> Unit,
    onUndoMap: () -> Unit,
    onRedoMap: () -> Unit,
    onCanvasTap: (coord: BoundaryCoord, hitFeatureKey: String?, hitRoadAngleDeg: Double) -> Unit,
    onBeginDragUndo: () -> Unit,
    onDragFeatureVertex: (featureKey: String, vertexIdx: Int, newCoord: BoundaryCoord) -> Unit,
    onZoomMapEditorAt: (factor: Float, focalOffsetX: Float, focalOffsetY: Float) -> Unit,
    onPanMapEditor: (dx: Float, dy: Float) -> Unit,
    onResetMapEditorViewport: () -> Unit,
    onUndoSketchPt: () -> Unit,
    onCancelSketch: () -> Unit,
    onFinishSketch: (customLabel: String?) -> Boolean,
    onSelectMapItem: (String?) -> Unit,
    onRenameMapItem: (String, String) -> Unit,
    onToggleMapItemVisibility: (String) -> Unit,
    onDeleteMapItem: (String) -> Unit,
    onClearAllManualFeatures: () -> Unit,
    onSplitIntoCoupes: (Int) -> Unit,
    onAdjustCutAngle: (Double) -> Unit,
    onAdjustCutFraction: (Int, Double) -> Unit,
    onUpdateCoupeBoundary: (String, CoupeBoundariesSpec) -> Unit,
    onAddRegionalDepot: (String, String) -> Unit,
    onAddOutOfRegionDepot: (String) -> Unit,
    onAddCustomDepot: (String, String) -> Unit,
    onUpdateDepotDistance: (String, (DepotDistanceEntry) -> DepotDistanceEntry) -> Unit,
    onRemoveDepot: (String) -> Unit,
    onRecalcAllLorryDistances: (String?) -> Unit,
    onDownloadMapPdf: (isFullMap: Boolean, coupeLetter: String?) -> Unit,
    onDownloadMapImage: (isFullMap: Boolean, coupeLetter: String?) -> Unit,
    onShareMapWhatsApp: (isFullMap: Boolean, coupeLetter: String?) -> Unit,
    onOpenBoundaryMap: () -> Unit,
    onBackToMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val b = state.blockInfo
    var activeTab by remember { mutableStateOf(MappingSheetTab.COUPE_WISE) }
    var selectedCoupeLetter by remember(b.coupes.size) {
        mutableStateOf(b.coupes.firstOrNull()?.letter ?: "A")
    }
    var desiredCoupeInput by remember(b.coupeCount) { mutableStateOf(b.coupeCount.toString()) }
    var showLayersPanel by remember { mutableStateOf(false) }
    var showHeaderEditor by remember { mutableStateOf(false) }
    var isMapFullScreen by remember { mutableStateOf(false) }

    val selectedCoupe = b.coupes.find { it.letter == selectedCoupeLetter } ?: b.coupes.firstOrNull()
    val hasAnyMapGeometry = remember(b) {
        b.boundaryCoords.size >= 3 ||
            b.coupes.any { it.polygon.size >= 3 } ||
            b.roadSegments.any { it.points.size >= 2 } ||
            b.manualWaysideDepots.isNotEmpty() ||
            b.manualRoadBreaks.isNotEmpty() ||
            b.manualCoupeDividers.any { it.points.size >= 2 } ||
            b.manualTextAnnotations.isNotEmpty()
    }

    if (isMapFullScreen && (activeTab == MappingSheetTab.FULL_PLANTATION || activeTab == MappingSheetTab.COUPE_WISE)) {
        FullScreenMapEditorDialog(
            state = state,
            activeTab = activeTab,
            selectedCoupe = selectedCoupe,
            showLayersPanel = showLayersPanel,
            showHeaderEditor = showHeaderEditor,
            onSelectCoupeLetter = {
                selectedCoupeLetter = it
                onResetMapEditorViewport()
            },
            onToggleLayersPanel = { showLayersPanel = !showLayersPanel },
            onToggleHeaderEditor = { showHeaderEditor = !showHeaderEditor },
            onExitFullScreen = {
                isMapFullScreen = false
                onResetMapEditorViewport()
            },
            onSelectEcologicalZone = onSelectEcologicalZone,
            onSelectMapTool = onSelectMapTool,
            onToggleMapSnap = onToggleMapSnap,
            onZoomAt = onZoomMapEditorAt,
            onPan = onPanMapEditor,
            onResetViewport = onResetMapEditorViewport,
            onUndoMap = onUndoMap,
            onRedoMap = onRedoMap,
            onCanvasTap = onCanvasTap,
            onBeginDragUndo = onBeginDragUndo,
            onDragFeatureVertex = onDragFeatureVertex,
            onUndoSketchPt = onUndoSketchPt,
            onCancelSketch = onCancelSketch,
            onFinishSketch = onFinishSketch,
            onSelectMapItem = onSelectMapItem,
            onRenameMapItem = onRenameMapItem,
            onToggleMapItemVisibility = onToggleMapItemVisibility,
            onDeleteMapItem = onDeleteMapItem,
            onClearAllManualFeatures = onClearAllManualFeatures,
            onUpdateBlockInfo = onUpdateBlockInfo
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MidnightNavyBg)
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Top Header Card & Sub-tabs
        Surface(
            color = MidnightHeaderBg,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, EmeraldButton)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Map, contentDescription = null, tint = ForestMintBorder, modifier = Modifier.size(22.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "PLANTATION & COUPE MAPPING",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "Manual Cartography • Ecological Terrain • Depots",
                                color = TextOnDarkSecondary,
                                fontSize = 10.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onBackToMenu,
                        border = BorderStroke(1.dp, CardDarkBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 48.dp).tactilePress().testTag("back_to_menu_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Menu", tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Menu", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MappingSheetTab.entries.forEach { tab ->
                        val sel = activeTab == tab
                        FilterChip(
                            selected = sel,
                            onClick = {
                                activeTab = tab
                                onResetMapEditorViewport()
                            },
                            colors = stcFilterChipColors(),
                            border = stcFilterChipBorder(sel),
                            label = {
                                Text(
                                    tab.label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            modifier = Modifier.tactilePress().testTag("mapping_tab_${tab.name.lowercase()}")
                        )
                    }
                }
            }
        }

        if (!hasAnyMapGeometry) {
            Surface(
                color = CardDarkSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ForestMintBorder)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Clean Manual Map Workspace", color = ForestMintBorder, fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp)
                        Text(
                            "Draw Coupes, Boundaries, Roads, Breaks & Depots directly below — or import GPS/KML coordinates.",
                            color = TextOnDarkSecondary,
                            fontSize = 10.5.sp
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = onOpenBoundaryMap,
                        border = BorderStroke(1.dp, EmeraldButton),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp).tactilePress().testTag("open_gps_kml_btn")
                    ) {
                        Text("GPS / KML", color = ForestMintBorder, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (activeTab == MappingSheetTab.FULL_PLANTATION || activeTab == MappingSheetTab.COUPE_WISE) {
            if (activeTab == MappingSheetTab.COUPE_WISE && b.coupes.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    b.coupes.forEach { coupe ->
                        val sel = coupe.letter == selectedCoupe?.letter
                        FilterChip(
                            selected = sel,
                            onClick = {
                                selectedCoupeLetter = coupe.letter
                                onResetMapEditorViewport()
                            },
                            colors = stcFilterChipColors(),
                            border = stcFilterChipBorder(sel),
                            label = {
                                Text(
                                    "${coupe.fullName} (${coupe.areaHa} ha)",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            modifier = Modifier.tactilePress().testTag("select_coupe_chip_${coupe.letter.lowercase()}")
                        )
                    }
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val sideBySide = maxWidth >= 720.dp
                val toolbarContent: @Composable (Modifier) -> Unit = { tbMod ->
                    MapEditorSideToolbar(
                        state = state,
                        isFullScreen = isMapFullScreen,
                        compact = !sideBySide,
                        showLayersPanel = showLayersPanel,
                        showHeaderEditor = showHeaderEditor,
                        onToggleFullScreen = { isMapFullScreen = !isMapFullScreen },
                        onToggleLayersPanel = { showLayersPanel = !showLayersPanel },
                        onToggleHeaderEditor = { showHeaderEditor = !showHeaderEditor },
                        onSelectEcologicalZone = onSelectEcologicalZone,
                        onSelectMapTool = onSelectMapTool,
                        onToggleMapSnap = onToggleMapSnap,
                        onZoomIn = { onZoomMapEditorAt(1.35f, 0f, 0f) },
                        onZoomOut = { onZoomMapEditorAt(1f / 1.35f, 0f, 0f) },
                        onResetViewport = onResetMapEditorViewport,
                        onUndoMap = onUndoMap,
                        onRedoMap = onRedoMap,
                        onUndoSketchPt = onUndoSketchPt,
                        onCancelSketch = onCancelSketch,
                        onFinishSketch = onFinishSketch,
                        onSelectMapItem = onSelectMapItem,
                        onRenameMapItem = onRenameMapItem,
                        onToggleMapItemVisibility = onToggleMapItemVisibility,
                        onDeleteMapItem = onDeleteMapItem,
                        onClearAllManualFeatures = onClearAllManualFeatures,
                        onUpdateBlockInfo = onUpdateBlockInfo,
                        modifier = tbMod
                    )
                }

                val sheetContent: @Composable (Modifier) -> Unit = { sMod ->
                    Box(modifier = sMod) {
                        if (activeTab == MappingSheetTab.FULL_PLANTATION) {
                            FullPlantationMapSheet(
                                state = state,
                                hasAnyMapGeometry = true,
                                onCanvasTap = onCanvasTap,
                                onBeginDragUndo = onBeginDragUndo,
                                onDragFeatureVertex = onDragFeatureVertex,
                                onZoomAt = onZoomMapEditorAt,
                                onPan = onPanMapEditor,
                                onDownloadPdf = { onDownloadMapPdf(true, null) },
                                onDownloadImage = { onDownloadMapImage(true, null) },
                                onShareWhatsApp = { onShareMapWhatsApp(true, null) },
                                onGoToSetup = { activeTab = MappingSheetTab.ROADS_DEPOTS }
                            )
                        } else {
                            CoupeWiseDetailedPlanSheet(
                                state = state,
                                coupe = selectedCoupe,
                                onCanvasTap = onCanvasTap,
                                onBeginDragUndo = onBeginDragUndo,
                                onDragFeatureVertex = onDragFeatureVertex,
                                onZoomAt = onZoomMapEditorAt,
                                onPan = onPanMapEditor,
                                onUpdateCoupeBoundary = onUpdateCoupeBoundary,
                                onDownloadPdf = { onDownloadMapPdf(false, selectedCoupe?.letter) },
                                onDownloadImage = { onDownloadMapImage(false, selectedCoupe?.letter) },
                                onShareWhatsApp = { onShareMapWhatsApp(false, selectedCoupe?.letter) },
                                onGoToSetup = { activeTab = MappingSheetTab.ROADS_DEPOTS }
                            )
                        }
                    }
                }

                if (sideBySide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        sheetContent(Modifier.weight(1f))
                        toolbarContent(Modifier.width(268.dp))
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        toolbarContent(Modifier.fillMaxWidth())
                        sheetContent(Modifier.fillMaxWidth())
                    }
                }
            }
        } else {
            MappingSetupSection(
                state = state,
                desiredCoupeInput = desiredCoupeInput,
                onDesiredCoupeChange = { desiredCoupeInput = it.filter { ch -> ch.isDigit() }.take(2) },
                onSplitIntoCoupes = {
                    val n = (desiredCoupeInput.toIntOrNull() ?: b.coupeCount).coerceIn(1, 16)
                    desiredCoupeInput = n.toString()
                    onSplitIntoCoupes(n)
                },
                onUpdateBlockInfo = onUpdateBlockInfo,
                onAdjustCutAngle = onAdjustCutAngle,
                onAdjustCutFraction = onAdjustCutFraction,
                onAddRegionalDepot = onAddRegionalDepot,
                onAddOutOfRegionDepot = onAddOutOfRegionDepot,
                onAddCustomDepot = onAddCustomDepot,
                onUpdateDepotDistance = onUpdateDepotDistance,
                onRemoveDepot = onRemoveDepot,
                onRecalcAllLorryDistances = { onRecalcAllLorryDistances(selectedCoupe?.letter) },
                onOpenGoogleMapsLorry = { orig, destLat, destLng ->
                    val oStr = orig?.let { "origin=${it.lat},${it.lng}&" } ?: ""
                    val uri = Uri.parse("https://www.google.com/maps/dir/?api=1&${oStr}destination=$destLat,$destLng&travelmode=driving&avoid=highways")
                    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun FullScreenMapEditorDialog(
    state: ForestryUiState,
    activeTab: MappingSheetTab,
    selectedCoupe: CoupePartition?,
    showLayersPanel: Boolean,
    showHeaderEditor: Boolean,
    onSelectCoupeLetter: (String) -> Unit,
    onToggleLayersPanel: () -> Unit,
    onToggleHeaderEditor: () -> Unit,
    onExitFullScreen: () -> Unit,
    onSelectEcologicalZone: (EcologicalZone) -> Unit,
    onSelectMapTool: (MapDrawTool) -> Unit,
    onToggleMapSnap: () -> Unit,
    onZoomAt: (Float, Float, Float) -> Unit,
    onPan: (Float, Float) -> Unit,
    onResetViewport: () -> Unit,
    onUndoMap: () -> Unit,
    onRedoMap: () -> Unit,
    onCanvasTap: (BoundaryCoord, String?, Double) -> Unit,
    onBeginDragUndo: () -> Unit,
    onDragFeatureVertex: (String, Int, BoundaryCoord) -> Unit,
    onUndoSketchPt: () -> Unit,
    onCancelSketch: () -> Unit,
    onFinishSketch: (String?) -> Boolean,
    onSelectMapItem: (String?) -> Unit,
    onRenameMapItem: (String, String) -> Unit,
    onToggleMapItemVisibility: (String) -> Unit,
    onDeleteMapItem: (String) -> Unit,
    onClearAllManualFeatures: () -> Unit,
    onUpdateBlockInfo: ((BlockInfo) -> BlockInfo) -> Unit
) {
    val b = state.blockInfo
    Dialog(
        onDismissRequest = onExitFullScreen,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler { onExitFullScreen() }
        Surface(
            color = MidnightNavyBg,
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Fullscreen Top Bar
                Surface(color = MidnightHeaderBg, border = BorderStroke(1.dp, CardDarkBorder)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (activeTab == MappingSheetTab.FULL_PLANTATION) {
                                    "FULL PLANTATION MAP EDITOR"
                                } else {
                                    "COUPE ${selectedCoupe?.letter ?: "A"} MAP EDITOR"
                                },
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${b.ecologicalZone.label} • Zoom ${(state.mapEditorZoom * 100).roundToInt()}%",
                                color = ForestMintBorder,
                                fontSize = 10.sp
                            )
                        }
                        if (activeTab == MappingSheetTab.COUPE_WISE && b.coupes.size > 1) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                b.coupes.take(6).forEach { coupe ->
                                    val sel = coupe.letter == selectedCoupe?.letter
                                    FilterChip(
                                        selected = sel,
                                        onClick = { onSelectCoupeLetter(coupe.letter) },
                                        colors = stcFilterChipColors(),
                                        border = stcFilterChipBorder(sel),
                                        label = { Text(coupe.letter, fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                                        modifier = Modifier.tactilePress()
                                    )
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                        }
                        Button(
                            onClick = onExitFullScreen,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.heightIn(min = 48.dp).tactilePress().testTag("exit_fullscreen_map_btn")
                        ) {
                            Icon(Icons.Default.FullscreenExit, contentDescription = "Exit Full Screen", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Exit Full Screen", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }

                // Expanded Map Left + Grouped Side Editing Toolbar Right Beside Map
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(8.dp)
                ) {
                    val sidePanelW = if (maxWidth >= 720.dp) 256.dp else 172.dp
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(Color.White, RoundedCornerShape(4.dp))
                                .padding(4.dp)
                        ) {
                            SnugPlantationMapFrame(
                                boundary = b.boundaryCoords,
                                coupes = b.coupes,
                                roads = b.roadSegments,
                                activeCoupeLetter = if (activeTab == MappingSheetTab.FULL_PLANTATION) null else selectedCoupe?.letter,
                                ecologicalZone = b.ecologicalZone,
                                showPlantationBoundary = b.showPlantationBoundary,
                                showCoupeDividers = b.showCoupeDividers,
                                manualWaysideDepots = b.manualWaysideDepots,
                                manualRoadBreaks = b.manualRoadBreaks,
                                manualCoupeDividers = b.manualCoupeDividers,
                                manualTextAnnotations = b.manualTextAnnotations,
                                activeTool = state.activeMapTool,
                                snapEnabled = state.snapEnabled,
                                sketchPoints = state.sketchPoints,
                                selectedFeatureKey = state.selectedMapItemKey,
                                editorZoom = state.mapEditorZoom,
                                editorPanX = state.mapEditorPanX,
                                editorPanY = state.mapEditorPanY,
                                blockLabel = b.block.trim(),
                                plantationLabel = b.plantation.trim(),
                                expandToFill = true,
                                onCanvasTap = onCanvasTap,
                                onBeginDragUndo = onBeginDragUndo,
                                onDragFeatureVertex = onDragFeatureVertex,
                                onZoomAt = onZoomAt,
                                onPan = onPan,
                                testTagName = "fullscreen_map_canvas",
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        Column(
                            modifier = Modifier
                                .width(sidePanelW)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                        ) {
                            MapEditorSideToolbar(
                                state = state,
                                isFullScreen = true,
                                compact = true,
                                showLayersPanel = showLayersPanel,
                                showHeaderEditor = showHeaderEditor,
                                onToggleFullScreen = onExitFullScreen,
                                onToggleLayersPanel = onToggleLayersPanel,
                                onToggleHeaderEditor = onToggleHeaderEditor,
                                onSelectEcologicalZone = onSelectEcologicalZone,
                                onSelectMapTool = onSelectMapTool,
                                onToggleMapSnap = onToggleMapSnap,
                                onZoomIn = { onZoomAt(1.35f, 0f, 0f) },
                                onZoomOut = { onZoomAt(1f / 1.35f, 0f, 0f) },
                                onResetViewport = onResetViewport,
                                onUndoMap = onUndoMap,
                                onRedoMap = onRedoMap,
                                onUndoSketchPt = onUndoSketchPt,
                                onCancelSketch = onCancelSketch,
                                onFinishSketch = onFinishSketch,
                                onSelectMapItem = onSelectMapItem,
                                onRenameMapItem = onRenameMapItem,
                                onToggleMapItemVisibility = onToggleMapItemVisibility,
                                onDeleteMapItem = onDeleteMapItem,
                                onClearAllManualFeatures = onClearAllManualFeatures,
                                onUpdateBlockInfo = onUpdateBlockInfo,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun MapEditorSideToolbar(
    state: ForestryUiState,
    isFullScreen: Boolean,
    compact: Boolean,
    showLayersPanel: Boolean,
    showHeaderEditor: Boolean,
    onToggleFullScreen: () -> Unit,
    onToggleLayersPanel: () -> Unit,
    onToggleHeaderEditor: () -> Unit,
    onSelectEcologicalZone: (EcologicalZone) -> Unit,
    onSelectMapTool: (MapDrawTool) -> Unit,
    onToggleMapSnap: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onResetViewport: () -> Unit,
    onUndoMap: () -> Unit,
    onRedoMap: () -> Unit,
    onUndoSketchPt: () -> Unit,
    onCancelSketch: () -> Unit,
    onFinishSketch: (String?) -> Boolean,
    onSelectMapItem: (String?) -> Unit,
    onRenameMapItem: (String, String) -> Unit,
    onToggleMapItemVisibility: (String) -> Unit,
    onDeleteMapItem: (String) -> Unit,
    onClearAllManualFeatures: () -> Unit,
    onUpdateBlockInfo: ((BlockInfo) -> BlockInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    val b = state.blockInfo
    var sketchLabelInput by remember(state.activeMapTool) { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }

    Surface(
        color = CardDarkSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, CardDarkBorder),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // 1. Grouped Zoom, Pan, Undo/Redo & Full Screen View Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "MAP VIEW & ZOOM",
                    color = ForestMintBorder,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    "${(state.mapEditorZoom * 100).roundToInt()}%",
                    color = Color(0xFF7DD3FC),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                OutlinedButton(
                    onClick = onZoomOut,
                    border = BorderStroke(1.dp, CardDarkBorder),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.heightIn(min = 48.dp).tactilePress().testTag("map_zoom_out_btn")
                ) {
                    Icon(Icons.Default.ZoomOut, contentDescription = "Zoom Out", tint = Color.White, modifier = Modifier.size(16.dp))
                }
                OutlinedButton(
                    onClick = onZoomIn,
                    border = BorderStroke(1.dp, CardDarkBorder),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.heightIn(min = 48.dp).tactilePress().testTag("map_zoom_in_btn")
                ) {
                    Icon(Icons.Default.ZoomIn, contentDescription = "Zoom In", tint = Color.White, modifier = Modifier.size(16.dp))
                }
                OutlinedButton(
                    onClick = onResetViewport,
                    border = BorderStroke(1.dp, CardDarkBorder),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.heightIn(min = 48.dp).tactilePress().testTag("map_zoom_fit_btn")
                ) {
                    Icon(Icons.Default.CenterFocusStrong, contentDescription = "Auto Fit Map", tint = Color.White, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Auto Fit", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onToggleFullScreen,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isFullScreen) NavSkyBlue else EmeraldButton,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.heightIn(min = 48.dp).tactilePress().testTag("toggle_fullscreen_map_btn")
                ) {
                    Icon(
                        imageVector = if (isFullScreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                        contentDescription = if (isFullScreen) "Exit Full Screen" else "Full Screen Map",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        if (isFullScreen) "Exit" else "Full Screen",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            HorizontalDivider(color = CardDarkBorder)

            // 2. Ecological Zone Selector (Auto-detected from GPS + Manual Override)
            Text(
                "SRI LANKA TERRAIN ZONE",
                color = ForestMintBorder,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                EcologicalZone.entries.forEach { zone ->
                    val sel = b.ecologicalZone == zone
                    FilterChip(
                        selected = sel,
                        onClick = { onSelectEcologicalZone(zone) },
                        colors = stcFilterChipColors(),
                        border = stcFilterChipBorder(sel),
                        label = {
                            Text(
                                zone.label,
                                fontSize = 9.8.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        modifier = Modifier.tactilePress().testTag("eco_zone_${zone.name.lowercase()}")
                    )
                }
            }

            HorizontalDivider(color = CardDarkBorder)

            // 3. Manual Legend Drawing & Navigation Tools
            Text(
                "LEGEND DRAWING & EDIT TOOLS",
                color = AmberGoldBright,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MapDrawTool.entries.forEach { tool ->
                    val sel = state.activeMapTool == tool
                    FilterChip(
                        selected = sel,
                        onClick = { onSelectMapTool(tool) },
                        colors = stcFilterChipColors(),
                        border = stcFilterChipBorder(sel),
                        label = {
                            Text(
                                tool.label,
                                fontSize = 9.6.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        modifier = Modifier.tactilePress().testTag("draw_tool_${tool.name.lowercase()}")
                    )
                }
            }

            val toolHint = when (state.activeMapTool) {
                MapDrawTool.PAN -> "Drag with 1 or 2 fingers to pan the map, or pinch to zoom cleanly."
                MapDrawTool.SELECT_MOVE -> "Tap any feature to select/edit, drag vertices, or drag empty space to pan."
                MapDrawTool.COUPE -> "Tap corners (${state.sketchPoints.size} pts), then tap Finish for Coupe."
                MapDrawTool.PLANTATION_BOUNDARY -> "Tap corners (${state.sketchPoints.size} pts), then tap Finish for Boundary."
                MapDrawTool.ROAD_BREAK -> "Tap on or near a Gravel Road to place a Road Break (//)."
                MapDrawTool.WAYSIDE_DEPOT -> "Tap to place a Wayside Depot marker."
                MapDrawTool.TEXT_LABEL -> "Tap on the map to place a custom text label."
                MapDrawTool.MAIN_ROAD,
                MapDrawTool.GRAVEL_ROAD,
                MapDrawTool.FOREST_ROAD,
                MapDrawTool.COUPE_BOUNDARIES,
                MapDrawTool.PROPOSED_FOREST_ROAD -> "Tap points along the route (${state.sketchPoints.size} pts), then tap Finish."
            }
            Text(toolHint, color = Color(0xFF7DD3FC), fontSize = 10.sp, lineHeight = 13.sp)

            val isMultiPointTool = state.activeMapTool != MapDrawTool.PAN &&
                state.activeMapTool != MapDrawTool.SELECT_MOVE &&
                state.activeMapTool != MapDrawTool.ROAD_BREAK &&
                state.activeMapTool != MapDrawTool.WAYSIDE_DEPOT &&
                state.activeMapTool != MapDrawTool.TEXT_LABEL
            if (isMultiPointTool) {
                OutlinedTextField(
                    value = sketchLabelInput,
                    onValueChange = { sketchLabelInput = it },
                    label = { Text("Name / Label (Optional)", fontSize = 9.5.sp, color = TextOnDarkSecondary) },
                    singleLine = true,
                    colors = stcTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            if (onFinishSketch(sketchLabelInput.trim().ifBlank { null })) {
                                sketchLabelInput = ""
                            }
                        },
                        enabled = if (state.activeMapTool == MapDrawTool.COUPE || state.activeMapTool == MapDrawTool.PLANTATION_BOUNDARY) {
                            state.sketchPoints.size >= 3
                        } else {
                            state.sketchPoints.size >= 2
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).tactilePress().testTag("finish_sketch_btn")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = "Finish Shape", modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Finish", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onUndoSketchPt,
                        enabled = state.sketchPoints.isNotEmpty(),
                        border = BorderStroke(1.dp, CardDarkBorder),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 48.dp).tactilePress()
                    ) {
                        Text("Undo Pt", color = Color.White, fontSize = 10.sp)
                    }
                    IconButton(
                        onClick = {
                            onCancelSketch()
                            sketchLabelInput = ""
                        },
                        enabled = state.sketchPoints.isNotEmpty(),
                        modifier = Modifier.tactilePress()
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Cancel Sketch", tint = AlertRed)
                    }
                }
            }

            // 4. Undo/Redo, Snap, Layers, Titles & Clear
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = state.snapEnabled,
                    onClick = onToggleMapSnap,
                    colors = stcFilterChipColors(),
                    border = stcFilterChipBorder(state.snapEnabled),
                    leadingIcon = { Icon(Icons.Default.GpsFixed, contentDescription = "Snap", modifier = Modifier.size(14.dp)) },
                    label = { Text(if (state.snapEnabled) "Snap ON" else "Snap OFF", fontSize = 9.8.sp, fontWeight = FontWeight.Bold) },
                    modifier = Modifier.tactilePress().testTag("toggle_snap_chip")
                )
                OutlinedButton(
                    onClick = onUndoMap,
                    enabled = state.mapUndoStack.isNotEmpty(),
                    border = BorderStroke(1.dp, CardDarkBorder),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.heightIn(min = 48.dp).tactilePress().testTag("map_undo_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo", tint = Color.White, modifier = Modifier.size(15.dp))
                    if (!compact) {
                        Spacer(Modifier.width(3.dp))
                        Text("Undo", color = Color.White, fontSize = 10.sp)
                    }
                }
                OutlinedButton(
                    onClick = onRedoMap,
                    enabled = state.mapRedoStack.isNotEmpty(),
                    border = BorderStroke(1.dp, CardDarkBorder),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.heightIn(min = 48.dp).tactilePress().testTag("map_redo_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo", tint = Color.White, modifier = Modifier.size(15.dp))
                    if (!compact) {
                        Spacer(Modifier.width(3.dp))
                        Text("Redo", color = Color.White, fontSize = 10.sp)
                    }
                }
                FilterChip(
                    selected = showLayersPanel,
                    onClick = onToggleLayersPanel,
                    colors = stcFilterChipColors(),
                    border = stcFilterChipBorder(showLayersPanel),
                    leadingIcon = { Icon(Icons.Default.Layers, contentDescription = "Layers", modifier = Modifier.size(14.dp)) },
                    label = { Text("Layers", fontSize = 9.8.sp, fontWeight = FontWeight.Bold) },
                    modifier = Modifier.tactilePress().testTag("toggle_layers_chip")
                )
                FilterChip(
                    selected = showHeaderEditor,
                    onClick = onToggleHeaderEditor,
                    colors = stcFilterChipColors(),
                    border = stcFilterChipBorder(showHeaderEditor),
                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = "Edit Headers", modifier = Modifier.size(14.dp)) },
                    label = { Text("Titles", fontSize = 9.8.sp, fontWeight = FontWeight.Bold) },
                    modifier = Modifier.tactilePress().testTag("toggle_headers_chip")
                )
                if (!confirmClear) {
                    OutlinedButton(
                        onClick = { confirmClear = true },
                        border = BorderStroke(1.dp, AlertRed.copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 48.dp).tactilePress().testTag("clear_map_btn")
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Clear Features", tint = AlertRed, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Clear", color = AlertRed, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = {
                            onClearAllManualFeatures()
                            confirmClear = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AlertRed, contentColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 48.dp).tactilePress()
                    ) {
                        Text("Confirm Clear", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { confirmClear = false }, modifier = Modifier.heightIn(min = 48.dp).tactilePress()) {
                        Text("Keep", color = TextOnDarkSecondary, fontSize = 10.sp)
                    }
                }
            }

            // Selected Feature Quick Inspector (Edit Label / Show-Hide / Delete)
            val selKey = state.selectedMapItemKey
            if (selKey != null) {
                SelectedFeatureInspectorCard(
                    blockInfo = b,
                    selectedKey = selKey,
                    onRename = onRenameMapItem,
                    onToggleVisibility = onToggleMapItemVisibility,
                    onDelete = onDeleteMapItem,
                    onClearSelection = { onSelectMapItem(null) }
                )
            }

            // Layers & Features Visibility / Selection Panel
            if (showLayersPanel) {
                MapLayersPanel(
                    blockInfo = b,
                    selectedKey = selKey,
                    onSelect = onSelectMapItem,
                    onToggleVisibility = onToggleMapItemVisibility,
                    onDelete = onDeleteMapItem
                )
            }

            // Editable Report Header, Sub-Header, Division/Range/Beat, Scale Bar Ratio
            if (showHeaderEditor) {
                ReportHeaderAndMetaEditor(
                    blockInfo = b,
                    onUpdateBlockInfo = onUpdateBlockInfo
                )
            }
        }
    }
}

@Composable
private fun SelectedFeatureInspectorCard(
    blockInfo: BlockInfo,
    selectedKey: String,
    onRename: (String, String) -> Unit,
    onToggleVisibility: (String) -> Unit,
    onDelete: (String) -> Unit,
    onClearSelection: () -> Unit
) {
    val (typeTitle, initialLabel, isVisible) = remember(selectedKey, blockInfo) {
        when {
            selectedKey == "boundary" -> Triple("Plantation Boundary", "Plantation Boundary", blockInfo.showPlantationBoundary)
            selectedKey.startsWith("coupe:") -> {
                val c = blockInfo.coupes.find { it.id == selectedKey.removePrefix("coupe:") }
                Triple("Coupe", c?.fullName ?: "Coupe", c?.visible ?: true)
            }
            selectedKey.startsWith("road:") -> {
                val r = blockInfo.roadSegments.find { it.id == selectedKey.removePrefix("road:") }
                Triple(r?.roadClass?.label ?: "Road", r?.name ?: "", r?.visible ?: true)
            }
            selectedKey.startsWith("depot:") -> {
                val d = blockInfo.manualWaysideDepots.find { it.id == selectedKey.removePrefix("depot:") }
                Triple("Wayside Depot", d?.name ?: "Wayside Depot", d?.visible ?: true)
            }
            selectedKey.startsWith("break:") -> {
                val br = blockInfo.manualRoadBreaks.find { it.id == selectedKey.removePrefix("break:") }
                Triple("Road Break (//)", br?.label ?: "Road Break\n(Extended Distance)", br?.visible ?: true)
            }
            selectedKey.startsWith("divider:") -> {
                val d = blockInfo.manualCoupeDividers.find { it.id == selectedKey.removePrefix("divider:") }
                Triple("Coupe Boundary", d?.name ?: "Coupe Boundary", d?.visible ?: true)
            }
            selectedKey.startsWith("label:") -> {
                val l = blockInfo.manualTextAnnotations.find { it.id == selectedKey.removePrefix("label:") }
                Triple("Map Text Label", l?.text ?: "", l?.visible ?: true)
            }
            else -> Triple("Item", "", true)
        }
    }
    var editLabel by remember(selectedKey, initialLabel) { mutableStateOf(initialLabel) }

    Surface(
        color = FieldDarkSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, NavSkyBlue)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Selected: $typeTitle", color = Color(0xFF7DD3FC), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onToggleVisibility(selectedKey) }) {
                        Icon(
                            imageVector = if (isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            contentDescription = if (isVisible) "Hide layer" else "Show layer",
                            tint = if (isVisible) ForestMintBorder else TextOnDarkSecondary
                        )
                    }
                    IconButton(onClick = { onDelete(selectedKey) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete selected feature", tint = AlertRed)
                    }
                    IconButton(onClick = onClearSelection) {
                        Icon(Icons.Default.Close, contentDescription = "Close inspector", tint = TextOnDarkSecondary)
                    }
                }
            }
            if (selectedKey != "boundary") {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = editLabel,
                        onValueChange = { editLabel = it },
                        label = { Text("Edit Name / Label", fontSize = 10.sp, color = TextOnDarkSecondary) },
                        singleLine = selectedKey.startsWith("break:").not(),
                        colors = stcTextFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { onRename(selectedKey, editLabel) },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Apply", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun MapLayersPanel(
    blockInfo: BlockInfo,
    selectedKey: String?,
    onSelect: (String?) -> Unit,
    onToggleVisibility: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    data class LayerRowItem(val key: String, val title: String, val visible: Boolean, val canDelete: Boolean)
    val items = buildList {
        if (blockInfo.boundaryCoords.size >= 3) {
            add(LayerRowItem("boundary", "Plantation Boundary (${blockInfo.boundaryCoords.size} pts)", blockInfo.showPlantationBoundary, true))
        }
        add(LayerRowItem("dividers", "Coupe Dividers Layer", blockInfo.showCoupeDividers, false))
        blockInfo.coupes.forEach { c ->
            add(LayerRowItem("coupe:${c.id}", "${c.fullName} (${c.areaHa} ha)", c.visible, true))
        }
        blockInfo.roadSegments.filter { !it.isAutoGenerated && !it.id.startsWith("osm-") }.forEach { r ->
            add(LayerRowItem("road:${r.id}", "${r.roadClass.label}: ${r.name.ifBlank { "(Unnamed)" }}", r.visible, true))
        }
        blockInfo.manualRoadBreaks.forEach { br ->
            add(LayerRowItem("break:${br.id}", "Road Break: ${br.label.replace("\n", " ")}", br.visible, true))
        }
        blockInfo.manualWaysideDepots.forEach { wd ->
            add(LayerRowItem("depot:${wd.id}", "Wayside Depot: ${wd.name}", wd.visible, true))
        }
        blockInfo.manualCoupeDividers.forEach { d ->
            add(LayerRowItem("divider:${d.id}", "Coupe Boundary: ${d.name}", d.visible, true))
        }
        blockInfo.manualTextAnnotations.forEach { l ->
            add(LayerRowItem("label:${l.id}", "Label: ${l.text}", l.visible, true))
        }
    }

    Surface(
        color = FieldDarkSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, CardDarkBorder)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("DRAWN FEATURES & LAYERS (${items.size})", color = AmberGoldBright, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold)
            items.forEach { item ->
                val isSel = selectedKey == item.key
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isSel) MidnightHeaderBg else Color.Transparent, RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { if (item.key != "dividers") onSelect(item.key) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = item.title,
                            color = if (item.visible) Color.White else TextOnDarkSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    IconButton(onClick = { onToggleVisibility(item.key) }) {
                        Icon(
                            imageVector = if (item.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            contentDescription = "Toggle layer visibility",
                            tint = if (item.visible) ForestMintBorder else TextOnDarkSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (item.canDelete) {
                        IconButton(onClick = { onDelete(item.key) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete layer", tint = AlertRed, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportHeaderAndMetaEditor(
    blockInfo: BlockInfo,
    onUpdateBlockInfo: ((BlockInfo) -> BlockInfo) -> Unit
) {
    Surface(
        color = FieldDarkSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, CardDarkBorder)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("REPORT TITLES, METADATA & SCALE OVERRIDE", color = Color(0xFF7DD3FC), fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StcCapitalizedTextField(
                    value = blockInfo.division,
                    onValueChange = { v -> onUpdateBlockInfo { it.copy(division = v) } },
                    label = "Division",
                    modifier = Modifier.weight(1f)
                )
                StcCapitalizedTextField(
                    value = blockInfo.range,
                    onValueChange = { v -> onUpdateBlockInfo { it.copy(range = v) } },
                    label = "Range",
                    modifier = Modifier.weight(1f)
                )
                StcCapitalizedTextField(
                    value = blockInfo.beat,
                    onValueChange = { v -> onUpdateBlockInfo { it.copy(beat = v) } },
                    label = "Beat",
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = blockInfo.headerTitleLine2,
                onValueChange = { v -> onUpdateBlockInfo { it.copy(headerTitleLine2 = v) } },
                label = { Text("Header Line 2 (e.g. FOREST PLANTATION: COUPE 01/001 A)", fontSize = 10.sp, color = TextOnDarkSecondary) },
                singleLine = true,
                colors = stcTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = blockInfo.headerTitleLine3,
                onValueChange = { v -> onUpdateBlockInfo { it.copy(headerTitleLine3 = v) } },
                label = { Text("Header Line 3 (e.g. ACCESS LOGISTICS & TIMBER HARVESTING PLAN (2026))", fontSize = 10.sp, color = TextOnDarkSecondary) },
                singleLine = true,
                colors = stcTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = blockInfo.subHeaderTitle,
                    onValueChange = { v -> onUpdateBlockInfo { it.copy(subHeaderTitle = v) } },
                    label = { Text("Sub-Header (e.g. PLANTATION BLOCK A)", fontSize = 10.sp, color = TextOnDarkSecondary) },
                    singleLine = true,
                    colors = stcTextFieldColors(),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = blockInfo.subHeaderSubtitle,
                    onValueChange = { v -> onUpdateBlockInfo { it.copy(subHeaderSubtitle = v) } },
                    label = { Text("System Line (e.g. Clear Felling System - 2026 (Timber))", fontSize = 10.sp, color = TextOnDarkSecondary) },
                    singleLine = true,
                    colors = stcTextFieldColors(),
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = blockInfo.manualScaleOverride,
                onValueChange = { v -> onUpdateBlockInfo { it.copy(manualScaleOverride = v) } },
                label = { Text("Scale Ratio Override (e.g. 1:5000 — leave blank for auto)", fontSize = 10.sp, color = TextOnDarkSecondary) },
                singleLine = true,
                colors = stcTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun SheetMetaInfoColumn(
    division: String,
    range: String,
    beat: String,
    extentHa: Double
) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        listOf(
            "Division" to division,
            "Range" to range,
            "Beat" to beat,
            "Extent" to "${String.format(Locale.US, "%.1f", extentHa)} Hec"
        ).forEach { (label, value) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = label,
                    color = Color(0xFF0F172A),
                    fontSize = 10.2.sp,
                    modifier = Modifier.width(50.dp)
                )
                Text(
                    text = "- $value",
                    color = Color(0xFF0F172A),
                    fontSize = 10.2.sp
                )
            }
        }
    }
}

@Composable
private fun SheetSurroundingsBlock(
    north: String,
    east: String,
    south: String,
    west: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(1.5.dp)) {
        listOf(
            "North" to north,
            "East" to east,
            "South" to south,
            "West" to west
        ).forEach { (dir, desc) ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = dir,
                    color = Color(0xFF0F172A),
                    fontSize = 8.4.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(34.dp)
                )
                Text(
                    text = "- $desc",
                    color = Color(0xFF0F172A),
                    fontSize = 8.4.sp,
                    lineHeight = 10.5.sp,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun OfficerSignaturesAndSealBlock() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        listOf("Coupe Officer", "ARM", "RM").forEach { title ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
            ) {
                Spacer(Modifier.height(26.dp))
                HorizontalDivider(
                    color = Color.Black,
                    thickness = 0.9.dp,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
                Text(
                    text = title,
                    color = Color.Black,
                    fontFamily = FontFamily.Serif,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun FullPlantationMapSheet(
    state: ForestryUiState,
    hasAnyMapGeometry: Boolean,
    onCanvasTap: (BoundaryCoord, String?, Double) -> Unit,
    onBeginDragUndo: () -> Unit,
    onDragFeatureVertex: (String, Int, BoundaryCoord) -> Unit,
    onZoomAt: (Float, Float, Float) -> Unit,
    onPan: (Float, Float) -> Unit,
    onDownloadPdf: () -> Unit,
    onDownloadImage: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onGoToSetup: () -> Unit
) {
    val b = state.blockInfo
    val yr = b.mapYear.ifBlank { ForestryMath.currentYearString() }
    val plantTrim = b.plantation.trim()
    val plantTitle = plantTrim.ifBlank { "FOREST" }.uppercase(Locale.US)
    val blockFull = PlantationMappingEngine.formatTitleBlockPart(b.plantation, b.block).ifBlank { "PLANTATION BLOCK A" }
    val speciesLabel = b.primarySpecies.ifBlank { "Timber" }
    val visibleCoupes = remember(b.coupes) { b.coupes.filter { it.visible } }
    val visibleRoads = remember(b.roadSegments) {
        b.roadSegments.filter { it.visible && !it.isAutoGenerated && !it.id.startsWith("osm-") }
    }
    val namedMainRoad = remember(visibleRoads) {
        visibleRoads.firstOrNull {
            it.roadClass == RoadClass.MAIN_ROAD && it.name.isNotBlank() && !it.name.equals("Main Road", ignoreCase = true)
        }?.name?.trim()
    }
    var liveScaleText by remember(b.boundaryCoords, b.coupes, b.roadSegments) { mutableStateOf("") }
    val shownScaleText = b.manualScaleOverride.trim().ifBlank { liveScaleText }

    val line2Text = b.headerTitleLine2.trim().ifBlank {
        if (plantTrim.isNotBlank()) "$plantTitle PLANTATION: FULL PLANTATION MAP ($yr)"
        else "FOREST PLANTATION: FULL PLANTATION MAP ($yr)"
    }
    val line3Text = b.headerTitleLine3.trim().ifBlank {
        "FOREST INVENTORY & COMPARTMENT ACCESS PLAN ($yr)"
    }
    val subLine1Text = b.subHeaderTitle.trim().ifBlank { blockFull.uppercase(Locale.US) }
    val subLine2Text = b.subHeaderSubtitle.trim().ifBlank { "${b.fellingSystem} - $yr ($speciesLabel)" }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MapExportActionBar(
            hasBoundary = hasAnyMapGeometry,
            onDownloadPdf = onDownloadPdf,
            onDownloadImage = onDownloadImage,
            onShareWhatsApp = onShareWhatsApp
        )

        Surface(
            color = Color.White,
            shape = RoundedCornerShape(4.dp),
            shadowElevation = 4.dp
        ) {
            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(modifier = Modifier.fillMaxWidth().border(1.3.dp, Color(0xFF0F172A))) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "STATE TIMBER CORPORATION - SRI LANKA",
                                color = Color(0xFF0F172A),
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.5.sp,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = line2Text,
                                color = Color(0xFF0F172A),
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.5.sp,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = line3Text,
                                color = Color(0xFF0F172A),
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                        HorizontalDivider(color = Color(0xFF0F172A), thickness = 1.2.dp)

                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = subLine1Text,
                                    color = Color(0xFF0F172A),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.5.sp,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = subLine2Text,
                                    color = Color(0xFF0F172A),
                                    fontSize = 10.5.sp,
                                    textAlign = TextAlign.Center
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                val (divStr, rngStr, beatStr) = remember(b.division, b.range, b.beat) {
                                    PlantationMappingEngine.deriveBlockDisplayMeta(b)
                                }
                                SheetMetaInfoColumn(
                                    division = divStr,
                                    range = rngStr,
                                    beat = beatStr,
                                    extentHa = b.extentHa
                                )
                                NorthScaleBadge(scaleText = shownScaleText)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(modifier = Modifier.weight(2.33f)) {
                                    SnugPlantationMapFrame(
                                        boundary = b.boundaryCoords,
                                        coupes = b.coupes,
                                        roads = b.roadSegments,
                                        activeCoupeLetter = null,
                                        ecologicalZone = b.ecologicalZone,
                                        showPlantationBoundary = b.showPlantationBoundary,
                                        showCoupeDividers = b.showCoupeDividers,
                                        manualWaysideDepots = b.manualWaysideDepots,
                                        manualRoadBreaks = b.manualRoadBreaks,
                                        manualCoupeDividers = b.manualCoupeDividers,
                                        manualTextAnnotations = b.manualTextAnnotations,
                                        activeTool = state.activeMapTool,
                                        snapEnabled = state.snapEnabled,
                                        sketchPoints = state.sketchPoints,
                                        selectedFeatureKey = state.selectedMapItemKey,
                                        editorZoom = state.mapEditorZoom,
                                        editorPanX = state.mapEditorPanX,
                                        editorPanY = state.mapEditorPanY,
                                        blockLabel = b.block.trim(),
                                        plantationLabel = b.plantation.trim(),
                                        onCanvasTap = onCanvasTap,
                                        onBeginDragUndo = onBeginDragUndo,
                                        onDragFeatureVertex = onDragFeatureVertex,
                                        onZoomAt = onZoomAt,
                                        onPan = onPan,
                                        onScaleTextChange = { liveScaleText = it },
                                        testTagName = "full_plantation_map_canvas"
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    StandardMapLegendBox(
                                        compact = true,
                                        namedMainRoad = namedMainRoad,
                                        modifier = Modifier.fillMaxWidth().testTag("full_map_legend_box")
                                    )
                                    Text("COMPARTMENT BOUNDARIES", color = Color(0xFF0F172A), fontSize = 9.2.sp, fontWeight = FontWeight.ExtraBold)
                                    SheetSurroundingsBlock(
                                        north = b.blockSurroundings.north.trim().ifBlank { "-" },
                                        east = b.blockSurroundings.east.trim().ifBlank { "-" },
                                        south = b.blockSurroundings.south.trim().ifBlank { "-" },
                                        west = b.blockSurroundings.west.trim().ifBlank { "-" }
                                    )

                                    Text("COUPE AREA SUMMARY", color = Color(0xFF0F172A), fontSize = 9.2.sp, fontWeight = FontWeight.ExtraBold)
                                    if (visibleCoupes.isNotEmpty()) {
                                        Column(modifier = Modifier.fillMaxWidth().border(0.8.dp, Color(0xFF0F172A))) {
                                            visibleCoupes.forEach { c ->
                                                Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(0.66f)
                                                            .fillMaxHeight()
                                                            .border(0.5.dp, Color(0xFF0F172A))
                                                            .padding(horizontal = 5.dp, vertical = 3.dp),
                                                        contentAlignment = Alignment.CenterStart
                                                    ) {
                                                        Text(
                                                            text = c.fullName,
                                                            color = Color(0xFF0F172A),
                                                            fontSize = 8.4.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(0.34f)
                                                            .fillMaxHeight()
                                                            .border(0.5.dp, Color(0xFF0F172A))
                                                            .padding(horizontal = 4.dp, vertical = 3.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = "${String.format(Locale.US, "%.1f", c.areaHa)} ha",
                                                            color = Color(0xFF0F172A),
                                                            fontSize = 8.4.sp
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        Column(modifier = Modifier.fillMaxWidth().border(0.8.dp, Color(0xFF0F172A))) {
                                            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                                                Box(
                                                    modifier = Modifier
                                                        .weight(0.64f)
                                                        .fillMaxHeight()
                                                        .border(0.5.dp, Color(0xFF0F172A))
                                                        .padding(horizontal = 5.dp, vertical = 3.dp),
                                                    contentAlignment = Alignment.CenterStart
                                                ) {
                                                    Text(
                                                        text = plantTrim.ifBlank { "Total Extent" },
                                                        color = Color(0xFF0F172A),
                                                        fontSize = 8.4.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .weight(0.36f)
                                                        .fillMaxHeight()
                                                        .border(0.5.dp, Color(0xFF0F172A))
                                                        .padding(horizontal = 4.dp, vertical = 3.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = "${String.format(Locale.US, "%.1f", b.extentHa)} Hec",
                                                        color = Color(0xFF0F172A),
                                                        fontSize = 8.4.sp
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (b.depotDistances.isNotEmpty()) {
                                DepotDistancesReadonlyTable(
                                    depots = b.depotDistances,
                                    onGoToSetup = onGoToSetup,
                                    showEmptyPrompt = false
                                )
                            }
                            OfficerSignaturesAndSealBlock()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CoupeWiseDetailedPlanSheet(
    state: ForestryUiState,
    coupe: CoupePartition?,
    onCanvasTap: (BoundaryCoord, String?, Double) -> Unit,
    onBeginDragUndo: () -> Unit,
    onDragFeatureVertex: (String, Int, BoundaryCoord) -> Unit,
    onZoomAt: (Float, Float, Float) -> Unit,
    onPan: (Float, Float) -> Unit,
    onUpdateCoupeBoundary: (String, CoupeBoundariesSpec) -> Unit,
    onDownloadPdf: () -> Unit,
    onDownloadImage: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onGoToSetup: () -> Unit
) {
    val b = state.blockInfo
    val yr = b.mapYear.ifBlank { ForestryMath.currentYearString() }
    val plantTrim = b.plantation.trim()
    val plantUpper = plantTrim.ifBlank { "FOREST" }.uppercase(Locale.US)
    val blkStr = b.block.ifBlank { "01/001" }
    val codeOnly = coupe?.let {
        PlantationMappingEngine.formatCoupeCodeOnly(b.plantation, blkStr, it.letter).uppercase(Locale.US)
    } ?: blkStr.uppercase(Locale.US)
    val speciesStr = b.primarySpecies.ifBlank { "Timber" }
    val visibleRoads = remember(b.roadSegments) {
        b.roadSegments.filter { it.visible && !it.isAutoGenerated && !it.id.startsWith("osm-") }
    }
    val namedMainRoad = remember(visibleRoads) {
        visibleRoads.firstOrNull {
            it.roadClass == RoadClass.MAIN_ROAD && it.name.isNotBlank() && !it.name.equals("Main Road", ignoreCase = true)
        }?.name?.trim()
    }

    val focusN = remember { FocusRequester() }
    val focusE = remember { FocusRequester() }
    val focusS = remember { FocusRequester() }
    val focusW = remember { FocusRequester() }
    var liveScaleText by remember(b.boundaryCoords, b.coupes, b.roadSegments) { mutableStateOf("") }
    val shownScaleText = b.manualScaleOverride.trim().ifBlank { liveScaleText }

    val line2Text = b.headerTitleLine2.trim().ifBlank {
        if (plantTrim.isNotBlank()) "$plantUpper PLANTATION: COUPE $codeOnly" else "FOREST PLANTATION: COUPE $codeOnly"
    }
    val line3Text = b.headerTitleLine3.trim().ifBlank {
        "ACCESS LOGISTICS & TIMBER HARVESTING PLAN ($yr)"
    }
    val subLine1Text = b.subHeaderTitle.trim().ifBlank {
        coupe?.fullName?.uppercase(Locale.US) ?: "PLANTATION BLOCK A"
    }
    val subLine2Text = b.subHeaderSubtitle.trim().ifBlank { "${b.fellingSystem} - $yr ($speciesStr)" }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MapExportActionBar(
            hasBoundary = true,
            onDownloadPdf = onDownloadPdf,
            onDownloadImage = onDownloadImage,
            onShareWhatsApp = onShareWhatsApp
        )

        Surface(
            color = Color.White,
            shape = RoundedCornerShape(4.dp),
            shadowElevation = 4.dp
        ) {
            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(modifier = Modifier.fillMaxWidth().border(1.3.dp, Color(0xFF0F172A))) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "STATE TIMBER CORPORATION - SRI LANKA",
                                color = Color(0xFF0F172A),
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.5.sp,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = line2Text,
                                color = Color(0xFF0F172A),
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.5.sp,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = line3Text,
                                color = Color(0xFF0F172A),
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                        HorizontalDivider(color = Color(0xFF0F172A), thickness = 1.2.dp)

                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = subLine1Text,
                                    color = Color(0xFF0F172A),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.5.sp,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = subLine2Text,
                                    color = Color(0xFF0F172A),
                                    fontSize = 10.5.sp,
                                    textAlign = TextAlign.Center
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                val (divStr, rngStr, beatStr) = remember(b.division, b.range, b.beat) {
                                    PlantationMappingEngine.deriveBlockDisplayMeta(b)
                                }
                                val extentShown = coupe?.areaHa ?: b.extentHa
                                SheetMetaInfoColumn(
                                    division = divStr,
                                    range = rngStr,
                                    beat = beatStr,
                                    extentHa = extentShown
                                )
                                NorthScaleBadge(scaleText = shownScaleText)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(modifier = Modifier.weight(2.33f)) {
                                    SnugPlantationMapFrame(
                                        boundary = b.boundaryCoords,
                                        coupes = b.coupes,
                                        roads = b.roadSegments,
                                        activeCoupeLetter = coupe?.letter,
                                        ecologicalZone = b.ecologicalZone,
                                        showPlantationBoundary = b.showPlantationBoundary,
                                        showCoupeDividers = b.showCoupeDividers,
                                        manualWaysideDepots = b.manualWaysideDepots,
                                        manualRoadBreaks = b.manualRoadBreaks,
                                        manualCoupeDividers = b.manualCoupeDividers,
                                        manualTextAnnotations = b.manualTextAnnotations,
                                        activeTool = state.activeMapTool,
                                        snapEnabled = state.snapEnabled,
                                        sketchPoints = state.sketchPoints,
                                        selectedFeatureKey = state.selectedMapItemKey,
                                        editorZoom = state.mapEditorZoom,
                                        editorPanX = state.mapEditorPanX,
                                        editorPanY = state.mapEditorPanY,
                                        blockLabel = b.block.trim(),
                                        plantationLabel = b.plantation.trim(),
                                        onCanvasTap = onCanvasTap,
                                        onBeginDragUndo = onBeginDragUndo,
                                        onDragFeatureVertex = onDragFeatureVertex,
                                        onZoomAt = onZoomAt,
                                        onPan = onPan,
                                        onScaleTextChange = { liveScaleText = it },
                                        testTagName = "coupe_wise_map_canvas"
                                    )
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    StandardMapLegendBox(
                                        compact = true,
                                        namedMainRoad = namedMainRoad,
                                        modifier = Modifier.fillMaxWidth().testTag("coupe_map_legend_box")
                                    )

                                    Text("COUPE BOUNDARIES", color = Color(0xFF0F172A), fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold)
                                    if (coupe != null) {
                                        val curSpec = coupe.manualBoundaries
                                        CoupeBoundaryInputRow(
                                            dirLabel = "North -",
                                            manualValue = curSpec.north,
                                            focusRequester = focusN,
                                            nextFocus = focusE,
                                            imeAction = ImeAction.Next,
                                            onValueChange = { onUpdateCoupeBoundary(coupe.letter, curSpec.copy(north = it)) }
                                        )
                                        CoupeBoundaryInputRow(
                                            dirLabel = "East  -",
                                            manualValue = curSpec.east,
                                            focusRequester = focusE,
                                            nextFocus = focusS,
                                            imeAction = ImeAction.Next,
                                            onValueChange = { onUpdateCoupeBoundary(coupe.letter, curSpec.copy(east = it)) }
                                        )
                                        CoupeBoundaryInputRow(
                                            dirLabel = "South -",
                                            manualValue = curSpec.south,
                                            focusRequester = focusS,
                                            nextFocus = focusW,
                                            imeAction = ImeAction.Next,
                                            onValueChange = { onUpdateCoupeBoundary(coupe.letter, curSpec.copy(south = it)) }
                                        )
                                        CoupeBoundaryInputRow(
                                            dirLabel = "West  -",
                                            manualValue = curSpec.west,
                                            focusRequester = focusW,
                                            nextFocus = null,
                                            imeAction = ImeAction.Done,
                                            onValueChange = { onUpdateCoupeBoundary(coupe.letter, curSpec.copy(west = it)) }
                                        )
                                    } else {
                                        SheetSurroundingsBlock(
                                            north = b.blockSurroundings.north.trim().ifBlank { "-" },
                                            east = b.blockSurroundings.east.trim().ifBlank { "-" },
                                            south = b.blockSurroundings.south.trim().ifBlank { "-" },
                                            west = b.blockSurroundings.west.trim().ifBlank { "-" }
                                        )
                                    }
                                }
                            }

                            DepotDistancesReadonlyTable(
                                depots = b.depotDistances,
                                onGoToSetup = onGoToSetup,
                                showEmptyPrompt = true
                            )
                            OfficerSignaturesAndSealBlock()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DepotDistancesReadonlyTable(
    depots: List<DepotDistanceEntry>,
    onGoToSetup: () -> Unit,
    showEmptyPrompt: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("ACCESS TO DEPOTS AND TRANSPORT DISTANCES", color = Color(0xFF0F172A), fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold)
        if (depots.isEmpty()) {
            if (showEmptyPrompt) {
                Surface(
                    color = Color(0xFFFFFBEB),
                    border = BorderStroke(1.dp, Color(0xFFD97706)),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("No Depots added yet. Add Regional / Out-of-Region Depots in Setup.", color = Color.Black, fontSize = 10.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = onGoToSetup) { Text("+ Add Depots", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        } else {
            val allRoadRows = listOf<Triple<String, (DepotDistanceEntry) -> String, String>>(
                Triple("Forest Road", { it.forestRoadKm }, ""),
                Triple("Gravel Road", { it.gravelRoadKm }, ""),
                Triple("Proposed Forest Road", { it.proposedForestRoadKm }, "*"),
                Triple("Main Road", { it.mainRoadKm }, "")
            )
            val visibleRoadRows = allRoadRows.filter { (_, sel, _) ->
                depots.any { d -> sel(d).trim().isNotEmpty() }
            }

            val depotLabels = depots.map { d ->
                if (d.depotName.endsWith("Depot", true) || d.depotName.contains("Complex", true)) {
                    d.depotName
                } else {
                    "${d.depotName} Depot"
                }
            }
            val depotWeights = depotLabels.map { lbl ->
                lbl.length.coerceIn(10, 26).toFloat() / 12f
            }
            val labelColWeight = if (depots.size <= 2) 1.35f else 1.5f
            val dataTotalWeight = depotWeights.sum().coerceAtLeast(1f)

            Column(modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF0F172A))) {
                Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    Box(
                        modifier = Modifier
                            .weight(labelColWeight)
                            .fillMaxHeight()
                            .defaultMinSize(minHeight = 24.dp)
                            .background(Color(0xFFE5E7EB))
                            .border(0.5.dp, Color(0xFF0F172A)),
                        contentAlignment = Alignment.Center
                    ) { Text("", fontSize = 9.5.sp) }
                    Box(
                        modifier = Modifier
                            .weight(dataTotalWeight)
                            .fillMaxHeight()
                            .defaultMinSize(minHeight = 24.dp)
                            .background(Color(0xFFE5E7EB))
                            .border(0.5.dp, Color(0xFF0F172A))
                            .padding(horizontal = 4.dp, vertical = 3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Name of the Depot",
                            color = Color(0xFF0F172A),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    Box(
                        modifier = Modifier
                            .weight(labelColWeight)
                            .fillMaxHeight()
                            .defaultMinSize(minHeight = 28.dp)
                            .border(0.5.dp, Color(0xFF0F172A))
                            .padding(horizontal = 5.dp, vertical = 4.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = "Name of Road",
                            color = Color(0xFF0F172A),
                            fontSize = 9.2.sp,
                            fontWeight = FontWeight.Bold,
                            softWrap = true
                        )
                    }
                    depots.forEachIndexed { idx, _ ->
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(depotWeights[idx])
                                .fillMaxHeight()
                                .defaultMinSize(minHeight = 28.dp)
                                .border(0.5.dp, Color(0xFF0F172A))
                                .padding(horizontal = 3.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = depotLabels[idx],
                                color = Color(0xFF0F172A),
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 10.sp,
                                softWrap = true,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                if (visibleRoadRows.isEmpty()) {
                    Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 26.dp)
                                .border(0.5.dp, Color(0xFF0F172A))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text("No road distances entered yet. Edit in Setup (Tab 03).", color = Color(0xFF475569), fontSize = 9.sp)
                        }
                    }
                } else {
                    visibleRoadRows.forEach { (rLabel, selector, suffix) ->
                        DepotReadonlyDistanceRow(rLabel, depots, labelColWeight, depotWeights, selector, suffix)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .background(Color(0xFFE5E7EB))
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(labelColWeight)
                                .fillMaxHeight()
                                .defaultMinSize(minHeight = 26.dp)
                                .border(0.5.dp, Color(0xFF0F172A))
                                .padding(horizontal = 5.dp, vertical = 4.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = "Total Distance",
                                color = Color(0xFF0F172A),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                softWrap = true
                            )
                        }
                        depots.forEachIndexed { idx, d ->
                            val tot = PlantationMappingEngine.totalDepotDistanceFormatted(d)
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(depotWeights[idx])
                                    .fillMaxHeight()
                                    .defaultMinSize(minHeight = 26.dp)
                                    .border(0.5.dp, Color(0xFF0F172A))
                                    .padding(horizontal = 2.dp, vertical = 4.dp)
                            ) {
                                if (tot.isNotEmpty()) {
                                    Text(
                                        text = tot,
                                        color = Color(0xFF0F172A),
                                        fontSize = 8.8.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        textAlign = TextAlign.Center,
                                        softWrap = true
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (visibleRoadRows.any { it.third == "*" }) {
                Text(
                    text = "*Note: Proposed Forest Road distance represents the access segment to the nearest main/gravel road intersection.",
                    color = Color(0xFF0F172A),
                    fontSize = 8.2.sp,
                    lineHeight = 10.sp
                )
            }
        }
    }
}

@Composable
private fun MapExportActionBar(
    hasBoundary: Boolean,
    onDownloadPdf: () -> Unit,
    onDownloadImage: () -> Unit,
    onShareWhatsApp: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Button(
            onClick = onDownloadPdf,
            enabled = hasBoundary,
            colors = ButtonDefaults.buttonColors(containerColor = DesignCardInner, contentColor = Color.White),
            border = BorderStroke(1.dp, EmeraldButton),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().tactilePress(enabled = hasBoundary).testTag("map_download_pdf_btn")
        ) {
            Icon(Icons.Default.Download, contentDescription = "Download Map PDF", modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("PDF", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Button(
            onClick = onDownloadImage,
            enabled = hasBoundary,
            colors = ButtonDefaults.buttonColors(containerColor = NavSkyBlue, contentColor = Color.White),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().tactilePress(enabled = hasBoundary).testTag("map_download_png_btn")
        ) {
            Icon(Icons.Default.Image, contentDescription = "Download Map Image", modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Image", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Button(
            onClick = onShareWhatsApp,
            enabled = hasBoundary,
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            modifier = Modifier.weight(1.15f).minimumInteractiveComponentSize().tactilePress(enabled = hasBoundary).testTag("map_whatsapp_share_btn")
        ) {
            Icon(Icons.Default.Share, contentDescription = "WhatsApp Share Map", modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("WhatsApp", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CoupeBoundaryInputRow(
    dirLabel: String,
    manualValue: String,
    focusRequester: FocusRequester,
    nextFocus: FocusRequester?,
    imeAction: ImeAction,
    onValueChange: (String) -> Unit
) {
    val bring = remember { BringIntoViewRequester() }
    val focusManager = LocalFocusManager.current
    fun triggerNext() {
        if (nextFocus != null) runCatching { nextFocus.requestFocus() }
        else focusManager.clearFocus()
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(dirLabel, color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(56.dp))
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .weight(1f)
                .height(30.dp)
                .background(if (manualValue.isEmpty()) Color(0xFFFFFBEB) else Color(0xFFF8FAFC))
                .border(1.dp, if (manualValue.isEmpty()) Color.Black else Color(0xFF94A3B8), RoundedCornerShape(3.dp))
                .padding(horizontal = 8.dp)
        ) {
            BasicTextField(
                value = manualValue,
                onValueChange = { raw -> onValueChange(capitalizeWordStarts(raw)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    keyboardType = KeyboardType.Text,
                    imeAction = imeAction
                ),
                keyboardActions = KeyboardActions(
                    onNext = { triggerNext() },
                    onDone = { triggerNext() }
                ),
                textStyle = TextStyle(color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .bringVisibleOnFocus(bring)
                    .onEnterAdvance(nextFocus = nextFocus, focusManager = focusManager) { triggerNext() }
            )
        }
    }
}

@Composable
private fun DepotReadonlyDistanceRow(
    roadLabel: String,
    depots: List<DepotDistanceEntry>,
    labelColWeight: Float,
    depotWeights: List<Float>,
    selector: (DepotDistanceEntry) -> String,
    suffix: String = ""
) {
    Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Box(
            modifier = Modifier
                .weight(labelColWeight)
                .fillMaxHeight()
                .defaultMinSize(minHeight = 25.dp)
                .border(0.5.dp, Color.Black)
                .padding(horizontal = 5.dp, vertical = 3.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = roadLabel,
                color = Color.Black,
                fontSize = 8.8.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 10.5.sp,
                softWrap = true
            )
        }
        depots.forEachIndexed { idx, d ->
            val v = selector(d).trim()
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(depotWeights[idx])
                    .fillMaxHeight()
                    .defaultMinSize(minHeight = 25.dp)
                    .border(0.5.dp, Color.Black)
                    .padding(horizontal = 2.dp, vertical = 3.dp)
            ) {
                if (v.isNotEmpty()) {
                    Text(
                        text = "$v Km$suffix",
                        color = Color.Black,
                        fontSize = 8.8.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        softWrap = true
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun MappingSetupSection(
    state: ForestryUiState,
    desiredCoupeInput: String,
    onDesiredCoupeChange: (String) -> Unit,
    onSplitIntoCoupes: () -> Unit,
    onUpdateBlockInfo: ((BlockInfo) -> BlockInfo) -> Unit,
    onAdjustCutAngle: (Double) -> Unit,
    onAdjustCutFraction: (Int, Double) -> Unit,
    onAddRegionalDepot: (String, String) -> Unit,
    onAddOutOfRegionDepot: (String) -> Unit,
    onAddCustomDepot: (String, String) -> Unit,
    onUpdateDepotDistance: (String, (DepotDistanceEntry) -> DepotDistanceEntry) -> Unit,
    onRemoveDepot: (String) -> Unit,
    onRecalcAllLorryDistances: () -> Unit,
    onOpenGoogleMapsLorry: (BoundaryCoord?, Double, Double) -> Unit
) {
    val b = state.blockInfo
    val origin = PlantationMappingEngine.getOriginForDepotDistance(b, b.coupes.firstOrNull())
    val focusManager = LocalFocusManager.current
    val coupeCountBring = remember { BringIntoViewRequester() }

    // 1. Subdivide Plantation into Equal-Area Coupes (Optional geometric split, or draw Coupes manually)
    Card(
        colors = CardDefaults.cardColors(containerColor = CardDarkSurface),
        border = BorderStroke(1.dp, CardDarkBorder),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("01. EQUAL-AREA COUPE SUBDIVISION (A, B, C...)", color = ForestMintBorder, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
            Text(
                "Divide an outer plantation boundary into equal-area Coupes, or draw custom Coupe polygons directly in the map tabs.",
                color = TextOnDarkSecondary,
                fontSize = 11.sp
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = desiredCoupeInput,
                    onValueChange = onDesiredCoupeChange,
                    label = { Text("No. of Coupes", color = TextOnDarkSecondary) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        onSplitIntoCoupes()
                        focusManager.clearFocus()
                    }),
                    colors = stcTextFieldColors(),
                    modifier = Modifier
                        .weight(0.9f)
                        .bringVisibleOnFocus(coupeCountBring)
                        .onEnterAdvance(focusManager = focusManager) {
                            onSplitIntoCoupes()
                            focusManager.clearFocus()
                        }
                        .testTag("coupe_count_input")
                )
                Button(
                    onClick = onSplitIntoCoupes,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1.4f).height(52.dp).testTag("split_coupes_btn")
                ) {
                    Icon(Icons.Default.AltRoute, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Divide Coupes", fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }

            if (b.coupes.size > 1) {
                Text("Adjust Coupe Cut Orientation (${b.coupeCutAngleOffsetDeg.roundToInt()}°)", color = AmberGoldBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Slider(
                    value = b.coupeCutAngleOffsetDeg.toFloat(),
                    onValueChange = { onAdjustCutAngle(it.toDouble()) },
                    valueRange = -90f..90f,
                    colors = SliderDefaults.colors(thumbColor = ForestMintBorder, activeTrackColor = EmeraldButton)
                )

                b.coupeCustomCutFractions.forEachIndexed { idx, frac ->
                    val labelLeft = ('A' + idx)
                    val labelRight = ('A' + idx + 1)
                    Text("Boundary $labelLeft / $labelRight Position (${(frac * 100).roundToInt()}%)", color = Color(0xFF7DD3FC), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Slider(
                        value = frac.toFloat(),
                        onValueChange = { onAdjustCutFraction(idx, it.toDouble()) },
                        valueRange = 0.05f..0.95f,
                        colors = SliderDefaults.colors(thumbColor = Color(0xFF38BDF8), activeTrackColor = NavSkyBlue)
                    )
                }
            }
        }
    }

    // 2. Manual Block Perimeter Surroundings (Shown on Plan Sheet N/E/S/W)
    val surrNFocus = remember { FocusRequester() }
    val surrEFocus = remember { FocusRequester() }
    val surrSFocus = remember { FocusRequester() }
    val surrWFocus = remember { FocusRequester() }

    Card(
        colors = CardDefaults.cardColors(containerColor = CardDarkSurface),
        border = BorderStroke(1.dp, CardDarkBorder),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("02. COMPARTMENT / COUPE SURROUNDINGS (N / E / S / W)", color = ForestMintBorder, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
            Text("Manually specify adjoining North, East, South, and West boundaries shown in the report.", color = TextOnDarkSecondary, fontSize = 10.5.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StcCapitalizedTextField(
                    value = b.blockSurroundings.north,
                    onValueChange = { v -> onUpdateBlockInfo { it.copy(blockSurroundings = it.blockSurroundings.copy(north = v)) } },
                    label = "North Boundary",
                    focusRequester = surrNFocus,
                    nextFocus = surrEFocus,
                    imeAction = ImeAction.Next,
                    modifier = Modifier.weight(1f)
                )
                StcCapitalizedTextField(
                    value = b.blockSurroundings.east,
                    onValueChange = { v -> onUpdateBlockInfo { it.copy(blockSurroundings = it.blockSurroundings.copy(east = v)) } },
                    label = "East Boundary",
                    focusRequester = surrEFocus,
                    nextFocus = surrSFocus,
                    imeAction = ImeAction.Next,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StcCapitalizedTextField(
                    value = b.blockSurroundings.south,
                    onValueChange = { v -> onUpdateBlockInfo { it.copy(blockSurroundings = it.blockSurroundings.copy(south = v)) } },
                    label = "South Boundary",
                    focusRequester = surrSFocus,
                    nextFocus = surrWFocus,
                    imeAction = ImeAction.Next,
                    modifier = Modifier.weight(1f)
                )
                StcCapitalizedTextField(
                    value = b.blockSurroundings.west,
                    onValueChange = { v -> onUpdateBlockInfo { it.copy(blockSurroundings = it.blockSurroundings.copy(west = v)) } },
                    label = "West Boundary",
                    focusRequester = surrWFocus,
                    imeAction = ImeAction.Done,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    // 3. Depots & Non-Highway Lorry Distance Matrix
    var regionalDepotName by remember { mutableStateOf("") }
    var regionalMainKm by remember { mutableStateOf("") }
    var outMenuExpanded by remember { mutableStateOf(false) }
    var selectedOutDepot by remember { mutableStateOf(PlantationMappingEngine.OUT_OF_REGION_DEPOTS.first().name) }
    var extraDepotName by remember { mutableStateOf("") }
    var extraMainKm by remember { mutableStateOf("") }

    val regNameFocus = remember { FocusRequester() }
    val regKmFocus = remember { FocusRequester() }
    val regKmBring = remember { BringIntoViewRequester() }
    val extNameFocus = remember { FocusRequester() }
    val extKmFocus = remember { FocusRequester() }
    val extKmBring = remember { BringIntoViewRequester() }

    Card(
        colors = CardDefaults.cardColors(containerColor = CardDarkSurface),
        border = BorderStroke(1.dp, CardDarkBorder),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("03. DEPOTS & NON-HIGHWAY LORRY DISTANCES", color = ForestMintBorder, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                    Text("Forest/Gravel/Proposed km auto-sync across all depots in this block", color = TextOnDarkSecondary, fontSize = 10.sp)
                }
                FilledTonalButton(
                    onClick = onRecalcAllLorryDistances,
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = NavSkyBlue, contentColor = Color.White)
                ) {
                    Icon(Icons.Default.LocalShipping, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Calc Lorry Km", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            Text("Regional Depot (Manual)", color = AmberGoldBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                StcCapitalizedTextField(
                    value = regionalDepotName,
                    onValueChange = { regionalDepotName = it },
                    label = "Regional Depot Name",
                    focusRequester = regNameFocus,
                    nextFocus = regKmFocus,
                    imeAction = ImeAction.Next,
                    modifier = Modifier.weight(1.3f).testTag("regional_depot_name_input")
                )
                OutlinedTextField(
                    value = regionalMainKm,
                    onValueChange = { regionalMainKm = sanitizeDecimalText(it).take(6) },
                    label = { Text("Main km", color = TextOnDarkSecondary) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (regionalDepotName.isNotBlank()) {
                                onAddRegionalDepot(regionalDepotName.trim(), regionalMainKm.trim())
                                regionalDepotName = ""
                                regionalMainKm = ""
                            }
                            focusManager.clearFocus()
                        }
                    ),
                    colors = stcTextFieldColors(),
                    modifier = Modifier
                        .weight(0.7f)
                        .focusRequester(regKmFocus)
                        .bringVisibleOnFocus(regKmBring)
                        .onEnterAdvance(focusManager = focusManager) {
                            if (regionalDepotName.isNotBlank()) {
                                onAddRegionalDepot(regionalDepotName.trim(), regionalMainKm.trim())
                                regionalDepotName = ""
                                regionalMainKm = ""
                            }
                            focusManager.clearFocus()
                        }
                )
                Button(
                    onClick = {
                        if (regionalDepotName.isNotBlank()) {
                            onAddRegionalDepot(regionalDepotName.trim(), regionalMainKm.trim())
                            regionalDepotName = ""
                            regionalMainKm = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White),
                    modifier = Modifier.height(50.dp)
                ) { Text("Add", fontWeight = FontWeight.Bold) }
            }

            Text("Out-of-Region Depots (Combo Box)", color = Color(0xFF7DD3FC), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                ExposedDropdownMenuBox(
                    expanded = outMenuExpanded,
                    onExpandedChange = { outMenuExpanded = !outMenuExpanded },
                    modifier = Modifier.weight(1.4f)
                ) {
                    OutlinedTextField(
                        value = selectedOutDepot,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Select Depot", color = TextOnDarkSecondary) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = outMenuExpanded) },
                        colors = stcTextFieldColors(),
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = outMenuExpanded,
                        onDismissRequest = { outMenuExpanded = false }
                    ) {
                        PlantationMappingEngine.OUT_OF_REGION_DEPOTS.forEach { dep ->
                            DropdownMenuItem(
                                text = { Text(dep.name) },
                                onClick = {
                                    selectedOutDepot = dep.name
                                    outMenuExpanded = false
                                }
                            )
                        }
                    }
                }
                Button(
                    onClick = { onAddOutOfRegionDepot(selectedOutDepot) },
                    colors = ButtonDefaults.buttonColors(containerColor = NavSkyBlue, contentColor = Color.White),
                    modifier = Modifier.height(50.dp).testTag("add_out_depot_btn")
                ) { Text("+ Add", fontWeight = FontWeight.Bold) }
            }

            Text("Additional Custom Depot (if any)", color = TextOnDarkSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                StcCapitalizedTextField(
                    value = extraDepotName,
                    onValueChange = { extraDepotName = it },
                    label = "Extra Depot Name",
                    focusRequester = extNameFocus,
                    nextFocus = extKmFocus,
                    imeAction = ImeAction.Next,
                    modifier = Modifier.weight(1.3f)
                )
                OutlinedTextField(
                    value = extraMainKm,
                    onValueChange = { extraMainKm = sanitizeDecimalText(it).take(6) },
                    label = { Text("Main km", color = TextOnDarkSecondary) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (extraDepotName.isNotBlank()) {
                                onAddCustomDepot(extraDepotName.trim(), extraMainKm.trim())
                                extraDepotName = ""
                                extraMainKm = ""
                            }
                            focusManager.clearFocus()
                        }
                    ),
                    colors = stcTextFieldColors(),
                    modifier = Modifier
                        .weight(0.7f)
                        .focusRequester(extKmFocus)
                        .bringVisibleOnFocus(extKmBring)
                        .onEnterAdvance(focusManager = focusManager) {
                            if (extraDepotName.isNotBlank()) {
                                onAddCustomDepot(extraDepotName.trim(), extraMainKm.trim())
                                extraDepotName = ""
                                extraMainKm = ""
                            }
                            focusManager.clearFocus()
                        }
                )
                Button(
                    onClick = {
                        if (extraDepotName.isNotBlank()) {
                            onAddCustomDepot(extraDepotName.trim(), extraMainKm.trim())
                            extraDepotName = ""
                            extraMainKm = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DesignCardInner, contentColor = Color.White),
                    border = BorderStroke(1.dp, EmeraldButton),
                    modifier = Modifier.height(50.dp)
                ) { Text("Add", fontWeight = FontWeight.Bold) }
            }

            b.depotDistances.forEach { d ->
                val f1 = remember { FocusRequester() }
                val f2 = remember { FocusRequester() }
                val f3 = remember { FocusRequester() }
                val f4 = remember { FocusRequester() }
                Surface(color = FieldDarkSurface, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, CardDarkBorder)) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(d.depotName + if (d.isRegional) " (Regional)" else " (Depot)", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                                Text(d.routeNote, color = Color(0xFF7DD3FC), fontSize = 10.sp)
                            }
                            if (d.lat != null && d.lng != null) {
                                TextButton(onClick = { onOpenGoogleMapsLorry(origin, d.lat, d.lng) }) {
                                    Icon(Icons.Default.Directions, contentDescription = null, tint = ForestMintBorder, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("No-Hwy Map", fontSize = 10.sp, color = ForestMintBorder, fontWeight = FontWeight.Bold)
                                }
                            }
                            IconButton(onClick = { onRemoveDepot(d.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove depot", tint = AlertRed, modifier = Modifier.size(18.dp))
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MiniKmField("Forest (km)", d.forestRoadKm, f1, f2, ImeAction.Next, Modifier.weight(1f)) { v ->
                                onUpdateDepotDistance(d.id) { it.copy(forestRoadKm = v) }
                            }
                            MiniKmField("Gravel (km)", d.gravelRoadKm, f2, f3, ImeAction.Next, Modifier.weight(1f)) { v ->
                                onUpdateDepotDistance(d.id) { it.copy(gravelRoadKm = v) }
                            }
                            MiniKmField("Prop. (km)", d.proposedForestRoadKm, f3, f4, ImeAction.Next, Modifier.weight(1f)) { v ->
                                onUpdateDepotDistance(d.id) { it.copy(proposedForestRoadKm = v) }
                            }
                            MiniKmField("Main (km)", d.mainRoadKm, f4, null, ImeAction.Done, Modifier.weight(1f)) { v ->
                                onUpdateDepotDistance(d.id) { it.copy(mainRoadKm = v) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MiniKmField(
    label: String,
    value: String,
    focusRequester: FocusRequester,
    nextFocus: FocusRequester?,
    imeAction: ImeAction,
    modifier: Modifier = Modifier,
    onChange: (String) -> Unit
) {
    val bring = remember { BringIntoViewRequester() }
    val focusManager = LocalFocusManager.current
    fun triggerNext() {
        if (nextFocus != null) runCatching { nextFocus.requestFocus() }
        else focusManager.moveFocus(FocusDirection.Down)
    }

    OutlinedTextField(
        value = value,
        onValueChange = { raw -> onChange(sanitizeDecimalText(raw).take(6)) },
        label = { Text(label, fontSize = 9.sp, maxLines = 1, color = TextOnDarkSecondary) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = imeAction),
        keyboardActions = KeyboardActions(
            onNext = { triggerNext() },
            onDone = { triggerNext() }
        ),
        colors = stcTextFieldColors(),
        modifier = modifier
            .focusRequester(focusRequester)
            .bringVisibleOnFocus(bring)
            .onEnterAdvance(nextFocus = nextFocus, focusManager = focusManager) { triggerNext() }
    )
}
