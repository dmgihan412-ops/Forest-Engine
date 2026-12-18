package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PlotResult
import com.example.data.SurveySignatures
import com.example.domain.ForestryMath
import com.example.ui.ForestryUiState
import com.example.ui.theme.*
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Interactive A4 Forms Print View displaying STC/F1/2, optional STC/F1/2-S (Stratified Pinus),
 * and STC/F1/1 sheets, with native PDF Download, WhatsApp Share, and Print actions.
 */
@Composable
fun ReportPreviewScreen(
    state: ForestryUiState,
    onDownloadPdf: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onPrint: () -> Unit,
    modifier: Modifier = Modifier
) {
    val b = state.blockInfo
    val summary = remember(b, state.plots) { ForestryMath.calculateBlockSummary(b, state.plots) }
    val strat = remember(b, state.plots) { ForestryMath.calculateStratifiedPinusSummary(b, state.plots) }
    val reportPlots = remember(summary, state.plots) {
        summary.plotResults.ifEmpty {
            state.plots.map { PlotResult(it, ForestryMath.recalculatePlotTrees(it).second) }
        }
    }
    val totalPages = remember(b, state.plots) { ForestryMath.getTotalPdfPageCount(b, state.plots) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MidnightNavyBg),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Export Action Bar
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MidnightHeaderBg),
                border = BorderStroke(1.dp, CardDarkBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "STC PDF REPORT & PRINT PACKAGE ($totalPages A4 PAGES)",
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Includes STC/F1/2 Block Summary${if (strat != null) ", STC/F1/2-S Stratified Pinus," else ""} and assessed STC/F1/1 Plot Forms.",
                        color = TextOnDarkSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = onShareWhatsApp,
                            colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = Color.White),
                            modifier = Modifier.weight(1f).testTag("whatsapp_pdf_btn")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("WhatsApp", maxLines = 1)
                        }
                        Button(
                            onClick = onDownloadPdf,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White),
                            modifier = Modifier.weight(1.1f).testTag("download_pdf_btn")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PDF (${totalPages}p)", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onPrint,
                            border = BorderStroke(1.dp, CardDarkBorder),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = FieldDarkSurface, contentColor = Color.White),
                            modifier = Modifier.weight(0.9f).testTag("print_pdf_btn")
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Print", color = Color.White, maxLines = 1)
                        }
                    }
                }
            }
        }

        // Form STC/F1/2
        item {
            A4PaperCard(formCode = "Form: STC/F1/2", title = "SUMMARY OF THE BLOCK OF FOREST PLANTATION") {
                SectionBar("Section 1: Block Information")
                PaperRow("Division:", b.division, "Range:", b.range)
                PaperRow("Beat:", b.beat, "Plantation:", b.plantation)
                PaperRow("Block / Sub:", "${b.block} / ${b.subBlock}", "Extent (ha):", "${String.format(Locale.US, "%.2f", b.extentHa)} ha")
                PaperRow("Primary Species:", b.primarySpecies, "Assessed Plots:", "${summary.assessedCount}")

                Spacer(Modifier.height(8.dp))
                SectionBar("Section 2: Summary of Sample Plots")
                if (summary.plotResults.isEmpty()) {
                    Text("No assessed plots yet.", style = MaterialTheme.typography.bodySmall, color = PaperMuted, modifier = Modifier.padding(8.dp))
                } else {
                    TableHeaderRow(listOf("Plot", "Slope", "Trees", "Dmg", "DBH", "Ht", "BA(m²)", "Vol(m³)"))
                    summary.plotResults.forEach { (plot, calc) ->
                        TableDataRow(
                            listOf(
                                if (plot.isNillPlot) "${plot.plotNo}(N)" else "${plot.plotNo}",
                                "${plot.slopeDegrees.roundToInt()}°",
                                if (plot.isNillPlot) "0" else "${calc.totalTrees}",
                                "${calc.damagedTrees}",
                                String.format(Locale.US, "%.0f", calc.meanDbhCm),
                                String.format(Locale.US, "%.0f", calc.calculatedMeanHeightM),
                                String.format(Locale.US, "%.4f", calc.totalBasalAreaM2),
                                String.format(Locale.US, "%.4f", calc.totalTimberVolumeM3)
                            )
                        )
                    }
                    TableDataRow(
                        listOf(
                            "Avg",
                            "${String.format(Locale.US, "%.1f", summary.avgSlope)}°",
                            String.format(Locale.US, "%.1f", summary.avgTrees),
                            String.format(Locale.US, "%.1f", summary.avgDamaged),
                            String.format(Locale.US, "%.0f", summary.avgMeanDbh),
                            String.format(Locale.US, "%.0f", summary.avgMeanHeight),
                            String.format(Locale.US, "%.4f", summary.avgBA),
                            String.format(Locale.US, "%.4f", summary.avgVol)
                        ),
                        isHighlight = true
                    )
                }

                Spacer(Modifier.height(8.dp))
                SectionBar("Section 3: Block Harvest Estimation (Per Hectare)")
                PaperRow("Damaged %:", "${String.format(Locale.US, "%.2f", summary.damagedPct)}%", "Trees / ha:", "${summary.treesPerHa.roundToInt()}")
                PaperRow("BA / ha:", "${String.format(Locale.US, "%.3f", summary.baPerHa)} m²/ha", "Vol / ha:", "${String.format(Locale.US, "%.3f", summary.volPerHa)} m³/ha")
                PaperRow("Est. Trees:", "${summary.totalHarvestTrees}", "Est. Harvest Vol:", "${String.format(Locale.US, "%,d", summary.totalHarvestVol.roundToInt())} m³")

                Spacer(Modifier.height(8.dp))
                SectionBar("Section 4: Certification & Signatures")
                SignaturesGrid(b.signatures)
            }
        }

        // Optional Form STC/F1/2-S (Stratified Pinus)
        if (strat != null) {
            item {
                A4PaperCard(formCode = "Form: STC/F1/2-S", title = "STRATIFIED PINUS UNDER-BARK VOLUME SUMMARY") {
                    SectionBar("Section 2: Pinus Stratum Under-Bark Breakdown")
                    TableHeaderRow(listOf("Stratum", "Area(ha)", "f", "Bark%", "Plots", "Vol/ha", "Total m³", "Total ft³"))
                    strat.results.forEach { r ->
                        TableDataRow(
                            listOf(
                                r.stratum.name.take(14),
                                String.format(Locale.US, "%.2f", r.stratum.areaHa),
                                String.format(Locale.US, "%.2f", r.stratum.formFactor),
                                "${r.stratum.barkDeductionPct.roundToInt()}%",
                                "${r.assessedCount}",
                                String.format(Locale.US, "%.2f", r.volPerHaUB),
                                String.format(Locale.US, "%.2f", r.stUB),
                                String.format(Locale.US, "%,d", r.stUBFt3.roundToInt())
                            )
                        )
                    }
                    TableDataRow(
                        listOf(
                            "TOTAL",
                            String.format(Locale.US, "%.2f", strat.totalAreaHa),
                            "—", "—",
                            "${summary.assessedCount}",
                            "—",
                            String.format(Locale.US, "%.2f", strat.totalUnderBarkM3),
                            String.format(Locale.US, "%,d", strat.totalUnderBarkFt3.roundToInt())
                        ),
                        isHighlight = true
                    )
                    Spacer(Modifier.height(8.dp))
                    SectionBar("Section 3: Consolidated Under-Bark Volume")
                    PaperRow(
                        "Total Over-Bark:",
                        "${String.format(Locale.US, "%.2f", strat.totalOverBarkM3)} m³",
                        "Under-Bark (ft³):",
                        "${String.format(Locale.US, "%,d", strat.totalUnderBarkFt3.roundToInt())} ft³"
                    )
                    PaperRow(
                        "Under-Bark (m³):",
                        "${String.format(Locale.US, "%.2f", strat.totalUnderBarkM3)} m³",
                        "Strata Area:",
                        "${String.format(Locale.US, "%.2f", strat.totalAreaHa)} ha"
                    )
                }
            }
        }

        // Form STC/F1/1 per Plot & Sheet
        reportPlots.forEach { (plot, calc) ->
            val sheets = ForestryMath.getPlotSheetCount(plot)
            for (sI in 0 until sheets) {
                val stNo = sI * 30 + 1
                val eNo = sI * 30 + 30
                item(key = "f11_${plot.id}_$sI") {
                    A4PaperCard(
                        formCode = "Form: STC/F1/1",
                        title = "PLOT ASSESSMENT FORM — PLOT ${plot.plotNo}" + if (plot.isNillPlot) " [NILL]" else if (sheets > 1) " (${sI + 1}/$sheets)" else ""
                    ) {
                        PaperRow("Plantation:", b.plantation, "Block:", b.block)
                        PaperRow("Radius / FF:", "${plot.plotRadiusM}m / ${plot.formFactor}", "Slope:", "${plot.slopeDegrees}°")
                        PaperRow("GPS (EPSG:5234):", "E ${plot.easting.substringBefore('.').ifBlank { "—" }} / N ${plot.northing.substringBefore('.').ifBlank { "—" }}", "Trees / Vol:", "${calc.totalTrees} / ${String.format(Locale.US, "%.4f", calc.totalTimberVolumeM3)} m³")

                        Spacer(Modifier.height(6.dp))
                        SectionBar("Section 2: Tree Measurements ($stNo–$eNo)")
                        TableHeaderRow(listOf("No", "DBH", "BA", "Vol", "No", "DBH", "BA", "Vol"))
                        for (r in 0 until 15) {
                            val t1 = plot.trees.find { it.treeNo == stNo + r }
                            val t2 = plot.trees.find { it.treeNo == stNo + r + 15 }
                            TableDataRow(
                                listOf(
                                    "${stNo + r}",
                                    if (!plot.isNillPlot && t1?.dbhCm != null) String.format(Locale.US, "%.0f", t1.dbhCm) else "",
                                    if (!plot.isNillPlot && (t1?.basalAreaM2 ?: 0.0) > 0.0) String.format(Locale.US, "%.3f", t1?.basalAreaM2) else "",
                                    if (!plot.isNillPlot && (t1?.timberVolumeM3 ?: 0.0) > 0.0) String.format(Locale.US, "%.3f", t1?.timberVolumeM3) else "",
                                    "${stNo + r + 15}",
                                    if (!plot.isNillPlot && t2?.dbhCm != null) String.format(Locale.US, "%.0f", t2.dbhCm) else "",
                                    if (!plot.isNillPlot && (t2?.basalAreaM2 ?: 0.0) > 0.0) String.format(Locale.US, "%.3f", t2?.basalAreaM2) else "",
                                    if (!plot.isNillPlot && (t2?.timberVolumeM3 ?: 0.0) > 0.0) String.format(Locale.US, "%.3f", t2?.timberVolumeM3) else ""
                                )
                            )
                        }

                        Spacer(Modifier.height(6.dp))
                        SectionBar("Section 3: Mean Height & Dominant DBH")
                        PaperRow("Mean Height (H_mean):", "${calc.calculatedMeanHeightM.roundToInt()} m", "Total BA:", "${String.format(Locale.US, "%.4f", calc.totalBasalAreaM2)} m²")
                        Spacer(Modifier.height(6.dp))
                        SignaturesGrid(b.signatures)
                    }
                }
            }
        }
    }
}

