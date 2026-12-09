package com.loveconnect.core.common.model

import kotlinx.serialization.Serializable

@Serializable
enum class PokePattern(
    val id: String,
    val label: String,
    val subtitle: String,
    val timingsMs: LongArray,
    val amplitudes: IntArray,
) {
    GENTLE_TAP(
        id = "gentle_tap",
        label = "Gentle tap",
        subtitle = "Soft double knock",
        timingsMs = longArrayOf(0, 45, 70, 55),
        amplitudes = intArrayOf(0, 120, 0, 150),
    ),
    HEARTBEAT(
        id = "heartbeat",
        label = "Heartbeat",
        subtitle = "Warm lub dub pulse",
        timingsMs = longArrayOf(0, 75, 90, 110, 260, 75, 90, 110),
        amplitudes = intArrayOf(0, 175, 0, 220, 0, 175, 0, 220),
    ),
    WARM_SQUEEZE(
        id = "warm_squeeze",
        label = "Warm squeeze",
        subtitle = "Long steady hold",
        timingsMs = longArrayOf(0, 120, 40, 240, 60, 120),
        amplitudes = intArrayOf(0, 110, 145, 210, 150, 90),
    ),
    THINKING_OF_YOU(
        id = "thinking_of_you",
        label = "Thinking of you",
        subtitle = "Light triple flutter",
        timingsMs = longArrayOf(0, 35, 65, 35, 65, 50),
        amplitudes = intArrayOf(0, 100, 0, 130, 0, 160),
    ),
    CHECK_CHAT(
        id = "check_chat",
        label = "Check chat",
        subtitle = "Quick brisk ping",
        timingsMs = longArrayOf(0, 50, 55, 50, 55, 90),
        amplitudes = intArrayOf(0, 180, 0, 180, 0, 230),
    ),
    URGENT_REACH(
        id = "urgent_reach",
        label = "Reach me now",
        subtitle = "Priority attention pulse",
        timingsMs = longArrayOf(0, 180, 100, 180, 100, 240),
        amplitudes = intArrayOf(0, 240, 0, 240, 0, 255),
    ),
}

@Serializable
enum class VaultScope {
    SHARED,
    PRIVATE_MINE,
    FOR_PARTNER,
}

@Serializable
enum class HealthSharingLevel {
    FULL,
    HINTS_ONLY,
    PRIVATE,
}

@Serializable
enum class FlowLevel(val label: String) {
    NONE("None"),
    SPOTTING("Spotting"),
    LIGHT("Light"),
    MEDIUM("Medium"),
    HEAVY("Heavy"),
}

@Serializable
enum class ProtectionMethod(val label: String, val shortLabel: String) {
    NONE("Unprotected", "None"),
    CONDOM("Condom", "Condom"),
    PILL("Birth control pill", "Pill"),
    OTHER("Other protection", "Other"),
}

@Serializable
data class IntimacySession(
    val id: String,
    val timestampEpochMs: Long,
    val protection: ProtectionMethod = ProtectionMethod.NONE,
    val note: String = "",
)

@Serializable
enum class PillPackType(val label: String, val shortLabel: String, val activeDays: Int, val breakDays: Int) {
    PACK_21_7("21 active / 7 break", "21/7", 21, 7),
    PACK_24_4("24 active / 4 placebo", "24/4", 24, 4),
    PACK_28_CONTINUOUS("28 day continuous", "28-day", 28, 0),
    CUSTOM_DAILY("Daily custom med", "Daily", 30, 0),
}

@Serializable
enum class LocationMode(val label: String) {
    AMBIENT("Ambient battery saver"),
    MOVING("On the move"),
    LIVE_WATCH("Live precision"),
    PAUSED_SURPRISE("Paused for a surprise"),
}

@Serializable
data class LocationTelemetry(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val speedMps: Float,
    val bearingDeg: Float,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val placeLabel: String,
    val activityLabel: String,
    val mode: LocationMode,
    val updatedAtEpochMs: Long,
)

@Serializable
enum class QuoteVoice(val label: String, val promptStyle: String) {
    WARM_GROUNDED("Warm and grounded", "intimate, natural, everyday tenderness, specific sensory detail"),
    PLAYFUL_FLIRTY("Playful and teasing", "lighthearted, witty, affectionate banter between partners"),
    POETIC_LITERARY("Quietly poetic", "spare literary imagery inspired by classic letters, zero modern cliches"),
    ENCOURAGING("Gentle encouragement", "calm supportive note for a busy or tiring day"),
    ANNIVERSARY("Milestone reflection", "gratitude for shared time and ordinary moments together"),
}

@Serializable
enum class ThemePresetId(val displayName: String, val seedHex: String, val isDark: Boolean) {
    WARM_PARCHMENT("Warm parchment", "#B85A4A", false),
    MIDNIGHT_VELVET("Midnight velvet", "#C97A82", true),
    MATCHA_LINEN("Matcha and linen", "#4D6B53", false),
    CANDLELIT_ESPRESSO("Candlelit espresso", "#C68B49", true),
    CUSTOM_STUDIO("Custom studio", "#8C5E83", true),
}

@Serializable
enum class SurfaceSlot(val label: String) {
    GLOBAL("Global canvas"),
    HOME("Us dashboard"),
    CHAT("Chat wallpaper"),
    ATLAS("Atlas backdrop"),
    SPACE("Space hub"),
}

@Serializable
data class SurfaceWallpaperConfig(
    val vaultItemId: String? = null,
    val localUri: String? = null,
    val blurDp: Float = 8f,
    val scrimOpacity: Float = 0.52f,
)

@Serializable
data class CustomThemeSpec(
    val presetId: ThemePresetId = ThemePresetId.MIDNIGHT_VELVET,
    val primarySeedHex: String = "#C97A82",
    val secondarySeedHex: String = "#8B6F5C",
    val isDark: Boolean = true,
    val darkSurfaceBaseHex: String = "#181818",
    val syncedWithPartner: Boolean = true,
    val updatedByUid: String = "",
    val updatedAtEpochMs: Long = 0L,
    val wallpapers: Map<SurfaceSlot, SurfaceWallpaperConfig> = emptyMap(),
)

@Serializable
enum class SfxSoundPack(val label: String) {
    SOFT_CHIMES("Soft chimes"),
    WARM_KALIMBA("Warm kalimba"),
    MUSIC_BOX("Music box"),
    PLAYFUL_POP("Playful pop"),
    SILENT("Silent"),
}

@Serializable
enum class PhotoFilterPreset(val id: String, val label: String) {
    NORMAL("normal", "Natural"),
    HEART_BOKEH("heart_bokeh", "Heart Bokeh"),
    RETRO_VHS("retro_vhs", "Retro VHS"),
    POLAROID("polaroid", "Polaroid"),
    KODAK_35MM("kodak_35mm", "35mm Film"),
    SOFT_DREAMY("soft_dreamy", "Dreamy Glow"),
    STARBURST("starburst", "Starburst"),
    COMIC_SKETCH("comic_sketch", "Sketch"),
    ROSY_GLOW("rosy_glow", "Rosy Glow"),
    GOLDEN_HOUR("golden_hour", "Golden"),
    WARM_FILM("warm_film", "Warm Film"),
    VINTAGE_BW("vintage_bw", "Noir B&W"),
    COOL_NIGHT("cool_night", "Moonlit"),
}
