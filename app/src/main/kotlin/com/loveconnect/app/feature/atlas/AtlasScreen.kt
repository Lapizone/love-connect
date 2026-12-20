package com.loveconnect.app.feature.atlas

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.view.MotionEvent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.loveconnect.app.data.LoveRepository
import com.loveconnect.core.common.chat.ChatLinkAndPresenceHelper
import com.loveconnect.core.common.model.GeofenceEvaluator
import com.loveconnect.core.common.model.LocationMode
import com.loveconnect.core.common.model.SurfaceSlot
import com.loveconnect.core.common.time.GpsPausePolicy
import com.loveconnect.core.common.time.GpsPausePreset
import com.loveconnect.core.database.entity.PlaceMemoryEntity
import com.loveconnect.core.database.prefs.CoupleProfilePrefs
import com.loveconnect.core.designsystem.components.LocalLoveTapFeedback
import com.loveconnect.core.designsystem.components.LoveBackgroundCanvas
import com.loveconnect.core.designsystem.components.LoveButton
import com.loveconnect.core.designsystem.components.LoveButtonVariant
import com.loveconnect.core.designsystem.components.LoveCard
import com.loveconnect.core.designsystem.components.LoveConfirmDeleteDialog
import com.loveconnect.core.designsystem.components.LoveDatePickerField
import com.loveconnect.core.designsystem.components.LoveIcon
import com.loveconnect.core.designsystem.components.LoveSegmentedControl
import com.loveconnect.core.designsystem.components.LoveStatusPill
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing
import com.loveconnect.core.network.location.LocationTrackingService
import com.loveconnect.core.network.places.PlaceSearchSuggestion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import java.io.File
import java.time.LocalDate

