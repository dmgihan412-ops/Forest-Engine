package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.domain.ForestryMath
import com.example.ui.ForestryUiState
import com.example.ui.components.StcCapitalizedTextField
import com.example.ui.components.StcFreeDecimalField
import com.example.ui.components.bringVisibleOnFocus
import com.example.ui.components.onEnterAdvance
import com.example.ui.components.sanitizeDecimalText
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Step 3: Plot Data Entry with Auto-GPS (EPSG:5234), Pinus Slope Radius Guide,
 * Nill Plot toggle, Vertical Large View & Dual Table View, and strict cursor focus/centering.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlotEntryScreen(
    state: ForestryUiState,
    onSelectPlot: (Int) -> Unit,
    onAddPlot: () -> Unit,
    onNextOrCreatePlot: () -> Unit,
    onRemovePlot: () -> Unit,
    onToggleNillPlot: (Int) -> Unit,
    onAddMoreTrees: (Int) -> Unit,
    onUpdatePlotMeta: (Int, (PlotData) -> PlotData) -> Unit,
    onUpdatePinusSlope: (String, Boolean) -> Unit,
    onCaptureLiveGps: (Int) -> Unit,
    onToggleWgsConverter: () -> Unit,
    onConvertManualWgs84: (Int, String, String) -> Unit,
    onSetTreeViewMode: (TreeViewMode) -> Unit,
    onUpdateTreeValue: (Int, Int, String?, String?, Boolean?, String?) -> Unit,
    onUpdateNormalGirth: (Int, Int, String) -> Unit,
    onSetActiveCursor: (CursorTarget?) -> Unit,
    onMoveCursor: (Boolean) -> Unit,
    onToggleTreeExtra: (String, Int) -> Unit,
    onOpenFinishModal: () -> Unit,
    onOpenNearestNav: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val plotIdx = state.currentPlotIdx.coerceIn(0, (state.plots.size - 1).coerceAtLeast(0))
    val plot = state.plots[plotIdx]
    val (_, calc) = remember(plot) { ForestryMath.recalculatePlotTrees(plot) }
    val b = state.blockInfo
    val isPinus = b.primarySpecies.contains("pinus", ignoreCase = true)
    val sheetCount = ((plot.trees.size + 29) / 30).coerceAtLeast(1)

    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    var tableUseNormalGirth by remember { mutableStateOf(false) }

    // Track FocusRequester and BringIntoViewRequester for every (treeNo, field)
    val focusRequesters = remember(plot.id) { mutableMapOf<Pair<Int, TreeFieldType>, FocusRequester>() }
    val bringIntoViewRequesters = remember(plot.id) { mutableMapOf<Pair<Int, TreeFieldType>, BringIntoViewRequester>() }

    fun getFocusRequester(treeNo: Int, field: TreeFieldType): FocusRequester =
        focusRequesters.getOrPut(treeNo to field) { FocusRequester() }

    fun getBringRequester(treeNo: Int, field: TreeFieldType): BringIntoViewRequester =
        bringIntoViewRequesters.getOrPut(treeNo to field) { BringIntoViewRequester() }

    // Scroll and focus whenever activeCursor changes programmatically (Next/Prev HUD, IME Next, Add Sheet)
    LaunchedEffect(state.activeCursor, state.treeViewMode, plot.id) {
        val target = state.activeCursor ?: return@LaunchedEffect
        if (plot.isNillPlot) return@LaunchedEffect

        // Compute target LazyColumn item index (plot_bar + slope_guide + plot_meta + tree_hdr = 4 header items)
        val headerItemCount = 4
        val itemIdx = if (state.treeViewMode == TreeViewMode.VERTICAL) {
            val treeIdx = (target.treeNo - 1).coerceAtLeast(0)
            val sheetHeadersBefore = if (sheetCount > 1) (treeIdx / 30) + 1 else 0
            headerItemCount + treeIdx + sheetHeadersBefore
        } else {
            val sheetIdx = (target.treeNo - 1) / 30
            val posInSheet = (target.treeNo - 1) % 30
            val rowInSheet = posInSheet % 15
            headerItemCount + sheetIdx * 16 + 1 + rowInSheet
        }

        runCatching { listState.animateScrollToItem(itemIdx.coerceAtLeast(0)) }
        delay(60L)
        runCatching { getFocusRequester(target.treeNo, target.field).requestFocus() }
        delay(120L)
        runCatching { getBringRequester(target.treeNo, target.field).bringIntoView() }
    }

    // Focus requesters & BringIntoViewRequesters for plot metadata & converter fields
    val pinusSlopeFocus = remember(plot.id) { FocusRequester() }
    val radiusFocus = remember(plot.id) { FocusRequester() }
    val ffFocus = remember(plot.id) { FocusRequester() }
    val slopeFocus = remember(plot.id) { FocusRequester() }
    val eastingFocus = remember(plot.id) { FocusRequester() }
    val northingFocus = remember(plot.id) { FocusRequester() }
    val wgsLatFocus = remember(plot.id) { FocusRequester() }
    val wgsLonFocus = remember(plot.id) { FocusRequester() }

    val pinusSlopeBring = remember(plot.id) { BringIntoViewRequester() }
    val eastingBring = remember(plot.id) { BringIntoViewRequester() }
    val northingBring = remember(plot.id) { BringIntoViewRequester() }
    val wgsLatBring = remember(plot.id) { BringIntoViewRequester() }
    val wgsLonBring = remember(plot.id) { BringIntoViewRequester() }

    var wgsLatText by remember { mutableStateOf("") }
    var wgsLonText by remember { mutableStateOf("") }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MidnightNavyBg)
            .imePadding()
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = 10.dp,
                bottom = if (state.activeCursor != null && !plot.isNillPlot) 156.dp else 88.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Plot Selector & Nill Plot Bar
            item(key = "plot_bar") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardDarkSurface),
                    border = BorderStroke(1.dp, CardDarkBorder),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            state.plots.forEachIndexed { i, p ->
                                val selected = i == plotIdx
                                val tCnt = p.trees.count { (it.dbhCm ?: 0.0) > 0.0 }
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectPlot(i) },
                                    border = stcFilterChipBorder(selected),
                                    label = {
                                        Text(
                                            text = "Plot ${p.plotNo} " + if (p.isNillPlot) "(Nill)" else "($tCnt)",
                                            fontWeight = FontWeight.Bold
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = EmeraldButton,
                                        selectedLabelColor = Color.White,
                                        containerColor = if (p.isNillPlot) AmberSoftBg else FieldDarkSurface,
                                        labelColor = if (p.isNillPlot) AmberGoldBright else TextOnDarkPrimary
                                    )
                                )
                            }
                            FilledTonalButton(
                                onClick = onAddPlot,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = FieldDarkSurface,
                                    contentColor = ForestMintBorder
                                ),
                                modifier = Modifier.testTag("add_plot_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Plot ${state.plots.size + 1}")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { onToggleNillPlot(plotIdx) },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (plot.isNillPlot) AmberGold else AmberSoftBg,
                                    contentColor = if (plot.isNillPlot) Color.White else AmberGoldBright
                                ),
                                border = BorderStroke(1.dp, AmberGold),
                                modifier = Modifier.testTag("nill_plot_toggle_btn")
                            ) {
                                Text(
                                    if (plot.isNillPlot) "Nill Plot Active (Unmark)" else "Mark as Nill Plot (0 Trees)",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            if (state.plots.size > 1) {
                                TextButton(onClick = onRemovePlot) {
                                    Text("Remove", color = AlertRed, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // 2. Per-Plot Slope Radius Guide (Available for every plot)
            item(key = "slope_guide") {
                val rH = if (plot.plotRadiusM > 0.0) plot.plotRadiusM else 12.62
                val sD = plot.slopeDegrees.coerceIn(0.0, 60.0)
                val rS = rH / sqrt(cos(sD * PI / 180.0))
                val aHa = (PI * rH * rH) / 10000.0
                Surface(
                    color = AmberSoftBg,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.5.dp, AmberGold)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("SLOPE RADIUS GUIDE — PLOT ${plot.plotNo}", style = MaterialTheme.typography.titleSmall, color = AmberGoldBright)
                            Text(
                                "${(aHa * 10000).roundToInt()} m² (${String.format(Locale.US, "%.4f", aHa)} ha)",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberDarkText
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            key(plot.id) {
                                StcFreeDecimalField(
                                    value = plot.slopeDegrees,
                                    onValue = { v -> onUpdatePlotMeta(plotIdx) { it.copy(slopeDegrees = v) } },
                                    label = "Slope (0-60°)",
                                    boldText = true,
                                    focusRequester = pinusSlopeFocus,
                                    nextFocus = radiusFocus,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("plot_slope_guide_input")
                                )
                            }
                            Surface(color = FieldDarkSurface, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, CardDarkBorder), modifier = Modifier.weight(1f)) {
                                Column(modifier = Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("Horiz. r", style = MaterialTheme.typography.labelSmall, color = TextOnDarkSecondary)
                                    Text("${String.format(Locale.US, "%.2f", rH)} m", fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, color = TextOnDarkPrimary)
                                }
                            }
                            Surface(color = DesignCardInner, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, DesignCardBorder), modifier = Modifier.weight(1.1f)) {
                                Column(modifier = Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("Slope r", style = MaterialTheme.typography.labelSmall, color = ForestMintBorder)
                                    Text("${String.format(Locale.US, "%.2f", rS)} m", fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.ExtraBold, color = AmberGoldBright)
                                }
                            }
                        }
                    }
                }
            }

            // 3. Plot Metadata & Auto-GPS (EPSG:5234)
            item(key = "plot_meta") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardDarkSurface),
                    border = BorderStroke(1.dp, CardDarkBorder),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    key(plot.id) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = "PL-${plot.plotNo.toString().padStart(3, '0')}",
                                onValueChange = {},
                                enabled = false,
                                label = { Text("Plot No") },
                                colors = stcTextFieldColors(),
                                textStyle = LocalTextStyle.current.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                                modifier = Modifier.weight(0.9f)
                            )
                            StcFreeDecimalField(
                                value = plot.plotRadiusM,
                                onValue = { v -> onUpdatePlotMeta(plotIdx) { it.copy(plotRadiusM = v) } },
                                label = "Radius (m)",
                                focusRequester = radiusFocus,
                                nextFocus = ffFocus,
                                modifier = Modifier.weight(1f)
                            )
                            StcFreeDecimalField(
                                value = plot.formFactor,
                                onValue = { v -> onUpdatePlotMeta(plotIdx) { it.copy(formFactor = v) } },
                                label = "Form Factor",
                                focusRequester = ffFocus,
                                nextFocus = slopeFocus,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StcFreeDecimalField(
                                value = plot.slopeDegrees,
                                onValue = { v -> onUpdatePlotMeta(plotIdx) { it.copy(slopeDegrees = v) } },
                                label = "Slope (°)",
                                focusRequester = slopeFocus,
                                nextFocus = eastingFocus,
                                modifier = Modifier.weight(0.8f)
                            )
                            OutlinedTextField(
                                value = plot.easting.substringBefore('.'),
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }
                                    onUpdatePlotMeta(plotIdx) { it.copy(easting = digits) }
                                },
                                label = { Text("Easting E (m)") },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Next
                                ),
                                keyboardActions = KeyboardActions(onNext = { northingFocus.requestFocus() }),
                                singleLine = true,
                                colors = stcTextFieldColors(),
                                textStyle = LocalTextStyle.current.copy(fontFamily = JetBrainsMonoFontFamily),
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(eastingFocus)
                                    .bringVisibleOnFocus(eastingBring)
                                    .onEnterAdvance(nextFocus = northingFocus)
                            )
                            OutlinedTextField(
                                value = plot.northing.substringBefore('.'),
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }
                                    onUpdatePlotMeta(plotIdx) { it.copy(northing = digits) }
                                },
                                label = { Text("Northing N (m)") },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Next
                                ),
                                keyboardActions = KeyboardActions(
                                    onNext = {
                                        if (!plot.isNillPlot) onSetActiveCursor(CursorTarget(1, TreeFieldType.DBH))
                                    }
                                ),
                                singleLine = true,
                                colors = stcTextFieldColors(),
                                textStyle = LocalTextStyle.current.copy(fontFamily = JetBrainsMonoFontFamily),
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(northingFocus)
                                    .bringVisibleOnFocus(northingBring)
                                    .onEnterAdvance {
                                        if (!plot.isNillPlot) onSetActiveCursor(CursorTarget(1, TreeFieldType.DBH))
                                    }
                            )
                        }

                        if (isPinus && b.pinusStratificationEnabled && b.pinusStrata.isNotEmpty()) {
                            var expanded by remember { mutableStateOf(false) }
                            val selectedName = b.pinusStrata.find { it.id == plot.stratumId }?.name ?: "-- Unassigned Stratum --"
                            Box {
                                OutlinedButton(
                                    onClick = { expanded = true },
                                    border = BorderStroke(1.dp, CardDarkBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextOnDarkPrimary),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Pinus Stratum: $selectedName", modifier = Modifier.weight(1f))
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                                }
                                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                    DropdownMenuItem(
                                        text = { Text("-- Unassigned --") },
                                        onClick = {
                                            onUpdatePlotMeta(plotIdx) { it.copy(stratumId = "") }
                                            expanded = false
                                        }
                                    )
                                    b.pinusStrata.forEach { st ->
                                        DropdownMenuItem(
                                            text = { Text(st.name) },
                                            onClick = {
                                                onUpdatePlotMeta(plotIdx) { it.copy(stratumId = st.id) }
                                                expanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // GPS Capture Box
                        Surface(
                            color = DesignCardOuter,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, DesignCardBorder)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Auto GPS (EPSG:5234 Kandawala Grid): Whole-number E / N",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ForestMintBorder
                                )
                                if (state.gpsStatus.text.isNotBlank()) {
                                    val badgeColor = when (state.gpsStatus.type) {
                                        GpsStatusType.LOADING -> NavSkySoft
                                        GpsStatusType.ERROR -> AmberSoftBg
                                        else -> DesignCardInner
                                    }
                                    Surface(color = badgeColor, shape = RoundedCornerShape(6.dp)) {
                                        Text(
                                            text = state.gpsStatus.text,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = TextOnDarkPrimary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            if (!state.hasLocationPermission) onRequestLocationPermission()
                                            onCaptureLiveGps(plotIdx)
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Refresh GPS", fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = onToggleWgsConverter,
                                        border = BorderStroke(1.dp, CardDarkBorder),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextOnDarkPrimary),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("WGS84 Lat/Lon")
                                    }
                                }
                                if (state.showWgsConverter) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedTextField(
                                            value = wgsLatText,
                                            onValueChange = { wgsLatText = sanitizeDecimalText(it) },
                                            label = { Text("Lat (°N)") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                            keyboardActions = KeyboardActions(onNext = { wgsLonFocus.requestFocus() }),
                                            singleLine = true,
                                            colors = stcTextFieldColors(),
                                            modifier = Modifier
                                                .weight(1f)
                                                .focusRequester(wgsLatFocus)
                                                .bringVisibleOnFocus(wgsLatBring)
                                                .onEnterAdvance(nextFocus = wgsLonFocus)
                                        )
                                        OutlinedTextField(
                                            value = wgsLonText,
                                            onValueChange = { wgsLonText = sanitizeDecimalText(it) },
                                            label = { Text("Lon (°E)") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                                            keyboardActions = KeyboardActions(onDone = { onConvertManualWgs84(plotIdx, wgsLatText, wgsLonText) }),
                                            singleLine = true,
                                            colors = stcTextFieldColors(),
                                            modifier = Modifier
                                                .weight(1f)
                                                .focusRequester(wgsLonFocus)
                                                .bringVisibleOnFocus(wgsLonBring)
                                                .onEnterAdvance { onConvertManualWgs84(plotIdx, wgsLatText, wgsLonText) }
                                        )
                                        Button(
                                            onClick = { onConvertManualWgs84(plotIdx, wgsLatText, wgsLonText) },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White)
                                        ) { Text("Convert") }
                                    }
                                }
                            }
                        }
                    }
                    }
                }
            }

            // 4. Tree Measurements Live Stats Header & View Mode Switcher
            item(key = "tree_stats_header") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MidnightHeaderBg),
                    border = BorderStroke(1.dp, CardDarkBorder),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "PLOT ${plot.plotNo} MEASUREMENTS" + if (plot.isNillPlot) " [NILL]" else "",
                                color = Color.White,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (plot.isNillPlot) "Nill Plot • $sheetCount sheet" else "${calc.totalTrees} entered • all 30 not required",
                                color = ForestMintBorder,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            StatChip("Trees", "${calc.totalTrees}", ForestMintBorder, Modifier.weight(0.8f))
                            StatChip("H_mean", "${calc.calculatedMeanHeightM.roundToInt()} m", Color(0xFF7DD3FC), Modifier.weight(0.9f))
                            StatChip("BA", String.format(Locale.US, "%.4f", calc.totalBasalAreaM2), AmberGoldBright, Modifier.weight(1.1f))
                            StatChip("Vol", String.format(Locale.US, "%.4f", calc.totalTimberVolumeM3), Color.White, Modifier.weight(1.1f))
                        }

                        if (!plot.isNillPlot) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(FieldDarkSurface)
                                    .border(1.dp, CardDarkBorder, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Tap NEXT to jump DBH -> Ht -> Next Tree",
                                    color = AmberGoldBright,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (state.treeViewMode == TreeViewMode.TABLE) {
                                        FilterChip(
                                            selected = tableUseNormalGirth,
                                            onClick = { tableUseNormalGirth = !tableUseNormalGirth },
                                            colors = stcFilterChipColors(),
                                            border = stcFilterChipBorder(tableUseNormalGirth),
                                            label = { Text(if (tableUseNormalGirth) "In: Normal" else "In: DBH", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                        )
                                    }
                                    val cardsSel = state.treeViewMode == TreeViewMode.VERTICAL
                                    FilterChip(
                                        selected = cardsSel,
                                        onClick = { onSetTreeViewMode(TreeViewMode.VERTICAL) },
                                        colors = stcFilterChipColors(),
                                        border = stcFilterChipBorder(cardsSel),
                                        label = { Text("Cards", fontWeight = FontWeight.Bold) }
                                    )
                                    val tableSel = state.treeViewMode == TreeViewMode.TABLE
                                    FilterChip(
                                        selected = tableSel,
                                        onClick = { onSetTreeViewMode(TreeViewMode.TABLE) },
                                        colors = stcFilterChipColors(),
                                        border = stcFilterChipBorder(tableSel),
                                        label = { Text("Dual Table", fontWeight = FontWeight.Bold) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. Tree Entry Body (Nill Plot OR Vertical Cards OR Dual Table)
            if (plot.isNillPlot) {
                item(key = "nill_plot_banner") {
                    Surface(
                        color = AmberSoftBg,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.5.dp, AmberGold)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                "Plot ${plot.plotNo} is a NILL PLOT (0 Trees)",
                                style = MaterialTheme.typography.titleMedium,
                                color = AmberGoldBright
                            )
                            Text(
                                "Counted as 0 trees, 0 BA, 0 Volume in final block averages.",
                                style = MaterialTheme.typography.bodySmall,
                                color = AmberDarkText
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onToggleNillPlot(plotIdx) },
                                    border = BorderStroke(1.dp, AmberGoldBright),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AmberGoldBright)
                                ) {
                                    Text("Unmark Nill Plot")
                                }
                                Button(
                                    onClick = onNextOrCreatePlot,
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White)
                                ) {
                                    Text(if (plotIdx < state.plots.size - 1) "Go to Plot ${state.plots[plotIdx + 1].plotNo}" else "Create Plot ${state.plots.size + 1}")
                                }
                            }
                        }
                    }
                }
            } else if (state.treeViewMode == TreeViewMode.VERTICAL) {
                plot.trees.forEachIndexed { ti, tree ->
                    if (ti % 30 == 0 && sheetCount > 1) {
                        item(key = "sheet_hdr_${plot.id}_$ti") {
                            Surface(color = MidnightHeaderBg, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, CardDarkBorder)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("PLOT ${plot.plotNo} — SHEET ${(ti / 30) + 1}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Text("Trees ${ti + 1}–${ti + 30}", color = ForestMintBorder, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    item(key = "tree_card_${plot.id}_${tree.treeNo}") {
                        val isActiveCard = state.activeCursor?.treeNo == tree.treeNo
                        val isDbhActive = isActiveCard && state.activeCursor?.field == TreeFieldType.DBH
                        val isHtActive = isActiveCard && state.activeCursor?.field == TreeFieldType.HEIGHT
                        val extraExpanded = state.expandedExtras.contains("${plot.id}-${tree.treeNo}")
                        val hasExtraData = tree.isDamaged || tree.remarks.isNotBlank()

                        val dbhBring = getBringRequester(tree.treeNo, TreeFieldType.DBH)
                        val htBring = getBringRequester(tree.treeNo, TreeFieldType.HEIGHT)

                        Surface(
                            color = if (isActiveCard) CursorBlueSoft else CardDarkSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(if (isActiveCard) 2.5.dp else 1.dp, if (isActiveCard) CursorBlue else CardDarkBorder),
                            shadowElevation = if (isActiveCard) 4.dp else 0.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Surface(
                                            color = if (isActiveCard) CursorBlueDark else FieldDarkSurface,
                                            shape = RoundedCornerShape(7.dp),
                                            border = BorderStroke(1.dp, if (isActiveCard) CursorBlue else CardDarkBorder)
                                        ) {
                                            Text(
                                                "Tree ${tree.treeNo}",
                                                color = Color.White,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 13.sp,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                        if (isActiveCard) {
                                            Surface(color = CursorBlueDark, shape = RoundedCornerShape(999.dp)) {
                                                Text(
                                                    "CURSOR",
                                                    color = Color.White,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = "BA: ${String.format(Locale.US, "%.4f", tree.basalAreaM2)} | Vol: ${String.format(Locale.US, "%.4f", tree.timberVolumeM3)}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        color = TextOnDarkSecondary
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    TreeNumericBox(
                                        label = "DBH (cm)",
                                        labelColor = AmberGoldBright,
                                        value = tree.dbhCm,
                                        isActiveCursor = isDbhActive,
                                        defaultBg = DbhAmberBg,
                                        defaultBorder = DbhAmberBorder,
                                        focusRequester = getFocusRequester(tree.treeNo, TreeFieldType.DBH),
                                        bringRequester = dbhBring,
                                        testTag = "tree_dbh_${tree.treeNo}",
                                        onFocusGained = {
                                            onSetActiveCursor(CursorTarget(tree.treeNo, TreeFieldType.DBH))
                                            coroutineScope.launch {
                                                delay(180L)
                                                runCatching { dbhBring.bringIntoView() }
                                            }
                                        },
                                        onValueChange = { raw -> onUpdateTreeValue(plotIdx, tree.treeNo, raw, null, null, null) },
                                        onImeNext = { onMoveCursor(true) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    TreeNumericBox(
                                        label = "Normal (cm)",
                                        labelColor = Color(0xFF7DD3FC),
                                        value = tree.normalGirthCm,
                                        isActiveCursor = false,
                                        defaultBg = FieldDarkSurface,
                                        defaultBorder = NavSkyBlue,
                                        focusRequester = remember(plot.id, tree.treeNo) { FocusRequester() },
                                        bringRequester = remember(plot.id, tree.treeNo) { BringIntoViewRequester() },
                                        testTag = "tree_normal_${tree.treeNo}",
                                        onFocusGained = { onSetActiveCursor(CursorTarget(tree.treeNo, TreeFieldType.DBH)) },
                                        onValueChange = { raw -> onUpdateNormalGirth(plotIdx, tree.treeNo, raw) },
                                        onImeNext = {
                                            getFocusRequester(tree.treeNo, TreeFieldType.HEIGHT).requestFocus()
                                            onSetActiveCursor(CursorTarget(tree.treeNo, TreeFieldType.HEIGHT))
                                        },
                                        modifier = Modifier.weight(0.95f)
                                    )
                                    TreeNumericBox(
                                        label = "Height (m)",
                                        labelColor = ForestMintBorder,
                                        value = tree.heightM,
                                        isActiveCursor = isHtActive,
                                        defaultBg = HeightGreenBg,
                                        defaultBorder = HeightGreenBorder,
                                        focusRequester = getFocusRequester(tree.treeNo, TreeFieldType.HEIGHT),
                                        bringRequester = htBring,
                                        testTag = "tree_height_${tree.treeNo}",
                                        onFocusGained = {
                                            onSetActiveCursor(CursorTarget(tree.treeNo, TreeFieldType.HEIGHT))
                                            coroutineScope.launch {
                                                delay(180L)
                                                runCatching { htBring.bringIntoView() }
                                            }
                                        },
                                        onValueChange = { raw -> onUpdateTreeValue(plotIdx, tree.treeNo, null, raw, null, null) },
                                        onImeNext = { onMoveCursor(true) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                OutlinedButton(
                                    onClick = { onToggleTreeExtra(plot.id, tree.treeNo) },
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = if (hasExtraData) AmberSoftBg else FieldDarkSurface
                                    ),
                                    border = BorderStroke(1.dp, if (hasExtraData) DbhAmberBorder else CardDarkBorder),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    val summaryExtra = buildString {
                                        if (tree.isDamaged) append("Damaged")
                                        if (tree.isDamaged && tree.remarks.isNotBlank()) append(" • ")
                                        if (tree.remarks.isNotBlank()) append(tree.remarks)
                                    }
                                    Text(
                                        text = when {
                                            extraExpanded -> "Hide Remarks"
                                            hasExtraData -> "$summaryExtra (Edit)"
                                            else -> "+ Damage / Remarks"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (hasExtraData) AmberGoldBright else TextOnDarkSecondary
                                    )
                                }

                                if (extraExpanded) {
                                    Surface(
                                        color = FieldDarkSurface,
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, CardDarkBorder)
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Checkbox(
                                                        checked = tree.isDamaged,
                                                        onCheckedChange = { chk -> onUpdateTreeValue(plotIdx, tree.treeNo, null, null, chk, null) }
                                                    )
                                                    Text("Damaged Tree", style = MaterialTheme.typography.bodyMedium, color = TextOnDarkPrimary)
                                                }
                                                FilledTonalButton(
                                                    onClick = {
                                                        onToggleTreeExtra(plot.id, tree.treeNo)
                                                        val nextNo = if (tree.treeNo >= plot.trees.size) 1 else tree.treeNo + 1
                                                        onSetActiveCursor(CursorTarget(nextNo, TreeFieldType.DBH))
                                                    },
                                                    colors = ButtonDefaults.filledTonalButtonColors(
                                                        containerColor = EmeraldButton,
                                                        contentColor = Color.White
                                                    )
                                                ) {
                                                    Text("Done -> Next")
                                                }
                                            }
                                            StcCapitalizedTextField(
                                                value = tree.remarks,
                                                onValueChange = { rem -> onUpdateTreeValue(plotIdx, tree.treeNo, null, null, null, rem) },
                                                label = "Remark",
                                                imeAction = ImeAction.Done,
                                                onDoneOrNext = {
                                                    onToggleTreeExtra(plot.id, tree.treeNo)
                                                    val nextNo = if (tree.treeNo >= plot.trees.size) 1 else tree.treeNo + 1
                                                    onSetActiveCursor(CursorTarget(nextNo, TreeFieldType.DBH))
                                                },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Dual Table View (15 rows per 30-tree sheet: 1-15 | 16-30)
                for (sI in 0 until sheetCount) {
                    val b0 = sI * 30
                    item(key = "tbl_hdr_${plot.id}_$sI") {
                        Surface(
                            color = MidnightHeaderBg,
                            shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp),
                            border = BorderStroke(1.dp, CardDarkBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("PLOT ${plot.plotNo} — SHEET ${sI + 1} (${b0 + 1}–${b0 + 30})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Text(if (tableUseNormalGirth) "No | Normal(cm)->DBH | Ht" else "No | DBH | Ht | BA | Vol", color = TextOnDarkSecondary, fontSize = 11.sp)
                            }
                        }
                    }
                    itemsIndexed((0 until 15).toList(), key = { _, r -> "tbl_row_${plot.id}_${sI}_$r" }) { _, r ->
                        val t1 = plot.trees.getOrNull(b0 + r)
                        val t2 = plot.trees.getOrNull(b0 + r + 15)
                        Surface(
                            color = CardDarkSurface,
                            border = BorderStroke(0.5.dp, CardDarkBorder)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth().padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (t1 != null) {
                                    DualTableHalfRow(
                                        tree = t1,
                                        useNormalGirth = tableUseNormalGirth,
                                        isActiveCursor = state.activeCursor,
                                        getFocus = ::getFocusRequester,
                                        getBring = ::getBringRequester,
                                        onFocus = { f ->
                                            onSetActiveCursor(CursorTarget(t1.treeNo, f))
                                            coroutineScope.launch {
                                                delay(180L)
                                                runCatching { getBringRequester(t1.treeNo, f).bringIntoView() }
                                            }
                                        },
                                        onDbh = { v ->
                                            if (tableUseNormalGirth) onUpdateNormalGirth(plotIdx, t1.treeNo, v)
                                            else onUpdateTreeValue(plotIdx, t1.treeNo, v, null, null, null)
                                        },
                                        onHt = { v -> onUpdateTreeValue(plotIdx, t1.treeNo, null, v, null, null) },
                                        onNext = { onMoveCursor(true) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Box(modifier = Modifier.width(1.5.dp).height(48.dp).background(CardDarkBorder))
                                if (t2 != null) {
                                    DualTableHalfRow(
                                        tree = t2,
                                        useNormalGirth = tableUseNormalGirth,
                                        isActiveCursor = state.activeCursor,
                                        getFocus = ::getFocusRequester,
                                        getBring = ::getBringRequester,
                                        onFocus = { f ->
                                            onSetActiveCursor(CursorTarget(t2.treeNo, f))
                                            coroutineScope.launch {
                                                delay(180L)
                                                runCatching { getBringRequester(t2.treeNo, f).bringIntoView() }
                                            }
                                        },
                                        onDbh = { v ->
                                            if (tableUseNormalGirth) onUpdateNormalGirth(plotIdx, t2.treeNo, v)
                                            else onUpdateTreeValue(plotIdx, t2.treeNo, v, null, null, null)
                                        },
                                        onHt = { v -> onUpdateTreeValue(plotIdx, t2.treeNo, null, v, null, null) },
                                        onNext = { onMoveCursor(true) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 6. Plot Footer Actions
            if (!plot.isNillPlot) {
                item(key = "plot_footer") {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CardDarkSurface),
                        border = BorderStroke(1.dp, CardDarkBorder),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = { onSelectPlot(plotIdx - 1) },
                                    enabled = plotIdx > 0,
                                    border = BorderStroke(1.dp, CardDarkBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextOnDarkPrimary),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("<- Prev Plot")
                                }
                                Button(
                                    onClick = { onAddMoreTrees(plotIdx) },
                                    colors = ButtonDefaults.buttonColors(containerColor = NavSkyBlue, contentColor = Color.White),
                                    modifier = Modifier.weight(1.2f)
                                ) {
                                    Text("+ Sheet ${sheetCount + 1} (30)")
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = onNextOrCreatePlot,
                                    colors = ButtonDefaults.buttonColors(containerColor = FieldDarkSurface, contentColor = TextOnDarkPrimary),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(if (plotIdx < state.plots.size - 1) "Next Plot ->" else "Add Plot ${state.plots.size + 1} ->")
                                }
                                Button(
                                    onClick = onOpenFinishModal,
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White),
                                    modifier = Modifier.weight(1f).testTag("finish_survey_btn")
                                ) {
                                    Text("Finish Survey", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating Cursor HUD pinned right above keyboard / bottom dock
        if (state.activeCursor != null && !plot.isNillPlot) {
            val cur = state.activeCursor
            Surface(
                color = CursorBlueDark,
                shape = RoundedCornerShape(12.dp),
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, Color(0xFF60A5FA)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .fillMaxWidth()
                    .testTag("cursor_hud")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFDE047))
                        )
                        Text(
                            text = "Cursor: Tree ${cur.treeNo} -> ${if (cur.field == TreeFieldType.DBH) "DBH (cm)" else "Height (m)"}",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalButton(
                            onClick = { onMoveCursor(false) },
                            colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFF1E3A8A), contentColor = Color.White),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("cursor_prev_btn")
                        ) { Text("<- Prev", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold) }
                        FilledTonalButton(
                            onClick = { onMoveCursor(true) },
                            colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color.White, contentColor = CursorBlueDark),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("cursor_next_btn")
                        ) { Text("Next ->", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold) }
                    }
                }
            }
        }

        // Always-visible right-side Sample Plot tab & Next Plot button (advance anytime without 30 trees)
        val nextPlotLabel = if (plotIdx < state.plots.size - 1) {
            "Next: Plot ${state.plots[plotIdx + 1].plotNo}"
        } else {
            "Next: Plot ${state.plots.size + 1}"
        }
        val hudActive = state.activeCursor != null && !plot.isNillPlot
        Surface(
            color = MidnightHeaderBg.copy(alpha = 0.96f),
            shape = RoundedCornerShape(12.dp),
            shadowElevation = 8.dp,
            border = BorderStroke(1.5.dp, ForestMintBorder),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    start = 12.dp,
                    end = 10.dp,
                    bottom = if (hudActive) 78.dp else 10.dp
                )
                .testTag("plot_side_nav_dock")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = 172.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    state.plots.forEachIndexed { i, p ->
                        val sel = i == plotIdx
                        val cnt = p.trees.count { (it.dbhCm ?: 0.0) > 0.0 }
                        Surface(
                            color = if (sel) EmeraldButton else if (p.isNillPlot) AmberSoftBg else FieldDarkSurface,
                            shape = RoundedCornerShape(7.dp),
                            border = BorderStroke(
                                1.dp,
                                if (sel) ForestMintBorder else if (p.isNillPlot) AmberGold else CardDarkBorder
                            ),
                            modifier = Modifier
                                .height(38.dp)
                                .clickable {
                                    focusManager.clearFocus()
                                    onSelectPlot(i)
                                }
                                .testTag("side_plot_tab_${p.plotNo}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 7.dp)
                            ) {
                                Text(
                                    text = if (p.isNillPlot) "P${p.plotNo} Nil" else "P${p.plotNo} ($cnt)",
                                    color = if (sel) Color.White else if (p.isNillPlot) AmberGoldBright else TextOnDarkPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
                Button(
                    onClick = {
                        focusManager.clearFocus()
                        onNextOrCreatePlot()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 6.dp),
                    modifier = Modifier
                        .height(38.dp)
                        .testTag("side_next_plot_btn")
                ) {
                    Text(
                        text = nextPlotLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(Modifier.width(3.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Next Sample Plot",
                        modifier = Modifier.size(14.dp)
                    )
                }
                Button(
                    onClick = {
                        focusManager.clearFocus()
                        onOpenNearestNav()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (b.plannedPlots.isNotEmpty()) NavSkyBlue else FieldDarkSurface,
                        contentColor = Color.White
                    ),
                    border = BorderStroke(1.dp, if (b.plannedPlots.isNotEmpty()) Color(0xFF38BDF8) else CardDarkBorder),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 6.dp),
                    modifier = Modifier
                        .height(38.dp)
                        .testTag("side_navigate_plot_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Navigation,
                        contentDescription = "Navigate to Nearest Sample Plot",
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = "Navigate",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TreeNumericBox(
    label: String,
    labelColor: Color,
    value: Double?,
    isActiveCursor: Boolean,
    defaultBg: Color,
    defaultBorder: Color,
    focusRequester: FocusRequester,
    bringRequester: BringIntoViewRequester,
    testTag: String,
    onFocusGained: () -> Unit,
    onValueChange: (String) -> Unit,
    onImeNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    fun fmt(v: Double?): String = v?.let {
        if (it % 1.0 == 0.0) it.toInt().toString() else it.toString()
    } ?: ""

    var isFocused by remember { mutableStateOf(false) }
    var localText by remember { mutableStateOf(fmt(value)) }

    LaunchedEffect(value, isFocused) {
        if (!isFocused && localText.toDoubleOrNull() != value) {
            localText = fmt(value)
        }
    }

    Column(
        modifier = modifier.bringVisibleOnFocus(bringRequester, extraBottomDp = 92) { focused ->
            isFocused = focused
            if (focused) onFocusGained()
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = labelColor)
            if (isActiveCursor) {
                Surface(color = CursorBlue, shape = RoundedCornerShape(4.dp)) {
                    Text(
                        "TYPING",
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (isActiveCursor) MidnightHeaderBg else defaultBg)
                .border(
                    width = if (isActiveCursor) 3.dp else 1.5.dp,
                    color = if (isActiveCursor) CursorBlue else defaultBorder,
                    shape = RoundedCornerShape(8.dp)
                )
                .clickable { focusRequester.requestFocus() },
            contentAlignment = Alignment.Center
        ) {
            BasicTextField(
                value = localText,
                onValueChange = { raw ->
                    val sanitized = sanitizeDecimalText(raw)
                    localText = sanitized
                    onValueChange(sanitized)
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next
                ),
                keyboardActions = KeyboardActions(onNext = { onImeNext() }),
                cursorBrush = SolidColor(CursorBlue),
                textStyle = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextOnDarkPrimary,
                    textAlign = TextAlign.Center
                ),
                decorationBox = { inner ->
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (localText.isEmpty()) {
                            Text("—", color = TextOnDarkMuted, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        }
                        inner()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .focusRequester(focusRequester)
                    .onEnterAdvance { onImeNext() }
                    .testTag(testTag)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DualTableHalfRow(
    tree: TreeMeasurement,
    useNormalGirth: Boolean,
    isActiveCursor: CursorTarget?,
    getFocus: (Int, TreeFieldType) -> FocusRequester,
    getBring: (Int, TreeFieldType) -> BringIntoViewRequester,
    onFocus: (TreeFieldType) -> Unit,
    onDbh: (String) -> Unit,
    onHt: (String) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isActiveRow = isActiveCursor?.treeNo == tree.treeNo
    val isDbhC = isActiveRow && isActiveCursor?.field == TreeFieldType.DBH
    val isHtC = isActiveRow && isActiveCursor?.field == TreeFieldType.HEIGHT

    fun fmt(v: Double?): String = v?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() } ?: ""

    var dbhFocused by remember { mutableStateOf(false) }
    var htFocused by remember { mutableStateOf(false) }
    val displayPrimary = if (useNormalGirth) tree.normalGirthCm else tree.dbhCm
    var dbhStr by remember { mutableStateOf(fmt(displayPrimary)) }
    var htStr by remember { mutableStateOf(fmt(tree.heightM)) }

    LaunchedEffect(displayPrimary, dbhFocused, useNormalGirth) {
        if (!dbhFocused && dbhStr.toDoubleOrNull() != displayPrimary) dbhStr = fmt(displayPrimary)
    }
    LaunchedEffect(tree.heightM, htFocused) {
        if (!htFocused && htStr.toDoubleOrNull() != tree.heightM) htStr = fmt(tree.heightM)
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(26.dp)
                .height(44.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (isActiveRow) CursorBlueDark else FieldDarkSurface),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "${tree.treeNo}",
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 11.sp
            )
        }
        CompactCellInput(
            text = dbhStr,
            isActive = isDbhC,
            bg = if (useNormalGirth) FieldDarkSurface else DbhAmberBg,
            border = if (useNormalGirth) NavSkyBlue else DbhAmberBorder,
            focusRequester = getFocus(tree.treeNo, TreeFieldType.DBH),
            bringRequester = getBring(tree.treeNo, TreeFieldType.DBH),
            onFocusChanged = { focused ->
                dbhFocused = focused
                if (focused) onFocus(TreeFieldType.DBH)
            },
            onValueChange = { raw ->
                val sanitized = sanitizeDecimalText(raw)
                dbhStr = sanitized
                onDbh(sanitized)
            },
            onNext = onNext,
            modifier = Modifier.weight(1f)
        )
        CompactCellInput(
            text = htStr,
            isActive = isHtC,
            bg = HeightGreenBg,
            border = HeightGreenBorder,
            focusRequester = getFocus(tree.treeNo, TreeFieldType.HEIGHT),
            bringRequester = getBring(tree.treeNo, TreeFieldType.HEIGHT),
            onFocusChanged = { focused ->
                htFocused = focused
                if (focused) onFocus(TreeFieldType.HEIGHT)
            },
            onValueChange = { raw ->
                val sanitized = sanitizeDecimalText(raw)
                htStr = sanitized
                onHt(sanitized)
            },
            onNext = onNext,
            modifier = Modifier.weight(1f)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactCellInput(
    text: String,
    isActive: Boolean,
    bg: Color,
    border: Color,
    focusRequester: FocusRequester,
    bringRequester: BringIntoViewRequester,
    onFocusChanged: (Boolean) -> Unit,
    onValueChange: (String) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(44.dp)
            .bringVisibleOnFocus(bringRequester, extraBottomDp = 92, onFocusChange = onFocusChanged)
            .clip(RoundedCornerShape(6.dp))
            .background(if (isActive) MidnightHeaderBg else bg)
            .border(if (isActive) 2.5.dp else 1.5.dp, if (isActive) CursorBlue else border, RoundedCornerShape(6.dp))
            .clickable { focusRequester.requestFocus() },
        contentAlignment = Alignment.Center
    ) {
        BasicTextField(
            value = text,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { onNext() }),
            cursorBrush = SolidColor(CursorBlue),
            textStyle = TextStyle(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = TextOnDarkPrimary,
                textAlign = TextAlign.Center
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp)
                .focusRequester(focusRequester)
                .onEnterAdvance { onNext() }
        )
    }
}

@Composable
private fun StatChip(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Surface(
        color = Color.White.copy(alpha = 0.12f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = Color(0xFFCBD5E1), fontSize = 10.sp)
            Text(value, color = valueColor, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
        }
    }
}
