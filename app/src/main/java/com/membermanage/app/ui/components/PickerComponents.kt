package com.membermanage.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.data.local.entity.CustomerType
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.ui.theme.ArrearsRed
import com.membermanage.app.ui.theme.IncomeGreen
import com.membermanage.app.ui.theme.SecondaryTeal
import com.membermanage.app.util.Formatters
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

internal fun calculateEqualWidthSlots(totalWidth: Int, count: Int): List<Pair<Int, Int>> {
    if (count <= 0) return emptyList()
    val safeTotal = totalWidth.coerceAtLeast(0)
    return List(count) { i ->
        val start = (i * safeTotal) / count
        val end = ((i + 1) * safeTotal) / count
        start to (end - start).coerceAtLeast(0)
    }
}

internal fun interpolatePillBounds(
    slotBounds: List<Pair<Int, Int>>,
    position: Float,
    maxWidth: Int
): Pair<Int, Int> {
    if (slotBounds.isEmpty()) return 0 to 0
    val safeMaxW = maxWidth.coerceAtLeast(0)
    val clamped = position.coerceIn(0f, slotBounds.lastIndex.toFloat())
    val lo = floor(clamped).toInt().coerceIn(0, slotBounds.lastIndex)
    val hi = ceil(clamped).toInt().coerceIn(0, slotBounds.lastIndex)
    val frac = (clamped - lo).coerceIn(0f, 1f)
    val (loX, loW) = slotBounds[lo]
    val (hiX, hiW) = slotBounds[hi]
    val drawX = (loX + (hiX - loX) * frac).roundToInt().coerceIn(0, safeMaxW)
    val drawW = (loW + (hiW - loW) * frac).roundToInt().coerceIn(0, (safeMaxW - drawX).coerceAtLeast(0))
    return drawX to drawW
}