@Composable
fun AtlasScreen(repository: LoveRepository) {
    val colors = LoveTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tapFeedback = LocalLoveTapFeedback.current

    val profileState by repository.profileFlow.collectAsStateWithLifecycle(initialValue = null)
    val profile = profileState ?: CoupleProfilePrefs()
    val profileLoaded = profileState != null
    val myLoc by LocationTrackingService.myTelemetry.collectAsStateWithLifecycle()
    val partnerLoc by repository.partnerTelemetry.collectAsStateWithLifecycle()
    val places by repository.placesFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    var activeMode by remember { mutableIntStateOf(0) } // 0 = Live Location, 1 = Places We've Been
    var isTouchingMap by remember { mutableStateOf(false) }
    var isMapFocused by remember { mutableStateOf(false) }
    var showAddPlace by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<PlaceSearchSuggestion>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    var placeName by remember { mutableStateOf("") }
    var placeCity by remember { mutableStateOf("") }
    var placeCountry by remember { mutableStateOf("Philippines") }
    var placeCategory by remember { mutableStateOf("Date spot") }
    var placeNote by remember { mutableStateOf("") }
    var visitedDateIso by remember { mutableStateOf(LocalDate.now().toString()) }
    var pinnedLat by remember { mutableDoubleStateOf(0.0) }
    var pinnedLng by remember { mutableDoubleStateOf(0.0) }
    var isWishlist by remember { mutableStateOf(false) }
    var newFenceName by remember { mutableStateOf("") }
    var recenterTrigger by remember { mutableIntStateOf(0) }
    var focusTarget by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var placesStatusFilter by remember { mutableIntStateOf(0) } // 0 = All, 1 = Visited, 2 = Wishlist
    var placesCategoryFilter by remember { mutableStateOf("All") }

    // Smooth car-style coordinate interpolation for partner pin on MapLibre
    val smoothPartnerLat = remember { Animatable(partnerLoc.latitude.toFloat()) }
    val smoothPartnerLng = remember { Animatable(partnerLoc.longitude.toFloat()) }
    LaunchedEffect(partnerLoc.latitude, partnerLoc.longitude) {
        val targetLat = partnerLoc.latitude.toFloat()
        val targetLng = partnerLoc.longitude.toFloat()
        if (partnerLoc.latitude == 0.0 && partnerLoc.longitude == 0.0) {
            smoothPartnerLat.snapTo(0f)
            smoothPartnerLng.snapTo(0f)
            return@LaunchedEffect
        }
        val curLat = smoothPartnerLat.value.toDouble()
        val curLng = smoothPartnerLng.value.toDouble()
        val distMeters = if (curLat == 0.0 && curLng == 0.0) Double.MAX_VALUE else {
            GeofenceEvaluator.distanceMeters(curLat, curLng, partnerLoc.latitude, partnerLoc.longitude)
        }
        if (distMeters > 5_000.0) {
            smoothPartnerLat.snapTo(targetLat)
            smoothPartnerLng.snapTo(targetLng)
        } else if (distMeters > 0.5) {
            launch { smoothPartnerLat.animateTo(targetLat, tween(850, easing = LinearOutSlowInEasing)) }
            launch { smoothPartnerLng.animateTo(targetLng, tween(850, easing = LinearOutSlowInEasing)) }
        }
    }
    val displayPartnerLat = smoothPartnerLat.value.toDouble()
    val displayPartnerLng = smoothPartnerLng.value.toDouble()

    val solidFieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = colors.surfaceSecondary,
        unfocusedContainerColor = colors.surfaceSecondary,
        focusedBorderColor = colors.borderAction,
        unfocusedBorderColor = colors.borderPrimary,
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        focusedLabelColor = colors.textAccent,
        unfocusedLabelColor = colors.textSecondary,
        focusedPlaceholderColor = colors.textTertiary,
        unfocusedPlaceholderColor = colors.textTertiary,
    )

    val isPaused = profile.locationMode == LocationMode.PAUSED_SURPRISE &&
        (profile.pauseResumeAtEpochMs == 0L || GpsPausePolicy.isPauseActive(profile.pauseResumeAtEpochMs, nowMs))

    // Debounced live OpenStreetMap Photon Place Search ($0, zero API key!)
    LaunchedEffect(searchQuery) {
        val q = searchQuery.trim()
        if (q.length < 2) {
            searchResults = emptyList()
            isSearching = false
            return@LaunchedEffect
        }
        delay(320L)
        isSearching = true
        searchResults = repository.placeSearch.searchPlaces(
            query = q,
            biasLat = myLoc.latitude.takeIf { it != 0.0 },
            biasLng = myLoc.longitude.takeIf { it != 0.0 },
        )
        isSearching = false
    }

    // Continuous 20s clock tick so map freshness labels ("Just now", "5m ago") & GPS pause countdown stay accurate!
    LaunchedEffect(Unit) {
        while (true) {
            delay(20_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    LaunchedEffect(profile.locationMode, profile.pauseResumeAtEpochMs) {
        while (profile.locationMode == LocationMode.PAUSED_SURPRISE) {
            nowMs = System.currentTimeMillis()
            if (profile.pauseResumeAtEpochMs > 0L && !GpsPausePolicy.isPauseActive(profile.pauseResumeAtEpochMs, nowMs)) {
                repository.toggleSurprisePause(paused = false)
                break
            }
            delay(15_000L)
        }
    }

    val myFreshness = remember(myLoc.updatedAtEpochMs, nowMs) {
        ChatLinkAndPresenceHelper.formatRelativeTime(myLoc.updatedAtEpochMs, nowMs)
    }
    val partnerFreshness = remember(partnerLoc.updatedAtEpochMs, nowMs) {
        ChatLinkAndPresenceHelper.formatRelativeTime(partnerLoc.updatedAtEpochMs, nowMs)
    }
    var pendingDeleteFenceId by remember { mutableStateOf<String?>(null) }
    var pendingDeletePlaceId by remember { mutableStateOf<String?>(null) }

    var hasFineLocation by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var hasBgLocation by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED,
        )
    }

    val atlasLifecycle = LocalLifecycleOwner.current
    DisposableEffect(atlasLifecycle) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasFineLocation = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                hasBgLocation = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
                LocationTrackingService.refreshBatteryNow(context)
            }
        }
        atlasLifecycle.lifecycle.addObserver(obs)
        onDispose { atlasLifecycle.lifecycle.removeObserver(obs) }
    }

    val locationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasFineLocation = granted
        if (granted) {
            val intent = Intent(context, LocationTrackingService::class.java).apply {
                action = LocationTrackingService.ACTION_START_AMBIENT
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }
    }

    val bgLocationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> hasBgLocation = granted }

    val distanceKm = remember(myLoc.latitude, myLoc.longitude, partnerLoc.latitude, partnerLoc.longitude) {
        if (partnerLoc.latitude == 0.0 && partnerLoc.longitude == 0.0) 0.0
        else GeofenceEvaluator.distanceMeters(myLoc.latitude, myLoc.longitude, partnerLoc.latitude, partnerLoc.longitude) / 1000.0
    }

    val visitedPlaces = places.filterNot { it.isWishlist }
    val wishlistPlaces = places.filter { it.isWishlist }
    val uniqueCities = visitedPlaces.map { it.city.lowercase() }.distinct().size
    val uniqueCountries = visitedPlaces.map { it.country.lowercase() }.distinct().size
    val savedGeofences = remember(profile.savedGeofencesJson) { repository.parseGeofences(profile.savedGeofencesJson) }

    BackHandler(enabled = isMapFocused) { isMapFocused = false }

    LoveBackgroundCanvas(slot = SurfaceSlot.ATLAS) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState(), enabled = !isTouchingMap && !isMapFocused)
                .padding(horizontal = LoveSpacing.Space200)
                .padding(top = LoveSpacing.Space200, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space200),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = "Atlas", style = LoveTheme.type.heading5, color = colors.textPrimary)
                LoveStatusPill(
                    label = if (partnerLoc.mode == LocationMode.PAUSED_SURPRISE) "Surprise pause" else String.format("%.1f km apart", distanceKm),
                    iconRes = LoveIcons.Compass,
                    tone = colors.textAccent,
                )
            }

            // Segmented Switch: Live Partner vs Places We've Been
            Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
                LoveButton(
                    text = "Live map",
                    leadingIcon = LoveIcons.NavigationArrow,
                    variant = if (activeMode == 0) LoveButtonVariant.Primary else LoveButtonVariant.Secondary,
                    onClick = { activeMode = 0; focusTarget = null },
                    modifier = Modifier.weight(1f),
                )
                LoveButton(
                    text = "Places (${visitedPlaces.size})",
                    leadingIcon = LoveIcons.MapPin,
                    variant = if (activeMode == 1) LoveButtonVariant.Primary else LoveButtonVariant.Secondary,
                    onClick = { activeMode = 1; focusTarget = null },
                    modifier = Modifier.weight(1f),
                )
            }

            // Real Place Search Bar on Places Mode (Google-Maps-style POI search!)
            if (activeMode == 1) {
                Column(verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space75)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search cafe, restaurant, park, or tap map...") },
                        leadingIcon = {
                            LoveIcon(iconRes = LoveIcons.MapPin, contentDescription = null, tint = colors.textAccent, size = 18.dp)
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(LoveRadius.R24),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (isSearching) {
                        Text(text = "Searching real places...", style = LoveTheme.type.caption5, color = colors.textSecondary)
                    }
                    if (searchResults.isNotEmpty()) {
                        LoveCard(outerRadius = LoveRadius.R16, modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space75)) {
                                searchResults.forEach { hit ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(LoveRadius.R12))
                                            .background(colors.surfaceSecondary)
                                            .clickable {
                                                tapFeedback()
                                                placeName = hit.name
                                                placeCity = hit.city
                                                placeCountry = hit.country
                                                placeCategory = hit.category
                                                pinnedLat = hit.latitude
                                                pinnedLng = hit.longitude
                                                focusTarget = hit.latitude to hit.longitude
                                                recenterTrigger++
                                                searchQuery = ""
                                                searchResults = emptyList()
                                                showAddPlace = true
                                            }
                                            .padding(LoveSpacing.Space100),
                                    ) {
                                        LoveIcon(iconRes = LoveIcons.MapPin, contentDescription = null, tint = colors.textAccent, size = 18.dp)
                                        Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = hit.name,
                                                style = LoveTheme.type.title4,
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = hit.subtitle,
                                                style = LoveTheme.type.caption5,
                                                color = colors.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        LoveIcon(iconRes = LoveIcons.Plus, contentDescription = "Pick place", tint = colors.textAccent, size = 16.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Geo-Anchored MapLibre + OpenFreeMap with Real Avatar Pin Markers + Labeled POI Place Pins + Tap-to-Pin!
            val defaultFocusLat = if (activeMode == 0) {
                if (partnerLoc.latitude != 0.0) partnerLoc.latitude else myLoc.latitude
            } else {
                visitedPlaces.firstOrNull()?.latitude ?: myLoc.latitude
            }
            val defaultFocusLng = if (activeMode == 0) {
                if (partnerLoc.longitude != 0.0) partnerLoc.longitude else myLoc.longitude
            } else {
                visitedPlaces.firstOrNull()?.longitude ?: myLoc.longitude
            }
            val resolvedFocusLat = focusTarget?.first ?: defaultFocusLat
            val resolvedFocusLng = focusTarget?.second ?: defaultFocusLng

            var reverseGeocodeJob by remember { mutableStateOf<Job?>(null) }

            GeoAnchoredAvatarAndPoiMapCard(
                centerLat = resolvedFocusLat,
                centerLng = resolvedFocusLng,
                myLat = myLoc.latitude,
                myLng = myLoc.longitude,
                myName = profile.myName,
                myAvatarPath = profile.myAvatarPath,
                myFreshness = myFreshness,
                partnerLat = displayPartnerLat,
                partnerLng = displayPartnerLng,
                partnerName = profile.partnerName,
                partnerAvatarPath = profile.partnerAvatarPath,
                partnerFreshness = partnerFreshness,
                profileLoaded = profileLoaded,
                isMapFocused = isMapFocused,
                onToggleMapFocus = {
                    tapFeedback()
                    isMapFocused = !isMapFocused
                    if (!isMapFocused) isTouchingMap = false
                },
                onMapTouchActive = { touching -> isTouchingMap = touching },
                onFocusPerson = { targetLat, targetLng ->
                    if (targetLat != 0.0 || targetLng != 0.0) {
                        tapFeedback()
                        focusTarget = targetLat to targetLng
                        recenterTrigger++
                    }
                },
                places = places,
                draftPin = if (pinnedLat != 0.0 || pinnedLng != 0.0) Triple(pinnedLat, pinnedLng, placeName.ifBlank { "New pin" }) else null,
                isDark = colors.isDark,
                cameraFocusKey = activeMode * 1000 + recenterTrigger,
                onRecenterClick = {
                    focusTarget = null
                    recenterTrigger++
                },
                onMapTapped = { tappedLat, tappedLng ->
                    if (activeMode == 1) {
                        tapFeedback()
                        pinnedLat = tappedLat
                        pinnedLng = tappedLng
                        showAddPlace = true
                        reverseGeocodeJob?.cancel()
                        reverseGeocodeJob = scope.launch {
                            val resolved = repository.placeSearch.reverseGeocode(tappedLat, tappedLng)
                            if (resolved != null) {
                                placeName = resolved.name
                                placeCity = resolved.city
                                placeCountry = resolved.country
                                placeCategory = resolved.category
                            } else if (placeName.isBlank()) {
                                placeName = "Pinned memory"
                            }
                            repository.showTopToast("Dropped pin at ${placeName.ifBlank { "spot" }}")
                        }
                    }
                },
            )

            if (activeMode == 0) {
                LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${profile.partnerName} · ${partnerLoc.placeLabel}",
                                style = LoveTheme.type.title2,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = "${partnerLoc.activityLabel} · ±${partnerLoc.accuracyMeters.toInt()}m · Updated $partnerFreshness",
                                style = LoveTheme.type.caption2,
                                color = colors.textSecondary,
                            )
                        }
                        LoveStatusPill(
                            label = "${partnerLoc.batteryPercent}%",
                            iconRes = if (partnerLoc.isCharging) LoveIcons.BatteryCharging else LoveIcons.BatteryHigh,
                            tone = if (partnerLoc.batteryPercent > 20) colors.success else colors.warning,
                        )
                    }

                    Spacer(modifier = Modifier.height(LoveSpacing.Space100))

                    Text(
                        text = if (partnerLoc.latitude == 0.0 && partnerLoc.longitude == 0.0) {
                            "Coordinates hidden while paused"
                        } else {
                            String.format("%.5f, %.5f", partnerLoc.latitude, partnerLoc.longitude)
                        },
                        style = LoveTheme.type.monoBody,
                        color = colors.textSecondary,
                    )

                    if (isPaused) {
                        Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                        LoveStatusPill(
                            label = "GPS paused · ${GpsPausePolicy.formatRemainingCountdown(profile.pauseResumeAtEpochMs, nowMs)}",
                            iconRes = LoveIcons.Clock,
                            tone = colors.warning,
                        )
                    } else if (!hasFineLocation) {
                        Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                        LoveButton(
                            text = "Enable live GPS on this phone",
                            leadingIcon = LoveIcons.NavigationArrow,
                            variant = LoveButtonVariant.Primary,
                            onClick = {
                                locationPermLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION,
                                    ),
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !hasBgLocation) {
                        Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                        LoveButton(
                            text = "Allow background GPS (when locked)",
                            leadingIcon = LoveIcons.Compass,
                            variant = LoveButtonVariant.Secondary,
                            onClick = { bgLocationPermLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Spacer(modifier = Modifier.height(LoveSpacing.Space200))

                    Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
                        LoveButton(
                            text = "Live 2s watch",
                            leadingIcon = LoveIcons.NavigationArrow,
                            onClick = {
                                repository.requestLiveWatchBoost()
                                val hasPerm = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasPerm) {
                                    val i = Intent(context, LocationTrackingService::class.java).apply {
                                        action = LocationTrackingService.ACTION_BOOST_LIVE_WATCH
                                    }
                                    runCatching { ContextCompat.startForegroundService(context, i) }
                                } else {
                                    locationPermLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION,
                                        ),
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )

                        LoveButton(
                            text = if (isPaused) "Resume GPS" else "Pause GPS",
                            leadingIcon = if (isPaused) LoveIcons.Eye else LoveIcons.Gift,
                            variant = LoveButtonVariant.Secondary,
                            onClick = {
                                scope.launch {
                                    repository.toggleSurprisePause(paused = !isPaused)
                                    nowMs = System.currentTimeMillis()
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "GPS tracking mode",
                        style = LoveTheme.type.caption5,
                        color = colors.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(LoveSpacing.Space50))
                    LoveSegmentedControl(
                        options = listOf(
                            Triple(false, "Normal · Accurate", null),
                            Triple(true, "Precise · Smooth Live", null),
                        ),
                        selected = profile.preciseTrackingEnabled,
                        onSelect = { enabled ->
                            scope.launch { repository.setPreciseTrackingEnabled(enabled) }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Pause timer (auto-resumes · default ${GpsPausePreset.fromMinutes(profile.defaultPauseMinutes).label})",
                        style = LoveTheme.type.caption5,
                        color = colors.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(LoveSpacing.Space50))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                    ) {
                        GpsPausePreset.entries.forEach { preset ->
                            val isDefault = profile.defaultPauseMinutes == preset.minutes
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 42.dp)
                                    .clip(RoundedCornerShape(LoveRadius.Full))
                                    .background(if (isDefault) colors.surfaceAccentSubtle else colors.surfaceSecondary)
                                    .border(
                                        1.dp,
                                        if (isDefault) colors.borderAction else colors.borderPrimary,
                                        RoundedCornerShape(LoveRadius.Full),
                                    )
                                    .clickable {
                                        tapFeedback()
                                        scope.launch {
                                            repository.toggleSurprisePause(paused = true, durationMinutes = preset.minutes)
                                            nowMs = System.currentTimeMillis()
                                        }
                                    }
                                    .padding(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space50),
                            ) {
                                Text(
                                    text = preset.label,
                                    style = LoveTheme.type.caption4,
                                    color = if (isDefault) colors.textAccent else colors.textSecondary,
                                )
                            }
                        }
                    }
                }

                // Arrived Safely Geofences Manager
                LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LoveIcon(iconRes = LoveIcons.House, contentDescription = null, tint = colors.success, size = 20.dp)
                        Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                        Text(text = "Arrived safely spots", style = LoveTheme.type.title3, color = colors.textPrimary)
                    }
                    Spacer(modifier = Modifier.height(LoveSpacing.Space50))
                    Text(
                        text = "Softly alerts ${profile.partnerName} when you arrive within 150m of a saved place.",
                        style = LoveTheme.type.body6,
                        color = colors.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(LoveSpacing.Space100))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        OutlinedTextField(
                            value = newFenceName,
                            onValueChange = { newFenceName = it },
                            placeholder = { Text("Place name (e.g. Home, Work)") },
                            singleLine = true,
                            colors = solidFieldColors,
                            shape = RoundedCornerShape(LoveRadius.R16),
                            modifier = Modifier.weight(1f),
                        )
                        LoveButton(
                            text = "Save",
                            leadingIcon = LoveIcons.Plus,
                            enabled = newFenceName.isNotBlank(),
                            onClick = {
                                scope.launch {
                                    val saved = repository.saveGeofence(newFenceName, myLoc.latitude, myLoc.longitude)
                                    if (saved) {
                                        repository.showTopToast("Saved '${newFenceName.trim()}'")
                                        newFenceName = ""
                                    } else {
                                        repository.showTopToast("Waiting for GPS fix", isError = true)
                                    }
                                }
                            },
                        )
                    }

                    if (savedGeofences.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                        savedGeofences.forEach { fence ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = LoveSpacing.Space50),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = fence.name, style = LoveTheme.type.title4, color = colors.textPrimary)
                                    Text(
                                        text = String.format("%.4f, %.4f · %dm radius", fence.latitude, fence.longitude, fence.radiusMeters.toInt()),
                                        style = LoveTheme.type.monoCaption,
                                        color = colors.textSecondary,
                                    )
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = LoveSpacing.MinTouchTarget, minHeight = LoveSpacing.MinTouchTarget)
                                        .clip(RoundedCornerShape(LoveRadius.R12))
                                        .clickable { tapFeedback(); pendingDeleteFenceId = fence.id },
                                ) {
                                    LoveIcon(iconRes = LoveIcons.Trash, contentDescription = "Remove spot", tint = colors.iconSubtle, size = 18.dp)
                                }
                            }
                        }
                    }
                }
            } else {
                // Couple Passport Stats
                LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        PassportStat(value = "${visitedPlaces.size}", label = "Places")
                        PassportStat(value = "$uniqueCities", label = "Cities")
                        PassportStat(value = "$uniqueCountries", label = "Countries")
                        PassportStat(value = "${wishlistPlaces.size}", label = "Wishlist")
                    }
                }

                LoveButton(
                    text = if (showAddPlace) "Close pin form" else "Pin a place (or tap map above)",
                    leadingIcon = LoveIcons.Plus,
                    variant = LoveButtonVariant.Primary,
                    onClick = { showAddPlace = !showAddPlace },
                    modifier = Modifier.fillMaxWidth(),
                )

                if (showAddPlace) {
                    LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth()) {
                        Text(text = "New place pin", style = LoveTheme.type.title3, color = colors.textPrimary)
                        Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                        OutlinedTextField(
                            value = placeName,
                            onValueChange = { placeName = it },
                            label = { Text("Place name") },
                            singleLine = true,
                            colors = solidFieldColors,
                            shape = RoundedCornerShape(LoveRadius.R16),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                        Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75)) {
                            OutlinedTextField(
                                value = placeCity,
                                onValueChange = { placeCity = it },
                                label = { Text("City") },
                                singleLine = true,
                                colors = solidFieldColors,
                                shape = RoundedCornerShape(LoveRadius.R16),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = placeCountry,
                                onValueChange = { placeCountry = it },
                                label = { Text("Country") },
                                singleLine = true,
                                colors = solidFieldColors,
                                shape = RoundedCornerShape(LoveRadius.R16),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                        LoveDatePickerField(
                            label = if (isWishlist) "Target visit date" else "Date visited",
                            dateIso = visitedDateIso,
                            onDateSelected = { visitedDateIso = it },
                        )
                        Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                        OutlinedTextField(
                            value = placeNote,
                            onValueChange = { placeNote = it },
                            label = { Text("Favorite memory there") },
                            colors = solidFieldColors,
                            shape = RoundedCornerShape(LoveRadius.R16),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                        Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75)) {
                            LoveButton(
                                text = if (isWishlist) "Wishlist" else "Visited",
                                variant = LoveButtonVariant.Secondary,
                                onClick = { isWishlist = !isWishlist },
                                modifier = Modifier.weight(1f),
                            )
                            LoveButton(
                                text = "Save pin",
                                leadingIcon = LoveIcons.Check,
                                enabled = placeName.isNotBlank(),
                                onClick = {
                                    val saveLat = if (pinnedLat != 0.0 || pinnedLng != 0.0) pinnedLat else myLoc.latitude
                                    val saveLng = if (pinnedLat != 0.0 || pinnedLng != 0.0) pinnedLng else myLoc.longitude
                                    scope.launch {
                                        repository.addPlace(
                                            name = placeName,
                                            city = placeCity.ifBlank { "Nearby" },
                                            country = placeCountry.ifBlank { "Philippines" },
                                            category = if (isWishlist) "Wishlist" else placeCategory,
                                            lat = saveLat,
                                            lng = saveLng,
                                            visitedDateIso = visitedDateIso,
                                            isWishlist = isWishlist,
                                            rating = 5,
                                            memoryNote = placeNote,
                                        )
                                        repository.showTopToast("Pinned '${placeName.trim()}'")
                                        placeName = ""
                                        placeCity = ""
                                        placeNote = ""
                                        pinnedLat = 0.0
                                        pinnedLng = 0.0
                                        showAddPlace = false
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // Places Status + Category Filter
                val categories = remember(places) {
                    listOf("All") + places.map { it.category.ifBlank { "Date" } }.distinct().sorted()
                }
                val filteredPlaces = remember(places, placesStatusFilter, placesCategoryFilter, searchQuery) {
                    val q = searchQuery.trim().lowercase()
                    places.filter { p ->
                        val statusOk = when (placesStatusFilter) {
                            1 -> !p.isWishlist
                            2 -> p.isWishlist
                            else -> true
                        }
                        val catOk = placesCategoryFilter == "All" || p.category.equals(placesCategoryFilter, ignoreCase = true)
                        val queryOk = q.isBlank() ||
                            p.name.lowercase().contains(q) ||
                            p.city.lowercase().contains(q) ||
                            p.country.lowercase().contains(q)
                        statusOk && catOk && queryOk
                    }
                }

                LoveSegmentedControl(
                    options = listOf(
                        Triple(0, "All (${places.size})", null),
                        Triple(1, "Visited (${visitedPlaces.size})", null),
                        Triple(2, "Wishlist (${wishlistPlaces.size})", null),
                    ),
                    selected = placesStatusFilter,
                    onSelect = { placesStatusFilter = it },
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    categories.forEach { cat ->
                        val selected = placesCategoryFilter == cat
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(LoveRadius.Full))
                                .background(if (selected) colors.surfaceAccentSubtle else colors.surfacePrimary)
                                .border(1.dp, if (selected) colors.borderAction else colors.borderPrimary, RoundedCornerShape(LoveRadius.Full))
                                .clickable { tapFeedback(); placesCategoryFilter = cat }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = cat,
                                style = LoveTheme.type.caption4,
                                color = if (selected) colors.textAccent else colors.textSecondary,
                            )
                        }
                    }
                }

                // Tappable Place Memory Cards (tapping flies map camera right to that pin!)
                if (filteredPlaces.isEmpty()) {
                    LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No places match this filter yet.",
                            style = LoveTheme.type.body6,
                            color = colors.textSecondary,
                        )
                    }
                } else {
                filteredPlaces.forEach { place ->
                    LoveCard(
                        outerRadius = LoveRadius.R24,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            focusTarget = place.latitude to place.longitude
                            recenterTrigger++
                        },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = place.name, style = LoveTheme.type.title3, color = colors.textPrimary)
                                Text(
                                    text = "${place.city}, ${place.country}",
                                    style = LoveTheme.type.caption2,
                                    color = colors.textSecondary,
                                )
                            }
                            Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                            LoveStatusPill(
                                label = if (place.isWishlist) "Wishlist" else place.category,
                                iconRes = LoveIcons.MapPin,
                                tone = if (place.isWishlist) colors.warning else colors.textAccent,
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 38.dp, minHeight = 38.dp)
                                    .clip(RoundedCornerShape(LoveRadius.R12))
                                    .background(colors.surfaceSecondary)
                                    .clickable {
                                        tapFeedback()
                                        pendingDeletePlaceId = place.id
                                    },
                            ) {
                                LoveIcon(
                                    iconRes = LoveIcons.Trash,
                                    contentDescription = "Delete place",
                                    tint = colors.error,
                                    size = 16.dp,
                                )
                            }
                        }
                        if (place.memoryNote.isNotBlank()) {
                            Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                            Text(text = place.memoryNote, style = LoveTheme.type.body6, color = colors.textSecondary)
                        }
                        Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(LoveRadius.R12))
                                .background(colors.surfaceSecondary)
                                .padding(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space50),
                        ) {
                            Text(text = place.visitedDateIso, style = LoveTheme.type.monoCaption, color = colors.textAccent)
                            Text(
                                text = String.format("%.4f, %.4f", place.latitude, place.longitude),
                                style = LoveTheme.type.monoCaption,
                                color = colors.textTertiary,
                            )
                        }
                    }
                }
                }
            }
        }
    }
    val delFence = pendingDeleteFenceId
    if (delFence != null) {
        LoveConfirmDeleteDialog(
            title = "Remove Arrive Safely spot?",
            message = "You will stop getting arrival alerts for this spot.",
            confirmLabel = "Remove",
            onConfirm = {
                pendingDeleteFenceId = null
                scope.launch { repository.removeGeofence(delFence) }
            },
            onDismiss = { pendingDeleteFenceId = null },
        )
    }
    val delPlace = pendingDeletePlaceId
    if (delPlace != null) {
        LoveConfirmDeleteDialog(
            title = "Delete saved place?",
            message = "This memory pin will be removed for both of you.",
            onConfirm = {
                pendingDeletePlaceId = null
                scope.launch { repository.deletePlace(delPlace) }
            },
            onDismiss = { pendingDeletePlaceId = null },
        )
    }
}

