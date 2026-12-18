package com.example.pdf

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.BlockInfo
import com.example.data.BoundaryCoord
import com.example.data.RoadClass
import com.example.domain.ForestryMath
import com.example.domain.PlantationMappingEngine
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Generates A4 PDF and High-Resolution PNG exports for:
 * 1) Full Detailed Plantation Map
 * 2) Coupe-Wise Access Logistics & Timber Harvesting Plan Map
 * Also handles WhatsApp / System Share Sheet dispatch and Downloads saving.
 */
object StcMapExporter {

    private const val A4_W = 595f
    private const val A4_H = 842f
    private const val MARGIN = 26f

    // Official STC Cartographic Sheet Palette matching reference plan
    private val COL_BLACK = Color.parseColor("#0F172A")
    private val COL_MUTED = Color.parseColor("#475569")
    private val COL_BOUNDARY_MAROON = Color.parseColor("#8B1E1E")
    private val COL_COUPE_FILL_ACTIVE = Color.argb(145, 87, 142, 95)
    private val COL_COUPE_FILL_INACTIVE = Color.argb(76, 87, 142, 95)
    private val COL_DIVIDER_YELLOW = Color.parseColor("#EAB308")
    private val COL_DIVIDER_YELLOW_HALO = Color.parseColor("#854D0E")
    private val COL_MAIN_ROAD_BLACK = Color.parseColor("#1F2937")
    private val COL_MAIN_ROAD_HALO = Color.parseColor("#CBD5E1")
    private val COL_GRAVEL_CASING = Color.parseColor("#57534E")
    private val COL_GRAVEL_FILL = Color.parseColor("#EAE2CE")
    private val COL_WAYSIDE_AMBER = Color.parseColor("#F59E0B")
    private val COL_FOREST_ROAD_GREY = Color.parseColor("#475569")
    private val COL_PROPOSED_CASING = Color.parseColor("#9A3412")
    private val COL_PROPOSED_FILL = Color.parseColor("#FDBA74")
    private val COL_HEADER_BG = Color.parseColor("#E5E7EB")

    private data class StaticMapCamera(
        val centerLat: Double,
        val centerLng: Double,
        val zoom: Double,
        val cWorldX: Double,
        val cWorldY: Double,
        val rectL: Float,
        val rectT: Float,
        val rectW: Float,
        val rectH: Float,
        val mPerPdfPt: Double
    ) {
        fun toPx(c: BoundaryCoord): Pair<Float, Float> {
            val (wx, wy) = mercatorWorldPx(c.lat, c.lng, zoom)
            val px = rectL + rectW / 2f + (wx - cWorldX).toFloat()
            val py = rectT + rectH / 2f + (wy - cWorldY).toFloat()
            return px to py
        }
    }

    private fun mercatorWorldPx(lat: Double, lng: Double, z: Double): Pair<Double, Double> {
        val clamped = lat.coerceIn(-85.05112878, 85.05112878)
        val ws = 256.0 * 2.0.pow(z)
        val s = sin(clamped * PI / 180.0)
        val wx = ((lng + 180.0) / 360.0) * ws
        val wy = (0.5 - ln((1.0 + s) / (1.0 - s)) / (4.0 * PI)) * ws
        return wx to wy
    }

    private fun buildStaticMapCamera(
        vp: PlantationMappingEngine.FocusedMapViewport,
        l: Float,
        t: Float,
        r: Float,
        b: Float
    ): StaticMapCamera {
        val rectW = (r - l).coerceAtLeast(100f)
        val rectH = (b - t).coerceAtLeast(100f)

        val (minWX0, maxWY0) = mercatorWorldPx(vp.minLat, vp.minLng, 0.0)
        val (maxWX0, minWY0) = mercatorWorldPx(vp.maxLat, vp.maxLng, 0.0)
        val cWX0 = (minWX0 + maxWX0) / 2.0
        val cWY0 = (minWY0 + maxWY0) / 2.0
        val cLng = (cWX0 / 256.0) * 360.0 - 180.0
        val n = PI - 2.0 * PI * (cWY0 / 256.0)
        val cLat = (180.0 / PI) * atan(0.5 * (kotlin.math.exp(n) - kotlin.math.exp(-n)))

        val spanWX0 = max(1e-8, maxWX0 - minWX0)
        val spanWY0 = max(1e-8, maxWY0 - minWY0)
        val padPt = min(rectW, rectH) * 0.025
        val availW = (rectW - padPt * 2.0).coerceAtLeast(48.0)
        val availH = (rectH - padPt * 2.0).coerceAtLeast(48.0)
        val effZ = min(
            ln(availW / spanWX0) / ln(2.0),
            ln(availH / spanWY0) / ln(2.0)
        ).coerceIn(3.0, 22.0)

        val (cWorldX, cWorldY) = mercatorWorldPx(cLat, cLng, effZ)
        val mPerPdfPt = (cos(cLat * PI / 180.0) * 2.0 * PI * 6378137.0) / (256.0 * 2.0.pow(effZ))
        return StaticMapCamera(
            centerLat = cLat,
            centerLng = cLng,
            zoom = effZ,
            cWorldX = cWorldX,
            cWorldY = cWorldY,
            rectL = l,
            rectT = t,
            rectW = rectW,
            rectH = rectH,
            mPerPdfPt = mPerPdfPt
        )
    }

    fun getMapBaseFilename(blockInfo: BlockInfo, isFullMap: Boolean, coupeLetter: String?): String {
        val rawPlant = blockInfo.plantation.trim().ifBlank { "Plantation" }
            .replace(Regex("[^a-zA-Z0-9]+"), "_")
            .trim('_')
            .ifBlank { "Plantation" }
        val yr = blockInfo.mapYear.ifBlank { ForestryMath.currentYearString() }
        return if (isFullMap) {
            "${rawPlant}_Full_Map_${yr}"
        } else {
            val l = (coupeLetter ?: blockInfo.coupes.firstOrNull()?.letter ?: "A").uppercase(Locale.US)
            "${rawPlant}_Coupe_${l}_Plan_${yr}"
        }
    }

    fun generateMapPdfBytes(
        blockInfo: BlockInfo,
        isFullMap: Boolean,
        coupeLetter: String?
    ): ByteArray {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(A4_W.toInt(), A4_H.toInt(), 1).create()
        val page = doc.startPage(pageInfo)
        try {
            drawMapSheet(page.canvas, blockInfo, isFullMap, coupeLetter)
            doc.finishPage(page)
            val out = ByteArrayOutputStream()
            doc.writeTo(out)
            return out.toByteArray()
        } finally {
            doc.close()
        }
    }

