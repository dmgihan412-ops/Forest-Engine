package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.domain.ForestryMath
import com.example.ui.ForestryUiState
import com.example.ui.components.StcAutoDateField
import com.example.ui.components.StcCapitalizedTextField
import com.example.ui.theme.*
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Assistant Regional Manager (ARM) and Admin (Deputy Regional Manager) Interface.
 * Strictly restriction-guarded against Coupe Officer role access.
 */
@Composable
fun RestrictedArmAdminScreen(
    state: ForestryUiState,
    onUpdateSignature: (roleKey: String, field: String, value: String) -> Unit,
    onToggleAdminAuditLock: () -> Unit,
    onOpenRoleSwitch: () -> Unit,
    onReturnToDataEntry: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Hard UI-level guard in addition to ViewModel-level guard
    if (!state.activeRole.canAccessArm) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MidnightNavyBg)
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDarkSurface),
                border = BorderStroke(2.dp, AlertRed),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(color = AlertRedSoft, shape = RoundedCornerShape(999.dp)) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = "Access Restricted",
                            tint = AlertRed,
                            modifier = Modifier.padding(14.dp).size(32.dp)
                        )
                    }
                    Text(
                        text = "ACCESS RESTRICTED",
                        style = MaterialTheme.typography.titleLarge,
                        color = AlertRed
                    )
                    Text(
                        text = "Active Designation: ${state.activeRole.designation}",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextOnDarkPrimary
                    )
                    Text(
                        text = "Coupe Officer role is strictly restriction-guarded from accessing Assistant Regional Manager and Admin interfaces.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextOnDarkSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = onReturnToDataEntry,
                            border = BorderStroke(1.dp, CardDarkBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextOnDarkPrimary)
                        ) {
                            Text("Back to Survey")
                        }
                        Button(
                            onClick = onOpenRoleSwitch,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White)
                        ) {
                            Text("Authorize Role")
                        }
                    }
                }
            }
        }
        return
    }

    val summary = remember(state.blockInfo, state.plots) {
        ForestryMath.calculateBlockSummary(state.blockInfo, state.plots)
    }
    val armRec = state.blockInfo.signatures.assistantRegionalManager
    val drmRec = state.blockInfo.signatures.deputyRegionalManager
    val focusManager = LocalFocusManager.current

    val armNameFocus = remember { FocusRequester() }
    val armDateFocus = remember { FocusRequester() }
    val drmNameFocus = remember { FocusRequester() }
    val drmDateFocus = remember { FocusRequester() }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MidnightNavyBg)
            .imePadding(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MidnightHeaderBg),
                border = BorderStroke(1.dp, CardDarkBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (state.activeRole.canAccessAdmin) "ADMIN & ARM CONSOLE" else "ASSISTANT REGIONAL MANAGER REVIEW",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Authorized Role: ${state.activeRole.designation}",
                            color = ForestMintBorder,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenRoleSwitch,
                        border = BorderStroke(1.dp, EmeraldButton)
                    ) {
                        Text("Switch Role", color = ForestMintBorder)
                    }
                }
            }
        }

        // Executive Block Metrics for ARM Review
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDarkSurface),
                border = BorderStroke(1.dp, CardDarkBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = EmeraldButton)
                        Text("ARM HARVEST VERIFICATION SUMMARY", style = MaterialTheme.typography.titleSmall, color = TextOnDarkPrimary)
                    }
                    Text(
                        text = "Plantation: ${state.blockInfo.plantation.ifBlank { "—" }} | Block: ${state.blockInfo.block.ifBlank { "—" }} | Extent: ${state.blockInfo.extentHa} ha",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextOnDarkSecondary
                    )
                    Text(
                        text = "Assessed Plots: ${summary.assessedCount} | Volume/ha: ${String.format(Locale.US, "%.3f", summary.volPerHa)} m³/ha | Est. Harvest: ${summary.totalHarvestVol.roundToInt()} m³",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.bodySmall,
                        color = ForestMintBorder
                    )
                }
            }
        }

        // ARM Certification Section
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDarkSurface),
                border = BorderStroke(1.dp, DesignCardBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Assistant Regional Manager Certification", style = MaterialTheme.typography.titleSmall, color = ForestMintBorder)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StcCapitalizedTextField(
                            value = armRec.name,
                            onValueChange = { onUpdateSignature("assistantRegionalManager", "name", it) },
                            label = "Assistant Regional Manager Name",
                            focusRequester = armNameFocus,
                            nextFocus = armDateFocus,
                            imeAction = ImeAction.Next,
                            modifier = Modifier.weight(1.2f).testTag("arm_name_input")
                        )
                        StcAutoDateField(
                            value = armRec.date,
                            onValueChange = { onUpdateSignature("assistantRegionalManager", "date", it) },
                            label = "Approval Date",
                            focusRequester = armDateFocus,
                            nextFocus = if (state.activeRole.canAccessAdmin) drmNameFocus else null,
                            imeAction = if (state.activeRole.canAccessAdmin) ImeAction.Next else ImeAction.Done,
                            onDoneOrNext = if (!state.activeRole.canAccessAdmin) {
                                { focusManager.clearFocus() }
                            } else null,
                            modifier = Modifier.weight(0.9f)
                        )
                    }
                }
            }
        }

        // Admin / Deputy Regional Manager Controls (Restricted if only ARM)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDarkSurface),
                border = BorderStroke(1.dp, if (state.activeRole.canAccessAdmin) NavSkyBlue else AmberSoftBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = if (state.activeRole.canAccessAdmin) Color(0xFF38BDF8) else AmberGoldBright)
                            Text("Admin / Deputy Regional Manager", style = MaterialTheme.typography.titleSmall, color = TextOnDarkPrimary)
                        }
                        if (!state.activeRole.canAccessAdmin) {
                            Text("Admin Only", style = MaterialTheme.typography.labelMedium, color = AmberGoldBright)
                        }
                    }

                    if (state.activeRole.canAccessAdmin) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Lock Survey Edits for Coupe Officer", style = MaterialTheme.typography.bodyMedium, color = TextOnDarkPrimary)
                            Switch(
                                checked = state.isAdminAuditLocked,
                                onCheckedChange = { onToggleAdminAuditLock() }
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StcCapitalizedTextField(
                                value = drmRec.name,
                                onValueChange = { onUpdateSignature("deputyRegionalManager", "name", it) },
                                label = "Deputy Regional Manager Name",
                                focusRequester = drmNameFocus,
                                nextFocus = drmDateFocus,
                                imeAction = ImeAction.Next,
                                modifier = Modifier.weight(1.2f)
                            )
                            StcAutoDateField(
                                value = drmRec.date,
                                onValueChange = { onUpdateSignature("deputyRegionalManager", "date", it) },
                                label = "Final Date",
                                focusRequester = drmDateFocus,
                                imeAction = ImeAction.Done,
                                onDoneOrNext = { focusManager.clearFocus() },
                                modifier = Modifier.weight(0.9f)
                            )
                        }
                    } else {
                        Text(
                            "Deputy Regional Manager certification and Audit Lock controls require Admin authorization.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextOnDarkSecondary
                        )
                    }
                }
            }
        }
    }
}
