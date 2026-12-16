package com.loveconnect.app.feature.overlays

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.loveconnect.app.data.LoveRepository
import com.loveconnect.core.common.pet.CouplePetEngine
import com.loveconnect.core.common.pet.CouplePetState
import com.loveconnect.core.common.pet.EquippedPetSlots
import com.loveconnect.core.common.pet.LivePetStats
import com.loveconnect.core.common.pet.PetAccessory
import com.loveconnect.core.common.pet.PetAccessorySlot
import com.loveconnect.core.common.pet.PetBreedCoat
import com.loveconnect.core.common.pet.PetEarStyle
import com.loveconnect.core.common.pet.PetMoodVisual
import com.loveconnect.core.common.pet.PetStage
import com.loveconnect.core.common.pet.PetTreat
import com.loveconnect.core.common.pet.PetTrick
import com.loveconnect.core.common.streak.ChatStreakEngine
import com.loveconnect.core.common.streak.ChatStreakState
import com.loveconnect.core.designsystem.components.LoveButton
import com.loveconnect.core.designsystem.components.LoveButtonVariant
import com.loveconnect.core.designsystem.components.LoveIcon
import com.loveconnect.core.designsystem.components.LoveOdometerText
import com.loveconnect.core.designsystem.components.LoveSelectChip
import com.loveconnect.core.designsystem.components.LoveStatusPill
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private val HIDDEN_PET_ROUTES = setOf("camera_chat", "camera_widget", "camera_vault", "vault")

private val QUICK_PAW_MAIL_PRESETS = listOf(
    "Drink water baby!",
    "Missing your hugs right now",
    "I love you so much!",
    "Thinking about our next date",
)

/**
 * Always-on-top shared couple companion dog overlay across all screens:
 *  - Strictly isolated hitbox (only the 82dp illustrated dog intercepts touch; 100% passthrough elsewhere).
 *  - Draggable with magnetic left/right edge snapping + flick-to-tuck "wall peek" mode.
 *  - Scoots smoothly above the soft keyboard (IME) when typing.
 *  - Tap = happy bounce + bark + hearts + rich contextual dialogue; Double-tap = unlocked trick; Long-press = Interactive Pet Home!
 */