@Composable
private fun A4PaperCard(formCode: String, title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        color = Color.White,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, Color(0xFF94A3B8)),
        shadowElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formCode, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color.Black)
                Text("State Timber Corporation", fontSize = 11.sp, color = PaperMuted)
            }
            Text(
                text = title,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp,
                color = Color.Black,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
            )
            content()
        }
    }
}

@Composable
private fun SectionBar(title: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFE5E7EB))
            .border(0.7.dp, Color.Black)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color.Black)
    }
}

@Composable
private fun PaperRow(l1: String, v1: String, l2: String, v2: String) {
    Row(modifier = Modifier.fillMaxWidth().border(0.5.dp, Color.Black)) {
        Text("$l1 $v1", fontSize = 11.sp, color = Color.Black, modifier = Modifier.weight(1f).padding(4.dp))
        Box(modifier = Modifier.width(0.5.dp).height(24.dp).background(Color.Black))
        Text("$l2 $v2", fontSize = 11.sp, color = Color.Black, modifier = Modifier.weight(1f).padding(4.dp))
    }
}

@Composable
private fun TableHeaderRow(headers: List<String>) {
    Row(modifier = Modifier.fillMaxWidth().background(Color(0xFFF3F4F6)).border(0.5.dp, Color.Black)) {
        headers.forEach { h ->
            Text(
                text = h,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                color = Color.Black,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).padding(vertical = 4.dp, horizontal = 1.dp)
            )
        }
    }
}