@Composable
private fun PassportStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = value, style = LoveTheme.type.monoTitle, color = LoveTheme.colors.textPrimary)
        Text(text = label, style = LoveTheme.type.caption4, color = LoveTheme.colors.textSecondary)
    }
}

/**
 * Geo-Anchored MapLibre + OpenFreeMap Vector Map with:
 *  - REAL circular partner in-app avatar pin markers (`SymbolLayer` custom bitmaps with gold/rose ring + pointer!)
 *  - Rich labeled Place POI pins (`SymbolLayer` teardrop pins + readable labels like Google Maps!)
 *  - Tap anywhere on map to drop a pin & reverse-geocode!
 */
@Composable
private fun GeoAnchoredAvatarAndPoiMapCard(
    centerLat: Double,
    centerLng: Double,
    myLat: Double,
    myLng: Double,
    myName: String,
    myAvatarPath: String,
    myFreshness: String,
    partnerLat: Double,
    partnerLng: Double,
    partnerName: String,
    partnerAvatarPath: String,
    partnerFreshness: String,
    profileLoaded: Boolean,
    isMapFocused: Boolean,
    onToggleMapFocus: () -> Unit,
    onMapTouchActive: (Boolean) -> Unit,
    onFocusPerson: (Double, Double) -> Unit,
    places: List<PlaceMemoryEntity>,
    draftPin: Triple<Double, Double, String>?,
    isDark: Boolean,
    cameraFocusKey: Int,
    onRecenterClick: () -> Unit,
    onMapTapped: (Double, Double) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = LoveTheme.colors
    val latestOnTouchActive by rememberUpdatedState(onMapTouchActive)
    val mapView = remember {
        MapView(context).apply {
            onCreate(null)
            // Immediately disallow parent Compose scroll while touching/dragging the map!
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN,
                    MotionEvent.ACTION_MOVE,
                    MotionEvent.ACTION_POINTER_DOWN -> {
                        view.parent?.requestDisallowInterceptTouchEvent(true)
                        latestOnTouchActive(true)
                    }
                    MotionEvent.ACTION_UP,
                    MotionEvent.ACTION_CANCEL -> {
                        view.parent?.requestDisallowInterceptTouchEvent(false)
                        latestOnTouchActive(false)
                    }
                }
                false
            }
        }
    }
    val styleUrl = if (isDark) {
        "https://tiles.openfreemap.org/styles/dark"
    } else {
        "https://tiles.openfreemap.org/styles/positron"
    }

    // Persistent avatar pin bitmaps + versioned sprite IDs so MapLibre NEVER gets stuck on initial letter fallbacks!
    var myPinBmp by remember { mutableStateOf<Bitmap?>(null) }
    var myPinHasPhoto by remember { mutableStateOf(false) }
    var myPinVersion by remember { mutableIntStateOf(0) }
    var prevMySpriteId by remember { mutableStateOf<String?>(null) }

    var partnerPinBmp by remember { mutableStateOf<Bitmap?>(null) }
    var partnerPinHasPhoto by remember { mutableStateOf(false) }
    var partnerPinVersion by remember { mutableIntStateOf(0) }
    var prevPartnerSpriteId by remember { mutableStateOf<String?>(null) }

    val poiVisitedBmp = remember { buildPoiTeardropPinBitmap(AndroidColor.parseColor("#D98B9A")) }
    val poiWishlistBmp = remember { buildPoiTeardropPinBitmap(AndroidColor.parseColor("#E0B45C")) }

    val myFileMod = remember(myAvatarPath) {
        myAvatarPath.takeIf { it.isNotBlank() && !it.startsWith("content://") }
            ?.let { runCatching { File(it).lastModified() }.getOrDefault(0L) } ?: 0L
    }
    val partnerFileMod = remember(partnerAvatarPath) {
        partnerAvatarPath.takeIf { it.isNotBlank() && !it.startsWith("content://") }
            ?.let { runCatching { File(it).lastModified() }.getOrDefault(0L) } ?: 0L
    }

    LaunchedEffect(profileLoaded, myAvatarPath, myFileMod, myName, myFreshness, isDark) {
        if (!profileLoaded) return@LaunchedEffect
        val (bmp, hasPhoto) = withContext(Dispatchers.IO) {
            buildAvatarPinBitmap(
                context = context,
                avatarPath = myAvatarPath,
                fallbackInitial = myName.take(1).uppercase(),
                displayName = myName.split(" ").firstOrNull().orEmpty().ifBlank { "Me" },
                freshnessLabel = myFreshness,
                ringColor = AndroidColor.parseColor("#E6C9A8"),
                isDark = isDark,
            )
        }
        // Never overwrite an already-loaded real profile photo with a transient letter fallback!
        if (hasPhoto || !myPinHasPhoto) {
            myPinBmp = bmp
            myPinHasPhoto = hasPhoto
            myPinVersion++
        }
    }
    LaunchedEffect(profileLoaded, partnerAvatarPath, partnerFileMod, partnerName, partnerFreshness, isDark) {
        if (!profileLoaded) return@LaunchedEffect
        val (bmp, hasPhoto) = withContext(Dispatchers.IO) {
            buildAvatarPinBitmap(
                context = context,
                avatarPath = partnerAvatarPath,
                fallbackInitial = partnerName.take(1).uppercase(),
                displayName = partnerName.split(" ").firstOrNull().orEmpty().ifBlank { "Partner" },
                freshnessLabel = partnerFreshness,
                ringColor = AndroidColor.parseColor("#D98B9A"),
                isDark = isDark,
            )
        }
        if (hasPhoto || !partnerPinHasPhoto) {
            partnerPinBmp = bmp
            partnerPinHasPhoto = hasPhoto
            partnerPinVersion++
        }
    }

    fun esc(s: String): String = s.replace("\\", "").replace("\"", "'").replace("\n", " ").take(28)

    fun currentMyIconId(): String = "lc_av_me_$myPinVersion"
    fun currentPartnerIconId(): String = "lc_av_partner_$partnerPinVersion"

    fun buildGeoJsonLayers(): Triple<String, String, String> {
        val partnerFeatures = mutableListOf<String>()
        if ((myLat != 0.0 || myLng != 0.0) && myPinBmp != null) {
            val myLabel = if (myFreshness.isNotBlank()) "${esc(myName)}\\n${esc(myFreshness)}" else esc(myName)
            partnerFeatures += """{"type":"Feature","properties":{"icon":"${currentMyIconId()}","title":"$myLabel"},"geometry":{"type":"Point","coordinates":[$myLng,$myLat]}}"""
        }
        if ((partnerLat != 0.0 || partnerLng != 0.0) && partnerPinBmp != null) {
            val partnerLabel = if (partnerFreshness.isNotBlank()) "${esc(partnerName)}\\n${esc(partnerFreshness)}" else esc(partnerName)
            partnerFeatures += """{"type":"Feature","properties":{"icon":"${currentPartnerIconId()}","title":"$partnerLabel"},"geometry":{"type":"Point","coordinates":[$partnerLng,$partnerLat]}}"""
        }
        val peopleJson = """{"type":"FeatureCollection","features":[${partnerFeatures.joinToString(",")}]}"""

        val poiFeatures = mutableListOf<String>()
        places.forEach { p ->
            val icon = if (p.isWishlist) "lc_poi_wish" else "lc_poi_visit"
            poiFeatures += """{"type":"Feature","properties":{"icon":"$icon","title":"${esc(p.name)}"},"geometry":{"type":"Point","coordinates":[${p.longitude},${p.latitude}]}}"""
        }
        if (draftPin != null) {
            poiFeatures += """{"type":"Feature","properties":{"icon":"lc_poi_wish","title":"${esc(draftPin.third)}"},"geometry":{"type":"Point","coordinates":[${draftPin.second},${draftPin.first}]}}"""
        }
        val poiJson = """{"type":"FeatureCollection","features":[${poiFeatures.joinToString(",")}]}"""

        val arcJson = if ((myLat != 0.0 || myLng != 0.0) && (partnerLat != 0.0 || partnerLng != 0.0)) {
            """{"type":"FeatureCollection","features":[{"type":"Feature","properties":{},"geometry":{"type":"LineString","coordinates":[[$myLng,$myLat],[$partnerLng,$partnerLat]]}}]}"""
        } else {
            """{"type":"FeatureCollection","features":[]}"""
        }
        return Triple(peopleJson, poiJson, arcJson)
    }

    fun uploadPinBitmaps(style: Style) {
        myPinBmp?.let { bmp ->
            val id = currentMyIconId()
            val oldId = prevMySpriteId
            if (oldId != null && oldId != id) runCatching { style.removeImage(oldId) }
            runCatching { style.removeImage(id) }
            style.addImage(id, bmp)
            prevMySpriteId = id
        }
        partnerPinBmp?.let { bmp ->
            val id = currentPartnerIconId()
            val oldId = prevPartnerSpriteId
            if (oldId != null && oldId != id) runCatching { style.removeImage(oldId) }
            runCatching { style.removeImage(id) }
            style.addImage(id, bmp)
            prevPartnerSpriteId = id
        }
        style.addImage("lc_poi_visit", poiVisitedBmp)
        style.addImage("lc_poi_wish", poiWishlistBmp)
    }

    fun applyGeoLayers(style: Style) {
        val (peopleJson, poiJson, arcJson) = buildGeoJsonLayers()

        val arcSrc = style.getSourceAs<GeoJsonSource>("lc_arc_src")
        if (arcSrc != null) {
            arcSrc.setGeoJson(arcJson)
        } else {
            style.addSource(GeoJsonSource("lc_arc_src", arcJson))
            style.addLayer(
                LineLayer("lc_arc_layer", "lc_arc_src").withProperties(
                    PropertyFactory.lineColor("#D98B9A"),
                    PropertyFactory.lineWidth(2.4f),
                    PropertyFactory.lineDasharray(arrayOf(2.5f, 2.0f)),
                    PropertyFactory.lineOpacity(0.85f),
                ),
            )
        }

        val poiSrc = style.getSourceAs<GeoJsonSource>("lc_poi_src")
        if (poiSrc != null) {
            poiSrc.setGeoJson(poiJson)
        } else {
            style.addSource(GeoJsonSource("lc_poi_src", poiJson))
            style.addLayer(
                SymbolLayer("lc_poi_layer", "lc_poi_src").withProperties(
                    PropertyFactory.iconImage(Expression.get("icon")),
                    PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.textField(Expression.get("title")),
                    PropertyFactory.textSize(11.5f),
                    PropertyFactory.textOffset(arrayOf(0f, 0.7f)),
                    PropertyFactory.textAnchor(Property.TEXT_ANCHOR_TOP),
                    PropertyFactory.textColor(if (isDark) "#FAF6F5" else "#1E1A1C"),
                    PropertyFactory.textHaloColor(if (isDark) "#161416" else "#FFFFFF"),
                    PropertyFactory.textHaloWidth(1.5f),
                    PropertyFactory.textOptional(true),
                ),
            )
        }

        val peopleSrc = style.getSourceAs<GeoJsonSource>("lc_people_src")
        if (peopleSrc != null) {
            peopleSrc.setGeoJson(peopleJson)
        } else {
            style.addSource(GeoJsonSource("lc_people_src", peopleJson))
            style.addLayer(
                SymbolLayer("lc_people_layer", "lc_people_src").withProperties(
                    PropertyFactory.iconImage(Expression.get("icon")),
                    PropertyFactory.iconAnchor(Property.ICON_ANCHOR_CENTER),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                ),
            )
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        mapView.onStart()
        mapView.onResume()
        onDispose {
            latestOnTouchActive(false)
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    val latestOnMapTapped by rememberUpdatedState(onMapTapped)

    DisposableEffect(mapView) {
        val listener = org.maplibre.android.maps.MapLibreMap.OnMapClickListener { latLng ->
            latestOnMapTapped(latLng.latitude, latLng.longitude)
            true
        }
        var attachedMap: org.maplibre.android.maps.MapLibreMap? = null
        mapView.getMapAsync { map ->
            attachedMap = map
            map.addOnMapClickListener(listener)
        }
        onDispose {
            runCatching { attachedMap?.removeOnMapClickListener(listener) }
        }
    }

    var styleReadyNonce by remember(styleUrl) { mutableIntStateOf(0) }

    LaunchedEffect(mapView, styleUrl) {
        mapView.getMapAsync { map ->
            map.setStyle(styleUrl) { _ ->
                styleReadyNonce++
            }
        }
    }

    // Re-upload sprite atlas + refresh GeoJSON whenever style finishes loading OR either partner's profile picture loads/updates!
    LaunchedEffect(mapView, styleReadyNonce, myPinVersion, partnerPinVersion) {
        if (styleReadyNonce <= 0) return@LaunchedEffect
        mapView.getMapAsync { map ->
            map.style?.let { style ->
                runCatching {
                    uploadPinBitmaps(style)
                    applyGeoLayers(style)
                }
            }
        }
    }

    LaunchedEffect(mapView, styleReadyNonce, myLat, myLng, partnerLat, partnerLng, myFreshness, partnerFreshness, places, draftPin) {
        if (styleReadyNonce <= 0) return@LaunchedEffect
        mapView.getMapAsync { map ->
            map.style?.let { style -> runCatching { applyGeoLayers(style) } }
        }
    }

    LaunchedEffect(mapView, cameraFocusKey) {
        mapView.getMapAsync { map ->
            val target = LatLng(centerLat, centerLng)
            val cam = CameraPosition.Builder().target(target).zoom(13.8).build()
            map.animateCamera(CameraUpdateFactory.newCameraPosition(cam), 500)
        }
    }

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val mapHeight by animateDpAsState(
        targetValue = when {
            isLandscape && isMapFocused -> 340.dp
            isLandscape -> 220.dp
            isMapFocused -> 520.dp
            else -> 296.dp
        },
        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow),
        label = "atlas_map_focus_height",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(mapHeight)
            .clip(RoundedCornerShape(LoveRadius.R24))
            .border(
                width = if (isMapFocused) 2.dp else 1.dp,
                color = if (isMapFocused) colors.actionPrimary else colors.borderPrimary,
                shape = RoundedCornerShape(LoveRadius.R24),
            ),
    ) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())

        // Top-Left: Map Focus Lock Toggle (expands & freezes page scroll for effortless map exploration!)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(LoveSpacing.Space75)
                .defaultMinSize(minHeight = 38.dp)
                .clip(RoundedCornerShape(LoveRadius.Full))
                .background(if (isMapFocused) colors.actionPrimary else colors.surfacePrimary.copy(alpha = 0.92f))
                .border(
                    1.dp,
                    if (isMapFocused) colors.actionPrimary else colors.borderPrimary,
                    RoundedCornerShape(LoveRadius.Full),
                )
                .clickable { onToggleMapFocus() }
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            LoveIcon(
                iconRes = if (isMapFocused) LoveIcons.Check else LoveIcons.Compass,
                contentDescription = if (isMapFocused) "Done exploring map" else "Focus map",
                tint = if (isMapFocused) colors.textOnAction else colors.textAccent,
                size = 15.dp,
            )
            Text(
                text = if (isMapFocused) "Focused · Done" else "Focus map",
                style = LoveTheme.type.caption4,
                color = if (isMapFocused) colors.textOnAction else colors.textPrimary,
            )
        }

        // Top-Right: Recenter Compass Button
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(LoveSpacing.Space75)
                .defaultMinSize(minWidth = LoveSpacing.MinTouchTarget, minHeight = LoveSpacing.MinTouchTarget)
                .clip(RoundedCornerShape(LoveRadius.R16))
                .background(colors.surfacePrimary.copy(alpha = 0.92f))
                .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R16))
                .clickable { onRecenterClick() },
        ) {
            LoveIcon(iconRes = LoveIcons.Compass, contentDescription = "Recenter map", tint = colors.textAccent, size = 18.dp)
        }

        // Bottom-Left: Quick Partner / Me Jump Pills when Map is Focused
        if (isMapFocused) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = LoveSpacing.Space100, bottom = 36.dp),
            ) {
                if (partnerLat != 0.0 || partnerLng != 0.0) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(LoveRadius.Full))
                            .background(colors.surfacePrimary.copy(alpha = 0.92f))
                            .border(1.dp, colors.actionPrimary.copy(alpha = 0.7f), RoundedCornerShape(LoveRadius.Full))
                            .clickable { onFocusPerson(partnerLat, partnerLng) }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = partnerName.split(" ").firstOrNull().orEmpty().ifBlank { "Partner" },
                            style = LoveTheme.type.caption5,
                            color = colors.textPrimary,
                        )
                    }
                }
                if (myLat != 0.0 || myLng != 0.0) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(LoveRadius.Full))
                            .background(colors.surfacePrimary.copy(alpha = 0.92f))
                            .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.Full))
                            .clickable { onFocusPerson(myLat, myLng) }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = "Me",
                            style = LoveTheme.type.caption5,
                            color = colors.textPrimary,
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(LoveSpacing.Space75)
                .clip(RoundedCornerShape(LoveRadius.Full))
                .background(colors.surfacePrimary.copy(alpha = 0.85f))
                .padding(horizontal = LoveSpacing.Space75, vertical = LoveSpacing.Space25),
        ) {
            Text(text = "OpenFreeMap", style = LoveTheme.type.caption5, color = colors.textSecondary)
        }
    }
}