@Composable
fun CouplePetOverlayHost(
    repository: LoveRepository,
    currentRoute: String,
    screenTapCounter: Int,
    hideForImmersiveOverlay: Boolean,
) {
    val profile by repository.profileFlow.collectAsStateWithLifecycle(initialValue = com.loveconnect.core.database.prefs.CoupleProfilePrefs())
    if (!profile.showPetCompanion || hideForImmersiveOverlay || currentRoute in HIDDEN_PET_ROUTES) return

    val petState by repository.couplePetFlow.collectAsStateWithLifecycle(initialValue = CouplePetState())
    val streakState by repository.chatStreakFlow.collectAsStateWithLifecycle(initialValue = ChatStreakState())
    val scope = rememberCoroutineScope()
    val colors = LoveTheme.colors
    val reducedMotion = LoveTheme.reducedMotion
    val density = LocalDensity.current

    var clockTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            clockTick++
        }
    }

    val liveStats = remember(petState, clockTick) {
        CouplePetEngine.computeLiveStats(
            state = petState,
            nowEpochMs = System.currentTimeMillis(),
            today = LocalDate.now(),
            hourOfDay = LocalTime.now().hour,
        )
    }
    val equippedSlots = remember(petState) { CouplePetEngine.resolveEquippedSlots(petState) }
    val streakDays = remember(streakState, clockTick) {
        ChatStreakEngine.effectiveDays(streakState, LocalDate.now())
    }

    var isTucked by remember { mutableStateOf(false) }
    var dockedRight by remember { mutableStateOf(true) }
    var yFraction by remember { mutableFloatStateOf(0.68f) }
    var isDragging by remember { mutableStateOf(false) }
    var showCareSheet by remember { mutableStateOf(false) }

    var bubbleText by remember { mutableStateOf<String?>(null) }
    var bubbleNonce by remember { mutableIntStateOf(0) }
    val recentLines = remember { ArrayDeque<String>(16) }
    var lastSpontaneousMs by remember { mutableLongStateOf(0L) }
    var dialogueSeed by remember { mutableIntStateOf(0) }

    val hopAnim = remember { Animatable(0f) }
    val spinAnim = remember { Animatable(0f) }
    val heartBurstAnim = remember { Animatable(0f) }
    var isBlushing by remember { mutableStateOf(false) }
    var activeActionTag by remember { mutableStateOf("idle") }
    var petAnimJob by remember { mutableStateOf<Job?>(null) }

    fun pushBubble(text: String) {
        if (text.isBlank()) return
        bubbleText = text
        bubbleNonce++
        if (recentLines.size >= 14) recentLines.removeFirst()
        recentLines.addLast(text)
    }

    fun triggerPetAnim(action: String) {
        petAnimJob?.cancel()
        activeActionTag = action
        petAnimJob = scope.launch {
            if (!reducedMotion) {
                when (action) {
                    "spin", "trick" -> {
                        launch {
                            hopAnim.snapTo(0f)
                            hopAnim.animateTo(1f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMedium))
                            hopAnim.animateTo(0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium))
                        }
                        launch {
                            spinAnim.snapTo(0f)
                            spinAnim.animateTo(360f, tween(520, easing = FastOutSlowInEasing))
                            spinAnim.snapTo(0f)
                        }
                    }
                    "rub", "treat", "celebrate", "delivery" -> {
                        isBlushing = true
                        launch {
                            repeat(if (action == "delivery") 3 else 2) {
                                hopAnim.animateTo(0.9f, tween(130))
                                hopAnim.animateTo(0f, tween(140))
                            }
                        }
                    }
                    else -> {
                        launch {
                            hopAnim.snapTo(0f)
                            hopAnim.animateTo(1f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMedium))
                            hopAnim.animateTo(0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium))
                        }
                    }
                }
                launch {
                    heartBurstAnim.snapTo(0f)
                    heartBurstAnim.animateTo(1f, tween(780, easing = FastOutSlowInEasing))
                }
            }
            delay(if (action == "delivery") 2_600L else 1_200L)
            isBlushing = false
            activeActionTag = "idle"
        }
    }

    LaunchedEffect(bubbleNonce) {
        val txt = bubbleText ?: return@LaunchedEffect
        val readMs = (2_200L + txt.length * 46L).coerceIn(2_800L, 5_600L)
        delay(readMs)
        bubbleText = null
    }

    LaunchedEffect(currentRoute) {
        if (isTucked) return@LaunchedEffect
        delay(1_350L)
        val now = System.currentTimeMillis()
        if (now - lastSpontaneousMs < 11_000L && bubbleText != null) return@LaunchedEffect
        lastSpontaneousMs = now
        dialogueSeed++
        val line = CouplePetEngine.pickDialogue(
            trigger = "route_enter",
            route = currentRoute,
            stage = liveStats.stage,
            ageDays = liveStats.ageDays,
            petName = petState.name,
            partnerName = profile.partnerName,
            streakDays = streakDays,
            visualMood = liveStats.visualMood,
            hourOfDay = LocalTime.now().hour,
            discreetHealth = profile.discreetLockscreenNotifs,
            recentLines = recentLines.toSet(),
            seed = dialogueSeed,
        )
        pushBubble(line)
        triggerPetAnim("hop")
    }

    LaunchedEffect(screenTapCounter) {
        if (screenTapCounter <= 0 || isTucked || showCareSheet) return@LaunchedEffect
        if (screenTapCounter % 5 == 0) {
            val now = System.currentTimeMillis()
            if (now - lastSpontaneousMs >= 9_000L) {
                lastSpontaneousMs = now
                dialogueSeed++
                val line = CouplePetEngine.pickDialogue(
                    trigger = "screen_tap",
                    route = currentRoute,
                    stage = liveStats.stage,
                    ageDays = liveStats.ageDays,
                    petName = petState.name,
                    partnerName = profile.partnerName,
                    streakDays = streakDays,
                    visualMood = liveStats.visualMood,
                    hourOfDay = LocalTime.now().hour,
                    discreetHealth = profile.discreetLockscreenNotifs,
                    recentLines = recentLines.toSet(),
                    seed = dialogueSeed,
                )
                pushBubble(line)
                triggerPetAnim("hop")
            }
        }
    }

    val curRoute by rememberUpdatedState(currentRoute)
    val curLiveStats by rememberUpdatedState(liveStats)
    val curPetState by rememberUpdatedState(petState)
    val curProfile by rememberUpdatedState(profile)
    val curStreakDays by rememberUpdatedState(streakDays)
    val curIsTucked by rememberUpdatedState(isTucked)

    LaunchedEffect(Unit) {
        repository.petPulseEvents.collect { pulse ->
            if (curIsTucked) return@collect
            dialogueSeed++
            val line = pulse.customLine ?: CouplePetEngine.pickDialogue(
                trigger = pulse.trigger,
                route = curRoute,
                stage = curLiveStats.stage,
                ageDays = curLiveStats.ageDays,
                petName = curPetState.name,
                partnerName = curProfile.partnerName,
                streakDays = curStreakDays,
                visualMood = curLiveStats.visualMood,
                hourOfDay = LocalTime.now().hour,
                discreetHealth = curProfile.discreetLockscreenNotifs,
                recentLines = recentLines.toSet(),
                seed = dialogueSeed,
            )
            pushBubble(line)
            triggerPetAnim(pulse.animAction)
        }
    }

    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val imeOpen = imeBottomPx > 80

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val screenW = constraints.maxWidth.toFloat()
        val screenH = constraints.maxHeight.toFloat()
        val petBoxDp = 82.dp
        val petSizePx = with(density) { petBoxDp.toPx() }
        val edgePadPx = with(density) { 8.dp.toPx() }
        val topSafePx = with(density) { 92.dp.toPx() }
        val bottomSafePx = with(density) { (if (currentRoute == "chat") 118.dp else 128.dp).toPx() } + imeBottomPx

        val targetX = when {
            isTucked && dockedRight -> screenW - petSizePx * 0.42f
            isTucked && !dockedRight -> -petSizePx * 0.58f
            dockedRight -> screenW - petSizePx - edgePadPx
            else -> edgePadPx
        }
        val maxY = (screenH - bottomSafePx - petSizePx).coerceAtLeast(topSafePx)
        val rawY = topSafePx + yFraction * (maxY - topSafePx).coerceAtLeast(0f)
        val safeTargetY = if (imeOpen) {
            minOf(rawY, (screenH * 0.24f).coerceIn(topSafePx, maxY))
        } else {
            rawY.coerceIn(topSafePx, maxY)
        }

        var dragOffsetX by remember { mutableFloatStateOf(0f) }
        var dragOffsetY by remember { mutableFloatStateOf(0f) }

        val curTargetX by rememberUpdatedState(targetX)
        val curSafeTargetY by rememberUpdatedState(safeTargetY)
        val curTopSafePx by rememberUpdatedState(topSafePx)
        val curMaxY by rememberUpdatedState(maxY)
        val curScreenW by rememberUpdatedState(screenW)

        val animatedX by animateFloatAsState(
            targetValue = if (isDragging) (targetX + dragOffsetX) else targetX,
            animationSpec = if (isDragging) tween(0) else spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow),
            label = "pet_pos_x",
        )
        val animatedY by animateFloatAsState(
            targetValue = if (isDragging) (safeTargetY + dragOffsetY).coerceIn(topSafePx * 0.6f, maxY) else safeTargetY,
            animationSpec = if (isDragging) tween(0) else spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow),
            label = "pet_pos_y",
        )

        val lastVisibleBubble = remember { mutableStateOf("") }
        if (bubbleText != null) lastVisibleBubble.value = bubbleText!!
        val showBubble = bubbleText != null && !isTucked && !imeOpen && !isDragging
        val bubbleWMaxPx = with(density) { 216.dp.toPx() }
        val bubbleX = if (dockedRight) {
            (animatedX - bubbleWMaxPx + petSizePx * 0.45f).coerceAtLeast(edgePadPx)
        } else {
            (animatedX + petSizePx * 0.55f).coerceAtMost(screenW - bubbleWMaxPx - edgePadPx)
        }
        val bubbleY = (animatedY - with(density) { 56.dp.toPx() }).coerceAtLeast(topSafePx * 0.7f)

        AnimatedVisibility(
            visible = showBubble,
            enter = scaleIn(initialScale = 0.78f, animationSpec = spring(Spring.DampingRatioMediumBouncy)) + fadeIn(tween(150)),
            exit = scaleOut(targetScale = 0.85f, animationSpec = tween(120)) + fadeOut(tween(120)),
            modifier = Modifier.offset { IntOffset(bubbleX.roundToInt(), bubbleY.roundToInt()) },
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 216.dp)
                    .clip(RoundedCornerShape(LoveRadius.R16))
                    .background(colors.surfacePrimary.copy(alpha = 0.96f))
                    .border(1.2.dp, colors.actionPrimary.copy(alpha = 0.80f), RoundedCornerShape(LoveRadius.R16))
                    .padding(horizontal = 11.dp, vertical = 7.dp),
            ) {
                Text(
                    text = lastVisibleBubble.value,
                    style = LoveTheme.type.caption4,
                    color = colors.textPrimary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Strict Isolated Hitbox for Mochi ONLY
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .offset { IntOffset(animatedX.roundToInt(), animatedY.roundToInt()) }
                .size(petBoxDp)
                .graphicsLayer {
                    val hopLift = hopAnim.value * 16.dp.toPx()
                    translationY = -hopLift
                    rotationZ = spinAnim.value + if (isDragging) 8f else 0f
                    alpha = if (isTucked) 0.84f else 1f
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            if (curIsTucked) {
                                isTucked = false
                                repository.haptics.lightTap()
                                repository.sfx.playPetBark()
                                pushBubble("Peek-a-boo! Missed you so much!")
                                triggerPetAnim("hop")
                            } else {
                                repository.haptics.lightTap()
                                repository.sfx.playPetBark()
                                dialogueSeed++
                                val line = CouplePetEngine.pickDialogue(
                                    trigger = "pet_tap",
                                    route = curRoute,
                                    stage = curLiveStats.stage,
                                    ageDays = curLiveStats.ageDays,
                                    petName = curPetState.name,
                                    partnerName = curProfile.partnerName,
                                    streakDays = curStreakDays,
                                    visualMood = curLiveStats.visualMood,
                                    hourOfDay = LocalTime.now().hour,
                                    discreetHealth = curProfile.discreetLockscreenNotifs,
                                    recentLines = recentLines.toSet(),
                                    seed = dialogueSeed,
                                )
                                pushBubble(line)
                                triggerPetAnim("hop")
                            }
                        },
                        onDoubleTap = {
                            if (curIsTucked) {
                                isTucked = false
                            } else {
                                val unlocked = CouplePetEngine.unlockedTricks(curLiveStats.stage)
                                val trick = unlocked[Math.floorMod(dialogueSeed++, unlocked.size)]
                                scope.launch { repository.playCouplePetTrick(trick) }
                            }
                        },
                        onLongPress = {
                            isTucked = false
                            repository.haptics.longPressPop()
                            repository.sfx.playPetHappy()
                            bubbleText = null
                            showCareSheet = true
                        },
                    )
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = {
                            isDragging = true
                            bubbleText = null
                            dragOffsetX = 0f
                            dragOffsetY = 0f
                            repository.haptics.tick()
                        },
                        onDragEnd = {
                            val finalX = curTargetX + dragOffsetX
                            val finalY = (curSafeTargetY + dragOffsetY).coerceIn(curTopSafePx, curMaxY)
                            val center = finalX + petSizePx * 0.5f
                            dockedRight = center >= curScreenW * 0.5f
                            isTucked = (finalX < -petSizePx * 0.18f) || (finalX > curScreenW - petSizePx * 0.82f)
                            yFraction = if (curMaxY > curTopSafePx) {
                                ((finalY - curTopSafePx) / (curMaxY - curTopSafePx)).coerceIn(0f, 1f)
                            } else 0.65f
                            isDragging = false
                            dragOffsetX = 0f
                            dragOffsetY = 0f
                            repository.haptics.tick()
                            if (isTucked) {
                                repository.showTopToast("${curPetState.name} tucked to edge · tap to pop back")
                            }
                        },
                        onDragCancel = {
                            isDragging = false
                            dragOffsetX = 0f
                            dragOffsetY = 0f
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            dragOffsetX += dragAmount.x
                            dragOffsetY += dragAmount.y
                        },
                    )
                },
        ) {
            CoupleDogCanvas(
                coat = PetBreedCoat.fromId(petState.coatId),
                stage = liveStats.stage,
                slots = equippedSlots,
                visualMood = liveStats.visualMood,
                facingLeft = dockedRight,
                isDragging = isDragging,
                isBlushing = isBlushing || activeActionTag == "rub",
                isExcited = activeActionTag != "idle",
                isStarEyes = activeActionTag == "treat" || activeActionTag == "celebrate",
                carryingLetter = activeActionTag == "delivery",
                heartBurstProgress = heartBurstAnim.value,
                size = 76.dp,
            )

            if (!isTucked) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .clip(RoundedCornerShape(LoveRadius.Full))
                        .background(colors.surfacePrimary.copy(alpha = 0.90f))
                        .border(1.dp, colors.actionPrimary.copy(alpha = 0.55f), RoundedCornerShape(LoveRadius.Full))
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = "${petState.name} · D${liveStats.ageDays}",
                        style = LoveTheme.type.caption5,
                        color = colors.textPrimary,
                        maxLines = 1,
                    )
                }
            }
        }
    }

    if (showCareSheet) {
        CouplePetCareSheet(
            petState = petState,
            liveStats = liveStats,
            equippedSlots = equippedSlots,
            partnerName = profile.partnerName,
            onHapticTick = { repository.haptics.tick() },
            onHapticPop = { repository.haptics.lightTap() },
            onBarkSfx = { repository.sfx.playPetBark() },
            onFeedTreat = { treat -> scope.launch { repository.feedCouplePetTreat(treat) } },
            onBellyCombo = { combo -> scope.launch { repository.recordCouplePetBellyCombo(combo) } },
            onFetchScore = { score -> scope.launch { repository.recordCouplePetFetchScore(score) } },
            onSendDelivery = { note -> scope.launch { repository.sendCouplePetLoveDelivery(note) } },
            onTrick = { trick -> scope.launch { repository.playCouplePetTrick(trick) } },
            onCustomizeSlots = { name, coatId, headId, neckId, eyeId ->
                scope.launch {
                    repository.customizeCouplePet(
                        name = name,
                        coatId = coatId,
                        headwearId = headId,
                        neckwearId = neckId,
                        eyewearId = eyeId,
                    )
                }
            },
            onTuck = {
                isTucked = true
                showCareSheet = false
                repository.showTopToast("${petState.name} is peeking from the side")
            },
            onDismiss = { showCareSheet = false },
        )
    }
}

/**
 * Illustrated storybook cel-shaded puppy rig:
 *  - Warm cocoa ink outlines, multi-stop radial/vertical fur gradients, fluffy cheek & crown tufts,
 *    layered velvety inner ears, glossy anime puppy eyes with amber lower iris + dual white star glints,
 *    heart-shaped specular nose, cute toe beans, and 3 layered wardrobe slots!
 */
