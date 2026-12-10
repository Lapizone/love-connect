package com.loveconnect.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.loveconnect.core.common.time.LoveTimeFormatter
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MONTH_SHORT_NAMES = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
private val PRETTY_DATE_FMT = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())

/**
 * Tappable rounded field that opens a smooth Scrollable Wheel Date Picker (Month · Day · Year).
 * Eliminates manual YYYY-MM-DD typing and formatting mistakes everywhere in Love Connect!
 */
@Composable
fun LoveDatePickerField(
    label: String,
    dateIso: String,
    onDateSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    emptyPlaceholder: String? = null,
    defaultPickerDate: LocalDate = LocalDate.now(),
) {
    val colors = LoveTheme.colors
    val tapFeedback = LocalLoveTapFeedback.current
    var openDialog by remember { mutableStateOf(false) }
    val parsedOrNull = remember(dateIso) {
        if (dateIso.isBlank()) null else runCatching { LocalDate.parse(dateIso) }.getOrNull()
    }
    val pickerInitial = parsedOrNull ?: defaultPickerDate

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 54.dp)
            .clip(RoundedCornerShape(LoveRadius.R16))
            .background(colors.surfaceSecondary)
            .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R16))
            .clickable {
                tapFeedback()
                openDialog = true
            }
            .padding(horizontal = LoveSpacing.Space200, vertical = LoveSpacing.Space100),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            LoveIcon(iconRes = LoveIcons.Calendar, contentDescription = null, tint = colors.textAccent, size = 18.dp)
            Spacer(modifier = Modifier.width(LoveSpacing.Space100))
            Column {
                Text(text = label, style = LoveTheme.type.caption5, color = colors.textSecondary)
                Text(
                    text = parsedOrNull?.format(PRETTY_DATE_FMT) ?: (emptyPlaceholder ?: pickerInitial.format(PRETTY_DATE_FMT)),
                    style = LoveTheme.type.title4,
                    color = if (parsedOrNull == null && emptyPlaceholder != null) colors.textTertiary else colors.textPrimary,
                )
            }
        }
        LoveIcon(iconRes = LoveIcons.CaretRight, contentDescription = "Pick date", tint = colors.iconSubtle, size = 16.dp)
    }

    if (openDialog) {
        LoveWheelDatePickerDialog(
            title = label,
            initialDate = pickerInitial,
            onDismiss = { openDialog = false },
            onConfirm = { picked ->
                onDateSelected(picked.toString())
                openDialog = false
            },
        )
    }
}

/**
 * Tappable rounded field that opens a smooth Scrollable Wheel Time Picker (Hour · Minute · AM/PM).
 * Eliminates manual HH:MM typing everywhere in Love Connect!
 */
@Composable
fun LoveTimePickerField(
    label: String,
    hour24: Int,
    minute: Int,
    onTimeSelected: (hour24: Int, minute: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LoveTheme.colors
    val tapFeedback = LocalLoveTapFeedback.current
    val use24Hour = LocalUse24HourTime.current
    var openDialog by remember { mutableStateOf(false) }
    val formatted = remember(hour24, minute, use24Hour) {
        LoveTimeFormatter.formatHourMinute(hour24, minute, use24Hour)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 54.dp)
            .clip(RoundedCornerShape(LoveRadius.R16))
            .background(colors.surfaceSecondary)
            .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R16))
            .clickable {
                tapFeedback()
                openDialog = true
            }
            .padding(horizontal = LoveSpacing.Space200, vertical = LoveSpacing.Space100),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            LoveIcon(iconRes = LoveIcons.Clock, contentDescription = null, tint = colors.textAccent, size = 18.dp)
            Spacer(modifier = Modifier.width(LoveSpacing.Space100))
            Column {
                Text(text = label, style = LoveTheme.type.caption5, color = colors.textSecondary)
                Text(text = formatted, style = LoveTheme.type.monoBody, color = colors.textPrimary)
            }
        }
        LoveIcon(iconRes = LoveIcons.CaretRight, contentDescription = "Pick time", tint = colors.iconSubtle, size = 16.dp)
    }

    if (openDialog) {
        LoveWheelTimePickerDialog(
            title = label,
            initialHour24 = hour24,
            initialMinute = minute,
            onDismiss = { openDialog = false },
            onConfirm = { h, m ->
                onTimeSelected(h, m)
                openDialog = false
            },
        )
    }
}

