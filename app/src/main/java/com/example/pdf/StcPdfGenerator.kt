package com.example.pdf

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.BlockInfo
import com.example.data.PlotData
import com.example.data.PlotResult
import com.example.data.SurveySignatures
import com.example.domain.ForestryMath
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Generates official A4 (595 x 842 pt) PDF reports for:
 * - STC/F1/2 (Block Summary)
 * - STC/F1/2-S (Stratified Pinus Under-Bark Summary)
 * - STC/F1/1 (Plot Assessment Forms)
 * Supports Downloads export, WhatsApp / Share Sheet via FileProvider, and native Android PrintManager.
 */
object StcPdfGenerator {

    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 22.68f
    private const val CONTENT_W = PAGE_W - MARGIN * 2f

    private enum class Align { LEFT, CENTER, RIGHT }

    private class Paints {
        val regular = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.SERIF
            textSize = 8.8f
        }
        val bold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textSize = 8.8f
        }
        val italic = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
            textSize = 8.5f
        }
        val mono = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.MONOSPACE
            textSize = 8.5f
        }
        val monoBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = 8.8f
        }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 0.6f
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
    }

    fun getPdfFilename(blockInfo: BlockInfo): String {
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val tag = blockInfo.block.ifBlank { blockInfo.plantation.ifBlank { "Survey" } }
            .trim()
            .replace(Regex("[^a-zA-Z0-9_-]+"), "_")
            .trim('_')
            .ifBlank { "Survey" }
        return "STC_Forestry_Reports_${tag}_$dateStr.pdf"
    }

    fun generatePdfBytes(blockInfo: BlockInfo, plots: List<PlotData>): Pair<ByteArray, Int> {
        val doc = PdfDocument()
        val paints = Paints()
        val summary = ForestryMath.calculateBlockSummary(blockInfo, plots)
        val assessed = summary.plotResults
        val strat = ForestryMath.calculateStratifiedPinusSummary(blockInfo, plots)
        val targets = assessed.ifEmpty {
            plots.map { PlotResult(it, ForestryMath.recalculatePlotTrees(it).second) }
        }

        var pageNum = 1

        // 1. Form STC/F1/2
        run {
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum++).create()
            val page = doc.startPage(pageInfo)
            drawFormF12(page.canvas, paints, blockInfo, summary)
            doc.finishPage(page)
        }

        // 2. Optional Form STC/F1/2-S (Stratified Pinus)
        if (strat != null) {
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum++).create()
            val page = doc.startPage(pageInfo)
            drawFormF12S(page.canvas, paints, blockInfo, summary.assessedCount, strat)
            doc.finishPage(page)
        }

        // 3. Form STC/F1/1 per assessed plot & sheet
        targets.forEach { result ->
            val plot = result.plot
            val calc = result.calc
            val sheets = ForestryMath.getPlotSheetCount(plot)
            for (sheetIdx in 0 until sheets) {
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum++).create()
                val page = doc.startPage(pageInfo)
                drawFormF11(page.canvas, paints, blockInfo, plot, calc, sheetIdx, sheets)
                doc.finishPage(page)
            }
        }

        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        val totalPages = pageNum - 1
        doc.close()
        return out.toByteArray() to totalPages
    }

    private fun drawFormF12(
        c: Canvas,
        p: Paints,
        b: BlockInfo,
        sum: com.example.data.BlockSummary
    ) {
        val top = MARGIN
        val bot = PAGE_H - MARGIN
        val hH = 38f
        drawRect(c, p, MARGIN, top, 64f, 18f, null, 0.9f)
        drawText(c, p.bold, "STC/F1/2", MARGIN + 32f, top + 12.5f, 10.2f, Align.CENTER)
        drawText(c, p.bold, "SUMMARY OF THE BLOCK OF FOREST PLANTATION", MARGIN + CONTENT_W / 2f, top + 12f, 12.5f, Align.CENTER, 370f)
        drawText(c, p.italic, "State Timber Corporation — Consolidated Plantation Harvesting Summary", MARGIN + CONTENT_W / 2f, top + 25f, 8.6f, Align.CENTER, 370f)
        drawText(c, p.bold, "TOTAL PLOTS: ${sum.assessedCount}", MARGIN + CONTENT_W, top + 12f, 9f, Align.RIGHT)
        drawLine(c, p, MARGIN, top + hH, MARGIN + CONTENT_W, top + hH, 1.3f)
        drawLine(c, p, MARGIN, bot - 13f, MARGIN + CONTENT_W, bot - 13f, 0.5f)
        drawText(c, p.regular, "State Timber Corporation — Official Summary Record STC/F1/2", MARGIN, bot - 2f, 8f, Align.LEFT, CONTENT_W * 0.55f)
        drawText(c, p.regular, "ENGLISH ONLY — Consolidated Block Assessment", MARGIN + CONTENT_W, bot - 2f, 8f, Align.RIGHT, CONTENT_W * 0.45f)

        val assessed = sum.plotResults
        val hasT2 = assessed.size > 6
        val avH = (bot - 20f) - (top + hH + 6f)
        val gap = 6f
        val (w1, w2, w3, w4) = if (hasT2) listOf(3.1f, 11.4f, 5.1f, 4.2f) else listOf(3.9f, 8.4f, 6.6f, 5.3f)
        val wt = w1 + w2 + w3 + w4
        val bH = avH - gap * 3f
        val h1 = bH * w1 / wt
        val h2 = bH * w2 / wt
        val h3 = bH * w3 / wt
        val h4 = bH * w4 / wt

        var cy = top + hH + 6f
        drawBar(c, p, cy, 17f, "Section 1: Block Information")
        val rH1 = (h1 - 17f) / 4f
        val c1 = listOf(0.14f, 0.20f, 0.13f, 0.19f, 0.16f, 0.18f).map { it * CONTENT_W }
        var y = cy + 17f
        val rows1 = listOf(
            listOf("Division:", b.division, "Beat:", b.beat, "Primary Species:", b.primarySpecies),
            listOf("Range:", b.range, "Sub-block:", b.subBlock, "Other Species:", b.otherSpecies),
            listOf("Plantation:", b.plantation, "Block:", b.block, "Felling System:", b.fellingSystem),
            listOf("Extent (ha):", "${b.extentHa} ha", "No. of Samples:", "${sum.assessedCount}", "Clear Felling:", b.clearFelling)
        )
        rows1.forEachIndexed { ri, row ->
            var x = MARGIN
            row.forEachIndexed { ci, v ->
                val isLbl = ci % 2 == 0
                val paint = if (isLbl || (ri == 3 && (ci == 1 || ci == 3))) p.bold else p.regular
                val bg = if (isLbl) Color.rgb(245, 245, 247) else null
                drawCell(c, p, x, y, c1[ci], rH1, v, paint, 8.6f, Align.LEFT, bg)
                x += c1[ci]
            }
            y += rH1
        }
        cy += h1 + gap

        val rightNote = if (sum.assessedCount == 0) "No plots entered yet" else "${sum.assessedCount} Assessed Plot(s) incl. Nill"
        drawBar(c, p, cy, 17f, "Section 2: Sampling Summary", rightNote)

        fun drawSummaryTable(topY: Float, tH: Float, slots: Int, off: Int, avgH: String, avgS: String) {
            val rH = tH / 9f
            val pW = CONTENT_W * 0.28f
            val aW = CONTENT_W * 0.15f
            val sW = (CONTENT_W - pW - aW) / max(1, slots)
            var ty = topY
            val hdrFill = Color.rgb(242, 242, 245)
            val avgFill = Color.rgb(230, 232, 237)
            drawCell(c, p, MARGIN, ty, pW, rH, "Parameters", p.bold, 8.4f, Align.LEFT, hdrFill)
            drawCell(c, p, MARGIN + pW, ty, sW * slots, rH, "Sample No", p.bold, 8.4f, Align.CENTER, hdrFill)
            drawCell(c, p, MARGIN + CONTENT_W - aW, ty, aW, rH, avgH, p.bold, 8.4f, Align.CENTER, avgFill)
            ty += rH

            drawCell(c, p, MARGIN, ty, pW, rH, "", p.regular, 8f, Align.LEFT, hdrFill)
            for (i in 0 until slots) {
                val it = assessed.getOrNull(off + i)
                val lbl = if (it != null) {
                    if (it.plot.isNillPlot) "${it.plot.plotNo}(Nil)" else "${it.plot.plotNo}"
                } else "${off + i + 1}"
                drawCell(c, p, MARGIN + pW + i * sW, ty, sW, rH, lbl, p.bold, if (slots > 7) 7.4f else 8.2f, Align.CENTER, hdrFill)
            }
            drawCell(c, p, MARGIN + CONTENT_W - aW, ty, aW, rH, avgS, p.bold, 8f, Align.CENTER, avgFill)
            ty += rH

            val ds = if (slots > 7) 7.4f else 8.3f
            data class RowDef(val label: String, val isMono: Boolean, val avg: String, val extractor: (PlotResult) -> String)
            val defs = listOf(
                RowDef("Slope (°)", false, if (sum.assessedCount > 0) "${String.format(Locale.US, "%.1f", sum.avgSlope)}°" else "0.0°") { String.format(Locale.US, "%.1f", it.plot.slopeDegrees) },
                RowDef("Number of Trees", false, String.format(Locale.US, "%.1f", sum.avgTrees)) { if (it.plot.isNillPlot) "0 (Nil)" else "${it.calc.totalTrees}" },
                RowDef("Mean DBH (cm)", false, String.format(Locale.US, "%.0f", sum.avgMeanDbh)) { String.format(Locale.US, "%.0f", it.calc.meanDbhCm) },
                RowDef("Mean Height (m)", false, String.format(Locale.US, "%.0f", sum.avgMeanHeight)) { String.format(Locale.US, "%.0f", it.calc.calculatedMeanHeightM) },
                RowDef("Damaged Trees", false, String.format(Locale.US, "%.1f", sum.avgDamaged)) { "${it.calc.damagedTrees}" },
                RowDef("Total Basal Area (m²)", true, String.format(Locale.US, "%.4f", sum.avgBA)) { String.format(Locale.US, "%.4f", it.calc.totalBasalAreaM2) },
                RowDef("Timber Volume (m³)", true, String.format(Locale.US, "%.4f", sum.avgVol)) { String.format(Locale.US, "%.4f", it.calc.totalTimberVolumeM3) }
            )
            defs.forEach { def ->
                drawCell(c, p, MARGIN, ty, pW, rH, def.label, p.bold, 8.3f, Align.LEFT, Color.rgb(245, 245, 247))
                for (i in 0 until slots) {
                    val it = assessed.getOrNull(off + i)
                    val valStr = if (it != null) def.extractor(it) else "—"
                    drawCell(c, p, MARGIN + pW + i * sW, ty, sW, rH, valStr, if (def.isMono) p.mono else p.regular, ds, Align.CENTER, null)
                }
                drawCell(c, p, MARGIN + CONTENT_W - aW, ty, aW, rH, def.avg, if (def.isMono) p.monoBold else p.bold, ds, Align.CENTER, Color.rgb(232, 235, 240))
                ty += rH
            }
        }

        if (!hasT2) {
            drawSummaryTable(cy + 17f, h2 - 17f, 6, 0, "Average", "(Assessed)")
        } else {
            val ig = 5f
            val sh = (h2 - 17f - ig) / 2f
            drawSummaryTable(cy + 17f, sh, 6, 0, "Average", "(1-6)")
            drawSummaryTable(cy + 17f + sh + ig, sh, assessed.size - 6, 6, "Overall Avg", "(All)")
        }
        cy += h2 + gap

        drawBar(c, p, cy, 17f, "Section 3: Values Per Hectare (Multiply sample averages by 20 for items 2, 3 and 4)", "[Radius = 12.62m -> 0.05 ha]")
        val rH3 = (h3 - 17f) / 6f
        val lW3 = CONTENT_W * 0.75f
        val rW3 = CONTENT_W * 0.25f
        y = cy + 17f
        val sec3 = listOf(
            Triple("1. Damaged Trees %", "${String.format(Locale.US, "%.2f", sum.damagedPct)} %", false),
            Triple("2. Trees Per Hectare (Stocking)", "${sum.treesPerHa.roundToInt()} trees/ha", false),
            Triple("3. Basal Area Per Hectare", "${String.format(Locale.US, "%.3f", sum.baPerHa)} m²/ha", false),
            Triple("4. Timber Volume Per Hectare", "${String.format(Locale.US, "%.3f", sum.volPerHa)} m³/ha", false),
            Triple("5. Total Harvest Volume (${b.extentHa} ha)", "${String.format(Locale.US, "%,d", sum.totalHarvestVol.roundToInt())} m³", true),
            Triple("6. Est. Harvestable Trees", "${String.format(Locale.US, "%,d", sum.totalHarvestTrees)} trees", false)
        )
        sec3.forEach { (lbl, value, hi) ->
            val fill = if (hi) Color.rgb(230, 240, 230) else Color.rgb(245, 245, 247)
            val valFill = if (hi) Color.rgb(230, 240, 230) else null
            val sw = if (hi) 0.9f else 0.55f
            drawCell(c, p, MARGIN, y, lW3, rH3, lbl, p.bold, if (hi) 9.6f else 8.8f, Align.LEFT, fill, sw)
            drawCell(c, p, MARGIN + lW3, y, rW3, rH3, value, p.monoBold, if (hi) 10.6f else 9f, Align.RIGHT, valFill, sw)
            y += rH3
        }
        cy += h3 + gap

        drawCert(c, p, cy, h4, b.signatures, "Section 4: Data Processing, Checking and Certification")
    }

    private fun drawFormF12S(
        c: Canvas,
        p: Paints,
        b: BlockInfo,
        assessedCount: Int,
        strat: com.example.data.StratifiedPinusSummary
    ) {
        val top = MARGIN
        val bot = PAGE_H - MARGIN
        val hH = 38f
        drawRect(c, p, MARGIN, top, 76f, 18f, null, 0.9f)
        drawText(c, p.bold, "STC/F1/2-S", MARGIN + 38f, top + 12.5f, 9.8f, Align.CENTER)
        drawText(c, p.bold, "STRATIFIED PINUS UNDER-BARK VOLUME SUMMARY", MARGIN + CONTENT_W / 2f + 8f, top + 12f, 12f, Align.CENTER, 350f)
        drawText(c, p.italic, "State Timber Corporation — Straight vs. Curved/Slope Stratum Analysis", MARGIN + CONTENT_W / 2f + 8f, top + 25f, 8.5f, Align.CENTER, 350f)
        drawText(c, p.bold, "STRATA: ${strat.results.size}", MARGIN + CONTENT_W, top + 12f, 9f, Align.RIGHT)
        drawLine(c, p, MARGIN, top + hH, MARGIN + CONTENT_W, top + hH, 1.3f)
        drawLine(c, p, MARGIN, bot - 13f, MARGIN + CONTENT_W, bot - 13f, 0.5f)
        drawText(c, p.regular, "State Timber Corporation — Official Stratified Pinus Record STC/F1/2-S", MARGIN, bot - 2f, 8f, Align.LEFT, CONTENT_W * 0.6f)

        val avH = (bot - 20f) - (top + hH + 6f)
        val gap = 6f
        val h1 = 68f
        val h3 = 96f
        val h4 = 128f
        val h2 = max(180f, avH - gap * 3f - h1 - h3 - h4)

        var cy = top + hH + 6f
        drawBar(c, p, cy, 16f, "Section 1: Plantation & Stratification Reference")
        val rH1 = (h1 - 16f) / 3f
        val c1 = listOf(0.16f, 0.18f, 0.15f, 0.18f, 0.17f, 0.16f).map { it * CONTENT_W }
        var y = cy + 16f
        listOf(
            listOf("Division:", b.division, "Range:", b.range, "Primary Species:", b.primarySpecies),
            listOf("Plantation:", b.plantation, "Block:", b.block, "Block Extent:", "${b.extentHa} ha"),
            listOf("Strata Area:", "${String.format(Locale.US, "%.2f", strat.totalAreaHa)} ha", "Assessed Plots:", "$assessedCount", "Conversion:", "1 m³ = 35.3147 ft³")
        ).forEach { row ->
            var x = MARGIN
            row.forEachIndexed { i, v ->
                val isLbl = i % 2 == 0
                drawCell(c, p, x, y, c1[i], rH1, v, if (isLbl) p.bold else p.regular, 8.3f, Align.LEFT, if (isLbl) Color.rgb(245, 245, 247) else null)
                x += c1[i]
            }
            y += rH1
        }
        cy += h1 + gap

        drawBar(c, p, cy, 17f, "Section 2: Pinus Stratum Under-Bark Breakdown")
        val rH2 = minOf(28f, (h2 - 17f) / (2f + strat.results.size))
        val c2 = listOf(0.22f, 0.08f, 0.07f, 0.08f, 0.07f, 0.09f, 0.10f, 0.10f, 0.09f, 0.10f).map { it * CONTENT_W }
        y = cy + 17f
        var hx = MARGIN
        listOf("Stratum", "Area(ha)", "f", "Bark(%)", "Slope", "Plots", "Plot UB", "Vol/ha UB", "Total m³", "Total ft³").forEachIndexed { i, h ->
            drawCell(c, p, hx, y, c2[i], rH2, h, p.bold, 7.3f, if (i == 0) Align.LEFT else Align.CENTER, Color.rgb(242, 242, 245), padX = 2f)
            hx += c2[i]
        }
        y += rH2
        strat.results.forEach { r ->
            var rx = MARGIN
            listOf(
                r.stratum.name,
                String.format(Locale.US, "%.2f", r.stratum.areaHa),
                String.format(Locale.US, "%.2f", r.stratum.formFactor),
                "${String.format(Locale.US, "%.1f", r.stratum.barkDeductionPct)}%",
                "${r.stratum.slopeDegrees.roundToInt()}°",
                "${r.assessedCount}",
                String.format(Locale.US, "%.4f", r.avgPlotUB),
                String.format(Locale.US, "%.3f", r.volPerHaUB),
                String.format(Locale.US, "%.2f", r.stUB),
                String.format(Locale.US, "%,d", r.stUBFt3.roundToInt())
            ).forEachIndexed { i, v ->
                val pt = when {
                    i >= 8 -> p.monoBold
                    i > 0 -> p.mono
                    else -> p.bold
                }
                drawCell(c, p, rx, y, c2[i], rH2, v, pt, 7.6f, if (i == 0) Align.LEFT else Align.CENTER, null, padX = 2f)
                rx += c2[i]
            }
            y += rH2
        }
        var tx = MARGIN
        listOf(
            "TOTAL PLANTATION",
            String.format(Locale.US, "%.2f", strat.totalAreaHa),
            "—", "—", "—", "$assessedCount", "—",
            if (strat.totalAreaHa > 0) String.format(Locale.US, "%.3f", strat.totalUnderBarkM3 / strat.totalAreaHa) else "0.000",
            String.format(Locale.US, "%.2f", strat.totalUnderBarkM3),
            String.format(Locale.US, "%,d", strat.totalUnderBarkFt3.roundToInt())
        ).forEachIndexed { i, v ->
            drawCell(c, p, tx, y, c2[i], rH2, v, if (i == 0) p.bold else p.monoBold, 8f, if (i == 0) Align.LEFT else Align.CENTER, Color.rgb(230, 240, 230), 0.85f, padX = 2f)
            tx += c2[i]
        }
        cy += h2 + gap

        drawBar(c, p, cy, 16f, "Section 3: Consolidated Under-Bark Plantation Volume")
        val rH3 = (h3 - 16f) / 4f
        y = cy + 16f
        listOf(
            Triple("1. Stratified Area (ha)", "${String.format(Locale.US, "%.2f", strat.totalAreaHa)} ha", false),
            Triple("2. Total Over-Bark Volume (m³)", "${String.format(Locale.US, "%.2f", strat.totalOverBarkM3)} m³", false),
            Triple("3. Total Under-Bark Timber Volume (m³)", "${String.format(Locale.US, "%.2f", strat.totalUnderBarkM3)} m³", true),
            Triple("4. Total Under-Bark Timber Volume (ft³)", "${String.format(Locale.US, "%,d", strat.totalUnderBarkFt3.roundToInt())} ft³", true)
        ).forEach { (l, v, hi) ->
            drawCell(c, p, MARGIN, y, CONTENT_W * 0.72f, rH3, l, p.bold, if (hi) 9.4f else 8.6f, Align.LEFT, if (hi) Color.rgb(230, 240, 230) else Color.rgb(245, 245, 247), if (hi) 0.9f else 0.55f)
            drawCell(c, p, MARGIN + CONTENT_W * 0.72f, y, CONTENT_W * 0.28f, rH3, v, p.monoBold, if (hi) 10.4f else 9f, Align.RIGHT, if (hi) Color.rgb(230, 240, 230) else null, if (hi) 0.9f else 0.55f)
            y += rH3
        }
        cy += h3 + gap
        drawCert(c, p, cy, h4, b.signatures, "Section 4: Data Processing, Checking and Certification")
    }

    private fun drawFormF11(
        c: Canvas,
        p: Paints,
        b: BlockInfo,
        plot: PlotData,
        calc: com.example.data.PlotMetrics,
        sheetIdx: Int,
        totalSheets: Int
    ) {
        val top = MARGIN
        val bot = PAGE_H - MARGIN
        val hH = 36f
        val stNo = sheetIdx * 30 + 1
        val eNo = sheetIdx * 30 + 30
        val isNill = plot.isNillPlot

        drawRect(c, p, MARGIN, top, 64f, 18f, null, 0.9f)
        drawText(c, p.bold, "STC/F1/1", MARGIN + 32f, top + 12.5f, 10.2f, Align.CENTER)
        drawText(c, p.bold, "PLOT ASSESSMENT FORM", MARGIN + CONTENT_W / 2f, top + 12f, 13f, Align.CENTER, 330f)
        drawText(c, p.italic, "State Timber Corporation — Forest Inventory & Survey Record", MARGIN + CONTENT_W / 2f, top + 25f, 8.6f, Align.CENTER, 350f)
        val plotTag = when {
            isNill -> "PLOT NO: ${plot.plotNo} [NILL]"
            totalSheets > 1 -> "PLOT NO: ${plot.plotNo} (${sheetIdx + 1}/$totalSheets)"
            else -> "PLOT NO: ${plot.plotNo}"
        }
        drawText(c, p.bold, plotTag, MARGIN + CONTENT_W, top + 12f, 9f, Align.RIGHT, 165f)
        drawLine(c, p, MARGIN, top + hH, MARGIN + CONTENT_W, top + hH, 1.3f)
        drawLine(c, p, MARGIN, bot - 13f, MARGIN + CONTENT_W, bot - 13f, 0.5f)
        drawText(c, p.regular, "State Timber Corporation — Official Survey Record STC/F1/1", MARGIN, bot - 2f, 8f, Align.LEFT, CONTENT_W * 0.6f)

        val avH = (bot - 20f) - (top + hH + 6f)
        val gap = 5f
        val bH = avH - gap * 3f
        val wt = 24.7f
        val h1 = bH * 4.4f / wt
        val h2 = bH * 10.7f / wt
        val h3 = bH * 5.2f / wt
        val h4 = bH * 4.4f / wt

        var cy = top + hH + 6f
        val sec1Right = when {
            isNill -> "STATUS: NILL PLOT (0 TREES)"
            totalSheets > 1 -> "Trees $stNo-$eNo"
            else -> null
        }
        drawBar(c, p, cy, 16f, "Section 1: Plot Information", sec1Right)
        val rH1 = (h1 - 16f) / 5f
        val c1 = listOf(0.14f, 0.20f, 0.13f, 0.19f, 0.16f, 0.18f).map { it * CONTENT_W }
        val eS = plot.easting.substringBefore('.').ifBlank { "—" }
        val nS = plot.northing.substringBefore('.').ifBlank { "—" }
        var y = cy + 16f

        data class CellSpec(val text: String, val isLabel: Boolean = false, val isBold: Boolean = false, val span: Int = 1)
        val sec1Rows = listOf(
            listOf(CellSpec("Division:", true), CellSpec(b.division), CellSpec("Range:", true), CellSpec(b.range), CellSpec("Primary Species:", true), CellSpec(b.primarySpecies)),
            listOf(CellSpec("Beat:", true), CellSpec(b.beat), CellSpec("Sub-block:", true), CellSpec(b.subBlock), CellSpec("Other Species:", true), CellSpec(b.otherSpecies)),
            listOf(CellSpec("Plantation:", true), CellSpec(b.plantation), CellSpec("Block:", true), CellSpec(b.block), CellSpec("Form Factor:", true), CellSpec(String.format(Locale.US, "%.2f", plot.formFactor))),
            listOf(CellSpec("Extent:", true), CellSpec("${b.extentHa} ha"), CellSpec("Plot No:", true), CellSpec(if (isNill) "${plot.plotNo} (Nil)" else "${plot.plotNo}", isBold = true), CellSpec("Radius (m):", true), CellSpec("${String.format(Locale.US, "%.2f", plot.plotRadiusM)}m", isBold = true)),
            listOf(CellSpec("GPS (EPSG:5234):", true), CellSpec("E: $eS   N: $nS", span = 3), CellSpec("Slope (°):", true), CellSpec("${plot.slopeDegrees}°"))
        )
        sec1Rows.forEach { row ->
            var x = MARGIN
            var cp = 0
            row.forEach { cell ->
                var w = 0f
                for (k in 0 until cell.span) w += c1[cp + k]
                drawCell(c, p, x, y, w, rH1, cell.text, if (cell.isLabel || cell.isBold) p.bold else p.regular, 8.3f, Align.LEFT, if (cell.isLabel) Color.rgb(245, 245, 247) else null)
                x += w
                cp += cell.span
            }
            y += rH1
        }
        cy += h1 + gap

        drawBar(c, p, cy, 16f, "Section 2: Tree Data — Trees $stNo–$eNo", if (isNill) "NILL PLOT" else null)
        val rH2 = (h2 - 16f) / 17f
        val c2 = listOf(0.06f, 0.09f, 0.12f, 0.13f, 0.10f, 0.06f, 0.09f, 0.12f, 0.13f, 0.10f).map { it * CONTENT_W }
        y = cy + 16f
        var hx = MARGIN
        listOf("No", "dbh(cm)", "BA(m²)", "Vol(m³)", "Remarks", "No", "dbh(cm)", "BA(m²)", "Vol(m³)", "Remarks").forEachIndexed { i, h ->
            drawCell(c, p, hx, y, c2[i], rH2, h, p.bold, 7.2f, Align.CENTER, Color.rgb(242, 242, 245), padX = 2f)
            hx += c2[i]
        }
        drawLine(c, p, MARGIN + CONTENT_W * 0.5f, y, MARGIN + CONTENT_W * 0.5f, y + rH2, 1f)
        y += rH2

        fun fmt(v: Double?, decimals: Int): String {
            if (v == null || v <= 0.0 || v.isNaN()) return ""
            return String.format(Locale.US, "%.${decimals}f", v)
        }
        for (r in 0 until 15) {
            val t1 = plot.trees.find { it.treeNo == stNo + r }
            val t2 = plot.trees.find { it.treeNo == stNo + r + 15 }
            val vals = listOf(
                "${stNo + r}",
                if (isNill) "" else fmt(t1?.dbhCm, 0),
                if (isNill) "" else fmt(t1?.basalAreaM2, 4),
                if (isNill) "" else fmt(t1?.timberVolumeM3, 4),
                if (isNill) (if (r == 0) "Nill Plot" else "") else (t1?.remarks?.ifBlank { if (t1.isDamaged) "Dmg" else "" } ?: ""),
                "${stNo + r + 15}",
                if (isNill) "" else fmt(t2?.dbhCm, 0),
                if (isNill) "" else fmt(t2?.basalAreaM2, 4),
                if (isNill) "" else fmt(t2?.timberVolumeM3, 4),
                if (isNill) "" else (t2?.remarks?.ifBlank { if (t2.isDamaged) "Dmg" else "" } ?: "")
            )
            var rx = MARGIN
            vals.forEachIndexed { i, v ->
                val isNo = i == 0 || i == 5
                val isMono = i == 2 || i == 3 || i == 7 || i == 8
                val isRem = i == 4 || i == 9
                val paint = when {
                    isNo -> p.bold
                    isMono -> p.mono
                    else -> p.regular
                }
                drawCell(c, p, rx, y, c2[i], rH2, v, paint, if (isRem) 7.1f else 8.1f, if (isRem) Align.LEFT else Align.CENTER, if (isNo) Color.rgb(245, 245, 247) else null, padX = 2.5f)
                rx += c2[i]
            }
            drawLine(c, p, MARGIN + CONTENT_W * 0.5f, y, MARGIN + CONTENT_W * 0.5f, y + rH2, 1f)
            y += rH2
        }
        val wBA = c2[0] + c2[1]
        val wV1 = c2[2]
        val wVL = c2[3] + c2[4]
        val wV2 = CONTENT_W - wBA - wV1 - wVL
        val totFill = Color.rgb(232, 235, 240)
        drawCell(c, p, MARGIN, y, wBA, rH2, "Total BA (m²):", p.bold, 7.6f, Align.RIGHT, totFill, 0.75f)
        drawCell(c, p, MARGIN + wBA, y, wV1, rH2, String.format(Locale.US, "%.4f", calc.totalBasalAreaM2), p.monoBold, 8.4f, Align.CENTER, totFill, 0.75f)
        drawCell(c, p, MARGIN + wBA + wV1, y, wVL, rH2, "Total Vol (m³):", p.bold, 7.8f, Align.RIGHT, totFill, 0.75f)
        val volText = if (isNill) "0.0000 m³ (NILL)" else "${String.format(Locale.US, "%.4f", calc.totalTimberVolumeM3)} m³ (${calc.totalTrees} Trees)"
        drawCell(c, p, MARGIN + wBA + wV1 + wVL, y, wV2, rH2, volText, p.monoBold, 8.4f, Align.LEFT, totFill, 0.75f)
        cy += h2 + gap

        drawBar(c, p, cy, 16f, "Section 3: Tree Height (Sample 10 trees -> Mean Height)")
        val rH3 = (h3 - 16f) / 8f
        val c3 = listOf(0.08f, 0.15f, 0.15f, 0.08f, 0.23f, 0.08f, 0.23f).map { it * CONTENT_W }
        y = cy + 16f
        val subHdrFill = Color.rgb(242, 242, 245)
        drawCell(c, p, MARGIN, y, c3[0] + c3[1] + c3[2], rH3, "Dominant Height (Top 5 DBH)", p.bold, 8f, Align.CENTER, subHdrFill)
        drawCell(c, p, MARGIN + c3[0] + c3[1] + c3[2], y, c3[3] + c3[4] + c3[5] + c3[6], rH3, "10 Sample Trees for Mean Height", p.bold, 8f, Align.CENTER, subHdrFill)
        y += rH3
        var sx = MARGIN
        listOf("No", "DBH", "Ht(m)", "No", "Ht(m)", "No", "Ht(m)").forEachIndexed { i, h ->
            drawCell(c, p, sx, y, c3[i], rH3, h, p.bold, 7.6f, Align.CENTER, subHdrFill)
            sx += c3[i]
        }
        y += rH3
        for (i in 0 until 5) {
            val d = if (isNill) null else calc.domTrees.getOrNull(i)
            val s1 = calc.samplePositions[i]
            val s2 = calc.samplePositions[i + 5]
            val t1 = plot.trees.find { it.treeNo == s1 }
            val t2 = plot.trees.find { it.treeNo == s2 }
            val rowVals = listOf(
                d?.treeNo?.toString() ?: "${i + 1}",
                d?.dbhCm?.let { String.format(Locale.US, "%.0f", it) } ?: "—",
                d?.heightM?.let { String.format(Locale.US, "%.0f", it) } ?: "",
                "$s1",
                if (!isNill && (t1?.heightM ?: 0.0) > 0.0) String.format(Locale.US, "%.0f", t1?.heightM) else "",
                "$s2",
                if (!isNill && (t2?.heightM ?: 0.0) > 0.0) String.format(Locale.US, "%.0f", t2?.heightM) else ""
            )
            var x = MARGIN
            rowVals.forEachIndexed { ci, v ->
                val ix = ci == 0 || ci == 3 || ci == 5
                val pt = when {
                    ix -> p.bold
                    ci == 1 -> p.mono
                    else -> p.regular
                }
                drawCell(c, p, x, y, c3[ci], rH3, v, pt, 8.2f, Align.CENTER, if (ix) Color.rgb(245, 245, 247) else null)
                x += c3[ci]
            }
            y += rH3
        }
        val wl = c3[0] + c3[1] + c3[2]
        val wm = c3[3] + c3[4]
        val wr = c3[5] + c3[6]
        val fFill = Color.rgb(235, 237, 240)
        drawCell(c, p, MARGIN, y, wl, rH3, "(Reference only)", p.italic, 7.2f, Align.CENTER, fFill, 0.75f)
        drawCell(c, p, MARGIN + wl, y, wm, rH3, "Mean Height H_mean:", p.bold, 8f, Align.RIGHT, fFill, 0.75f)
        drawCell(c, p, MARGIN + wl + wm, y, wr, rH3, "${calc.calculatedMeanHeightM.roundToInt()} m", p.monoBold, 9f, Align.LEFT, fFill, 0.75f)
        cy += h3 + gap

        drawCert(c, p, cy, h4, b.signatures, "Section 4: Certification")
    }

    private fun drawCert(c: Canvas, p: Paints, topY: Float, totalH: Float, sigs: SurveySignatures, title: String) {
        val bH = minOf(18f, totalH * 0.16f)
        drawBar(c, p, topY, bH, title)
        val rH = (totalH - bH) / 5f
        val cols = listOf(0.26f, 0.40f, 0.16f, 0.18f).map { it * CONTENT_W }
        var cy = topY + bH
        var cx = MARGIN
        listOf("Designation", "Name", "Date", "Signature").forEachIndexed { i, h ->
            drawCell(c, p, cx, cy, cols[i], rH, h, p.bold, 8.6f, if (i >= 2) Align.CENTER else Align.LEFT, Color.rgb(242, 242, 245))
            cx += cols[i]
        }
        cy += rH
        listOf(
            "Coupe Officer 1" to sigs.coupeOfficer1,
            "Coupe Officer 2" to sigs.coupeOfficer2,
            "Assistant Regional Manager" to sigs.assistantRegionalManager,
            "Deputy Regional Manager" to sigs.deputyRegionalManager
        ).forEach { (role, rec) ->
            var x = MARGIN
            drawCell(c, p, x, cy, cols[0], rH, role, p.bold, 8.4f, Align.LEFT, Color.rgb(245, 245, 247)); x += cols[0]
            drawCell(c, p, x, cy, cols[1], rH, rec.name, p.regular, 8.6f, Align.LEFT, null); x += cols[1]
            drawCell(c, p, x, cy, cols[2], rH, rec.date, p.regular, 8.4f, Align.CENTER, null); x += cols[2]
            drawCell(c, p, x, cy, cols[3], rH, rec.signature, p.italic, 8.4f, Align.CENTER, null)
            cy += rH
        }
    }

    private fun drawBar(c: Canvas, p: Paints, topY: Float, h: Float, title: String, rightNote: String? = null) {
        drawRect(c, p, MARGIN, topY, CONTENT_W, h, Color.rgb(229, 231, 235), 0.7f)
        val baseline = topY + h / 2f + 3.1f
        drawText(c, p.bold, title.uppercase(Locale.US), MARGIN + 6f, baseline, 9f, Align.LEFT, if (rightNote != null) CONTENT_W * 0.68f else CONTENT_W - 12f)
        if (!rightNote.isNullOrBlank()) {
            drawText(c, p.italic, rightNote, MARGIN + CONTENT_W - 6f, baseline, 8f, Align.RIGHT, CONTENT_W * 0.32f)
        }
    }

    private fun drawRect(c: Canvas, p: Paints, x: Float, y: Float, w: Float, h: Float, fillColor: Int?, strokeW: Float) {
        if (fillColor != null) {
            p.fill.color = fillColor
            c.drawRect(x, y, x + w, y + h, p.fill)
        }
        if (strokeW > 0f) {
            p.stroke.strokeWidth = strokeW
            c.drawRect(x, y, x + w, y + h, p.stroke)
        }
    }

    private fun drawLine(c: Canvas, p: Paints, x1: Float, y1: Float, x2: Float, y2: Float, strokeW: Float) {
        p.stroke.strokeWidth = strokeW
        c.drawLine(x1, y1, x2, y2, p.stroke)
    }

    private fun drawCell(
        c: Canvas,
        p: Paints,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        text: String,
        paint: Paint,
        size: Float,
        align: Align,
        fillColor: Int?,
        strokeW: Float = 0.55f,
        padX: Float = 4f
    ) {
        drawRect(c, p, x, y, w, h, fillColor, strokeW)
        if (text.isNotEmpty()) {
            val tx = when (align) {
                Align.LEFT -> x + padX
                Align.CENTER -> x + w / 2f
                Align.RIGHT -> x + w - padX
            }
            val ty = y + h / 2f + size * 0.34f
            drawText(c, paint, text, tx, ty, size, align, max(4f, w - padX * 1.5f))
        }
    }

    private fun drawText(
        c: Canvas,
        paint: Paint,
        text: String,
        x: Float,
        y: Float,
        size: Float,
        align: Align,
        maxWidth: Float = Float.MAX_VALUE
    ) {
        paint.textSize = size
        var s = text
        if (maxWidth < Float.MAX_VALUE && paint.measureText(s) > maxWidth) {
            while (s.length > 1 && paint.measureText("$s..") > maxWidth) {
                s = s.dropLast(1)
            }
            s = "$s.."
        }
        val tw = paint.measureText(s)
        val dx = when (align) {
            Align.LEFT -> x
            Align.CENTER -> x - tw / 2f
            Align.RIGHT -> x - tw
        }
        c.drawText(s, dx, y, paint)
    }

    // -------------------------------------------------------------------------
    // Export to Downloads, Share via WhatsApp / Share Sheet, PrintManager
    // -------------------------------------------------------------------------

    fun savePdfToDownloads(context: Context, blockInfo: BlockInfo, plots: List<PlotData>): Result<Pair<String, Int>> {
        return try {
            val (bytes, pages) = generatePdfBytes(blockInfo, plots)
            val fileName = getPdfFilename(blockInfo)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/STC_Forestry")
                }
                val resolver = context.contentResolver
                val uri: Uri? = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { it.write(bytes) }
                } else {
                    val fallbackDir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), "STC_Forestry").apply { mkdirs() }
                    FileOutputStream(File(fallbackDir, fileName)).use { it.write(bytes) }
                }
            } else {
                val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), "STC_Forestry").apply { mkdirs() }
                FileOutputStream(File(dir, fileName)).use { it.write(bytes) }
            }
            Result.success(fileName to pages)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun sharePdfViaWhatsAppOrChooser(context: Context, blockInfo: BlockInfo, plots: List<PlotData>): Result<Pair<String, Int>> {
        return try {
            val (bytes, pages) = generatePdfBytes(blockInfo, plots)
            val fileName = getPdfFilename(blockInfo)
            val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
            val pdfFile = File(reportsDir, fileName)
            FileOutputStream(pdfFile).use { it.write(bytes) }

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
            val sum = ForestryMath.calculateBlockSummary(blockInfo, plots)
            val summaryText = "State Timber Corporation - Forestry Reports ($pages Pages)\n" +
                "Plantation: ${blockInfo.plantation.ifBlank { "-" }} (${blockInfo.block.ifBlank { "-" }})\n" +
                "Assessed Plots: ${sum.assessedCount} | Vol/ha: ${String.format(Locale.US, "%.2f", sum.volPerHa)} m3/ha | Total: ${sum.totalHarvestVol.roundToInt()} m3"

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, fileName)
                putExtra(Intent.EXTRA_TEXT, summaryText)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            // Prefer WhatsApp if installed, otherwise standard share chooser
            val pm = context.packageManager
            val waIntent = Intent(intent).setPackage("com.whatsapp")
            val launchIntent = if (waIntent.resolveActivity(pm) != null) {
                Intent.createChooser(intent, "Share STC PDF Report")
            } else {
                Intent.createChooser(intent, "Share STC PDF Report")
            }
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            Result.success(fileName to pages)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun printPdfReport(context: Context, blockInfo: BlockInfo, plots: List<PlotData>) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val (bytes, _) = generatePdfBytes(blockInfo, plots)
        val fileName = getPdfFilename(blockInfo)
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(fileName)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    FileOutputStream(destination.fileDescriptor).use { it.write(bytes) }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(
            fileName,
            adapter,
            PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build()
        )
    }
}
