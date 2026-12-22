package com.kitapkaydir.app.ui.components

import com.kitapkaydir.app.ui.theme.Bosluk

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kitapkaydir.app.domain.TasteProfile
import com.kitapkaydir.app.domain.Themes
import com.kitapkaydir.app.ui.L

/**
 * "Okur profilin" kartı: öneri motorunun okuduklarından ne çıkardığını açıkça gösterir.
 * Kullanıcı önerilerin nereden geldiğini görür; yanlış bir çıkarım varsa kitap durumlarını düzelterek değiştirebilir.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TasteCard(taste: TasteProfile, analyzing: Boolean, onlineEnabled: Boolean, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
    ) {
        Column(Modifier.padding(Bosluk.l).animateContentSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Psychology, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(Bosluk.s))
                Text(L.t("Okur profilin", "Your reader profile"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                if (analyzing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            }
            Spacer(Modifier.height(Bosluk.xs))
            Text(
                when {
                    taste.signalCount == 0 -> L.t(
                        "Okuduğun kitapları \"Okudum\" diye işaretledikçe ve puan verdikçe zevkini çıkarırız.",
                        "Mark books as Read and rate them, and we'll work out your taste.",
                    )
                    else -> L.t(
                        "${taste.signalCount} kitabından çıkarıldı. Puan verdiğin kitaplar daha çok etkiler.",
                        "Built from ${taste.signalCount} of your books. Rated books count more.",
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            val liked = taste.likedThemes.take(6)
            if (liked.isNotEmpty()) {
                Label(L.t("Seni çeken temalar", "Themes that draw you in"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Bosluk.s), verticalArrangement = Arrangement.spacedBy(Bosluk.s)) {
                    liked.forEach { (id, w) -> ThemeChip(Themes.label(id), strong = w >= 0.6) }
                }
            }
            val avoided = taste.avoidedThemes.take(3)
            if (avoided.isNotEmpty()) {
                Label(L.t("Pek sevmediklerin", "Not really your thing"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Bosluk.s), verticalArrangement = Arrangement.spacedBy(Bosluk.s)) {
                    avoided.forEach { (id, _) -> ThemeChip(Themes.label(id), strong = false, muted = true) }
                }
            }
            if (taste.topAuthors.isNotEmpty()) {
                Fact(L.t("Sevdiğin yazarlar", "Authors you like"), taste.topAuthors.take(3).joinToString(", "))
            }
            taste.pageRange?.let { r ->
                Fact(L.t("Rahat bitirdiğin uzunluk", "Length you finish comfortably"), L.t("${r.first}–${r.last} sayfa", "${r.first}–${r.last} pages"))
            }
            taste.mainEra?.let { e -> Fact(L.t("Çoğunlukla", "Mostly"), e.label) }

            val note = when {
                analyzing -> L.t("Okuduğun kitapların temaları çıkarılıyor…", "Working out the themes of your books…")
                taste.pendingCount > 0 && !onlineEnabled -> L.t(
                    "${taste.pendingCount} kitabının teması bilinmiyor. Ayarlar'dan \"İnternetten yeni kitaplar\"ı açarsan analiz tamamlanır.",
                    "Themes of ${taste.pendingCount} books are unknown. Turn on \"New books from the internet\" in Settings to finish the analysis.",
                )
                taste.pendingCount > 0 -> L.t(
                    "${taste.pendingCount} kitabın teması internet bağlantısı olduğunda tamamlanacak.",
                    "Themes of ${taste.pendingCount} books will be completed when you're online.",
                )
                taste.signalCount in 1..4 -> L.t(
                    "Birkaç kitap daha işaretlersen öneriler belirgin şekilde keskinleşir.",
                    "Mark a few more books and suggestions get noticeably sharper.",
                )
                else -> null
            }
            note?.let {
                Spacer(Modifier.height(Bosluk.s))
                Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun Label(text: String) {
    Spacer(Modifier.height(Bosluk.m))
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(Bosluk.s))
}

@Composable
private fun Fact(label: String, value: String) {
    Spacer(Modifier.height(Bosluk.s))
    Row {
        Text("$label: ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ThemeChip(text: String, strong: Boolean, muted: Boolean = false) {
    val bg = when {
        muted -> MaterialTheme.colorScheme.surfaceVariant
        strong -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surface
    }
    val fg = when {
        muted -> MaterialTheme.colorScheme.onSurfaceVariant
        strong -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(shape = RoundedCornerShape(50), color = bg) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = if (muted) fg.copy(alpha = 0.8f) else fg,
            modifier = Modifier.padding(horizontal = Bosluk.m, vertical = Bosluk.s),
        )
    }
}