@Composable
fun LoveWheelDatePickerDialog(
    title: String,
    initialDate: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
) {
    val colors = LoveTheme.colors
    val currentYear = LocalDate.now().year
    val years = remember(currentYear) { (1950..(currentYear + 5)).toList() }
    var selectedYear by remember { mutableIntStateOf(initialDate.year.coerceIn(years.first(), years.last())) }
    var selectedMonth by remember { mutableIntStateOf(initialDate.monthValue) } // 1..12
    val maxDay = remember(selectedYear, selectedMonth) { YearMonth.of(selectedYear, selectedMonth).lengthOfMonth() }
    var selectedDay by remember { mutableIntStateOf(initialDate.dayOfMonth.coerceIn(1, maxDay)) }

    LaunchedEffect(maxDay) {
        if (selectedDay > maxDay) selectedDay = maxDay
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(LoveRadius.R24))
                .background(colors.surfacePrimary)
                .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R24))
                .padding(LoveSpacing.Space200),
            verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space200),
        ) {
            Text(text = title, style = LoveTheme.type.title2, color = colors.textPrimary)

            Row(
                horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ScrollableWheelColumn(
                    items = MONTH_SHORT_NAMES,
                    selectedIndex = (selectedMonth - 1).coerceIn(0, 11),
                    onSelectedIndexChanged = { selectedMonth = it + 1 },
                    modifier = Modifier.weight(1.1f),
                )
                ScrollableWheelColumn(
                    items = (1..maxDay).map { "%02d".format(it) },
                    selectedIndex = (selectedDay - 1).coerceIn(0, maxDay - 1),
                    onSelectedIndexChanged = { selectedDay = it + 1 },
                    modifier = Modifier.weight(0.9f),
                )
                ScrollableWheelColumn(
                    items = years.map { "$it" },
                    selectedIndex = years.indexOf(selectedYear).coerceAtLeast(0),
                    onSelectedIndexChanged = { selectedYear = years[it.coerceIn(0, years.lastIndex)] },
                    modifier = Modifier.weight(1.1f),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
                LoveButton(
                    text = "Cancel",
                    variant = LoveButtonVariant.Secondary,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                LoveButton(
                    text = "Set date",
                    leadingIcon = LoveIcons.Check,
                    onClick = {
                        val safeDay = selectedDay.coerceIn(1, YearMonth.of(selectedYear, selectedMonth).lengthOfMonth())
                        onConfirm(LocalDate.of(selectedYear, selectedMonth, safeDay))
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun LoveWheelTimePickerDialog(
    title: String,
    initialHour24: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (hour24: Int, minute: Int) -> Unit,
) {
    val colors = LoveTheme.colors
    val use24Hour = LocalUse24HourTime.current
    var selectedHour24 by remember(initialHour24) { mutableIntStateOf(initialHour24.coerceIn(0, 23)) }
    var selectedMinute by remember(initialMinute) { mutableIntStateOf(initialMinute.coerceIn(0, 59)) }

    val selectedAmPmIdx = if (selectedHour24 >= 12) 1 else 0
    val selectedHour12 = when {
        selectedHour24 == 0 -> 12
        selectedHour24 > 12 -> selectedHour24 - 12
        else -> selectedHour24
    }

    val hours12 = remember { (1..12).map { String.format(Locale.US, "%02d", it) } }
    val hours24 = remember { (0..23).map { String.format(Locale.US, "%02d", it) } }
    val minutes = remember { (0..59).map { String.format(Locale.US, "%02d", it) } }
    val periods = remember { listOf("AM", "PM") }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(LoveRadius.R24))
                .background(colors.surfacePrimary)
                .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R24))
                .padding(LoveSpacing.Space200),
            verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space200),
        ) {
            Text(text = title, style = LoveTheme.type.title2, color = colors.textPrimary)

            Row(
                horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (use24Hour) {
                    ScrollableWheelColumn(
                        items = hours24,
                        selectedIndex = selectedHour24.coerceIn(0, 23),
                        onSelectedIndexChanged = { selectedHour24 = it.coerceIn(0, 23) },
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    ScrollableWheelColumn(
                        items = hours12,
                        selectedIndex = (selectedHour12 - 1).coerceIn(0, 11),
                        onSelectedIndexChanged = { idx ->
                            val h12 = (idx + 1).coerceIn(1, 12)
                            selectedHour24 = when {
                                selectedAmPmIdx == 0 && h12 == 12 -> 0
                                selectedAmPmIdx == 1 && h12 != 12 -> h12 + 12
                                else -> h12
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(text = ":", style = LoveTheme.type.heading5, color = colors.textAccent)
                ScrollableWheelColumn(
                    items = minutes,
                    selectedIndex = selectedMinute.coerceIn(0, 59),
                    onSelectedIndexChanged = { selectedMinute = it.coerceIn(0, 59) },
                    modifier = Modifier.weight(1f),
                )
                if (!use24Hour) {
                    ScrollableWheelColumn(
                        items = periods,
                        selectedIndex = selectedAmPmIdx,
                        onSelectedIndexChanged = { pmIdx ->
                            selectedHour24 = when {
                                pmIdx == 0 && selectedHour12 == 12 -> 0
                                pmIdx == 1 && selectedHour12 != 12 -> selectedHour12 + 12
                                else -> selectedHour12
                            }
                        },
                        modifier = Modifier.weight(0.9f),
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
                LoveButton(
                    text = "Cancel",
                    variant = LoveButtonVariant.Secondary,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                LoveButton(
                    text = "Set time",
                    leadingIcon = LoveIcons.Check,
                    onClick = { onConfirm(selectedHour24, selectedMinute) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ScrollableWheelColumn(
    items: List<String>,
    selectedIndex: Int,
    onSelectedIndexChanged: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LoveTheme.colors
    val tapFeedback = LocalLoveTapFeedback.current
    val itemHeight = 42.dp
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
    val fling = rememberSnapFlingBehavior(lazyListState = listState)
    val scope = rememberCoroutineScope()

    val centerIndex by remember(items.size) {
        derivedStateOf {
            if (items.isEmpty()) return@derivedStateOf 0
            val layout = listState.layoutInfo
            val visible = layout.visibleItemsInfo
            if (visible.isEmpty()) {
                listState.firstVisibleItemIndex.coerceIn(0, items.lastIndex)
            } else {
                val viewportCenter = (layout.viewportStartOffset + layout.viewportEndOffset) / 2
                visible.minByOrNull { item ->
                    kotlin.math.abs((item.offset + item.size / 2) - viewportCenter)
                }?.index?.coerceIn(0, items.lastIndex) ?: 0
            }
        }
    }

    // Commit wheel selection only once scrolling settles so programmatic tap scrolls never fight intermediate ticks
    LaunchedEffect(listState.isScrollInProgress, centerIndex) {
        if (!listState.isScrollInProgress && items.isNotEmpty() && centerIndex != selectedIndex) {
            tapFeedback()
            onSelectedIndexChanged(centerIndex)
        }
    }

    // Align wheel scroll if selectedIndex was clamped externally (e.g., Feb 31 -> Feb 28)
    LaunchedEffect(selectedIndex, items.size) {
        val clamped = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
        if (!listState.isScrollInProgress && centerIndex != clamped && items.isNotEmpty()) {
            listState.scrollToItem(clamped)
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(itemHeight * 3)
            .clip(RoundedCornerShape(LoveRadius.R16))
            .background(colors.surfaceSecondary)
            .border(1.dp, colors.borderSubtle, RoundedCornerShape(LoveRadius.R16)),
    ) {
        // Center selection highlight band
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(itemHeight)
                .padding(horizontal = LoveSpacing.Space50)
                .clip(RoundedCornerShape(LoveRadius.R12))
                .background(colors.surfaceAccentSubtle)
                .border(1.dp, colors.borderAction, RoundedCornerShape(LoveRadius.R12)),
        )

        LazyColumn(
            state = listState,
            flingBehavior = fling,
            contentPadding = PaddingValues(vertical = itemHeight),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(items.size) { idx ->
                val isCentered = idx == centerIndex
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(itemHeight)
                        .clickable {
                            tapFeedback()
                            scope.launch {
                                listState.animateScrollToItem(idx)
                                onSelectedIndexChanged(idx)
                            }
                        },
                ) {
                    Text(
                        text = items[idx],
                        style = if (isCentered) LoveTheme.type.title2 else LoveTheme.type.body6,
                        color = if (isCentered) colors.textPrimary else colors.textTertiary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