@Composable
fun SegmentedPillBar(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    equalWidth: Boolean = true,
    outerCorner: Dp = 14.dp,
    innerCorner: Dp = 10.dp,
    trackPadding: Dp = 4.dp,
    itemVerticalPadding: Dp = 8.dp,
    itemHorizontalPadding: Dp = 4.dp,
    textStyle: TextStyle = MaterialTheme.typography.labelLarge,
    selectedFontWeight: FontWeight = FontWeight.Bold,
    unselectedFontWeight: FontWeight = FontWeight.Medium,
    border: BorderStroke? = null
) {
    if (options.isEmpty()) return
    val count = options.size
    val safeSelected = selectedIndex.coerceIn(0, options.lastIndex)
    val animIndex = remember { Animatable(safeSelected.toFloat()) }

    LaunchedEffect(safeSelected, count) {
        val target = safeSelected.toFloat()
        if (animIndex.value > (count - 1).toFloat()) {
            animIndex.snapTo(target)
        } else if (animIndex.value != target) {
            val distance = abs(animIndex.value - target)
            val durationMs = (180 + (distance * 30f).roundToInt()).coerceIn(180, 270)
            animIndex.animateTo(
                targetValue = target,
                animationSpec = androidx.compose.animation.core.tween(
                    durationMillis = durationMs,
                    easing = FastOutSlowInEasing
                )
            )
        }
    }

    val visualSelectedIndex by remember(count) {
        derivedStateOf {
            animIndex.value.roundToInt().coerceIn(0, count - 1)
        }
    }

    val thumbShape = remember(innerCorner) { RoundedCornerShape(innerCorner) }
    val surfaceModifier = if (equalWidth) modifier.fillMaxWidth() else modifier

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(outerCorner),
        border = border,
        modifier = surfaceModifier
    ) {
        Layout(
            modifier = Modifier.padding(trackPadding),
            content = {
                // Single sliding thumb rendered underneath labels so two tabs never highlight simultaneously
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = thumbShape,
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxSize()
                ) {}

                options.forEachIndexed { idx, label ->
                    val isVisualSelected = idx == visualSelectedIndex
                    val fgColor = if (isVisualSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Box(
                        modifier = Modifier
                            .clip(thumbShape)
                            .clickable(
                                interactionSource = remember(idx, count) { MutableInteractionSource() },
                                indication = null
                            ) { onSelect(idx) }
                            .padding(vertical = itemVerticalPadding, horizontal = itemHorizontalPadding),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = textStyle,
                            fontWeight = if (isVisualSelected) selectedFontWeight else unselectedFontWeight,
                            color = fgColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        ) { measurables, constraints ->
            val thumbMeasurable = measurables[0]
            val itemMeasurables = measurables.subList(1, measurables.size)

            val slotBounds: List<Pair<Int, Int>>
            val itemPlaceables: List<androidx.compose.ui.layout.Placeable>

            if (equalWidth && constraints.hasBoundedWidth) {
                val totalW = constraints.maxWidth.coerceAtLeast(count)
                val partitions = calculateEqualWidthSlots(totalW, count)
                slotBounds = partitions
                itemPlaceables = itemMeasurables.mapIndexed { i, measurable ->
                    val w = partitions[i].second
                    measurable.measure(
                        constraints.copy(minWidth = w, maxWidth = w, minHeight = 0)
                    )
                }
            } else if (equalWidth) {
                val loose = constraints.copy(minWidth = 0, minHeight = 0)
                val natural = itemMeasurables.map { it.measure(loose) }
                val maxSlotW = natural.maxOfOrNull { it.width } ?: 0
                itemPlaceables = itemMeasurables.map { measurable ->
                    measurable.measure(
                        constraints.copy(minWidth = maxSlotW, maxWidth = maxSlotW, minHeight = 0)
                    )
                }
                slotBounds = List(count) { i -> (i * maxSlotW) to maxSlotW }
            } else {
                val loose = constraints.copy(minWidth = 0, minHeight = 0)
                itemPlaceables = itemMeasurables.map { it.measure(loose) }
                var x = 0
                slotBounds = itemPlaceables.map { p ->
                    val pair = x to p.width
                    x += p.width
                    pair
                }
            }

            val totalWidth = slotBounds.sumOf { it.second }.coerceIn(constraints.minWidth, constraints.maxWidth)
            val rowHeight = (itemPlaceables.maxOfOrNull { it.height } ?: 0)
                .coerceIn(constraints.minHeight, constraints.maxHeight)

            val (drawX, drawW) = interpolatePillBounds(
                slotBounds = slotBounds,
                position = animIndex.value,
                maxWidth = totalWidth
            )

            val thumbPlaceable = thumbMeasurable.measure(
                Constraints.fixed(width = drawW, height = rowHeight)
            )

            layout(totalWidth, rowHeight) {
                thumbPlaceable.placeRelative(drawX, 0)
                itemPlaceables.forEachIndexed { i, p ->
                    val dy = ((rowHeight - p.height) / 2).coerceAtLeast(0)
                    p.placeRelative(slotBounds[i].first, dy)
                }
            }
        }
    }
}

@Composable
fun SelectorTriggerRow(
    label: String,
    value: String,
    placeholder: String = "请选择",
    leadingIcon: ImageVector? = null,
    supportingText: String? = null,
    trailingBadge: String? = null,
    trailingBadgeColor: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = value.ifBlank { placeholder },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (value.isNotBlank()) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (value.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!supportingText.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = supportingText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!trailingBadge.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = trailingBadge,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = trailingBadgeColor
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun WheelColumnPicker(
    values: List<Int>,
    selectedValue: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    labelFormatter: (Int) -> String = { "%02d".format(it) },
    unitSuffix: String = ""
) {
    val itemHeight = 40.dp
    val initialIndex = values.indexOf(selectedValue).coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val scope = rememberCoroutineScope()
    var isProgrammaticScroll by remember { mutableStateOf(false) }

    val centeredIndex by remember(values) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val visible = layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) {
                initialIndex
            } else {
                val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                visible.minByOrNull { abs((it.offset + it.size / 2) - viewportCenter) }?.index
                    ?.coerceIn(0, values.lastIndex) ?: initialIndex
            }
        }
    }

    LaunchedEffect(values) {
        snapshotFlow { centeredIndex }
            .distinctUntilChanged()
            .collect { idx ->
                if (!isProgrammaticScroll && idx in values.indices) {
                    val v = values[idx]
                    if (v != selectedValue) {
                        onValueChange(v)
                    }
                }
            }
    }

    LaunchedEffect(selectedValue, values) {
        val targetIdx = values.indexOf(selectedValue)
        if (targetIdx >= 0 && centeredIndex != targetIdx && !listState.isScrollInProgress) {
            isProgrammaticScroll = true
            try {
                listState.animateScrollToItem(targetIdx)
            } finally {
                isProgrammaticScroll = false
            }
        }
    }

    Box(
        modifier = modifier.height(itemHeight * 3),
        contentAlignment = Alignment.Center
    ) {
        // Center selection highlight bar
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(itemHeight)
        ) {}

        LazyColumn(
            state = listState,
            flingBehavior = flingBehavior,
            contentPadding = PaddingValues(vertical = itemHeight),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            items(values.size) { index ->
                val v = values[index]
                val isCenter = index == centeredIndex
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(itemHeight)
                        .clickable {
                            onValueChange(v)
                            scope.launch {
                                isProgrammaticScroll = true
                                try {
                                    listState.animateScrollToItem(index)
                                } finally {
                                    isProgrammaticScroll = false
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isCenter && unitSuffix.isNotEmpty()) {
                            "${labelFormatter(v)} $unitSuffix"
                        } else {
                            labelFormatter(v)
                        },
                        style = if (isCenter) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isCenter) FontWeight.Bold else FontWeight.Normal,
                        color = if (isCenter) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WheelTimePickerDialog(
    initialTime: LocalTime,
    title: String = "选择时间",
    onDismiss: () -> Unit,
    onConfirm: (LocalTime) -> Unit
) {
    var hour by remember(initialTime) { mutableIntStateOf(initialTime.hour) }
    var minute by remember(initialTime) { mutableIntStateOf(initialTime.minute) }
    var useKeyboardInput by remember { mutableStateOf(false) }

    val inputState = rememberTimePickerState(
        initialHour = hour,
        initialMinute = minute,
        is24Hour = true
    )

    val hoursList = remember { (0..23).toList() }
    val minutesList = remember { (0..59).toList() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, fontWeight = FontWeight.Bold)
                IconButton(
                    onClick = {
                        if (useKeyboardInput) {
                            hour = inputState.hour
                            minute = inputState.minute
                        } else {
                            inputState.hour = hour
                            inputState.minute = minute
                        }
                        useKeyboardInput = !useKeyboardInput
                    }
                ) {
                    Icon(
                        imageVector = if (useKeyboardInput) Icons.Default.Schedule else Icons.Default.Keyboard,
                        contentDescription = if (useKeyboardInput) "切换滚轮" else "切换键盘输入"
                    )
                }
            }
        },
        text = {
            if (useKeyboardInput) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TimeInput(state = inputState)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WheelColumnPicker(
                            values = hoursList,
                            selectedValue = hour,
                            onValueChange = { hour = it },
                            unitSuffix = "时",
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = ":",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        WheelColumnPicker(
                            values = minutesList,
                            selectedValue = minute,
                            onValueChange = { minute = it },
                            unitSuffix = "分",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0, 15, 30, 45).forEach { qMin ->
                            val selected = minute == qMin
                            Surface(
                                onClick = { minute = qMin },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = ":%02d".format(qMin),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val result = if (useKeyboardInput) {
                        LocalTime.of(inputState.hour, inputState.minute)
                    } else {
                        LocalTime.of(hour, minute)
                    }
                    onConfirm(result)
                }
            ) {
                Text("确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

@Composable
fun DurationWheelPickerDialog(
    initialHours: Int,
    initialMinutes: Int,
    startTime: LocalDateTime,
    onDismiss: () -> Unit,
    onConfirm: (hours: Int, minutes: Int) -> Unit
) {
    var hours by remember(initialHours) { mutableIntStateOf(initialHours.coerceIn(0, 24)) }
    var minutes by remember(initialMinutes) {
        mutableIntStateOf(if (hours == 24) 0 else initialMinutes.coerceIn(0, 59))
    }

    val hoursList = remember { (0..24).toList() }
    val minutesList = remember { (0..59).toList() }
    val previewEnd = remember(startTime, hours, minutes) {
        startTime.plusHours(hours.toLong()).plusMinutes(minutes.toLong())
    }
    val fmt = remember { DateTimeFormatter.ofPattern("MM-dd HH:mm") }
    val totalMinutes = hours * 60 + minutes

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("设置游玩时长", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WheelColumnPicker(
                        values = hoursList,
                        selectedValue = hours,
                        onValueChange = { newH ->
                            hours = newH
                            if (newH == 24) minutes = 0
                        },
                        labelFormatter = { it.toString() },
                        unitSuffix = "小时",
                        modifier = Modifier.weight(1f)
                    )
                    WheelColumnPicker(
                        values = minutesList,
                        selectedValue = minutes,
                        onValueChange = { newM ->
                            minutes = if (hours == 24) 0 else newM
                        },
                        labelFormatter = { "%02d".format(it) },
                        unitSuffix = "分钟",
                        modifier = Modifier.weight(1f)
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(
                            text = if (totalMinutes > 0) {
                                "时长：${Formatters.formatDuration(totalMinutes)}"
                            } else {
                                "请选择大于 0 的游玩时长"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (totalMinutes > 0) MaterialTheme.colorScheme.primary else ArrearsRed
                        )
                        if (totalMinutes > 0) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "将设置结束时间为 ${previewEnd.format(fmt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(hours, minutes) },
                enabled = totalMinutes > 0
            ) {
                Text("应用时长")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemberSearchPickerSheet(
    title: String = "选择客户",
    members: List<MemberEntity>,
    selectedMemberId: Long?,
    consumeCounts: Map<Long, Int> = emptyMap(),
    showCustomerTypeFilter: Boolean = true,
    onSelect: (MemberEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    var typeFilter by remember { mutableIntStateOf(0) } // 0=全部, 1=正式会员, 2=临时客

    val hasWalkIns = remember(members) { members.any { it.customerType == CustomerType.WALK_IN } }
    val filtered = remember(members, query, typeFilter) {
        members.filter { m ->
            val matchesType = when (typeFilter) {
                1 -> m.customerType != CustomerType.WALK_IN
                2 -> m.customerType == CustomerType.WALK_IN
                else -> true
            }
            val matchesQuery = query.isBlank() ||
                m.name.contains(query, ignoreCase = true) ||
                m.phone.contains(query, ignoreCase = true) ||
                m.source.contains(query, ignoreCase = true) ||
                m.favoriteGame.contains(query, ignoreCase = true) ||
                m.note.contains(query, ignoreCase = true)
            matchesType && matchesQuery
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("搜姓名 / 手机 / 来源 / 常玩游戏") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "清空")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (showCustomerTypeFilter && hasWalkIns) {
                SegmentedPillBar(
                    options = listOf("全部", "正式会员", "临时客"),
                    selectedIndex = typeFilter,
                    onSelect = { typeFilter = it }
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (filtered.isEmpty()) {
                    item {
                        Text(
                            text = "没有匹配的客户",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp)
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { m ->
                        val isSelected = m.id == selectedMemberId
                        val isWalkIn = m.customerType == CustomerType.WALK_IN
                        val cnt = consumeCounts[m.id] ?: 0
                        Surface(
                            onClick = {
                                onSelect(m)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = if (isWalkIn) SecondaryTeal.copy(alpha = 0.16f) else MaterialTheme.colorScheme.primaryContainer,
                                    shape = CircleShape,
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = m.name.take(1),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isWalkIn) SecondaryTeal else MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = m.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (isWalkIn) {
                                            StatusPill(
                                                text = "临时客",
                                                containerColor = SecondaryTeal.copy(alpha = 0.14f),
                                                contentColor = SecondaryTeal
                                            )
                                        }
                                        if (cnt >= 2) {
                                            StatusPill(
                                                text = "回头客",
                                                containerColor = IncomeGreen.copy(alpha = 0.14f),
                                                contentColor = IncomeGreen
                                            )
                                        }
                                    }
                                    val sub = listOfNotNull(
                                        m.source.takeIf { it.isNotBlank() },
                                        m.favoriteGame.takeIf { it.isNotBlank() },
                                        if (cnt > 0) "消费${cnt}次" else null
                                    ).joinToString(" · ")
                                    if (sub.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = Formatters.formatCents(m.balanceCents),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = when {
                                            m.balanceCents < 0 -> ArrearsRed
                                            m.balanceCents > 0 -> IncomeGreen
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchableTagPickerSheet(
    title: String,
    options: List<String>,
    selectedValue: String,
    placeholder: String = "搜索或输入标签",
    allowCustomInput: Boolean = true,
    allowClear: Boolean = true,
    clearLabel: String = "不设置 / 全部",
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val trimmedQuery = query.trim()

    val filteredOptions = remember(options, query) {
        options.filter { query.isBlank() || it.contains(trimmedQuery, ignoreCase = true) }
    }
    val canCreateCustom = allowCustomInput &&
        trimmedQuery.isNotEmpty() &&
        options.none { it.equals(trimmedQuery, ignoreCase = true) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (allowClear && selectedValue.isNotBlank()) {
                    TextButton(
                        onClick = {
                            onSelect("")
                            onDismiss()
                        }
                    ) {
                        Text(clearLabel)
                    }
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(placeholder) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "清空")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (canCreateCustom) {
                    item(key = "custom_create") {
                        Surface(
                            onClick = {
                                onSelect(trimmedQuery)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "使用并保存「$trimmedQuery」",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                items(filteredOptions, key = { it }) { opt ->
                    val isSelected = opt == selectedValue
                    Surface(
                        onClick = {
                            onSelect(opt)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = opt,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillingConfigPickerSheet(
    configs: List<BillingConfigWithRules>,
    selectedConfigId: Long?,
    onSelect: (BillingConfigWithRules) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "选择计费方案",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(configs, key = { it.config.id }) { item ->
                    val cfg = item.config
                    val isSelected = cfg.id == selectedConfigId
                    Surface(
                        onClick = {
                            onSelect(item)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = cfg.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (cfg.isDefault) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        StatusPill(
                                            text = "默认",
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "${Formatters.formatBillingUnit(cfg.billingUnitMinutes)} · 兜底 ${Formatters.formatCents(cfg.defaultHourlyPriceCents)}/h" +
                                        if (item.addons.isNotEmpty()) " · ${item.addons.size}项附加" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
