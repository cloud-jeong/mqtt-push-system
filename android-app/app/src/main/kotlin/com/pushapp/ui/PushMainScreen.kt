package com.pushapp.ui

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.pushapp.data.PushMessage
import com.pushapp.data.PushType
import java.text.SimpleDateFormat
import java.util.*

// ── 메인 화면 ─────────────────────────────────────────────
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PushMainScreen(viewModel: PushViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(Unit) { viewModel.startMqttService() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Push 알림", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = Color.White
                ),
                actions = {
                    // 연결 상태 표시
                    ConnectionStatusDot(isConnected = uiState.isConnected)
                    Spacer(Modifier.width(8.dp))
                    if (uiState.messages.isNotEmpty()) {
                        IconButton(onClick = { viewModel.clearAll() }) {
                            Icon(Icons.Default.DeleteSweep, "전체 삭제", tint = Color.White)
                        }
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // 통계 카드
            StatsCard(
                unreadCount = uiState.unreadCount,
                totalCount = uiState.messages.size,
                deviceId = uiState.deviceId
            )

            // 필터 탭
            FilterTabRow(
                selectedFilter = uiState.filter,
                onFilterSelect = viewModel::setFilter
            )

            // 메시지 목록
            if (uiState.messages.isEmpty()) {
                EmptyState()
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(uiState.messages, key = { it.id }) { message ->
                        PushMessageCard(
                            message = message,
                            onClick = { viewModel.markAsRead(message.id) }
                        )
                    }
                }
            }
        }
    }
}

// ── 통계 카드 ─────────────────────────────────────────────
@Composable
fun StatsCard(unreadCount: Int, totalCount: Int, deviceId: String) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatItem("전체", totalCount.toString(), Icons.Default.Notifications)
            VerticalDivider(modifier = Modifier.height(40.dp))
            StatItem("미읽음", unreadCount.toString(), Icons.Default.MarkEmailUnread,
                     color = if (unreadCount > 0) MaterialTheme.colorScheme.error else null)
            VerticalDivider(modifier = Modifier.height(40.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.PhoneAndroid, null, modifier = Modifier.size(20.dp))
                Text(
                    text = deviceId.take(8) + "...",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    }
}

@Composable
fun StatItem(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color? = null) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, modifier = Modifier.size(20.dp),
             tint = color ?: MaterialTheme.colorScheme.onSecondaryContainer)
        Text(value, fontWeight = FontWeight.Bold, fontSize = 18.sp,
             color = color ?: MaterialTheme.colorScheme.onSecondaryContainer)
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

// ── 필터 탭 ───────────────────────────────────────────────
@Composable
fun FilterTabRow(selectedFilter: FilterType, onFilterSelect: (FilterType) -> Unit) {
    val filters = listOf(
        FilterType.ALL to "전체",
        FilterType.ALARM to "알람",
        FilterType.NOTIFICATION to "알림",
        FilterType.UNREAD to "미읽음"
    )
    ScrollableTabRow(
        selectedTabIndex = filters.indexOfFirst { it.first == selectedFilter },
        edgePadding = 12.dp
    ) {
        filters.forEach { (type, label) ->
            Tab(
                selected = selectedFilter == type,
                onClick = { onFilterSelect(type) },
                text = { Text(label) }
            )
        }
    }
}

// ── 메시지 카드 ───────────────────────────────────────────
@Composable
fun PushMessageCard(message: PushMessage, onClick: () -> Unit) {
    val isAlarm = message.type == PushType.ALARM
    val bgColor = when {
        isAlarm && !message.isRead -> MaterialTheme.colorScheme.errorContainer
        !message.isRead -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (!message.isRead) 4.dp else 1.dp
        )
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 타입 아이콘
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(
                        if (isAlarm) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isAlarm) Icons.Default.Alarm else Icons.Default.Notifications,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = message.title,
                        fontWeight = if (!message.isRead) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 15.sp,
                        modifier = Modifier.weight(1f)
                    )
                    if (!message.isRead) {
                        Spacer(Modifier.width(4.dp))
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.error)
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = message.body,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TypeChip(message.type)
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = formatTime(message.receivedAt),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun TypeChip(type: PushType) {
    val (label, color) = when (type) {
        PushType.ALARM -> "알람" to MaterialTheme.colorScheme.error
        PushType.NOTIFICATION -> "알림" to MaterialTheme.colorScheme.primary
        PushType.SILENT -> "무음" to MaterialTheme.colorScheme.outline
        PushType.COMMAND -> "명령" to MaterialTheme.colorScheme.tertiary
    }
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = color.copy(alpha = 0.15f)
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun ConnectionStatusDot(isConnected: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (isConnected) Color(0xFF4CAF50) else Color(0xFFF44336))
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = if (isConnected) "연결됨" else "연결 중",
            fontSize = 12.sp,
            color = Color.White
        )
    }
}

@Composable
fun EmptyState() {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Default.NotificationsNone, null,
             modifier = Modifier.size(64.dp),
             tint = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.height(16.dp))
        Text("수신된 알림이 없습니다", color = MaterialTheme.colorScheme.outline)
    }
}

private fun formatTime(timestamp: Long): String {
    val sdf = SimpleDateFormat("MM/dd HH:mm", Locale.KOREA)
    return sdf.format(Date(timestamp))
}
