package com.kitapkaydir.app.ui.components

import com.kitapkaydir.app.ui.theme.Bosluk

import com.kitapkaydir.app.ui.L
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate

private val dayLabels get() = listOf(L.t("Pzt", "Mon"), L.t("Sal", "Tue"), L.t("Çar", "Wed"), L.t("Per", "Thu"), L.t("Cum", "Fri"), L.t("Cmt", "Sat"), L.t("Paz", "Sun"))

/** Haftanın yedi günü; okunan günler dolu, bugün çerçeveli. */
@Composable
fun WeekStrip(
    readDates: Set<LocalDate>,
    today: LocalDate,
    onColor: Color,
    fillColor: Color,
    modifier: Modifier = Modifier,
) {
    val monday = today.with(DayOfWeek.MONDAY)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        for (i in 0..6) {
            val date = monday.plusDays(i.toLong())
            val read = date in readDates
            val isToday = date == today
            val future = date.isAfter(today)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .size(34.dp)
                        .background(
                            if (read) fillColor else onColor.copy(alpha = if (future) 0.06f else 0.12f),
                            CircleShape,
                        )
                        .then(if (isToday && !read) Modifier.border(2.dp, fillColor, CircleShape) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    if (read) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.height(Bosluk.s))
                Text(
                    dayLabels[i],
                    style = MaterialTheme.typography.labelSmall,
                    color = onColor.copy(alpha = if (isToday) 1f else 0.7f),
                )
            }
        }
    }
}

@Composable
fun SectionTitle(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = Bosluk.kenar)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        if (subtitle != null) {
            Spacer(Modifier.height(Bosluk.xxs))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(Bosluk.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(72.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(Bosluk.l))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(Bosluk.s))
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (action != null) {
            Spacer(Modifier.height(Bosluk.kenar))
            action()
        }
    }
}
