package com.loveconnect.app.feature.theme_studio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.loveconnect.app.data.LoveRepository
import com.loveconnect.core.common.model.CustomThemeSpec
import com.loveconnect.core.common.model.SurfaceSlot
import com.loveconnect.core.common.model.SurfaceWallpaperConfig
import com.loveconnect.core.common.model.ThemePresetId
import com.loveconnect.core.designsystem.components.LoveBackgroundCanvas
import com.loveconnect.core.designsystem.components.LoveButton
import com.loveconnect.core.designsystem.components.LoveButtonVariant
import com.loveconnect.core.designsystem.components.LoveCard
import com.loveconnect.core.designsystem.components.LoveConfirmDeleteDialog
import com.loveconnect.core.designsystem.components.LoveIcon
import com.loveconnect.core.designsystem.components.LoveStatusPill
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.theme.OklchColor
import com.loveconnect.core.designsystem.theme.OklchThemeCompiler
import com.loveconnect.core.designsystem.theme.ReadabilityBadge
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing
import kotlinx.coroutines.launch

/**
 * Custom Theme Studio:
 *  - Pick ANY color via OKLCH Hue/Chroma sliders or direct Hex input
 *  - Pick ANY background image per surface (Global, Us, Chat, Atlas, Space) with Blur & Scrim sliders
 *  - Live WCAG 2.2 AA contrast ratio verification so custom styling NEVER breaks readability!
 */
