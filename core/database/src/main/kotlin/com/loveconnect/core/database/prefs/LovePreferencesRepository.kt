package com.loveconnect.core.database.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.loveconnect.core.common.model.CustomThemeSpec
import com.loveconnect.core.common.model.HealthSharingLevel
import com.loveconnect.core.common.model.LocationMode
import com.loveconnect.core.common.model.SfxSoundPack
import com.loveconnect.core.common.time.MonthEndPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val Context.lovePrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "love_connect_prefs")

data class CoupleProfilePrefs(
    val myName: String = "You",
    val partnerName: String = "Partner",
    val coupleId: String = "",
    val partnerUid: String = "",
    val isPaired: Boolean = false,
    val relationshipStartIso: String = "2025-02-14",
    val monthEndPolicy: MonthEndPolicy = MonthEndPolicy.LAST_DAY_OF_MONTH,
    val myMood: String = "Thinking of you",
    val partnerMood: String = "On my way home",
    val locationMode: LocationMode = LocationMode.AMBIENT,
    val healthSharingLevel: HealthSharingLevel = HealthSharingLevel.FULL,
    val vaultBiometricLock: Boolean = true,
    val flagSecureVault: Boolean = true,
    val quietHoursEnabled: Boolean = false,
    val discreetLockscreenNotifs: Boolean = false,
    val pushRelayBaseUrl: String = "",
    val safetySealWords: String = "amber · harbor · velvet · cedar · lantern · meadow",
    val defaultPauseMinutes: Int = 60,
    val pauseResumeAtEpochMs: Long = 0L,
    val myAvatarPath: String = "",
    val partnerAvatarPath: String = "",
    val paperGrainEnabled: Boolean = true,
    val savedGeofencesJson: String = "[]",
    val lastArrivedFenceId: String = "",
    val soundEffectsEnabled: Boolean = true,
    val dailyQuestionStreak: Int = 1,
    val dailyQuestionStateJson: String = "",
    val loveCouponsJson: String = "",
    val latestMomentPath: String = "",
    val driveConnected: Boolean = false,
    val driveSharedFolderId: String = "",
    val partnerGoogleEmail: String = "",
    val notifPrompted: Boolean = false,
    val shreddedViewOnceIdsCsv: String = "",
    val hapticsEnabled: Boolean = true,
    val sfxPack: SfxSoundPack = SfxSoundPack.SOFT_CHIMES,
    val callRingtoneUri: String = "",
    val notificationSoundUri: String = "",
    val showBloomCompanion: Boolean = true,
    val bloomPoints: Int = 12,
    val widgetPhotoPath: String = "",
    val widgetPhotoCaption: String = "",
    val widgetPhotoSender: String = "",
    val widgetPhotoUpdatedAtMs: Long = 0L,
    val widgetPhotoBlobId: String = "",
    val myAvatarBlobId: String = "",
    val partnerAvatarBlobId: String = "",
    val partnerMoodUpdatedAtMs: Long = 0L,
    val use24HourTime: Boolean = false,
    val lastReadChatEpochMs: Long = 0L,
    val chatStreakJson: String = "",
    val couplePetJson: String = "",
    val showPetCompanion: Boolean = true,
    val screenTapEffectsEnabled: Boolean = true,
    val myBirthdayIso: String = "",
    val partnerBirthdayIso: String = "",
    val customReactionEmojisCsv: String = "",
    val pinnedMessageIdsCsv: String = "",
    val legacyBirthdayEventsCleaned: Boolean = false,
    val dailyQuestionHistoryJson: String = "",
    val dateWheelConfigJson: String = "",
    val preciseTrackingEnabled: Boolean = false,
    val placesSeededOnce: Boolean = false,
    val suppressOvulationOnPills: Boolean = true,
    val lastCloudBackupEpochMs: Long = 0L,
    val dailyAutoBackupEnabled: Boolean = true,
    val backupWifiOnly: Boolean = false,
    val gardenStyle: String = "VECTOR",
    val gardenThemeId: String = "theme_01_storybook_pond",
    val widget4x2Style: String = "VELVET_BANNER",
    val widgetShowDays: Boolean = true,
    val widgetShowMonthsary: Boolean = true,
    val widgetShowMood: Boolean = true,
    val widgetShowStreak: Boolean = true,
    val widgetShowQuickActions: Boolean = true,
    val widgetAccentHex: String = "",
    val googleCalendarConnected: Boolean = false,
    val lastGoogleCalendarSyncMs: Long = 0L,
    val googleCalendarEventsJson: String = "[]",
    val callNoiseCancellationLevel: Int = 2,
    val callVoiceClarityEnabled: Boolean = true,
    val callVoiceClarityBoost: Int = 60,
    val callHdVideoEnabled: Boolean = true,
    val callAutoFadeUi: Boolean = true,
)

