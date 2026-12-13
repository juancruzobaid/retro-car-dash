package com.cpobaid.retrocardash

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.BatteryManager
import android.os.Bundle
import android.os.SystemClock
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Straight
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TurnLeft
import androidx.compose.material.icons.filled.TurnRight
import androidx.compose.material.icons.filled.TurnSharpLeft
import androidx.compose.material.icons.filled.TurnSharpRight
import androidx.compose.material.icons.filled.TurnSlightLeft
import androidx.compose.material.icons.filled.TurnSlightRight
import androidx.compose.material.icons.filled.UTurnLeft
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cpobaid.retrocardash.BuildConfig
import com.cpobaid.retrocardash.data.AppDatabase
import com.cpobaid.retrocardash.data.Favorite
import com.cpobaid.retrocardash.diag.DiagLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.gestures.MoveGestureDetector
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.engine.LocationEngineRequest
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DashColors {
    // Primary accent: text and icons inside data "displays" and the drawn route on the map.
    val ACCENT = androidx.compose.ui.graphics.Color(0xFFE60000)
    const val ACCENT_HEX = "#E60000"

    // Dark reddish background used for "display" tiles (BMW-style instrument panel).
    val DISPLAY_BG = androidx.compose.ui.graphics.Color(0xFF4A0000)

    // Icon color for pure "control" buttons (cancel X, volume toggle) — kept visually
    // separate from the data displays so the eye distinguishes controls from readouts.
    val BUTTON_ICON = androidx.compose.ui.graphics.Color.White
}

/**
 * Centralized Compose TextStyle factories for the dashboard.
 * All text is monospace (retro bitmap aesthetic). Three families:
 *   - accent: DashColors.ACCENT, bold — primary UI text (speed, ETA, instructions...)
 *   - gray:   gray, normal         — status/subtle text (search status message)
 *   - white:  white, normal        — neutral text (search result rows, input placeholder)
 * Pass `.copy(...)` when you need to tweak a one-off property on top.
 */
object DashTextStyles {
    private val BASE_MONO = TextStyle(fontFamily = FontFamily.Monospace)

    fun accent(sizeSp: Int): TextStyle = BASE_MONO.copy(
        color = DashColors.ACCENT,
        fontSize = sizeSp.sp,
        fontWeight = FontWeight.Bold
    )

    fun gray(sizeSp: Int): TextStyle = BASE_MONO.copy(
        color = androidx.compose.ui.graphics.Color.Gray,
        fontSize = sizeSp.sp
    )

    fun white(sizeSp: Int): TextStyle = BASE_MONO.copy(
        color = androidx.compose.ui.graphics.Color.White,
        fontSize = sizeSp.sp
    )
}

// Valhalla maneuver type constants.
// See: https://valhalla.github.io/valhalla/api/turn-by-turn/api-reference/#maneuver-type
private val START_MANEUVER_TYPES = setOf(1, 2, 3)         // Start / StartRight / StartLeft
private val DESTINATION_MANEUVER_TYPES = setOf(4, 5, 6)   // Destination / DestinationRight / DestinationLeft

// Bottom bar heights and chase-view top padding ratio
private const val BAR_HEIGHT_NO_ROUTE_DP = 48
private const val BAR_HEIGHT_WITH_ROUTE_DP = 96
private const val CHASE_TOP_PADDING_RATIO = 0.6

/**
 * Compute MapLibre padding [left, top, right, bottom] so the user dot
 * is positioned correctly within the VISIBLE map area (above the bottom bar).
 * Chase View: dot at 80% from top of visible area (more road ahead).
 * God View: dot centered in visible area.
 */
private fun computeMapPadding(
    displayMetrics: android.util.DisplayMetrics,
    hasRoute: Boolean,
    isChaseView: Boolean
): IntArray {
    val barHeightDp = if (hasRoute) BAR_HEIGHT_WITH_ROUTE_DP else BAR_HEIGHT_NO_ROUTE_DP
    val barHeightPx = (barHeightDp * displayMetrics.density).toInt()
    val visibleHeightPx = displayMetrics.heightPixels - barHeightPx
    val topPaddingPx = if (isChaseView) (CHASE_TOP_PADDING_RATIO * visibleHeightPx).toInt() else 0
    return intArrayOf(0, topPaddingPx, 0, barHeightPx)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        DiagLogger.init(applicationContext)
        DiagLogger.log("APP", "started v0.5.x build ${BuildConfig.VERSION_NAME}")

        // Keep screen always on while the app is running
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // Initialize MapLibre
        MapLibre.getInstance(this)

        // Hide system status bar and navigation bar (fullscreen immersive mode)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val windowInsetsController = WindowInsetsControllerCompat(window, window.decorView)
        windowInsetsController.hide(WindowInsetsCompat.Type.systemBars())
        windowInsetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        setContent {
            MapScreen(modifier = Modifier.fillMaxSize())
        }
    }
}

data class SearchResult(
    val displayName: String,
    val lat: Double,
    val lon: Double,
    val shortName: String = displayName
)

data class SearchResponse(val results: List<SearchResult>, val error: String?)

data class ManeuverPoint(
    val instruction: String,
    val lat: Double,
    val lon: Double,
    val distanceToNextMeters: Double,
    val type: Int,
    val beginShapeIndex: Int,
    val lanes: List<Lane>? = null
)

data class Lane(
    val directions: Int,
    val valid: Boolean,
    val active: Boolean,
    val activeDirection: Int?
)

data class RouteResult(
    val geometry: List<LatLng>,
    val distanceKm: Double,
    val durationSeconds: Int,
    val instructions: List<String>,
    val maneuvers: List<ManeuverPoint>
)

sealed class SaveFavoriteContext {
    data class FromLongPress(val lat: Double, val lon: Double, val address: String) : SaveFavoriteContext()
    data class FromSearch(val result: SearchResult) : SaveFavoriteContext()
}