    fun generateMapPngBytes(
        blockInfo: BlockInfo,
        isFullMap: Boolean,
        coupeLetter: String?
    ): ByteArray {
        val bmpW = 1654
        val bmpH = 2339
        val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            canvas.save()
            canvas.scale(bmpW / A4_W, bmpH / A4_H)
            drawMapSheet(canvas, blockInfo, isFullMap, coupeLetter)
            canvas.restore()
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            return out.toByteArray()
        } finally {
            bmp.recycle()
        }
    }

    fun saveMapPdfToDownloads(
        context: Context,
        blockInfo: BlockInfo,
        isFullMap: Boolean,
        coupeLetter: String?
    ): Result<String> {
        return try {
            val bytes = generateMapPdfBytes(blockInfo, isFullMap, coupeLetter)
            val fileName = "${getMapBaseFilename(blockInfo, isFullMap, coupeLetter)}.pdf"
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
                    val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), "STC_Forestry").apply { mkdirs() }
                    FileOutputStream(File(dir, fileName)).use { it.write(bytes) }
                }
            } else {
                val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), "STC_Forestry").apply { mkdirs() }
                FileOutputStream(File(dir, fileName)).use { it.write(bytes) }
            }
            Result.success(fileName)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun saveMapImageToDownloads(
        context: Context,
        blockInfo: BlockInfo,
        isFullMap: Boolean,
        coupeLetter: String?
    ): Result<String> {
        return try {
            val bytes = generateMapPngBytes(blockInfo, isFullMap, coupeLetter)
            val fileName = "${getMapBaseFilename(blockInfo, isFullMap, coupeLetter)}.png"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/STC_Forestry")
                }
                val resolver = context.contentResolver
                val uri: Uri? = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { it.write(bytes) }
                } else {
                    val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "STC_Forestry").apply { mkdirs() }
                    FileOutputStream(File(dir, fileName)).use { it.write(bytes) }
                }
            } else {
                val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "STC_Forestry").apply { mkdirs() }
                FileOutputStream(File(dir, fileName)).use { it.write(bytes) }
            }
            Result.success(fileName)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun shareMapViaWhatsAppOrChooser(
        context: Context,
        blockInfo: BlockInfo,
        isFullMap: Boolean,
        coupeLetter: String?
    ): Result<String> {
        return try {
            val bytes = generateMapPngBytes(blockInfo, isFullMap, coupeLetter)
            val fileName = "${getMapBaseFilename(blockInfo, isFullMap, coupeLetter)}.png"
            val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
            val imgFile = File(reportsDir, fileName)
            FileOutputStream(imgFile).use { it.write(bytes) }

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", imgFile)
            val yr = blockInfo.mapYear.ifBlank { ForestryMath.currentYearString() }
            val coupe = if (!isFullMap) {
                blockInfo.coupes.find { it.letter == coupeLetter } ?: blockInfo.coupes.firstOrNull()
            } else null
            val summaryText = if (isFullMap || coupe == null) {
                "State Timber Corporation - Full Detailed Plantation Map ($yr)\n" +
                    "Plantation: ${PlantationMappingEngine.formatTitleBlockPart(blockInfo.plantation, blockInfo.block).ifBlank { "-" }}\n" +
                    "Extent: ${String.format(Locale.US, "%.1f", blockInfo.extentHa)} ha | Coupes: ${blockInfo.coupes.size}"
            } else {
                "State Timber Corporation - ${coupe.fullName} Plan ($yr)\n" +
                    "Extent: ${String.format(Locale.US, "%.1f", coupe.areaHa)} ha | Depots: ${blockInfo.depotDistances.size}"
            }

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, fileName)
                putExtra(Intent.EXTRA_TEXT, summaryText)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val pm = context.packageManager
            val waIntent = Intent(intent).setPackage("com.whatsapp").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val launchIntent = if (waIntent.resolveActivity(pm) != null) {
                waIntent
            } else {
                Intent.createChooser(intent, "Share STC Plantation Map").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(launchIntent)
            Result.success(fileName)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Core A4 Sheet Vector Renderer (595 x 842 logical pt)
    // -------------------------------------------------------------------------

    private fun drawMapSheet(
        canvas: Canvas,
        blockInfo: BlockInfo,
        isFullMap: Boolean,
        coupeLetter: String?
    ) {
        canvas.drawColor(Color.WHITE)

        val yr = blockInfo.mapYear.ifBlank { ForestryMath.currentYearString() }
        val plantTrim = blockInfo.plantation.trim()
        val plantUpper = plantTrim.ifBlank { "FOREST" }.uppercase(Locale.US)
        val blkStr = blockInfo.block.ifBlank { "01/001" }
        val blkTitle = PlantationMappingEngine.formatTitleBlockPart(blockInfo.plantation, blkStr).uppercase(Locale.US)
        val speciesStr = blockInfo.primarySpecies.ifBlank { "Timber" }
        val coupe = if (!isFullMap) {
            blockInfo.coupes.find { it.letter == coupeLetter } ?: blockInfo.coupes.firstOrNull()
        } else null
        val codeOnly = coupe?.let {
            PlantationMappingEngine.formatCoupeCodeOnly(blockInfo.plantation, blkStr, it.letter).uppercase(Locale.US)
        } ?: blkStr.uppercase(Locale.US)

        val pSerifBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_BLACK
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val pSansBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_BLACK
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
        val pSans = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_BLACK
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            textAlign = Paint.Align.LEFT
        }
        val pBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_BLACK
            style = Paint.Style.STROKE
            strokeWidth = 1.25f
        }

        // Full Outer Frame Box (Encloses Header + Map/Legend + Depot Distances Table + Officer Signatures on 1 A4 Page)
        val frameL = 22f
        val frameT = 18f
        val frameR = A4_W - 22f
        val frameB = A4_H - 18f
        canvas.drawRect(frameL, frameT, frameR, frameB, pBorder)

        // 1. Top Official Header inside Outer Box
        val maxHeaderW = frameR - frameL - 20f
        pSerifBold.textAlign = Paint.Align.CENTER
        pSerifBold.textSize = 13.5f
        canvas.drawText("STATE TIMBER CORPORATION - SRI LANKA", A4_W / 2f, frameT + 20f, pSerifBold)

        pSerifBold.textSize = 11.4f
        val defaultLine2 = if (isFullMap || coupe == null) {
            if (plantTrim.isNotBlank()) "$plantUpper PLANTATION: FULL PLANTATION MAP ($yr)"
            else "FOREST PLANTATION: FULL PLANTATION MAP ($yr)"
        } else {
            if (plantTrim.isNotBlank()) "$plantUpper PLANTATION: COUPE $codeOnly"
            else "FOREST PLANTATION: COUPE $codeOnly"
        }
        val topLine2 = blockInfo.headerTitleLine2.trim().ifBlank { defaultLine2 }
        while (pSerifBold.textSize > 8.5f && pSerifBold.measureText(topLine2) > maxHeaderW) {
            pSerifBold.textSize -= 0.4f
        }
        canvas.drawText(topLine2, A4_W / 2f, frameT + 35f, pSerifBold)

        pSerifBold.textSize = 11.4f
        val defaultLine3 = if (isFullMap || coupe == null) {
            "FOREST INVENTORY & COMPARTMENT ACCESS PLAN ($yr)"
        } else {
            "ACCESS LOGISTICS & TIMBER HARVESTING PLAN ($yr)"
        }
        val topLine3 = blockInfo.headerTitleLine3.trim().ifBlank { defaultLine3 }
        while (pSerifBold.textSize > 8.5f && pSerifBold.measureText(topLine3) > maxHeaderW) {
            pSerifBold.textSize -= 0.4f
        }
        canvas.drawText(topLine3, A4_W / 2f, frameT + 50f, pSerifBold)

        val headerDivY = frameT + 58f
        canvas.drawLine(frameL, headerDivY, frameR, headerDivY, pBorder)

        // 2. Sub-Title & Felling System inside body section (both strictly centered)
        val maxSubW = frameR - frameL - 28f
        pSansBold.textAlign = Paint.Align.CENTER
        pSansBold.textSize = 11.8f
        val defaultSub1 = if (isFullMap || coupe == null) blkTitle else coupe.fullName.uppercase(Locale.US)
        val subLine1 = blockInfo.subHeaderTitle.trim().ifBlank { defaultSub1 }
        while (pSansBold.textSize > 8.5f && pSansBold.measureText(subLine1) > maxSubW) {
            pSansBold.textSize -= 0.4f
        }
        canvas.drawText(subLine1, A4_W / 2f, headerDivY + 18f, pSansBold)

        pSans.textAlign = Paint.Align.CENTER
        pSans.textSize = 9.8f
        val defaultSub2 = "${blockInfo.fellingSystem} - $yr ($speciesStr)"
        val subLine2 = blockInfo.subHeaderSubtitle.trim().ifBlank { defaultSub2 }
        while (pSans.textSize > 7.8f && pSans.measureText(subLine2) > maxSubW) {
            pSans.textSize -= 0.3f
        }
        canvas.drawText(subLine2, A4_W / 2f, headerDivY + 31.5f, pSans)
        pSans.textAlign = Paint.Align.LEFT
        pSansBold.textAlign = Paint.Align.LEFT

        // 3. Metadata Top-Left & North Scale Badge Top-Right (strictly above mapT)
        val metaTop = headerDivY + 46f
        pSans.textSize = 9.6f
        val (divStr, rngStr, beatStr) = PlantationMappingEngine.deriveBlockDisplayMeta(blockInfo)
        val extVal = if (isFullMap || coupe == null) blockInfo.extentHa else coupe.areaHa
        val colMetaValX = frameL + 58f
        canvas.drawText("Division", frameL + 14f, metaTop, pSans)
        canvas.drawText("- $divStr", colMetaValX, metaTop, pSans)
        canvas.drawText("Range", frameL + 14f, metaTop + 12.5f, pSans)
        canvas.drawText("- $rngStr", colMetaValX, metaTop + 12.5f, pSans)
        canvas.drawText("Beat", frameL + 14f, metaTop + 25f, pSans)
        canvas.drawText("- $beatStr", colMetaValX, metaTop + 25f, pSans)
        canvas.drawText("Extent", frameL + 14f, metaTop + 37.5f, pSans)
        canvas.drawText("- ${String.format(Locale.US, "%.1f", extVal)} Hec", colMetaValX, metaTop + 37.5f, pSans)

        // Pre-calculate Depot Table layout & height so Map, Table, and Signatures all fit comfortably inside frameB
        val innerPad = 12f
        val mapL = frameL + innerPad
        val mapT = headerDivY + 90f
        val legW = 160f
        val legL = frameR - innerPad - legW
        val mapR = legL - 10f

        val showDepotSection = !isFullMap || blockInfo.depotDistances.isNotEmpty()
        val depots = blockInfo.depotDistances.take(5)
        val tblL = frameL + innerPad
        val tblR = frameR - innerPad
        val tblW = tblR - tblL
        val labelColW = (tblW * if (depots.size <= 2) 0.25f else 0.23f).coerceIn(104f, 124f)
        val depotDisplayNames = depots.map { d ->
            if (d.depotName.endsWith("Depot", true) || d.depotName.contains("Complex", true)) {
                d.depotName
            } else "${d.depotName} Depot"
        }
        val rawDepotWeights = depotDisplayNames.map { it.length.coerceIn(10, 26).toFloat() }
        val totalDepotWeight = rawDepotWeights.sum().coerceAtLeast(1f)
        val depotColWidths = rawDepotWeights.map { w -> (tblW - labelColW) * (w / totalDepotWeight) }

        val pHeaderMeasure = Paint(pSansBold).apply { textSize = 8.1f }
        val wrappedDepotNames = depotDisplayNames.mapIndexed { idx, nm ->
            wrapTextLines(nm, pHeaderMeasure, (depotColWidths[idx] - 7f).coerceAtLeast(36f))
        }
        val maxDepotHeaderLines = wrappedDepotNames.maxOfOrNull { it.size } ?: 1
        val h1 = 16.5f
        val h2 = max(21f, maxDepotHeaderLines * 10.2f + 7f)
        val rowH = 18.0f
        val allRoadRows = listOf<Triple<String, (com.example.data.DepotDistanceEntry) -> String, String>>(
            Triple("Forest Road", { it.forestRoadKm }, ""),
            Triple("Gravel Road", { it.gravelRoadKm }, ""),
            Triple("Proposed Forest Road", { it.proposedForestRoadKm }, "*"),
            Triple("Main Road", { it.mainRoadKm }, "")
        )
        val visibleRows = if (depots.isEmpty()) {
            emptyList()
        } else {
            allRoadRows.filter { (_, sel, _) -> depots.any { d -> sel(d).trim().isNotEmpty() } }
        }
        val hasProposedNote = visibleRows.any { it.third == "*" }
        val dataRowsH = if (visibleRows.isEmpty()) rowH else (visibleRows.size + 1) * rowH
        val depotSectionH = if (showDepotSection) {
            14f + h1 + h2 + dataRowsH + (if (hasProposedNote) 13f else 0f)
        } else 0f

        val sigReservedTop = frameB - 42f
        val targetMapB = if (isFullMap || coupe == null) 542f else 518f
        val maxAllowedMapB = if (showDepotSection) (sigReservedTop - depotSectionH - 16f) else (sigReservedTop - 16f)
        val mapB = min(targetMapB, maxAllowedMapB).coerceAtLeast(mapT + 220f)

        val allExtraPts = buildList {
            addAll(blockInfo.boundaryCoords)
            blockInfo.coupes.filter { it.visible }.forEach { addAll(it.polygon) }
            blockInfo.roadSegments.filter { it.visible && !it.isAutoGenerated && !it.id.startsWith("osm-") }.forEach { addAll(it.points) }
            blockInfo.manualWaysideDepots.filter { it.visible }.forEach { add(BoundaryCoord(it.lat, it.lng)) }
            blockInfo.manualRoadBreaks.filter { it.visible }.forEach { add(BoundaryCoord(it.lat, it.lng)) }
            blockInfo.manualCoupeDividers.filter { it.visible }.forEach { addAll(it.points) }
            blockInfo.manualTextAnnotations.filter { it.visible }.forEach { add(BoundaryCoord(it.lat, it.lng)) }
        }
        val effectiveBoundary = blockInfo.boundaryCoords.ifEmpty { allExtraPts }
        val visibleCoupes = blockInfo.coupes.filter { it.visible }
        val visibleRoads = blockInfo.roadSegments.filter { it.visible && !it.isAutoGenerated && !it.id.startsWith("osm-") }
        val mapProj = PlantationMappingEngine.buildTrueGpsMapProjection(
            boundary = effectiveBoundary,
            coupes = visibleCoupes,
            roads = visibleRoads,
            activeCoupeLetter = if (isFullMap) null else coupe?.letter
        )
        val mapCam = buildStaticMapCamera(mapProj.viewport, mapL, mapT, mapR, mapB)
        val dynamicScaleText = PlantationMappingEngine.formatDynamicScaleRatio(mapCam.mPerPdfPt, isPdfPt = true)
        val displayedScaleText = blockInfo.manualScaleOverride.trim().ifBlank { dynamicScaleText }

        drawNorthBadge(canvas, frameR - 36f, headerDivY + 36f, displayedScaleText)

        // 4. Two-Column Upper Body (~70% Map Left, ~30% Legends + Coupe Boundaries Right)
        val mapFramePaint = Paint(pBorder).apply { strokeWidth = 1.0f }
        canvas.drawRect(mapL, mapT, mapR, mapB, mapFramePaint)
        canvas.save()
        canvas.clipRect(mapL, mapT, mapR, mapB)
        drawVectorMapGeometry(
            canvas = canvas,
            l = mapL,
            t = mapT,
            r = mapR,
            b = mapB,
            blockInfo = blockInfo,
            activeCoupeLetter = if (isFullMap) null else coupe?.letter,
            preProj = mapProj,
            preCam = mapCam
        )
        canvas.restore()
        canvas.drawRect(mapL, mapT, mapR, mapB, mapFramePaint)

        // Right Column Top: Legends Box
        val namedMainRoad = visibleRoads.firstOrNull {
            it.roadClass == RoadClass.MAIN_ROAD && it.name.isNotBlank() && !it.name.equals("Main Road", ignoreCase = true)
        }?.name?.trim()
        val legH = drawCompactLegendBox(canvas, legL, mapT, legW, namedMainRoad)

        // Right Column Bottom: COUPE BOUNDARIES / BLOCK SUMMARY directly beneath Legends
        var sy = mapT + legH + 12f
        if (isFullMap || coupe == null) {
            val blockSurr = blockInfo.blockSurroundings
            pSansBold.textSize = 8.9f
            canvas.drawText("COMPARTMENT BOUNDARIES", legL, sy, pSansBold)
            sy += 11.5f
            val bRows = listOf(
                "North" to blockSurr.north.trim().ifBlank { "-" },
                "East" to blockSurr.east.trim().ifBlank { "-" },
                "South" to blockSurr.south.trim().ifBlank { "-" },
                "West" to blockSurr.west.trim().ifBlank { "-" }
            )
            pSans.textSize = 8.2f
            val valOffsetX = 33f
            val wrapMaxW = (legW - valOffsetX - 6f).coerceAtLeast(60f)
            bRows.forEach { (dir, desc) ->
                pSansBold.textSize = 8.2f
                canvas.drawText(dir, legL, sy, pSansBold)
                val wrapped = wrapTextLines(desc, pSans, wrapMaxW)
                wrapped.take(2).forEachIndexed { lineIdx, line ->
                    val prefix = if (lineIdx == 0) "- " else "  "
                    canvas.drawText("$prefix$line", legL + valOffsetX, sy, pSans)
                    sy += 10.5f
                }
                sy += 1.0f
            }
            sy += 5f
            pSansBold.textSize = 8.8f
            canvas.drawText("COUPE AREA SUMMARY", legL, sy, pSansBold)
            sy += 6f
            val cellBorder = Paint(pBorder).apply { strokeWidth = 0.75f }
            val cRowH = 14.5f
            val w1 = legW * 0.66f
            if (visibleCoupes.isEmpty()) {
                canvas.drawRect(legL, sy, legL + w1, sy + cRowH, cellBorder)
                canvas.drawRect(legL + w1, sy, legL + legW, sy + cRowH, cellBorder)
                pSansBold.textSize = 7.9f
                canvas.drawText(truncateFit(plantTrim.ifBlank { "Total Extent" }, pSansBold, w1 - 6f), legL + 4f, sy + 10.5f, pSansBold)
                pSans.textSize = 7.9f
                canvas.drawText("${String.format(Locale.US, "%.1f", blockInfo.extentHa)} Hec", legL + w1 + 4f, sy + 10.5f, pSans)
                sy += cRowH
            } else {
                val maxRows = min(6, visibleCoupes.size)
                for (i in 0 until maxRows) {
                    val c = visibleCoupes[i]
                    val ry = sy + i * cRowH
                    if (ry + cRowH > mapB + 4f) break
                    canvas.drawRect(legL, ry, legL + w1, ry + cRowH, cellBorder)
                    canvas.drawRect(legL + w1, ry, legL + legW, ry + cRowH, cellBorder)
                    pSansBold.textSize = 7.9f
                    canvas.drawText(truncateFit(c.fullName, pSansBold, w1 - 6f), legL + 4f, ry + 10.5f, pSansBold)
                    pSans.textSize = 7.9f
                    canvas.drawText("${String.format(Locale.US, "%.1f", c.areaHa)} ha", legL + w1 + 4f, ry + 10.5f, pSans)
                }
                sy += min(maxRows, ((mapB + 4f - sy) / cRowH).toInt().coerceAtLeast(0)) * cRowH
            }
        } else {
            pSansBold.textSize = 9.0f
            canvas.drawText("COUPE BOUNDARIES", legL, sy, pSansBold)
            sy += 12.5f
            val mb = coupe.manualBoundaries
            val bs = blockInfo.blockSurroundings
            val rows = listOf(
                "North" to mb.north.trim().ifBlank { bs.north.trim() }.ifBlank { "-" },
                "East" to mb.east.trim().ifBlank { bs.east.trim() }.ifBlank { "-" },
                "South" to mb.south.trim().ifBlank { bs.south.trim() }.ifBlank { "-" },
                "West" to mb.west.trim().ifBlank { bs.west.trim() }.ifBlank { "-" }
            )
            pSans.textSize = 8.3f
            val valOffsetX = 33f
            val wrapMaxW = (legW - valOffsetX - 6f).coerceAtLeast(60f)
            rows.forEach { (dir, desc) ->
                pSansBold.textSize = 8.3f
                canvas.drawText(dir, legL, sy, pSansBold)
                val wrapped = wrapTextLines(desc, pSans, wrapMaxW)
                wrapped.take(2).forEachIndexed { lineIdx, line ->
                    val prefix = if (lineIdx == 0) "- " else "  "
                    canvas.drawText("$prefix$line", legL + valOffsetX, sy, pSans)
                    sy += 11.2f
                }
                sy += 1.2f
            }
        }

        // 5. Lower Full-Width Table: ACCESS TO DEPOTS AND TRANSPORT DISTANCES (proportional auto-sized columns + multi-line wrapping)
        if (showDepotSection) {
            val tabTop = min(max(mapB + 14f, sy + 6f), sigReservedTop - depotSectionH)
            pSansBold.textAlign = Paint.Align.LEFT
            pSansBold.textSize = 9.6f
            canvas.drawText("ACCESS TO DEPOTS AND TRANSPORT DISTANCES", tblL, tabTop, pSansBold)

            val cellBorder = Paint(pBorder).apply { strokeWidth = 0.8f }
            val cellFill = Paint().apply { color = COL_HEADER_BG; style = Paint.Style.FILL }

            var ry = tabTop + 6f
            canvas.drawRect(tblL, ry, tblL + labelColW, ry + h1, cellFill)
            canvas.drawRect(tblL, ry, tblL + labelColW, ry + h1, cellBorder)
            canvas.drawRect(tblL + labelColW, ry, tblR, ry + h1, cellFill)
            canvas.drawRect(tblL + labelColW, ry, tblR, ry + h1, cellBorder)
            pSansBold.textSize = 8.8f
            pSansBold.textAlign = Paint.Align.CENTER
            canvas.drawText("Name of the Depot", tblL + labelColW + (tblW - labelColW) / 2f, ry + 11.5f, pSansBold)
            ry += h1

            canvas.drawRect(tblL, ry, tblL + labelColW, ry + h2, cellBorder)
            pSansBold.textAlign = Paint.Align.LEFT
            pSansBold.textSize = 8.5f
            canvas.drawText("Name of Road", tblL + 6f, ry + h2 / 2f + 3f, pSansBold)
            if (depots.isEmpty()) {
                canvas.drawRect(tblL + labelColW, ry, tblR, ry + h2, cellBorder)
                pSans.textAlign = Paint.Align.CENTER
                pSans.textSize = 8.4f
                canvas.drawText("No Depots Configured", tblL + labelColW + (tblW - labelColW) / 2f, ry + h2 / 2f + 3f, pSans)
            } else {
                var cx = tblL + labelColW
                depots.forEachIndexed { idx, _ ->
                    val cw = depotColWidths[idx]
                    canvas.drawRect(cx, ry, cx + cw, ry + h2, cellBorder)
                    val lines = wrappedDepotNames[idx]
                    pSansBold.textAlign = Paint.Align.CENTER
                    pSansBold.textSize = 8.1f
                    val totalTextH = lines.size * 10.2f
                    val startY = ry + (h2 - totalTextH) / 2f + 8.0f
                    lines.forEachIndexed { lineIdx, line ->
                        canvas.drawText(line, cx + cw / 2f, startY + lineIdx * 10.2f, pSansBold)
                    }
                    cx += cw
                }
            }
            ry += h2

            if (visibleRows.isEmpty()) {
                canvas.drawRect(tblL, ry, tblR, ry + rowH, cellBorder)
                pSans.textAlign = Paint.Align.CENTER
                pSans.textSize = 8.3f
                canvas.drawText("No Road Distances Entered", tblL + tblW / 2f, ry + 12f, pSans)
                ry += rowH
            } else {
                visibleRows.forEach { (rTitle, sel, suffix) ->
                    canvas.drawRect(tblL, ry, tblL + labelColW, ry + rowH, cellBorder)
                    pSans.textAlign = Paint.Align.LEFT
                    pSans.textSize = 8.5f
                    canvas.drawText(rTitle, tblL + 6f, ry + 12f, pSans)
                    var cx = tblL + labelColW
                    depots.forEachIndexed { idx, d ->
                        val cw = depotColWidths[idx]
                        canvas.drawRect(cx, ry, cx + cw, ry + rowH, cellBorder)
                        val v = sel(d).trim()
                        if (v.isNotEmpty()) {
                            pSans.textAlign = Paint.Align.CENTER
                            pSans.textSize = 8.5f
                            canvas.drawText("$v Km$suffix", cx + cw / 2f, ry + 12f, pSans)
                        }
                        cx += cw
                    }
                    ry += rowH
                }
                // Total Distance summary row
                canvas.drawRect(tblL, ry, tblL + labelColW, ry + rowH, cellFill)
                canvas.drawRect(tblL, ry, tblL + labelColW, ry + rowH, cellBorder)
                pSansBold.textAlign = Paint.Align.LEFT
                pSansBold.textSize = 8.6f
                canvas.drawText("Total Distance", tblL + 6f, ry + 12f, pSansBold)
                var cx = tblL + labelColW
                depots.forEachIndexed { idx, d ->
                    val cw = depotColWidths[idx]
                    canvas.drawRect(cx, ry, cx + cw, ry + rowH, cellFill)
                    canvas.drawRect(cx, ry, cx + cw, ry + rowH, cellBorder)
                    val tot = PlantationMappingEngine.totalDepotDistanceFormatted(d)
                    if (tot.isNotEmpty()) {
                        pSansBold.textAlign = Paint.Align.CENTER
                        pSansBold.textSize = 8.6f
                        canvas.drawText(tot, cx + cw / 2f, ry + 12f, pSansBold)
                    }
                    cx += cw
                }
                ry += rowH
            }

            if (hasProposedNote) {
                pSans.textAlign = Paint.Align.LEFT
                pSans.textSize = 7.3f
                canvas.drawText(
                    "*Note: Proposed Forest Road distance represents the access segment to the nearest main/gravel road intersection.",
                    tblL,
                    ry + 10.5f,
                    pSans
                )
            }
        }

        // 6. Bottom Officer Signatures Enclosed Strictly Inside Outer Report Page Frame
        val pSigLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_BLACK
            style = Paint.Style.STROKE
            strokeWidth = 0.85f
        }
        val sigLineY = frameB - 20f
        val leftX1 = frameL + 16f
        val leftX2 = frameL + 148f
        val midX1 = A4_W / 2f - 66f
        val midX2 = A4_W / 2f + 66f
        val rightX1 = frameR - 148f
        val rightX2 = frameR - 16f

        canvas.drawLine(leftX1, sigLineY, leftX2, sigLineY, pSigLine)
        canvas.drawLine(midX1, sigLineY, midX2, sigLineY, pSigLine)
        canvas.drawLine(rightX1, sigLineY, rightX2, sigLineY, pSigLine)

        pSerifBold.textSize = 9.8f
        pSerifBold.textAlign = Paint.Align.CENTER
        canvas.drawText("Coupe Officer", (leftX1 + leftX2) / 2f, frameB - 7f, pSerifBold)
        canvas.drawText("ARM", (midX1 + midX2) / 2f, frameB - 7f, pSerifBold)
        canvas.drawText("RM", (rightX1 + rightX2) / 2f, frameB - 7f, pSerifBold)
    }

    private fun drawNorthBadge(canvas: Canvas, cx: Float, top: Float, scaleText: String) {
        val pText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_BLACK
            textSize = 9.5f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val pLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_BLACK
            style = Paint.Style.STROKE
            strokeWidth = 1.25f
        }
        canvas.drawText("N", cx, top + 8f, pText)
        val arrowT = top + 12f
        val arrowB = top + 40f
        val head = Path().apply {
            moveTo(cx, arrowT)
            lineTo(cx + 6.5f, arrowT + 14f)
            lineTo(cx, arrowT + 10f)
            lineTo(cx - 6.5f, arrowT + 14f)
            close()
        }
        canvas.drawPath(head, pLine)
        canvas.drawLine(cx, arrowT + 10f, cx, arrowB, pLine)
        if (scaleText.isNotBlank()) {
            pText.textSize = 8.8f
            canvas.drawText(scaleText, cx, arrowB + 10.5f, pText)
        }
    }

    private fun drawVectorMapGeometry(
        canvas: Canvas,
        l: Float,
        t: Float,
        r: Float,
        b: Float,
        blockInfo: BlockInfo,
        activeCoupeLetter: String?,
        preProj: PlantationMappingEngine.CartographicMapProjection? = null,
        preCam: StaticMapCamera? = null
    ) {
        val boundary = blockInfo.boundaryCoords
        val visibleCoupes = blockInfo.coupes.filter { it.visible && it.polygon.size >= 3 }
        val visibleRoads = blockInfo.roadSegments.filter {
            it.visible && !it.isAutoGenerated && !it.id.startsWith("osm-") && it.points.size >= 2
        }

        val allPts = buildList {
            addAll(boundary)
            visibleCoupes.forEach { addAll(it.polygon) }
            visibleRoads.forEach { addAll(it.points) }
            blockInfo.manualWaysideDepots.filter { it.visible }.forEach { add(BoundaryCoord(it.lat, it.lng)) }
            blockInfo.manualRoadBreaks.filter { it.visible }.forEach { add(BoundaryCoord(it.lat, it.lng)) }
            blockInfo.manualCoupeDividers.filter { it.visible }.forEach { addAll(it.points) }
            blockInfo.manualTextAnnotations.filter { it.visible }.forEach { add(BoundaryCoord(it.lat, it.lng)) }
        }
        val targetCoupe = activeCoupeLetter?.let { letter ->
            visibleCoupes.find { it.letter.equals(letter, ignoreCase = true) }
        }
        val isBlockWise = targetCoupe != null
        val displayCoupes = if (isBlockWise) listOf(targetCoupe!!) else visibleCoupes
        val effectiveBoundary = boundary.ifEmpty { allPts }
        val proj = preProj ?: PlantationMappingEngine.buildTrueGpsMapProjection(
            effectiveBoundary, visibleCoupes, visibleRoads, activeCoupeLetter = activeCoupeLetter
        )
        val cam = preCam ?: buildStaticMapCamera(proj.viewport, l, t, r, b)

        // 0. Adaptive Ecological Hillshade + Topographic Contour Relief (100% offline, works across all zones)
        val hsW = 240
        val hsH = 240
        val hsPixels = PlantationMappingEngine.generateHillshadePixels(
            widthPx = hsW,
            heightPx = hsH,
            minLat = proj.viewport.minLat,
            maxLat = proj.viewport.maxLat,
            minLng = proj.viewport.minLng,
            maxLng = proj.viewport.maxLng,
            zone = blockInfo.ecologicalZone
        )
        val hsBmp = Bitmap.createBitmap(hsPixels, hsW, hsH, Bitmap.Config.ARGB_8888)
        try {
            val pTile = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(hsBmp, null, RectF(l, t, r, b), pTile)
        } finally {
            hsBmp.recycle()
        }

        val zonePal = PlantationMappingEngine.terrainPalette(blockInfo.ecologicalZone)
        val pContourMajor = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = zonePal.contourMajorArgb
            alpha = 135
            style = Paint.Style.STROKE
            strokeWidth = 0.85f
        }
        val pContourMinor = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = zonePal.contourMinorArgb
            alpha = 95
            style = Paint.Style.STROKE
            strokeWidth = 0.5f
        }
        val mapW = r - l
        val mapH = b - t
        PlantationMappingEngine.generateContourSegmentsNormalized(
            cols = 42,
            rows = 42,
            minLat = proj.viewport.minLat,
            maxLat = proj.viewport.maxLat,
            minLng = proj.viewport.minLng,
            maxLng = proj.viewport.maxLng,
            zone = blockInfo.ecologicalZone
        ).forEach { (isMajor, seg) ->
            canvas.drawLine(
                l + seg[0] * mapW,
                t + seg[1] * mapH,
                l + seg[2] * mapW,
                t + seg[3] * mapH,
                if (isMajor) pContourMajor else pContourMinor
            )
        }

        fun toXRaw(c: BoundaryCoord): Float = cam.toPx(c).first
        fun toYRaw(c: BoundaryCoord): Float = cam.toPx(c).second
        fun toX(c: BoundaryCoord) = toXRaw(proj.projectCoord(c))
        fun toY(c: BoundaryCoord) = toYRaw(proj.projectCoord(c))

        val polySrc = if (isBlockWise) targetCoupe!!.polygon
        else (boundary.takeIf { it.size >= 3 } ?: visibleCoupes.flatMap { it.polygon })
        val polyPx = polySrc.map { toX(it) to toY(it) }

        val pFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val pCoupeEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1F2937")
            style = Paint.Style.STROKE
            strokeWidth = 0.85f
            strokeJoin = Paint.Join.ROUND
        }
        val pDividerHalo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_DIVIDER_YELLOW_HALO
            alpha = 110
            style = Paint.Style.STROKE
            strokeWidth = 2.6f
            strokeCap = Paint.Cap.ROUND
        }
        val pDividerStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_DIVIDER_YELLOW
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
            strokeCap = Paint.Cap.ROUND
        }
        val pOuterBoundaryStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_BOUNDARY_MAROON
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
            strokeJoin = Paint.Join.ROUND
        }
        val pBorderStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_BLACK
            style = Paint.Style.STROKE
            strokeWidth = 1.0f
        }

        // 1. Visible Coupe Polygons (block-wise renders ONLY the selected coupe inside red boundary)
        if (displayCoupes.isNotEmpty()) {
            displayCoupes.forEach { coupe ->
                val path = Path().apply {
                    moveTo(toX(coupe.polygon.first()), toY(coupe.polygon.first()))
                    coupe.polygon.drop(1).forEach { lineTo(toX(it), toY(it)) }
                    close()
                }
                pFill.color = COL_COUPE_FILL_ACTIVE
                canvas.drawPath(path, pFill)
                canvas.drawPath(path, pCoupeEdge)
            }
        } else if (blockInfo.showPlantationBoundary && boundary.size >= 3) {
            val path = Path().apply {
                moveTo(toX(boundary.first()), toY(boundary.first()))
                boundary.drop(1).forEach { lineTo(toX(it), toY(it)) }
                close()
            }
            pFill.color = COL_COUPE_FILL_ACTIVE
            canvas.drawPath(path, pFill)
        }

        // 2. Coupe Boundaries (internal subdivision dividers + manual divider polylines)
        if (blockInfo.showCoupeDividers) {
            if (!isBlockWise) {
                PlantationMappingEngine.extractInternalCoupeDividers(boundary, visibleCoupes).forEach { (cA, cB) ->
                    canvas.drawLine(toX(cA), toY(cA), toX(cB), toY(cB), pDividerHalo)
                    canvas.drawLine(toX(cA), toY(cA), toX(cB), toY(cB), pDividerStroke)
                }
            }
            blockInfo.manualCoupeDividers.filter { it.visible && it.points.size >= 2 }.forEach { div ->
                val path = Path().apply {
                    moveTo(toX(div.points.first()), toY(div.points.first()))
                    div.points.drop(1).forEach { lineTo(toX(it), toY(it)) }
                }
                canvas.drawPath(path, pDividerHalo)
                canvas.drawPath(path, pDividerStroke)
            }
        }

        // 3. Red Plantation Boundary Outline (#8B1E1E) — wraps active coupe only in block-wise mode
        val redOutlinePoly = if (isBlockWise) targetCoupe!!.polygon else boundary
        if ((isBlockWise || blockInfo.showPlantationBoundary) && redOutlinePoly.size >= 3) {
            val bPath = Path().apply {
                moveTo(toX(redOutlinePoly.first()), toY(redOutlinePoly.first()))
                redOutlinePoly.drop(1).forEach { lineTo(toX(it), toY(it)) }
                close()
            }
            canvas.drawPath(bPath, pOuterBoundaryStroke)
        }

        // 4. Visible Manual Road Polylines
        val pRoad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        visibleRoads.forEach { road ->
            val pts = proj.projectPolyline(road.points)
            val path = Path().apply {
                moveTo(toXRaw(pts.first()), toYRaw(pts.first()))
                pts.drop(1).forEach { lineTo(toXRaw(it), toYRaw(it)) }
            }
            when (road.roadClass) {
                RoadClass.MAIN_ROAD -> {
                    pRoad.pathEffect = null
                    pRoad.color = COL_MAIN_ROAD_HALO; pRoad.strokeWidth = 5.6f
                    canvas.drawPath(path, pRoad)
                    pRoad.color = COL_MAIN_ROAD_BLACK; pRoad.strokeWidth = 3.8f
                    canvas.drawPath(path, pRoad)
                }
                RoadClass.GRAVEL_ROAD -> {
                    pRoad.pathEffect = null
                    pRoad.color = COL_GRAVEL_CASING; pRoad.strokeWidth = 3.8f
                    canvas.drawPath(path, pRoad)
                    pRoad.color = COL_GRAVEL_FILL; pRoad.strokeWidth = 1.9f
                    canvas.drawPath(path, pRoad)
                }
                RoadClass.FOREST_TRACK -> {
                    pRoad.color = COL_FOREST_ROAD_GREY; pRoad.strokeWidth = 1.5f
                    pRoad.pathEffect = DashPathEffect(floatArrayOf(4.5f, 3.5f), 0f)
                    canvas.drawPath(path, pRoad)
                }
                RoadClass.PROPOSED_FOREST_ROAD -> {
                    pRoad.pathEffect = null
                    pRoad.color = COL_PROPOSED_CASING; pRoad.strokeWidth = 3.4f
                    canvas.drawPath(path, pRoad)
                    pRoad.color = COL_PROPOSED_FILL; pRoad.strokeWidth = 1.5f
                    canvas.drawPath(path, pRoad)
                }
            }
        }

        // 5. Manual Road Break (//) Symbols + Callout Labels
        val pGap = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 5.6f
            strokeCap = Paint.Cap.BUTT
        }
        val pSlash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_GRAVEL_CASING
            style = Paint.Style.STROKE
            strokeWidth = 1.4f
            strokeCap = Paint.Cap.ROUND
        }
        val pBreakLbl = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_BLACK
            textSize = 7.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
        val pBreakLblHalo = Paint(pBreakLbl).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
            strokeJoin = Paint.Join.ROUND
            color = Color.WHITE
        }
        blockInfo.manualRoadBreaks.filter { it.visible }.forEach { br ->
            val bx = toX(BoundaryCoord(br.lat, br.lng))
            val by = toY(BoundaryCoord(br.lat, br.lng))
            if (bx !in l..r || by !in t..b) return@forEach
            val rad = Math.toRadians(br.angleDeg)
            val tx = cos(rad).toFloat()
            val ty = sin(rad).toFloat()
            val nx = -ty
            val ny = tx
            val gapHalf = 4.2f
            canvas.drawLine(bx - tx * gapHalf, by - ty * gapHalf, bx + tx * gapHalf, by + ty * gapHalf, pGap)
            val slashHalf = 4.2f
            for (s in listOf(-2.0f, 2.0f)) {
                val cx = bx + tx * s
                val cy = by + ty * s
                canvas.drawLine(
                    cx - nx * slashHalf - tx * 1.4f,
                    cy - ny * slashHalf - ty * 1.4f,
                    cx + nx * slashHalf + tx * 1.4f,
                    cy + ny * slashHalf + ty * 1.4f,
                    pSlash
                )
            }
            val lines = br.label.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
            lines.forEachIndexed { idx, line ->
                val ly = by - 1f + idx * 8.2f
                val sz = if (idx == 0) 7.1f else 6.1f
                pBreakLbl.textSize = sz; pBreakLblHalo.textSize = sz
                pBreakLbl.typeface = Typeface.create(Typeface.DEFAULT, if (idx == 0) Typeface.BOLD else Typeface.NORMAL)
                pBreakLblHalo.typeface = pBreakLbl.typeface
                canvas.drawText(line, bx + 8.5f, ly, pBreakLblHalo)
                canvas.drawText(line, bx + 8.5f, ly, pBreakLbl)
            }
        }

        // 6. Manual Wayside Depots (+ legacy depot points if set)
        val allDepots = buildList {
            blockInfo.manualWaysideDepots.filter { it.visible }.forEach {
                add(it.name.ifBlank { "Wayside Depot" } to BoundaryCoord(it.lat, it.lng))
            }
            visibleCoupes.forEach { coupe ->
                coupe.waysideDepot?.let { add("Wayside Depot" to it) }
            }
        }
        val depotPts = mutableListOf<Pair<Float, Float>>()
        val pDepotLbl = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_BLACK
            textSize = 7.0f
            textAlign = Paint.Align.LEFT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val pDepotHalo = Paint(pDepotLbl).apply {
            style = Paint.Style.STROKE; strokeWidth = 2.2f; strokeJoin = Paint.Join.ROUND; color = Color.WHITE
        }
        allDepots.forEach { (dName, wd) ->
            val dx = toX(wd)
            val dy = toY(wd)
            if (dx !in l..r || dy !in t..b) return@forEach
            depotPts.add(dx to dy)
            pFill.color = Color.WHITE
            canvas.drawCircle(dx, dy, 4.8f, pFill)
            pFill.color = COL_WAYSIDE_AMBER
            canvas.drawCircle(dx, dy, 3.5f, pFill)
            canvas.drawCircle(dx, dy, 3.5f, pBorderStroke)
            pFill.color = COL_BLACK
            canvas.drawCircle(dx, dy, 1.3f, pFill)
            canvas.drawText(dName, dx + 6.5f, dy + 2.4f, pDepotHalo)
            canvas.drawText(dName, dx + 6.5f, dy + 2.4f, pDepotLbl)
        }

        // 7. Accurate Metric Scale Bar in bottom-left corner inside map frame (e.g. 0 ___ 100m)
        val sbSpec = PlantationMappingEngine.pickAccurateScaleBar(cam.mPerPdfPt, 26f, 68f)
        val barW = sbSpec.barPx
        val sbX = l + 8f
        val sbY = b - 10f
        val sbH = 3.2f
        pFill.color = Color.argb(215, 255, 255, 255)
        canvas.drawRect(sbX - 3f, sbY - 10f, sbX + barW + 14f, sbY + sbH + 3f, pFill)
        pFill.color = COL_BLACK
        canvas.drawRect(sbX, sbY, sbX + barW / 2f, sbY + sbH, pFill)
        pFill.color = Color.WHITE
        canvas.drawRect(sbX + barW / 2f, sbY, sbX + barW, sbY + sbH, pFill)
        canvas.drawRect(sbX, sbY, sbX + barW, sbY + sbH, pBorderStroke)
        val pSb = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_BLACK; textSize = 6.8f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val pSbHalo = Paint(pSb).apply {
            style = Paint.Style.STROKE; strokeWidth = 2.0f; strokeJoin = Paint.Join.ROUND; color = Color.WHITE
        }
        pSb.textAlign = Paint.Align.LEFT; pSbHalo.textAlign = Paint.Align.LEFT
        canvas.drawText("0", sbX, sbY - 2f, pSbHalo)
        canvas.drawText("0", sbX, sbY - 2f, pSb)
        pSb.textAlign = Paint.Align.CENTER; pSbHalo.textAlign = Paint.Align.CENTER
        canvas.drawText(sbSpec.label, sbX + barW, sbY - 2f, pSbHalo)
        canvas.drawText(sbSpec.label, sbX + barW, sbY - 2f, pSb)

        // 8. Cartographic Coupe & Manual Road Labels
        val pMeasure = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val labelPlan = PlantationMappingEngine.planCartographicLabels(
            frameL = l,
            frameT = t,
            frameR = r,
            frameB = b,
            densityScale = 0.95f,
            boundary = boundary,
            coupes = displayCoupes,
            roads = visibleRoads,
            activeCoupeLetter = activeCoupeLetter,
            blockLabel = blockInfo.block.trim(),
            plantationLabel = blockInfo.plantation.trim(),
            mainRoadTown1 = "",
            mainRoadTown2 = "",
            blockSurroundings = com.example.data.CoupeBoundariesSpec(),
            proj = proj,
            polyPx = polyPx,
            depotPx = depotPts,
            scaleBarRect = PlantationMappingEngine.MapBoxRect(
                left = sbX - 2f,
                top = sbY - 11f,
                right = sbX + barW + 6f,
                bottom = sbY + sbH + 2f
            ),
            toPx = { c -> toX(c) to toY(c) },
            toPxRaw = { c -> toXRaw(c) to toYRaw(c) },
            measureText = { txt, sz ->
                pMeasure.textSize = sz
                pMeasure.measureText(txt)
            }
        )

        val pRoadLbl = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 7.3f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val pRoadLblHalo = Paint(pRoadLbl).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            strokeJoin = Paint.Join.ROUND
            color = Color.WHITE
        }
        labelPlan.roadLabels.forEach { rl ->
            pRoadLbl.color = when (rl.roadClass) {
                RoadClass.MAIN_ROAD -> COL_BLACK
                RoadClass.PROPOSED_FOREST_ROAD -> COL_PROPOSED_CASING
                RoadClass.GRAVEL_ROAD -> COL_GRAVEL_CASING
                else -> COL_MUTED
            }
            val tf = Typeface.create(
                Typeface.DEFAULT,
                if (rl.roadClass == RoadClass.PROPOSED_FOREST_ROAD) Typeface.BOLD_ITALIC else Typeface.BOLD
            )
            pRoadLbl.typeface = tf
            pRoadLblHalo.typeface = tf
            canvas.save()
            canvas.translate(rl.x, rl.y)
            canvas.rotate(rl.angleDeg)
            canvas.drawText(rl.text, 0f, 0f, pRoadLblHalo)
            canvas.drawText(rl.text, 0f, 0f, pRoadLbl)
            canvas.restore()
        }

        // Coupe Labels & Center Dots
        val pLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val pHalo = Paint(pLabel).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            strokeJoin = Paint.Join.ROUND
            color = Color.WHITE
        }
        val pArea = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 6.9f
            color = Color.parseColor("#1E293B")
        }
        val pAreaHalo = Paint(pArea).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.1f
            strokeJoin = Paint.Join.ROUND
            color = Color.WHITE
        }
        labelPlan.coupeLabels.forEach { cl ->
            if (!cl.isBlockFallback) {
                pFill.color = COL_BLACK
                canvas.drawCircle(cl.x, cl.dotY, 1.8f, pFill)
            }
            val sz = if (cl.isBlockFallback) 9.8f else 8.2f
            pLabel.textSize = sz
            pHalo.textSize = sz
            pLabel.color = COL_BLACK
            canvas.drawText(cl.text, cl.x, cl.y, pHalo)
            canvas.drawText(cl.text, cl.x, cl.y, pLabel)
            if (cl.areaText.isNotBlank()) {
                canvas.drawText(cl.areaText, cl.x, cl.y + 8.6f, pAreaHalo)
                canvas.drawText(cl.areaText, cl.x, cl.y + 8.6f, pArea)
            }
        }

        // Manual Free Text Annotations (Places, Office Labels, Road Directions)
        val pFree = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_BLACK
            textSize = 7.4f
            textAlign = Paint.Align.CENTER
        }
        val pFreeHalo = Paint(pFree).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
            strokeJoin = Paint.Join.ROUND
            color = Color.WHITE
        }
        blockInfo.manualTextAnnotations.filter { it.visible && it.text.isNotBlank() }.forEach { lbl ->
            val lx = toX(BoundaryCoord(lbl.lat, lbl.lng))
            val ly = toY(BoundaryCoord(lbl.lat, lbl.lng))
            if (lx in l..r && ly in t..b) {
                val tf = Typeface.create(Typeface.DEFAULT, if (lbl.italic) Typeface.BOLD_ITALIC else Typeface.BOLD)
                pFree.typeface = tf
                pFreeHalo.typeface = tf
                canvas.drawText(lbl.text, lx, ly, pFreeHalo)
                canvas.drawText(lbl.text, lx, ly, pFree)
            }
        }
    }

    private fun drawCompactLegendBox(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        namedMainRoad: String? = null
    ): Float {
        val pBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_BLACK
            style = Paint.Style.STROKE
            strokeWidth = 0.85f
        }
        val pFill = Paint().apply { style = Paint.Style.FILL; color = Color.WHITE }

        val entries = listOf(
            Triple("Coupe", "", "box"),
            Triple("Plantation Boundary", "", "boundary_rect"),
            Triple("Main Road", namedMainRoad?.let { "(${it.take(26)})" } ?: "", "thick_solid"),
            Triple("Gravel Road", "(with Road Break Symbol)", "gravel_break"),
            Triple("Wayside Depot", "", "dot"),
            Triple("Forest Road", "", "dotted"),
            Triple("Coupe Boundaries", "", "yellow_solid"),
            Triple("Proposed Forest Road", "", "proposed_double")
        )
        val headerH = 16.5f
        val swW = 28f
        val rowHeights = entries.map { (_, sub, _) -> if (sub.isNotBlank()) 22.5f else 15.8f }
        val h = headerH + rowHeights.sum()

        canvas.drawRect(x, y, x + w, y + h, pFill)
        canvas.drawRect(x, y, x + w, y + h, pBorder)

        val pTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_BLACK
            textSize = 9.0f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("Legends", x + 5f, y + 11.8f, pTitle)
        canvas.drawLine(x, y + headerH, x + w, y + headerH, pBorder)

        val pText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_BLACK
            textSize = 7.4f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val pSubText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COL_BLACK
            textSize = 6.3f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val pLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.8f
        }

        var ry = y + headerH
        entries.forEachIndexed { idx, (label, sub, kind) ->
            val rH = rowHeights[idx]
            val cy = ry + rH / 2f
            canvas.drawRect(x, ry, x + swW, ry + rH, pBorder)
            when (kind) {
                "box" -> {
                    pFill.color = Color.parseColor("#6B9E72")
                    canvas.drawRect(x + 4f, ry + 3f, x + swW - 4f, ry + rH - 3f, pFill)
                    canvas.drawRect(x + 4f, ry + 3f, x + swW - 4f, ry + rH - 3f, pBorder)
                }
                "boundary_rect" -> {
                    pFill.color = Color.WHITE
                    canvas.drawRect(x + 4f, ry + 3f, x + swW - 4f, ry + rH - 3f, pFill)
                    pLine.color = COL_BOUNDARY_MAROON; pLine.strokeWidth = 1.9f; pLine.pathEffect = null
                    canvas.drawRect(x + 4f, ry + 3f, x + swW - 4f, ry + rH - 3f, pLine)
                }
                "thick_solid" -> {
                    pLine.color = COL_MAIN_ROAD_BLACK; pLine.strokeWidth = 3.2f; pLine.pathEffect = null
                    canvas.drawLine(x + 4f, cy, x + swW - 4f, cy, pLine)
                }
                "gravel_break" -> {
                    pLine.color = COL_GRAVEL_CASING; pLine.strokeWidth = 2.8f; pLine.pathEffect = null
                    canvas.drawLine(x + 3.5f, cy, x + swW - 3.5f, cy, pLine)
                    pLine.color = COL_GRAVEL_FILL; pLine.strokeWidth = 1.3f
                    canvas.drawLine(x + 3.5f, cy, x + swW - 3.5f, cy, pLine)
                    val mx = x + swW / 2f
                    pLine.color = Color.WHITE; pLine.strokeWidth = 4.2f
                    canvas.drawLine(mx - 3.5f, cy, mx + 3.5f, cy, pLine)
                    pLine.color = COL_GRAVEL_CASING; pLine.strokeWidth = 1.1f
                    canvas.drawLine(mx - 2.2f, cy + 3.2f, mx + 0.2f, cy - 3.2f, pLine)
                    canvas.drawLine(mx + 0.2f, cy + 3.2f, mx + 2.4f, cy - 3.2f, pLine)
                }
                "dot" -> {
                    pFill.color = Color.WHITE
                    canvas.drawCircle(x + swW / 2f, cy, 4.0f, pFill)
                    pFill.color = COL_WAYSIDE_AMBER
                    canvas.drawCircle(x + swW / 2f, cy, 3.0f, pFill)
                    pLine.color = COL_BLACK; pLine.pathEffect = null; pLine.strokeWidth = 0.9f
                    canvas.drawCircle(x + swW / 2f, cy, 3.0f, pLine)
                    pFill.color = COL_BLACK
                    canvas.drawCircle(x + swW / 2f, cy, 1.1f, pFill)
                }
                "dotted" -> {
                    pLine.color = COL_FOREST_ROAD_GREY; pLine.strokeWidth = 1.4f; pLine.pathEffect = DashPathEffect(floatArrayOf(2.5f, 2.5f), 0f)
                    canvas.drawLine(x + 4f, cy, x + swW - 4f, cy, pLine)
                }
                "yellow_solid" -> {
                    pLine.color = COL_DIVIDER_YELLOW; pLine.strokeWidth = 2.0f; pLine.pathEffect = null
                    canvas.drawLine(x + 4f, cy, x + swW - 4f, cy, pLine)
                }
                "proposed_double" -> {
                    pLine.color = COL_PROPOSED_CASING; pLine.strokeWidth = 2.8f; pLine.pathEffect = null
                    canvas.drawLine(x + 4f, cy, x + swW - 4f, cy, pLine)
                    pLine.color = COL_PROPOSED_FILL; pLine.strokeWidth = 1.3f
                    canvas.drawLine(x + 4f, cy, x + swW - 4f, cy, pLine)
                }
            }
            if (idx > 0) {
                canvas.drawLine(x, ry, x + w, ry, pBorder)
            }
            if (sub.isBlank()) {
                canvas.drawText(label, x + swW + 5f, cy + 2.6f, pText)
            } else {
                canvas.drawText(label, x + swW + 5f, ry + 9.2f, pText)
                canvas.drawText(truncateFit(sub, pSubText, w - swW - 8f), x + swW + 5f, ry + 18.0f, pSubText)
            }
            ry += rH
        }
        return h
    }

    private fun wrapTextLines(text: String, paint: Paint, maxW: Float): List<String> {
        val clean = text.trim()
        if (clean.isEmpty()) return listOf("")
        if (paint.measureText(clean) <= maxW) return listOf(clean)
        val words = clean.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val lines = mutableListOf<String>()
        var current = ""
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxW) {
                current = candidate
            } else {
                if (current.isNotEmpty()) {
                    lines.add(current)
                    current = ""
                }
                if (paint.measureText(word) <= maxW) {
                    current = word
                } else {
                    var part = ""
                    for (ch in word) {
                        val next = part + ch
                        if (paint.measureText(next) <= maxW || part.isEmpty()) {
                            part = next
                        } else {
                            lines.add(part)
                            part = ch.toString()
                        }
                    }
                    current = part
                }
            }
        }
        if (current.isNotEmpty()) lines.add(current)
        return lines.ifEmpty { listOf(clean) }
    }

    private fun truncateFit(text: String, paint: Paint, maxW: Float): String {
        if (paint.measureText(text) <= maxW) return text
        var s = text
        while (s.length > 1 && paint.measureText("$s..") > maxW) {
            s = s.dropLast(1)
        }
        return "$s.."
    }
}
