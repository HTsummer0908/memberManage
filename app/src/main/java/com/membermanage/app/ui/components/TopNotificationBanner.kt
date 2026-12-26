package com.membermanage.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.membermanage.app.ui.theme.ArrearsRed
import com.membermanage.app.ui.theme.IncomeGreen
import com.membermanage.app.ui.theme.PrimaryBlue

data class TopNotificationItem(
    val id: Long,
    val message: String
)

@Stable
class TopNotificationState {
    private var nextId by mutableLongStateOf(1L)
    var currentNotice by mutableStateOf<TopNotificationItem?>(null)
        private set
    var detailMessage by mutableStateOf<String?>(null)
        private set

    fun show(message: String) {
        val trimmed = message.trim()
        if (trimmed.isEmpty()) return
        currentNotice = TopNotificationItem(id = nextId++, message = trimmed)
    }

    fun dismissBanner() {
        currentNotice = null
    }

    fun openDetailFromBanner(item: TopNotificationItem) {
        currentNotice = null
        detailMessage = item.message
    }

    fun closeDetail() {
        detailMessage = null
    }
}

@Composable
fun rememberTopNotificationState(): TopNotificationState {
    return remember { TopNotificationState() }
}

@Composable
fun TopNotificationOverlay(
    state: TopNotificationState,
    durationMillis: Int = 3600,
    modifier: Modifier = Modifier
) {
    val active = state.currentNotice
    val progress = remember(active?.id) { Animatable(1f) }

    LaunchedEffect(active?.id) {
        if (active == null) return@LaunchedEffect
        progress.snapTo(1f)
        progress.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = durationMillis, easing = LinearEasing)
        )
        if (state.currentNotice?.id == active.id) {
            state.dismissBanner()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .zIndex(20f),
        contentAlignment = Alignment.TopCenter
    ) {
        AnimatedVisibility(
            visible = active != null,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(tween(180)),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(tween(160))
        ) {
            active?.let { item ->
                val isError = remember(item.message) {
                    listOf("失败", "错误", "异常", "请先", "不能", "无效").any { item.message.contains(it) }
                }
                val isSuccess = remember(item.message) {
                    !isError && listOf("成功", "已", "完成", "保存", "确认").any { item.message.contains(it) }
                }
                val accentColor: Color = when {
                    isError -> ArrearsRed
                    isSuccess -> IncomeGreen
                    else -> PrimaryBlue
                }
                val icon = when {
                    isError -> Icons.Default.ErrorOutline
                    isSuccess -> Icons.Default.CheckCircle
                    else -> Icons.Default.Notifications
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { state.openDetailFromBanner(item) }
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "点击查看完整内容",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { state.dismissBanner() },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "关闭提示",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        // Countdown progress bar at bottom of the notification card
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(accentColor.copy(alpha = 0.14f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(progress.value.coerceIn(0f, 1f))
                                    .fillMaxHeight()
                                    .background(accentColor)
                            )
                        }
                    }
                }
            }
        }
    }

    state.detailMessage?.let { fullText ->
        AlertDialog(
            onDismissRequest = { state.closeDetail() },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = null,
                        tint = PrimaryBlue
                    )
                    Text("通知详情", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Text(
                    text = fullText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            confirmButton = {
                TextButton(onClick = { state.closeDetail() }) {
                    Text("知道了", fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}