@Composable
fun ThemeStudioScreen(
    repository: LoveRepository,
    embedded: Boolean = false,
    isEditing: Boolean = true,
    draftSpec: CustomThemeSpec? = null,
    onDraftSpecChange: ((CustomThemeSpec) -> Unit)? = null,
    onWallpaperStaged: ((blobId: String) -> Unit)? = null,
    onBack: () -> Unit = {},
) {
    val colors = LoveTheme.colors
    val scope = rememberCoroutineScope()
    val currentSpec by repository.themeSpecFlow.collectAsStateWithLifecycle(initialValue = CustomThemeSpec())
    val activeSpec = draftSpec ?: currentSpec

    fun applySpec(next: CustomThemeSpec) {
        if (onDraftSpecChange != null) {
            onDraftSpecChange(next)
        } else {
            scope.launch { repository.saveTheme(next) }
        }
    }

    val initialOklch = remember(activeSpec.primarySeedHex) {
        OklchThemeCompiler.srgbToOklch(OklchThemeCompiler.parseHexOrDefault(activeSpec.primarySeedHex, Color(0xFFC97A82)))
    }
    var hueDeg by remember { mutableFloatStateOf(initialOklch.hDeg.toFloat()) }
    var chroma by remember { mutableFloatStateOf(initialOklch.c.toFloat().coerceIn(0.03f, 0.16f)) }
    var hexInput by remember { mutableStateOf(activeSpec.primarySeedHex) }
    LaunchedEffect(activeSpec.primarySeedHex, isEditing) {
        if (!isEditing) {
            val o = OklchThemeCompiler.srgbToOklch(OklchThemeCompiler.parseHexOrDefault(activeSpec.primarySeedHex, Color(0xFFC97A82)))
            hueDeg = o.hDeg.toFloat()
            chroma = o.c.toFloat().coerceIn(0.03f, 0.16f)
            hexInput = activeSpec.primarySeedHex
        }
    }
    var selectedSlot by remember { mutableStateOf(SurfaceSlot.GLOBAL) }
    var confirmRemoveWallpaper by remember { mutableStateOf(false) }

    val activeWallpaper = activeSpec.wallpapers[selectedSlot] ?: SurfaceWallpaperConfig()
    val readability = OklchThemeCompiler.evaluateWallpaperReadability(activeWallpaper.scrimOpacity)

    val wallpaperPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null && isEditing) {
            scope.launch {
                if (onDraftSpecChange != null) {
                    repository.stageWallpaperFromUri(selectedSlot, uri)
                        .onSuccess { staged ->
                            val next = activeSpec.wallpapers.toMutableMap()
                            val prev = next[selectedSlot] ?: SurfaceWallpaperConfig()
                            next[selectedSlot] = prev.copy(vaultItemId = staged.vaultItemId, localUri = staged.localUri)
                            onDraftSpecChange(activeSpec.copy(wallpapers = next))
                            staged.vaultItemId?.let { onWallpaperStaged?.invoke(it) }
                            repository.showTopToast("Wallpaper staged. Tap Save to apply.")
                        }
                        .onFailure { repository.showTopToast("Could not load wallpaper", isError = true) }
                } else {
                    repository.saveWallpaperFromUri(selectedSlot, uri)
                        .onFailure { repository.showTopToast("Could not update wallpaper", isError = true) }
                }
            }
        }
    }

    val contentColumn: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (embedded) Modifier
                    else Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = LoveSpacing.Space200)
                        .padding(top = LoveSpacing.Space200, bottom = 104.dp),
                ),
            verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space200),
        ) {
            if (!embedded) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .defaultMinSize(minWidth = LoveSpacing.MinTouchTarget, minHeight = LoveSpacing.MinTouchTarget)
                            .clip(RoundedCornerShape(LoveRadius.R12))
                            .background(colors.surfacePrimary)
                            .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R12))
                            .clickable { onBack() },
                    ) {
                        LoveIcon(iconRes = LoveIcons.ArrowLeft, contentDescription = "Back")
                    }
                    Spacer(modifier = Modifier.width(LoveSpacing.Space100))
                    Text(text = "Theme studio", style = LoveTheme.type.heading5, color = colors.textPrimary)
                }
                LoveStatusPill(
                    label = if (activeSpec.syncedWithPartner) "Synced" else "Personal",
                    iconRes = LoveIcons.Users,
                    tone = if (activeSpec.syncedWithPartner) colors.success else colors.textSecondary,
                )
            }
            }

            // 1. Curated Anti-Slop Presets
            LoveCard(modifier = Modifier.fillMaxWidth()) {
                Text(text = "Editorial presets", style = LoveTheme.type.title2, color = colors.textPrimary)
                Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    ThemePresetId.entries.forEach { preset ->
                        val active = activeSpec.presetId == preset
                        val swatch = OklchThemeCompiler.parseHexOrDefault(preset.seedHex, Color(0xFFC97A82))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .graphicsLayer { alpha = if (isEditing) 1f else 0.72f }
                                .clip(RoundedCornerShape(LoveRadius.R12))
                                .background(if (active) colors.surfaceAccentSubtle else colors.surfaceSecondary)
                                .border(
                                    1.dp,
                                    if (active) colors.borderAction else colors.borderPrimary,
                                    RoundedCornerShape(LoveRadius.R12),
                                )
                                .clickable(enabled = isEditing) {
                                    val base = OklchThemeCompiler.presetSpec(preset)
                                    val next = base.copy(wallpapers = activeSpec.wallpapers, syncedWithPartner = activeSpec.syncedWithPartner)
                                    val o = OklchThemeCompiler.srgbToOklch(OklchThemeCompiler.parseHexOrDefault(next.primarySeedHex, Color(0xFFC97A82)))
                                    hueDeg = o.hDeg.toFloat()
                                    chroma = o.c.toFloat().coerceIn(0.03f, 0.16f)
                                    hexInput = next.primarySeedHex
                                    applySpec(next)
                                }
                                .padding(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space100),
                        ) {
                            Box(Modifier.size(16.dp).clip(CircleShape).background(swatch))
                            Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                            Text(text = preset.displayName, style = LoveTheme.type.body5, color = colors.textPrimary)
                        }
                    }
                }
            }

            // 2. Arbitrary Color Compiler (Any Hue, Any Hex + Mode + Dark Base Surface)
            LoveCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = "Any custom color", style = LoveTheme.type.title2, color = colors.textPrimary)
                    LoveButton(
                        text = if (activeSpec.isDark) "Dark mode" else "Light mode",
                        leadingIcon = if (activeSpec.isDark) LoveIcons.Moon else LoveIcons.Sun,
                        variant = LoveButtonVariant.Secondary,
                        enabled = isEditing,
                        onClick = { applySpec(activeSpec.copy(isDark = !activeSpec.isDark)) },
                    )
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space100))

                Text(text = "Hue (${hueDeg.toInt()}°)", style = LoveTheme.type.monoCaption, color = colors.textSecondary)
                Slider(
                    value = hueDeg,
                    enabled = isEditing,
                    onValueChange = { newHue ->
                        hueDeg = newHue
                        val hex = OklchThemeCompiler.colorToHex(OklchThemeCompiler.oklchToColor(OklchColor(0.62, chroma.toDouble(), newHue.toDouble())))
                        hexInput = hex
                        applySpec(activeSpec.copy(presetId = ThemePresetId.CUSTOM_STUDIO, primarySeedHex = hex))
                    },
                    valueRange = 0f..360f,
                )

                Text(text = "Color richness (OKLCH chroma)", style = LoveTheme.type.monoCaption, color = colors.textSecondary)
                Slider(
                    value = chroma,
                    enabled = isEditing,
                    onValueChange = { newChroma ->
                        chroma = newChroma
                        val hex = OklchThemeCompiler.colorToHex(OklchThemeCompiler.oklchToColor(OklchColor(0.62, newChroma.toDouble(), hueDeg.toDouble())))
                        hexInput = hex
                        applySpec(activeSpec.copy(presetId = ThemePresetId.CUSTOM_STUDIO, primarySeedHex = hex))
                    },
                    valueRange = 0.02f..0.16f,
                )

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75)) {
                    OutlinedTextField(
                        value = hexInput,
                        enabled = isEditing,
                        onValueChange = { hexInput = it.uppercase().take(7) },
                        label = { Text("Exact hex (#RRGGBB)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    LoveButton(
                        text = "Apply",
                        enabled = isEditing,
                        onClick = {
                            if (hexInput.matches(Regex("^#[0-9A-F]{6}$"))) {
                                applySpec(activeSpec.copy(presetId = ThemePresetId.CUSTOM_STUDIO, primarySeedHex = hexInput))
                            }
                        },
                    )
                }

                if (activeSpec.isDark) {
                    Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                    Text(text = "Dark canvas tone", style = LoveTheme.type.caption4, color = colors.textSecondary)
                    Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                    Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75)) {
                        OklchThemeCompiler.ALLOWED_DARK_BASES.forEach { baseHex ->
                            val selected = activeSpec.darkSurfaceBaseHex.equals(baseHex, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .graphicsLayer { alpha = if (isEditing) 1f else 0.72f }
                                    .clip(RoundedCornerShape(LoveRadius.R8))
                                    .background(OklchThemeCompiler.parseHexOrDefault(baseHex, Color(0xFF181818)))
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) colors.borderAction else colors.borderPrimary,
                                        shape = RoundedCornerShape(LoveRadius.R8),
                                    )
                                    .clickable(enabled = isEditing) {
                                        applySpec(activeSpec.copy(darkSurfaceBaseHex = baseHex))
                                    },
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                Text(
                    text = "Text readability is automatically balanced for every color you pick.",
                    style = LoveTheme.type.caption5,
                    color = colors.textSecondary,
                )
            }

            // 3. Per-Surface Custom Background Image Studio + HCI Readability Shield
            LoveCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = "Background image studio", style = LoveTheme.type.title2, color = colors.textPrimary)
                    LoveStatusPill(
                        label = readability.label,
                        iconRes = LoveIcons.ShieldCheck,
                        tone = when (readability) {
                            ReadabilityBadge.AAA_CRISP -> colors.success
                            ReadabilityBadge.AA_CLEAR -> colors.textAccent
                            ReadabilityBadge.LOW_CONTRAST -> colors.warning
                        },
                    )
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space100))

                // Surface selector
                Row(
                    horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    SurfaceSlot.entries.forEach { slot ->
                        val active = slot == selectedSlot
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(LoveRadius.Full))
                                .background(if (active) colors.surfaceAccentSubtle else colors.surfaceSecondary)
                                .border(1.dp, if (active) colors.borderAction else colors.borderPrimary, RoundedCornerShape(LoveRadius.Full))
                                .clickable { selectedSlot = slot }
                                .padding(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space50),
                        ) {
                            Text(
                                text = slot.label,
                                style = LoveTheme.type.caption4,
                                color = if (active) colors.textAccent else colors.textSecondary,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space100))

                Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
                    LoveButton(
                        text = "Pick background photo",
                        leadingIcon = LoveIcons.Images,
                        enabled = isEditing,
                        onClick = {
                            wallpaperPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.weight(1f),
                    )
                    if (activeWallpaper.localUri != null) {
                        LoveButton(
                            text = "Remove",
                            variant = LoveButtonVariant.Secondary,
                            enabled = isEditing,
                            onClick = { confirmRemoveWallpaper = true },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                Text(text = "Photo blur: ${activeWallpaper.blurDp.toInt()} dp", style = LoveTheme.type.monoCaption, color = colors.textSecondary)
                Slider(
                    value = activeWallpaper.blurDp,
                    enabled = isEditing,
                    onValueChange = { blur ->
                        val next = activeSpec.wallpapers.toMutableMap()
                        next[selectedSlot] = activeWallpaper.copy(blurDp = blur)
                        applySpec(activeSpec.copy(wallpapers = next))
                    },
                    valueRange = 0f..24f,
                )

                Text(text = "Readability scrim: ${(activeWallpaper.scrimOpacity * 100).toInt()}%", style = LoveTheme.type.monoCaption, color = colors.textSecondary)
                Slider(
                    value = activeWallpaper.scrimOpacity,
                    enabled = isEditing,
                    onValueChange = { scrim ->
                        val next = activeSpec.wallpapers.toMutableMap()
                        next[selectedSlot] = activeWallpaper.copy(scrimOpacity = scrim)
                        applySpec(activeSpec.copy(wallpapers = next))
                    },
                    valueRange = 0.45f..0.90f,
                )
            }

            // 4. Sync with Partner Toggle
            LoveCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "Sync theme with partner", style = LoveTheme.type.title3, color = colors.textPrimary)
                        Text(
                            text = if (activeSpec.syncedWithPartner) "Both phones share this color & wallpaper" else "Personal aesthetic on your phone only",
                            style = LoveTheme.type.caption5,
                            color = colors.textSecondary,
                        )
                    }
                    LoveButton(
                        text = if (activeSpec.syncedWithPartner) "Synced" else "Sync both",
                        variant = if (activeSpec.syncedWithPartner) LoveButtonVariant.Primary else LoveButtonVariant.Secondary,
                        enabled = isEditing,
                        onClick = {
                            applySpec(activeSpec.copy(syncedWithPartner = !activeSpec.syncedWithPartner))
                        },
                    )
                }
            }
        }
    }
    if (embedded) {
        contentColumn()
    } else {
        LoveBackgroundCanvas(slot = selectedSlot) {
            contentColumn()
        }
    }
    if (confirmRemoveWallpaper) {
        LoveConfirmDeleteDialog(
            title = "Remove wallpaper?",
            message = "This will clear the custom wallpaper for ${selectedSlot.label}.",
            confirmLabel = "Remove",
            onConfirm = {
                confirmRemoveWallpaper = false
                val next = activeSpec.wallpapers.toMutableMap()
                next.remove(selectedSlot)
                applySpec(activeSpec.copy(wallpapers = next))
            },
            onDismiss = { confirmRemoveWallpaper = false },
        )
    }
}
