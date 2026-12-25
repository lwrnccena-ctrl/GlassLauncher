package com.fares.glass.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fares.glass.sys.Notice
import com.fares.glass.sys.Notices
import kotlinx.coroutines.delay

/** The notification list on the left of Control Center, like the iOS Notification Center. View only. */
@Composable
fun CcNotificationLog(progress: () -> Float, modifier: Modifier) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            now = System.currentTimeMillis()
        }
    }
    val list = rememberLazyListState()
    val newest = Notices.log.firstOrNull()
    // A new card arrives at the top: bring it into view.
    LaunchedEffect(newest) {
        now = System.currentTimeMillis()
        if (newest != null) list.animateScrollToItem(0)
    }
    LazyColumn(
        modifier.graphicsLayer { translationX = 40.dp.toPx() * (1f - progress().coerceIn(0f, 1f)) },
        state = list,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(Notices.log, key = { it.id }) { n -> NoticeCard(n, now, Modifier.animateItem()) }
    }
}

@Composable
private fun NoticeCard(n: Notice, now: Long, modifier: Modifier) {
    val minutes = ((now - n.postedAt) / 60_000).coerceAtLeast(0)
    val age = when {
        minutes < 1 -> "now"
        minutes < 60 -> "${minutes}m"
        else -> "${minutes / 60}h"
    }
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xD91E1E28)).padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val icon = n.icon
            if (icon != null) {
                Image(icon, null, Modifier.size(18.dp).clip(RoundedCornerShape(5.dp)))
            } else {
                Box(
                    Modifier.size(18.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFF7C62D6)),
                    contentAlignment = Alignment.Center,
                ) { BasicText(n.app.take(1), style = txt(Color.White, 10.sp, FontWeight.Bold)) }
            }
            Spacer(Modifier.width(6.dp))
            BasicText(
                n.app, Modifier.weight(1f), style = txt(Color.White.copy(alpha = 0.6f), 11.sp),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            BasicText(age, style = txt(Color.White.copy(alpha = 0.6f), 11.sp))
        }
        if (n.title.isNotEmpty()) {
            BasicText(n.title, style = txt(Color.White, 13.sp, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (n.text.isNotEmpty()) {
            BasicText(n.text, style = txt(Color.White.copy(alpha = 0.85f), 12.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}