/**
 * Renders each partner's real in-app profile avatar photo into a crisp circular map pin with pointer tail
 * AND a high-contrast Name + live freshness pill ("Just now", "5m ago", etc.) directly underneath.
 * Self-contained bitmap avoids MapLibre remote glyph font mismatches across OpenFreeMap styles.
 */
private fun buildAvatarPinBitmap(
    context: android.content.Context,
    avatarPath: String,
    fallbackInitial: String,
    displayName: String,
    freshnessLabel: String,
    ringColor: Int,
    isDark: Boolean,
): Pair<Bitmap, Boolean> {
    val avatarSize = 112
    val tailH = 16
    val pillTop = avatarSize + tailH + 4
    val pillH = 68
    val totalH = pillTop + pillH + 4
    val totalW = 248

    val out = Bitmap.createBitmap(totalW, totalH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val cx = totalW / 2f
    val cy = avatarSize / 2f + 2f
    val outerR = avatarSize / 2f - 4f

    // Bottom pointer triangle
    val tailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ringColor }
    val tail = Path().apply {
        moveTo(cx - 14f, avatarSize - 10f)
        lineTo(cx + 14f, avatarSize - 10f)
        lineTo(cx, (avatarSize + tailH).toFloat())
        close()
    }
    canvas.drawPath(tail, tailPaint)

    // Outer colored ring
    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ringColor }
    canvas.drawCircle(cx, cy, outerR, ringPaint)

    // Inner dark surface backing
    val innerR = outerR - 7f
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.parseColor("#1D191B") }
    canvas.drawCircle(cx, cy, innerR, bgPaint)

    val loaded: Bitmap? = avatarPath.takeIf { it.isNotBlank() }?.let { path ->
        runCatching {
            if (path.startsWith("content://")) {
                context.contentResolver.openInputStream(Uri.parse(path))?.use { BitmapFactory.decodeStream(it) }
            } else {
                val f = File(path)
                if (f.exists() && f.length() > 0L) BitmapFactory.decodeFile(path) else null
            }
        }.getOrNull()
    }
    val hasPhoto = if (loaded != null) {
        val diam = (innerR * 2f).toInt().coerceAtLeast(1)
        val circleBmp = Bitmap.createBitmap(diam, diam, Bitmap.Config.ARGB_8888)
        val cc = Canvas(circleBmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        cc.drawCircle(diam / 2f, diam / 2f, diam / 2f, p)
        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        val minSide = minOf(loaded.width, loaded.height)
        val srcRect = Rect(
            (loaded.width - minSide) / 2,
            (loaded.height - minSide) / 2,
            (loaded.width + minSide) / 2,
            (loaded.height + minSide) / 2,
        )
        cc.drawBitmap(loaded, srcRect, RectF(0f, 0f, diam.toFloat(), diam.toFloat()), p)
        loaded.recycle()
        canvas.drawBitmap(circleBmp, cx - innerR, cy - innerR, null)
        circleBmp.recycle()
        true
    } else {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            textSize = 42f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val fm = textPaint.fontMetrics
        val baseline = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(fallbackInitial.ifBlank { "❤" }, cx, baseline, textPaint)
        false
    }

    // Crisp Rounded Name + Last-Refreshed Pill directly below avatar pin!
    val cleanName = displayName.trim().take(14).ifBlank { "Partner" }
    val cleanFresh = freshnessLabel.trim().take(16).ifBlank { "Offline" }
    val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isDark) AndroidColor.parseColor("#FAF6F5") else AndroidColor.parseColor("#1D191B")
        textSize = 25f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val isJustNow = cleanFresh.equals("Just now", ignoreCase = true)
    val freshPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = when {
            isJustNow -> AndroidColor.parseColor("#4ADE80")
            isDark -> AndroidColor.parseColor("#E6B8C2")
            else -> AndroidColor.parseColor("#7A4F5B")
        }
        textSize = 21f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
    }
    val measuredW = maxOf(namePaint.measureText(cleanName), freshPaint.measureText(cleanFresh))
    val pillW = (measuredW + 40f).coerceIn(116f, (totalW - 8).toFloat())
    val pillRect = RectF(cx - pillW / 2f, pillTop.toFloat(), cx + pillW / 2f, (pillTop + pillH).toFloat())

    val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isDark) AndroidColor.parseColor("#EB181517") else AndroidColor.parseColor("#F5FFFFFF")
    }
    val pillBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
        color = ringColor
    }
    canvas.drawRoundRect(pillRect, 20f, 20f, pillBgPaint)
    canvas.drawRoundRect(pillRect, 20f, 20f, pillBorderPaint)
    canvas.drawText(cleanName, cx, pillTop + 29f, namePaint)
    canvas.drawText(cleanFresh, cx, pillTop + 56f, freshPaint)

    return out to hasPhoto
}

/**
 * Crisp Google-Maps-style teardrop POI pin bitmap for visited & wishlist places.
 */
private fun buildPoiTeardropPinBitmap(pinColor: Int): Bitmap {
    val w = 72
    val h = 92
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = w / 2f
    val cy = 32f
    val r = 24f

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.WHITE }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pinColor }
    val tail = Path().apply {
        moveTo(cx - r * 0.78f, cy + r * 0.55f)
        lineTo(cx + r * 0.78f, cy + r * 0.55f)
        lineTo(cx, h - 4f)
        close()
    }
    canvas.drawPath(tail, borderPaint)
    canvas.drawCircle(cx, cy, r + 3f, borderPaint)

    val innerTail = Path().apply {
        moveTo(cx - r * 0.68f, cy + r * 0.5f)
        lineTo(cx + r * 0.68f, cy + r * 0.5f)
        lineTo(cx, h - 9f)
        close()
    }
    canvas.drawPath(innerTail, fillPaint)
    canvas.drawCircle(cx, cy, r, fillPaint)
    canvas.drawCircle(cx, cy, 8.5f, borderPaint)
    return bmp
}
