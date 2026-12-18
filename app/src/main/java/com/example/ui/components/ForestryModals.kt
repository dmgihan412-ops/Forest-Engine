package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.*
import com.example.domain.ForestryMath
import com.example.ui.ForestryUiState
import com.example.ui.theme.*
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ForestryModals(
    state: ForestryUiState,
    onDismiss: () -> Unit,
    onUpdateSignature: (roleKey: String, field: String, value: String) -> Unit,
    onJumpToIssue: (ValidationIssue) -> Unit,
    onConfirmFinish: () -> Unit,
    onGenerateBoundaryPlots: (Int) -> Unit,
    onCaptureUserStartGps: () -> Unit,
    onSwitchRole: (OfficerRole, String) -> Boolean,
    onSetMapLayer: (MapLayerMode) -> Unit,
    onAdjustMapZoom: (Float, Boolean) -> Unit,
    onZoomMapAt: (Float, Float, Float, Float, Float) -> Unit,
    onPanMap: (Float, Float) -> Unit,
    onUsePlotInSurvey: (Int) -> Unit,
    onGoToBoundaryMap: () -> Unit,
    onOpenFullCompass: (Int) -> Unit,
    onSaveCurrentInventoryNow: () -> Unit,
    onLoadSavedInventory: (String) -> Unit,
    onDeleteSavedInventory: (String) -> Unit,
    onExportFullBackupForPc: () -> Unit = {},
    onExportSingleSurvey: () -> Unit = {},
    onImportBackupOrSurvey: () -> Unit = {}
) {
    when (state.activeModal) {
        ActiveModal.OFFICERS -> {
            val s = state.blockInfo.signatures
            val roles = listOf(
                Triple("coupeOfficer1", "Coupe Officer 1", true),
                Triple("coupeOfficer2", "Coupe Officer 2", true),
                Triple("assistantRegionalManager", "Assistant Regional Manager", state.activeRole.canAccessArm),
                Triple("deputyRegionalManager", "Deputy Regional Manager", state.activeRole.canAccessAdmin)
            )
            val focusPairs = remember(state.activeRole) {
                roles.map { FocusRequester() to FocusRequester() }
            }
            val lastEditableIdx = roles.indexOfLast { it.third }.coerceAtLeast(0)

            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = CardDarkSurface,
                titleContentColor = TextOnDarkPrimary,
                textContentColor = TextOnDarkPrimary,
                title = { Text("Section 4: Official Officers", style = MaterialTheme.typography.titleMedium) },
                text = {
                    Column(
                        modifier = Modifier
                            .imePadding()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        roles.forEachIndexed { idx, (key, title, editable) ->
                            val rec = when (key) {
                                "coupeOfficer1" -> s.coupeOfficer1
                                "coupeOfficer2" -> s.coupeOfficer2
                                "assistantRegionalManager" -> s.assistantRegionalManager
                                else -> s.deputyRegionalManager
                            }
                            val (nameFocus, dateFocus) = focusPairs[idx]
                            val nextEditableIdx = ((idx + 1) until roles.size).firstOrNull { roles[it].third }
                            val nextNameFocus = nextEditableIdx?.let { focusPairs[it].first }
                            val isLast = idx == lastEditableIdx

                            Surface(
                                color = FieldDarkSurface,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (editable) CardDarkBorder else AmberSoftBorder)
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextOnDarkPrimary)
                                        if (!editable) {
                                            Icon(Icons.Default.Lock, contentDescription = "Restricted", tint = AmberGoldBright, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StcCapitalizedTextField(
                                            value = rec.name,
                                            onValueChange = { onUpdateSignature(key, "name", it) },
                                            enabled = editable,
                                            label = "Full Name",
                                            focusRequester = nameFocus,
                                            nextFocus = dateFocus,
                                            imeAction = ImeAction.Next,
                                            modifier = Modifier.weight(1.2f)
                                        )
                                        StcAutoDateField(
                                            value = rec.date,
                                            onValueChange = { onUpdateSignature(key, "date", it) },
                                            enabled = editable,
                                            label = "Date",
                                            focusRequester = dateFocus,
                                            nextFocus = nextNameFocus,
                                            imeAction = if (isLast) ImeAction.Done else ImeAction.Next,
                                            onDoneOrNext = if (isLast) {
                                                { onDismiss() }
                                            } else null,
                                            modifier = Modifier.weight(0.9f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White)) {
                        Text("Apply & Close")
                    }
                }
            )
        }

        ActiveModal.VALIDATION -> {
            val missing = remember(state.blockInfo, state.plots) {
                ForestryMath.getMissingItems(state.blockInfo, state.plots)
            }
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = CardDarkSurface,
                titleContentColor = TextOnDarkPrimary,
                textContentColor = TextOnDarkPrimary,
                title = {
                    Text(
                        if (missing.isEmpty()) "All Required Data Complete" else "Survey Data Missing",
                        color = if (missing.isEmpty()) ForestMintBorder else AmberGoldBright
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (missing.isEmpty()) {
                            Text("All required block info and plot measurements are present.", color = ForestMintBorder)
                        } else {
                            missing.forEach { issue ->
                                Surface(
                                    color = FieldDarkSurface,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, CardDarkBorder)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(issue.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextOnDarkPrimary)
                                            Text(issue.desc, fontSize = 11.sp, color = TextOnDarkSecondary)
                                        }
                                        Button(
                                            onClick = { onJumpToIssue(issue) },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) { Text("Fix") }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = onDismiss) { Text("Close", color = ForestMintBorder) }
                }
            )
        }

        ActiveModal.FINISH_SURVEY -> {
            val assessedCount = state.plots.count(ForestryMath::isPlotAssessed)
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = CardDarkSurface,
                titleContentColor = TextOnDarkPrimary,
                textContentColor = TextOnDarkPrimary,
                title = { Text("Finish Survey & View Reports") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Compile final averages and view STC/F1/2 & STC/F1/1 A4 reports?", color = TextOnDarkSecondary)
                        Surface(color = FieldDarkSurface, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, CardDarkBorder)) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Assessed Plots (incl. Nill): $assessedCount of ${state.plots.size} Plots", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TextOnDarkPrimary)
                                Text("Plantation: ${state.blockInfo.plantation.ifBlank { "—" }} (${state.blockInfo.block.ifBlank { "—" }})", fontSize = 12.sp, color = ForestMintBorder)
                            }
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text("Continue Editing", color = TextOnDarkSecondary) }
                },
                confirmButton = {
                    Button(onClick = onConfirmFinish, colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White)) {
                        Text("View A4 Report")
                    }
                }
            )
        }

        ActiveModal.PLOT_COUNT_PROMPT -> {
            val metrics = remember(state.blockInfo.boundaryCoords) {
                ForestryMath.calculatePolygonMetrics(state.blockInfo.boundaryCoords)
            }
            var countStr by remember { mutableStateOf(state.desiredPlotCount.toString()) }
            val uLoc = state.blockInfo.userStartLocation
            val bringReq = remember { BringIntoViewRequester() }

            fun submitPlotCount() {
                onGenerateBoundaryPlots(countStr.toIntOrNull() ?: state.desiredPlotCount)
            }

            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = CardDarkSurface,
                titleContentColor = TextOnDarkPrimary,
                textContentColor = TextOnDarkPrimary,
                title = { Text("Boundary Marked (${String.format(Locale.US, "%.1f", metrics.areaHa)} ha)") },
                text = {
                    Column(
                        modifier = Modifier.imePadding(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("How many sample plots do you need inside this plantation?", fontWeight = FontWeight.Bold, color = TextOnDarkPrimary)
                        OutlinedTextField(
                            value = countStr,
                            onValueChange = { countStr = it.filter { ch -> ch.isDigit() } },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { submitPlotCount() }),
                            singleLine = true,
                            colors = stcTextFieldColors(),
                            textStyle = LocalTextStyle.current.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .bringVisibleOnFocus(bringReq)
                                .onEnterAdvance { submitPlotCount() }
                        )
                        Surface(color = NavSkySoft, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, NavSkyBlue)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (uLoc != null) "Start: Your GPS (E:${uLoc.easting ?: "?"} N:${uLoc.northing ?: "?"})" else "Start: Plot 1",
                                    fontSize = 11.sp,
                                    color = TextOnDarkPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onCaptureUserStartGps) { Text("Capture GPS", color = Color(0xFF7DD3FC)) }
                            }
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text("Cancel", color = TextOnDarkSecondary) }
                },
                confirmButton = {
                    Button(
                        onClick = { submitPlotCount() },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White)
                    ) { Text("Place Plots & Navigate") }
                }
            )
        }

        ActiveModal.ROLE_SWITCH -> {
            var selectedRole by remember { mutableStateOf(state.activeRole) }
            var pinText by remember { mutableStateOf("") }
            val pinFocus = remember { FocusRequester() }
            val pinBring = remember { BringIntoViewRequester() }

            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = CardDarkSurface,
                titleContentColor = TextOnDarkPrimary,
                textContentColor = TextOnDarkPrimary,
                title = { Text("Officer Designation Access") },
                text = {
                    Column(
                        modifier = Modifier.imePadding(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Coupe Officer role is strictly guarded from accessing Assistant Regional Manager and Admin interfaces.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextOnDarkSecondary
                        )
                        OfficerRole.entries.forEach { role ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                RadioButton(
                                    selected = selectedRole == role,
                                    onClick = { selectedRole = role; pinText = "" }
                                )
                                Text(role.designation, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = TextOnDarkPrimary)
                            }
                        }
                        if (selectedRole != OfficerRole.COUPE_OFFICER) {
                            OutlinedTextField(
                                value = pinText,
                                onValueChange = { pinText = it },
                                label = { Text("Authorization PIN") },
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.NumberPassword,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(onDone = { onSwitchRole(selectedRole, pinText) }),
                                singleLine = true,
                                colors = stcTextFieldColors(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(pinFocus)
                                    .bringVisibleOnFocus(pinBring)
                                    .onEnterAdvance { onSwitchRole(selectedRole, pinText) }
                            )
                        }
                        if (state.roleError != null) {
                            Text(state.roleError, color = AlertRed, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text("Cancel", color = TextOnDarkSecondary) }
                },
                confirmButton = {
                    Button(
                        onClick = { onSwitchRole(selectedRole, pinText) },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White)
                    ) { Text("Confirm Role") }
                }
            )
        }

        ActiveModal.PLOT_NAVIGATION -> {
            val context = LocalContext.current
            val plan = remember(state.blockInfo, state.plots, state.currentPlotIdx) {
                ForestryMath.computeNearestNavigationPlan(state.blockInfo, state.plots, state.currentPlotIdx)
            }
            var focusedLegIdx by remember(plan.orderedRemaining) { mutableIntStateOf(0) }
            val activeLeg = plan.legs.getOrNull(focusedLegIdx.coerceIn(0, (plan.legs.size - 1).coerceAtLeast(0)))

            Dialog(
                onDismissRequest = onDismiss,
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    color = MidnightNavyBg,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.5.dp, ForestMintBorder),
                    shadowElevation = 12.dp,
                    modifier = Modifier
                        .fillMaxWidth(0.95f)
                        .heightIn(max = 760.dp)
                        .testTag("plot_navigation_dialog")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Top Dialog Header Bar
                        Surface(color = DesignCardInner) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Navigation, contentDescription = null, tint = AmberGoldBright, modifier = Modifier.size(22.dp))
                                    Column {
                                        Text(
                                            text = "NEAREST SAMPLE PLOT NAVIGATION",
                                            color = Color.White,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 14.sp
                                        )
                                        Text(
                                            text = if (plan.hasPlannedPlots) {
                                                "Shortest route from current position to next unvisited plot"
                                            } else {
                                                "Random sample plot navigation requires planned boundary plots"
                                            },
                                            color = Color(0xFFD1FAE5),
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                IconButton(onClick = onDismiss) {
                                    Icon(Icons.Default.Close, contentDescription = "Close navigation", tint = Color.White)
                                }
                            }
                        }

                        if (!plan.hasPlannedPlots) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Default.Map, contentDescription = null, tint = AmberGoldBright, modifier = Modifier.size(44.dp))
                                Text(
                                    text = "No Random / Planned Sample Plots Found",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = AmberGoldBright,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "First mark your plantation boundary and generate optimal/random sample plots in GPS Boundary Mapping. Live shortest-route distance and bearing navigation will appear here automatically.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextOnDarkSecondary,
                                    textAlign = TextAlign.Center
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = onDismiss,
                                        border = BorderStroke(1.dp, CardDarkBorder),
                                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                                    ) { Text("Close", color = TextOnDarkPrimary) }
                                    Button(
                                        onClick = {
                                            onDismiss()
                                            onGoToBoundaryMap()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White),
                                        modifier = Modifier.weight(1.4f).minimumInteractiveComponentSize()
                                    ) { Text("Open Boundary Map", fontWeight = FontWeight.Bold) }
                                }
                            }
                        } else if (activeLeg != null) {
                            val target = activeLeg.plot
                            val origin = plan.origin
                            val directDist = if (origin != null) ForestryMath.haversineM(origin.lat, origin.lng, target.lat, target.lng) else activeLeg.legDistanceM
                            val directBrg = if (origin != null) ForestryMath.calcBearingDeg(origin.lat, origin.lng, target.lat, target.lng) else activeLeg.legBearingDeg
                            val directDir = ForestryMath.bearingToDir(directBrg)
                            val walkMin = max(1, ((directDist / 66.67).roundToInt()))
                            val distDisplay = if (directDist < 1000.0) {
                                "${directDist.roundToInt()} m"
                            } else {
                                "${String.format(Locale.US, "%.2f", directDist / 1000.0)} km (${directDist.roundToInt()} m)"
                            }

                            Column(
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .verticalScroll(rememberScrollState())
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // 1. Large Prominent Distance, Compass Bearing & Path Hero Card
                                Surface(
                                    color = MidnightHeaderBg,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(2.dp, Color(0xFF38BDF8))
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Surface(
                                                    color = if (activeLeg.isNearestTarget) EmeraldButton else NavSkyBlue,
                                                    shape = RoundedCornerShape(6.dp)
                                                ) {
                                                    Text(
                                                        text = when {
                                                            plan.allPlannedAssessed -> "ALL PLOTS ASSESSED • TARGET PLOT ${target.plotNo}"
                                                            activeLeg.isNearestTarget -> "NEAREST NEXT SAMPLE PLOT (SHORTEST ROUTE #1)"
                                                            else -> "SHORTEST ROUTE STOP #${focusedLegIdx + 1}"
                                                        },
                                                        color = Color.White,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                    )
                                                }
                                                Text(
                                                    text = "Plot ${target.plotNo}  (PL-${target.plotNo.toString().padStart(3, '0')})",
                                                    color = Color.White,
                                                    fontSize = 20.sp,
                                                    lineHeight = 25.sp,
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                                if (directDist >= 1000.0) {
                                                    Text(
                                                        text = "${String.format(Locale.US, "%.2f", directDist / 1000.0)} km",
                                                        color = AmberGoldBright,
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontSize = 22.sp,
                                                        lineHeight = 26.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        maxLines = 1
                                                    )
                                                    Text(
                                                        text = "(${directDist.roundToInt()} m)",
                                                        color = Color(0xFFFDE68A),
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontSize = 13.sp,
                                                        lineHeight = 16.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1
                                                    )
                                                } else {
                                                    Text(
                                                        text = distDisplay,
                                                        color = AmberGoldBright,
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontSize = 24.sp,
                                                        lineHeight = 28.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        maxLines = 1
                                                    )
                                                }
                                                Text(
                                                    text = "Heading: ${directBrg.roundToInt()}° $directDir • ~$walkMin min",
                                                    color = Color(0xFF7DD3FC),
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontSize = 13.sp,
                                                    lineHeight = 18.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }

                                            // Tappable Visual Compass Direction Dial -> opens 2s Full-Screen Live Compass
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .size(82.dp)
                                                        .clip(CircleShape)
                                                        .background(DesignCardOuter)
                                                        .border(2.dp, Color(0xFF38BDF8), CircleShape)
                                                        .clickable { onOpenFullCompass(target.plotNo) }
                                                        .testTag("nav_compass_touch_trigger")
                                                ) {
                                                    Canvas(modifier = Modifier.size(62.dp)) {
                                                        val c = Offset(size.width / 2f, size.height / 2f)
                                                        drawCircle(Color(0xFF1E293B), radius = size.minDimension / 2f, center = c)
                                                        rotate(degrees = directBrg.toFloat(), pivot = c) {
                                                            val arrowPath = Path().apply {
                                                                moveTo(c.x, c.y - size.minDimension * 0.42f)
                                                                lineTo(c.x + size.minDimension * 0.16f, c.y + size.minDimension * 0.18f)
                                                                lineTo(c.x, c.y + size.minDimension * 0.05f)
                                                                lineTo(c.x - size.minDimension * 0.16f, c.y + size.minDimension * 0.18f)
                                                                close()
                                                            }
                                                            drawPath(arrowPath, Color(0xFFFCD34D))
                                                        }
                                                    }
                                                    Text(
                                                        text = "N",
                                                        color = ForestMintBorder,
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 3.dp)
                                                    )
                                                }
                                                Text(
                                                    text = "TAP COMPASS",
                                                    color = Color(0xFF7DD3FC),
                                                    fontSize = 8.sp,
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                            }
                                        }

                                        HorizontalDivider(color = CardDarkBorder)

                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                            Surface(
                                                color = FieldDarkSurface,
                                                shape = RoundedCornerShape(8.dp),
                                                border = BorderStroke(1.dp, CardDarkBorder),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Column(modifier = Modifier.padding(8.dp)) {
                                                    Text("FROM (${plan.originLabel.uppercase()})", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF7DD3FC))
                                                    Text(
                                                        text = origin?.let {
                                                            if (!it.easting.isNullOrBlank()) "E ${it.easting} / N ${it.northing}" else "${it.lat}, ${it.lng}"
                                                        } ?: "—",
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.sp,
                                                        color = Color.White
                                                    )
                                                    if (origin != null) {
                                                        Text(
                                                            text = "${String.format(Locale.US, "%.5f", origin.lat)}, ${String.format(Locale.US, "%.5f", origin.lng)}",
                                                            fontFamily = JetBrainsMonoFontFamily,
                                                            fontSize = 10.sp,
                                                            color = TextOnDarkSecondary
                                                        )
                                                    }
                                                }
                                            }
                                            Surface(
                                                color = DesignCardOuter,
                                                shape = RoundedCornerShape(8.dp),
                                                border = BorderStroke(1.dp, ForestMintBorder),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Column(modifier = Modifier.padding(8.dp)) {
                                                    Text("TARGET (PLOT ${target.plotNo})", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = ForestMintBorder)
                                                    Text(
                                                        text = if (target.easting.isNotBlank()) "E ${target.easting} / N ${target.northing}" else "${target.lat}, ${target.lng}",
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.sp,
                                                        color = AmberGoldBright
                                                    )
                                                    Text(
                                                        text = "${String.format(Locale.US, "%.5f", target.lat)}, ${String.format(Locale.US, "%.5f", target.lng)}",
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontSize = 10.sp,
                                                        color = Color(0xFFD1FAE5)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // 2. Large Interactive Map with Full Boundary + Shortest Path + Live Zoom
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = CardDarkSurface),
                                    border = BorderStroke(1.dp, CardDarkBorder),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                MapLayerMode.entries.forEach { layer ->
                                                    val sel = state.mapLayer == layer
                                                    FilterChip(
                                                        selected = sel,
                                                        onClick = { onSetMapLayer(layer) },
                                                        colors = stcFilterChipColors(),
                                                        border = stcFilterChipBorder(sel),
                                                        label = {
                                                            Text(
                                                                when (layer) {
                                                                    MapLayerMode.SATELLITE -> "Sat"
                                                                    MapLayerMode.HYBRID -> "Hybrid"
                                                                },
                                                                fontSize = 11.sp,
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                        }
                                                    )
                                                }
                                            }
                                            Surface(
                                                color = DesignCardInner,
                                                shape = RoundedCornerShape(6.dp),
                                                border = BorderStroke(1.dp, EmeraldButton)
                                            ) {
                                                Text(
                                                    text = "Total Route: ${plan.totalShortestDistM.roundToInt()} m (${String.format(Locale.US, "%.2f", plan.totalShortestDistM / 1000.0)} km)",
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = AmberGoldBright,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }

                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(280.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .border(1.5.dp, CardDarkBorder, RoundedCornerShape(10.dp))
                                                .background(MidnightNavyBg)
                                        ) {
                                            GoogleMapsSatelliteView(
                                                boundary = state.blockInfo.boundaryCoords,
                                                kmlPointMarkers = state.blockInfo.kmlPointMarkers,
                                                orderedPlots = plan.orderedRemaining,
                                                selectedPlotNo = target.plotNo,
                                                userLoc = plan.origin,
                                                mapLayer = state.mapLayer,
                                                allowPartialBoundary = false,
                                                onSetMapLayer = onSetMapLayer,
                                                onLocateClick = onCaptureUserStartGps,
                                                modifier = Modifier.fillMaxSize(),
                                                testTagName = "nav_modal_google_satellite_map"
                                            )
                                        }
                                    }
                                }

                                // 3. Complete Step-by-Step Shortest Path Details
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = CardDarkSurface),
                                    border = BorderStroke(1.dp, CardDarkBorder),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("SHORTEST WALKING SEQUENCE", style = MaterialTheme.typography.titleSmall, color = TextOnDarkPrimary)
                                            if (plan.completedPlotNos.isNotEmpty()) {
                                                Text(
                                                    text = "Done: ${plan.completedPlotNos.sorted().joinToString(",") { "P$it" }}",
                                                    fontSize = 11.sp,
                                                    color = ForestMintBorder,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        plan.legs.forEachIndexed { idx, leg ->
                                            val sel = idx == focusedLegIdx
                                            Surface(
                                                color = if (sel) CursorBlueSoft else FieldDarkSurface,
                                                shape = RoundedCornerShape(8.dp),
                                                border = BorderStroke(1.dp, if (sel) Color(0xFF38BDF8) else CardDarkBorder),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { focusedLegIdx = idx }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "#${idx + 1} • Plot ${leg.plot.plotNo}" + if (leg.isNearestTarget) " (NEAREST)" else "",
                                                            fontWeight = FontWeight.ExtraBold,
                                                            fontSize = 13.sp,
                                                            color = if (leg.isNearestTarget) AmberGoldBright else Color.White
                                                        )
                                                        Text(
                                                            text = "Leg: ${leg.legDistanceM.roundToInt()} m (${leg.legBearingDeg.roundToInt()}° ${leg.legCompassDir})  •  Total: ${leg.cumulativeDistanceM.roundToInt()} m",
                                                            fontFamily = JetBrainsMonoFontFamily,
                                                            fontSize = 11.sp,
                                                            color = Color(0xFF7DD3FC)
                                                        )
                                                        Text(
                                                            text = if (leg.plot.easting.isNotBlank()) "EPSG:5234 E ${leg.plot.easting} / N ${leg.plot.northing}" else "${leg.plot.lat}, ${leg.plot.lng}",
                                                            fontFamily = JetBrainsMonoFontFamily,
                                                            fontSize = 10.sp,
                                                            color = TextOnDarkSecondary
                                                        )
                                                    }
                                                    FilledTonalButton(
                                                        onClick = {
                                                            onDismiss()
                                                            onUsePlotInSurvey(leg.plot.plotNo)
                                                        },
                                                        colors = ButtonDefaults.filledTonalButtonColors(
                                                            containerColor = EmeraldButton,
                                                            contentColor = Color.White
                                                        ),
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                                    ) {
                                                        Text("Open", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Sticky Bottom Action Bar inside Large Modal
                            Surface(color = MidnightHeaderBg, border = BorderStroke(1.dp, CardDarkBorder)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onCaptureUserStartGps,
                                        border = BorderStroke(1.dp, NavSkyBlue),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(0.9f).minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Default.MyLocation, contentDescription = null, tint = Color(0xFF7DD3FC), modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("My GPS", fontSize = 11.sp, color = Color.White, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val originPart = if (origin != null) "origin=${origin.lat},${origin.lng}&" else ""
                                            val uri = Uri.parse("https://www.google.com/maps/dir/?api=1&${originPart}destination=${target.lat},${target.lng}&travelmode=walking")
                                            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                        },
                                        border = BorderStroke(1.dp, NavSkyBlue),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(0.9f).minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Default.Navigation, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Maps", fontSize = 11.sp, color = Color.White, maxLines = 1)
                                    }
                                    Button(
                                        onClick = {
                                            onDismiss()
                                            onUsePlotInSurvey(target.plotNo)
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1.4f).minimumInteractiveComponentSize()
                                    ) {
                                        Text("Arrived — Plot ${target.plotNo}", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        ActiveModal.SAVED_INVENTORIES -> {
            val df = remember { java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
            val currentPlantation = state.blockInfo.plantation.trim()
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = CardDarkSurface,
                titleContentColor = TextOnDarkPrimary,
                textContentColor = TextOnDarkPrimary,
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.FolderSpecial, contentDescription = null, tint = ForestMintBorder)
                        Text("Saved Plantation Inventories (${state.savedInventories.size})")
                    }
                },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onSaveCurrentInventoryNow,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("save_current_inventory_btn")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (currentPlantation.isNotEmpty()) "Save \"$currentPlantation\" Now" else "Save Current Inventory",
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Surface(
                            color = Color(0xFF132234),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFF0284C7)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.LaptopWindows, contentDescription = null, tint = Color(0xFF7DD3FC), modifier = Modifier.size(16.dp))
                                    Text(
                                        text = stringResource(R.string.pc_transfer_title),
                                        color = Color(0xFF7DD3FC),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 12.sp
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.pc_transfer_desc),
                                    color = TextOnDarkSecondary,
                                    fontSize = 11.sp
                                )
                                Button(
                                    onClick = onExportFullBackupForPc,
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7), contentColor = Color.White),
                                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("export_windows_backup_btn")
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.export_all_for_pc), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onExportSingleSurvey,
                                        border = BorderStroke(1.dp, CardDarkBorder),
                                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("export_single_survey_btn")
                                    ) {
                                        Text(stringResource(R.string.export_current_survey), color = TextOnDarkPrimary, fontSize = 10.sp, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = onImportBackupOrSurvey,
                                        border = BorderStroke(1.dp, ForestMintBorder),
                                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("import_backup_or_survey_btn")
                                    ) {
                                        Text(stringResource(R.string.import_backup_or_survey), color = ForestMintBorder, fontSize = 10.sp, maxLines = 1)
                                    }
                                }
                            }
                        }

                        if (state.savedInventories.isEmpty()) {
                            Surface(
                                color = FieldDarkSurface,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, CardDarkBorder)
                            ) {
                                Text(
                                    text = "No permanently saved plantation inventories yet. Enter a Plantation Name and survey data to auto-save permanently.",
                                    color = TextOnDarkSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        } else {
                            state.savedInventories.forEach { inv ->
                                val isCurrent = inv.id == state.activeInventoryId
                                Surface(
                                    color = if (isCurrent) DesignCardOuter else FieldDarkSurface,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (isCurrent) ForestMintBorder else CardDarkBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = inv.plantationName + if (isCurrent) " (Active)" else "",
                                                color = if (isCurrent) ForestMintBorder else Color.White,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 13.sp
                                            )
                                            Text(
                                                text = "Block: ${inv.blockName.ifBlank { "—" }} • ${inv.extentHa} ha • ${inv.plotCount} plots",
                                                color = TextOnDarkSecondary,
                                                fontSize = 11.sp
                                            )
                                            Text(
                                                text = "Updated: ${df.format(java.util.Date(inv.updatedAtMillis))}",
                                                color = Color(0xFF94A3B8),
                                                fontSize = 10.sp
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            if (!isCurrent) {
                                                FilledTonalButton(
                                                    onClick = { onLoadSavedInventory(inv.id) },
                                                    colors = ButtonDefaults.filledTonalButtonColors(
                                                        containerColor = EmeraldButton,
                                                        contentColor = Color.White
                                                    ),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                                ) { Text("Open", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                            }
                                            IconButton(onClick = { onDeleteSavedInventory(inv.id) }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Delete inventory", tint = AlertRed, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = onDismiss) { Text("Close", color = ForestMintBorder) }
                }
            )
        }

        null -> Unit
    }
}