private fun formatSearchResultAddress(result: SearchResult): String = result.displayName

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    val db = remember { AppDatabase.getInstance(context) }
    val favoriteDao = remember { db.favoriteDao() }
    val favoritesList by favoriteDao.getAllFlow().collectAsState(initial = emptyList())
    var showFavorites by remember { mutableStateOf(false) }
    var favoriteFilterInput by remember { mutableStateOf("") }
    var showFavoritesSearchKeyboard by remember { mutableStateOf(false) }
    var saveFavoriteFrom by remember { mutableStateOf<SaveFavoriteContext?>(null) }
    var favoriteNameInput by remember { mutableStateOf("") }
    var favoriteToDelete by remember { mutableStateOf<Favorite?>(null) }
    var hasFreshGpsFix by remember { mutableStateOf(false) }
    var lastGpsUpdateMs by remember { mutableStateOf(0L) }
    var lastKnownLocationTime by remember { mutableStateOf(0L) }
    var nominatimBackoffMs by remember { mutableStateOf(0L) }
    var showDebugScreen by remember { mutableStateOf(false) }
    var debugTapCount by remember { mutableIntStateOf(0) }
    var lastDebugTapMs by remember { mutableStateOf(0L) }

    // Cache de última posición GPS conocida (fallback para distancias de favoritos sin fix fresco)
    val locPrefs = remember { context.getSharedPreferences("retrocardash_loc_cache", Context.MODE_PRIVATE) }
    var cachedLocation by remember {
        val lat = locPrefs.getString("last_lat", null)?.toDoubleOrNull()
        val lon = locPrefs.getString("last_lon", null)?.toDoubleOrNull()
        mutableStateOf(if (lat != null && lon != null) Pair(lat, lon) else null)
    }

    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    var isChaseView by remember { mutableStateOf(true) }
    var initialChaseApplied by remember { mutableStateOf(false) }
    var cameraPauseEndMs by remember { mutableStateOf(0L) }
    var currentSpeedKmh by remember { mutableIntStateOf(0) }
    var currentStreetName by remember { mutableStateOf<String?>(null) }
    var mapLibreMapInstance by remember { mutableStateOf<MapLibreMap?>(null) }
    var streetLabelLayers by remember { mutableStateOf<List<SymbolLayer>>(emptyList()) }

    // Routing & Search state
    var destination by remember { mutableStateOf<LatLng?>(null) }
    // Long-press-to-navigate state
    var longPressPoint by remember { mutableStateOf<LatLng?>(null) }
    var longPressAddress by remember { mutableStateOf<String?>(null) }
    var routeGeometry by remember { mutableStateOf<List<LatLng>>(emptyList()) }
    var routeDistance by remember { mutableStateOf(0.0) } // km
    var routeDuration by remember { mutableStateOf(0) } // minutes
    var routeInstructions by remember { mutableStateOf<List<String>>(emptyList()) }
    var routeManeuvers by remember { mutableStateOf<List<ManeuverPoint>>(emptyList()) }
    var nextManeuverIndex by remember { mutableIntStateOf(0) }
    var nextManeuverDistance by remember { mutableIntStateOf(0) }
    var ttsEnabled by remember { mutableStateOf(true) }
    // Thread-safe: UI thread may .clear() it while a LaunchedEffect adds to it
    val spokenManeuvers = remember { java.util.Collections.synchronizedSet(mutableSetOf<String>()) }
    val tts = remember { mutableStateOf<TextToSpeech?>(null) }
    // Hint to the next-maneuver loop: start searching the route shape around this index.
    // Reset to 0 when a new route is set or cancelled.
    var lastClosestShapeIdx by remember { mutableIntStateOf(0) }

    var isSearching by remember { mutableStateOf(false) }
    var showSearchSheet by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<SearchResult>>(emptyList()) }
    var searchStatus by remember { mutableStateOf("Esperando entrada...") }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasLocationPermission = isGranted
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val results = result.data?.getStringArrayListExtra(
                RecognizerIntent.EXTRA_RESULTS
            )
            results?.firstOrNull()?.let { text ->
                if (showFavorites && saveFavoriteFrom == null) {
                    favoriteFilterInput = text.uppercase(Locale.getDefault())
                } else {
                    searchQuery = text
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!hasLocationPermission) {
            permissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    // Initialize TTS.
    // Note: the init callback may fire BEFORE the outer `tts.value = ttsInstance`
    // assignment completes, so we capture a local `var` reference via closure
    // (Kotlin closures capture vars by reference).
    DisposableEffect(Unit) {
        var ttsInstance: TextToSpeech? = null
        ttsInstance = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsInstance?.language = Locale.forLanguageTag("es-AR")
            }
        }
        tts.value = ttsInstance
        onDispose {
            ttsInstance?.stop()
            ttsInstance?.shutdown()
        }
    }

    // Apply Chase View on first GPS fix at startup
    LaunchedEffect(mapLibreMapInstance) {
        while (!initialChaseApplied) {
            val map = mapLibreMapInstance
            if (map != null &&
                map.locationComponent.isLocationComponentActivated
            ) {
                val location = map.locationComponent.lastKnownLocation
                if (location != null) {
                    isChaseView = true
                    applyChaseView(map, context, routeGeometry.isNotEmpty())
                    initialChaseApplied = true
                }
            }
            delay(500L)
        }
    }

    // Persiste la última posición GPS cada 30s mientras la app esté activa
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(30_000)
            val map = mapLibreMapInstance
            val loc = map?.locationComponent?.takeIf { it.isLocationComponentActivated }?.lastKnownLocation
            if (loc != null) {
                cachedLocation = Pair(loc.latitude, loc.longitude)
                locPrefs.edit {
                    putString("last_lat", loc.latitude.toString())
                    putString("last_lon", loc.longitude.toString())
                    putLong("last_ts", System.currentTimeMillis())
                }
            }
        }
    }

    // Log de memoria del sistema cada 30s
    LaunchedEffect(Unit) {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        while (isActive) {
            try {
                if (activityManager != null) {
                    val memInfo = ActivityManager.MemoryInfo()
                    activityManager.getMemoryInfo(memInfo)
                    val availMb = memInfo.availMem / (1024L * 1024L)
                    val totalMb = memInfo.totalMem / (1024L * 1024L)
                    DiagLogger.memory(availMb, totalMb)
                }
            } catch (e: Exception) {
                DiagLogger.error("SYS", "memory poll error", e)
            }
            delay(30_000L)
        }
    }

    // Watchdog del location component: cada 10s chequea edad del GPS; si >30s re-activa
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(10_000L)
            val ageMs = System.currentTimeMillis() - lastGpsUpdateMs
            if (lastGpsUpdateMs > 0 && ageMs > 30_000L) {
                DiagLogger.log("WATCHDOG", "GPS stale ${ageMs}ms, re-activating location component")
                try {
                    val map = mapLibreMapInstance
                    val style = map?.style
                    if (map != null && style != null) {
                        // Desactivar y reactivar el location component
                        if (map.locationComponent.isLocationComponentActivated) {
                            map.locationComponent.isLocationComponentEnabled = false
                        }
                        delay(500L)
                        enableLocation(context, map, style, isChaseView)
                        DiagLogger.log("WATCHDOG", "location component re-activated")
                    }
                } catch (e: Exception) {
                    DiagLogger.error("WATCHDOG", "re-activate failed", e)
                }
            }
        }
    }

    // Auto-reactiva el tracking después de 10s de pausa manual
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(1_000L)
            if (cameraPauseEndMs > 0L && System.currentTimeMillis() > cameraPauseEndMs) {
                val map = mapLibreMapInstance
                if (map != null && map.locationComponent.isLocationComponentActivated &&
                    map.locationComponent.cameraMode == CameraMode.NONE
                ) {
                    if (isChaseView) {
                        applyChaseView(map, context, routeGeometry.isNotEmpty())
                    } else {
                        applyGodView(map, context, routeGeometry.isNotEmpty())
                    }
                    DiagLogger.log("CAMERA", "tracking re-activated after pause")
                }
                cameraPauseEndMs = 0L
            }
        }
    }

    // Monitoreo de satélites GNSS visibles y usados en fix para diagnóstico
    val locationManager = remember {
        context.getSystemService(Context.LOCATION_SERVICE) as? android.location.LocationManager
    }
    val gnssCallback = remember {
        object : android.location.GnssStatus.Callback() {
            override fun onSatelliteStatusChanged(status: android.location.GnssStatus) {
                val total = status.satelliteCount
                var used = 0
                for (i in 0 until total) {
                    if (status.usedInFix(i)) used++
                }
                DiagLogger.updateSatellites(total, used)
            }
        }
    }

    DisposableEffect(hasLocationPermission) {
        if (hasLocationPermission && locationManager != null &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        ) {
            try {
                @Suppress("DEPRECATION")
                locationManager.registerGnssStatusCallback(
                    gnssCallback,
                    android.os.Handler(android.os.Looper.getMainLooper())
                )
            } catch (e: Exception) {
                DiagLogger.error("GNSS", "register callback failed", e)
            }
        }
        onDispose {
            try {
                locationManager?.unregisterGnssStatusCallback(gnssCallback)
            } catch (e: Exception) {
                DiagLogger.error("GNSS", "unregister callback failed", e)
            }
        }
    }

    // Debounced search effect using Photon by Komoot with proximity bias & status updates
    LaunchedEffect(searchQuery) {
        if (searchQuery.length >= 2) {
            searchStatus = "Preparando búsqueda..."
            delay(400)
            searchStatus = "Buscando: $searchQuery"
            isSearching = true
            val map = mapLibreMapInstance
            val loc = if (map != null && map.locationComponent.isLocationComponentActivated) {
                map.locationComponent.lastKnownLocation
            } else {
                null
            }
            val searchResponse = searchPlaces(
                query = searchQuery,
                focusLat = loc?.latitude,
                focusLon = loc?.longitude,
                apiKey = BuildConfig.STADIA_MAPS_API_KEY
            )
            searchResults = searchResponse.results
            searchStatus = when {
                searchResponse.error != null && searchResponse.results.isEmpty() -> {
                    if (searchResponse.error == "No features in response") "Sin resultados"
                    else "Error: ${searchResponse.error}"
                }
                searchResults.isEmpty() -> "Sin resultados"
                else -> "Encontrados ${searchResults.size} resultados"
            }
            isSearching = false
        } else {
            searchResults = emptyList()
            searchStatus = "Esperando entrada..."
        }
    }

    // Reverse geocode the long-press point (one-shot, no polling)
    LaunchedEffect(longPressPoint) {
        val point = longPressPoint
        if (point != null) {
            longPressAddress = null
            longPressAddress = fetchCurrentStreet(point.latitude, point.longitude)
        } else {
            longPressAddress = null
        }
    }

    // Draw a radar-style marker on the map when a long-press point is set
    LaunchedEffect(longPressPoint) {
        val map = mapLibreMapInstance
        map?.style?.let { style ->
            val sourceId = "longpress-source"
            val haloLayerId = "longpress-halo-layer"
            val centerLayerId = "longpress-center-layer"
            try {
                if (style.getLayer(centerLayerId) != null) style.removeLayer(centerLayerId)
                if (style.getLayer(haloLayerId) != null) style.removeLayer(haloLayerId)
                if (style.getSource(sourceId) != null) style.removeSource(sourceId)
            } catch (e: Exception) {
                DiagLogger.error("MAP", "longpress marker cleanup error", e)
            }
            val point = longPressPoint
            if (point != null) {
                val geojsonPoint = Point.fromLngLat(point.longitude, point.latitude)
                val feature = Feature.fromGeometry(geojsonPoint)
                val source = GeoJsonSource(sourceId, feature)
                style.addSource(source)
                // Outer halo
                val halo = CircleLayer(haloLayerId, sourceId).withProperties(
                    PropertyFactory.circleRadius(22f),
                    PropertyFactory.circleColor(Color.parseColor(DashColors.ACCENT_HEX)),
                    PropertyFactory.circleOpacity(0.3f)
                )
                style.addLayer(halo)
                // Inner dot
                val center = CircleLayer(centerLayerId, sourceId).withProperties(
                    PropertyFactory.circleRadius(10f),
                    PropertyFactory.circleColor(Color.parseColor(DashColors.ACCENT_HEX))
                )
                style.addLayer(center)
            }
        }
    }

    // Hide street label matching currentStreetName from map layer
    LaunchedEffect(currentStreetName, streetLabelLayers) {
        val currentName = currentStreetName
        streetLabelLayers.forEach { layer ->
            try {
                if (!currentName.isNullOrBlank()) {
                    layer.setFilter(
                        Expression.not(
                            Expression.eq(
                                Expression.get("name"),
                                Expression.literal(currentName)
                            )
                        )
                    )
                } else {
                    layer.setFilter(
                        Expression.literal(true)
                    )
                }
            } catch (e: Exception) {
                Log.e("RetroCarDash", "Error updating street filter", e)
                DiagLogger.error("MAP", "Error updating street filter", e)
            }
        }
    }

    val mapView = remember {
        MapView(context).apply {
            onCreate(null)
        }
    }

    // Poll speed and GPS freshness in real time every 500ms from lastKnownLocation
    LaunchedEffect(mapLibreMapInstance) {
        val map = mapLibreMapInstance
        if (map != null) {
            var gpsLostLogged = false
            while (isActive) {
                try {
                    val locComp = map.locationComponent
                    val isActivated = locComp.isLocationComponentActivated
                    val isEnabled = isActivated && locComp.isLocationComponentEnabled
                    DiagLogger.updateLocationComponentActive(isEnabled)
                    if (isActivated) {
                        val loc = locComp.lastKnownLocation
                        if (loc != null) {
                            val speedMs = loc.speed
                            currentSpeedKmh = (speedMs * 3.6f).toInt()
                            if (loc.time != lastKnownLocationTime) {
                                lastKnownLocationTime = loc.time
                                lastGpsUpdateMs = System.currentTimeMillis()
                                gpsLostLogged = false
                                val accuracy = if (loc.hasAccuracy()) loc.accuracy else null
                                DiagLogger.gpsFix(loc.latitude, loc.longitude, loc.time, accuracy)
                            }
                        }
                    }
                } catch (e: Exception) {
                    DiagLogger.error("GPS", "GPS poll error", e)
                }
                val gpsAgeMs = System.currentTimeMillis() - lastGpsUpdateMs
                val fresh = lastGpsUpdateMs > 0 && gpsAgeMs < 15_000L
                hasFreshGpsFix = fresh
                if (lastGpsUpdateMs > 0 && !fresh && !gpsLostLogged) {
                    gpsLostLogged = true
                    DiagLogger.gpsLost("stale_15s")
                }
                delay(500L)
            }
        }
    }

    // Voice turn-by-turn announcement loop
    LaunchedEffect(mapLibreMapInstance) {
        while (true) {
            try {
                val map = mapLibreMapInstance
                if (map != null &&
                    map.locationComponent.isLocationComponentActivated &&
                    ttsEnabled &&
                    routeManeuvers.isNotEmpty()
                ) {
                    val location = map.locationComponent.lastKnownLocation
                    if (location != null) {
                        routeManeuvers.forEach { maneuver ->
                            val distanceMeters = haversineMeters(
                                location.latitude, location.longitude,
                                maneuver.lat, maneuver.lon
                            )
                            val id250 = "${maneuver.instruction}_250"
                            val id50 = "${maneuver.instruction}_50"

                            if (distanceMeters in 200.0..300.0 && !spokenManeuvers.contains(id250)) {
                                val roundedDist = (distanceMeters / 50.0).toInt() * 50
                                tts.value?.speak(
                                    "En $roundedDist metros, ${maneuver.instruction}",
                                    TextToSpeech.QUEUE_FLUSH, null, id250
                                )
                                spokenManeuvers.add(id250)
                            }
                            if (distanceMeters < 50.0 && !spokenManeuvers.contains(id50)) {
                                tts.value?.speak(
                                    maneuver.instruction,
                                    TextToSpeech.QUEUE_FLUSH, null, id50
                                )
                                spokenManeuvers.add(id50)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("RetroCarDash", "TTS loop error", e)
                DiagLogger.error("TTS", "TTS loop error", e)
            }
            delay(2000L)
        }
    }

    // LaunchedEffect for distance to next maneuver
    LaunchedEffect(mapLibreMapInstance) {
        while (true) {
            try {
                val map = mapLibreMapInstance
                if (map != null &&
                    map.locationComponent.isLocationComponentActivated &&
                    routeManeuvers.isNotEmpty() &&
                    routeGeometry.isNotEmpty()
                ) {
                    val location = map.locationComponent.lastKnownLocation
                    if (location != null) {
                        // Sliding window: start around last known closest idx to avoid
                        // scanning the whole route every 500 ms. If the window's best
                        // distance is suspiciously large (user off-route or re-route),
                        // fall back to a full scan.
                        val geomSize = routeGeometry.size
                        val windowStart = (lastClosestShapeIdx - 5).coerceAtLeast(0)
                        val windowEnd = (lastClosestShapeIdx + 50).coerceAtMost(geomSize - 1)

                        var closestShapeIdx = windowStart
                        var closestDist = Double.MAX_VALUE
                        for (idx in windowStart..windowEnd) {
                            val point = routeGeometry[idx]
                            val d = haversineMeters(
                                location.latitude, location.longitude,
                                point.latitude, point.longitude
                            )
                            if (d < closestDist) {
                                closestDist = d
                                closestShapeIdx = idx
                            }
                        }

                        // Fallback to full scan if the user is far from the window
                        // (e.g. just set a new route, or wandered off the shape).
                        if (closestDist > 100.0) {
                            closestShapeIdx = 0
                            closestDist = Double.MAX_VALUE
                            routeGeometry.forEachIndexed { idx, point ->
                                val d = haversineMeters(
                                    location.latitude, location.longitude,
                                    point.latitude, point.longitude
                                )
                                if (d < closestDist) {
                                    closestDist = d
                                    closestShapeIdx = idx
                                }
                            }
                        }
                        lastClosestShapeIdx = closestShapeIdx

                        val upcomingIdx = routeManeuvers.indexOfFirst { m ->
                            m.beginShapeIndex > closestShapeIdx &&
                            m.type !in START_MANEUVER_TYPES
                        }

                        if (upcomingIdx >= 0) {
                            nextManeuverIndex = upcomingIdx
                            val upcoming = routeManeuvers[upcomingIdx]
                            nextManeuverDistance = haversineMeters(
                                location.latitude, location.longitude,
                                upcoming.lat, upcoming.lon
                            ).toInt()
                        } else {
                            val destIdx = routeManeuvers.indexOfLast {
                                it.type in DESTINATION_MANEUVER_TYPES
                            }
                            if (destIdx >= 0) {
                                nextManeuverIndex = destIdx
                                nextManeuverDistance = haversineMeters(
                                    location.latitude, location.longitude,
                                    routeManeuvers[destIdx].lat,
                                    routeManeuvers[destIdx].lon
                                ).toInt()
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("RetroCarDash", "Next maneuver loop error", e)
                DiagLogger.error("NAV", "Next maneuver loop error", e)
            }
            delay(500L)
        }
    }

    // Unified LaunchedEffect for map padding relative to visible area
    LaunchedEffect(isChaseView, routeGeometry.isNotEmpty(), mapLibreMapInstance) {
        val map = mapLibreMapInstance ?: return@LaunchedEffect
        val p = computeMapPadding(
            context.resources.displayMetrics,
            hasRoute = routeGeometry.isNotEmpty(),
            isChaseView = isChaseView
        )
        map.setPadding(p[0], p[1], p[2], p[3])
    }

    // Reverse geocode current street every 3 seconds.
    // - Skip the network call if the user hasn't moved more than 30m since the
    //   last successful geocode (parked, slow traffic, etc.) — the street name
    //   can't have changed, so we save Nominatim requests.
    // - Exponential backoff on repeated network failures to avoid hammering
    //   Nominatim when the connection is bad: 10s -> 20s -> 40s -> 60s max.
    //   First successful response resets the backoff.
    LaunchedEffect(mapLibreMapInstance) {
        val map = mapLibreMapInstance
        if (map != null) {
            var lastGeoLat = Double.NaN
            var lastGeoLon = Double.NaN
            while (isActive) {
                var didAttemptRequest = false
                var requestSucceeded = false
                try {
                    if (map.locationComponent.isLocationComponentActivated) {
                        val location = map.locationComponent.lastKnownLocation
                        if (location != null) {
                            val movedEnough = lastGeoLat.isNaN() || haversineMeters(
                                lastGeoLat, lastGeoLon,
                                location.latitude, location.longitude
                            ) > 30.0
                            if (movedEnough) {
                                didAttemptRequest = true
                                val street = fetchCurrentStreet(location.latitude, location.longitude)
                                if (street != null) {
                                    currentStreetName = street
                                    lastGeoLat = location.latitude
                                    lastGeoLon = location.longitude
                                    requestSucceeded = true
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    DiagLogger.error("NOMINATIM", "Reverse geocode loop error", e)
                }
                if (didAttemptRequest && !requestSucceeded) {
                    nominatimBackoffMs = if (nominatimBackoffMs == 0L) {
                        10_000L
                    } else {
                        (nominatimBackoffMs * 2L).coerceAtMost(60_000L)
                    }
                } else if (requestSucceeded) {
                    nominatimBackoffMs = 0L
                }
                val delayMs = if (nominatimBackoffMs > 0L) nominatimBackoffMs else 3000L
                delay(delayMs)
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            DiagLogger.log("LIFECYCLE", "event=$event")
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDestroy()
        }
    }

    LaunchedEffect(hasLocationPermission) {
        if (hasLocationPermission) {
            mapLibreMapInstance?.let { mapLibreMap ->
                mapLibreMap.style?.let { style ->
                    if (!mapLibreMap.locationComponent.isLocationComponentActivated) {
                        enableLocation(context, mapLibreMap, style, isChaseView)
                    } else {
                        mapLibreMap.locationComponent.isLocationComponentEnabled = true
                        if (isChaseView) {
                            applyChaseView(mapLibreMap, context, routeGeometry.isNotEmpty())
                        } else {
                            applyGodView(mapLibreMap, context, routeGeometry.isNotEmpty())
                        }
                    }
                }
            }
        }
    }

    // Draw route on map when routeGeometry updates
    LaunchedEffect(routeGeometry) {
        val map = mapLibreMapInstance
        map?.style?.let { style ->
            val sourceId = "route-source"
            val layerId = "route-layer"

            val points = routeGeometry.map { Point.fromLngLat(it.longitude, it.latitude) }
            val lineString = LineString.fromLngLats(points)
            val feature = Feature.fromGeometry(lineString)

            var source = style.getSourceAs<GeoJsonSource>(sourceId)
            if (source == null) {
                source = GeoJsonSource(sourceId, feature)
                style.addSource(source)
                val lineLayer = LineLayer(layerId, sourceId).withProperties(
                    PropertyFactory.lineColor(Color.parseColor(DashColors.ACCENT_HEX)),
                    PropertyFactory.lineWidth(8f),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
                )
                style.addLayer(lineLayer)
            } else {
                source.setGeoJson(feature)
            }
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { mapView },
            update = { view ->
                view.getMapAsync { mapLibreMap ->
                    mapLibreMapInstance = mapLibreMap
                    mapLibreMap.uiSettings.isLogoEnabled = false
                    mapLibreMap.uiSettings.isAttributionEnabled = false
                    mapLibreMap.setStyle("https://tiles.openfreemap.org/styles/dark") { style ->
                        // Initial camera position (Santa Fe, zoom 13)
                        mapLibreMap.cameraPosition = CameraPosition.Builder()
                            .target(LatLng(-31.6333, -60.7000))
                            .zoom(13.0)
                            .build()

                        val matchedSymbolLayers = mutableListOf<SymbolLayer>()
                        // Customize map style layers for in-car navigation as floating signs over roads
                        for (layer in style.layers) {
                            val id = layer.id.lowercase()
                            if (layer is LineLayer) {
                                val roadKeywords = listOf("road", "street", "highway", "motorway", "trunk", "primary", "secondary", "tertiary", "residential", "service")
                                if (roadKeywords.any { id.contains(it) }) {
                                    val widthExpr = Expression.interpolate(
                                        Expression.linear(),
                                        Expression.zoom(),
                                        Expression.stop(5f, 1f),
                                        Expression.stop(10f, 4f),
                                        Expression.stop(14f, 8f),
                                        Expression.stop(18f, 16f)
                                    )
                                    layer.setProperties(PropertyFactory.lineWidth(widthExpr))
                                }
                            } else if (layer is SymbolLayer) {
                                val labelKeywords = listOf("road", "street", "highway", "label")
                                if (labelKeywords.any { id.contains(it) } && !id.contains("place") && !id.contains("settlement") && !id.contains("country")) {
                                    matchedSymbolLayers.add(layer)
                                    layer.setProperties(
                                        // Street names in WHITE so they read as "map data", not as part of
                                        // the red-accent UI of the dashboard overlay. Thick halo keeps them
                                        // readable against the dark base map.
                                        PropertyFactory.textColor(Color.parseColor("#FFFFFF")),
                                        PropertyFactory.textHaloColor(Color.parseColor("#000000")),
                                        PropertyFactory.textHaloWidth(4.0f),
                                        PropertyFactory.textHaloBlur(1.0f),
                                        PropertyFactory.symbolPlacement(Property.SYMBOL_PLACEMENT_LINE_CENTER),
                                        PropertyFactory.textPitchAlignment(Property.TEXT_PITCH_ALIGNMENT_VIEWPORT),
                                        PropertyFactory.textRotationAlignment(Property.TEXT_ROTATION_ALIGNMENT_VIEWPORT),
                                        PropertyFactory.textSize(
                                            Expression.interpolate(
                                                Expression.linear(),
                                                Expression.zoom(),
                                                Expression.stop(10f, 12f),
                                                Expression.stop(14f, 18f),
                                                Expression.stop(18f, 24f)
                                            )
                                        )
                                    )
                                }
                            }
                        }
                        streetLabelLayers = matchedSymbolLayers

                        // Pausa el tracking 10s cuando el usuario mueve el mapa manualmente
                        mapLibreMap.addOnMoveListener(object : MapLibreMap.OnMoveListener {
                            override fun onMoveBegin(detector: MoveGestureDetector) {
                                val lc = mapLibreMap.locationComponent
                                if (lc.isLocationComponentActivated && lc.cameraMode != CameraMode.NONE) {
                                    lc.cameraMode = CameraMode.NONE
                                    cameraPauseEndMs = System.currentTimeMillis() + 10_000L
                                    DiagLogger.log("CAMERA", "user pan detected, pausing tracking 10s")
                                }
                            }

                            override fun onMove(detector: MoveGestureDetector) {}
                            override fun onMoveEnd(detector: MoveGestureDetector) {}
                        })

                        // Add map click listener to toggle camera mode (Chase vs God View)
                        mapLibreMap.addOnMapClickListener { _ ->
                            if (mapLibreMap.locationComponent.isLocationComponentActivated) {
                                isChaseView = !isChaseView
                                cameraPauseEndMs = 0L  // cancelar cualquier pausa pendiente
                                if (isChaseView) {
                                    applyChaseView(mapLibreMap, context, routeGeometry.isNotEmpty())
                                } else {
                                    applyGodView(mapLibreMap, context, routeGeometry.isNotEmpty())
                                }
                                DiagLogger.log("CAMERA", "map tapped, toggled to ${if (isChaseView) "Chase" else "God"}")
                            }
                            true
                        }

                        // Long-press listener to pick an arbitrary destination on the map
                        mapLibreMap.addOnMapLongClickListener { latLng ->
                            longPressPoint = latLng
                            true
                        }

                        DiagLogger.log("MAP", "style loaded, hasLocationPermission=$hasLocationPermission")
                        if (hasLocationPermission) {
                            enableLocation(context, mapLibreMap, style, isChaseView)
                        }
                    }
                }
            }
        )

        // Full-width search overlay above the map (replaces ModalBottomSheet).
        // Covers everything except the bottom bar (48dp). Toggled from the
        // DESTINO button in the bottom bar. Declared before the bottom bar so
        // the bar renders on top of it.
        if (showSearchSheet) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .padding(bottom = 48.dp)  // reserve room for the no-route bottom bar
                    .background(androidx.compose.ui.graphics.Color.Black)
                    .padding(12.dp)
            ) {
                // Input display
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 1.dp,
                            color = DashColors.ACCENT,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = if (searchQuery.isBlank()) "Buscar destino..." else searchQuery,
                        style = if (searchQuery.isBlank())
                            DashTextStyles.gray(18)
                        else
                            DashTextStyles.white(18)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Status text
                Text(
                    text = searchStatus,
                    style = DashTextStyles.gray(12),
                    modifier = Modifier.padding(vertical = 2.dp)
                )

                // Results fill the remaining space between status and the keyboard
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    if (isSearching) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = DashColors.ACCENT)
                        }
                    } else if (searchResults.isNotEmpty()) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(androidx.compose.ui.graphics.Color.Black)
                        ) {
                            items(searchResults) { result ->
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable {
                                                    showSearchSheet = false
                                                    searchQuery = ""
                                                    destination = LatLng(result.lat, result.lon)
                                                    coroutineScope.launch {
                                                        val map = mapLibreMapInstance
                                                        if (map != null && map.locationComponent.isLocationComponentActivated) {
                                                            val loc = map.locationComponent.lastKnownLocation
                                                            if (loc != null) {
                                                                val route = fetchRoute(
                                                                    loc.latitude, loc.longitude,
                                                                    result.lat, result.lon,
                                                                    BuildConfig.STADIA_MAPS_API_KEY
                                                                )
                                                                if (route != null) {
                                                                    routeGeometry = route.geometry
                                                                    routeDistance = route.distanceKm
                                                                    routeDuration = route.durationSeconds / 60
                                                                    routeInstructions = route.instructions
                                                                    routeManeuvers = route.maneuvers
                                                                    nextManeuverIndex = 0
                                                                    nextManeuverDistance = 0
                                                                    spokenManeuvers.clear()
                                                                    lastClosestShapeIdx = 0

                                                                    isChaseView = true
                                                                    mapLibreMapInstance?.let { m ->
                                                                        applyChaseView(m, context, hasRoute = true)
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                                .padding(vertical = 8.dp, horizontal = 8.dp)
                                        ) {
                                            Text(
                                                text = result.displayName,
                                                style = DashTextStyles.white(14)
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clickable {
                                                    val addr = formatSearchResultAddress(result)
                                                    saveFavoriteFrom = SaveFavoriteContext.FromSearch(result)
                                                    favoriteNameInput = result.shortName.ifBlank { addr }.uppercase(Locale.getDefault())
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.StarBorder,
                                                contentDescription = "Guardar favorito",
                                                tint = DashColors.BUTTON_ICON,
                                                modifier = Modifier.size(32.dp)
                                            )
                                        }
                                    }
                                    HorizontalDivider(
                                        color = androidx.compose.ui.graphics.Color.DarkGray,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Custom keyboard, full width (natural height ~280dp)
                CustomKeyboard(
                    onKeyPress = { key -> searchQuery += key },
                    onBackspace = {
                        if (searchQuery.isNotEmpty())
                            searchQuery = searchQuery.dropLast(1)
                    },
                    onSpace = { searchQuery += " " },
                    onMic = {
                        try {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(
                                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                                )
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-AR")
                                putExtra(
                                    RecognizerIntent.EXTRA_PROMPT,
                                    "Decí la dirección"
                                )
                            }
                            speechLauncher.launch(intent)
                        } catch (e: Exception) {
                            Log.e("RetroCarDash", "Speech recognition not available", e)
                            DiagLogger.error("VOICE", "Speech recognition not available", e)
                        }
                    }
                )
            }
        }

        // Long-press confirmation overlay
        if (longPressPoint != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                DisplayBox(
                    horizontalPadding = 16,
                    verticalPadding = 10
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (!longPressAddress.isNullOrBlank())
                                "IR A: ${longPressAddress!!.uppercase(Locale.getDefault())}"
                            else "IR A ESTE PUNTO",
                            style = DashTextStyles.accent(16),
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (routeGeometry.isNotEmpty()) {
                            Text(
                                text = "(reemplazará ruta actual)",
                                style = DashTextStyles.accent(12),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // IR button — DisplayBox styled clickable
                    Box(
                        modifier = Modifier
                            .background(DashColors.DISPLAY_BG, RoundedCornerShape(6.dp))
                            .clickable {
                                val point = longPressPoint
                                if (point != null) {
                                    coroutineScope.launch {
                                        val map = mapLibreMapInstance
                                        if (map != null && map.locationComponent.isLocationComponentActivated) {
                                            val loc = map.locationComponent.lastKnownLocation
                                            if (loc != null) {
                                                val route = fetchRoute(
                                                    loc.latitude, loc.longitude,
                                                    point.latitude, point.longitude,
                                                    BuildConfig.STADIA_MAPS_API_KEY
                                                )
                                                if (route != null) {
                                                    routeGeometry = route.geometry
                                                    routeDistance = route.distanceKm
                                                    routeDuration = route.durationSeconds / 60
                                                    routeInstructions = route.instructions
                                                    routeManeuvers = route.maneuvers
                                                    nextManeuverIndex = 0
                                                    nextManeuverDistance = 0
                                                    spokenManeuvers.clear()
                                                    lastClosestShapeIdx = 0
                                                    destination = point
                                                    isChaseView = true
                                                    applyChaseView(map, context, hasRoute = true)
                                                    // Clear long-press state last (also removes the marker via its LaunchedEffect)
                                                    longPressPoint = null
                                                    longPressAddress = null
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            .padding(horizontal = 28.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = "IR",
                            style = DashTextStyles.accent(20)
                        )
                    }

                    // GUARDAR button — DisplayBox styled clickable with star icon
                    DisplayBox(
                        modifier = Modifier.clickable {
                            val point = longPressPoint ?: return@clickable
                            val addr = longPressAddress?.takeIf { it.isNotBlank() }
                                ?: "Punto (${String.format(Locale.getDefault(), "%.5f", point.latitude)}, ${String.format(Locale.getDefault(), "%.5f", point.longitude)})"
                            saveFavoriteFrom = SaveFavoriteContext.FromLongPress(point.latitude, point.longitude, addr)
                            favoriteNameInput = addr.uppercase(Locale.getDefault())
                            longPressPoint = null
                            longPressAddress = null
                        },
                        horizontalPadding = 20,
                        verticalPadding = 12,
                        cornerRadius = 6
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = "Guardar favorito",
                                tint = DashColors.ACCENT,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "GUARDAR",
                                style = DashTextStyles.accent(18)
                            )
                        }
                    }

                    // X button — white icon on black circle
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(androidx.compose.ui.graphics.Color.Black, CircleShape)
                            .clickable {
                                longPressPoint = null
                                longPressAddress = null
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Cancel",
                            tint = DashColors.BUTTON_ICON,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }

        // Lane guidance overlay above the left maneuver box of the bottom bar
        if (routeGeometry.isNotEmpty()) {
            val nextLanes = routeManeuvers.getOrNull(nextManeuverIndex)?.lanes
            if (!nextLanes.isNullOrEmpty() && nextLanes.any { it.valid || it.active }) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(0.5f)
                        .padding(bottom = BAR_HEIGHT_WITH_ROUTE_DP.dp)
                ) {
                    LaneGuidanceRow(
                        lanes = nextLanes,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Unified Bottom Panel (conditional structure based on active route)
        if (routeGeometry.isNotEmpty() && nextManeuverIndex < routeManeuvers.size) {
            // ====================================================
            // ACTIVE ROUTE: 96dp panel, 50/50 split, no dividers
            // ====================================================
            val maneuver = routeManeuvers[nextManeuverIndex]
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(96.dp)
                    .background(androidx.compose.ui.graphics.Color.Black),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // LEFT 50%: maneuver icon + distance display + instruction display
                Row(
                    modifier = Modifier.weight(0.5f).fillMaxHeight(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .width(96.dp)
                            .fillMaxHeight()
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Maneuver arrow: data readout, so accent color (no button box)
                        Icon(
                            imageVector = maneuverIcon(maneuver.type),
                            contentDescription = null,
                            tint = DashColors.ACCENT,
                            modifier = Modifier.weight(0.75f).fillMaxWidth()
                        )
                        DisplayBox(
                            modifier = Modifier.weight(0.25f).wrapContentHeight(),
                            verticalPadding = 2
                        ) {
                            Text(
                                text = "A ${nextManeuverDistance}m",
                                style = DashTextStyles.accent(13)
                            )
                        }
                    }
                    DisplayBox(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = maneuver.instruction.trimEnd('.', ' '),
                            style = DashTextStyles.accent(20).copy(lineHeight = 26.sp),
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // RIGHT 50%: top line (route info display + cancel button),
                //           bottom line (street display + volume button)
                Column(
                    modifier = Modifier.weight(0.5f).fillMaxHeight()
                ) {
                    // TOP LINE
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(start = 8.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val arrivalTimeMillis = System.currentTimeMillis() +
                            routeDuration * 60 * 1000L
                        val arrivalTimeStr = SimpleDateFormat(
                            "HH:mm", Locale.getDefault()
                        ).format(Date(arrivalTimeMillis))
                        DisplayBox(
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        ) {
                            Text(
                                text = "$arrivalTimeStr · $routeDuration min · ${String.format(Locale.getDefault(), "%.1f", routeDistance)} km",
                                style = DashTextStyles.accent(16),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(64.dp)
                                .clickable {
                                    routeGeometry = emptyList()
                                    destination = null
                                    routeInstructions = emptyList()
                                    routeManeuvers = emptyList()
                                    nextManeuverIndex = 0
                                    nextManeuverDistance = 0
                                    // Clear so a re-navigated route with the same instruction text speaks again
                                    spokenManeuvers.clear()
                                    // Reset the sliding-window hint for the next maneuver loop
                                    lastClosestShapeIdx = 0
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Cancel Route",
                                tint = DashColors.BUTTON_ICON,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    // BOTTOM LINE
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(start = 8.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DisplayBox(
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        ) {
                            Text(
                                text = if (currentStreetName.isNullOrBlank()) ""
                                       else "Por $currentStreetName",
                                style = DashTextStyles.accent(18),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(64.dp)
                                .clickable {
                                    ttsEnabled = !ttsEnabled
                                    // Stop any speech in progress when muting
                                    if (!ttsEnabled) tts.value?.stop()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (ttsEnabled) Icons.AutoMirrored.Filled.VolumeUp
                                             else Icons.AutoMirrored.Filled.VolumeOff,
                                contentDescription = if (ttsEnabled) "Silenciar"
                                                    else "Activar voz",
                                tint = DashColors.BUTTON_ICON,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }
            }
        } else {
            // ====================================================
            // NO ROUTE: single 48dp line, 50/50 split, no dividers
            // ====================================================
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(androidx.compose.ui.graphics.Color.Black),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // LEFT 50%: optional GPS-off warning icon + "Destino 🔍" — hybrid display-styled clickable box
                Row(
                    modifier = Modifier
                        .weight(0.5f)
                        .fillMaxHeight()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!hasFreshGpsFix) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(end = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_satellite_off_pixel),
                                contentDescription = "Sin señal GPS",
                                tint = androidx.compose.ui.graphics.Color(0xFFFF9500),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    DisplayBox(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { showSearchSheet = !showSearchSheet }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Destino",
                                style = DashTextStyles.accent(20)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = "Search Destination",
                                tint = DashColors.ACCENT,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
                // RIGHT 50%: street display (or FAVORITOS button when search sheet is open) + volume button (white icon)
                Row(
                    modifier = Modifier
                        .weight(0.5f)
                        .fillMaxHeight()
                        .padding(start = 8.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showSearchSheet) {
                        DisplayBox(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable { showFavorites = true }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Star,
                                    contentDescription = "Favoritos",
                                    tint = DashColors.ACCENT,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "FAVORITOS",
                                    style = DashTextStyles.accent(18),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else {
                        DisplayBox(
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        ) {
                            Text(
                                text = if (currentStreetName.isNullOrBlank()) ""
                                       else "Por $currentStreetName",
                                style = DashTextStyles.accent(18),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(64.dp)
                            .clickable {
                                ttsEnabled = !ttsEnabled
                                // Stop any speech in progress when muting
                                if (!ttsEnabled) tts.value?.stop()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (ttsEnabled) Icons.AutoMirrored.Filled.VolumeUp
                                         else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = if (ttsEnabled) "Silenciar"
                                                else "Activar voz",
                            tint = DashColors.BUTTON_ICON,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }
        }

        // Full-screen Favorites overlay
        if (showFavorites && saveFavoriteFrom == null) {
            val freshLoc = mapLibreMapInstance
                ?.locationComponent
                ?.takeIf { it.isLocationComponentActivated }
                ?.lastKnownLocation
            FavoritesScreen(
                favorites = favoritesList,
                currentLat = freshLoc?.latitude,
                currentLon = freshLoc?.longitude,
                cachedLocation = cachedLocation,
                favoriteFilterInput = favoriteFilterInput,
                onFilterInputChange = { favoriteFilterInput = it },
                showSearchKeyboard = showFavoritesSearchKeyboard,
                onToggleSearchKeyboard = { showFavoritesSearchKeyboard = !showFavoritesSearchKeyboard },
                onClearFilter = {
                    favoriteFilterInput = ""
                    showFavoritesSearchKeyboard = false
                },
                onMic = {
                    try {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(
                                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                            )
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-AR")
                            putExtra(
                                RecognizerIntent.EXTRA_PROMPT,
                                "Decí el nombre del favorito"
                            )
                        }
                        speechLauncher.launch(intent)
                    } catch (e: Exception) {
                        Log.e("RetroCarDash", "Speech recognition not available", e)
                        DiagLogger.error("VOICE", "Speech recognition not available", e)
                    }
                },
                onSelect = { fav ->
                    coroutineScope.launch {
                        val map = mapLibreMapInstance ?: return@launch
                        val loc = map.locationComponent
                            .takeIf { it.isLocationComponentActivated }
                            ?.lastKnownLocation ?: return@launch
                        val route = fetchRoute(
                            loc.latitude, loc.longitude,
                            fav.latitude, fav.longitude,
                            BuildConfig.STADIA_MAPS_API_KEY
                        )
                        if (route != null) {
                            routeGeometry = route.geometry
                            routeDistance = route.distanceKm
                            routeDuration = route.durationSeconds / 60
                            routeInstructions = route.instructions
                            routeManeuvers = route.maneuvers
                            nextManeuverIndex = 0
                            nextManeuverDistance = 0
                            spokenManeuvers.clear()
                            lastClosestShapeIdx = 0
                            destination = LatLng(fav.latitude, fav.longitude)
                            isChaseView = true
                            applyChaseView(map, context, hasRoute = true)
                            showFavorites = false
                            favoriteFilterInput = ""
                            showFavoritesSearchKeyboard = false
                            showSearchSheet = false
                            searchQuery = ""
                            searchResults = emptyList()
                        }
                    }
                },
                onLongClick = { fav -> favoriteToDelete = fav },
                onClose = {
                    showFavorites = false
                    favoriteFilterInput = ""
                    showFavoritesSearchKeyboard = false
                }
            )
        }

        // Delete favorite confirmation overlay (renders on top of FavoritesScreen)
        favoriteToDelete?.let { fav ->
            DeleteFavoriteOverlay(
                favorite = fav,
                onConfirm = {
                    coroutineScope.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                favoriteDao.delete(fav)
                            }
                            favoriteToDelete = null
                        } catch (e: Exception) {
                            Log.e("RetroCarDash", "Error al borrar favorito", e)
                            DiagLogger.error("DB", "Error al borrar favorito", e)
                        }
                    }
                },
                onDismiss = { favoriteToDelete = null }
            )
        }

        // Save favorite modal overlay (renders above everything)
        saveFavoriteFrom?.let { saveCtx ->
            val fullAddress = when (saveCtx) {
                is SaveFavoriteContext.FromLongPress -> saveCtx.address
                is SaveFavoriteContext.FromSearch -> formatSearchResultAddress(saveCtx.result)
            }
            SaveFavoriteOverlay(
                address = fullAddress,
                nameInput = favoriteNameInput,
                onNameChange = { favoriteNameInput = it },
                onSave = {
                    coroutineScope.launch {
                        val ctx = saveFavoriteFrom ?: return@launch
                        val (lat, lon, address) = when (ctx) {
                            is SaveFavoriteContext.FromLongPress -> Triple(ctx.lat, ctx.lon, ctx.address)
                            is SaveFavoriteContext.FromSearch -> Triple(
                                ctx.result.lat,
                                ctx.result.lon,
                                formatSearchResultAddress(ctx.result)
                            )
                        }
                        val finalName = favoriteNameInput.trim().uppercase(Locale.getDefault()).ifEmpty {
                            address.ifBlank { "Favorito sin nombre" }.uppercase(Locale.getDefault())
                        }
                        try {
                            withContext(Dispatchers.IO) {
                                favoriteDao.insert(
                                    Favorite(
                                        name = finalName,
                                        address = address,
                                        latitude = lat,
                                        longitude = lon
                                    )
                                )
                            }
                            saveFavoriteFrom = null
                            favoriteNameInput = ""
                            showFavorites = true
                        } catch (e: Exception) {
                            Log.e("RetroCarDash", "Error al guardar favorito", e)
                            DiagLogger.error("DB", "Error al guardar favorito", e)
                        }
                    }
                },
                onCancel = {
                    saveFavoriteFrom = null
                    favoriteNameInput = ""
                },
                onMic = {
                    // TODO: reroute speechLauncher result to favoriteNameInput when SaveFavoriteOverlay is active
                    try {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(
                                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                            )
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-AR")
                            putExtra(
                                RecognizerIntent.EXTRA_PROMPT,
                                "Decí el nombre del favorito"
                            )
                        }
                        speechLauncher.launch(intent)
                    } catch (e: Exception) {
                        Log.e("RetroCarDash", "Speech recognition not available", e)
                        DiagLogger.error("VOICE", "Speech recognition not available", e)
                    }
                }
            )
        }

        // Detector invisible de triple-tap (80dp x 80dp) en esquina superior izquierda para abrir DebugScreen
        if (!showDebugScreen && !showFavorites && saveFavoriteFrom == null && favoriteToDelete == null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .size(80.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        val now = System.currentTimeMillis()
                        if (now - lastDebugTapMs <= 1000L) {
                            debugTapCount += 1
                        } else {
                            debugTapCount = 1
                        }
                        lastDebugTapMs = now
                        if (debugTapCount >= 3) {
                            debugTapCount = 0
                            showDebugScreen = true
                            DiagLogger.log("DEBUG", "DebugScreen opened")
                        }
                    }
            )
        }

        // Overlay full-screen de diagnóstico en tiempo real
        if (showDebugScreen) {
            DebugScreen(
                onClose = { showDebugScreen = false }
            )
        }
    }
}

@SuppressLint("MissingPermission")
private fun applyChaseView(
    mapLibreMap: MapLibreMap,
    context: Context,
    hasRoute: Boolean
) {
    if (!mapLibreMap.locationComponent.isLocationComponentActivated) return
    val lc = mapLibreMap.locationComponent

    // 1. Padding (una sola vez, antes del tracking)
    val p = computeMapPadding(
        context.resources.displayMetrics,
        hasRoute = hasRoute,
        isChaseView = true
    )
    mapLibreMap.setPadding(p[0], p[1], p[2], p[3])

    // 2. Tracking nativo: MapLibre maneja target + bearing automáticamente desde location
    lc.cameraMode = CameraMode.TRACKING_GPS
    lc.renderMode = RenderMode.GPS  // puck con flecha de dirección

    // 3. Zoom y tilt que se mantienen MIENTRAS sigue (no animateCamera, no compite)
    lc.zoomWhileTracking(18.0, 1000L)
    lc.tiltWhileTracking(60.0, 1000L)

    DiagLogger.log("CAMERA", "applyChaseView (tracking native, zoom=18, tilt=60)")
}

@SuppressLint("MissingPermission")
private fun applyGodView(
    mapLibreMap: MapLibreMap,
    context: Context,
    hasRoute: Boolean
) {
    if (!mapLibreMap.locationComponent.isLocationComponentActivated) return
    val lc = mapLibreMap.locationComponent

    val p = computeMapPadding(
        context.resources.displayMetrics,
        hasRoute = hasRoute,
        isChaseView = false
    )
    mapLibreMap.setPadding(p[0], p[1], p[2], p[3])

    // TRACKING = sigue al dot pero no rota con el heading
    lc.cameraMode = CameraMode.TRACKING
    lc.renderMode = RenderMode.GPS

    lc.zoomWhileTracking(16.0, 1000L)
    lc.tiltWhileTracking(0.0, 1000L)

    DiagLogger.log("CAMERA", "applyGodView (tracking native, zoom=16, tilt=0)")
}

private suspend fun searchPlaces(
    query: String,
    focusLat: Double?,
    focusLon: Double?,
    apiKey: String
): SearchResponse {
    return withContext(Dispatchers.IO) {
        val results = mutableListOf<SearchResult>()
        var connection: HttpURLConnection? = null
        val startMs = System.currentTimeMillis()
        DiagLogger.netCall("photon", startMs, null)
        try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val urlBuilder = StringBuilder("https://photon.komoot.io/api/?q=$encoded&limit=8")
            if (focusLat != null && focusLon != null) {
                urlBuilder.append("&lat=$focusLat&lon=$focusLon")
            }
            val urlString = urlBuilder.toString()
            if (BuildConfig.DEBUG) Log.d("RetroCarDash", "Search URL: $urlString")

            val url = URL(urlString)
            connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.setRequestProperty("Accept", "application/json")
            connection.connectTimeout = 5000
            connection.readTimeout = 5000

            val responseCode = connection.responseCode
            if (BuildConfig.DEBUG) Log.d("RetroCarDash", "Response code: $responseCode")

            if (responseCode == HttpURLConnection.HTTP_OK) {
                val response = connection.inputStream.bufferedReader().use { it.readText() }
                if (BuildConfig.DEBUG) Log.d("RetroCarDash", "Response body: $response")

                val json = JSONObject(response)
                if (json.has("features")) {
                    val features = json.getJSONArray("features")
                    for (i in 0 until features.length()) {
                        val feature = features.getJSONObject(i)
                        val properties = feature.optJSONObject("properties")
                        val geometry = feature.optJSONObject("geometry")
                        if (properties != null && geometry != null) {
                            val countryCode = properties.optString("countrycode", "")
                            val country = properties.optString("country", "")
                            if (countryCode.equals("AR", ignoreCase = true) || country.equals("Argentina", ignoreCase = true)) {
                                val name = properties.optString("name", "")
                                val street = properties.optString("street", "")
                                val housenumber = properties.optString("housenumber", "")
                                val city = properties.optString("city", "")
                                val state = properties.optString("state", "")

                                val mainPart = if (street.isNotBlank() && housenumber.isNotBlank()) "$street $housenumber"
                                               else if (name.isNotBlank()) name
                                               else if (street.isNotBlank()) street
                                               else ""

                                val locationPart = listOf(city, state).filter { it.isNotBlank() }.joinToString(", ")
                                val displayName = if (mainPart.isNotBlank() && locationPart.isNotBlank()) "$mainPart, $locationPart"
                                                  else if (mainPart.isNotBlank()) mainPart
                                                  else locationPart

                                if (geometry.has("coordinates")) {
                                    val coords = geometry.getJSONArray("coordinates")
                                    if (coords.length() >= 2) {
                                        val lon = coords.getDouble(0)
                                        val lat = coords.getDouble(1)
                                        if (displayName.isNotBlank()) {
                                            val shortName = name.ifBlank { mainPart }.ifBlank { displayName }
                                            results.add(SearchResult(displayName, lat, lon, shortName))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    DiagLogger.netCall("photon", startMs, System.currentTimeMillis(), null)
                    if (results.isEmpty()) {
                        return@withContext SearchResponse(emptyList(), "No features in response")
                    }
                    return@withContext SearchResponse(results, null)
                } else {
                    DiagLogger.netCall("photon", startMs, System.currentTimeMillis(), null)
                    return@withContext SearchResponse(emptyList(), "No features in response")
                }
            } else {
                val err = "HTTP $responseCode"
                DiagLogger.netCall("photon", startMs, System.currentTimeMillis(), err)
                return@withContext SearchResponse(emptyList(), err)
            }
        } catch (e: Exception) {
            Log.e("RetroCarDash", "Search error", e)
            DiagLogger.error("PHOTON", "Search error", e)
            val err = e.localizedMessage ?: e.javaClass.simpleName
            DiagLogger.netCall("photon", startMs, System.currentTimeMillis(), err)
            return@withContext SearchResponse(emptyList(), err)
        } finally {
            connection?.disconnect()
        }
    }
}

private suspend fun fetchRoute(
    startLat: Double,
    startLon: Double,
    destLat: Double,
    destLon: Double,
    apiKey: String
): RouteResult? {
    return withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        val startMs = System.currentTimeMillis()
        DiagLogger.netCall("valhalla", startMs, null)
        try {
            val urlString = "https://api.stadiamaps.com/route/v1?api_key=$apiKey"
            val url = URL(urlString)
            connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Accept", "application/json")
            connection.doOutput = true
            connection.connectTimeout = 5000
            connection.readTimeout = 5000

            val requestBody = JSONObject().apply {
                put("locations", JSONArray().apply {
                    put(JSONObject().put("lat", startLat).put("lon", startLon))
                    put(JSONObject().put("lat", destLat).put("lon", destLon))
                })
                put("costing", "auto")
                put("directions_options", JSONObject().apply {
                    put("units", "kilometers")
                    put("language", "es-ES")
                })
            }

            connection.outputStream.write(requestBody.toString().toByteArray(Charsets.UTF_8))

            val responseCode = connection.responseCode
            if (responseCode == HttpURLConnection.HTTP_OK) {
                val response = connection.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(response)
                if (json.has("trip")) {
                    val trip = json.getJSONObject("trip")
                    val summary = trip.getJSONObject("summary")
                    val length = summary.optDouble("length", 0.0)
                    val time = summary.optInt("time", 0)

                    val legs = trip.getJSONArray("legs")
                    if (legs.length() > 0) {
                        val leg = legs.getJSONObject(0)
                        val shape = leg.optString("shape", "")
                        val geometry = decodePolyline(shape, 1e6)

                        val instructions = mutableListOf<String>()
                        val maneuverPoints = mutableListOf<ManeuverPoint>()
                        if (leg.has("maneuvers")) {
                            val maneuvers = leg.getJSONArray("maneuvers")
                            for (i in 0 until maneuvers.length()) {
                                val maneuver = maneuvers.getJSONObject(i)
                                val instruction = maneuver.optString("instruction", "")
                                val beginShapeIndex = maneuver.optInt("begin_shape_index", -1)
                                val lengthManeuver = maneuver.optDouble("length", 0.0) // km to next maneuver
                                val type = maneuver.optInt("type", 0)
                                val lanesJson = maneuver.optJSONArray("lanes")
                                val lanesList: List<Lane>? = if (lanesJson != null) {
                                    buildList {
                                        for (j in 0 until lanesJson.length()) {
                                            val l = lanesJson.optJSONObject(j) ?: continue
                                            add(
                                                Lane(
                                                    directions = l.optInt("directions", 0),
                                                    valid = l.optBoolean("valid", false),
                                                    active = l.optBoolean("active", false),
                                                    activeDirection = if (l.has("active_direction") && !l.isNull("active_direction")) {
                                                        l.optInt("active_direction")
                                                    } else null
                                                )
                                            )
                                        }
                                    }
                                } else null
                                if (instruction.isNotBlank()) {
                                    instructions.add(instruction)
                                    if (beginShapeIndex >= 0 && beginShapeIndex < geometry.size) {
                                        val point = geometry[beginShapeIndex]
                                        maneuverPoints.add(
                                            ManeuverPoint(
                                                instruction = instruction,
                                                lat = point.latitude,
                                                lon = point.longitude,
                                                distanceToNextMeters = lengthManeuver * 1000.0,
                                                type = type,
                                                beginShapeIndex = beginShapeIndex,
                                                lanes = lanesList
                                            )
                                        )
                                    }
                                }
                            }
                        }

                        DiagLogger.netCall("valhalla", startMs, System.currentTimeMillis(), null)
                        return@withContext RouteResult(geometry, length, time, instructions, maneuverPoints)
                    }
                }
                DiagLogger.netCall("valhalla", startMs, System.currentTimeMillis(), "No route in response")
            } else {
                DiagLogger.netCall("valhalla", startMs, System.currentTimeMillis(), "HTTP $responseCode")
            }
        } catch (e: Exception) {
            DiagLogger.error("VALHALLA", "Route fetch error", e)
            DiagLogger.netCall("valhalla", startMs, System.currentTimeMillis(), e.localizedMessage ?: e.javaClass.simpleName)
        } finally {
            connection?.disconnect()
        }
        null
    }
}

// Precision 6 polyline decoding for Valhalla
private fun decodePolyline(encoded: String, precision: Double = 1e6): List<LatLng> {
    val poly = mutableListOf<LatLng>()
    var index = 0
    val len = encoded.length
    var lat = 0
    var lng = 0

    while (index < len) {
        var b: Int
        var shift = 0
        var result = 0
        do {
            b = encoded[index++].code - 63
            result = result or ((b and 0x1f) shl shift)
            shift += 5
        } while (b >= 0x20)
        val dlat = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
        lat += dlat

        shift = 0
        result = 0
        do {
            b = encoded[index++].code - 63
            result = result or ((b and 0x1f) shl shift)
            shift += 5
        } while (b >= 0x20)
        val dlng = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
        lng += dlng

        val p = LatLng(lat.toDouble() / precision, lng.toDouble() / precision)
        poly.add(p)
    }
    return poly
}

// Maps Valhalla maneuver type to a Material icon.
// See: https://valhalla.github.io/valhalla/api/turn-by-turn/api-reference/#maneuver-type
private fun maneuverIcon(type: Int): ImageVector = when (type) {
    1, 7, 8, 17, 22 -> Icons.Filled.Straight             // start / continue / straight / ramp / stay straight
    2, 3, 9, 16 -> Icons.Filled.Navigation               // slight right / slight left (incl. starts)
    10, 11, 18, 20, 23 -> Icons.Filled.TurnRight         // right / sharp right / ramp right / exit right / stay right
    14, 15, 19, 21, 24 -> Icons.Filled.TurnLeft          // left / sharp left / ramp left / exit left / stay left
    12, 13, 26, 27 -> Icons.Filled.Refresh               // u-turn / roundabout enter / roundabout exit
    25 -> Icons.Filled.SwapHoriz                         // merge
    4, 5, 6 -> Icons.Filled.Flag                         // destination variants
    else -> Icons.Filled.Straight
}

// Maps Valhalla lane direction bitmask to a Material icon.
// Bitmask: 1=kNone, 2=kThrough, 4=kSharpLeft, 8=kSharpRight,
// 16=kLeft, 32=kRight, 64=kSlightLeft, 128=kSlightRight, 256=kReverse.
// Note: Material Icons turn arrows are physical direction icons, so they live in
// Icons.Filled.* (not Icons.AutoMirrored.Filled.*).
private fun laneIcon(bitmask: Int): ImageVector = when {
    bitmask and 2 != 0 -> Icons.Filled.Straight             // kThrough
    bitmask and 4 != 0 -> Icons.Filled.TurnSharpLeft        // kSharpLeft
    bitmask and 8 != 0 -> Icons.Filled.TurnSharpRight       // kSharpRight
    bitmask and 16 != 0 -> Icons.Filled.TurnLeft            // kLeft
    bitmask and 32 != 0 -> Icons.Filled.TurnRight           // kRight
    bitmask and 64 != 0 -> Icons.Filled.TurnSlightLeft      // kSlightLeft
    bitmask and 128 != 0 -> Icons.Filled.TurnSlightRight    // kSlightRight
    bitmask and 256 != 0 -> Icons.Filled.UTurnLeft          // kReverse
    else -> Icons.Filled.Straight                           // fallback
}

/** Elige la dirección a dibujar para un lane dado. */
private fun laneDisplayDirection(lane: Lane): Int =
    lane.activeDirection ?: lane.directions

@Composable
fun LaneGuidanceRow(
    lanes: List<Lane>,
    modifier: Modifier = Modifier
) {
    val rendered = lanes.filter { it.valid || it.active }
    if (rendered.isEmpty()) return
    Row(
        modifier = modifier
            .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.7f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        rendered.forEach { lane ->
            val color = if (lane.active) DashColors.ACCENT else androidx.compose.ui.graphics.Color(0xFF666666)
            val dir = laneDisplayDirection(lane)
            Icon(
                imageVector = laneIcon(dir),
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val R = 6371000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = Math.sin(dLat / 2).let { it * it } +
            Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
            Math.sin(dLon / 2).let { it * it }
    val c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
    return R * c
}

private suspend fun fetchCurrentStreet(lat: Double, lon: Double): String? {
    return withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        val startMs = System.currentTimeMillis()
        DiagLogger.netCall("nominatim", startMs, null)
        try {
            val urlString = "https://nominatim.openstreetmap.org/reverse?lat=$lat&lon=$lon&format=json&zoom=17&addressdetails=1"
            val url = URL(urlString)
            connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.setRequestProperty("User-Agent", "RetroCarDash/1.0 (personal-use)")
            connection.connectTimeout = 5000
            connection.readTimeout = 5000

            val responseCode = connection.responseCode
            if (responseCode == HttpURLConnection.HTTP_OK) {
                val response = connection.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(response)
                var streetName: String? = null
                if (json.has("address")) {
                    val address = json.getJSONObject("address")
                    val fields = listOf("road", "pedestrian", "cycleway", "footway")
                    for (field in fields) {
                        if (address.has(field)) {
                            val value = address.optString(field)
                            if (!value.isNullOrBlank()) {
                                streetName = value
                                break
                            }
                        }
                    }
                }
                DiagLogger.netCall("nominatim", startMs, System.currentTimeMillis(), null)
                return@withContext streetName
            } else {
                DiagLogger.netCall("nominatim", startMs, System.currentTimeMillis(), "HTTP $responseCode")
            }
        } catch (e: Exception) {
            DiagLogger.error("NOMINATIM", "Reverse geocode error", e)
            DiagLogger.netCall("nominatim", startMs, System.currentTimeMillis(), e.localizedMessage ?: e.javaClass.simpleName)
        } finally {
            connection?.disconnect()
        }
        null
    }
}

@SuppressLint("MissingPermission")
private fun enableLocation(
    context: Context,
    mapLibreMap: MapLibreMap,
    style: Style,
    isChaseView: Boolean = false
) {
    if (ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    ) {
        val locationComponent = mapLibreMap.locationComponent

        val locationEngineRequest = LocationEngineRequest.Builder(1000L)
            .setFastestInterval(500L)
            .setPriority(LocationEngineRequest.PRIORITY_HIGH_ACCURACY)
            .build()

        val activationOptions = LocationComponentActivationOptions.builder(context, style)
            .useDefaultLocationEngine(true)
            .locationEngineRequest(locationEngineRequest)
            .build()

        locationComponent.activateLocationComponent(activationOptions)
        locationComponent.isLocationComponentEnabled = true

        // Modo de cámara + render
        locationComponent.cameraMode = if (isChaseView) CameraMode.TRACKING_GPS else CameraMode.TRACKING
        locationComponent.renderMode = RenderMode.GPS  // puck con flecha de dirección (ya no COMPASS)

        // Zoom/tilt mediante tracking nativo (sin animateCamera que compita)
        val zoom = if (isChaseView) 18.0 else 16.0
        val tilt = if (isChaseView) 60.0 else 0.0
        locationComponent.zoomWhileTracking(zoom, 1000L)
        locationComponent.tiltWhileTracking(tilt, 1000L)

        DiagLogger.updateLocationComponentActive(true)
        DiagLogger.log("GPS", "enableLocation activated isChaseView=$isChaseView (tracking native)")
    }
}

@Composable
fun KeyboardKey(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fontSize: Int = 18
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .background(DashColors.DISPLAY_BG, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = DashTextStyles.accent(fontSize)
        )
    }
}

@Composable
fun KeyboardIconKey(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Int = 28
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .background(androidx.compose.ui.graphics.Color.Black, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = DashColors.BUTTON_ICON,
            modifier = Modifier.size(iconSize.dp)
        )
    }
}

@Composable
fun CustomKeyboard(
    onKeyPress: (String) -> Unit,
    onBackspace: () -> Unit,
    onSpace: () -> Unit,
    onMic: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = listOf(
        listOf("1","2","3","4","5","6","7","8","9","0"),
        listOf("q","w","e","r","t","y","u","i","o","p"),
        listOf("a","s","d","f","g","h","j","k","l","ñ"),
        listOf("z","x","c","v","b","n","m",",",".","-")
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(androidx.compose.ui.graphics.Color.Black)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                row.forEach { key ->
                    KeyboardKey(
                        text = key,
                        onClick = { onKeyPress(key) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        // Bottom action row: mic (voice command, white icon) + ESPACIO (wide data key) + backspace (white icon)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            KeyboardIconKey(
                icon = Icons.Filled.RecordVoiceOver,
                contentDescription = "Dictar por voz",
                onClick = onMic,
                modifier = Modifier.weight(1.5f)
            )
            KeyboardKey(
                text = "ESPACIO",
                onClick = onSpace,
                modifier = Modifier.weight(7f),
                fontSize = 14
            )
            KeyboardIconKey(
                icon = Icons.AutoMirrored.Filled.Backspace,
                contentDescription = "Borrar",
                onClick = onBackspace,
                modifier = Modifier.weight(1.5f)
            )
        }
    }
}

/**
 * A "display" tile for a single data value, styled after a classic BMW
 * instrument cluster: dark reddish background, accent-color text inside.
 * Used to visually separate data readouts (hour, distance, street name, ...)
 * from plain control buttons (cancel X, volume toggle) which stay black
 * with white icons.
 */
@Composable
fun DisplayBox(
    modifier: Modifier = Modifier,
    horizontalPadding: Int = 10,
    verticalPadding: Int = 6,
    cornerRadius: Int = 4,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .background(DashColors.DISPLAY_BG, RoundedCornerShape(cornerRadius.dp))
            .padding(horizontal = horizontalPadding.dp, vertical = verticalPadding.dp),
        contentAlignment = contentAlignment
    ) {
        content()
    }
}

private fun formatFavoriteDistance(meters: Double): String {
    return if (meters < 1000.0) {
        "${meters.toInt()} M"
    } else {
        String.format(Locale.getDefault(), "%.1f KM", meters / 1000.0)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FavoritesScreen(
    favorites: List<Favorite>,
    currentLat: Double?,
    currentLon: Double?,
    cachedLocation: Pair<Double, Double>?,
    favoriteFilterInput: String,
    onFilterInputChange: (String) -> Unit,
    showSearchKeyboard: Boolean,
    onToggleSearchKeyboard: () -> Unit,
    onClearFilter: () -> Unit,
    onMic: () -> Unit,
    onSelect: (Favorite) -> Unit,
    onLongClick: (Favorite) -> Unit,
    onClose: () -> Unit
) {
    // Prioridad: fix fresco > cache persistido > orden alfabético
    val referenceLatLon: Pair<Double, Double>? = when {
        currentLat != null && currentLon != null -> Pair(currentLat, currentLon)
        cachedLocation != null -> cachedLocation
        else -> null
    }

    val filteredFavorites = remember(favorites, favoriteFilterInput) {
        if (favoriteFilterInput.isBlank()) {
            favorites
        } else {
            val q = favoriteFilterInput.trim().lowercase(Locale.getDefault())
            favorites.filter {
                it.name.lowercase(Locale.getDefault()).contains(q) ||
                    it.address.lowercase(Locale.getDefault()).contains(q)
            }
        }
    }

    val sortedFavorites = remember(filteredFavorites, referenceLatLon) {
        if (referenceLatLon != null) {
            filteredFavorites.sortedBy { fav ->
                haversineMeters(referenceLatLon.first, referenceLatLon.second, fav.latitude, fav.longitude)
            }
        } else {
            filteredFavorites.sortedBy { it.name.lowercase(Locale.getDefault()) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .padding(12.dp)
    ) {
        // Header row (56dp): clickable search DisplayBox + optional clear X + close X button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DisplayBox(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(onClick = onToggleSearchKeyboard)
            ) {
                if (favoriteFilterInput.isEmpty()) {
                    Text(
                        text = "FAVORITOS",
                        style = DashTextStyles.accent(20)
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = favoriteFilterInput.uppercase(Locale.getDefault()),
                            style = DashTextStyles.accent(20),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Buscar favoritos",
                            tint = DashColors.ACCENT,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            if (favoriteFilterInput.isNotEmpty()) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(androidx.compose.ui.graphics.Color.Black, CircleShape)
                        .clickable(onClick = onClearFilter),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Limpiar filtro",
                        tint = DashColors.BUTTON_ICON,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(androidx.compose.ui.graphics.Color.Black, CircleShape)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Cerrar favoritos",
                    tint = DashColors.BUTTON_ICON,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (sortedFavorites.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                if (favoriteFilterInput.isNotBlank()) {
                    val q = favoriteFilterInput.trim().uppercase(Locale.getDefault())
                    DisplayBox(
                        modifier = Modifier.padding(horizontal = 24.dp),
                        horizontalPadding = 20,
                        verticalPadding = 16
                    ) {
                        Text(
                            text = "NO HAY RESULTADOS PARA '$q'",
                            style = DashTextStyles.accent(20),
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    DisplayBox(
                        modifier = Modifier.padding(horizontal = 24.dp),
                        horizontalPadding = 20,
                        verticalPadding = 16
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "NO HAY FAVORITOS AÚN.",
                                style = DashTextStyles.accent(20),
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "MANTENÉ APRETADO UN PUNTO EN EL MAPA O TOCÁ ⭐ EN UN RESULTADO DE BÚSQUEDA PARA GUARDAR.",
                                style = DashTextStyles.accent(14),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(sortedFavorites, key = { it.id }) { fav ->
                    val distanceText = if (referenceLatLon != null) {
                        formatFavoriteDistance(
                            haversineMeters(referenceLatLon.first, referenceLatLon.second, fav.latitude, fav.longitude)
                        )
                    } else {
                        "—"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .heightIn(min = 56.dp)
                            .combinedClickable(
                                onClick = { onSelect(fav) },
                                onLongClick = { onLongClick(fav) }
                            ),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DisplayBox(
                            modifier = Modifier
                                .weight(0.3f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            Text(
                                text = distanceText,
                                style = DashTextStyles.accent(18),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.End,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        DisplayBox(
                            modifier = Modifier
                                .weight(0.7f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = fav.name.uppercase(Locale.getDefault()),
                                style = DashTextStyles.accent(18),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Start,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        if (showSearchKeyboard) {
            Spacer(modifier = Modifier.height(8.dp))
            CustomKeyboard(
                onKeyPress = { key ->
                    onFilterInputChange(favoriteFilterInput + key.uppercase(Locale.getDefault()))
                },
                onBackspace = {
                    if (favoriteFilterInput.isNotEmpty()) {
                        onFilterInputChange(favoriteFilterInput.dropLast(1))
                    }
                },
                onSpace = {
                    onFilterInputChange("$favoriteFilterInput ")
                },
                onMic = onMic
            )
        }
    }
}

@Composable
fun DeleteFavoriteOverlay(
    favorite: Favorite,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.85f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            DisplayBox(
                horizontalPadding = 24,
                verticalPadding = 16
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "¿BORRAR FAVORITO?",
                        style = DashTextStyles.accent(20),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = favorite.name.uppercase(Locale.getDefault()),
                        style = DashTextStyles.accent(16),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DisplayBox(
                    modifier = Modifier.clickable(onClick = onConfirm),
                    horizontalPadding = 24,
                    verticalPadding = 14,
                    cornerRadius = 6
                ) {
                    Text(
                        text = "SÍ, BORRAR",
                        style = DashTextStyles.accent(18)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .background(androidx.compose.ui.graphics.Color.Black, CircleShape)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "NO",
                        tint = DashColors.BUTTON_ICON,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun SaveFavoriteOverlay(
    address: String,
    nameInput: String,
    onNameChange: (String) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    onMic: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        DisplayBox(
            horizontalPadding = 20,
            verticalPadding = 8
        ) {
            Text(
                text = "GUARDAR FAVORITO",
                style = DashTextStyles.accent(18)
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = "EN: $address",
            style = DashTextStyles.gray(12),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))

        DisplayBox(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp),
            horizontalPadding = 16,
            verticalPadding = 10,
            cornerRadius = 6
        ) {
            Text(
                text = if (nameInput.isEmpty()) "|" else nameInput,
                style = DashTextStyles.accent(24),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DisplayBox(
                modifier = Modifier.clickable(onClick = onSave),
                horizontalPadding = 28,
                verticalPadding = 12,
                cornerRadius = 6
            ) {
                Text(
                    text = "GUARDAR",
                    style = DashTextStyles.accent(18)
                )
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(androidx.compose.ui.graphics.Color.Black, CircleShape)
                    .clickable(onClick = onCancel),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Cancelar",
                    tint = DashColors.BUTTON_ICON,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        CustomKeyboard(
            onKeyPress = { ch -> onNameChange(nameInput + ch.uppercase(Locale.getDefault())) },
            onBackspace = {
                if (nameInput.isNotEmpty()) {
                    onNameChange(nameInput.dropLast(1))
                }
            },
            onSpace = { onNameChange("$nameInput ") },
            onMic = onMic
        )
    }
}

private fun formatDebugAgo(timestampMs: Long, nowMs: Long): String {
    if (timestampMs <= 0L) return "nunca"
    val sec = ((nowMs - timestampMs).coerceAtLeast(0L)) / 1000L
    return "hace ${sec}s"
}

private fun formatDebugNet(stat: DiagLogger.NetCallStat?, nowMs: Long): String {
    if (stat == null) return "nunca"
    val ago = formatDebugAgo(stat.timestampMs, nowMs)
    val result = if (stat.ok) "OK" else "FAIL"
    return "$ago [${stat.durationMs}ms] $result"
}

private fun readBatteryPercent(context: Context): Int {
    return try {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val prop = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        if (prop in 0..100) {
            prop
        } else {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            if (level >= 0 && scale > 0) (level * 100) / scale else -1
        }
    } catch (_: Exception) {
        -1
    }
}

@Composable
fun DebugScreen(
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var snapshot by remember { mutableStateOf(DiagLogger.snapshot()) }
    var batteryPct by remember { mutableIntStateOf(readBatteryPercent(context)) }
    var liveAvailMb by remember { mutableStateOf(0L) }
    var liveTotalMb by remember { mutableStateOf(0L) }

    LaunchedEffect(Unit) {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        while (isActive) {
            nowMs = System.currentTimeMillis()
            snapshot = DiagLogger.snapshot()
            batteryPct = readBatteryPercent(context)
            try {
                if (activityManager != null) {
                    val memInfo = ActivityManager.MemoryInfo()
                    activityManager.getMemoryInfo(memInfo)
                    liveAvailMb = memInfo.availMem / (1024L * 1024L)
                    liveTotalMb = memInfo.totalMem / (1024L * 1024L)
                }
            } catch (_: Exception) {
                // fallback to snapshot memory values
            }
            delay(1000L)
        }
    }

    val availMb = if (liveTotalMb > 0L) liveAvailMb else snapshot.memoryAvailMb
    val totalMb = if (liveTotalMb > 0L) liveTotalMb else snapshot.memoryTotalMb
    val uptimeSec = ((SystemClock.elapsedRealtime() - snapshot.appStartElapsedMs).coerceAtLeast(0L)) / 1000L
    val uptimeStr = String.format(Locale.US, "%02d:%02d", uptimeSec / 60, uptimeSec % 60)
    val latLonStr = if (snapshot.lastLat != null && snapshot.lastLon != null) {
        String.format(Locale.US, "%.5f, %.5f", snapshot.lastLat, snapshot.lastLon)
    } else {
        "—"
    }
    val accuracyStr = snapshot.lastAccuracy?.let { String.format(Locale.US, "%.1f m", it) } ?: "—"
    val locCompStr = if (snapshot.locationComponentActive) "active" else "inactive"
    val batteryStr = if (batteryPct >= 0) "$batteryPct%" else "—"

    val debugText = buildString {
        appendLine("--- RETRO CAR DASH DEBUG ---")
        appendLine()
        appendLine("GPS")
        appendLine("  satellites:      ${snapshot.satellitesUsed}/${snapshot.satellitesTotal} visibles")
        appendLine("  last fix:        ${formatDebugAgo(snapshot.lastFixWallMs, nowMs)}")
        appendLine("  total fixes:     ${snapshot.totalFixes}")
        appendLine("  last lat/lon:    $latLonStr")
        appendLine("  accuracy:        $accuracyStr")
        appendLine("  location comp:   $locCompStr")
        appendLine()
        appendLine("NET")
        appendLine("  last Photon:     ${formatDebugNet(snapshot.lastPhoton, nowMs)}")
        appendLine("  last Nominatim:  ${formatDebugNet(snapshot.lastNominatim, nowMs)}")
        appendLine("  last Valhalla:   ${formatDebugNet(snapshot.lastValhalla, nowMs)}")
        appendLine()
        appendLine("SYSTEM")
        appendLine("  memory avail:    $availMb MB")
        appendLine("  memory total:    $totalMb MB")
        appendLine("  battery level:   $batteryStr")
        appendLine("  app uptime:      $uptimeStr")
        appendLine()
        appendLine("LOG FILE")
        appendLine("  path:            ${snapshot.logFilePath}")
        append("  size:            ${snapshot.logFileSizeKb} KB")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = debugText,
                style = DashTextStyles.white(14).copy(lineHeight = 20.sp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        DisplayBox(
            modifier = Modifier.clickable(onClick = onClose),
            horizontalPadding = 32,
            verticalPadding = 12,
            cornerRadius = 6
        ) {
            Text(
                text = "CERRAR",
                style = DashTextStyles.accent(18)
            )
        }
    }
}