@Composable
fun CoupleDogCanvas(
    coat: PetBreedCoat,
    stage: PetStage,
    slots: EquippedPetSlots,
    visualMood: PetMoodVisual,
    facingLeft: Boolean = true,
    isDragging: Boolean = false,
    isBlushing: Boolean = false,
    isExcited: Boolean = false,
    isStarEyes: Boolean = false,
    carryingLetter: Boolean = false,
    heartBurstProgress: Float = 0f,
    size: Dp = 76.dp,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = LoveTheme.reducedMotion
    val phase = if (reducedMotion) {
        0f
    } else {
        val infinite = rememberInfiniteTransition(label = "dog_idle_anim")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
            label = "dog_phase",
        ).value
    }

    val outlineInk = Color(0xFF3A241E)
    val primaryCoat = Color(coat.primaryHex)
    val highlightCoat = Color(coat.highlightHex)
    val shadowCoat = Color(coat.shadowHex)
    val bellyCoat = Color(coat.bellyHex)
    val earCoat = Color(coat.earHex)
    val innerEarPink = Color(0xFFF6A7BC)
    val blushPink = Color(0xFFFF789F)
    val accentHeart = LoveTheme.colors.actionPrimary

    val tailPath = remember { Path() }
    val earPath = remember { Path() }
    val innerEarPath = remember { Path() }
    val headPath = remember { Path() }
    val ruffPath = remember { Path() }
    val capePath = remember { Path() }
    val heartPath = remember { Path() }
    val crownPath = remember { Path() }
    val sparklePath = remember { Path() }

    Canvas(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                val s = stage.sizeScale
                scaleX = if (facingLeft) s else -s
                scaleY = s
            },
    ) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.50f
        val cy = h * 0.55f
        val inkWidth = (w * 0.028f).coerceAtLeast(1.8f)
        val inkStroke = Stroke(width = inkWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val fineInkStroke = Stroke(width = inkWidth * 0.78f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        val breathe = if (reducedMotion) 0f else sin(phase.toDouble()).toFloat() * h * 0.017f
        val wagSpeed = if (isExcited || visualMood == PetMoodVisual.ECSTATIC) 5.0 else if (visualMood == PetMoodVisual.SLEEPY) 1.0 else 3.0
        val wagDeg = if (reducedMotion) 0f else sin((phase * wagSpeed).toDouble()).toFloat() * (if (isExcited) 28f else 15f)
        val earTwitch = if (reducedMotion) 0f else if (sin((phase * 1.5f).toDouble()) > 0.88) 11f else 0f
        val isBlinking = !reducedMotion && sin((phase * 0.9f).toDouble()) > 0.962

        // 1) Back Auras (Starlight Aura or Stage 6 Soulmate Glow or Heart Aura)
        if (slots.eyewearAura == PetAccessory.STAR_AURA || stage == PetStage.SOULMATE_HOUND) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFFDF7A).copy(alpha = 0.34f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = w * 0.48f,
                ),
                radius = w * 0.48f,
                center = Offset(cx, cy),
            )
            for (i in 0 until 5) {
                val a = phase + i * (2f * PI.toFloat() / 5f)
                val ox = cx + cos(a.toDouble()).toFloat() * w * 0.43f
                val oy = cy + sin(a.toDouble()).toFloat() * h * 0.36f
                drawSparkleStar(sparklePath, Offset(ox, oy), w * 0.042f, Color(0xFFFFEA99))
            }
        }
        if (slots.eyewearAura == PetAccessory.HEART_AURA) {
            for (i in 0 until 4) {
                val a = phase * 0.8f + i * (PI.toFloat() / 2f)
                val ox = cx + cos(a.toDouble()).toFloat() * w * 0.42f
                val oy = cy - h * 0.04f + sin(a.toDouble()).toFloat() * h * 0.30f
                drawMiniHeart(heartPath, Offset(ox, oy), w * 0.045f, accentHeart.copy(alpha = 0.82f))
            }
        }

        // 2) Soft Warm Ground Shadow
        if (!isDragging) {
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF1F1316).copy(alpha = 0.34f), Color.Transparent),
                    center = Offset(cx, h * 0.85f),
                    radius = w * 0.32f,
                ),
                topLeft = Offset(cx - w * 0.30f, h * 0.79f),
                size = Size(w * 0.60f, h * 0.13f),
            )
        }

        // 3) Love Cape (behind body & tail!)
        if (slots.neckwear == PetAccessory.LOVE_CAPE) {
            val flutter = if (reducedMotion) 0f else sin((phase * 2.5f).toDouble()).toFloat() * w * 0.03f
            capePath.reset()
            capePath.moveTo(cx - w * 0.05f, cy + h * 0.02f + breathe)
            capePath.cubicTo(
                cx + w * 0.20f, cy + h * 0.02f + breathe,
                cx + w * 0.36f + flutter, cy + h * 0.14f + breathe,
                cx + w * 0.30f + flutter, cy + h * 0.28f + breathe,
            )
            capePath.lineTo(cx + w * 0.06f, cy + h * 0.25f + breathe)
            capePath.close()
            drawPath(
                path = capePath,
                brush = Brush.linearGradient(listOf(Color(0xFFE64974), Color(0xFFB82A53))),
            )
            drawPath(path = capePath, color = outlineInk, style = fineInkStroke)
        }

        // 4) Lush Curled Plush Tail with Cel Outline & Cream Tip
        val tailPivot = Offset(cx + w * 0.19f, cy + h * 0.10f + breathe)
        rotate(degrees = wagDeg, pivot = tailPivot) {
            tailPath.reset()
            tailPath.moveTo(tailPivot.x - w * 0.02f, tailPivot.y + h * 0.02f)
            tailPath.cubicTo(
                tailPivot.x + w * 0.23f, tailPivot.y - h * 0.01f,
                tailPivot.x + w * 0.27f, tailPivot.y - h * 0.26f,
                tailPivot.x + w * 0.09f, tailPivot.y - h * 0.24f,
            )
            tailPath.cubicTo(
                tailPivot.x + w * 0.01f, tailPivot.y - h * 0.22f,
                tailPivot.x + w * 0.06f, tailPivot.y - h * 0.10f,
                tailPivot.x - w * 0.01f, tailPivot.y - h * 0.05f,
            )
            tailPath.close()
            drawPath(
                path = tailPath,
                brush = Brush.linearGradient(
                    colors = listOf(highlightCoat, primaryCoat, shadowCoat),
                    start = Offset(tailPivot.x + w * 0.18f, tailPivot.y - h * 0.24f),
                    end = Offset(tailPivot.x, tailPivot.y + h * 0.02f),
                ),
            )
            // Soft cream tail tip
            drawCircle(
                color = bellyCoat,
                radius = w * 0.062f,
                center = Offset(tailPivot.x + w * 0.12f, tailPivot.y - h * 0.20f),
            )
            drawPath(path = tailPath, color = outlineInk, style = inkStroke)
        }

        // 5) Plump Cel-Shaded Torso
        val bodyTopLeft = Offset(cx - w * 0.22f, cy - h * 0.01f + breathe)
        val bodySize = Size(w * 0.45f, h * 0.33f)
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(highlightCoat, primaryCoat, shadowCoat),
                center = Offset(cx - w * 0.06f, cy + h * 0.08f + breathe),
                radius = w * 0.30f,
            ),
            topLeft = bodyTopLeft,
            size = bodySize,
        )
        // Scalloped Fluffy Chest Ruff (grows fuller from Stage 3+)
        val ruffScale = if (stage.level >= PetStage.FLUFFY_JUNIOR.level) 1.16f else 0.92f
        ruffPath.reset()
        val rTop = cy + h * 0.03f + breathe
        ruffPath.moveTo(cx - w * 0.14f * ruffScale, rTop)
        ruffPath.cubicTo(cx - w * 0.17f * ruffScale, rTop + h * 0.12f, cx - w * 0.10f * ruffScale, rTop + h * 0.21f, cx - w * 0.04f, rTop + h * 0.20f)
        ruffPath.cubicTo(cx + w * 0.01f, rTop + h * 0.24f, cx + w * 0.08f * ruffScale, rTop + h * 0.21f, cx + w * 0.10f * ruffScale, rTop + h * 0.13f)
        ruffPath.cubicTo(cx + w * 0.13f * ruffScale, rTop + h * 0.06f, cx + w * 0.09f * ruffScale, rTop, cx - w * 0.14f * ruffScale, rTop)
        ruffPath.close()
        drawPath(path = ruffPath, color = bellyCoat)
        drawOval(color = outlineInk, topLeft = bodyTopLeft, size = bodySize, style = inkStroke)

        // 6) Cute Stubby Paws with Tiny Pink Toe Beans!
        val pawY = if (isDragging) cy + h * 0.29f else cy + h * 0.245f
        val pawSwing = if (isDragging && !reducedMotion) sin((phase * 4.5f).toDouble()).toFloat() * w * 0.04f else 0f
        listOf(cx - w * 0.19f + pawSwing, cx + w * 0.05f - pawSwing).forEach { px ->
            val pSize = Size(w * 0.135f, h * 0.105f)
            drawOval(color = bellyCoat, topLeft = Offset(px, pawY), size = pSize)
            drawOval(color = outlineInk, topLeft = Offset(px, pawY), size = pSize, style = fineInkStroke)
            // Tiny pink toe bean pads
            val beanY = pawY + pSize.height * 0.58f
            drawCircle(color = innerEarPink, radius = w * 0.017f, center = Offset(px + pSize.width * 0.34f, beanY))
            drawCircle(color = innerEarPink, radius = w * 0.019f, center = Offset(px + pSize.width * 0.54f, beanY + h * 0.008f))
            drawCircle(color = innerEarPink, radius = w * 0.016f, center = Offset(px + pSize.width * 0.72f, beanY))
        }

        // 7) Neckwear Slot (Collar, Bandana, Knit Scarf, Velvet Bowtie)
        drawNeckwear(
            neckwear = slots.neckwear,
            stage = stage,
            cx = cx,
            cy = cy + breathe,
            w = w,
            h = h,
            accentHeart = accentHeart,
            outlineInk = outlineInk,
            fineStroke = fineInkStroke,
            tempPath = earPath,
            heartPath = heartPath,
        )

        // 8) Illustrated Puppy Head (with Fluffy Cheek Tufts & Crown Cowlick!)
        val headCx = cx - w * 0.025f
        val headCy = cy - h * 0.155f + breathe * 0.85f
        val headRx = w * 0.275f
        val headRy = h * 0.235f

        val isPerky = coat.earStyle == PetEarStyle.POINTED_PLUSH && stage.level >= PetStage.BOUNCY_PUP.level
        // Left & Right Illustrated Layered Ears
        drawIllustratedEar(
            isLeft = true,
            isPerky = isPerky,
            pivot = Offset(headCx - headRx * 0.64f, headCy - headRy * 0.56f),
            rotation = (if (isPerky) -16f else -22f) - earTwitch,
            w = w,
            h = h,
            outerColor = earCoat,
            highlightColor = highlightCoat,
            innerPink = innerEarPink,
            outlineInk = outlineInk,
            inkStroke = inkStroke,
            outerPath = earPath,
            innerPath = innerEarPath,
        )
        drawIllustratedEar(
            isLeft = false,
            isPerky = isPerky,
            pivot = Offset(headCx + headRx * 0.66f, headCy - headRy * 0.56f),
            rotation = (if (isPerky) 16f else 22f) + earTwitch,
            w = w,
            h = h,
            outerColor = earCoat,
            highlightColor = highlightCoat,
            innerPink = innerEarPink,
            outlineInk = outlineInk,
            inkStroke = inkStroke,
            outerPath = earPath,
            innerPath = innerEarPath,
        )

        // Head Contour Path (plump cheeks + cute top fur tuft!)
        headPath.reset()
        headPath.moveTo(headCx - headRx * 0.20f, headCy - headRy * 0.96f)
        // Little crown hair tuft
        headPath.quadraticTo(headCx - headRx * 0.04f, headCy - headRy * 1.15f, headCx + headRx * 0.08f, headCy - headRy * 0.97f)
        headPath.quadraticTo(headCx + headRx * 0.18f, headCy - headRy * 1.07f, headCx + headRx * 0.24f, headCy - headRy * 0.93f)
        // Right forehead -> fluffy right cheek bulge
        headPath.cubicTo(
            headCx + headRx * 0.88f, headCy - headRy * 0.82f,
            headCx + headRx * 1.12f, headCy - headRy * 0.04f,
            headCx + headRx * 0.98f, headCy + headRy * 0.44f,
        )
        // Rounded fluffy chin
        headPath.cubicTo(
            headCx + headRx * 0.78f, headCy + headRy * 1.02f,
            headCx - headRx * 0.78f, headCy + headRy * 1.02f,
            headCx - headRx * 0.98f, headCy + headRy * 0.44f,
        )
        // Fluffy left cheek -> forehead
        headPath.cubicTo(
            headCx - headRx * 1.12f, headCy - headRy * 0.04f,
            headCx - headRx * 0.88f, headCy - headRy * 0.82f,
            headCx - headRx * 0.20f, headCy - headRy * 0.96f,
        )
        headPath.close()

        // Multi-stop cel fur shading on head
        drawPath(
            path = headPath,
            brush = Brush.radialGradient(
                colors = listOf(highlightCoat, primaryCoat, shadowCoat),
                center = Offset(headCx - headRx * 0.22f, headCy - headRy * 0.35f),
                radius = headRx * 1.45f,
            ),
        )

        // Plush Cream Shiba/Corgi Mask & Heart-Shaped Lower Face
        drawOval(
            color = bellyCoat,
            topLeft = Offset(headCx - headRx * 0.84f, headCy - headRy * 0.02f),
            size = Size(headRx * 1.62f, headRy * 0.98f),
        )
        // Cute expressive Shiba eyebrow beans
        drawOval(
            color = bellyCoat,
            topLeft = Offset(headCx - headRx * 0.50f, headCy - headRy * 0.44f),
            size = Size(w * 0.072f, h * 0.046f),
        )
        drawOval(
            color = bellyCoat,
            topLeft = Offset(headCx + headRx * 0.16f, headCy - headRy * 0.44f),
            size = Size(w * 0.072f, h * 0.046f),
        )

        // Cel-ink outline around head
        drawPath(path = headPath, color = outlineInk, style = inkStroke)

        // Rosy Blushing Cheeks (with cute diagonal anime blush hatch lines!)
        val blushAlpha = if (isBlushing || visualMood == PetMoodVisual.ECSTATIC || slots.eyewearAura == PetAccessory.SPARKLE_CHEEKS) 0.72f else 0.36f
        val leftBlush = Offset(headCx - headRx * 0.74f, headCy + headRy * 0.22f)
        val rightBlush = Offset(headCx + headRx * 0.46f, headCy + headRy * 0.22f)
        drawOval(
            brush = Brush.radialGradient(listOf(blushPink.copy(alpha = blushAlpha), Color.Transparent), center = leftBlush, radius = w * 0.075f),
            topLeft = Offset(leftBlush.x - w * 0.07f, leftBlush.y - h * 0.045f),
            size = Size(w * 0.14f, h * 0.09f),
        )
        drawOval(
            brush = Brush.radialGradient(listOf(blushPink.copy(alpha = blushAlpha), Color.Transparent), center = rightBlush, radius = w * 0.075f),
            topLeft = Offset(rightBlush.x - w * 0.07f, rightBlush.y - h * 0.045f),
            size = Size(w * 0.14f, h * 0.09f),
        )
        if (slots.eyewearAura == PetAccessory.SPARKLE_CHEEKS || isBlushing) {
            drawSparkleStar(sparklePath, Offset(leftBlush.x - w * 0.03f, leftBlush.y - h * 0.02f), w * 0.026f, Color(0xFFFFF4B8))
            drawSparkleStar(sparklePath, Offset(rightBlush.x + w * 0.03f, rightBlush.y - h * 0.02f), w * 0.026f, Color(0xFFFFF4B8))
        }

        // 9) Glossy Expressive Anime Puppy Eyes
        val leftEyeX = headCx - headRx * 0.40f
        val rightEyeX = headCx + headRx * 0.26f
        val eyeY = headCy - headRy * 0.03f
        val eyeStroke = Stroke(width = w * 0.036f, cap = StrokeCap.Round)
        when {
            isBlushing || visualMood == PetMoodVisual.ECSTATIC -> {
                // Joyful curved ^ ^ smiling eyes
                drawArc(
                    color = outlineInk,
                    startAngle = 198f,
                    sweepAngle = 144f,
                    useCenter = false,
                    topLeft = Offset(leftEyeX - w * 0.062f, eyeY - h * 0.045f),
                    size = Size(w * 0.124f, h * 0.095f),
                    style = eyeStroke,
                )
                drawArc(
                    color = outlineInk,
                    startAngle = 198f,
                    sweepAngle = 144f,
                    useCenter = false,
                    topLeft = Offset(rightEyeX - w * 0.062f, eyeY - h * 0.045f),
                    size = Size(w * 0.124f, h * 0.095f),
                    style = eyeStroke,
                )
            }
            isBlinking || visualMood == PetMoodVisual.SLEEPY -> {
                drawArc(
                    color = outlineInk,
                    startAngle = 18f,
                    sweepAngle = 144f,
                    useCenter = false,
                    topLeft = Offset(leftEyeX - w * 0.06f, eyeY - h * 0.025f),
                    size = Size(w * 0.12f, h * 0.072f),
                    style = eyeStroke,
                )
                drawArc(
                    color = outlineInk,
                    startAngle = 18f,
                    sweepAngle = 144f,
                    useCenter = false,
                    topLeft = Offset(rightEyeX - w * 0.06f, eyeY - h * 0.025f),
                    size = Size(w * 0.12f, h * 0.072f),
                    style = eyeStroke,
                )
            }
            else -> {
                // Glossy multi-layered puppy eyes with warm amber lower iris + dual star catchlights!
                val eyeRx = w * 0.060f
                val eyeRy = h * 0.066f
                listOf(leftEyeX, rightEyeX).forEach { ex ->
                    drawOval(
                        color = Color(0xFF281917),
                        topLeft = Offset(ex - eyeRx, eyeY - eyeRy),
                        size = Size(eyeRx * 2f, eyeRy * 2f),
                    )
                    // Warm golden-amber lower iris crescent glow
                    drawArc(
                        color = Color(0xFFB76E36).copy(alpha = 0.72f),
                        startAngle = 22f,
                        sweepAngle = 136f,
                        useCenter = false,
                        topLeft = Offset(ex - eyeRx * 0.68f, eyeY - eyeRy * 0.42f),
                        size = Size(eyeRx * 1.36f, eyeRy * 1.20f),
                        style = Stroke(width = w * 0.018f, cap = StrokeCap.Round),
                    )
                    // Big crisp white top-left catchlight
                    if (isStarEyes) {
                        drawSparkleStar(sparklePath, Offset(ex, eyeY), eyeRx * 0.72f, Color(0xFFFFF1A8))
                    } else {
                        drawCircle(
                            color = Color.White,
                            radius = eyeRx * 0.42f,
                            center = Offset(ex - eyeRx * 0.28f, eyeY - eyeRy * 0.30f),
                        )
                        // Tiny bottom-right secondary sparkle glint
                        drawCircle(
                            color = Color.White.copy(alpha = 0.90f),
                            radius = eyeRx * 0.18f,
                            center = Offset(ex + eyeRx * 0.32f, eyeY + eyeRy * 0.26f),
                        )
                    }
                }
            }
        }

        // 10) Glossy Heart-Shaped Button Nose + :3 Muzzle + Happy Tongue
        val noseX = headCx - headRx * 0.07f
        val noseY = headCy + headRy * 0.24f
        drawOval(
            color = outlineInk,
            topLeft = Offset(noseX - w * 0.050f, noseY - h * 0.032f),
            size = Size(w * 0.100f, h * 0.064f),
        )
        // Specular shine dot on nose
        drawOval(
            color = Color.White.copy(alpha = 0.72f),
            topLeft = Offset(noseX - w * 0.028f, noseY - h * 0.022f),
            size = Size(w * 0.034f, h * 0.018f),
        )
        // Little :3 smile
        drawArc(
            color = outlineInk,
            startAngle = 12f,
            sweepAngle = 152f,
            useCenter = false,
            topLeft = Offset(noseX - w * 0.088f, noseY + h * 0.012f),
            size = Size(w * 0.090f, h * 0.072f),
            style = Stroke(width = w * 0.025f, cap = StrokeCap.Round),
        )
        drawArc(
            color = outlineInk,
            startAngle = 16f,
            sweepAngle = 152f,
            useCenter = false,
            topLeft = Offset(noseX - w * 0.002f, noseY + h * 0.012f),
            size = Size(w * 0.090f, h * 0.072f),
            style = Stroke(width = w * 0.025f, cap = StrokeCap.Round),
        )
        if (isExcited || isBlushing || visualMood == PetMoodVisual.ECSTATIC) {
            drawOval(
                color = Color(0xFFFF6D8D),
                topLeft = Offset(noseX - w * 0.038f, noseY + h * 0.062f),
                size = Size(w * 0.076f, h * 0.086f),
            )
            drawOval(
                color = outlineInk,
                topLeft = Offset(noseX - w * 0.038f, noseY + h * 0.062f),
                size = Size(w * 0.076f, h * 0.086f),
                style = Stroke(width = w * 0.016f),
            )
            drawLine(
                color = Color(0xFFD94A6B),
                start = Offset(noseX, noseY + h * 0.075f),
                end = Offset(noseX, noseY + h * 0.125f),
                strokeWidth = w * 0.013f,
                cap = StrokeCap.Round,
            )
        }

        // 11) Eyewear Slot (Round Glasses / Heart Shades)
        when (slots.eyewearAura) {
            PetAccessory.ROUND_GLASSES -> {
                val frame = Color(0xFFD9A64C)
                val glassStroke = Stroke(width = w * 0.026f)
                listOf(leftEyeX, rightEyeX).forEach { ex ->
                    drawCircle(color = Color.White.copy(alpha = 0.22f), radius = w * 0.092f, center = Offset(ex, eyeY))
                    drawCircle(color = frame, radius = w * 0.092f, center = Offset(ex, eyeY), style = glassStroke)
                    drawLine(
                        color = Color.White.copy(alpha = 0.65f),
                        start = Offset(ex - w * 0.045f, eyeY - h * 0.045f),
                        end = Offset(ex - w * 0.015f, eyeY - h * 0.065f),
                        strokeWidth = w * 0.016f,
                        cap = StrokeCap.Round,
                    )
                }
                drawLine(
                    color = frame,
                    start = Offset(leftEyeX + w * 0.092f, eyeY),
                    end = Offset(rightEyeX - w * 0.092f, eyeY),
                    strokeWidth = w * 0.024f,
                )
            }
            PetAccessory.HEART_SHADES -> {
                val shadePink = Color(0xFFE84A7A)
                listOf(leftEyeX, rightEyeX).forEach { ex ->
                    drawMiniHeart(heartPath, Offset(ex, eyeY), w * 0.105f, shadePink.copy(alpha = 0.86f))
                    drawPath(path = heartPath, color = Color.White, style = Stroke(width = w * 0.018f))
                }
                drawLine(
                    color = Color.White,
                    start = Offset(leftEyeX + w * 0.08f, eyeY - h * 0.01f),
                    end = Offset(rightEyeX - w * 0.08f, eyeY - h * 0.01f),
                    strokeWidth = w * 0.022f,
                )
            }
            else -> Unit
        }

        // 12) Headwear Slot (Rose Bow, Cozy Beret, Sprout Leaf, Flower Crown, Star Crown, Halo)
        drawHeadwear(
            headwear = slots.headwear,
            headCx = headCx,
            headCy = headCy,
            headRx = headRx,
            headRy = headRy,
            w = w,
            h = h,
            accentHeart = accentHeart,
            outlineInk = outlineInk,
            fineStroke = fineInkStroke,
            crownPath = crownPath,
        )

        // 13) Paw-Mail Delivery Envelope beside paw when sending/receiving a note!
        if (carryingLetter) {
            val envX = cx - w * 0.34f
            val envY = cy + h * 0.10f + breathe
            val envW = w * 0.22f
            val envH = h * 0.15f
            drawRoundRect(
                color = Color(0xFFFFF5F7),
                topLeft = Offset(envX, envY),
                size = Size(envW, envH),
                cornerRadius = CornerRadius(w * 0.03f, w * 0.03f),
            )
            drawRoundRect(
                color = outlineInk,
                topLeft = Offset(envX, envY),
                size = Size(envW, envH),
                cornerRadius = CornerRadius(w * 0.03f, w * 0.03f),
                style = fineInkStroke,
            )
            drawLine(outlineInk, Offset(envX, envY + h * 0.02f), Offset(envX + envW * 0.5f, envY + envH * 0.56f), strokeWidth = w * 0.018f)
            drawLine(outlineInk, Offset(envX + envW, envY + h * 0.02f), Offset(envX + envW * 0.5f, envY + envH * 0.56f), strokeWidth = w * 0.018f)
            drawMiniHeart(heartPath, Offset(envX + envW * 0.5f, envY + envH * 0.56f), w * 0.036f, accentHeart)
        }

        // 14) Floating Sleepy Bubble Dots when Sleepy
        if (visualMood == PetMoodVisual.SLEEPY && !isExcited) {
            val floatOff = if (reducedMotion) 0f else sin(phase.toDouble()).toFloat() * h * 0.03f
            drawCircle(
                color = Color(0xFFB8C5FF).copy(alpha = 0.72f),
                radius = w * 0.032f,
                center = Offset(headCx - headRx * 0.75f, headCy - headRy * 0.85f + floatOff),
            )
            drawCircle(
                color = Color(0xFFD6DEFF).copy(alpha = 0.55f),
                radius = w * 0.020f,
                center = Offset(headCx - headRx * 0.96f, headCy - headRy * 1.08f - floatOff),
            )
        }

        // 15) Floating Heart Burst Particles on Tap / Pet / Treat
        if (heartBurstProgress in 0.02f..0.98f) {
            val fade = (1f - heartBurstProgress).coerceIn(0f, 1f)
            for (i in 0 until 6) {
                val spreadX = (i - 2.5f) * w * 0.13f * (0.4f + heartBurstProgress)
                val riseY = -h * (0.28f + heartBurstProgress * (0.38f + (i % 2) * 0.14f))
                val hx = headCx + spreadX
                val hy = headCy + riseY
                val hs = w * 0.062f * (1f - heartBurstProgress * 0.35f)
                drawMiniHeart(
                    heartPath,
                    Offset(hx, hy),
                    hs,
                    (if (i % 2 == 0) accentHeart else Color(0xFFFFD166)).copy(alpha = fade),
                )
            }
        }
    }
}

