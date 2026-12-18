package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.data.BlockInfo
import com.example.data.OfficerRole
import com.example.data.SurveyStep
import com.example.domain.ForestryMath
import com.example.ui.ForestryUiState
import com.example.ui.components.DesignAndDevelopmentCard
import com.example.ui.components.StcAutoDateField
import com.example.ui.components.StcCapitalizedTextField
import com.example.ui.components.StcFreeDecimalField
import com.example.ui.theme.*
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Step 1: General Plantation & Block Topics, Survey Officers Certification (with strict Coupe Officer guard),
 * and optional Stratified Pinus Under-Bark Volume breakdown.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TopicsScreen(
    state: ForestryUiState,
    onUpdateBlockInfo: ((BlockInfo) -> BlockInfo) -> Unit,
    onUpdateSignature: (roleKey: String, field: String, value: String) -> Unit,
    onToggleStratification: (Boolean) -> Unit,
    onUpdateStratum: (Int, (com.example.data.PinusStratum) -> com.example.data.PinusStratum) -> Unit,
    onAddStratum: () -> Unit,
    onRemoveStratum: (Int) -> Unit,
    onGoToStep: (SurveyStep) -> Unit,
    onOpenRoleSwitch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val b = state.blockInfo
    val isPinus = b.primarySpecies.contains("pinus", ignoreCase = true)
    val stratSummary = remember(b, state.plots) {
        ForestryMath.calculateStratifiedPinusSummary(b, state.plots)
    }
    val focusManager = LocalFocusManager.current

    // Chained FocusRequesters so Enter always advances cleanly to the next field
    val divisionFocus = remember { FocusRequester() }
    val rangeFocus = remember { FocusRequester() }
    val beatFocus = remember { FocusRequester() }
    val plantationFocus = remember { FocusRequester() }
    val blockFocus = remember { FocusRequester() }
    val subBlockFocus = remember { FocusRequester() }
    val speciesFocus = remember { FocusRequester() }
    val otherSpeciesFocus = remember { FocusRequester() }
    val extentFocus = remember { FocusRequester() }
    val fellingFocus = remember { FocusRequester() }
    val co1NameFocus = remember { FocusRequester() }
    val co1DateFocus = remember { FocusRequester() }
    val co2NameFocus = remember { FocusRequester() }
    val co2DateFocus = remember { FocusRequester() }
    val armNameFocus = remember { FocusRequester() }
    val armDateFocus = remember { FocusRequester() }
    val drmNameFocus = remember { FocusRequester() }
    val drmDateFocus = remember { FocusRequester() }

    val canArm = state.activeRole.canAccessArm
    val canAdmin = state.activeRole.canAccessAdmin

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MidnightNavyBg)
            .imePadding(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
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
                            Text(
                                text = "GENERAL PLANTATION & BLOCK TOPICS",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextOnDarkPrimary
                            )
                            Text(
                                text = "Populates all STC/F1/1 & STC/F1/2 A4 reports automatically.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextOnDarkSecondary
                            )
                        }
                        Surface(
                            color = DesignCardInner,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, EmeraldButton)
                        ) {
                            Text(
                                text = "Step 1 of 3",
                                style = MaterialTheme.typography.labelMedium,
                                color = ForestMintBorder,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = CardDarkBorder)

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StcCapitalizedTextField(
                            label = "Division *",
                            value = b.division,
                            placeholder = "e.g. Ratnapura",
                            onValueChange = { v -> onUpdateBlockInfo { it.copy(division = v) } },
                            focusRequester = divisionFocus,
                            nextFocus = rangeFocus,
                            modifier = Modifier.weight(1f).testTag("division_input")
                        )
                        StcCapitalizedTextField(
                            label = "Range *",
                            value = b.range,
                            placeholder = "e.g. Kalawana",
                            onValueChange = { v -> onUpdateBlockInfo { it.copy(range = v) } },
                            focusRequester = rangeFocus,
                            nextFocus = beatFocus,
                            modifier = Modifier.weight(1f).testTag("range_input")
                        )
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StcCapitalizedTextField(
                            label = "Beat",
                            value = b.beat,
                            placeholder = "e.g. Kudawa",
                            onValueChange = { v -> onUpdateBlockInfo { it.copy(beat = v) } },
                            focusRequester = beatFocus,
                            nextFocus = plantationFocus,
                            modifier = Modifier.weight(1f)
                        )
                        StcCapitalizedTextField(
                            label = "Plantation Name *",
                            value = b.plantation,
                            placeholder = "e.g. Sinharaja B-II",
                            onValueChange = { v -> onUpdateBlockInfo { it.copy(plantation = v) } },
                            focusRequester = plantationFocus,
                            nextFocus = blockFocus,
                            modifier = Modifier.weight(1f).testTag("plantation_input")
                        )
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StcCapitalizedTextField(
                            label = "Block No / Name *",
                            value = b.block,
                            placeholder = "e.g. Block 04-A",
                            onValueChange = { v -> onUpdateBlockInfo { it.copy(block = v) } },
                            focusRequester = blockFocus,
                            nextFocus = subBlockFocus,
                            modifier = Modifier.weight(1f).testTag("block_input")
                        )
                        StcCapitalizedTextField(
                            label = "Sub Block",
                            value = b.subBlock,
                            placeholder = "e.g. SB-01",
                            onValueChange = { v -> onUpdateBlockInfo { it.copy(subBlock = v) } },
                            focusRequester = subBlockFocus,
                            nextFocus = speciesFocus,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    StcCapitalizedTextField(
                        label = "Primary Timber Species *",
                        value = b.primarySpecies,
                        placeholder = "Type timber species (e.g. Pinus Caribaea)",
                        onValueChange = { v -> onUpdateBlockInfo { it.copy(primarySpecies = v) } },
                        focusRequester = speciesFocus,
                        nextFocus = otherSpeciesFocus,
                        modifier = Modifier.fillMaxWidth().testTag("species_input")
                    )

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StcCapitalizedTextField(
                            label = "Other Species",
                            value = b.otherSpecies,
                            placeholder = "Optional",
                            onValueChange = { v -> onUpdateBlockInfo { it.copy(otherSpecies = v) } },
                            focusRequester = otherSpeciesFocus,
                            nextFocus = extentFocus,
                            modifier = Modifier.weight(1f)
                        )
                        StcFreeDecimalField(
                            value = b.extentHa,
                            onValue = { num -> onUpdateBlockInfo { it.copy(extentHa = num) } },
                            label = "Total Extent (ha) *",
                            showZeroAsEmpty = true,
                            boldText = true,
                            focusRequester = extentFocus,
                            nextFocus = fellingFocus,
                            modifier = Modifier.weight(1f).testTag("extent_input")
                        )
                    }

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StcCapitalizedTextField(
                            label = "Felling System",
                            value = b.fellingSystem,
                            placeholder = "Clear Felling System",
                            onValueChange = { v -> onUpdateBlockInfo { it.copy(fellingSystem = v) } },
                            focusRequester = fellingFocus,
                            nextFocus = co1NameFocus,
                            modifier = Modifier.weight(1.3f)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Clear Felling", style = MaterialTheme.typography.labelMedium, color = TextOnDarkSecondary)
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("Yes", "No").forEach { opt ->
                                    val selected = b.clearFelling == opt
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onUpdateBlockInfo { it.copy(clearFelling = opt) } },
                                        colors = stcFilterChipColors(),
                                        border = stcFilterChipBorder(selected),
                                        label = { Text(opt, fontWeight = FontWeight.Bold) }
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = CardDarkBorder)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "SURVEY OFFICERS & CERTIFICATION",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextOnDarkPrimary
                        )
                        if (state.activeRole == OfficerRole.COUPE_OFFICER) {
                            TextButton(onClick = onOpenRoleSwitch) {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = AmberGoldBright, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("ARM / Admin Locked", style = MaterialTheme.typography.labelMedium, color = AmberGoldBright)
                            }
                        }
                    }

                    OfficerCertificationCard(
                        designation = "Coupe Officer 1",
                        record = b.signatures.coupeOfficer1,
                        locked = false,
                        lockReason = null,
                        nameFocus = co1NameFocus,
                        dateFocus = co1DateFocus,
                        nextAfterDateFocus = co2NameFocus,
                        dateImeAction = ImeAction.Next,
                        onDoneAfterDate = null,
                        onNameChange = { onUpdateSignature("coupeOfficer1", "name", it) },
                        onDateChange = { onUpdateSignature("coupeOfficer1", "date", it) }
                    )
                    OfficerCertificationCard(
                        designation = "Coupe Officer 2",
                        record = b.signatures.coupeOfficer2,
                        locked = false,
                        lockReason = null,
                        nameFocus = co2NameFocus,
                        dateFocus = co2DateFocus,
                        nextAfterDateFocus = if (canArm) armNameFocus else null,
                        dateImeAction = if (canArm) ImeAction.Next else ImeAction.Done,
                        onDoneAfterDate = if (!canArm) {
                            { focusManager.clearFocus() }
                        } else null,
                        onNameChange = { onUpdateSignature("coupeOfficer2", "name", it) },
                        onDateChange = { onUpdateSignature("coupeOfficer2", "date", it) }
                    )
                    OfficerCertificationCard(
                        designation = "Assistant Regional Manager",
                        record = b.signatures.assistantRegionalManager,
                        locked = !canArm,
                        lockReason = "Restricted: Requires Assistant Regional Manager or Admin access",
                        nameFocus = armNameFocus,
                        dateFocus = armDateFocus,
                        nextAfterDateFocus = if (canAdmin) drmNameFocus else null,
                        dateImeAction = if (canAdmin) ImeAction.Next else ImeAction.Done,
                        onDoneAfterDate = if (!canAdmin) {
                            { focusManager.clearFocus() }
                        } else null,
                        onNameChange = { onUpdateSignature("assistantRegionalManager", "name", it) },
                        onDateChange = { onUpdateSignature("assistantRegionalManager", "date", it) }
                    )
                    OfficerCertificationCard(
                        designation = "Deputy Regional Manager",
                        record = b.signatures.deputyRegionalManager,
                        locked = !canAdmin,
                        lockReason = "Restricted: Requires Admin (Deputy Regional Manager) access",
                        nameFocus = drmNameFocus,
                        dateFocus = drmDateFocus,
                        nextAfterDateFocus = null,
                        dateImeAction = ImeAction.Done,
                        onDoneAfterDate = { focusManager.clearFocus() },
                        onNameChange = { onUpdateSignature("deputyRegionalManager", "name", it) },
                        onDateChange = { onUpdateSignature("deputyRegionalManager", "date", it) }
                    )

                    Button(
                        onClick = { onGoToStep(SurveyStep.MENU) },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("topics_next_button")
                    ) {
                        Text("Next", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Stratified Pinus Under-Bark Volume (Shown automatically when Pinus is selected)
        if (isPinus) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardDarkSurface),
                    border = BorderStroke(1.5.dp, DesignCardBorder),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "STRATIFIED PINUS UNDER-BARK VOLUME",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = ForestMintBorder
                                )
                                Text(
                                    text = "Split Straight vs. Curved/Slope strata (summed in m³ & ft³).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextOnDarkSecondary
                                )
                            }
                            Switch(
                                checked = b.pinusStratificationEnabled,
                                onCheckedChange = onToggleStratification
                            )
                        }

                        if (b.pinusStratificationEnabled) {
                            b.pinusStrata.forEachIndexed { idx, st ->
                                val sNameFocus = remember(st.id) { FocusRequester() }
                                val sAreaFocus = remember(st.id) { FocusRequester() }
                                val sFormFocus = remember(st.id) { FocusRequester() }
                                val sBarkFocus = remember(st.id) { FocusRequester() }
                                val sSlopeFocus = remember(st.id) { FocusRequester() }

                                Surface(
                                    color = FieldDarkSurface,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, CardDarkBorder)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            StcCapitalizedTextField(
                                                value = st.name,
                                                onValueChange = { v -> onUpdateStratum(idx) { it.copy(name = v) } },
                                                label = "Stratum Name",
                                                focusRequester = sNameFocus,
                                                nextFocus = sAreaFocus,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (b.pinusStrata.size > 1) {
                                                IconButton(onClick = { onRemoveStratum(idx) }) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Remove stratum", tint = AlertRed)
                                                }
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            StcFreeDecimalField(
                                                label = "Area (ha)",
                                                value = st.areaHa,
                                                onValue = { v -> onUpdateStratum(idx) { it.copy(areaHa = v) } },
                                                focusRequester = sAreaFocus,
                                                nextFocus = sFormFocus,
                                                modifier = Modifier.weight(1f)
                                            )
                                            StcFreeDecimalField(
                                                label = "Form (f)",
                                                value = st.formFactor,
                                                onValue = { v -> onUpdateStratum(idx) { it.copy(formFactor = v) } },
                                                focusRequester = sFormFocus,
                                                nextFocus = sBarkFocus,
                                                modifier = Modifier.weight(1f)
                                            )
                                            StcFreeDecimalField(
                                                label = "Bark (%)",
                                                value = st.barkDeductionPct,
                                                onValue = { v -> onUpdateStratum(idx) { it.copy(barkDeductionPct = v) } },
                                                focusRequester = sBarkFocus,
                                                nextFocus = sSlopeFocus,
                                                modifier = Modifier.weight(1f)
                                            )
                                            StcFreeDecimalField(
                                                label = "Slope (°)",
                                                value = st.slopeDegrees,
                                                onValue = { v -> onUpdateStratum(idx) { it.copy(slopeDegrees = v) } },
                                                focusRequester = sSlopeFocus,
                                                imeAction = ImeAction.Done,
                                                onDoneOrNext = { focusManager.clearFocus() },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = onAddStratum,
                                    border = BorderStroke(1.dp, EmeraldButton),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ForestMintBorder)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add Stratum")
                                }
                                if (stratSummary != null) {
                                    Surface(
                                        color = DesignCardInner,
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, DesignCardBorder)
                                    ) {
                                        Text(
                                            text = "Under-Bark: ${String.format(Locale.US, "%.2f", stratSummary.totalUnderBarkM3)} m³ (${String.format(Locale.US, "%,d", stratSummary.totalUnderBarkFt3.roundToInt())} ft³)",
                                            color = AmberGoldBright,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.labelMedium,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Design & Development Attribution Card matching the reference image
        item {
            DesignAndDevelopmentCard()
        }
    }
}

@Composable
private fun OfficerCertificationCard(
    designation: String,
    record: com.example.data.SignatureRecord,
    locked: Boolean,
    lockReason: String?,
    nameFocus: FocusRequester,
    dateFocus: FocusRequester,
    nextAfterDateFocus: FocusRequester?,
    dateImeAction: ImeAction,
    onDoneAfterDate: (() -> Unit)?,
    onNameChange: (String) -> Unit,
    onDateChange: (String) -> Unit
) {
    Surface(
        color = FieldDarkSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (locked) AmberSoftBorder else CardDarkBorder)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(designation, style = MaterialTheme.typography.titleSmall, color = TextOnDarkPrimary)
                if (locked) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Lock, contentDescription = "Locked", tint = AmberGoldBright, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Guarded", style = MaterialTheme.typography.labelMedium, color = AmberGoldBright)
                    }
                }
            }
            if (locked && lockReason != null) {
                Text(lockReason, style = MaterialTheme.typography.bodySmall, color = AmberDarkText)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StcCapitalizedTextField(
                    value = record.name,
                    onValueChange = onNameChange,
                    enabled = !locked,
                    label = "Official Name",
                    focusRequester = nameFocus,
                    nextFocus = dateFocus,
                    imeAction = ImeAction.Next,
                    modifier = Modifier.weight(1.2f)
                )
                StcAutoDateField(
                    value = record.date,
                    onValueChange = onDateChange,
                    enabled = !locked,
                    label = "Date",
                    focusRequester = dateFocus,
                    nextFocus = nextAfterDateFocus,
                    imeAction = dateImeAction,
                    onDoneOrNext = onDoneAfterDate,
                    modifier = Modifier.weight(0.9f)
                )
            }
        }
    }
}
