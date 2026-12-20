package com.loveconnect.app.feature.notes_tasks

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.loveconnect.app.data.LoveRepository
import com.loveconnect.core.common.model.SurfaceSlot
import com.loveconnect.core.designsystem.components.LocalLoveTapFeedback
import com.loveconnect.core.designsystem.components.LoveBackgroundCanvas
import com.loveconnect.core.designsystem.components.LoveButton
import com.loveconnect.core.designsystem.components.LoveButtonVariant
import com.loveconnect.core.designsystem.components.LoveCard
import com.loveconnect.core.designsystem.components.LoveConfirmDeleteDialog
import com.loveconnect.core.designsystem.components.LoveDatePickerField
import com.loveconnect.core.designsystem.components.LoveIcon
import com.loveconnect.core.designsystem.components.LoveStatusPill
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

@Composable
fun NotesTasksScreen(
    repository: LoveRepository,
    onBack: () -> Unit,
) {
    val colors = LoveTheme.colors
    val scope = rememberCoroutineScope()
    val tapFeedback = LocalLoveTapFeedback.current
    val notes by repository.notesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    var pendingDeleteNoteId by remember { mutableStateOf<String?>(null) }
    val tasks by repository.tasksFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    var activeTab by remember { mutableIntStateOf(0) }
    var noteTitle by remember { mutableStateOf("") }
    var noteBody by remember { mutableStateOf("") }
    var pinToFridge by remember { mutableStateOf(false) }
    var isSecretGift by remember { mutableStateOf(false) }
    var unlockDaysDelay by remember { mutableIntStateOf(0) }

    var taskTitle by remember { mutableStateOf("") }
    var taskAssignee by remember { mutableStateOf("BOTH") }
    var taskDueDateIso by remember { mutableStateOf(LocalDate.now().plusDays(1).toString()) }

    LoveBackgroundCanvas(slot = SurfaceSlot.SPACE) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = LoveSpacing.Space200)
                .padding(top = LoveSpacing.Space200, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space200),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .defaultMinSize(minWidth = LoveSpacing.MinTouchTarget, minHeight = LoveSpacing.MinTouchTarget)
                        .clip(RoundedCornerShape(LoveRadius.R16))
                        .background(colors.surfacePrimary)
                        .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R16))
                        .clickable { tapFeedback(); onBack() },
                ) {
                    LoveIcon(iconRes = LoveIcons.ArrowLeft, contentDescription = "Back")
                }
                Spacer(modifier = Modifier.width(LoveSpacing.Space100))
                Text(text = "Notes & tasks", style = LoveTheme.type.heading5, color = colors.textPrimary)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
                LoveButton(
                    text = "Notes (${notes.size})",
                    leadingIcon = LoveIcons.Note,
                    variant = if (activeTab == 0) LoveButtonVariant.Primary else LoveButtonVariant.Secondary,
                    onClick = { activeTab = 0 },
                    modifier = Modifier.weight(1f),
                )
                LoveButton(
                    text = "Tasks (${tasks.count { !it.completed }})",
                    leadingIcon = LoveIcons.CheckCircle,
                    variant = if (activeTab == 1) LoveButtonVariant.Primary else LoveButtonVariant.Secondary,
                    onClick = { activeTab = 1 },
                    modifier = Modifier.weight(1f),
                )
            }

            if (activeTab == 0) {
                LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth()) {
                    Text(text = "New note or letter", style = LoveTheme.type.title3, color = colors.textPrimary)
                    Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                    OutlinedTextField(
                        value = noteTitle,
                        onValueChange = { noteTitle = it },
                        label = { Text("Title") },
                        singleLine = true,
                        shape = RoundedCornerShape(LoveRadius.R16),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                    OutlinedTextField(
                        value = noteBody,
                        onValueChange = { noteBody = it },
                        label = { Text("Write note...") },
                        shape = RoundedCornerShape(LoveRadius.R16),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                    Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
                        LoveButton(
                            text = if (pinToFridge) "Pinned to Us" else "Pin to Us",
                            variant = if (pinToFridge) LoveButtonVariant.Primary else LoveButtonVariant.Secondary,
                            onClick = { pinToFridge = !pinToFridge },
                            modifier = Modifier.weight(1f),
                        )
                        LoveButton(
                            text = if (isSecretGift) "Private" else "Shared",
                            leadingIcon = if (isSecretGift) LoveIcons.Gift else LoveIcons.Users,
                            variant = if (isSecretGift) LoveButtonVariant.Primary else LoveButtonVariant.Secondary,
                            onClick = { isSecretGift = !isSecretGift },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                    Text(text = "Open-When time seal", style = LoveTheme.type.caption4, color = colors.textSecondary)
                    Spacer(modifier = Modifier.height(LoveSpacing.Space50))
                    Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space50), modifier = Modifier.fillMaxWidth()) {
                        listOf(0 to "Now", 1 to "+1d", 7 to "+7d", 30 to "+30d").forEach { (days, lbl) ->
                            val selected = unlockDaysDelay == days
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 44.dp)
                                    .clip(RoundedCornerShape(LoveRadius.Full))
                                    .background(if (selected) colors.surfaceAccentSubtle else colors.surfaceSecondary)
                                    .border(
                                        1.dp,
                                        if (selected) colors.borderAction else colors.borderPrimary,
                                        RoundedCornerShape(LoveRadius.Full),
                                    )
                                    .clickable { tapFeedback(); unlockDaysDelay = days }
                                    .padding(vertical = LoveSpacing.Space50),
                            ) {
                                Text(
                                    text = lbl,
                                    style = LoveTheme.type.caption4,
                                    color = if (selected) colors.textAccent else colors.textSecondary,
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                    LoveButton(
                        text = if (unlockDaysDelay > 0) "Seal letter" else "Save note",
                        leadingIcon = if (unlockDaysDelay > 0) LoveIcons.Envelope else LoveIcons.Check,
                        enabled = noteTitle.isNotBlank() && noteBody.isNotBlank(),
                        onClick = {
                            val titleToSave = noteTitle
                            val bodyToSave = noteBody
                            val isPinned = pinToFridge && !isSecretGift && unlockDaysDelay == 0
                            val isPriv = isSecretGift
                            val delayDays = unlockDaysDelay
                            noteTitle = ""
                            noteBody = ""
                            pinToFridge = false
                            isSecretGift = false
                            unlockDaysDelay = 0
                            scope.launch {
                                val unlockAt = if (delayDays > 0) {
                                    System.currentTimeMillis() + delayDays * 86_400_000L
                                } else null
                                repository.saveNote(
                                    title = titleToSave,
                                    body = bodyToSave,
                                    category = when {
                                        delayDays > 0 -> "Letter"
                                        isPriv -> "GiftStash"
                                        else -> "Shared"
                                    },
                                    isPinnedFridge = isPinned,
                                    isPrivate = isPriv,
                                    unlockAtEpochMs = unlockAt,
                                )
                                repository.showTopToast(if (isPriv) "Saved private note" else "Shared note saved")
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                notes.forEach { note ->
                    val isTimeLocked = note.unlockAtEpochMs != null && note.unlockAtEpochMs!! > System.currentTimeMillis()
                    LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = note.title,
                                    style = LoveTheme.type.title3,
                                    color = colors.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.height(LoveSpacing.Space50))
                                LoveStatusPill(
                                    label = when {
                                        isTimeLocked -> "Sealed"
                                        note.isPrivate -> "Private"
                                        note.isPinnedFridge -> "Pinned"
                                        else -> note.category
                                    },
                                    iconRes = if (isTimeLocked) LoveIcons.Envelope else if (note.isPrivate) LoveIcons.Gift else LoveIcons.Note,
                                    tone = if (note.isPrivate || isTimeLocked) colors.warning else colors.textAccent,
                                )
                            }
                            // Delete note button (synced cleanly across BOTH phones!)
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .defaultMinSize(minWidth = LoveSpacing.MinTouchTarget, minHeight = LoveSpacing.MinTouchTarget)
                                    .clip(RoundedCornerShape(LoveRadius.R12))
                                    .background(colors.surfaceSecondary)
                                    .clickable {
                                        tapFeedback()
                                        pendingDeleteNoteId = note.id
                                    },
                            ) {
                                LoveIcon(
                                    iconRes = LoveIcons.Trash,
                                    contentDescription = "Delete note",
                                    tint = colors.iconSubtle,
                                    size = 18.dp,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                        if (isTimeLocked) {
                            val unlockStr = SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(note.unlockAtEpochMs!!))
                            Text(
                                text = "Sealed until $unlockStr.",
                                style = LoveTheme.type.body6,
                                color = colors.textSecondary,
                            )
                        } else {
                            Text(text = note.body, style = LoveTheme.type.body6, color = colors.textSecondary)
                        }
                    }
                }
            } else {
                LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth()) {
                    Text(text = "New shared task", style = LoveTheme.type.title3, color = colors.textPrimary)
                    Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                    OutlinedTextField(
                        value = taskTitle,
                        onValueChange = { taskTitle = it },
                        label = { Text("What needs doing?") },
                        singleLine = true,
                        shape = RoundedCornerShape(LoveRadius.R16),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                    LoveDatePickerField(
                        label = "Due date",
                        dateIso = taskDueDateIso,
                        onDateSelected = { taskDueDateIso = it },
                    )
                    Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                    Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space50), modifier = Modifier.fillMaxWidth()) {
                        listOf("ME" to "Me", "PARTNER" to "Partner", "BOTH" to "Together").forEach { (key, label) ->
                            LoveButton(
                                text = label,
                                variant = if (taskAssignee == key) LoveButtonVariant.Primary else LoveButtonVariant.Secondary,
                                onClick = { taskAssignee = key },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                    LoveButton(
                        text = "Add task",
                        leadingIcon = LoveIcons.Plus,
                        enabled = taskTitle.isNotBlank(),
                        onClick = {
                            val t = taskTitle
                            taskTitle = ""
                            scope.launch {
                                repository.addTask(t, taskAssignee, taskDueDateIso, "NONE")
                                repository.showTopToast("Shared task added")
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                tasks.forEach { task ->
                    LoveCard(
                        outerRadius = LoveRadius.R24,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { scope.launch { repository.toggleTaskCompleted(task.id, !task.completed) } },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                LoveIcon(
                                    iconRes = if (task.completed) LoveIcons.CheckCircle else LoveIcons.Circle,
                                    contentDescription = if (task.completed) "Completed" else "Pending",
                                    tint = if (task.completed) colors.success else colors.iconSubtle,
                                )
                                Spacer(modifier = Modifier.width(LoveSpacing.Space100))
                                Column {
                                    Text(
                                        text = task.title,
                                        style = LoveTheme.type.body2,
                                        color = if (task.completed) colors.textTertiary else colors.textPrimary,
                                    )
                                    Text(
                                        text = "Assigned: ${task.assignedTo}${task.dueDateIso?.let { " · Due $it" } ?: ""}",
                                        style = LoveTheme.type.caption5,
                                        color = colors.textSecondary,
                                    )
                                }
                            }
                            if (task.completed) {
                                LoveStatusPill(
                                    label = if (task.thankedByPartner) "Thanked" else "Thanks",
                                    iconRes = LoveIcons.Heart,
                                    tone = colors.textAccent,
                                    modifier = Modifier.clickable {
                                        tapFeedback()
                                        scope.launch { repository.thankPartnerForTask(task.id) }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    val delNoteId = pendingDeleteNoteId
    if (delNoteId != null) {
        LoveConfirmDeleteDialog(
            title = "Delete note?",
            message = "This note will be removed for both of you.",
            onConfirm = {
                pendingDeleteNoteId = null
                scope.launch { repository.deleteNote(delNoteId) }
            },
            onDismiss = { pendingDeleteNoteId = null },
        )
    }
}