private fun DrawScope.drawIllustratedEar(
    isLeft: Boolean,
    isPerky: Boolean,
    pivot: Offset,
    rotation: Float,
    w: Float,
    h: Float,
    outerColor: Color,
    highlightColor: Color,
    innerPink: Color,
    outlineInk: Color,
    inkStroke: Stroke,
    outerPath: Path,
    innerPath: Path,
) {
    rotate(degrees = rotation, pivot = pivot) {
        if (isPerky) {
            outerPath.reset()
            innerPath.reset()
            val dir = if (isLeft) -1f else 1f
            outerPath.moveTo(pivot.x - w * 0.075f * dir, pivot.y + h * 0.06f)
            outerPath.quadraticTo(pivot.x + w * 0.01f * dir, pivot.y - h * 0.22f, pivot.x + w * 0.05f * dir, pivot.y - h * 0.19f)
            outerPath.quadraticTo(pivot.x + w * 0.12f * dir, pivot.y - h * 0.05f, pivot.x + w * 0.095f * dir, pivot.y + h * 0.09f)
            outerPath.close()

            innerPath.moveTo(pivot.x - w * 0.035f * dir, pivot.y + h * 0.03f)
            innerPath.quadraticTo(pivot.x + w * 0.015f * dir, pivot.y - h * 0.14f, pivot.x + w * 0.042f * dir, pivot.y - h * 0.12f)
            innerPath.quadraticTo(pivot.x + w * 0.075f * dir, pivot.y - h * 0.02f, pivot.x + w * 0.052f * dir, pivot.y + h * 0.05f)
            innerPath.close()

            drawPath(
                path = outerPath,
                brush = Brush.verticalGradient(listOf(highlightColor, outerColor)),
            )
            drawPath(path = innerPath, color = innerPink)
            drawPath(path = outerPath, color = outlineInk, style = inkStroke)
        } else {
            // Soft velvety floppy puppy ear
            val earW = w * 0.165f
            val earH = h * 0.245f
            val topLeft = if (isLeft) Offset(pivot.x - earW * 0.72f, pivot.y - h * 0.03f) else Offset(pivot.x - earW * 0.28f, pivot.y - h * 0.03f)
            drawOval(
                brush = Brush.verticalGradient(listOf(highlightColor, outerColor)),
                topLeft = topLeft,
                size = Size(earW, earH),
            )
            drawOval(
                color = innerPink.copy(alpha = 0.65f),
                topLeft = Offset(topLeft.x + earW * 0.24f, topLeft.y + earH * 0.24f),
                size = Size(earW * 0.52f, earH * 0.58f),
            )
            drawOval(color = outlineInk, topLeft = topLeft, size = Size(earW, earH), style = inkStroke)
        }
    }
}

