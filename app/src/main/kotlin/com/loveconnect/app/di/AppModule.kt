package com.loveconnect.app.di

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import android.util.Base64
import com.loveconnect.core.crypto.CoupleCryptoEngine
import com.loveconnect.core.crypto.CoupleKeyStore
import com.loveconnect.core.crypto.PrivateVaultStorage
import com.loveconnect.core.database.LoveConnectDatabase
import com.loveconnect.core.database.prefs.LovePreferencesRepository
import com.loveconnect.app.BuildConfig
import com.loveconnect.core.network.ai.AiQuoteRepository
import com.loveconnect.core.network.call.WebRtcCallManager
import com.loveconnect.core.network.gif.MemeGifSearchClient
import com.loveconnect.core.network.haptics.HapticsEngine
import com.loveconnect.core.network.haptics.LoveSoundEffects
import com.loveconnect.core.network.places.OpenPlaceSearchClient
import com.loveconnect.core.network.push.CloudflarePushRelayClient
import com.loveconnect.core.network.push.LoveNotificationManager
import com.loveconnect.core.network.storage.EncryptedBlobStore
import com.loveconnect.core.network.storage.GoogleDriveVaultStore
import com.loveconnect.core.network.sync.FirebaseCoupleSyncEngine
import com.loveconnect.core.network.update.AppUpdateClient
import com.loveconnect.core.network.weather.OpenMeteoWeatherClient
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    private const val KEYSTORE_ALIAS = "love_connect_db_master_key_v1"
    private const val PREF_FILE = "lc_keystore_wrapped_secrets"
    private const val KEY_WRAPPED_DB_PASS = "wrapped_db_pass_v1"
    private const val KEY_WRAPPED_DB_IV = "wrapped_db_iv_v1"
    private const val DB_WRAP_AAD_PREFIX = "loveconnect:v1:db_passphrase:"

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): LoveConnectDatabase {
        val passphrase = getOrCreateHardwareWrappedDbPassphrase(context)
        return LoveConnectDatabase.build(context, passphrase)
    }

    @Provides
    @Singleton
    fun providePreferences(@ApplicationContext context: Context): LovePreferencesRepository =
        LovePreferencesRepository(context, defaultPushRelayUrl = BuildConfig.PUSH_RELAY_BASE_URL)

    @Provides
    @Singleton
    fun provideVaultStorage(@ApplicationContext context: Context): PrivateVaultStorage =
        PrivateVaultStorage(context)

    @Provides
    @Singleton
    fun provideCoupleKeyStore(@ApplicationContext context: Context): CoupleKeyStore =
        CoupleKeyStore(context)

    @Provides
    @Singleton
    fun provideSyncEngine(
        @ApplicationContext context: Context,
        keyStore: CoupleKeyStore,
    ): FirebaseCoupleSyncEngine = FirebaseCoupleSyncEngine(context, keyStore)

    @Provides
    @Singleton
    fun provideBlobStore(): EncryptedBlobStore = GoogleDriveVaultStore()

    @Provides
    @Singleton
    fun providePushRelay(): CloudflarePushRelayClient = CloudflarePushRelayClient()

    @Provides
    @Singleton
    fun provideAiQuoteRepository(): AiQuoteRepository = AiQuoteRepository()

    @Provides
    @Singleton
    fun provideHapticsEngine(@ApplicationContext context: Context): HapticsEngine = HapticsEngine(context)

    @Provides
    @Singleton
    fun provideSoundEffects(@ApplicationContext context: Context): LoveSoundEffects = LoveSoundEffects(context)

    @Provides
    @Singleton
    fun provideNotificationManager(@ApplicationContext context: Context): LoveNotificationManager =
        LoveNotificationManager(context)

    @Provides
    @Singleton
    fun provideWeatherClient(): OpenMeteoWeatherClient = OpenMeteoWeatherClient()

    @Provides
    @Singleton
    fun providePlaceSearchClient(): OpenPlaceSearchClient = OpenPlaceSearchClient()

    @Provides
    @Singleton
    fun provideAppUpdateClient(): AppUpdateClient = AppUpdateClient()

    @Provides
    @Singleton
    fun provideMemeGifSearchClient(): MemeGifSearchClient = MemeGifSearchClient(
        klipyApiKey = BuildConfig.KLIPY_API_KEY,
        giphyApiKey = BuildConfig.GIPHY_API_KEY,
    )

    @Provides
    @Singleton
    fun provideWebRtcCallManager(
        @ApplicationContext context: Context,
        syncEngine: FirebaseCoupleSyncEngine,
        pushRelay: CloudflarePushRelayClient,
    ): WebRtcCallManager = WebRtcCallManager(context, syncEngine, pushRelay)

    /**
     * Hardened Keystore passphrase wrap:
     *  - Never silently overwrites an existing wrapped passphrase on transient Keystore errors (prevents DB bricking).
     *  - Binds deterministic AAD (packageName + purpose) to AES-256-GCM wrap/unwrap.
     *  - Prefers StrongBox hardware security module on API 28+ with graceful TEE fallback.
     *  - Uses synchronous `commit()` before opening/creating SQLCipher DB.
     */
    private fun getOrCreateHardwareWrappedDbPassphrase(context: Context): ByteArray {
        val prefs = context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
        val aad = "$DB_WRAP_AAD_PREFIX${context.packageName}".toByteArray(Charsets.UTF_8)
        val masterKey = getOrCreateKeystoreKey()
        val existingCt = prefs.getString(KEY_WRAPPED_DB_PASS, null)
        val existingIv = prefs.getString(KEY_WRAPPED_DB_IV, null)

        if (existingCt != null && existingIv != null) {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                masterKey,
                GCMParameterSpec(128, Base64.decode(existingIv, Base64.NO_WRAP)),
            )
            cipher.updateAAD(aad)
            val decrypted = cipher.doFinal(Base64.decode(existingCt, Base64.NO_WRAP))
            check(decrypted.size == 32) { "Unwrapped SQLCipher passphrase has unexpected length" }
            return decrypted
        }

        val freshPass = CoupleCryptoEngine.generateRandomKeyBytes(32)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, masterKey)
        cipher.updateAAD(aad)
        val wrapped = cipher.doFinal(freshPass)
        val persisted = prefs.edit()
            .putString(KEY_WRAPPED_DB_PASS, Base64.encodeToString(wrapped, Base64.NO_WRAP))
            .putString(KEY_WRAPPED_DB_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .commit()
        check(persisted) { "Failed to persist wrapped SQLCipher passphrase to private storage" }
        return freshPass
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey)?.let { return it }

        fun buildSpec(useStrongBox: Boolean): KeyGenParameterSpec {
            val builder = KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .setKeySize(256)
            if (useStrongBox && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                builder.setIsStrongBoxBacked(true)
            }
            return builder.build()
        }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                generator.init(buildSpec(useStrongBox = true))
                generator.generateKey()
            } catch (_: StrongBoxUnavailableException) {
                generator.init(buildSpec(useStrongBox = false))
                generator.generateKey()
            }
        } else {
            generator.init(buildSpec(useStrongBox = false))
            generator.generateKey()
        }
    }
}
