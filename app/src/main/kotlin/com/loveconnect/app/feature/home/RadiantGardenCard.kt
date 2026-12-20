package com.loveconnect.app.feature.home

import android.annotation.SuppressLint
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.loveconnect.app.data.GardenAssetRepository
import com.loveconnect.core.designsystem.components.LoveCard
import com.loveconnect.core.designsystem.components.LoveStatusPill
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing
import kotlinx.coroutines.launch

/**
 * 10-Stage Living Garden Card supporting all 6 bundled Vector (CSS-animated SVG) themes
 * and all 6 on-demand Anime (20-frame Animated WebP) themes with morning/noon/afternoon/night lighting.
 * Grows strictly from real couple moments (chats, widgets, Mochi care, heartbeats).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun RadiantGardenCard(
    points: Int,
    gardenStyle: String = GardenAssetRepository.STYLE_VECTOR,
    gardenThemeId: String = "theme_01_storybook_pond",
    gardenAssets: GardenAssetRepository? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LoveTheme.colors
    val scope = rememberCoroutineScope()
    val themeSpec = remember(gardenThemeId) { GardenAssetRepository.themeById(gardenThemeId) }
    val stage = remember(points, themeSpec.id) { GardenAssetRepository.stageInfo(points, themeSpec.id) }
    val timeOfDay = remember { GardenAssetRepository.currentTimeOfDayKey() }
    val timeLabel = remember(timeOfDay) { GardenAssetRepository.timeOfDayLabel(timeOfDay) }

    val downloadProgressMap = gardenAssets?.downloadProgress?.collectAsStateWithLifecycle()?.value ?: emptyMap()
    val cacheRev = gardenAssets?.cacheRevision?.collectAsStateWithLifecycle()?.value ?: 0
    val activeDownloadPct = downloadProgressMap[themeSpec.id]

    val animeFile = remember(gardenStyle, themeSpec.id, stage.level, timeOfDay, cacheRev) {
        if (gardenStyle == GardenAssetRepository.STYLE_ANIME && gardenAssets != null) {
            gardenAssets.animeWebpFile(themeSpec.id, stage.level, timeOfDay)
        } else null
    }
    val vectorUri = remember(themeSpec.id, stage.level, timeOfDay) {
        "file:///android_asset/garden/svg/${themeSpec.id}/level_${stage.level.toString().padStart(2, '0')}_${timeOfDay}.svg"
    }

    LoveCard(
        outerRadius = LoveRadius.R24,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${themeSpec.name} · ${stage.title}",
                    style = LoveTheme.type.title4,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Stage ${stage.level}/10 · $timeLabel · ${if (stage.nextPts != null) "${stage.nextPts - points} pts to grow" else "Max bloom"}",
                    style = LoveTheme.type.caption5,
                    color = colors.fertileTone,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.padding(start = 8.dp))
            LoveStatusPill(
                label = "$points pts",
                iconRes = LoveIcons.Sparkle,
                tone = colors.fertileTone,
            )
        }

        Spacer(modifier = Modifier.height(LoveSpacing.Space100))

        // Animated Garden Stage Viewport (Vector CSS-SVG or Anime WebP)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(158.dp)
                .clip(RoundedCornerShape(LoveRadius.R16))
                .background(Color(0xFF1A161A))
                .border(1.dp, colors.borderSubtle, RoundedCornerShape(LoveRadius.R16)),
        ) {
            if (animeFile != null) {
                AsyncImage(
                    model = animeFile,
                    contentDescription = "${themeSpec.name} stage ${stage.level}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            setBackgroundColor(android.graphics.Color.TRANSPARENT)
                            isVerticalScrollBarEnabled = false
                            isHorizontalScrollBarEnabled = false
                            isClickable = false
                            isFocusable = false
                            setOnTouchListener { _, _ -> false }
                            settings.javaScriptEnabled = false
                            settings.allowFileAccess = true
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            settings.cacheMode = WebSettings.LOAD_NO_CACHE
                            loadDataWithBaseURL(
                                "file:///android_asset/garden/svg/${themeSpec.id}/",
                                "<html><head><meta name='viewport' content='width=device-width,initial-scale=1'><style>html,body{margin:0;padding:0;overflow:hidden;background:transparent;width:100%;height:100%;}img{width:100%;height:100%;object-fit:cover;display:block;}</style></head><body><img src='$vectorUri'/></body></html>",
                                "text/html",
                                "UTF-8",
                                null,
                            )
                        }
                    },
                    update = { wv ->
                        if (wv.tag != vectorUri) {
                            wv.tag = vectorUri
                            wv.loadDataWithBaseURL(
                                "file:///android_asset/garden/svg/${themeSpec.id}/",
                                "<html><head><meta name='viewport' content='width=device-width,initial-scale=1'><style>html,body{margin:0;padding:0;overflow:hidden;background:transparent;width:100%;height:100%;}img{width:100%;height:100%;object-fit:cover;display:block;}</style></head><body><img src='$vectorUri'/></body></html>",
                                "text/html",
                                "UTF-8",
                                null,
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // If user picked Anime style but this theme pack isn't downloaded yet, show clean on-demand download pill
            if (gardenStyle == GardenAssetRepository.STYLE_ANIME && animeFile == null && gardenAssets != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(LoveRadius.Full))
                        .background(Color(0xCC161215))
                        .border(1.dp, colors.actionPrimary.copy(alpha = 0.8f), RoundedCornerShape(LoveRadius.Full))
                        .clickable(enabled = activeDownloadPct == null) {
                            scope.launch { gardenAssets.downloadAnimePack(themeSpec.id) }
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    if (activeDownloadPct != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CircularProgressIndicator(
                                progress = { activeDownloadPct },
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = colors.actionPrimary,
                            )
                            Text(
                                text = "Anime ${(activeDownloadPct * 100).toInt()}%",
                                style = LoveTheme.type.caption5,
                                color = Color.White,
                            )
                        }
                    } else {
                        Text(
                            text = "Download Anime",
                            style = LoveTheme.type.caption5,
                            color = Color.White,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(LoveSpacing.Space75))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(LoveRadius.Full))
                .background(colors.surfaceSecondary),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(stage.progress)
                    .height(6.dp)
                    .clip(RoundedCornerShape(LoveRadius.Full))
                    .background(
                        Brush.horizontalGradient(
                            listOf(colors.fertileTone, colors.actionPrimary),
                        ),
                    ),
            )
        }

        Spacer(modifier = Modifier.height(LoveSpacing.Space75))

        Text(
            text = "Grows from chats (+1), widgets (+3), Mochi care & heartbeats · Customize in Settings",
            style = LoveTheme.type.caption5,
            color = colors.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
