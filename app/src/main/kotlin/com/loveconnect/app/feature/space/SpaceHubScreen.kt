package com.loveconnect.app.feature.space

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.loveconnect.app.data.LoveRepository
import com.loveconnect.core.common.model.SurfaceSlot
import com.loveconnect.core.designsystem.components.LocalLoveTapFeedback
import com.loveconnect.core.designsystem.components.LoveBackgroundCanvas
import com.loveconnect.core.designsystem.components.LoveCard
import com.loveconnect.core.designsystem.components.LoveIcon
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing

@Composable
fun SpaceHubScreen(
    repository: LoveRepository,
    onNavigate: (String) -> Unit,
) {
    val colors = LoveTheme.colors
    val tapFeedback = LocalLoveTapFeedback.current
    val vaultItems by repository.vaultAllFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val tasks by repository.tasksFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val events by repository.calendarEventsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val healthLogs by repository.healthLogsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val profile by repository.profileFlow.collectAsStateWithLifecycle(initialValue = com.loveconnect.core.database.prefs.CoupleProfilePrefs())

    val openTasks = tasks.count { !it.completed }
    val totalIntimacyMonth = healthLogs.take(30).sumOf { it.intimacyCount }

    LoveBackgroundCanvas(slot = SurfaceSlot.SPACE) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = LoveSpacing.Space200)
                .padding(top = LoveSpacing.Space200, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space200),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Our space", style = LoveTheme.type.heading5, color = colors.textPrimary)
                    Text(
                        text = "Everything shared between the two of you",
                        style = LoveTheme.type.caption2,
                        color = colors.textSecondary,
                    )
                }
                Spacer(modifier = Modifier.width(LoveSpacing.Space100))
                Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75)) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .defaultMinSize(minWidth = LoveSpacing.MinTouchTarget, minHeight = LoveSpacing.MinTouchTarget)
                            .clip(RoundedCornerShape(LoveRadius.R16))
                            .background(colors.surfaceAccentSubtle)
                            .border(1.dp, colors.borderAction, RoundedCornerShape(LoveRadius.R16))
                            .clickable { tapFeedback(); onNavigate("camera_widget") },
                    ) {
                        LoveIcon(iconRes = LoveIcons.CameraPlus, contentDescription = "Widget camera", tint = colors.textAccent)
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .defaultMinSize(minWidth = LoveSpacing.MinTouchTarget, minHeight = LoveSpacing.MinTouchTarget)
                            .clip(RoundedCornerShape(LoveRadius.R16))
                            .background(colors.surfacePrimary)
                            .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R16))
                            .clickable { tapFeedback(); onNavigate("settings") },
                    ) {
                        LoveIcon(iconRes = LoveIcons.Gear, contentDescription = "Settings")
                    }
                }
            }

            // Big-Icon Feature Cards (Zero technical jargon badges!)
            SpaceBigIconFeatureCard(
                icon = LoveIcons.Trophy,
                tone = colors.warning,
                title = "Couple rituals & date wheel",
                subtitle = "Daily Question (${profile.dailyQuestionStreak}d streak) · Date Wheel · Love Coupons",
                onClick = { onNavigate("rituals") },
            )

            SpaceBigIconFeatureCard(
                icon = LoveIcons.Images,
                tone = colors.textAccent,
                title = "Private gallery & vault",
                subtitle = "${vaultItems.size} saved memories · Hidden from phone gallery · Cloud Drive",
                onClick = { onNavigate("vault") },
            )

            SpaceBigIconFeatureCard(
                icon = LoveIcons.Drop,
                tone = colors.periodTone,
                title = "Cycle, pills & intimacy",
                subtitle = "Cycle dial · Synced pill pack & priority alarm · $totalIntimacyMonth logs (30d)",
                onClick = { onNavigate("health") },
            )

            // 2x2 Big-Icon Grid
            Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space100), modifier = Modifier.fillMaxWidth()) {
                SpaceBigIconCompactCard(
                    icon = LoveIcons.Calendar,
                    tone = colors.textAccent,
                    title = "Calendar",
                    metric = "${events.size} plans",
                    subtitle = "Monthsaries & dates",
                    onClick = { onNavigate("calendar") },
                    modifier = Modifier.weight(1f),
                )
                SpaceBigIconCompactCard(
                    icon = LoveIcons.Game,
                    tone = colors.fertileTone,
                    title = "Co-op games",
                    metric = "7 games",
                    subtitle = "Puzzles & love games",
                    onClick = { onNavigate("games") },
                    modifier = Modifier.weight(1f),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space100), modifier = Modifier.fillMaxWidth()) {
                SpaceBigIconCompactCard(
                    icon = LoveIcons.Note,
                    tone = colors.pillTone,
                    title = "Notes & tasks",
                    metric = "$openTasks open",
                    subtitle = "Letters & gift stash",
                    onClick = { onNavigate("notes_tasks") },
                    modifier = Modifier.weight(1f),
                )
                SpaceBigIconCompactCard(
                    icon = LoveIcons.Gear,
                    tone = colors.warning,
                    title = "Settings",
                    metric = "All modules",
                    subtitle = "Themes, garden & calls",
                    onClick = { onNavigate("settings") },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SpaceBigIconFeatureCard(
    @DrawableRes icon: Int,
    tone: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = LoveTheme.colors
    LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space100),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(LoveRadius.R16))
                    .background(tone.copy(alpha = 0.16f)),
            ) {
                LoveIcon(iconRes = icon, contentDescription = null, tint = tone, size = 30.dp)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = LoveTheme.type.title2, color = colors.textPrimary)
                Spacer(modifier = Modifier.height(2.dp))
                Text(text = subtitle, style = LoveTheme.type.body6, color = colors.textSecondary)
            }
            LoveIcon(iconRes = LoveIcons.CaretRight, contentDescription = null, tint = colors.iconSubtle, size = 18.dp)
        }
    }
}

@Composable
private fun SpaceBigIconCompactCard(
    @DrawableRes icon: Int,
    tone: Color,
    title: String,
    metric: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LoveTheme.colors
    LoveCard(
        outerRadius = LoveRadius.R24,
        modifier = modifier.height(148.dp),
        onClick = onClick,
    ) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxSize(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(LoveRadius.R16))
                        .background(tone.copy(alpha = 0.16f)),
                ) {
                    LoveIcon(iconRes = icon, contentDescription = null, tint = tone, size = 26.dp)
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = metric,
                    style = LoveTheme.type.monoCaption,
                    color = colors.textAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column {
                Text(
                    text = title,
                    style = LoveTheme.type.title3,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = LoveTheme.type.caption5,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