class LovePreferencesRepository(
    private val context: Context,
    private val defaultPushRelayUrl: String = "",
) {

    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val THEME_JSON = stringPreferencesKey("theme_spec_json")
        val MY_NAME = stringPreferencesKey("my_name")
        val PARTNER_NAME = stringPreferencesKey("partner_name")
        val COUPLE_ID = stringPreferencesKey("couple_id")
        val PARTNER_UID = stringPreferencesKey("partner_uid")
        val IS_PAIRED = booleanPreferencesKey("is_paired")
        val START_DATE_ISO = stringPreferencesKey("relationship_start_iso")
        val MONTH_END_POLICY = stringPreferencesKey("month_end_policy")
        val MY_MOOD = stringPreferencesKey("my_mood")
        val PARTNER_MOOD = stringPreferencesKey("partner_mood")
        val LOCATION_MODE = stringPreferencesKey("location_mode")
        val HEALTH_SHARING = stringPreferencesKey("health_sharing")
        val VAULT_BIOMETRIC = booleanPreferencesKey("vault_biometric")
        val FLAG_SECURE_VAULT = booleanPreferencesKey("flag_secure_vault")
        val QUIET_HOURS = booleanPreferencesKey("quiet_hours")
        val DISCREET_NOTIFS = booleanPreferencesKey("discreet_notifs")
        val NOTIF_V46_RICH_DEFAULT_SET = booleanPreferencesKey("notif_v46_rich_default_set")
        val PUSH_RELAY_URL = stringPreferencesKey("push_relay_url")
        val SAFETY_SEAL = stringPreferencesKey("safety_seal")
        val DEFAULT_PAUSE_MIN = intPreferencesKey("default_pause_minutes")
        val PAUSE_RESUME_AT = longPreferencesKey("pause_resume_at_epoch_ms")
        val MY_AVATAR_PATH = stringPreferencesKey("my_avatar_path")
        val PARTNER_AVATAR_PATH = stringPreferencesKey("partner_avatar_path")
        val PAPER_GRAIN = booleanPreferencesKey("paper_grain_enabled")
        val SAVED_GEOFENCES = stringPreferencesKey("saved_geofences_json")
        val LAST_ARRIVED_FENCE_ID = stringPreferencesKey("last_arrived_fence_id")
        val SOUND_EFFECTS = booleanPreferencesKey("sound_effects_enabled")
        val DAILY_Q_STREAK = intPreferencesKey("daily_question_streak")
        val DAILY_Q_STATE = stringPreferencesKey("daily_question_state_json")
        val LOVE_COUPONS = stringPreferencesKey("love_coupons_json")
        val LATEST_MOMENT_PATH = stringPreferencesKey("latest_moment_path")
        val DRIVE_CONNECTED = booleanPreferencesKey("drive_connected")
        val DRIVE_SHARED_FOLDER_ID = stringPreferencesKey("drive_shared_folder_id")
        val PARTNER_GOOGLE_EMAIL = stringPreferencesKey("partner_google_email")
        val NOTIF_PROMPTED = booleanPreferencesKey("notif_prompted")
        val SHREDDED_VIEW_ONCE_IDS = stringPreferencesKey("shredded_view_once_ids_csv")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val SFX_PACK = stringPreferencesKey("sfx_pack")
        val CALL_RINGTONE_URI = stringPreferencesKey("call_ringtone_uri")
        val NOTIF_SOUND_URI = stringPreferencesKey("notification_sound_uri")
        val SHOW_BLOOM = booleanPreferencesKey("show_bloom_companion")
        val BLOOM_POINTS = intPreferencesKey("bloom_points")
        val WIDGET_PHOTO_PATH = stringPreferencesKey("widget_photo_path")
        val WIDGET_PHOTO_CAPTION = stringPreferencesKey("widget_photo_caption")
        val WIDGET_PHOTO_SENDER = stringPreferencesKey("widget_photo_sender")
        val WIDGET_PHOTO_UPDATED_AT = longPreferencesKey("widget_photo_updated_at")
        val WIDGET_PHOTO_BLOB_ID = stringPreferencesKey("widget_photo_blob_id")
        val MY_AVATAR_BLOB_ID = stringPreferencesKey("my_avatar_blob_id")
        val PARTNER_AVATAR_BLOB_ID = stringPreferencesKey("partner_avatar_blob_id")
        val PARTNER_MOOD_UPDATED_AT = longPreferencesKey("partner_mood_updated_at")
        val USE_24_HOUR_TIME = booleanPreferencesKey("use_24_hour_time")
        val LAST_READ_CHAT_MS = longPreferencesKey("last_read_chat_epoch_ms")
        val CHAT_STREAK_JSON = stringPreferencesKey("chat_streak_json")
        val COUPLE_PET_JSON = stringPreferencesKey("couple_pet_json")
        val SHOW_PET_COMPANION = booleanPreferencesKey("show_pet_companion")
        val SCREEN_TAP_EFFECTS = booleanPreferencesKey("screen_tap_effects_enabled")
        val MY_BIRTHDAY_ISO = stringPreferencesKey("my_birthday_iso")
        val PARTNER_BIRTHDAY_ISO = stringPreferencesKey("partner_birthday_iso")
        val CUSTOM_REACTION_EMOJIS = stringPreferencesKey("custom_reaction_emojis_csv")
        val PINNED_MESSAGE_IDS = stringPreferencesKey("pinned_message_ids_csv")
        val LEGACY_BDAYS_CLEANED = booleanPreferencesKey("legacy_birthday_events_cleaned")
        val DAILY_Q_HISTORY = stringPreferencesKey("daily_question_history_json")
        val DATE_WHEEL_CONFIG = stringPreferencesKey("date_wheel_config_json")
        val PRECISE_TRACKING = booleanPreferencesKey("precise_tracking_enabled")
        val PLACES_SEEDED_ONCE = booleanPreferencesKey("places_seeded_once")
        val SUPPRESS_OVULATION_PILLS = booleanPreferencesKey("suppress_ovulation_on_pills")
        val LAST_CLOUD_BACKUP_MS = longPreferencesKey("last_cloud_backup_epoch_ms")
        val DAILY_AUTO_BACKUP = booleanPreferencesKey("daily_auto_backup_enabled")
        val BACKUP_WIFI_ONLY = booleanPreferencesKey("backup_wifi_only")
        val GARDEN_STYLE = stringPreferencesKey("garden_style")
        val GARDEN_THEME_ID = stringPreferencesKey("garden_theme_id")
        val WIDGET_4X2_STYLE = stringPreferencesKey("widget_4x2_style")
        val WIDGET_SHOW_DAYS = booleanPreferencesKey("widget_show_days")
        val WIDGET_SHOW_MONTHSARY = booleanPreferencesKey("widget_show_monthsary")
        val WIDGET_SHOW_MOOD = booleanPreferencesKey("widget_show_mood")
        val WIDGET_SHOW_STREAK = booleanPreferencesKey("widget_show_streak")
        val WIDGET_SHOW_QUICK_ACTIONS = booleanPreferencesKey("widget_show_quick_actions")
        val WIDGET_ACCENT_HEX = stringPreferencesKey("widget_accent_hex")
        val GCAL_CONNECTED = booleanPreferencesKey("gcal_connected")
        val GCAL_LAST_SYNC_MS = longPreferencesKey("gcal_last_sync_ms")
        val GCAL_EVENTS_JSON = stringPreferencesKey("gcal_events_json")
        val CALL_NC_LEVEL = intPreferencesKey("call_nc_level")
        val CALL_CLARITY_ENABLED = booleanPreferencesKey("call_clarity_enabled")
        val CALL_CLARITY_BOOST = intPreferencesKey("call_clarity_boost")
        val CALL_HD_VIDEO = booleanPreferencesKey("call_hd_video")
        val CALL_AUTO_FADE_UI = booleanPreferencesKey("call_auto_fade_ui")
    }

    val themeSpecFlow: Flow<CustomThemeSpec> = context.lovePrefsDataStore.data.map { prefs ->
        val raw = prefs[Keys.THEME_JSON]
        if (raw.isNullOrBlank()) {
            CustomThemeSpec()
        } else {
            runCatching { json.decodeFromString(CustomThemeSpec.serializer(), raw) }
                .getOrDefault(CustomThemeSpec())
        }
    }

    val profileFlow: Flow<CoupleProfilePrefs> = context.lovePrefsDataStore.data.map { prefs ->
        CoupleProfilePrefs(
            myName = prefs[Keys.MY_NAME] ?: "You",
            partnerName = prefs[Keys.PARTNER_NAME] ?: "Partner",
            coupleId = prefs[Keys.COUPLE_ID] ?: "",
            partnerUid = prefs[Keys.PARTNER_UID] ?: "",
            isPaired = prefs[Keys.IS_PAIRED] ?: false,
            relationshipStartIso = prefs[Keys.START_DATE_ISO] ?: "2025-02-14",
            monthEndPolicy = runCatching {
                MonthEndPolicy.valueOf(prefs[Keys.MONTH_END_POLICY] ?: MonthEndPolicy.LAST_DAY_OF_MONTH.name)
            }.getOrDefault(MonthEndPolicy.LAST_DAY_OF_MONTH),
            myMood = prefs[Keys.MY_MOOD] ?: "Thinking of you",
            partnerMood = prefs[Keys.PARTNER_MOOD] ?: "On my way home",
            locationMode = runCatching {
                LocationMode.valueOf(prefs[Keys.LOCATION_MODE] ?: LocationMode.AMBIENT.name)
            }.getOrDefault(LocationMode.AMBIENT),
            healthSharingLevel = runCatching {
                HealthSharingLevel.valueOf(prefs[Keys.HEALTH_SHARING] ?: HealthSharingLevel.FULL.name)
            }.getOrDefault(HealthSharingLevel.FULL),
            vaultBiometricLock = prefs[Keys.VAULT_BIOMETRIC] ?: true,
            flagSecureVault = prefs[Keys.FLAG_SECURE_VAULT] ?: true,
            quietHoursEnabled = prefs[Keys.QUIET_HOURS] ?: false,
            discreetLockscreenNotifs = if (prefs[Keys.NOTIF_V46_RICH_DEFAULT_SET] == true) {
                prefs[Keys.DISCREET_NOTIFS] ?: false
            } else {
                false
            },
            pushRelayBaseUrl = prefs[Keys.PUSH_RELAY_URL]?.takeIf { it.isNotBlank() } ?: defaultPushRelayUrl,
            safetySealWords = prefs[Keys.SAFETY_SEAL] ?: "amber · harbor · velvet · cedar · lantern · meadow",
            defaultPauseMinutes = prefs[Keys.DEFAULT_PAUSE_MIN] ?: 60,
            pauseResumeAtEpochMs = prefs[Keys.PAUSE_RESUME_AT] ?: 0L,
            myAvatarPath = prefs[Keys.MY_AVATAR_PATH] ?: "",
            partnerAvatarPath = prefs[Keys.PARTNER_AVATAR_PATH] ?: "",
            paperGrainEnabled = prefs[Keys.PAPER_GRAIN] ?: true,
            savedGeofencesJson = prefs[Keys.SAVED_GEOFENCES] ?: "[]",
            lastArrivedFenceId = prefs[Keys.LAST_ARRIVED_FENCE_ID] ?: "",
            soundEffectsEnabled = prefs[Keys.SOUND_EFFECTS] ?: true,
            dailyQuestionStreak = prefs[Keys.DAILY_Q_STREAK] ?: 1,
            dailyQuestionStateJson = prefs[Keys.DAILY_Q_STATE] ?: "",
            loveCouponsJson = prefs[Keys.LOVE_COUPONS] ?: "",
            latestMomentPath = prefs[Keys.LATEST_MOMENT_PATH] ?: "",
            driveConnected = prefs[Keys.DRIVE_CONNECTED] ?: false,
            driveSharedFolderId = prefs[Keys.DRIVE_SHARED_FOLDER_ID] ?: "",
            partnerGoogleEmail = prefs[Keys.PARTNER_GOOGLE_EMAIL] ?: "",
            notifPrompted = prefs[Keys.NOTIF_PROMPTED] ?: false,
            shreddedViewOnceIdsCsv = prefs[Keys.SHREDDED_VIEW_ONCE_IDS] ?: "",
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            sfxPack = runCatching {
                SfxSoundPack.valueOf(prefs[Keys.SFX_PACK] ?: SfxSoundPack.SOFT_CHIMES.name)
            }.getOrDefault(SfxSoundPack.SOFT_CHIMES),
            callRingtoneUri = prefs[Keys.CALL_RINGTONE_URI] ?: "",
            notificationSoundUri = prefs[Keys.NOTIF_SOUND_URI] ?: "",
            showBloomCompanion = prefs[Keys.SHOW_BLOOM] ?: true,
            bloomPoints = prefs[Keys.BLOOM_POINTS] ?: 12,
            widgetPhotoPath = prefs[Keys.WIDGET_PHOTO_PATH] ?: "",
            widgetPhotoCaption = prefs[Keys.WIDGET_PHOTO_CAPTION] ?: "",
            widgetPhotoSender = prefs[Keys.WIDGET_PHOTO_SENDER] ?: "",
            widgetPhotoUpdatedAtMs = prefs[Keys.WIDGET_PHOTO_UPDATED_AT] ?: 0L,
            widgetPhotoBlobId = prefs[Keys.WIDGET_PHOTO_BLOB_ID] ?: "",
            myAvatarBlobId = prefs[Keys.MY_AVATAR_BLOB_ID] ?: "",
            partnerAvatarBlobId = prefs[Keys.PARTNER_AVATAR_BLOB_ID] ?: "",
            partnerMoodUpdatedAtMs = prefs[Keys.PARTNER_MOOD_UPDATED_AT] ?: 0L,
            use24HourTime = prefs[Keys.USE_24_HOUR_TIME] ?: false,
            lastReadChatEpochMs = prefs[Keys.LAST_READ_CHAT_MS] ?: 0L,
            chatStreakJson = prefs[Keys.CHAT_STREAK_JSON] ?: "",
            couplePetJson = prefs[Keys.COUPLE_PET_JSON] ?: "",
            showPetCompanion = prefs[Keys.SHOW_PET_COMPANION] ?: true,
            screenTapEffectsEnabled = prefs[Keys.SCREEN_TAP_EFFECTS] ?: true,
            myBirthdayIso = prefs[Keys.MY_BIRTHDAY_ISO] ?: "",
            partnerBirthdayIso = prefs[Keys.PARTNER_BIRTHDAY_ISO] ?: "",
            customReactionEmojisCsv = prefs[Keys.CUSTOM_REACTION_EMOJIS] ?: "",
            pinnedMessageIdsCsv = prefs[Keys.PINNED_MESSAGE_IDS] ?: "",
            legacyBirthdayEventsCleaned = prefs[Keys.LEGACY_BDAYS_CLEANED] ?: false,
            dailyQuestionHistoryJson = prefs[Keys.DAILY_Q_HISTORY] ?: "",
            dateWheelConfigJson = prefs[Keys.DATE_WHEEL_CONFIG] ?: "",
            preciseTrackingEnabled = prefs[Keys.PRECISE_TRACKING] ?: false,
            placesSeededOnce = prefs[Keys.PLACES_SEEDED_ONCE] ?: false,
            suppressOvulationOnPills = prefs[Keys.SUPPRESS_OVULATION_PILLS] ?: true,
            lastCloudBackupEpochMs = prefs[Keys.LAST_CLOUD_BACKUP_MS] ?: 0L,
            dailyAutoBackupEnabled = prefs[Keys.DAILY_AUTO_BACKUP] ?: true,
            backupWifiOnly = prefs[Keys.BACKUP_WIFI_ONLY] ?: false,
            gardenStyle = prefs[Keys.GARDEN_STYLE] ?: "VECTOR",
            gardenThemeId = prefs[Keys.GARDEN_THEME_ID] ?: "theme_01_storybook_pond",
            widget4x2Style = prefs[Keys.WIDGET_4X2_STYLE] ?: "VELVET_BANNER",
            widgetShowDays = prefs[Keys.WIDGET_SHOW_DAYS] ?: true,
            widgetShowMonthsary = prefs[Keys.WIDGET_SHOW_MONTHSARY] ?: true,
            widgetShowMood = prefs[Keys.WIDGET_SHOW_MOOD] ?: true,
            widgetShowStreak = prefs[Keys.WIDGET_SHOW_STREAK] ?: true,
            widgetShowQuickActions = prefs[Keys.WIDGET_SHOW_QUICK_ACTIONS] ?: true,
            widgetAccentHex = prefs[Keys.WIDGET_ACCENT_HEX] ?: "",
            googleCalendarConnected = prefs[Keys.GCAL_CONNECTED] ?: false,
            lastGoogleCalendarSyncMs = prefs[Keys.GCAL_LAST_SYNC_MS] ?: 0L,
            googleCalendarEventsJson = prefs[Keys.GCAL_EVENTS_JSON] ?: "[]",
            callNoiseCancellationLevel = prefs[Keys.CALL_NC_LEVEL] ?: 2,
            callVoiceClarityEnabled = prefs[Keys.CALL_CLARITY_ENABLED] ?: true,
            callVoiceClarityBoost = prefs[Keys.CALL_CLARITY_BOOST] ?: 60,
            callHdVideoEnabled = prefs[Keys.CALL_HD_VIDEO] ?: true,
            callAutoFadeUi = prefs[Keys.CALL_AUTO_FADE_UI] ?: true,
        )
    }

    suspend fun saveTheme(spec: CustomThemeSpec) {
        context.lovePrefsDataStore.edit { prefs ->
            prefs[Keys.THEME_JSON] = json.encodeToString(CustomThemeSpec.serializer(), spec)
        }
    }

    suspend fun updateProfile(transform: (CoupleProfilePrefs) -> CoupleProfilePrefs) {
        context.lovePrefsDataStore.edit { prefs ->
            val current = CoupleProfilePrefs(
                myName = prefs[Keys.MY_NAME] ?: "You",
                partnerName = prefs[Keys.PARTNER_NAME] ?: "Partner",
                coupleId = prefs[Keys.COUPLE_ID] ?: "",
                partnerUid = prefs[Keys.PARTNER_UID] ?: "",
                isPaired = prefs[Keys.IS_PAIRED] ?: false,
                relationshipStartIso = prefs[Keys.START_DATE_ISO] ?: "2025-02-14",
                monthEndPolicy = runCatching {
                    MonthEndPolicy.valueOf(prefs[Keys.MONTH_END_POLICY] ?: MonthEndPolicy.LAST_DAY_OF_MONTH.name)
                }.getOrDefault(MonthEndPolicy.LAST_DAY_OF_MONTH),
                myMood = prefs[Keys.MY_MOOD] ?: "Thinking of you",
                partnerMood = prefs[Keys.PARTNER_MOOD] ?: "On my way home",
                locationMode = runCatching {
                    LocationMode.valueOf(prefs[Keys.LOCATION_MODE] ?: LocationMode.AMBIENT.name)
                }.getOrDefault(LocationMode.AMBIENT),
                healthSharingLevel = runCatching {
                    HealthSharingLevel.valueOf(prefs[Keys.HEALTH_SHARING] ?: HealthSharingLevel.FULL.name)
                }.getOrDefault(HealthSharingLevel.FULL),
                vaultBiometricLock = prefs[Keys.VAULT_BIOMETRIC] ?: true,
                flagSecureVault = prefs[Keys.FLAG_SECURE_VAULT] ?: true,
                quietHoursEnabled = prefs[Keys.QUIET_HOURS] ?: false,
                discreetLockscreenNotifs = if (prefs[Keys.NOTIF_V46_RICH_DEFAULT_SET] == true) {
                    prefs[Keys.DISCREET_NOTIFS] ?: false
                } else {
                    false
                },
                pushRelayBaseUrl = prefs[Keys.PUSH_RELAY_URL]?.takeIf { it.isNotBlank() } ?: defaultPushRelayUrl,
                safetySealWords = prefs[Keys.SAFETY_SEAL] ?: "amber · harbor · velvet · cedar · lantern · meadow",
                defaultPauseMinutes = prefs[Keys.DEFAULT_PAUSE_MIN] ?: 60,
                pauseResumeAtEpochMs = prefs[Keys.PAUSE_RESUME_AT] ?: 0L,
                myAvatarPath = prefs[Keys.MY_AVATAR_PATH] ?: "",
                partnerAvatarPath = prefs[Keys.PARTNER_AVATAR_PATH] ?: "",
                paperGrainEnabled = prefs[Keys.PAPER_GRAIN] ?: true,
                savedGeofencesJson = prefs[Keys.SAVED_GEOFENCES] ?: "[]",
                lastArrivedFenceId = prefs[Keys.LAST_ARRIVED_FENCE_ID] ?: "",
                soundEffectsEnabled = prefs[Keys.SOUND_EFFECTS] ?: true,
                dailyQuestionStreak = prefs[Keys.DAILY_Q_STREAK] ?: 1,
                dailyQuestionStateJson = prefs[Keys.DAILY_Q_STATE] ?: "",
                loveCouponsJson = prefs[Keys.LOVE_COUPONS] ?: "",
                latestMomentPath = prefs[Keys.LATEST_MOMENT_PATH] ?: "",
                driveConnected = prefs[Keys.DRIVE_CONNECTED] ?: false,
                driveSharedFolderId = prefs[Keys.DRIVE_SHARED_FOLDER_ID] ?: "",
                partnerGoogleEmail = prefs[Keys.PARTNER_GOOGLE_EMAIL] ?: "",
                notifPrompted = prefs[Keys.NOTIF_PROMPTED] ?: false,
                shreddedViewOnceIdsCsv = prefs[Keys.SHREDDED_VIEW_ONCE_IDS] ?: "",
                hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
                sfxPack = runCatching {
                    SfxSoundPack.valueOf(prefs[Keys.SFX_PACK] ?: SfxSoundPack.SOFT_CHIMES.name)
                }.getOrDefault(SfxSoundPack.SOFT_CHIMES),
                callRingtoneUri = prefs[Keys.CALL_RINGTONE_URI] ?: "",
                notificationSoundUri = prefs[Keys.NOTIF_SOUND_URI] ?: "",
                showBloomCompanion = prefs[Keys.SHOW_BLOOM] ?: true,
                bloomPoints = prefs[Keys.BLOOM_POINTS] ?: 12,
                widgetPhotoPath = prefs[Keys.WIDGET_PHOTO_PATH] ?: "",
                widgetPhotoCaption = prefs[Keys.WIDGET_PHOTO_CAPTION] ?: "",
                widgetPhotoSender = prefs[Keys.WIDGET_PHOTO_SENDER] ?: "",
                widgetPhotoUpdatedAtMs = prefs[Keys.WIDGET_PHOTO_UPDATED_AT] ?: 0L,
                widgetPhotoBlobId = prefs[Keys.WIDGET_PHOTO_BLOB_ID] ?: "",
                myAvatarBlobId = prefs[Keys.MY_AVATAR_BLOB_ID] ?: "",
                partnerAvatarBlobId = prefs[Keys.PARTNER_AVATAR_BLOB_ID] ?: "",
                partnerMoodUpdatedAtMs = prefs[Keys.PARTNER_MOOD_UPDATED_AT] ?: 0L,
                use24HourTime = prefs[Keys.USE_24_HOUR_TIME] ?: false,
                lastReadChatEpochMs = prefs[Keys.LAST_READ_CHAT_MS] ?: 0L,
                chatStreakJson = prefs[Keys.CHAT_STREAK_JSON] ?: "",
                couplePetJson = prefs[Keys.COUPLE_PET_JSON] ?: "",
                showPetCompanion = prefs[Keys.SHOW_PET_COMPANION] ?: true,
                screenTapEffectsEnabled = prefs[Keys.SCREEN_TAP_EFFECTS] ?: true,
                myBirthdayIso = prefs[Keys.MY_BIRTHDAY_ISO] ?: "",
                partnerBirthdayIso = prefs[Keys.PARTNER_BIRTHDAY_ISO] ?: "",
                customReactionEmojisCsv = prefs[Keys.CUSTOM_REACTION_EMOJIS] ?: "",
                pinnedMessageIdsCsv = prefs[Keys.PINNED_MESSAGE_IDS] ?: "",
                legacyBirthdayEventsCleaned = prefs[Keys.LEGACY_BDAYS_CLEANED] ?: false,
                dailyQuestionHistoryJson = prefs[Keys.DAILY_Q_HISTORY] ?: "",
                dateWheelConfigJson = prefs[Keys.DATE_WHEEL_CONFIG] ?: "",
                preciseTrackingEnabled = prefs[Keys.PRECISE_TRACKING] ?: false,
                placesSeededOnce = prefs[Keys.PLACES_SEEDED_ONCE] ?: false,
                suppressOvulationOnPills = prefs[Keys.SUPPRESS_OVULATION_PILLS] ?: true,
                lastCloudBackupEpochMs = prefs[Keys.LAST_CLOUD_BACKUP_MS] ?: 0L,
                dailyAutoBackupEnabled = prefs[Keys.DAILY_AUTO_BACKUP] ?: true,
                backupWifiOnly = prefs[Keys.BACKUP_WIFI_ONLY] ?: false,
                gardenStyle = prefs[Keys.GARDEN_STYLE] ?: "VECTOR",
                gardenThemeId = prefs[Keys.GARDEN_THEME_ID] ?: "theme_01_storybook_pond",
                widget4x2Style = prefs[Keys.WIDGET_4X2_STYLE] ?: "VELVET_BANNER",
                widgetShowDays = prefs[Keys.WIDGET_SHOW_DAYS] ?: true,
                widgetShowMonthsary = prefs[Keys.WIDGET_SHOW_MONTHSARY] ?: true,
                widgetShowMood = prefs[Keys.WIDGET_SHOW_MOOD] ?: true,
                widgetShowStreak = prefs[Keys.WIDGET_SHOW_STREAK] ?: true,
                widgetShowQuickActions = prefs[Keys.WIDGET_SHOW_QUICK_ACTIONS] ?: true,
                widgetAccentHex = prefs[Keys.WIDGET_ACCENT_HEX] ?: "",
                googleCalendarConnected = prefs[Keys.GCAL_CONNECTED] ?: false,
                lastGoogleCalendarSyncMs = prefs[Keys.GCAL_LAST_SYNC_MS] ?: 0L,
                googleCalendarEventsJson = prefs[Keys.GCAL_EVENTS_JSON] ?: "[]",
                callNoiseCancellationLevel = prefs[Keys.CALL_NC_LEVEL] ?: 2,
                callVoiceClarityEnabled = prefs[Keys.CALL_CLARITY_ENABLED] ?: true,
                callVoiceClarityBoost = prefs[Keys.CALL_CLARITY_BOOST] ?: 60,
                callHdVideoEnabled = prefs[Keys.CALL_HD_VIDEO] ?: true,
                callAutoFadeUi = prefs[Keys.CALL_AUTO_FADE_UI] ?: true,
            )
            val updated = transform(current)
            prefs[Keys.MY_NAME] = updated.myName
            prefs[Keys.PARTNER_NAME] = updated.partnerName
            prefs[Keys.COUPLE_ID] = updated.coupleId
            prefs[Keys.PARTNER_UID] = updated.partnerUid
            prefs[Keys.IS_PAIRED] = updated.isPaired
            prefs[Keys.START_DATE_ISO] = updated.relationshipStartIso
            prefs[Keys.MONTH_END_POLICY] = updated.monthEndPolicy.name
            prefs[Keys.MY_MOOD] = updated.myMood
            prefs[Keys.PARTNER_MOOD] = updated.partnerMood
            prefs[Keys.LOCATION_MODE] = updated.locationMode.name
            prefs[Keys.HEALTH_SHARING] = updated.healthSharingLevel.name
            prefs[Keys.VAULT_BIOMETRIC] = updated.vaultBiometricLock
            prefs[Keys.FLAG_SECURE_VAULT] = updated.flagSecureVault
            prefs[Keys.QUIET_HOURS] = updated.quietHoursEnabled
            prefs[Keys.DISCREET_NOTIFS] = updated.discreetLockscreenNotifs
            prefs[Keys.NOTIF_V46_RICH_DEFAULT_SET] = true
            prefs[Keys.PUSH_RELAY_URL] = updated.pushRelayBaseUrl
            prefs[Keys.SAFETY_SEAL] = updated.safetySealWords
            prefs[Keys.DEFAULT_PAUSE_MIN] = updated.defaultPauseMinutes
            prefs[Keys.PAUSE_RESUME_AT] = updated.pauseResumeAtEpochMs
            prefs[Keys.MY_AVATAR_PATH] = updated.myAvatarPath
            prefs[Keys.PARTNER_AVATAR_PATH] = updated.partnerAvatarPath
            prefs[Keys.PAPER_GRAIN] = updated.paperGrainEnabled
            prefs[Keys.SAVED_GEOFENCES] = updated.savedGeofencesJson
            prefs[Keys.LAST_ARRIVED_FENCE_ID] = updated.lastArrivedFenceId
            prefs[Keys.SOUND_EFFECTS] = updated.soundEffectsEnabled
            prefs[Keys.DAILY_Q_STREAK] = updated.dailyQuestionStreak
            prefs[Keys.DAILY_Q_STATE] = updated.dailyQuestionStateJson
            prefs[Keys.LOVE_COUPONS] = updated.loveCouponsJson
            prefs[Keys.LATEST_MOMENT_PATH] = updated.latestMomentPath
            prefs[Keys.DRIVE_CONNECTED] = updated.driveConnected
            prefs[Keys.DRIVE_SHARED_FOLDER_ID] = updated.driveSharedFolderId
            prefs[Keys.PARTNER_GOOGLE_EMAIL] = updated.partnerGoogleEmail
            prefs[Keys.NOTIF_PROMPTED] = updated.notifPrompted
            prefs[Keys.SHREDDED_VIEW_ONCE_IDS] = updated.shreddedViewOnceIdsCsv
            prefs[Keys.HAPTICS_ENABLED] = updated.hapticsEnabled
            prefs[Keys.SFX_PACK] = updated.sfxPack.name
            prefs[Keys.CALL_RINGTONE_URI] = updated.callRingtoneUri
            prefs[Keys.NOTIF_SOUND_URI] = updated.notificationSoundUri
            prefs[Keys.SHOW_BLOOM] = updated.showBloomCompanion
            prefs[Keys.BLOOM_POINTS] = updated.bloomPoints
            prefs[Keys.WIDGET_PHOTO_PATH] = updated.widgetPhotoPath
            prefs[Keys.WIDGET_PHOTO_CAPTION] = updated.widgetPhotoCaption
            prefs[Keys.WIDGET_PHOTO_SENDER] = updated.widgetPhotoSender
            prefs[Keys.WIDGET_PHOTO_UPDATED_AT] = updated.widgetPhotoUpdatedAtMs
            prefs[Keys.WIDGET_PHOTO_BLOB_ID] = updated.widgetPhotoBlobId
            prefs[Keys.MY_AVATAR_BLOB_ID] = updated.myAvatarBlobId
            prefs[Keys.PARTNER_AVATAR_BLOB_ID] = updated.partnerAvatarBlobId
            prefs[Keys.PARTNER_MOOD_UPDATED_AT] = updated.partnerMoodUpdatedAtMs
            prefs[Keys.USE_24_HOUR_TIME] = updated.use24HourTime
            prefs[Keys.LAST_READ_CHAT_MS] = updated.lastReadChatEpochMs
            prefs[Keys.CHAT_STREAK_JSON] = updated.chatStreakJson
            prefs[Keys.COUPLE_PET_JSON] = updated.couplePetJson
            prefs[Keys.SHOW_PET_COMPANION] = updated.showPetCompanion
            prefs[Keys.SCREEN_TAP_EFFECTS] = updated.screenTapEffectsEnabled
            prefs[Keys.MY_BIRTHDAY_ISO] = updated.myBirthdayIso
            prefs[Keys.PARTNER_BIRTHDAY_ISO] = updated.partnerBirthdayIso
            prefs[Keys.CUSTOM_REACTION_EMOJIS] = updated.customReactionEmojisCsv
            prefs[Keys.PINNED_MESSAGE_IDS] = updated.pinnedMessageIdsCsv
            prefs[Keys.LEGACY_BDAYS_CLEANED] = updated.legacyBirthdayEventsCleaned
            prefs[Keys.DAILY_Q_HISTORY] = updated.dailyQuestionHistoryJson
            prefs[Keys.DATE_WHEEL_CONFIG] = updated.dateWheelConfigJson
            prefs[Keys.PRECISE_TRACKING] = updated.preciseTrackingEnabled
            prefs[Keys.PLACES_SEEDED_ONCE] = updated.placesSeededOnce
            prefs[Keys.SUPPRESS_OVULATION_PILLS] = updated.suppressOvulationOnPills
            prefs[Keys.LAST_CLOUD_BACKUP_MS] = updated.lastCloudBackupEpochMs
            prefs[Keys.DAILY_AUTO_BACKUP] = updated.dailyAutoBackupEnabled
            prefs[Keys.BACKUP_WIFI_ONLY] = updated.backupWifiOnly
            prefs[Keys.GARDEN_STYLE] = updated.gardenStyle
            prefs[Keys.GARDEN_THEME_ID] = updated.gardenThemeId
            prefs[Keys.WIDGET_4X2_STYLE] = updated.widget4x2Style
            prefs[Keys.WIDGET_SHOW_DAYS] = updated.widgetShowDays
            prefs[Keys.WIDGET_SHOW_MONTHSARY] = updated.widgetShowMonthsary
            prefs[Keys.WIDGET_SHOW_MOOD] = updated.widgetShowMood
            prefs[Keys.WIDGET_SHOW_STREAK] = updated.widgetShowStreak
            prefs[Keys.WIDGET_SHOW_QUICK_ACTIONS] = updated.widgetShowQuickActions
            prefs[Keys.WIDGET_ACCENT_HEX] = updated.widgetAccentHex
            prefs[Keys.GCAL_CONNECTED] = updated.googleCalendarConnected
            prefs[Keys.GCAL_LAST_SYNC_MS] = updated.lastGoogleCalendarSyncMs
            prefs[Keys.GCAL_EVENTS_JSON] = updated.googleCalendarEventsJson
            prefs[Keys.CALL_NC_LEVEL] = updated.callNoiseCancellationLevel
            prefs[Keys.CALL_CLARITY_ENABLED] = updated.callVoiceClarityEnabled
            prefs[Keys.CALL_CLARITY_BOOST] = updated.callVoiceClarityBoost
            prefs[Keys.CALL_HD_VIDEO] = updated.callHdVideoEnabled
            prefs[Keys.CALL_AUTO_FADE_UI] = updated.callAutoFadeUi
        }
    }
}
