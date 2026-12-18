package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.*
import com.example.domain.ForestryMath
import com.example.ui.components.ForestryModals
import com.example.ui.components.FullScreenCompassOverlay
import com.example.ui.screens.*
import com.example.ui.theme.*
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ForestryApp(
    viewModel: ForestryViewModel = viewModel()
) {
    var showSplash by remember { mutableStateOf(true) }
    var splashReplayCount by remember { mutableIntStateOf(0) }
    var wasBackgrounded by remember { mutableStateOf(false) }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showNewSurveyConfirm by remember { mutableStateOf(false) }

    // Re-show Splash Screen every time user leaves the app and returns without altering any state/data
    DisposableEffect(lifecycleOwner, context) {
        val activity = context as? Activity
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (activity?.isChangingConfigurations != true) {
                        wasBackgrounded = true
                    }
                }
                Lifecycle.Event.ON_START -> {
                    if (wasBackgrounded) {
                        wasBackgrounded = false
                        splashReplayCount++
                        showSplash = true
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val fullBackupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) viewModel.exportFullWorkspaceBackupToUri(uri)
    }
    val singleSurveyExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) viewModel.exportSurveyJsonToUri(uri)
    }
    val backupImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importSurveyJsonFromUri(uri)
    }

    // Location permission launcher
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        viewModel.onLocationPermissionResult(granted)
    }

    fun checkAndRequestLocation() {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (fine || coarse) {
            viewModel.onLocationPermissionResult(true)
        } else {
            locationPermissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    // Check initial location permission once
    LaunchedEffect(Unit) {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        viewModel.onLocationPermissionResult(fine || coarse)
    }

    // Auto-capture plot GPS when switching to Plot Data Entry
    LaunchedEffect(state.activeDestination, state.surveyStep, state.currentPlotIdx) {
        if (state.activeDestination == MainDestination.DATA_ENTRY && state.surveyStep == SurveyStep.PLOTS) {
            viewModel.autoCapturePlotGpsIfNeeded(state.currentPlotIdx)
        }
    }

    // Snackbar messages
    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.dismissSnackbar()
    }

    // Back button handling for sub-screens / steps / full-screen compass
    BackHandler(
        enabled = !showSplash && (
            state.fullCompassTargetPlotNo != null ||
                state.activeModal != null ||
                state.activeDestination != MainDestination.DATA_ENTRY ||
                state.surveyStep != SurveyStep.TOPICS
            )
    ) {
        when {
            state.fullCompassTargetPlotNo != null -> viewModel.closeFullScreenCompass(returnToNavModal = true)
            state.activeModal != null -> viewModel.closeModal()
            state.activeDestination != MainDestination.DATA_ENTRY -> viewModel.navigateToDestination(MainDestination.DATA_ENTRY)
            state.surveyStep == SurveyStep.PLOTS -> viewModel.switchSurveyStep(SurveyStep.MENU)
            state.surveyStep == SurveyStep.BOUNDARY_MAP -> viewModel.switchSurveyStep(SurveyStep.MENU)
            state.surveyStep == SurveyStep.MAPPING -> viewModel.switchSurveyStep(SurveyStep.MENU)
            state.surveyStep == SurveyStep.MENU -> viewModel.switchSurveyStep(SurveyStep.TOPICS)
        }
    }

    val missingCount = remember(state.blockInfo, state.plots) {
        ForestryMath.getMissingItems(state.blockInfo, state.plots).size
    }
    val totalPdfPages = remember(state.blockInfo, state.plots) {
        ForestryMath.getTotalPdfPageCount(state.blockInfo, state.plots)
    }

    // Role-filtered destinations: Coupe Officer is strictly restricted from ARM_ADMIN interface
    val visibleDestinations = remember(state.activeRole) {
        if (state.activeRole.canAccessArm) {
            listOf(MainDestination.DATA_ENTRY, MainDestination.A4_REPORT, MainDestination.ARM_ADMIN)
        } else {
            listOf(MainDestination.DATA_ENTRY, MainDestination.A4_REPORT)
        }
    }

    val density = LocalDensity.current
    val imeVisible = WindowInsets.ime.getBottom(density) > 0

    // Scroll-to-collapse state for the top header bar (collapses smoothly on downward scroll or IME open)
    var headerHeightPx by remember { mutableFloatStateOf(0f) }
    var headerOffsetPx by remember { mutableFloatStateOf(0f) }

    // Re-expand header briefly when navigating to a different top-level tab/step (while IME is closed)
    LaunchedEffect(state.activeDestination, state.surveyStep) {
        if (!imeVisible) {
            headerOffsetPx = 0f
        }
    }

    val scrollVisibleFraction = if (headerHeightPx > 0f) {
        ((headerHeightPx + headerOffsetPx) / headerHeightPx).coerceIn(0f, 1f)
    } else 1f
    val targetVisibleFraction = if (imeVisible) 0f else scrollVisibleFraction
    val animatedHeaderFraction by animateFloatAsState(
        targetValue = targetVisibleFraction,
        animationSpec = tween(durationMillis = if (imeVisible) 150 else 80),
        label = "header_collapse_fraction"
    )

    val headerNestedScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (headerHeightPx <= 0f || imeVisible) return Offset.Zero
                val dy = available.y
                if (dy < 0f && headerOffsetPx > -headerHeightPx) {
                    val prev = headerOffsetPx
                    headerOffsetPx = (headerOffsetPx + dy).coerceIn(-headerHeightPx, 0f)
                    return Offset(0f, headerOffsetPx - prev)
                }
                if (dy > 0f && headerOffsetPx < 0f) {
                    val prev = headerOffsetPx
                    headerOffsetPx = (headerOffsetPx + dy).coerceIn(-headerHeightPx, 0f)
                    return Offset(0f, headerOffsetPx - prev)
                }
                return Offset.Zero
            }
        }
    }

    val fullCompassTargetPlot = remember(state.fullCompassTargetPlotNo, state.blockInfo.plannedPlots) {
        state.fullCompassTargetPlotNo?.let { pNo ->
            state.blockInfo.plannedPlots.find { it.plotNo == pNo }
        }
    }
    val isFullCompassActive = state.fullCompassTargetPlotNo != null && fullCompassTargetPlot != null
    val compassRevealFraction by animateFloatAsState(
        targetValue = if (isFullCompassActive) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (isFullCompassActive) 2000 else 320,
            easing = FastOutSlowInEasing
        ),
        label = "full_compass_reveal_2s"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 640.dp

        Scaffold(
            modifier = if (compassRevealFraction > 0.01f) {
                Modifier.blur((16f * compassRevealFraction).dp)
            } else {
                Modifier
            },
            containerColor = MidnightNavyBg,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
            bottomBar = {
                // Hide bottom bar while IME soft keyboard is open so focused inputs never get covered
                if (!isWideScreen && !imeVisible) {
                    Column(modifier = Modifier.background(MidnightHeaderBg)) {
                        HorizontalDivider(color = CardDarkBorder, thickness = 1.dp)
                        NavigationBar(
                            containerColor = MidnightHeaderBg,
                            contentColor = TextOnDarkPrimary,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            visibleDestinations.forEach { dest ->
                                val selected = state.activeDestination == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.navigateToDestination(dest) },
                                    icon = {
                                        Icon(
                                            imageVector = when (dest) {
                                                MainDestination.DATA_ENTRY -> Icons.Default.EditNote
                                                MainDestination.A4_REPORT -> Icons.Default.Description
                                                MainDestination.ARM_ADMIN -> Icons.Default.AdminPanelSettings
                                            },
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = dest.label,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    alwaysShowLabel = true,
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Color.White,
                                        selectedTextColor = ForestMintBorder,
                                        indicatorColor = EmeraldButton,
                                        unselectedIconColor = TextOnDarkSecondary,
                                        unselectedTextColor = TextOnDarkSecondary
                                    )
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // Dedicated slim status-bar strip so content never overlaps system status icons
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MidnightHeaderBg)
                        .windowInsetsTopHeight(WindowInsets.statusBars)
                )

                // Collapsible compact top header (shrinks smoothly to 0dp on scroll-down or IME open)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clipToBounds()
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            headerHeightPx = placeable.height.toFloat()
                            val visibleH = (placeable.height * animatedHeaderFraction).roundToInt().coerceIn(0, placeable.height)
                            layout(placeable.width, visibleH) {
                                placeable.placeRelative(0, visibleH - placeable.height)
                            }
                        }
                ) {
                    StcTopHeader(
                        state = state,
                        missingCount = missingCount,
                        totalPdfPages = totalPdfPages,
                        onOpenValidation = { viewModel.openModal(ActiveModal.VALIDATION) },
                        onOpenOfficers = { viewModel.openModal(ActiveModal.OFFICERS) },
                        onOpenRoleSwitch = { viewModel.openModal(ActiveModal.ROLE_SWITCH) },
                        onOpenSavedInventories = { viewModel.openModal(ActiveModal.SAVED_INVENTORIES) },
                        onShareWhatsApp = { viewModel.sharePdfWhatsApp() },
                        onDownloadPdf = { viewModel.downloadPdf() },
                        onPrint = { viewModel.printReport() },
                        onNewSurvey = { showNewSurveyConfirm = true }
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .nestedScroll(headerNestedScroll)
                ) {
                    if (isWideScreen) {
                        NavigationRail(
                            containerColor = MidnightHeaderBg,
                            contentColor = TextOnDarkPrimary
                        ) {
                            Spacer(Modifier.height(12.dp))
                            visibleDestinations.forEach { dest ->
                                val selected = state.activeDestination == dest
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.navigateToDestination(dest) },
                                    icon = {
                                        Icon(
                                            imageVector = when (dest) {
                                                MainDestination.DATA_ENTRY -> Icons.Default.EditNote
                                                MainDestination.A4_REPORT -> Icons.Default.Description
                                                MainDestination.ARM_ADMIN -> Icons.Default.AdminPanelSettings
                                            },
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = dest.label,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            maxLines = 1
                                        )
                                    },
                                    alwaysShowLabel = true,
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = Color.White,
                                        selectedTextColor = ForestMintBorder,
                                        indicatorColor = EmeraldButton,
                                        unselectedIconColor = TextOnDarkSecondary,
                                        unselectedTextColor = TextOnDarkSecondary
                                    )
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        when (state.activeDestination) {
                            MainDestination.DATA_ENTRY -> {
                                when (state.surveyStep) {
                                    SurveyStep.TOPICS -> TopicsScreen(
                                        state = state,
                                        onUpdateBlockInfo = viewModel::updateBlockInfo,
                                        onUpdateSignature = viewModel::updateSignature,
                                        onToggleStratification = viewModel::toggleStratification,
                                        onUpdateStratum = viewModel::updateStratum,
                                        onAddStratum = viewModel::addStratum,
                                        onRemoveStratum = viewModel::removeStratum,
                                        onGoToStep = viewModel::switchSurveyStep,
                                        onOpenRoleSwitch = { viewModel.openModal(ActiveModal.ROLE_SWITCH) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    SurveyStep.MENU -> TileMenuScreen(
                                        onOpenBoundaryMap = { viewModel.switchSurveyStep(SurveyStep.BOUNDARY_MAP) },
                                        onOpenPlotEntry = { viewModel.switchSurveyStep(SurveyStep.PLOTS) },
                                        onOpenMapping = { viewModel.switchSurveyStep(SurveyStep.MAPPING) },
                                        onOpenA4Report = { viewModel.navigateToDestination(MainDestination.A4_REPORT) },
                                        onOpenRoleSecurity = { viewModel.openModal(ActiveModal.ROLE_SWITCH) },
                                        onBackToTopics = { viewModel.switchSurveyStep(SurveyStep.TOPICS) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    SurveyStep.BOUNDARY_MAP -> BoundaryMapScreen(
                                        state = state,
                                        onSwitchMode = viewModel::switchBoundaryMode,
                                        onBoundaryTextChange = viewModel::onBoundaryTextChanged,
                                        onApplyAndFit = viewModel::applyAndFitBoundary,
                                        onLoadDemo = viewModel::loadDemoBoundary,
                                        onImportBoundaryFile = viewModel::importBoundaryFileFromUri,
                                        onClearBoundary = viewModel::clearBoundary,
                                        onAddManualPoint = viewModel::addManualBoundaryPoint,
                                        onRemoveVertex = viewModel::removeBoundaryVertex,
                                        onCaptureGpsVertex = viewModel::captureLiveGpsBoundaryVertex,
                                        onSyncAreaToExtent = viewModel::syncBoundaryAreaToExtent,
                                        onFinishBoundaryPrompt = viewModel::finishBoundaryAndPromptPlots,
                                        onSetUserStartGps = { viewModel.setUserStartFromGps(false) },
                                        onSetUserStartManual = viewModel::setUserStartFromManualEpsg,
                                        onToggleLiveTrack = viewModel::toggleLiveNavTracking,
                                        onUpdatePlotCount = viewModel::updateDesiredPlotCount,
                                        onUpdateStartPlotNo = viewModel::updateRouteStartPlotNo,
                                        onGenerateRoute = { viewModel.generateBoundaryPlotsAndRoute() },
                                        onSelectMapPlot = viewModel::selectMapPlot,
                                        onStepNav = viewModel::stepNavigation,
                                        onSetMapLayer = viewModel::setMapLayer,
                                        onAdjustZoom = viewModel::adjustMapZoom,
                                        onZoomAt = viewModel::zoomMapAt,
                                        onPanMap = viewModel::panMap,
                                        onUsePlotInSurvey = viewModel::useMapPlotInSurvey,
                                        onRequestLocationPermission = ::checkAndRequestLocation,
                                        onBackToMenu = { viewModel.switchSurveyStep(SurveyStep.MENU) },
                                        onNextToPlots = { viewModel.switchSurveyStep(SurveyStep.PLOTS) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    SurveyStep.MAPPING -> PlantationMappingScreen(
                                        state = state,
                                        onUpdateBlockInfo = viewModel::updateBlockInfo,
                                        onSelectEcologicalZone = viewModel::setEcologicalZone,
                                        onSelectMapTool = viewModel::setActiveMapTool,
                                        onToggleMapSnap = viewModel::toggleMapSnap,
                                        onUndoMap = viewModel::undoMapEdit,
                                        onRedoMap = viewModel::redoMapEdit,
                                        onCanvasTap = viewModel::onMapCanvasTap,
                                        onBeginDragUndo = viewModel::beginMapUndoSnapshot,
                                        onDragFeatureVertex = viewModel::moveMapFeatureVertexOrPoint,
                                        onZoomMapEditorAt = viewModel::zoomMapEditorAt,
                                        onPanMapEditor = viewModel::panMapEditor,
                                        onResetMapEditorViewport = viewModel::resetMapEditorViewport,
                                        onUndoSketchPt = viewModel::undoLastSketchPoint,
                                        onCancelSketch = viewModel::cancelActiveSketch,
                                        onFinishSketch = viewModel::finishActiveSketch,
                                        onSelectMapItem = viewModel::selectMapItem,
                                        onRenameMapItem = viewModel::renameMapItem,
                                        onToggleMapItemVisibility = viewModel::toggleMapItemVisibility,
                                        onDeleteMapItem = viewModel::deleteMapItem,
                                        onClearAllManualFeatures = viewModel::clearAllManualMapFeatures,
                                        onSplitIntoCoupes = viewModel::splitPlantationIntoCoupes,
                                        onAdjustCutAngle = viewModel::adjustCoupeCutAngle,
                                        onAdjustCutFraction = viewModel::adjustCoupeCutFraction,
                                        onUpdateCoupeBoundary = viewModel::updateCoupeManualBoundaries,
                                        onAddRegionalDepot = viewModel::addRegionalDepot,
                                        onAddOutOfRegionDepot = viewModel::addOutOfRegionDepot,
                                        onAddCustomDepot = viewModel::addCustomDepot,
                                        onUpdateDepotDistance = viewModel::updateDepotDistance,
                                        onRemoveDepot = viewModel::removeDepotDistance,
                                        onRecalcAllLorryDistances = viewModel::recalculateAllDepotLorryDistances,
                                        onDownloadMapPdf = viewModel::downloadMappingPdf,
                                        onDownloadMapImage = viewModel::downloadMappingImage,
                                        onShareMapWhatsApp = viewModel::shareMappingWhatsApp,
                                        onOpenBoundaryMap = { viewModel.switchSurveyStep(SurveyStep.BOUNDARY_MAP) },
                                        onBackToMenu = { viewModel.switchSurveyStep(SurveyStep.MENU) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    SurveyStep.PLOTS -> PlotEntryScreen(
                                        state = state,
                                        onSelectPlot = viewModel::selectPlot,
                                        onAddPlot = viewModel::addPlot,
                                        onNextOrCreatePlot = viewModel::goToNextOrCreatePlot,
                                        onRemovePlot = viewModel::removeCurrentPlot,
                                        onToggleNillPlot = viewModel::toggleNillPlot,
                                        onAddMoreTrees = viewModel::addMoreTreesSheet,
                                        onUpdatePlotMeta = viewModel::updatePlotMeta,
                                        onUpdatePinusSlope = viewModel::updatePinusSlopeInput,
                                        onCaptureLiveGps = { idx -> viewModel.captureLiveGpsForPlot(idx, false) },
                                        onToggleWgsConverter = viewModel::toggleWgsConverter,
                                        onConvertManualWgs84 = viewModel::convertManualWgs84ForPlot,
                                        onSetTreeViewMode = viewModel::setTreeViewMode,
                                        onUpdateTreeValue = viewModel::updateTreeValue,
                                        onUpdateNormalGirth = viewModel::updateTreeNormalGirth,
                                        onSetActiveCursor = viewModel::setActiveCursor,
                                        onMoveCursor = viewModel::moveCursor,
                                        onToggleTreeExtra = viewModel::toggleTreeExtra,
                                        onOpenFinishModal = { viewModel.openModal(ActiveModal.FINISH_SURVEY) },
                                        onOpenNearestNav = viewModel::openNearestPlotNavigation,
                                        onRequestLocationPermission = ::checkAndRequestLocation,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            MainDestination.A4_REPORT -> ReportPreviewScreen(
                                state = state,
                                onDownloadPdf = viewModel::downloadPdf,
                                onShareWhatsApp = viewModel::sharePdfWhatsApp,
                                onPrint = viewModel::printReport,
                                modifier = Modifier.weight(1f)
                            )

                            MainDestination.ARM_ADMIN -> RestrictedArmAdminScreen(
                                state = state,
                                onUpdateSignature = viewModel::updateSignature,
                                onToggleAdminAuditLock = viewModel::toggleAdminAuditLock,
                                onOpenRoleSwitch = { viewModel.openModal(ActiveModal.ROLE_SWITCH) },
                                onReturnToDataEntry = { viewModel.navigateToDestination(MainDestination.DATA_ENTRY) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        if ((isFullCompassActive || compassRevealFraction > 0.02f) && fullCompassTargetPlot != null) {
            FullScreenCompassOverlay(
                state = state,
                targetPlot = fullCompassTargetPlot,
                revealProgress = compassRevealFraction,
                onClose = { viewModel.closeFullScreenCompass(returnToNavModal = true) },
                onConfirmArrived = viewModel::confirmFullCompassArrival,
                onRequestLocationPermission = ::checkAndRequestLocation,
                onAdjustManualAzimuth = viewModel::adjustManualCompassAzimuth
            )
        }
    }

    ForestryModals(
        state = state,
        onDismiss = viewModel::closeModal,
        onUpdateSignature = viewModel::updateSignature,
        onJumpToIssue = { issue ->
            viewModel.closeModal()
            viewModel.switchSurveyStep(issue.step)
            viewModel.selectPlot(issue.plotIdx)
        },
        onConfirmFinish = {
            viewModel.closeModal()
            viewModel.navigateToDestination(MainDestination.A4_REPORT)
        },
        onGenerateBoundaryPlots = { count -> viewModel.generateBoundaryPlotsAndRoute(count) },
        onCaptureUserStartGps = {
            checkAndRequestLocation()
            viewModel.setUserStartFromGps(false)
        },
        onSwitchRole = viewModel::switchOfficerRole,
        onSetMapLayer = viewModel::setMapLayer,
        onAdjustMapZoom = viewModel::adjustMapZoom,
        onZoomMapAt = viewModel::zoomMapAt,
        onPanMap = viewModel::panMap,
        onUsePlotInSurvey = viewModel::useMapPlotInSurvey,
        onGoToBoundaryMap = { viewModel.switchSurveyStep(SurveyStep.BOUNDARY_MAP) },
        onOpenFullCompass = { plotNo ->
            if (!state.hasLocationPermission) checkAndRequestLocation()
            viewModel.openFullScreenCompass(plotNo)
        },
        onSaveCurrentInventoryNow = viewModel::saveCurrentInventoryNow,
        onLoadSavedInventory = viewModel::loadSavedInventory,
        onDeleteSavedInventory = viewModel::deleteSavedInventory,
        onExportFullBackupForPc = {
            val ds = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date())
            fullBackupExportLauncher.launch("STC_Forestry_Windows_Backup_$ds.json")
        },
        onExportSingleSurvey = {
            val ds = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date())
            val pClean = state.blockInfo.plantation.trim().replace(Regex("[^a-zA-Z0-9_-]+"), "_").trim('_')
            val name = (pClean.ifBlank { "Forest_Survey" }) + "_$ds.json"
            singleSurveyExportLauncher.launch(name)
        },
        onImportBackupOrSurvey = {
            backupImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
        }
    )

    if (showNewSurveyConfirm) {
        AlertDialog(
            onDismissRequest = { showNewSurveyConfirm = false },
            title = { Text("Start New Empty Survey?") },
            text = { Text("This clears the current workspace for a new survey. Named plantation inventories remain permanently saved.") },
            dismissButton = {
                TextButton(onClick = { showNewSurveyConfirm = false }) { Text("Cancel") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNewSurveyConfirm = false
                        viewModel.resetSurvey()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertRed)
                ) { Text("Reset Survey") }
            }
        )
    }

        if (showSplash) {
            SplashScreen(
                replayKey = splashReplayCount,
                onFinished = { showSplash = false }
            )
        }
    }
}

@Composable
private fun StcTopHeader(
    state: ForestryUiState,
    missingCount: Int,
    totalPdfPages: Int,
    onOpenValidation: () -> Unit,
    onOpenOfficers: () -> Unit,
    onOpenRoleSwitch: () -> Unit,
    onOpenSavedInventories: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onDownloadPdf: () -> Unit,
    onPrint: () -> Unit,
    onNewSurvey: () -> Unit
) {
    Surface(color = MidnightHeaderBg, shadowElevation = 3.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.stc_forestry_logo_1796593087677),
                        contentDescription = "STC Forestry Logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, EmeraldButton, CircleShape)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "State Timber Corp.",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${state.blockInfo.plantation.ifBlank { "No Plantation" }} • ${state.blockInfo.extentHa} ha",
                            color = TextOnDarkSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.width(6.dp))

                // Active English Designation Chip + compact New Survey reset action
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = if (state.activeRole == OfficerRole.COUPE_OFFICER) FieldDarkSurface else DesignCardInner,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, if (state.activeRole == OfficerRole.COUPE_OFFICER) CardDarkBorder else EmeraldButton),
                        modifier = Modifier
                            .clickable { onOpenRoleSwitch() }
                            .testTag("active_role_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (state.activeRole == OfficerRole.COUPE_OFFICER) Icons.Default.Badge else Icons.Default.VerifiedUser,
                                contentDescription = "Officer Role",
                                tint = ForestMintBorder,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = state.activeRole.designation,
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 165.dp)
                            )
                        }
                    }

                    Surface(
                        color = FieldDarkSurface,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, ForestMintBorder),
                        modifier = Modifier
                            .clickable { onOpenSavedInventories() }
                            .testTag("header_saved_inventories_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderSpecial,
                                contentDescription = "Saved Inventories",
                                tint = ForestMintBorder,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "${state.savedInventories.size}",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Surface(
                        color = FieldDarkSurface,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, CardDarkBorder),
                        modifier = Modifier
                            .clickable { onNewSurvey() }
                            .testTag("header_new_survey_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.RestartAlt,
                                contentDescription = "New Survey",
                                tint = TextOnDarkSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            // 5 Unified-Color Action Tabs fitting neatly inside any device screen width
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val unifiedBg = DesignCardInner
                val unifiedFg = Color.White
                val unifiedBorder = EmeraldButton

                ToolbarChip(
                    text = if (missingCount > 0) "$missingCount Missing" else "Data OK",
                    bg = unifiedBg,
                    fg = unifiedFg,
                    borderColor = unifiedBorder,
                    onClick = onOpenValidation,
                    modifier = Modifier.weight(1f).testTag("tab_validation")
                )
                ToolbarChip(
                    text = "Officers",
                    bg = unifiedBg,
                    fg = unifiedFg,
                    borderColor = unifiedBorder,
                    onClick = onOpenOfficers,
                    modifier = Modifier.weight(1f).testTag("tab_officers")
                )
                ToolbarChip(
                    text = "PDF (${totalPdfPages}p)",
                    bg = unifiedBg,
                    fg = unifiedFg,
                    borderColor = unifiedBorder,
                    onClick = onDownloadPdf,
                    modifier = Modifier.weight(1f).testTag("tab_pdf")
                )
                ToolbarChip(
                    text = "WhatsApp",
                    bg = unifiedBg,
                    fg = unifiedFg,
                    borderColor = unifiedBorder,
                    onClick = onShareWhatsApp,
                    modifier = Modifier.weight(1f).testTag("tab_whatsapp")
                )
                ToolbarChip(
                    text = "Print",
                    bg = unifiedBg,
                    fg = unifiedFg,
                    borderColor = unifiedBorder,
                    onClick = onPrint,
                    modifier = Modifier.weight(1f).testTag("tab_print")
                )
            }
        }
    }
}

@Composable
private fun ToolbarChip(
    text: String,
    bg: Color,
    fg: Color,
    borderColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(7.dp),
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.85f)),
        modifier = modifier
            .height(32.dp)
            .clickable { onClick() }
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(horizontal = 2.dp)) {
            Text(
                text = text,
                color = fg,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

