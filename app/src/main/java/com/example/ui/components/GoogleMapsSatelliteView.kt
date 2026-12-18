package com.example.ui.components

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.data.BoundaryCoord
import com.example.data.CoupePartition
import com.example.data.KmlPointMarker
import com.example.data.MapLayerMode
import com.example.data.MapRoadSegment
import com.example.data.PlannedPlot
import com.example.domain.ForestryMath
import com.example.domain.PlantationMappingEngine
import com.example.ui.theme.CardDarkBorder
import com.example.ui.theme.EmeraldButton
import com.example.ui.theme.ForestMintBorder
import com.example.ui.theme.MidnightHeaderBg
import com.example.ui.theme.MidnightNavyBg
import org.json.JSONArray
import org.json.JSONObject

private object GoogleMapsConfigHelper {
    private val PLACEHOLDER_RE = Regex(
        "^(MY_GOOGLE_MAPS_API_KEY|YOUR_API_KEY|YOUR_GOOGLE_MAPS_API_KEY|REPLACE_ME|INSERT_KEY)$",
        RegexOption.IGNORE_CASE
    )

    fun resolveValidApiKey(): String {
        val raw = BuildConfig.GOOGLE_MAPS_API_KEY.trim()
        return if (raw.isBlank() || PLACEHOLDER_RE.matches(raw)) "" else raw
    }
}

private class StcAndroidMapBridge(
    private val mainHandler: Handler,
    private val onLoaded: () -> Unit,
    private val onScaleUpdated: (Double) -> Unit,
    private val onError: (String, String) -> Unit
) {
    @JavascriptInterface
    fun onTilesLoaded() {
        mainHandler.post { onLoaded() }
    }

    @JavascriptInterface
    fun onScaleChanged(metersPerPx: Double) {
        if (metersPerPx.isFinite() && metersPerPx > 0.0) {
            mainHandler.post { onScaleUpdated(metersPerPx) }
        }
    }

    @JavascriptInterface
    fun onMapError(title: String, message: String) {
        mainHandler.post { onError(title, message) }
    }
}

