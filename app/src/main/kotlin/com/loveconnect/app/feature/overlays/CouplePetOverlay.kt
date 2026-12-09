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
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.loveconnect.app.data.LoveRepository
import com.loveconnect.core.common.pet.CouplePetEngine
import com.loveconnect.core.common.pet.CouplePetState
import com.loveconnect.core.common.pet.LivePetStats
import com.loveconnect.core.common.pet.PetAccessory
import com.loveconnect.core.common.pet.PetBreedCoat
import com.loveconnect.core.common.pet.PetMoodVisual
import com.loveconnect.core.common.pet.PetStage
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
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val HIDDEN_PET_ROUTES = setOf("camera_chat", "camera_widget", "camera_vault", "vault")

/**
 * Always-on-top shared couple companion dog overlay across all screens:
 *  - Strictly isolated hitbox (only the 74dp dog intercepts touch; 100% passthrough everywhere else).
 *  - Draggable with smooth magnetic left/right edge snapping + flick-to-tuck "wall peek" mode.
 *  - Automatically scoots up when the soft keyboard (IME) opens so it never blocks typing or Send.
 *  - Context-aware dialogue bubbles reacting to the current screen, user taps, pokes, streaks, pills, and partner care!
 *  - Tap = happy bounce + bark + hearts + dialogue; Double-tap = unlocked trick; Long-press = Care & Growth Drawer!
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
    val streakDays = remember(streakState, clockTick) {
        ChatStreakEngine.effectiveDays(streakState, LocalDate.now())
    }

    var isTucked by remember { mutableStateOf(false) }
    var dockedRight by remember { mutableStateOf(true) }
    var yFraction by remember { mutableFloatStateOf(0.68f) }
    var isDragging by remember { mutableStateOf(false) }
    var showCareSheet by remember { mutableStateOf(false) }

    // Active speech bubble & recent history ring buffer (prevents repetitive spam!)
    var bubbleText by remember { mutableStateOf<String?>(null) }
    var bubbleNonce by remember { mutableIntStateOf(0) }
    val recentLines = remember { ArrayDeque<String>(12) }
    var lastSpontaneousMs by remember { mutableLongStateOf(0L) }
    var dialogueSeed by remember { mutableIntStateOf(0) }

    // Expressive one-shot action animatables (hop, spin, heart burst, blush)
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
        if (recentLines.size >= 10) recentLines.removeFirst()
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
                    "rub", "treat", "celebrate" -> {
                        isBlushing = true
                        launch {
                            repeat(2) {
                                hopAnim.animateTo(0.85f, tween(130))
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
                    heartBurstAnim.animateTo(1f, tween(760, easing = FastOutSlowInEasing))
                }
            }
            delay(1_100L)
            isBlushing = false
            activeActionTag = "idle"
        }
    }

    // Auto-dismiss speech bubble cleanly based on reading length
    LaunchedEffect(bubbleNonce) {
        val txt = bubbleText ?: return@LaunchedEffect
        val readMs = (2_100L + txt.length * 46L).coerceIn(2_600L, 5_200L)
        delay(readMs)
        bubbleText = null
    }

    // Context-aware screen reaction after brief dwell (never spams rapid tab switches!)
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

    // React playfully to user taps anywhere on screen (throttled so it feels witty, never spammy!)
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

    // Listen to live partner/couple action pulses (messages, pokes, pills, partner feeding Mochi!)
    LaunchedEffect(Unit) {
        repository.petPulseEvents.collect { pulse ->
            if (isTucked) return@collect
            dialogueSeed++
            val line = pulse.customLine ?: CouplePetEngine.pickDialogue(
                trigger = pulse.trigger,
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
            triggerPetAnim(pulse.animAction)
        }
    }

    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val imeOpen = imeBottomPx > 80

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val screenW = constraints.maxWidth.toFloat()
        val screenH = constraints.maxHeight.toFloat()
        val petBoxDp = 76.dp
        val petSizePx = with(density) { petBoxDp.toPx() }
        val edgePadPx = with(density) { 10.dp.toPx() }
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
        // Automatically scoot to upper edge perch if keyboard opens!
        val safeTargetY = if (imeOpen) {
            minOf(rawY, (screenH * 0.24f).coerceIn(topSafePx, maxY))
        } else {
            rawY.coerceIn(topSafePx, maxY)
        }

        var dragOffsetX by remember { mutableFloatStateOf(0f) }
        var dragOffsetY by remember { mutableFloatStateOf(0f) }

        // Keep live state references inside pointerInput(Unit) so dragging/tapping NEVER uses stale coordinates or routes!
        val curTargetX by rememberUpdatedState(targetX)
        val curSafeTargetY by rememberUpdatedState(safeTargetY)
        val curTopSafePx by rememberUpdatedState(topSafePx)
        val curMaxY by rememberUpdatedState(maxY)
        val curScreenW by rememberUpdatedState(screenW)
        val curRoute by rememberUpdatedState(currentRoute)
        val curLiveStats by rememberUpdatedState(liveStats)
        val curPetState by rememberUpdatedState(petState)
        val curProfile by rememberUpdatedState(profile)
        val curStreakDays by rememberUpdatedState(streakDays)
        val curIsTucked by rememberUpdatedState(isTucked)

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

        // Speech bubble anchored cleanly inward from the dog (hoisted AnimatedVisibility so exit animation plays!)
        val lastVisibleBubble = remember { mutableStateOf("") }
        if (bubbleText != null) lastVisibleBubble.value = bubbleText!!
        val showBubble = bubbleText != null && !isTucked && !imeOpen && !isDragging
        val bubbleWMaxPx = with(density) { 208.dp.toPx() }
        val bubbleX = if (dockedRight) {
            (animatedX - bubbleWMaxPx + petSizePx * 0.45f).coerceAtLeast(edgePadPx)
        } else {
            (animatedX + petSizePx * 0.55f).coerceAtMost(screenW - bubbleWMaxPx - edgePadPx)
        }
        val bubbleY = (animatedY - with(density) { 54.dp.toPx() }).coerceAtLeast(topSafePx * 0.7f)

        AnimatedVisibility(
            visible = showBubble,
            enter = scaleIn(initialScale = 0.78f, animationSpec = spring(Spring.DampingRatioMediumBouncy)) + fadeIn(tween(150)),
            exit = scaleOut(targetScale = 0.85f, animationSpec = tween(120)) + fadeOut(tween(120)),
            modifier = Modifier.offset { IntOffset(bubbleX.roundToInt(), bubbleY.roundToInt()) },
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 208.dp)
                    .clip(RoundedCornerShape(LoveRadius.R16))
                    .background(colors.surfacePrimary.copy(alpha = 0.96f))
                    .border(1.2.dp, colors.actionPrimary.copy(alpha = 0.78f), RoundedCornerShape(LoveRadius.R16))
                    .padding(horizontal = 11.dp, vertical = 7.dp),
            ) {
                Text(
                    text = lastVisibleBubble.value,
                    style = LoveTheme.type.caption4,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Strict Isolated Hitbox for the Companion Dog ONLY
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .offset { IntOffset(animatedX.roundToInt(), animatedY.roundToInt()) }
                .size(petBoxDp)
                .graphicsLayer {
                    val hopLift = hopAnim.value * 16.dp.toPx()
                    translationY = -hopLift
                    rotationZ = spinAnim.value + if (isDragging) 8f else 0f
                    alpha = if (isTucked) 0.82f else 1f
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            if (curIsTucked) {
                                isTucked = false
                                repository.haptics.lightTap()
                                repository.sfx.playPetBark()
                                pushBubble("Peek-a-boo! Missed you!")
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
                            // Flick past either screen edge -> tuck neatly into peek tab!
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
                accessory = PetAccessory.fromId(petState.equippedAccessoryId),
                visualMood = liveStats.visualMood,
                facingLeft = dockedRight,
                isDragging = isDragging,
                isBlushing = isBlushing || activeActionTag == "rub",
                isExcited = activeActionTag != "idle",
                heartBurstProgress = heartBurstAnim.value,
                size = 70.dp,
            )

            // Tiny subtle stage/day badge pill right underneath the dog's paws when untucked
            if (!isTucked) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .clip(RoundedCornerShape(LoveRadius.Full))
                        .background(colors.surfacePrimary.copy(alpha = 0.88f))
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

    // Full Interactive Couple Pet Care, Tricks, Growth & Wardrobe Sheet (Long-press dog to open!)
    if (showCareSheet) {
        CouplePetCareSheet(
            petState = petState,
            liveStats = liveStats,
            partnerName = profile.partnerName,
            onFeed = { treat -> scope.launch { repository.feedCouplePet(treat) } },
            onPet = { scope.launch { repository.petCouplePet() } },
            onTrick = { trick -> scope.launch { repository.playCouplePetTrick(trick) } },
            onCustomize = { name, coatId, accessoryId ->
                scope.launch { repository.customizeCouplePet(name, coatId, accessoryId) }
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
 * Rich procedural Compose Canvas puppy/dog companion rig:
 *  - Animates gentle breathing, rhythmic tail wagging, periodic blinking, twitchy ears, blushing cheeks,
 *    floating Zzz when sleepy, floating heart burst on petting, and visual growth across all 6 stages
 *    plus 5 unlockable accessories!
 */