@Composable
private fun TableDataRow(cells: List<String>, isHighlight: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isHighlight) Color(0xFFE5E7EB) else Color.White)
            .border(0.5.dp, Color.Black)
    ) {
        cells.forEach { c ->
            Text(
                text = c,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = if (isHighlight) FontWeight.Bold else FontWeight.Normal,
                fontSize = 9.sp,
                color = Color.Black,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.weight(1f).padding(vertical = 3.dp, horizontal = 1.dp)
            )
        }
    }
}

@Composable
private fun SignaturesGrid(sigs: SurveySignatures) {
    val items = listOf(
        "Coupe Officer 1" to sigs.coupeOfficer1,
        "Coupe Officer 2" to sigs.coupeOfficer2,
        "Assistant Regional Manager" to sigs.assistantRegionalManager,
        "Deputy Regional Manager" to sigs.deputyRegionalManager
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
        items.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                pair.forEach { (role, rec) ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .border(0.7.dp, Color.Black)
                            .padding(6.dp)
                    ) {
                        Text(role, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = Color.Black)
                        Text("Name: ${rec.name.ifBlank { "________" }}", fontSize = 9.sp, color = Color.Black)
                        Text("Date: ${rec.date.ifBlank { "______" }}", fontSize = 9.sp, color = Color.Black)
                        Text("Sign: ${rec.signature}", fontSize = 9.sp, color = PaperMuted)
                    }
                }
            }
        }
    }
}
