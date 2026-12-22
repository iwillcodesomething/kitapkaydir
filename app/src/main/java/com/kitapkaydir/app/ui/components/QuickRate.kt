package com.kitapkaydir.app.ui.components

import com.kitapkaydir.app.ui.theme.Bosluk

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.ui.L

/**
 * "Okudum" dendikten sonra tek dokunuşla beğeni. Puan, okur profilindeki en güçlü sinyaldir;
 * ama zorunlu değildir — kullanıcı yanıtlamadan kaydırmaya devam edebilir.
 */
@Composable
fun QuickRateBar(book: Book?, onRate: (Book, Int) -> Unit, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = book != null,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier,
    ) {
        val b = book ?: return@AnimatedVisibility
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Bosluk.kenar, vertical = Bosluk.xs),
        ) {
            Column(Modifier.padding(horizontal = Bosluk.m, vertical = Bosluk.s)) {
                Text(
                    L.t("“${b.title}” nasıldı?", "How was “${b.title}”?"),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(Bosluk.s)) {
                    AssistChip(onClick = { onRate(b, 5) }, label = { Text(L.t("😍 Çok sevdim", "😍 Loved it")) })
                    AssistChip(onClick = { onRate(b, 3) }, label = { Text(L.t("🙂 İyiydi", "🙂 It was ok")) })
                    AssistChip(onClick = { onRate(b, 1) }, label = { Text(L.t("😕 Sevmedim", "😕 Didn't like")) })
                }
            }
        }
    }
}
