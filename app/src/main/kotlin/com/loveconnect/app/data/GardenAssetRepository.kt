package com.loveconnect.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.time.LocalTime
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

data class GardenThemeSpec(
    val id: String,
    val index: Int,
    val name: String,
    val subtitle: String,
    val accentHex: Long,
)

data class GardenStageInfo(
    val level: Int,
    val title: String,
    val minPts: Int,
    val nextPts: Int?,
    val progress: Float,
)

/**
 * Manages the 10-stage x 6-theme Vector (bundled CSS-SVG) and 6-theme Anime (on-demand WebP ZIP)
 * garden animation packs with automatic time-of-day scene variants (morning/noon/afternoon/night).
 */
class GardenAssetRepository(private val context: Context) {

    companion object {
        const val STYLE_VECTOR = "VECTOR"
        const val STYLE_ANIME = "ANIME"
        const val ANIME_RELEASE_BASE_URL =
            "https://github.com/Lapizone/love-connect/releases/download/garden-anime-v1"

        val THEMES: List<GardenThemeSpec> = listOf(
            GardenThemeSpec("theme_01_storybook_pond", 1, "Storybook Pond", "Lily pads, wooden bridge & pond friends", 0xFF7EC4DB),
            GardenThemeSpec("theme_02_sunlit_cottage_meadow", 2, "Cottage Meadow", "Cozy cottage, stone path & daisies", 0xFF8CC084),
            GardenThemeSpec("theme_03_twilight_fantasy_pavilion", 3, "Twilight Pavilion", "Moonlit arches, blossoms & stardust", 0xFFA685E2),
            GardenThemeSpec("theme_04_lantern_river", 4, "Lantern River", "Floating sky lanterns & calm ripples", 0xFFF2A65A),
            GardenThemeSpec("theme_05_botanical_bloom_hills", 5, "Botanical Hills", "Rolling rose hills & sunlit breeze", 0xFFE58C9E),
            GardenThemeSpec("theme_06_dappled_backyard_sanctuary", 6, "Backyard Sanctuary", "Warm garden nook & fairy lights", 0xFFD9AE7E),
        )

        private val STAGE_THRESHOLDS = listOf(0, 10, 25, 45, 75, 115, 165, 225, 300, 400)

        private val STAGE_TITLES: Map<String, List<String>> = mapOf(
            "theme_01_storybook_pond" to listOf(
                "Quiet Pond Clearing", "First Lily Pads & Reeds", "Wildflower Banks", "Stepping Stones & Lotus",
                "Cozy Wooden Bridge", "Starlight Tent", "Fairy Lights & Butterflies", "Pond Friends Arrive",
                "Bunny Rowboat & Bridge Bear", "Radiant Storybook Sanctuary",
            ),
            "theme_02_sunlit_cottage_meadow" to listOf(
                "Bare Meadow Soil", "Clover & Early Sprouts", "Wild Daisy Border", "Garden Path Stones",
                "White Picket Arch", "Sunlit Herb Patch", "Blooming Cottage Roof", "Songbirds & Butterflies",
                "Lantern Tea Table", "Sunlit Meadow Haven",
            ),
            "theme_03_twilight_fantasy_pavilion" to listOf(
                "Quiet Dusk Clearing", "Silver Fern Rings", "Glowing Moss Stones", "Starlight Reflecting Pool",
                "Twilight Marble Arch", "Floating Petal Lanterns", "Crystal Bell Chimes", "Dusk Fireflies Dance",
                "Moonlit Garden Pavilion", "Celestial Fantasy Sanctuary",
            ),
            "theme_04_lantern_river" to listOf(
                "Still Evening River", "Riverbank Reeds", "Warm Drift Pebbles", "First Floating Lantern",
                "Curved Bamboo Dock", "Golden Lotus Drift", "Glowing Paper Garland", "Koi & Fireflies",
                "Twin Wishing Lanterns", "Festival of Lanterns",
            ),
            "theme_05_botanical_bloom_hills" to listOf(
                "Gentle Seeded Hills", "Dewy Grass Ridges", "Tulip Terrace", "Lavender Winding Path",
                "Rose Trellis Crest", "Glass Conservatory", "Butterfly Meadow Drift", "Blossom Canopy Trees",
                "Hilltop Gazebo", "Eternal Bloom Hills",
            ),
            "theme_06_dappled_backyard_sanctuary" to listOf(
                "Quiet Backyard Lawn", "Potted Seedling Trio", "Stone Garden Bed", "Vine-Covered Trellis",
                "Warm String Lights", "Cozy Bench & Cushions", "Wind Chimes & Ferns", "Tea Cup Corner",
                "Garden Lantern Arch", "Dappled Backyard Sanctuary",
            ),
        )

        fun themeById(id: String): GardenThemeSpec =
            THEMES.firstOrNull { it.id == id } ?: THEMES.first()

        fun stageInfo(points: Int, themeId: String): GardenStageInfo {
            val safePts = points.coerceAtLeast(0)
            var idx = 0
            for (i in STAGE_THRESHOLDS.indices) {
                if (safePts >= STAGE_THRESHOLDS[i]) idx = i
            }
            val level = idx + 1
            val minPts = STAGE_THRESHOLDS[idx]
            val nextPts = STAGE_THRESHOLDS.getOrNull(idx + 1)
            val progress = if (nextPts == null) {
                1f
            } else {
                ((safePts - minPts).toFloat() / (nextPts - minPts).coerceAtLeast(1)).coerceIn(0.05f, 1f)
            }
            val title = STAGE_TITLES[themeId]?.getOrNull(idx)
                ?: STAGE_TITLES["theme_01_storybook_pond"]?.getOrNull(idx)
                ?: "Stage $level"
            return GardenStageInfo(level = level, title = title, minPts = minPts, nextPts = nextPts, progress = progress)
        }

        fun currentTimeOfDayKey(hour: Int = LocalTime.now().hour): String = when (hour) {
            in 5..10 -> "morning"
            in 11..14 -> "noon"
            in 15..18 -> "afternoon"
            else -> "night"
        }

        fun timeOfDayLabel(key: String): String = when (key) {
            "morning" -> "Morning"
            "noon" -> "Noon"
            "afternoon" -> "Afternoon"
            else -> "Night"
        }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val _downloadProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val downloadProgress: StateFlow<Map<String, Float>> = _downloadProgress.asStateFlow()

    private val _cacheRevision = MutableStateFlow(0)
    val cacheRevision: StateFlow<Int> = _cacheRevision.asStateFlow()

    private fun animeThemeDir(themeId: String): File =
        File(context.filesDir, "garden_anime/$themeId")

    fun vectorAssetUri(themeId: String, level: Int, timeOfDay: String = currentTimeOfDayKey()): String {
        val safeTheme = themeById(themeId).id
        val lvl = level.coerceIn(1, 10).toString().padStart(2, '0')
        return "file:///android_asset/garden/svg/$safeTheme/level_${lvl}_${timeOfDay}.svg"
    }

    fun animeWebpFile(themeId: String, level: Int, timeOfDay: String = currentTimeOfDayKey()): File? {
        val safeTheme = themeById(themeId).id
        val lvl = level.coerceIn(1, 10).toString().padStart(2, '0')
        val f = File(animeThemeDir(safeTheme), "level_${lvl}_${timeOfDay}.webp")
        return f.takeIf { it.exists() && it.length() > 1024L }
    }

    fun isAnimePackDownloaded(themeId: String): Boolean {
        val dir = animeThemeDir(themeById(themeId).id)
        if (!dir.exists()) return false
        val files = dir.listFiles { f -> f.extension == "webp" && f.length() > 1024L } ?: return false
        return files.size >= 40
    }

    fun animePackSizeBytes(themeId: String): Long {
        val dir = animeThemeDir(themeById(themeId).id)
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    suspend fun downloadAnimePack(themeId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val safeTheme = themeById(themeId).id
        if (_downloadProgress.value.containsKey(safeTheme)) {
            return@withContext Result.success(Unit)
        }
        _downloadProgress.update { it + (safeTheme to 0.02f) }
        val tmpZip = File(context.cacheDir, "garden_${safeTheme}.zip")
        val targetDir = animeThemeDir(safeTheme)
        val stagingDir = File(context.filesDir, "garden_anime/.staging_$safeTheme")
        runCatching {
            val url = "$ANIME_RELEASE_BASE_URL/$safeTheme.zip"
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Pack unavailable (HTTP ${resp.code})")
                val body = resp.body ?: error("Empty download body")
                val total = body.contentLength().coerceAtLeast(1L)
                var copied = 0L
                body.byteStream().use { input ->
                    FileOutputStream(tmpZip).use { out ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val r = input.read(buf)
                            if (r <= 0) break
                            out.write(buf, 0, r)
                            copied += r
                            if (total > 1L) {
                                val pct = (copied.toFloat() / total.toFloat()).coerceIn(0.05f, 0.85f)
                                _downloadProgress.update { it + (safeTheme to pct) }
                            }
                        }
                    }
                }
            }
            if (stagingDir.exists()) stagingDir.deleteRecursively()
            stagingDir.mkdirs()
            val canonicalStaging = stagingDir.canonicalPath
            ZipInputStream(tmpZip.inputStream().buffered()).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    val cleanName = File(entry.name).name
                    if (!cleanName.endsWith(".webp")) {
                        zis.closeEntry()
                        continue
                    }
                    val outFile = File(stagingDir, cleanName)
                    if (!outFile.canonicalPath.startsWith(canonicalStaging)) {
                        zis.closeEntry()
                        continue
                    }
                    FileOutputStream(outFile).use { out -> zis.copyTo(out) }
                    zis.closeEntry()
                }
            }
            if (targetDir.exists()) targetDir.deleteRecursively()
            targetDir.parentFile?.mkdirs()
            stagingDir.renameTo(targetDir)
            _downloadProgress.update { it + (safeTheme to 1f) }
            _cacheRevision.update { it + 1 }
        }.also {
            runCatching { tmpZip.delete() }
            runCatching { if (stagingDir.exists()) stagingDir.deleteRecursively() }
            _downloadProgress.update { it - safeTheme }
        }
    }

    suspend fun deleteAnimePack(themeId: String) = withContext(Dispatchers.IO) {
        val dir = animeThemeDir(themeById(themeId).id)
        if (dir.exists()) dir.deleteRecursively()
        _cacheRevision.update { it + 1 }
    }
}