/**
 * Genuine Google Maps JavaScript API Satellite & Hybrid View for Android.
 *
 * Strictly enforces:
 * - Official Google Maps Satellite (`MapTypeId.SATELLITE`) default with optional Hybrid (`HYBRID`) toggle
 * - Exact KML boundary sequence with `#00FF00` bright green outline and semi-transparent fill
 * - Named KML `<Point>` markers (e.g., `13F`), coupe divisions, roads, wayside depots, planned plots, user GPS
 * - Explicit configuration/auth/network/geometry error overlays (NO OpenStreetMap or synthetic fallbacks)
 * - API key sourced exclusively from `BuildConfig.GOOGLE_MAPS_API_KEY` (never hardcoded, logged, or rendered)
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GoogleMapsSatelliteView(
    boundary: List<BoundaryCoord>,
    kmlPointMarkers: List<KmlPointMarker> = emptyList(),
    coupes: List<CoupePartition> = emptyList(),
    roads: List<MapRoadSegment> = emptyList(),
    orderedPlots: List<PlannedPlot> = emptyList(),
    selectedPlotNo: Int? = null,
    userLoc: BoundaryCoord? = null,
    activeCoupeLetter: String? = null,
    boundaryLabel: String = "",
    boundaryAreaHa: Double? = null,
    mapLayer: MapLayerMode = MapLayerMode.SATELLITE,
    viewportBounds: PlantationMappingEngine.FocusedMapViewport? = null,
    zigzagBreaks: List<PlantationMappingEngine.ZigzagBreakMarker> = emptyList(),
    allowPartialBoundary: Boolean = false,
    allowFullscreenButton: Boolean = true,
    onSetMapLayer: ((MapLayerMode) -> Unit)? = null,
    onLocateClick: (() -> Unit)? = null,
    onScaleTextChange: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    testTagName: String = "google_maps_satellite_view"
) {
    val apiKey = remember { GoogleMapsConfigHelper.resolveValidApiKey() }
    var showFullscreen by remember { mutableStateOf(false) }

    val boundaryValidation = remember(boundary) {
        if (boundary.isEmpty()) null else ForestryMath.validateBoundaryGeometry(boundary)
    }

    val computedAreaHa = remember(boundary, boundaryAreaHa) {
        boundaryAreaHa ?: if (boundary.size >= 3) {
            ForestryMath.calculatePolygonMetrics(boundary).areaHa.takeIf { it.isFinite() && it > 0.0 }
        } else null
    }

    val geometryError: String? = remember(boundary, boundaryValidation, allowPartialBoundary) {
        when {
            boundary.isEmpty() -> null
            allowPartialBoundary && boundary.size < 3 -> null
            boundaryValidation != null && !boundaryValidation.valid ->
                boundaryValidation.error ?: "Invalid boundary geometry."
            else -> null
        }
    }

    val hasAnyFeature = remember(boundary, kmlPointMarkers, coupes, roads, orderedPlots, userLoc) {
        boundary.isNotEmpty() ||
            kmlPointMarkers.isNotEmpty() ||
            coupes.any { it.polygon.isNotEmpty() } ||
            roads.any { it.points.isNotEmpty() } ||
            orderedPlots.isNotEmpty() ||
            userLoc != null
    }

    val payloadJson = remember(
        boundary, kmlPointMarkers, coupes, roads, orderedPlots,
        selectedPlotNo, userLoc, activeCoupeLetter, boundaryLabel,
        computedAreaHa, mapLayer, viewportBounds, zigzagBreaks
    ) {
        buildMapPayloadJson(
            boundary = boundary,
            kmlPointMarkers = kmlPointMarkers,
            coupes = coupes,
            roads = roads,
            orderedPlots = orderedPlots,
            selectedPlotNo = selectedPlotNo,
            userLoc = userLoc,
            activeCoupeLetter = activeCoupeLetter,
            boundaryLabel = boundaryLabel,
            boundaryAreaHa = computedAreaHa,
            mapLayer = mapLayer,
            viewportBounds = viewportBounds,
            zigzagBreaks = zigzagBreaks
        )
    }

    var retryNonce by remember { mutableIntStateOf(0) }
    var isLoading by remember(apiKey, geometryError, hasAnyFeature, retryNonce) {
        mutableStateOf(apiKey.isNotBlank() && geometryError == null && hasAnyFeature)
    }
    var runtimeErrorPair by remember(apiKey, geometryError, retryNonce) {
        mutableStateOf<Pair<String, String>?>(null)
    }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    Box(
        modifier = modifier
            .background(Color(0xFF0B1320))
            .testTag(testTagName)
    ) {
        when {
            !hasAnyFeature -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "Mark Plantation Boundary or Import Sample.kml",
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Genuine Google Maps Satellite imagery and bright green boundary overlays will center automatically on your GPS coordinates.",
                        color = Color(0xFFCBD5E1),
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }

            geometryError != null -> {
                GoogleMapErrorCard(
                    title = "Invalid KML / Boundary Geometry",
                    message = geometryError,
                    onRetry = null
                )
            }

            apiKey.isBlank() -> {
                GoogleMapErrorCard(
                    title = "Google Maps API Key Required",
                    message = "Genuine Google Maps Satellite imagery requires GOOGLE_MAPS_API_KEY configured via the Secrets panel in AI Studio. OpenStreetMap and synthetic map fallbacks are disabled.",
                    onRetry = null
                )
            }

            runtimeErrorPair != null -> {
                GoogleMapErrorCard(
                    title = runtimeErrorPair!!.first,
                    message = runtimeErrorPair!!.second,
                    onRetry = {
                        runtimeErrorPair = null
                        isLoading = true
                        retryNonce++
                    }
                )
            }

            else -> {
                val mainHandler = remember { Handler(Looper.getMainLooper()) }
                val htmlDoc = remember(apiKey, retryNonce) {
                    buildGoogleMapsHtmlDocument(apiKey = apiKey, initialPayloadJson = payloadJson)
                }

                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            setBackgroundColor(android.graphics.Color.parseColor("#0B1320"))
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                loadsImagesAutomatically = true
                                builtInZoomControls = false
                                displayZoomControls = false
                                useWideViewPort = true
                                loadWithOverviewMode = true
                                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            }
                            webChromeClient = WebChromeClient()
                            webViewClient = object : WebViewClient() {
                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?
                                ) {
                                    if (request?.isForMainFrame == true ||
                                        request?.url?.host?.contains("googleapis.com", ignoreCase = true) == true
                                    ) {
                                        mainHandler.post {
                                            isLoading = false
                                            runtimeErrorPair =
                                                "Google Maps Unavailable" to
                                                    "Failed to load official Google Maps Satellite imagery (${error?.description ?: "network error"}). Check internet connectivity."
                                        }
                                    }
                                }
                            }
                            addJavascriptInterface(
                                StcAndroidMapBridge(
                                    mainHandler = mainHandler,
                                    onLoaded = { isLoading = false },
                                    onScaleUpdated = { mPerPx ->
                                        onScaleTextChange?.invoke(
                                            PlantationMappingEngine.formatDynamicScaleRatio(mPerPx, isPdfPt = false)
                                        )
                                    },
                                    onError = { title, msg ->
                                        isLoading = false
                                        runtimeErrorPair = title to msg
                                    }
                                ),
                                "StcMapBridge"
                            )
                            loadDataWithBaseURL(
                                "https://localhost/",
                                htmlDoc,
                                "text/html",
                                "UTF-8",
                                null
                            )
                            webViewRef = this
                        }
                    },
                    update = { wv ->
                        webViewRef = wv
                    },
                    modifier = Modifier.fillMaxSize()
                )

                LaunchedEffect(payloadJson, webViewRef, retryNonce) {
                    webViewRef?.evaluateJavascript(
                        "if(window.__stcUpdateMapData){window.__stcUpdateMapData($payloadJson);}else{window.__stcInitialPayload=$payloadJson;}",
                        null
                    )
                }

                DisposableEffect(retryNonce) {
                    onDispose {
                        webViewRef?.let { wv ->
                            runCatching {
                                wv.removeJavascriptInterface("StcMapBridge")
                                wv.stopLoading()
                                wv.destroy()
                            }
                        }
                        webViewRef = null
                    }
                }

                if (isLoading) {
                    Surface(
                        color = Color(0xD90F172A),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, CardDarkBorder),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                color = ForestMintBorder,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Loading Google Maps Satellite...",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else if (onSetMapLayer != null) {
                    // Top-Left Satellite / Hybrid selector (keeps Top-Right Area badge and Bottom-Left Scale bar unobstructed)
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MidnightHeaderBg.copy(alpha = 0.90f))
                            .border(1.dp, CardDarkBorder, RoundedCornerShape(8.dp))
                            .padding(horizontal = 3.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        MapOverlayPillButton(
                            label = "Satellite",
                            selected = mapLayer == MapLayerMode.SATELLITE,
                            onClick = { onSetMapLayer(MapLayerMode.SATELLITE) }
                        )
                        MapOverlayPillButton(
                            label = "Hybrid",
                            selected = mapLayer == MapLayerMode.HYBRID,
                            onClick = { onSetMapLayer(MapLayerMode.HYBRID) }
                        )
                    }
                }

                // Bottom-Right Native Compose Controls (Zoom, Fit, My GPS, Fullscreen)
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MidnightHeaderBg.copy(alpha = 0.90f))
                        .border(1.dp, CardDarkBorder, RoundedCornerShape(8.dp))
                        .padding(horizontal = 3.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = { webViewRef?.evaluateJavascript("window.__stcZoomBy && window.__stcZoomBy(1);", null) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Zoom in", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                    IconButton(
                        onClick = { webViewRef?.evaluateJavascript("window.__stcZoomBy && window.__stcZoomBy(-1);", null) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Zoom out", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                    MapOverlayPillButton(
                        label = "Fit",
                        selected = false,
                        onClick = { webViewRef?.evaluateJavascript("window.__stcFitBounds && window.__stcFitBounds();", null) }
                    )
                    if (onLocateClick != null) {
                        IconButton(
                            onClick = onLocateClick,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.MyLocation, contentDescription = "Current GPS Location", tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                        }
                    }
                    if (allowFullscreenButton) {
                        IconButton(
                            onClick = { showFullscreen = true },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.Fullscreen, contentDescription = "Fullscreen satellite map", tint = Color.White, modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }
        }
    }

    if (showFullscreen) {
        Dialog(
            onDismissRequest = { showFullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MidnightNavyBg)
            ) {
                GoogleMapsSatelliteView(
                    boundary = boundary,
                    kmlPointMarkers = kmlPointMarkers,
                    coupes = coupes,
                    roads = roads,
                    orderedPlots = orderedPlots,
                    selectedPlotNo = selectedPlotNo,
                    userLoc = userLoc,
                    activeCoupeLetter = activeCoupeLetter,
                    boundaryLabel = boundaryLabel,
                    boundaryAreaHa = computedAreaHa,
                    mapLayer = mapLayer,
                    viewportBounds = viewportBounds,
                    zigzagBreaks = zigzagBreaks,
                    allowPartialBoundary = allowPartialBoundary,
                    allowFullscreenButton = false,
                    onSetMapLayer = onSetMapLayer,
                    onLocateClick = onLocateClick,
                    onScaleTextChange = onScaleTextChange,
                    modifier = Modifier.fillMaxSize(),
                    testTagName = "${testTagName}_fullscreen"
                )
                Surface(
                    color = MidnightHeaderBg.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CardDarkBorder),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                ) {
                    IconButton(onClick = { showFullscreen = false }) {
                        Icon(Icons.Default.Close, contentDescription = "Close fullscreen map", tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun MapOverlayPillButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) EmeraldButton else Color(0xFF1E293B))
            .border(1.dp, if (selected) ForestMintBorder else CardDarkBorder, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

@Composable
private fun GoogleMapErrorCard(
    title: String,
    message: String,
    onRetry: (() -> Unit)?
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F172A))
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.ErrorOutline,
            contentDescription = title,
            tint = Color(0xFFFCA5A5),
            modifier = Modifier.size(30.dp)
        )
        Text(
            text = title,
            color = Color(0xFFFECACA),
            fontWeight = FontWeight.ExtraBold,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp)
        )
        Text(
            text = message,
            color = Color(0xFFE2E8F0),
            fontSize = 11.sp,
            lineHeight = 15.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
        )
        if (onRetry != null) {
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldButton, contentColor = Color.White),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                modifier = Modifier.padding(top = 10.dp)
            ) {
                Text("Retry Google Map", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun buildMapPayloadJson(
    boundary: List<BoundaryCoord>,
    kmlPointMarkers: List<KmlPointMarker>,
    coupes: List<CoupePartition>,
    roads: List<MapRoadSegment>,
    orderedPlots: List<PlannedPlot>,
    selectedPlotNo: Int?,
    userLoc: BoundaryCoord?,
    activeCoupeLetter: String?,
    boundaryLabel: String,
    boundaryAreaHa: Double?,
    mapLayer: MapLayerMode,
    viewportBounds: PlantationMappingEngine.FocusedMapViewport?,
    zigzagBreaks: List<PlantationMappingEngine.ZigzagBreakMarker>
): String {
    val root = JSONObject()
    root.put("mapLayer", if (mapLayer == MapLayerMode.HYBRID) "HYBRID" else "SATELLITE")
    if (activeCoupeLetter != null) root.put("activeCoupeLetter", activeCoupeLetter)
    if (boundaryLabel.isNotBlank()) root.put("boundaryLabel", boundaryLabel)
    if (boundaryAreaHa != null && boundaryAreaHa.isFinite()) root.put("boundaryAreaHa", boundaryAreaHa)
    if (selectedPlotNo != null) root.put("selectedPlotNo", selectedPlotNo)

    if (viewportBounds != null) {
        root.put(
            "viewport",
            JSONObject()
                .put("minLat", viewportBounds.minLat)
                .put("maxLat", viewportBounds.maxLat)
                .put("minLng", viewportBounds.minLng)
                .put("maxLng", viewportBounds.maxLng)
        )
    }

    val bArr = JSONArray()
    boundary.forEach { p ->
        bArr.put(JSONObject().put("lat", p.lat).put("lng", p.lng))
    }
    root.put("boundary", bArr)

    val mArr = JSONArray()
    kmlPointMarkers.forEach { m ->
        mArr.put(JSONObject().put("name", m.name).put("lat", m.lat).put("lng", m.lng))
    }
    root.put("kmlPointMarkers", mArr)

    val cArr = JSONArray()
    coupes.forEach { c ->
        val pArr = JSONArray()
        c.polygon.forEach { pt -> pArr.put(JSONObject().put("lat", pt.lat).put("lng", pt.lng)) }
        val cObj = JSONObject()
            .put("letter", c.letter)
            .put("fullName", c.fullName)
            .put("areaHa", c.areaHa)
            .put("polygon", pArr)
        c.waysideDepot?.let { wd ->
            cObj.put("waysideDepot", JSONObject().put("lat", wd.lat).put("lng", wd.lng))
        }
        cArr.put(cObj)
    }
    root.put("coupes", cArr)

    val dArr = JSONArray()
    if (boundary.size >= 3 && coupes.size > 1) {
        PlantationMappingEngine.extractInternalCoupeDividers(boundary, coupes).forEach { (a, b) ->
            dArr.put(
                JSONArray()
                    .put(JSONObject().put("lat", a.lat).put("lng", a.lng))
                    .put(JSONObject().put("lat", b.lat).put("lng", b.lng))
            )
        }
    }
    root.put("dividers", dArr)

    val rArr = JSONArray()
    roads.forEach { r ->
        val pArr = JSONArray()
        r.points.forEach { pt -> pArr.put(JSONObject().put("lat", pt.lat).put("lng", pt.lng)) }
        rArr.put(
            JSONObject()
                .put("id", r.id)
                .put("name", r.name)
                .put("roadClass", r.roadClass.name)
                .put("points", pArr)
        )
    }
    root.put("roads", rArr)

    val pArr = JSONArray()
    orderedPlots.forEach { p ->
        pArr.put(JSONObject().put("plotNo", p.plotNo).put("lat", p.lat).put("lng", p.lng))
    }
    root.put("orderedPlots", pArr)

    if (userLoc != null) {
        root.put("userLoc", JSONObject().put("lat", userLoc.lat).put("lng", userLoc.lng))
    }

    val zArr = JSONArray()
    zigzagBreaks.forEach { zb ->
        zArr.put(JSONObject().put("lat", zb.pt.lat).put("lng", zb.pt.lng))
    }
    root.put("zigzagBreaks", zArr)

    return root.toString()
}

private fun buildGoogleMapsHtmlDocument(
    apiKey: String,
    initialPayloadJson: String
): String {
    val encodedKey = Uri.encode(apiKey)
    return """<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1.0,maximum-scale=1.0,user-scalable=no"/>
<style>
  html,body,#map{margin:0;padding:0;width:100%;height:100%;background:#0B1320;overflow:hidden;font-family:sans-serif;}
</style>
</head>
<body>
<div id="map"></div>
<script>
  window.__stcInitialPayload = $initialPayloadJson;
  window.__stcMap = null;
  window.__stcOverlays = [];
  window.__stcLabelOverlay = null;
  window.__stcLastPayload = window.__stcInitialPayload;

  function escHtml(s) {
    return String(s == null ? '' : s)
      .replace(/&/g, '&amp;').replace(/</g, '&lt;')
      .replace(/>/g, '&gt;').replace(/"/g, '&quot;');
  }

  window.gm_authFailure = function() {
    if (window.StcMapBridge) {
      window.StcMapBridge.onMapError(
        'Google Maps Authentication Failed',
        'The configured Google Maps API key was rejected (invalid key, billing disabled, Maps JavaScript API not enabled, or key restriction mismatch).'
      );
    }
  };

  function clearAllOverlays() {
    window.__stcOverlays.forEach(function(o) { try { o.setMap(null); } catch(e) {} });
    window.__stcOverlays = [];
    if (window.__stcLabelOverlay) {
      try { window.__stcLabelOverlay.setMap(null); } catch(e) {}
      window.__stcLabelOverlay = null;
    }
  }

  window.__stcLastBoundsKey = '';

  function buildBounds(gm, data) {
    var b = new gm.LatLngBounds();
    var count = 0;
    function add(pt) {
      if (pt && isFinite(pt.lat) && isFinite(pt.lng)) {
        b.extend({ lat: pt.lat, lng: pt.lng });
        count++;
      }
    }
    if (data.viewport && isFinite(data.viewport.minLat)) {
      add({ lat: data.viewport.minLat, lng: data.viewport.minLng });
      add({ lat: data.viewport.maxLat, lng: data.viewport.maxLng });
    }
    (data.boundary || []).forEach(add);
    (data.kmlPointMarkers || []).forEach(add);
    (data.orderedPlots || []).forEach(add);
    if (data.userLoc && isFinite(data.userLoc.lat) && isFinite(data.userLoc.lng)) {
      if (count === 0) {
        add(data.userLoc);
      } else {
        var c = b.getCenter();
        // Include user GPS in fitBounds only when within ~15 km so distant/emulator GPS never zooms out the plantation
        if (Math.abs(data.userLoc.lat - c.lat()) <= 0.15 && Math.abs(data.userLoc.lng - c.lng()) <= 0.15) {
          add(data.userLoc);
        }
      }
    }
    if (count === 0) {
      (data.roads || []).forEach(function(r) { (r.points || []).forEach(add); });
    }
    return count > 0 ? b : null;
  }

  function computeBoundsKey(data) {
    return JSON.stringify({
      v: data.viewport || null,
      b: data.boundary || [],
      m: data.kmlPointMarkers || [],
      p: data.orderedPlots || []
    });
  }

  window.__stcFitBounds = function() {
    if (!window.__stcMap || !window.google || !window.google.maps || !window.__stcLastPayload) return;
    var gm = window.google.maps;
    var b = buildBounds(gm, window.__stcLastPayload);
    if (b) {
      if (b.getNorthEast().equals(b.getSouthWest())) {
        window.__stcMap.setCenter(b.getCenter());
        window.__stcMap.setZoom(18);
      } else {
        window.__stcMap.fitBounds(b, 20);
      }
    }
  };

  window.__stcZoomBy = function(delta) {
    if (!window.__stcMap) return;
    var z = window.__stcMap.getZoom() || 16;
    window.__stcMap.setZoom(Math.max(4, Math.min(21, z + delta)));
  };

  window.__stcUpdateMapData = function(data) {
    window.__stcLastPayload = data;
    var map = window.__stcMap;
    if (!map || !window.google || !window.google.maps) return;
    var gm = window.google.maps;

    map.setMapTypeId(data.mapLayer === 'HYBRID' ? gm.MapTypeId.HYBRID : gm.MapTypeId.SATELLITE);
    clearAllOverlays();

    var boundary = data.boundary || [];
    var coupes = data.coupes || [];
    var roads = data.roads || [];
    var markers = data.kmlPointMarkers || [];
    var plots = data.orderedPlots || [];
    var actLetter = data.activeCoupeLetter || null;

    // 1. Semi-transparent green interior so satellite ground imagery stays clear
    if (coupes.length) {
      coupes.forEach(function(c) {
        if (!c.polygon || c.polygon.length < 3) return;
        var isAct = actLetter === null || actLetter === c.letter;
        window.__stcOverlays.push(new gm.Polygon({
          map: map, paths: c.polygon, strokeWeight: 0,
          fillColor: '#00E676', fillOpacity: isAct ? 0.22 : 0.12, zIndex: 3
        }));
      });
    } else if (boundary.length >= 3) {
      window.__stcOverlays.push(new gm.Polygon({
        map: map, paths: boundary, strokeWeight: 0,
        fillColor: '#00E676', fillOpacity: 0.20, zIndex: 3
      }));
    }

    // 3. Yellow coupe dividers
    (data.dividers || []).forEach(function(pair) {
      if (pair && pair.length >= 2) {
        window.__stcOverlays.push(new gm.Polyline({
          map: map, path: pair, strokeColor: '#FACC15', strokeWeight: 2.6, zIndex: 5
        }));
      }
    });

    // 4. Outer boundary bright green (#00FF00, ~4px)
    if (boundary.length >= 3) {
      window.__stcOverlays.push(new gm.Polygon({
        map: map, paths: boundary, fillOpacity: 0,
        strokeColor: '#00FF00', strokeWeight: 4.0, strokeOpacity: 1.0, zIndex: 6
      }));
    } else if (boundary.length >= 1) {
      if (boundary.length === 2) {
        window.__stcOverlays.push(new gm.Polyline({
          map: map, path: boundary, strokeColor: '#00FF00', strokeWeight: 4.0, zIndex: 6
        }));
      }
      boundary.forEach(function(pt, idx) {
        window.__stcOverlays.push(new gm.Marker({
          map: map, position: pt,
          label: { text: 'B' + (idx + 1), color: '#0F172A', fontSize: '10px', fontWeight: '900' },
          icon: { path: gm.SymbolPath.CIRCLE, scale: 8, fillColor: '#00FF00', fillOpacity: 1, strokeColor: '#0F172A', strokeWeight: 2 },
          zIndex: 8
        }));
      });
    }

    // 5. Road network
    roads.filter(function(r) { return String(r.id || '').indexOf('osm-water-') !== 0 && (r.points || []).length >= 2; })
      .forEach(function(r) {
        if (r.roadClass === 'MAIN_ROAD') {
          window.__stcOverlays.push(new gm.Polyline({ map: map, path: r.points, strokeColor: '#FFFFFF', strokeWeight: 6.2, strokeOpacity: 0.85, zIndex: 7 }));
          window.__stcOverlays.push(new gm.Polyline({ map: map, path: r.points, strokeColor: '#1E293B', strokeWeight: 3.8, zIndex: 8 }));
        } else if (r.roadClass === 'GRAVEL_ROAD') {
          window.__stcOverlays.push(new gm.Polyline({ map: map, path: r.points, strokeColor: '#78716C', strokeWeight: 4.0, zIndex: 7 }));
          window.__stcOverlays.push(new gm.Polyline({ map: map, path: r.points, strokeColor: '#E7E5E4', strokeWeight: 1.9, zIndex: 8 }));
        } else if (r.roadClass === 'PROPOSED_FOREST_ROAD') {
          window.__stcOverlays.push(new gm.Polyline({ map: map, path: r.points, strokeColor: '#7C2D12', strokeWeight: 3.8, zIndex: 7 }));
          window.__stcOverlays.push(new gm.Polyline({ map: map, path: r.points, strokeColor: '#FB923C', strokeWeight: 1.9, zIndex: 8 }));
        } else {
          window.__stcOverlays.push(new gm.Polyline({
            map: map, path: r.points, strokeOpacity: 0, zIndex: 8,
            icons: [{ icon: { path: 'M 0,-1 0,1', strokeOpacity: 1, strokeColor: '#FDE047', scale: 2.1 }, offset: '0', repeat: '9px' }]
          }));
        }
      });

    // 6. Plot route & sample plot pins
    if (plots.length) {
      var rp = [];
      if (data.userLoc) rp.push(data.userLoc);
      plots.forEach(function(p) { rp.push({ lat: p.lat, lng: p.lng }); });
      if (rp.length >= 2) {
        window.__stcOverlays.push(new gm.Polyline({
          map: map, path: rp, strokeOpacity: 0, zIndex: 9,
          icons: [{ icon: { path: 'M 0,-1 0,1', strokeOpacity: 1, strokeColor: '#38BDF8', scale: 2.3 }, offset: '0', repeat: '10px' }]
        }));
      }
      plots.forEach(function(p) {
        var isSel = data.selectedPlotNo === p.plotNo;
        window.__stcOverlays.push(new gm.Marker({
          map: map, position: { lat: p.lat, lng: p.lng },
          title: 'Plot ' + p.plotNo,
          label: { text: String(p.plotNo), color: isSel ? '#0F172A' : '#FFFFFF', fontSize: '10px', fontWeight: '900' },
          icon: {
            path: gm.SymbolPath.CIRCLE, scale: isSel ? 11 : 9,
            fillColor: isSel ? '#FBBF24' : '#10B981', fillOpacity: 1, strokeColor: '#0F172A', strokeWeight: 2
          },
          zIndex: isSel ? 15 : 12
        }));
      });
    }

    // 7. Named KML markers ("13F", etc.)
    markers.forEach(function(m) {
      window.__stcOverlays.push(new gm.Marker({
        map: map, position: { lat: m.lat, lng: m.lng }, title: m.name || 'Point',
        icon: { path: gm.SymbolPath.CIRCLE, scale: 6.5, fillColor: '#FACC15', fillOpacity: 1, strokeColor: '#0F172A', strokeWeight: 2 },
        zIndex: 14
      }));
    });

    // 8. User GPS Marker
    if (data.userLoc) {
      window.__stcOverlays.push(new gm.Marker({
        map: map, position: data.userLoc, title: 'Your GPS Location',
        icon: { path: gm.SymbolPath.CIRCLE, scale: 7, fillColor: '#0EA5E9', fillOpacity: 1, strokeColor: '#FFFFFF', strokeWeight: 2 },
        zIndex: 18
      }));
    }

    // 9. Wayside Depot Markers
    coupes.forEach(function(c) {
      if (!c.waysideDepot || (actLetter !== null && actLetter !== c.letter)) return;
      window.__stcOverlays.push(new gm.Marker({
        map: map, position: c.waysideDepot, title: 'Wayside Depot (' + c.fullName + ')',
        icon: { path: gm.SymbolPath.CIRCLE, scale: 6, fillColor: '#F59E0B', fillOpacity: 1, strokeColor: '#0F172A', strokeWeight: 1.8 },
        zIndex: 13
      }));
    });

    // 10. Custom OverlayView for Coupe names + area (ha), KML named point labels, and Road Break badges
    var LabelOv = function() {};
    LabelOv.prototype = new gm.OverlayView();
    LabelOv.prototype.onAdd = function() {
      this.div = document.createElement('div');
      this.div.style.position = 'absolute';
      this.div.style.pointerEvents = 'none';
      var panes = this.getPanes();
      if (panes && panes.overlayLayer) panes.overlayLayer.appendChild(this.div);
    };
    LabelOv.prototype.draw = function() {
      if (!this.div) return;
      var prj = this.getProjection();
      if (!prj) return;
      var html = '';
      if (coupes.length) {
        coupes.forEach(function(c) {
          if (!c.polygon || c.polygon.length < 3) return;
          var lat = 0, lng = 0;
          c.polygon.forEach(function(pt) { lat += pt.lat; lng += pt.lng; });
          lat /= c.polygon.length; lng /= c.polygon.length;
          var px = prj.fromLatLngToDivPixel(new gm.LatLng(lat, lng));
          if (!px) return;
          var title = c.fullName ? String(c.fullName) : ('COUPE ' + String(c.letter || '').toUpperCase());
          html += '<div style="position:absolute;left:' + px.x + 'px;top:' + px.y + 'px;transform:translate(-50%,-50%);text-align:center;line-height:1.15;white-space:nowrap;text-shadow:-1px -1px 2px #000,1px -1px 2px #000,-1px 1px 2px #000,1px 1px 2px #000;"><div style="font-size:10.5px;font-weight:900;color:#fff;">' + escHtml(title) + '</div><div style="font-size:9px;font-weight:800;color:#BBF7D0;">' + escHtml(Number(c.areaHa || 0).toFixed(1)) + ' ha</div></div>';
        });
      } else if (boundary.length >= 3 && (data.boundaryLabel || isFinite(data.boundaryAreaHa))) {
        var bLat = 0, bLng = 0;
        boundary.forEach(function(pt) { bLat += pt.lat; bLng += pt.lng; });
        bLat /= boundary.length; bLng /= boundary.length;
        var bPx = prj.fromLatLngToDivPixel(new gm.LatLng(bLat, bLng));
        if (bPx) {
          var lblHtml = data.boundaryLabel ? '<div style="font-size:10.5px;font-weight:900;color:#fff;">' + escHtml(data.boundaryLabel) + '</div>' : '';
          var haHtml = isFinite(data.boundaryAreaHa) ? '<div style="font-size:9.5px;font-weight:800;color:#BBF7D0;">' + escHtml(Number(data.boundaryAreaHa).toFixed(1)) + ' ha</div>' : '';
          html += '<div style="position:absolute;left:' + bPx.x + 'px;top:' + bPx.y + 'px;transform:translate(-50%,-50%);text-align:center;line-height:1.15;white-space:nowrap;text-shadow:-1px -1px 2px #000,1px -1px 2px #000,-1px 1px 2px #000,1px 1px 2px #000;">' + lblHtml + haHtml + '</div>';
        }
      }
      markers.forEach(function(m) {
        if (!m.name) return;
        var px = prj.fromLatLngToDivPixel(new gm.LatLng(m.lat, m.lng));
        if (!px) return;
        html += '<div style="position:absolute;left:' + (px.x + 9) + 'px;top:' + px.y + 'px;transform:translateY(-50%);background:rgba(15,23,42,0.88);color:#FACC15;border:1px solid #FACC15;border-radius:4px;padding:1px 5px;font-size:10px;font-weight:900;white-space:nowrap;">' + escHtml(m.name) + '</div>';
      });
      (data.zigzagBreaks || []).forEach(function(zb, idx) {
        var px = prj.fromLatLngToDivPixel(new gm.LatLng(zb.lat, zb.lng));
        if (!px) return;
        html += '<div style="position:absolute;left:' + px.x + 'px;top:' + px.y + 'px;transform:translate(-8px,-6px);background:rgba(255,255,255,0.92);color:#0F172A;border-radius:3px;padding:0 4px;font-size:8.5px;font-weight:900;white-space:nowrap;">&#x00BB;' + (idx === 0 ? ' Road Break' : '') + '</div>';
      });
      this.div.innerHTML = html;
    };
    LabelOv.prototype.onRemove = function() {
      if (this.div && this.div.parentNode) this.div.parentNode.removeChild(this.div);
      this.div = null;
    };
    var ov = new LabelOv();
    ov.setMap(map);
    window.__stcLabelOverlay = ov;

    var bKey = computeBoundsKey(data);
    if (bKey !== window.__stcLastBoundsKey) {
      window.__stcLastBoundsKey = bKey;
      window.__stcFitBounds();
    }
  };

  window.__stcInitMap = function() {
    if (!window.google || !window.google.maps) {
      if (window.StcMapBridge) window.StcMapBridge.onMapError('Google Maps Unavailable', 'Google Maps JavaScript API failed to initialize.');
      return;
    }
    var gm = window.google.maps;
    var data = window.__stcInitialPayload || {};
    var b = buildBounds(gm, data);
    var centerPt = b ? b.getCenter().toJSON() : { lat: 6.85, lng: 80.50 };
    var map = new gm.Map(document.getElementById('map'), {
      center: centerPt,
      zoom: 16,
      mapTypeId: data.mapLayer === 'HYBRID' ? gm.MapTypeId.HYBRID : gm.MapTypeId.SATELLITE,
      tilt: 0,
      heading: 0,
      rotateControl: false,
      mapTypeControl: false,
      streetViewControl: false,
      zoomControl: false,
      fullscreenControl: false,
      scaleControl: true,
      gestureHandling: 'greedy'
    });
    window.__stcMap = map;
    var tilesDone = false;
    var timer = setTimeout(function() {
      if (!tilesDone && window.StcMapBridge) {
        window.StcMapBridge.onMapError(
          'Satellite Imagery Timeout',
          'Google Maps Satellite tiles did not finish loading. Check internet connectivity, billing status, and API key restrictions.'
        );
      }
    }, 12000);
    gm.event.addListenerOnce(map, 'tilesloaded', function() {
      tilesDone = true;
      clearTimeout(timer);
      if (window.StcMapBridge) window.StcMapBridge.onTilesLoaded();
    });
    gm.event.addListener(map, 'bounds_changed', function() {
      var c = map.getCenter(), z = map.getZoom();
      if (c && isFinite(z) && window.StcMapBridge) {
        var mPerPx = (156543.03392 * Math.cos(c.lat() * Math.PI / 180)) / Math.pow(2, z);
        window.StcMapBridge.onScaleChanged(mPerPx);
      }
    });
    window.__stcUpdateMapData(data);
  };
</script>
<script src="https://maps.googleapis.com/maps/api/js?key=$encodedKey&callback=__stcInitMap" async defer onerror="if(window.StcMapBridge){window.StcMapBridge.onMapError('Google Maps Unavailable','Could not load Google Maps JavaScript API script. Check your internet connection.');}"></script>
</body>
</html>"""
}