@Composable
fun CoupleDogCanvas(
    coat: PetBreedCoat,
    stage: PetStage,
    accessory: PetAccessory,
    visualMood: PetMoodVisual,
    facingLeft: Boolean = true,
    isDragging: Boolean = false,
    isBlushing: Boolean = false,
    isExcited: Boolean = false,
    heartBurstProgress: Float = 0f,
    size: Dp = 70.dp,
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

    val tailPath = remember { Path() }
    val earPath = remember { Path() }
    val heartPath = remember { Path() }
    val crownPath = remember { Path() }

    val primaryCoat = Color(coat.primaryHex)
    val bellyCoat = Color(coat.bellyHex)
    val earCoat = Color(coat.earHex)
    val noseInk = Color(0xFF2B2124)
    val blushPink = Color(0xFFFF7AA2)
    val accentHeart = LoveTheme.colors.actionPrimary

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
        val cy = h * 0.54f

        val breathe = if (reducedMotion) 0f else sin(phase.toDouble()).toFloat() * h * 0.018f
        val wagSpeed = if (isExcited || visualMood == PetMoodVisual.ECSTATIC) 5.0 else if (visualMood == PetMoodVisual.SLEEPY) 1.0 else 3.0
        val wagDeg = if (reducedMotion) 0f else sin((phase * wagSpeed).toDouble()).toFloat() * (if (isExcited) 26f else 15f)
        val earTwitch = if (reducedMotion) 0f else if (sin((phase * 1.5f).toDouble()) > 0.90) 10f else 0f
        val isBlinking = !reducedMotion && sin((phase * 0.9f).toDouble()) > 0.965

        // Stage 6 Soulmate Hound radiant golden aura + orbiting mini stars!
        if (stage == PetStage.SOULMATE_HOUND) {
            drawCircle(
                color = Color(0xFFFFD166).copy(alpha = 0.22f),
                radius = w * 0.44f,
                center = Offset(cx, cy),
            )
            for (i in 0 until 4) {
                val a = phase + i * (PI.toFloat() / 2f)
                val ox = cx + cos(a.toDouble()).toFloat() * w * 0.42f
                val oy = cy + sin(a.toDouble()).toFloat() * h * 0.34f
                drawCircle(color = Color(0xFFFFE58F), radius = w * 0.032f, center = Offset(ox, oy))
            }
        }

        // Soft ground shadow
        if (!isDragging) {
            drawOval(
                color = Color.Black.copy(alpha = 0.24f),
                topLeft = Offset(cx - w * 0.28f, h * 0.80f),
                size = Size(w * 0.56f, h * 0.11f),
            )
        }

        // Fluffy Wagging Tail (right side of torso)
        val tailPivot = Offset(cx + w * 0.20f, cy + h * 0.10f + breathe)
        rotate(degrees = wagDeg, pivot = tailPivot) {
            tailPath.reset()
            tailPath.moveTo(tailPivot.x, tailPivot.y)
            tailPath.cubicTo(
                tailPivot.x + w * 0.22f, tailPivot.y - h * 0.04f,
                tailPivot.x + w * 0.24f, tailPivot.y - h * 0.24f,
                tailPivot.x + w * 0.10f, tailPivot.y - h * 0.20f,
            )
            tailPath.cubicTo(
                tailPivot.x + w * 0.12f, tailPivot.y - h * 0.10f,
                tailPivot.x + w * 0.06f, tailPivot.y - h * 0.02f,
                tailPivot.x, tailPivot.y,
            )
            tailPath.close()
            drawPath(path = tailPath, color = primaryCoat)
            drawCircle(
                color = bellyCoat,
                radius = w * 0.055f,
                center = Offset(tailPivot.x + w * 0.12f, tailPivot.y - h * 0.18f),
            )
        }

        // Cozy Plump Torso
        drawOval(
            color = primaryCoat,
            topLeft = Offset(cx - w * 0.23f, cy - h * 0.02f + breathe),
            size = Size(w * 0.47f, h * 0.34f),
        )
        // Cream Tummy Patch (Fluffier chest ruff unlocks at Stage 4 Fluffy Junior!)
        val bellyW = if (stage.level >= PetStage.FLUFFY_JUNIOR.level) w * 0.28f else w * 0.22f
        drawOval(
            color = bellyCoat,
            topLeft = Offset(cx - bellyW * 0.58f, cy + h * 0.05f + breathe),
            size = Size(bellyW, h * 0.22f),
        )

        // Cute Little Paws (dangle slightly when dragged)
        val pawY = if (isDragging) cy + h * 0.30f else cy + h * 0.25f
        val pawSwing = if (isDragging && !reducedMotion) sin((phase * 4f).toDouble()).toFloat() * w * 0.04f else 0f
        drawOval(color = bellyCoat, topLeft = Offset(cx - w * 0.20f + pawSwing, pawY), size = Size(w * 0.13f, h * 0.10f))
        drawOval(color = bellyCoat, topLeft = Offset(cx + w * 0.06f - pawSwing, pawY), size = Size(w * 0.13f, h * 0.10f))

        // Accessory: Heart Bandana around neck (or default tiny collar at Stage 3+)
        if (accessory == PetAccessory.HEART_BANDANA || stage.level >= PetStage.PLAYFUL_PUP.level) {
            val collarColor = if (accessory == PetAccessory.HEART_BANDANA) accentHeart else Color(0xFFE86A82)
            drawRoundRect(
                color = collarColor,
                topLeft = Offset(cx - w * 0.18f, cy + h * 0.01f + breathe),
                size = Size(w * 0.34f, h * 0.065f),
                cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
            )
            if (accessory == PetAccessory.HEART_BANDANA) {
                // Triangular bandana bib + tiny gold heart tag
                val bibY = cy + h * 0.055f + breathe
                earPath.reset()
                earPath.moveTo(cx - w * 0.11f, bibY)
                earPath.lineTo(cx + w * 0.09f, bibY)
                earPath.lineTo(cx - w * 0.01f, bibY + h * 0.11f)
                earPath.close()
                drawPath(path = earPath, color = collarColor)
            }
            drawCircle(
                color = Color(0xFFFFD166),
                radius = w * 0.036f,
                center = Offset(cx - w * 0.01f, cy + h * 0.08f + breathe),
            )
        }

        // Expressive Puppy Head
        val headCx = cx - w * 0.03f
        val headCy = cy - h * 0.14f + breathe * 0.8f
        val headRx = w * 0.26f
        val headRy = h * 0.23f

        // Ears evolve from oversized floppy baby ears (Stage 1-2) to perked alert ears (Stage 3+)!
        val isPerky = stage.level >= PetStage.PLAYFUL_PUP.level
        // Left Ear
        val leftEarPivot = Offset(headCx - headRx * 0.65f, headCy - headRy * 0.55f)
        rotate(degrees = (if (isPerky) -14f else -36f) - earTwitch, pivot = leftEarPivot) {
            earPath.reset()
            if (isPerky) {
                earPath.moveTo(leftEarPivot.x - w * 0.06f, leftEarPivot.y + h * 0.08f)
                earPath.lineTo(leftEarPivot.x - w * 0.02f, leftEarPivot.y - h * 0.18f)
                earPath.lineTo(leftEarPivot.x + w * 0.11f, leftEarPivot.y + h * 0.04f)
                earPath.close()
            } else {
                drawOval(
                    color = earCoat,
                    topLeft = Offset(leftEarPivot.x - w * 0.11f, leftEarPivot.y - h * 0.03f),
                    size = Size(w * 0.15f, h * 0.23f),
                )
            }
            if (isPerky) drawPath(path = earPath, color = earCoat)
        }
        // Right Ear
        val rightEarPivot = Offset(headCx + headRx * 0.68f, headCy - headRy * 0.55f)
        rotate(degrees = (if (isPerky) 16f else 34f) + earTwitch, pivot = rightEarPivot) {
            earPath.reset()
            if (isPerky) {
                earPath.moveTo(rightEarPivot.x - w * 0.10f, rightEarPivot.y + h * 0.04f)
                earPath.lineTo(rightEarPivot.x + w * 0.02f, rightEarPivot.y - h * 0.18f)
                earPath.lineTo(rightEarPivot.x + w * 0.08f, rightEarPivot.y + h * 0.08f)
                earPath.close()
                drawPath(path = earPath, color = earCoat)
            } else {
                drawOval(
                    color = earCoat,
                    topLeft = Offset(rightEarPivot.x - w * 0.03f, rightEarPivot.y - h * 0.03f),
                    size = Size(w * 0.15f, h * 0.23f),
                )
            }
        }

        // Main Head Circle + Soft Cheek Bulge
        drawOval(
            color = primaryCoat,
            topLeft = Offset(headCx - headRx, headCy - headRy),
            size = Size(headRx * 2f, headRy * 2f),
        )
        // Cream Shiba/Corgi Mask & Snout
        drawOval(
            color = bellyCoat,
            topLeft = Offset(headCx - headRx * 0.78f, headCy - headRy * 0.05f),
            size = Size(headRx * 1.48f, headRy * 1.05f),
        )
        // Tiny cute Shiba eyebrow dots
        drawCircle(color = bellyCoat, radius = w * 0.032f, center = Offset(headCx - headRx * 0.36f, headCy - headRy * 0.36f))
        drawCircle(color = bellyCoat, radius = w * 0.032f, center = Offset(headCx + headRx * 0.28f, headCy - headRy * 0.36f))

        // Rosy Blushing Cheeks (extra rosy when petted or happy!)
        val blushAlpha = if (isBlushing || visualMood == PetMoodVisual.ECSTATIC) 0.65f else 0.32f
        drawOval(
            color = blushPink.copy(alpha = blushAlpha),
            topLeft = Offset(headCx - headRx * 0.76f, headCy + headRy * 0.14f),
            size = Size(w * 0.11f, h * 0.065f),
        )
        drawOval(
            color = blushPink.copy(alpha = blushAlpha),
            topLeft = Offset(headCx + headRx * 0.34f, headCy + headRy * 0.14f),
            size = Size(w * 0.11f, h * 0.065f),
        )

        // Expressive Eyes (Happy ^ ^ arcs when petted/ecstatic, closed sleepy arcs at night, shiny round eyes awake)
        val leftEyeX = headCx - headRx * 0.38f
        val rightEyeX = headCx + headRx * 0.24f
        val eyeY = headCy - headRy * 0.06f
        val eyeStroke = Stroke(width = w * 0.036f, cap = StrokeCap.Round)
        when {
            isBlushing || visualMood == PetMoodVisual.ECSTATIC -> {
                // Blissful ^ ^ smiling eyes!
                drawArc(
                    color = noseInk,
                    startAngle = 195f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(leftEyeX - w * 0.055f, eyeY - h * 0.04f),
                    size = Size(w * 0.11f, h * 0.09f),
                    style = eyeStroke,
                )
                drawArc(
                    color = noseInk,
                    startAngle = 195f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(rightEyeX - w * 0.055f, eyeY - h * 0.04f),
                    size = Size(w * 0.11f, h * 0.09f),
                    style = eyeStroke,
                )
            }
            isBlinking || visualMood == PetMoodVisual.SLEEPY -> {
                // Soft closed sleepy eyes
                drawArc(
                    color = noseInk,
                    startAngle = 15f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(leftEyeX - w * 0.055f, eyeY - h * 0.03f),
                    size = Size(w * 0.11f, h * 0.07f),
                    style = eyeStroke,
                )
                drawArc(
                    color = noseInk,
                    startAngle = 15f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(rightEyeX - w * 0.055f, eyeY - h * 0.03f),
                    size = Size(w * 0.11f, h * 0.07f),
                    style = eyeStroke,
                )
            }
            else -> {
                // Sparkling round puppy eyes
                val eyeR = w * 0.052f
                drawCircle(color = noseInk, radius = eyeR, center = Offset(leftEyeX, eyeY))
                drawCircle(color = noseInk, radius = eyeR, center = Offset(rightEyeX, eyeY))
                // Eye catchlight glints!
                drawCircle(color = Color.White, radius = eyeR * 0.38f, center = Offset(leftEyeX - eyeR * 0.25f, eyeY - eyeR * 0.25f))
                drawCircle(color = Color.White, radius = eyeR * 0.38f, center = Offset(rightEyeX - eyeR * 0.25f, eyeY - eyeR * 0.25f))
            }
        }

        // Cute button nose + happy puppy mouth (pink tongue when excited!)
        val noseX = headCx - headRx * 0.08f
        val noseY = headCy + headRy * 0.24f
        drawOval(
            color = noseInk,
            topLeft = Offset(noseX - w * 0.048f, noseY - h * 0.032f),
            size = Size(w * 0.096f, h * 0.064f),
        )
        // Little w-smile
        drawArc(
            color = noseInk,
            startAngle = 10f,
            sweepAngle = 155f,
            useCenter = false,
            topLeft = Offset(noseX - w * 0.085f, noseY + h * 0.01f),
            size = Size(w * 0.085f, h * 0.07f),
            style = Stroke(width = w * 0.026f, cap = StrokeCap.Round),
        )
        drawArc(
            color = noseInk,
            startAngle = 15f,
            sweepAngle = 155f,
            useCenter = false,
            topLeft = Offset(noseX, noseY + h * 0.01f),
            size = Size(w * 0.085f, h * 0.07f),
            style = Stroke(width = w * 0.026f, cap = StrokeCap.Round),
        )
        if (isExcited || isBlushing || visualMood == PetMoodVisual.ECSTATIC) {
            drawOval(
                color = Color(0xFFFF6B8B),
                topLeft = Offset(noseX - w * 0.035f, noseY + h * 0.06f),
                size = Size(w * 0.07f, h * 0.08f),
            )
        }

        // Head Accessories (Round Glasses, Sprout Leaf, Flower Crown, Star Crown)
        when (accessory) {
            PetAccessory.ROUND_GLASSES -> {
                val frame = Color(0xFF3A2F33)
                val glassStroke = Stroke(width = w * 0.028f)
                drawCircle(color = frame, radius = w * 0.092f, center = Offset(leftEyeX, eyeY), style = glassStroke)
                drawCircle(color = frame, radius = w * 0.092f, center = Offset(rightEyeX, eyeY), style = glassStroke)
                drawLine(
                    color = frame,
                    start = Offset(leftEyeX + w * 0.09f, eyeY),
                    end = Offset(rightEyeX - w * 0.09f, eyeY),
                    strokeWidth = w * 0.026f,
                )
            }
            PetAccessory.SPROUT_LEAF -> {
                val stemX = headCx
                val stemY = headCy - headRy * 0.96f
                drawLine(
                    color = Color(0xFF56B870),
                    start = Offset(stemX, stemY + h * 0.05f),
                    end = Offset(stemX, stemY - h * 0.09f),
                    strokeWidth = w * 0.032f,
                    cap = StrokeCap.Round,
                )
                drawOval(
                    color = Color(0xFF6DD47E),
                    topLeft = Offset(stemX - w * 0.11f, stemY - h * 0.13f),
                    size = Size(w * 0.11f, h * 0.07f),
                )
                drawOval(
                    color = Color(0xFF56B870),
                    topLeft = Offset(stemX, stemY - h * 0.11f),
                    size = Size(w * 0.11f, h * 0.07f),
                )
            }
            PetAccessory.FLOWER_CROWN -> {
                val crownY = headCy - headRy * 0.84f
                val petals = listOf(Color(0xFFFF85A2), Color(0xFFFFD166), Color(0xFFA78BFA), Color(0xFFFF85A2))
                for (i in 0 until 4) {
                    val fx = headCx - headRx * 0.54f + i * (headRx * 0.36f)
                    val fy = crownY + (if (i == 1 || i == 2) -h * 0.03f else h * 0.01f)
                    drawCircle(color = petals[i], radius = w * 0.055f, center = Offset(fx, fy))
                    drawCircle(color = Color(0xFFFFF3C4), radius = w * 0.022f, center = Offset(fx, fy))
                }
            }
            PetAccessory.STAR_CROWN -> {
                val crownY = headCy - headRy * 1.06f
                val cw = w * 0.16f
                val ch = h * 0.11f
                crownPath.reset()
                crownPath.moveTo(headCx - cw, crownY + ch)
                crownPath.lineTo(headCx - cw * 0.8f, crownY)
                crownPath.lineTo(headCx - cw * 0.25f, crownY + ch * 0.55f)
                crownPath.lineTo(headCx, crownY - ch * 0.25f)
                crownPath.lineTo(headCx + cw * 0.25f, crownY + ch * 0.55f)
                crownPath.lineTo(headCx + cw * 0.8f, crownY)
                crownPath.lineTo(headCx + cw, crownY + ch)
                crownPath.close()
                drawPath(path = crownPath, color = Color(0xFFFFD166))
                drawPath(path = crownPath, color = Color(0xFFD99B26), style = Stroke(width = w * 0.02f, join = StrokeJoin.Round))
            }
            else -> Unit
        }

        // Floating Heart Burst Particles on Tap / Pet / Treat!
        if (heartBurstProgress in 0.02f..0.98f) {
            val fade = (1f - heartBurstProgress).coerceIn(0f, 1f)
            for (i in 0 until 5) {
                val spreadX = (i - 2) * w * 0.14f * (0.4f + heartBurstProgress)
                val riseY = -h * (0.28f + heartBurstProgress * (0.36f + (i % 2) * 0.14f))
                val hx = headCx + spreadX
                val hy = headCy + riseY
                val hs = w * 0.068f * (1f - heartBurstProgress * 0.35f)
                heartPath.reset()
                heartPath.moveTo(hx, hy + hs * 0.9f)
                heartPath.cubicTo(hx - hs * 1.3f, hy + hs * 0.1f, hx - hs * 1.1f, hy - hs * 0.9f, hx, hy - hs * 0.2f)
                heartPath.cubicTo(hx + hs * 1.1f, hy - hs * 0.9f, hx + hs * 1.3f, hy + hs * 0.1f, hx, hy + hs * 0.9f)
                heartPath.close()
                drawPath(
                    path = heartPath,
                    color = (if (i % 2 == 0) accentHeart else Color(0xFFFFD166)).copy(alpha = fade),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CouplePetCareSheet(
    petState: CouplePetState,
    liveStats: LivePetStats,
    partnerName: String,
    onFeed: (String) -> Unit,
    onPet: () -> Unit,
    onTrick: (PetTrick) -> Unit,
    onCustomize: (name: String, coatId: String, accessoryId: String) -> Unit,
    onTuck: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LoveTheme.colors
    var editName by remember(petState.name) { mutableStateOf(petState.name) }
    var selectedCoat by remember(petState.coatId) { mutableStateOf(petState.coatId) }
    var selectedAcc by remember(petState.equippedAccessoryId) { mutableStateOf(petState.equippedAccessoryId) }
    var previewBounce by remember { mutableIntStateOf(0) }
    val previewHeart = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    val unlockedTricks = remember(liveStats.stage) { CouplePetEngine.unlockedTricks(liveStats.stage) }
    val unlockedAcc = remember(liveStats.stage) { CouplePetEngine.unlockedAccessories(liveStats.stage).toSet() }

    BackHandler { onDismiss() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.68f))
            .imePadding()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
            .padding(LoveSpacing.Space200),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space100),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(LoveRadius.R24))
                .background(colors.surfacePrimary)
                .border(1.5.dp, colors.actionPrimary, RoundedCornerShape(LoveRadius.R24))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .verticalScroll(rememberScrollState())
                .padding(LoveSpacing.Space200),
        ) {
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
                    label = if (liveStats.coopHarmonyToday) "Co-parent bonus!" else "Stage ${liveStats.stage.level}/6",
                    iconRes = LoveIcons.Heart,
                    tone = if (liveStats.coopHarmonyToday) colors.success else colors.textAccent,
                )
            }

            // Live Interactive Puppy Stage Preview + Growth Progress
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space100),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(LoveRadius.R16))
                    .background(colors.surfaceSecondary)
                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(LoveRadius.R16))
                    .clickable {
                        previewBounce++
                        onPet()
                        scope.launch {
                            previewHeart.snapTo(0f)
                            previewHeart.animateTo(1f, tween(700))
                        }
                    }
                    .padding(LoveSpacing.Space100),
            ) {
                CoupleDogCanvas(
                    coat = PetBreedCoat.fromId(selectedCoat),
                    stage = liveStats.stage,
                    accessory = PetAccessory.fromId(selectedAcc),
                    visualMood = liveStats.visualMood,
                    isBlushing = previewHeart.value in 0.05f..0.90f,
                    isExcited = previewBounce > 0,
                    heartBurstProgress = previewHeart.value,
                    size = 86.dp,
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PetStatMeterRow("Belly", liveStats.belly, colors.warning)
                    PetStatMeterRow("Mood", liveStats.mood, colors.actionPrimary)
                    PetStatMeterRow("Energy", liveStats.energy, colors.fertileTone)
                    if (petState.lastActionSummary.isNotBlank()) {
                        Text(
                            text = petState.lastActionSummary,
                            style = LoveTheme.type.caption5,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Text(
                            text = "Care with $partnerName today for +25 Co-Parent XP!",
                            style = LoveTheme.type.caption5,
                            color = colors.textSecondary,
                            maxLines = 2,
                        )
                    }
                }
            }

            // Growth Progress Bar to Next Stage
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = liveStats.stage.perkSummary,
                        style = LoveTheme.type.caption5,
                        color = colors.textSecondary,
                    )
                    Text(
                        text = if (liveStats.xpToNextStage > 0) "${liveStats.xpToNextStage} XP to next" else "Max stage!",
                        style = LoveTheme.type.monoCaption,
                        color = colors.textAccent,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(LoveRadius.Full))
                        .background(colors.surfaceSecondary),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(liveStats.stageProgress)
                            .height(8.dp)
                            .clip(RoundedCornerShape(LoveRadius.Full))
                            .background(colors.actionPrimary),
                    )
                }
            }

            // Primary Care Actions (Feed Treats + Belly Rub)
            Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
                LoveButton(
                    text = "Feed treat",
                    leadingIcon = LoveIcons.Gift,
                    onClick = {
                        val treats = listOf("strawberry pup-cup", "matcha biscuit", "heart bone")
                        onFeed(treats[previewBounce++ % treats.size])
                        scope.launch {
                            previewHeart.snapTo(0f)
                            previewHeart.animateTo(1f, tween(700))
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                LoveButton(
                    text = "Belly rub",
                    leadingIcon = LoveIcons.Heart,
                    variant = LoveButtonVariant.Secondary,
                    onClick = {
                        previewBounce++
                        onPet()
                        scope.launch {
                            previewHeart.snapTo(0f)
                            previewHeart.animateTo(1f, tween(700))
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            // Tricks Row (Unlocked + Upcoming)
            Text(text = "Play tricks (double-tap pup anytime!)", style = LoveTheme.type.title4, color = colors.textPrimary)
            Row(
                horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space50),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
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

            // Coat Style & Unlockable Wardrobe
            Text(text = "Coat & accessories", style = LoveTheme.type.title4, color = colors.textPrimary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space50),
                verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space50),
            ) {
                PetBreedCoat.entries.forEach { coat ->
                    LoveSelectChip(
                        label = coat.label,
                        selected = selectedCoat == coat.id,
                        onClick = {
                            selectedCoat = coat.id
                            onCustomize(editName, coat.id, selectedAcc)
                        },
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space50),
                verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space50),
            ) {
                PetAccessory.entries.forEach { acc ->
                    val unlocked = acc in unlockedAcc
                    LoveSelectChip(
                        label = if (unlocked) acc.label else "${acc.label} (D${acc.minStage.minDays})",
                        selected = selectedAcc == acc.id,
                        iconRes = if (unlocked) LoveIcons.Star else LoveIcons.Lock,
                        onClick = {
                            if (unlocked) {
                                selectedAcc = acc.id
                                onCustomize(editName, selectedCoat, acc.id)
                            }
                        },
                    )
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
                        onCustomize(editName, selectedCoat, selectedAcc)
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