private fun DrawScope.drawNeckwear(
    neckwear: PetAccessory?,
    stage: PetStage,
    cx: Float,
    cy: Float,
    w: Float,
    h: Float,
    accentHeart: Color,
    outlineInk: Color,
    fineStroke: Stroke,
    tempPath: Path,
    heartPath: Path,
) {
    val effective = neckwear ?: if (stage.level >= PetStage.PLAYFUL_PUP.level) PetAccessory.PEARL_BELL else null
    when (effective) {
        PetAccessory.PEARL_BELL -> {
            drawRoundRect(
                color = Color(0xFFE86A86),
                topLeft = Offset(cx - w * 0.17f, cy + h * 0.015f),
                size = Size(w * 0.32f, h * 0.058f),
                cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
            )
            drawRoundRect(
                color = outlineInk,
                topLeft = Offset(cx - w * 0.17f, cy + h * 0.015f),
                size = Size(w * 0.32f, h * 0.058f),
                cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
                style = fineStroke,
            )
            drawCircle(color = Color(0xFFFFD464), radius = w * 0.040f, center = Offset(cx - w * 0.01f, cy + h * 0.085f))
            drawCircle(color = outlineInk, radius = w * 0.040f, center = Offset(cx - w * 0.01f, cy + h * 0.085f), style = fineStroke)
            drawCircle(color = Color.White.copy(alpha = 0.75f), radius = w * 0.012f, center = Offset(cx - w * 0.022f, cy + h * 0.072f))
        }
        PetAccessory.HEART_BANDANA -> {
            drawRoundRect(
                color = accentHeart,
                topLeft = Offset(cx - w * 0.18f, cy + h * 0.012f),
                size = Size(w * 0.34f, h * 0.056f),
                cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
            )
            val bibY = cy + h * 0.052f
            tempPath.reset()
            tempPath.moveTo(cx - w * 0.13f, bibY)
            tempPath.lineTo(cx + w * 0.11f, bibY)
            tempPath.lineTo(cx - w * 0.01f, bibY + h * 0.125f)
            tempPath.close()
            drawPath(path = tempPath, color = accentHeart)
            drawPath(path = tempPath, color = outlineInk, style = fineStroke)
            drawMiniHeart(heartPath, Offset(cx - w * 0.01f, bibY + h * 0.046f), w * 0.036f, Color(0xFFFFF0F5))
        }
        PetAccessory.COZY_SCARF -> {
            drawRoundRect(
                color = Color(0xFF56B4D3),
                topLeft = Offset(cx - w * 0.20f, cy + h * 0.005f),
                size = Size(w * 0.38f, h * 0.085f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
            )
            drawRoundRect(
                color = outlineInk,
                topLeft = Offset(cx - w * 0.20f, cy + h * 0.005f),
                size = Size(w * 0.38f, h * 0.085f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
                style = fineStroke,
            )
            // Hanging scarf tail with cream stripe
            drawRoundRect(
                color = Color(0xFF479BB8),
                topLeft = Offset(cx + w * 0.06f, cy + h * 0.07f),
                size = Size(w * 0.095f, h * 0.155f),
                cornerRadius = CornerRadius(w * 0.03f, w * 0.03f),
            )
            drawRect(color = Color(0xFFFFE5A3), topLeft = Offset(cx + w * 0.065f, cy + h * 0.16f), size = Size(w * 0.085f, h * 0.025f))
            drawRoundRect(
                color = outlineInk,
                topLeft = Offset(cx + w * 0.06f, cy + h * 0.07f),
                size = Size(w * 0.095f, h * 0.155f),
                cornerRadius = CornerRadius(w * 0.03f, w * 0.03f),
                style = fineStroke,
            )
        }
        PetAccessory.VELVET_BOWTIE -> {
            val bx = cx - w * 0.01f
            val by = cy + h * 0.065f
            tempPath.reset()
            tempPath.moveTo(bx, by)
            tempPath.lineTo(bx - w * 0.11f, by - h * 0.055f)
            tempPath.lineTo(bx - w * 0.11f, by + h * 0.055f)
            tempPath.close()
            tempPath.moveTo(bx, by)
            tempPath.lineTo(bx + w * 0.11f, by - h * 0.055f)
            tempPath.lineTo(bx + w * 0.11f, by + h * 0.055f)
            tempPath.close()
            drawPath(path = tempPath, color = Color(0xFFB52B5B))
            drawPath(path = tempPath, color = outlineInk, style = fineStroke)
            drawCircle(color = Color(0xFFE6497A), radius = w * 0.032f, center = Offset(bx, by))
            drawCircle(color = outlineInk, radius = w * 0.032f, center = Offset(bx, by), style = fineStroke)
        }
        else -> Unit
    }
}

private fun DrawScope.drawHeadwear(
    headwear: PetAccessory?,
    headCx: Float,
    headCy: Float,
    headRx: Float,
    headRy: Float,
    w: Float,
    h: Float,
    accentHeart: Color,
    outlineInk: Color,
    fineStroke: Stroke,
    crownPath: Path,
) {
    when (headwear) {
        PetAccessory.TINY_BOW -> {
            val bx = headCx + headRx * 0.34f
            val by = headCy - headRy * 0.86f
            crownPath.reset()
            crownPath.moveTo(bx, by)
            crownPath.lineTo(bx - w * 0.09f, by - h * 0.055f)
            crownPath.lineTo(bx - w * 0.08f, by + h * 0.045f)
            crownPath.close()
            crownPath.moveTo(bx, by)
            crownPath.lineTo(bx + w * 0.09f, by - h * 0.055f)
            crownPath.lineTo(bx + w * 0.08f, by + h * 0.045f)
            crownPath.close()
            drawPath(path = crownPath, color = accentHeart)
            drawPath(path = crownPath, color = outlineInk, style = fineStroke)
            drawCircle(color = Color(0xFFFFD1E0), radius = w * 0.028f, center = Offset(bx, by))
            drawCircle(color = outlineInk, radius = w * 0.028f, center = Offset(bx, by), style = fineStroke)
        }
        PetAccessory.COZY_BERET -> {
            val beretCenter = Offset(headCx + headRx * 0.06f, headCy - headRy * 0.94f)
            rotate(degrees = 10f, pivot = beretCenter) {
                drawOval(
                    brush = Brush.verticalGradient(listOf(Color(0xFFE05779), Color(0xFFB23456))),
                    topLeft = Offset(beretCenter.x - w * 0.19f, beretCenter.y - h * 0.085f),
                    size = Size(w * 0.38f, h * 0.145f),
                )
                drawOval(
                    color = outlineInk,
                    topLeft = Offset(beretCenter.x - w * 0.19f, beretCenter.y - h * 0.085f),
                    size = Size(w * 0.38f, h * 0.145f),
                    style = fineStroke,
                )
                drawLine(
                    color = outlineInk,
                    start = Offset(beretCenter.x, beretCenter.y - h * 0.085f),
                    end = Offset(beretCenter.x + w * 0.025f, beretCenter.y - h * 0.135f),
                    strokeWidth = w * 0.026f,
                    cap = StrokeCap.Round,
                )
            }
        }
        PetAccessory.SPROUT_LEAF -> {
            val stemX = headCx
            val stemY = headCy - headRy * 0.98f
            drawLine(
                color = Color(0xFF479C5E),
                start = Offset(stemX, stemY + h * 0.05f),
                end = Offset(stemX, stemY - h * 0.10f),
                strokeWidth = w * 0.030f,
                cap = StrokeCap.Round,
            )
            drawOval(color = Color(0xFF72DA84), topLeft = Offset(stemX - w * 0.12f, stemY - h * 0.15f), size = Size(w * 0.12f, h * 0.075f))
            drawOval(color = outlineInk, topLeft = Offset(stemX - w * 0.12f, stemY - h * 0.15f), size = Size(w * 0.12f, h * 0.075f), style = fineStroke)
            drawOval(color = Color(0xFF56BD6E), topLeft = Offset(stemX, stemY - h * 0.13f), size = Size(w * 0.12f, h * 0.075f))
            drawOval(color = outlineInk, topLeft = Offset(stemX, stemY - h * 0.13f), size = Size(w * 0.12f, h * 0.075f), style = fineStroke)
        }
        PetAccessory.FLOWER_CROWN -> {
            val crownY = headCy - headRy * 0.86f
            val petals = listOf(Color(0xFFFF85A2), Color(0xFFFFD166), Color(0xFFB392F0), Color(0xFF7AD6A3), Color(0xFFFF85A2))
            for (i in 0 until 5) {
                val fx = headCx - headRx * 0.62f + i * (headRx * 0.31f)
                val fy = crownY + (if (i == 2) -h * 0.045f else if (i == 1 || i == 3) -h * 0.02f else h * 0.02f)
                drawCircle(color = petals[i], radius = w * 0.050f, center = Offset(fx, fy))
                drawCircle(color = outlineInk, radius = w * 0.050f, center = Offset(fx, fy), style = Stroke(width = w * 0.015f))
                drawCircle(color = Color(0xFFFFF5CC), radius = w * 0.020f, center = Offset(fx, fy))
            }
        }
        PetAccessory.STAR_CROWN -> {
            val crownY = headCy - headRy * 1.12f
            val cw = w * 0.16f
            val ch = h * 0.115f
            crownPath.reset()
            crownPath.moveTo(headCx - cw, crownY + ch)
            crownPath.lineTo(headCx - cw * 0.82f, crownY + ch * 0.05f)
            crownPath.lineTo(headCx - cw * 0.28f, crownY + ch * 0.52f)
            crownPath.lineTo(headCx, crownY - ch * 0.22f)
            crownPath.lineTo(headCx + cw * 0.28f, crownY + ch * 0.52f)
            crownPath.lineTo(headCx + cw * 0.82f, crownY + ch * 0.05f)
            crownPath.lineTo(headCx + cw, crownY + ch)
            crownPath.close()
            drawPath(path = crownPath, brush = Brush.verticalGradient(listOf(Color(0xFFFFEA8A), Color(0xFFFFC440))))
            drawPath(path = crownPath, color = outlineInk, style = fineStroke)
            drawCircle(color = accentHeart, radius = w * 0.022f, center = Offset(headCx, crownY + ch * 0.62f))
        }
        PetAccessory.ANGEL_HALO -> {
            val haloY = headCy - headRy * 1.24f
            drawOval(
                color = Color(0xFFFFE585).copy(alpha = 0.45f),
                topLeft = Offset(headCx - w * 0.19f, haloY - h * 0.048f),
                size = Size(w * 0.38f, h * 0.096f),
            )
            drawOval(
                color = Color(0xFFFFE270),
                topLeft = Offset(headCx - w * 0.17f, haloY - h * 0.036f),
                size = Size(w * 0.34f, h * 0.072f),
                style = Stroke(width = w * 0.032f),
            )
        }
        else -> Unit
    }
}

private fun DrawScope.drawMiniHeart(path: Path, center: Offset, radius: Float, color: Color) {
    val hx = center.x
    val hy = center.y
    path.reset()
    path.moveTo(hx, hy + radius * 0.88f)
    path.cubicTo(hx - radius * 1.3f, hy + radius * 0.1f, hx - radius * 1.1f, hy - radius * 0.9f, hx, hy - radius * 0.2f)
    path.cubicTo(hx + radius * 1.1f, hy - radius * 0.9f, hx + radius * 1.3f, hy + radius * 0.1f, hx, hy + radius * 0.88f)
    path.close()
    drawPath(path = path, color = color)
}

private fun DrawScope.drawSparkleStar(path: Path, center: Offset, r: Float, color: Color) {
    path.reset()
    path.moveTo(center.x, center.y - r)
    path.quadraticTo(center.x, center.y, center.x + r, center.y)
    path.quadraticTo(center.x, center.y, center.x, center.y + r)
    path.quadraticTo(center.x, center.y, center.x - r, center.y)
    path.quadraticTo(center.x, center.y, center.x, center.y - r)
    path.close()
    drawPath(path, color)
}

private data class FallingHeartTarget(
    val id: Int,
    val xFraction: Float,
    val yFraction: Float,
    val isGolden: Boolean,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CouplePetCareSheet(
    petState: CouplePetState,
    liveStats: LivePetStats,
    equippedSlots: EquippedPetSlots,
    partnerName: String,
    onHapticTick: () -> Unit,
    onHapticPop: () -> Unit,
    onBarkSfx: () -> Unit,
    onFeedTreat: (PetTreat) -> Unit,
    onBellyCombo: (Int) -> Unit,
    onFetchScore: (Int) -> Unit,
    onSendDelivery: (String) -> Unit,
    onTrick: (PetTrick) -> Unit,
    onCustomizeSlots: (name: String, coatId: String, headId: String, neckId: String, eyeId: String) -> Unit,
    onTuck: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LoveTheme.colors
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Care, 1 = Play, 2 = Style
    var editName by remember(petState.name) { mutableStateOf(petState.name) }
    var selectedCoat by remember(petState.coatId) { mutableStateOf(petState.coatId) }
    var selectedHead by remember(equippedSlots.headwear) { mutableStateOf(equippedSlots.headwear?.id.orEmpty()) }
    var selectedNeck by remember(equippedSlots.neckwear) { mutableStateOf(equippedSlots.neckwear?.id.orEmpty()) }
    var selectedEye by remember(equippedSlots.eyewearAura) { mutableStateOf(equippedSlots.eyewearAura?.id.orEmpty()) }

    // Interactive Belly Rub Combo State
    var bellyCombo by remember { mutableIntStateOf(0) }
    var rubAccumPx by remember { mutableFloatStateOf(0f) }
    var isRubbing by remember { mutableStateOf(false) }
    var treatStarFlash by remember { mutableStateOf(false) }
    val previewHeart = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    // Paw-Mail Delivery State
    var deliveryDraft by remember { mutableStateOf("") }

    // Puppy Fortune State
    var fortuneSeed by remember { mutableIntStateOf((System.currentTimeMillis() / 1000L).toInt()) }
    val currentFortune = remember(fortuneSeed, partnerName, petState.name) {
        CouplePetEngine.drawPuppyFortune(fortuneSeed, partnerName, petState.name)
    }

    // Playable Fetch Mini-Game State
    var fetchRunning by remember { mutableStateOf(false) }
    var fetchScore by remember { mutableIntStateOf(0) }
    var fetchSecondsLeft by remember { mutableIntStateOf(12) }
    var fetchPupX by remember { mutableFloatStateOf(0.5f) }
    val fetchHearts = remember { mutableStateListOf<FallingHeartTarget>() }
    var fetchNextId by remember { mutableIntStateOf(1) }

    LaunchedEffect(fetchRunning) {
        if (!fetchRunning) return@LaunchedEffect
        fetchScore = 0
        fetchSecondsLeft = 12
        fetchHearts.clear()
        var tickCount = 0
        while (fetchSecondsLeft > 0 && fetchRunning) {
            delay(100L)
            tickCount++
            if (tickCount % 10 == 0) fetchSecondsLeft--
            if (tickCount % 7 == 1 && fetchHearts.size < 5) {
                fetchHearts += FallingHeartTarget(
                    id = fetchNextId++,
                    xFraction = Random.nextFloat().coerceIn(0.12f, 0.88f),
                    yFraction = 0.08f,
                    isGolden = Random.nextInt(5) == 0,
                )
            }
            val updated = fetchHearts.mapNotNull { h ->
                val ny = h.yFraction + if (h.isGolden) 0.052f else 0.036f
                if (ny > 0.92f) null else h.copy(yFraction = ny)
            }
            fetchHearts.clear()
            fetchHearts.addAll(updated)
        }
        fetchRunning = false
        fetchHearts.clear()
        if (fetchScore > 0) {
            onFetchScore(fetchScore)
        }
    }

    val previewSlots = remember(selectedHead, selectedNeck, selectedEye) {
        EquippedPetSlots(
            headwear = PetAccessory.fromId(selectedHead).takeIf { it != PetAccessory.NONE },
            neckwear = PetAccessory.fromId(selectedNeck).takeIf { it != PetAccessory.NONE },
            eyewearAura = PetAccessory.fromId(selectedEye).takeIf { it != PetAccessory.NONE },
        )
    }
    val unlockedTricks = remember(liveStats.stage) { CouplePetEngine.unlockedTricks(liveStats.stage) }
    val unlockedAcc = remember(liveStats.stage) { CouplePetEngine.unlockedAccessories(liveStats.stage).toSet() }

    BackHandler { onDismiss() }

    val config = LocalConfiguration.current
    val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE
    val imeBottomPx = WindowInsets.ime.getBottom(LocalDensity.current)
    val modalImeOpen = imeBottomPx > 80

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .imePadding()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
            .padding(horizontal = 20.dp, vertical = if (isLandscape || modalImeOpen) 10.dp else 24.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space100),
            modifier = Modifier
                .widthIn(max = if (isLandscape) 580.dp else 460.dp)
                .fillMaxWidth()
                .then(
                    if (modalImeOpen) {
                        Modifier.heightIn(max = 560.dp)
                    } else {
                        Modifier.fillMaxHeight(if (isLandscape) 0.90f else 0.74f)
                    },
                )
                .clip(RoundedCornerShape(LoveRadius.R24))
                .background(colors.surfacePrimary)
                .border(1.5.dp, colors.actionPrimary, RoundedCornerShape(LoveRadius.R24))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${petState.name} · ${liveStats.stage.title}",
                        style = LoveTheme.type.title2,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "Day ${liveStats.ageDays} together · ${petState.bondXp} Bond XP",
                        style = LoveTheme.type.caption3,
                        color = colors.textAccent,
                    )
                }
                LoveStatusPill(
                    label = if (liveStats.coopHarmonyToday) "Co-parent!" else "Stage ${liveStats.stage.level}/6",
                    iconRes = LoveIcons.Heart,
                    tone = if (liveStats.coopHarmonyToday) colors.success else colors.textAccent,
                )
            }

            // Interactive Belly-Rub Stage + Live Stats (collapses cleanly when IME keyboard is open so Send button stays visible!)
            if (!modalImeOpen) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space100),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(LoveRadius.R16))
                    .background(colors.surfaceSecondary)
                    .border(
                        width = if (isRubbing) 1.6.dp else 1.dp,
                        color = if (isRubbing) colors.actionPrimary else colors.borderSubtle,
                        shape = RoundedCornerShape(LoveRadius.R16),
                    )
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = {
                                isRubbing = true
                                bellyCombo = 1
                                rubAccumPx = 0f
                                onHapticTick()
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                rubAccumPx += abs(dragAmount.x) + abs(dragAmount.y)
                                if (rubAccumPx >= 38f) {
                                    rubAccumPx = 0f
                                    bellyCombo = (bellyCombo + 1).coerceAtMost(20)
                                    onHapticTick()
                                    scope.launch {
                                        previewHeart.snapTo(0f)
                                        previewHeart.animateTo(1f, tween(520))
                                    }
                                }
                            },
                            onDragEnd = {
                                val finalCombo = bellyCombo
                                isRubbing = false
                                if (finalCombo >= 2) {
                                    onBellyCombo(finalCombo)
                                }
                            },
                            onDragCancel = { isRubbing = false },
                        )
                    }
                    .clickable {
                        onHapticPop()
                        onBarkSfx()
                        bellyCombo = (bellyCombo + 1).coerceAtMost(20)
                        onBellyCombo(1)
                        scope.launch {
                            previewHeart.snapTo(0f)
                            previewHeart.animateTo(1f, tween(650))
                        }
                    }
                    .padding(LoveSpacing.Space100),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    CoupleDogCanvas(
                        coat = PetBreedCoat.fromId(selectedCoat),
                        stage = liveStats.stage,
                        slots = previewSlots,
                        visualMood = liveStats.visualMood,
                        isBlushing = isRubbing || previewHeart.value in 0.05f..0.90f,
                        isExcited = isRubbing || treatStarFlash,
                        isStarEyes = treatStarFlash,
                        carryingLetter = deliveryDraft.isNotBlank(),
                        heartBurstProgress = previewHeart.value,
                        size = 94.dp,
                    )
                    if (isRubbing && bellyCombo > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .clip(RoundedCornerShape(LoveRadius.Full))
                                .background(colors.actionPrimary)
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = "Rub x$bellyCombo",
                                style = LoveTheme.type.caption5,
                                color = colors.textOnAction,
                            )
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    PetStatMeterRow("Belly", liveStats.belly, colors.warning)
                    PetStatMeterRow("Mood", liveStats.mood, colors.actionPrimary)
                    PetStatMeterRow("Energy", liveStats.energy, colors.fertileTone)
                    Text(
                        text = if (isRubbing) "Keep rubbing ${petState.name}'s belly!!" else "Rub or drag across ${petState.name} for belly combos!",
                        style = LoveTheme.type.caption5,
                        color = if (isRubbing) colors.textAccent else colors.textSecondary,
                        maxLines = 2,
                    )
                }
            }
            }

            // Growth Progress Bar
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = liveStats.stage.perkSummary,
                        style = LoveTheme.type.caption5,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (liveStats.xpToNextStage > 0) "${liveStats.xpToNextStage} XP left" else "Max stage!",
                        style = LoveTheme.type.monoCaption,
                        color = colors.textAccent,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(LoveRadius.Full))
                        .background(colors.surfaceSecondary),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(liveStats.stageProgress)
                            .height(7.dp)
                            .clip(RoundedCornerShape(LoveRadius.Full))
                            .background(colors.actionPrimary),
                    )
                }
            }

            // 3-Tab Switcher
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                listOf(
                    Triple(0, "Care & Mail", LoveIcons.Gift),
                    Triple(1, "Play & Dare", LoveIcons.Sparkle),
                    Triple(2, "Style & Fur", LoveIcons.Star),
                ).forEach { (idx, label, icon) ->
                    val selected = activeTab == idx
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(LoveRadius.R12))
                            .background(if (selected) colors.actionPrimary else colors.surfaceSecondary)
                            .border(
                                1.dp,
                                if (selected) colors.actionPrimary else colors.borderSubtle,
                                RoundedCornerShape(LoveRadius.R12),
                            )
                            .clickable {
                                onHapticTick()
                                activeTab = idx
                            }
                            .padding(vertical = 8.dp, horizontal = 6.dp),
                    ) {
                        LoveIcon(
                            iconRes = icon,
                            contentDescription = null,
                            size = 14.dp,
                            tint = if (selected) colors.textOnAction else colors.textSecondary,
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = label,
                            style = LoveTheme.type.caption4,
                            color = if (selected) colors.textOnAction else colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Scrollable Tab Content Area (keeps Care, Play, and Style at the exact same consistent window height!)
            Column(
                verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space100),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 2.dp, vertical = 2.dp),
            ) {
            when (activeTab) {
                0 -> {
                    // Partner's latest Paw-Mail if any
                    if (petState.lastDeliveryNote.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(LoveRadius.R12))
                                .background(colors.actionPrimary.copy(alpha = 0.14f))
                                .border(1.dp, colors.actionPrimary.copy(alpha = 0.45f), RoundedCornerShape(LoveRadius.R12))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            LoveIcon(LoveIcons.Heart, contentDescription = null, size = 16.dp, tint = colors.actionPrimary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Latest paw-mail from ${petState.lastDeliveryFromName.ifBlank { partnerName }}",
                                    style = LoveTheme.type.caption5,
                                    color = colors.textAccent,
                                )
                                Text(
                                    text = "\"${petState.lastDeliveryNote}\"",
                                    style = LoveTheme.type.body3,
                                    color = colors.textPrimary,
                                )
                            }
                        }
                    }

                    // 5-Treat Snack Bar
                    Text(text = "Snack bar", style = LoveTheme.type.title4, color = colors.textPrimary)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                    ) {
                        PetTreat.entries.forEach { treat ->
                            Column(
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier
                                    .width(134.dp)
                                    .clip(RoundedCornerShape(LoveRadius.R12))
                                    .background(colors.surfaceSecondary)
                                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(LoveRadius.R12))
                                    .clickable {
                                        onFeedTreat(treat)
                                        treatStarFlash = true
                                        scope.launch {
                                            previewHeart.snapTo(0f)
                                            previewHeart.animateTo(1f, tween(700))
                                            delay(550L)
                                            treatStarFlash = false
                                        }
                                    }
                                    .padding(10.dp),
                            ) {
                                Text(
                                    text = treat.label,
                                    style = LoveTheme.type.caption3,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                )
                                Text(
                                    text = treat.shortNote,
                                    style = LoveTheme.type.caption5,
                                    color = colors.textAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    // Send Paw-Mail Delivery via Mochi
                    Text(
                        text = "Send paw-mail to ${partnerName.ifBlank { "partner" }}",
                        style = LoveTheme.type.title4,
                        color = colors.textPrimary,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                    ) {
                        QUICK_PAW_MAIL_PRESETS.forEach { preset ->
                            LoveSelectChip(
                                label = preset,
                                selected = deliveryDraft == preset,
                                onClick = { deliveryDraft = preset },
                            )
                        }
                    }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp),
                    ) {
                        OutlinedTextField(
                            value = deliveryDraft,
                            onValueChange = { if (it.length <= 120) deliveryDraft = it },
                            placeholder = { Text("Write a paw-mail note...") },
                            singleLine = true,
                            shape = RoundedCornerShape(LoveRadius.R16),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        LoveButton(
                            text = "Send paw-mail via ${petState.name}",
                            leadingIcon = LoveIcons.Send,
                            enabled = deliveryDraft.isNotBlank(),
                            onClick = {
                                val note = deliveryDraft.trim()
                                if (note.isNotBlank()) {
                                    onSendDelivery(note)
                                    deliveryDraft = ""
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                1 -> {
                    // Playable "Catch the Hearts" Fetch Mini-Game
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(LoveRadius.R16))
                            .background(colors.surfaceSecondary)
                            .border(1.dp, colors.borderSubtle, RoundedCornerShape(LoveRadius.R16))
                            .padding(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column {
                                Text(text = "Fetch the Hearts", style = LoveTheme.type.title4, color = colors.textPrimary)
                                Text(
                                    text = if (fetchRunning) "Tap hearts fast! ${fetchSecondsLeft}s left · Score: $fetchScore"
                                    else "Best couple score: ${petState.fetchBestScore} hearts",
                                    style = LoveTheme.type.caption5,
                                    color = colors.textAccent,
                                )
                            }
                            LoveButton(
                                text = if (fetchRunning) "Playing" else "Start 12s",
                                leadingIcon = LoveIcons.Heart,
                                onClick = { if (!fetchRunning) fetchRunning = true },
                            )
                        }

                        if (fetchRunning) {
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(148.dp)
                                    .clip(RoundedCornerShape(LoveRadius.R12))
                                    .background(colors.surfacePrimary)
                                    .border(1.dp, colors.actionPrimary.copy(alpha = 0.45f), RoundedCornerShape(LoveRadius.R12)),
                            ) {
                                val playW = maxWidth
                                val playH = maxHeight
                                fetchHearts.forEach { target ->
                                    key(target.id) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .offset(
                                                    x = playW * target.xFraction - 20.dp,
                                                    y = playH * target.yFraction - 16.dp,
                                                )
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (target.isGolden) Color(0xFFFFD166).copy(alpha = 0.28f)
                                                    else colors.actionPrimary.copy(alpha = 0.24f),
                                                )
                                                .clickable {
                                                    if (fetchHearts.removeAll { it.id == target.id }) {
                                                        fetchPupX = target.xFraction
                                                        fetchScore += if (target.isGolden) 2 else 1
                                                        onHapticPop()
                                                        onBarkSfx()
                                                    }
                                                },
                                        ) {
                                            LoveIcon(
                                                iconRes = if (target.isGolden) LoveIcons.Star else LoveIcons.Heart,
                                                contentDescription = "Catch heart",
                                                size = 20.dp,
                                                tint = if (target.isGolden) Color(0xFFFFD166) else colors.actionPrimary,
                                            )
                                        }
                                    }
                                }
                                // Mochi dashing along the meadow floor
                                val pupAnimX by animateFloatAsState(
                                    targetValue = fetchPupX,
                                    animationSpec = spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMedium),
                                    label = "fetch_pup_x",
                                )
                                CoupleDogCanvas(
                                    coat = PetBreedCoat.fromId(selectedCoat),
                                    stage = liveStats.stage,
                                    slots = previewSlots,
                                    visualMood = PetMoodVisual.ECSTATIC,
                                    facingLeft = pupAnimX < 0.5f,
                                    isExcited = true,
                                    size = 52.dp,
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .offset(x = (playW - 56.dp) * pupAnimX),
                                )
                            }
                        }
                    }

                    // Puppy Fortune & Couple Dare Card
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(LoveRadius.R16))
                            .background(colors.surfaceSecondary)
                            .border(1.dp, colors.borderSubtle, RoundedCornerShape(LoveRadius.R16))
                            .padding(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            LoveStatusPill(
                                label = currentFortune.category,
                                iconRes = LoveIcons.Sparkle,
                                tone = colors.textAccent,
                            )
                            Text(
                                text = "New fortune",
                                style = LoveTheme.type.caption3,
                                color = colors.actionPrimary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(LoveRadius.Full))
                                    .clickable {
                                        onHapticTick()
                                        fortuneSeed++
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                        Text(
                            text = currentFortune.prompt,
                            style = LoveTheme.type.body3,
                            color = colors.textPrimary,
                        )
                    }

                    // Tricks Shelf
                    Text(text = "Tricks (double-tap ${petState.name} anytime!)", style = LoveTheme.type.title4, color = colors.textPrimary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PetTrick.entries.forEach { trick ->
                            val unlocked = trick in unlockedTricks
                            LoveSelectChip(
                                label = if (unlocked) trick.label else "${trick.label} (S${trick.minStage.level})",
                                selected = unlocked,
                                iconRes = if (unlocked) LoveIcons.Sparkle else LoveIcons.Lock,
                                tone = if (unlocked) colors.textAccent else colors.textTertiary,
                                onClick = {
                                    if (unlocked) {
                                        onTrick(trick)
                                        onDismiss()
                                    }
                                },
                            )
                        }
                    }
                }

                2 -> {
                    // 6 Breed Coats
                    Text(text = "Breed & coat", style = LoveTheme.type.title4, color = colors.textPrimary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PetBreedCoat.entries.forEach { coat ->
                            val isSel = selectedCoat == coat.id
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(LoveRadius.Full))
                                    .background(if (isSel) colors.actionPrimary.copy(alpha = 0.22f) else colors.surfaceSecondary)
                                    .border(
                                        1.dp,
                                        if (isSel) colors.actionPrimary else colors.borderSubtle,
                                        RoundedCornerShape(LoveRadius.Full),
                                    )
                                    .clickable {
                                        selectedCoat = coat.id
                                        onCustomizeSlots(editName, coat.id, selectedHead, selectedNeck, selectedEye)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(Color(coat.primaryHex))
                                        .border(1.dp, Color(0xFF3A241E), CircleShape),
                                )
                                Text(
                                    text = coat.label,
                                    style = LoveTheme.type.caption4,
                                    color = if (isSel) colors.textPrimary else colors.textSecondary,
                                )
                            }
                        }
                    }

                    // 3 Independent Wardrobe Slots
                    listOf(
                        Triple(PetAccessorySlot.HEADWEAR, selectedHead, { id: String ->
                            selectedHead = id
                            onCustomizeSlots(editName, selectedCoat, id, selectedNeck, selectedEye)
                        }),
                        Triple(PetAccessorySlot.NECKWEAR, selectedNeck, { id: String ->
                            selectedNeck = id
                            onCustomizeSlots(editName, selectedCoat, selectedHead, id, selectedEye)
                        }),
                        Triple(PetAccessorySlot.EYEWEAR_AURA, selectedEye, { id: String ->
                            selectedEye = id
                            onCustomizeSlots(editName, selectedCoat, selectedHead, selectedNeck, id)
                        }),
                    ).forEach { (slot, activeId, onPick) ->
                        Text(text = slot.label, style = LoveTheme.type.caption3, color = colors.textSecondary)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            LoveSelectChip(
                                label = "None",
                                selected = activeId.isBlank() || activeId == PetAccessory.NONE.id,
                                onClick = { onPick("") },
                            )
                            PetAccessory.forSlot(slot).forEach { acc ->
                                val unlocked = acc in unlockedAcc
                                LoveSelectChip(
                                    label = if (unlocked) acc.label else "${acc.label} (D${acc.minStage.minDays})",
                                    selected = activeId == acc.id,
                                    iconRes = if (unlocked) LoveIcons.Star else LoveIcons.Lock,
                                    onClick = { if (unlocked) onPick(acc.id) },
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = editName,
                        onValueChange = { if (it.length <= 18) editName = it },
                        label = { Text("Puppy name") },
                        singleLine = true,
                        shape = RoundedCornerShape(LoveRadius.R16),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            } // end scrollable tab content

            // Bottom Action Bar
            Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
                LoveButton(
                    text = "Tuck to side",
                    variant = LoveButtonVariant.Secondary,
                    onClick = onTuck,
                    modifier = Modifier.weight(1f),
                )
                LoveButton(
                    text = "Save & play",
                    leadingIcon = LoveIcons.Check,
                    onClick = {
                        onCustomizeSlots(editName, selectedCoat, selectedHead, selectedNeck, selectedEye)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1.2f),
                )
            }
        }
    }
}

@Composable
private fun PetStatMeterRow(
    label: String,
    value: Int,
    tone: Color,
) {
    val colors = LoveTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = label,
            style = LoveTheme.type.caption5,
            color = colors.textSecondary,
            modifier = Modifier.width(42.dp),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(RoundedCornerShape(LoveRadius.Full))
                .background(colors.surfacePrimary),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth((value / 100f).coerceIn(0.06f, 1f))
                    .height(6.dp)
                    .clip(RoundedCornerShape(LoveRadius.Full))
                    .background(tone),
            )
        }
        LoveOdometerText(
            value = value,
            style = LoveTheme.type.monoCaption,
            color = colors.textPrimary,
        )
    }
}
