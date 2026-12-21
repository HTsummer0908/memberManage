package com.membermanage.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.membermanage.app.domain.summary.ConsumptionTrend
import com.membermanage.app.domain.summary.TrendPeriod
import com.membermanage.app.ui.theme.ExpenseOrange
import com.membermanage.app.ui.theme.IncomeGreen
import com.membermanage.app.ui.theme.PrimaryBlue
import com.membermanage.app.ui.theme.PrimaryIndigo
import com.membermanage.app.util.Formatters

@Composable
fun TrendChartCard(
    trend: ConsumptionTrend,
    selectedPeriod: TrendPeriod,
    onSelectPeriod: (TrendPeriod) -> Unit,
    highlightPeriodSwitcher: Boolean = false,
    modifier: Modifier = Modifier
) {
    var selectedBarIndex by remember(trend.period, trend.points.size) {
        mutableIntStateOf(trend.points.indexOfLast { it.consumeCents > 0 }.takeIf { it >= 0 } ?: trend.points.lastIndex)
    }

    var animationTrigger by remember(trend.period, trend.totalConsumeCents) { mutableStateOf(false) }
    LaunchedEffect(trend.period, trend.totalConsumeCents) {
        animationTrigger = true
    }
    val animProgress by animateFloatAsState(
        targetValue = if (animationTrigger) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "barGrowth"
    )

    val points = trend.points
    val maxConsume = remember(points) {
        (points.maxOfOrNull { it.consumeCents } ?: 0L).coerceAtLeast(100L)
    }

    val activePoint = points.getOrNull(selectedBarIndex)

    LedgerCard(modifier = modifier) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "消费趋势",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                // Segmented period switcher
                val pulseAlpha = if (highlightPeriodSwitcher) {
                    val inf = rememberInfiniteTransition(label = "periodPulse")
                    inf.animateFloat(
                        initialValue = 0.35f,
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
                        label = "pulseAlpha"
                    ).value
                } else 0f
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    border = if (highlightPeriodSwitcher) {
                        BorderStroke(2.dp, PrimaryBlue.copy(alpha = pulseAlpha))
                    } else null
                ) {
                    Row(modifier = Modifier.padding(3.dp)) {
                        TrendPeriod.entries.forEach { period ->
                            val isSelected = period == selectedPeriod
                            val bgColor by animateColorAsState(
                                targetValue = if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent,
                                animationSpec = tween(180),
                                label = "tabBg"
                            )
                            val txtColor by animateColorAsState(
                                targetValue = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                animationSpec = tween(180),
                                label = "tabTxt"
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(bgColor)
                                    .clickable { onSelectPeriod(period) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = period.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = txtColor
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            AnimatedContent(
                targetState = trend,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                label = "trendMetrics"
            ) { current ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MetricItem(
                        label = "${current.period.label}消费",
                        value = Formatters.formatCents(current.totalConsumeCents),
                        valueColor = ExpenseOrange,
                        modifier = Modifier.weight(1.1f)
                    )
                    MetricItem(
                        label = "充值",
                        value = Formatters.formatCents(current.totalRechargeCents),
                        valueColor = IncomeGreen,
                        modifier = Modifier.weight(1f)
                    )
                    MetricItem(
                        label = "游玩时长",
                        value = Formatters.formatDuration(current.totalPlayMinutes),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (activePoint != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${activePoint.tooltipLabel} · ${activePoint.txCount}笔",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "消费 ${Formatters.formatCents(activePoint.consumeCents)}" +
                                if (activePoint.playMinutes > 0) " · ${Formatters.formatDuration(activePoint.playMinutes)}" else "",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            val gridColor = MaterialTheme.colorScheme.outlineVariant
            val inactiveBarColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
            val activeBrush = Brush.verticalGradient(listOf(PrimaryBlue, PrimaryIndigo))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .pointerInput(points) {
                        detectTapGestures { offset ->
                            if (points.isNotEmpty()) {
                                val slotWidth = size.width.toFloat() / points.size
                                val tapped = (offset.x / slotWidth).toInt().coerceIn(0, points.lastIndex)
                                selectedBarIndex = tapped
                            }
                        }
                    }
            ) {
                val chartHeight = size.height
                val chartWidth = size.width
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                listOf(0.25f, 0.5f, 0.75f, 1f).forEach { fraction ->
                    val y = chartHeight * (1f - fraction)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(chartWidth, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dashEffect
                    )
                }

                if (points.isNotEmpty()) {
                    val slotWidth = chartWidth / points.size
                    val barWidth = (slotWidth * 0.58f).coerceIn(4.dp.toPx(), 26.dp.toPx())

                    points.forEachIndexed { index, point ->
                        val ratio = (point.consumeCents.toFloat() / maxConsume.toFloat()).coerceIn(0f, 1f)
                        val barHeight = (chartHeight * 0.92f) * ratio * animProgress
                        val x = index * slotWidth + (slotWidth - barWidth) / 2f
                        val isSelected = index == selectedBarIndex
                        val effectiveHeight = if (point.consumeCents > 0L) barHeight.coerceAtLeast(4.dp.toPx()) else 2.dp.toPx()
                        val y = chartHeight - effectiveHeight
                        val corner = (barWidth / 2f).coerceAtMost(6.dp.toPx())

                        if (isSelected) {
                            drawRoundRect(
                                brush = activeBrush,
                                topLeft = Offset(x, y),
                                size = Size(barWidth, effectiveHeight),
                                cornerRadius = CornerRadius(corner, corner)
                            )
                        } else {
                            drawRoundRect(
                                color = if (point.consumeCents > 0L) inactiveBarColor else gridColor,
                                topLeft = Offset(x, y),
                                size = Size(barWidth, effectiveHeight),
                                cornerRadius = CornerRadius(corner, corner)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (selectedPeriod == TrendPeriod.MONTH && points.size >= 5) {
                val labelIndices = listOf(0, 7, 14, 21, points.lastIndex)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    labelIndices.forEach { idx ->
                        val p = points[idx]
                        val text = if (idx == points.lastIndex) "今天" else p.tooltipLabel
                        Text(
                            text = text,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (idx == selectedBarIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (idx == selectedBarIndex) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1
                        )
                    }
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth()) {
                    points.forEachIndexed { index, point ->
                        val isSelected = index == selectedBarIndex
                        Text(
                            text = point.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
