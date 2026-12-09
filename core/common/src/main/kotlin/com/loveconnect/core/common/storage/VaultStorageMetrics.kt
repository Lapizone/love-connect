package com.loveconnect.core.common.storage

import com.loveconnect.core.common.model.VaultScope
import java.util.Locale

data class VaultStorageItemSnapshot(
    val scope: VaultScope,
    val mimeType: String,
    val sizeBytes: Long,
    val isCloudBacked: Boolean,
)

data class VaultStorageSummary(
    val totalItems: Int,
    val totalBytes: Long,
    val photoCount: Int,
    val videoCount: Int,
    val gifCount: Int,
    val sharedItems: Int,
    val sharedBytes: Long,
    val privateItems: Int,
    val privateBytes: Long,
    val forPartnerItems: Int,
    val forPartnerBytes: Long,
    val cloudBackedItems: Int,
    val localCacheBytes: Long,
) {
    val sharedFraction: Float
        get() = if (totalBytes > 0L) (sharedBytes.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f) else 0f
    val privateFraction: Float
        get() = if (totalBytes > 0L) (privateBytes.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f) else 0f
    val forPartnerFraction: Float
        get() = if (totalBytes > 0L) (forPartnerBytes.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f) else 0f
}

object VaultStorageCalculator {

    const val FAMILY_DRIVE_CAPACITY_BYTES: Long = 5L * 1024L * 1024L * 1024L * 1024L // 5 TB

    fun summarize(
        items: List<VaultStorageItemSnapshot>,
        localCacheBytes: Long = 0L,
    ): VaultStorageSummary {
        var totalBytes = 0L
        var photoCount = 0
        var videoCount = 0
        var gifCount = 0
        var sharedItems = 0
        var sharedBytes = 0L
        var privateItems = 0
        var privateBytes = 0L
        var forPartnerItems = 0
        var forPartnerBytes = 0L
        var cloudBackedItems = 0

        for (item in items) {
            val safeSize = item.sizeBytes.coerceAtLeast(0L)
            totalBytes += safeSize
            val mime = item.mimeType.lowercase(Locale.US)
            when {
                mime.startsWith("video/") -> videoCount++
                mime == "image/gif" || mime == "image/webp" -> gifCount++
                else -> photoCount++
            }
            when (item.scope) {
                VaultScope.SHARED -> {
                    sharedItems++
                    sharedBytes += safeSize
                }
                VaultScope.PRIVATE_MINE -> {
                    privateItems++
                    privateBytes += safeSize
                }
                VaultScope.FOR_PARTNER -> {
                    forPartnerItems++
                    forPartnerBytes += safeSize
                }
            }
            if (item.isCloudBacked) cloudBackedItems++
        }

        return VaultStorageSummary(
            totalItems = items.size,
            totalBytes = totalBytes,
            photoCount = photoCount,
            videoCount = videoCount,
            gifCount = gifCount,
            sharedItems = sharedItems,
            sharedBytes = sharedBytes,
            privateItems = privateItems,
            privateBytes = privateBytes,
            forPartnerItems = forPartnerItems,
            forPartnerBytes = forPartnerBytes,
            cloudBackedItems = cloudBackedItems,
            localCacheBytes = localCacheBytes.coerceAtLeast(0L),
        )
    }

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        val tb = gb * 1024.0
        return when {
            safe < 1024L -> "$safe B"
            safe < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", safe / kb)
            safe < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f MB", safe / mb)
            safe < 1024L * 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f GB", safe / gb)
            else -> String.format(Locale.US, "%.2f TB", safe / tb)
        }
    }
}
