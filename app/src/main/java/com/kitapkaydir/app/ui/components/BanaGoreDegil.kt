package com.kitapkaydir.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.categoryEnum
import com.kitapkaydir.app.data.themeIds
import com.kitapkaydir.app.domain.Themes
import com.kitapkaydir.app.domain.ZevkGeriBildirimi
import com.kitapkaydir.app.ui.L
import com.kitapkaydir.app.ui.theme.Bosluk

/** V9.2: "Bana göre değil" nedeni. Yazar seçilirse o yazar önerilerden çıkar; tür ve konu geri itilir. */
@Composable
fun BanaGoreDegilDialog(
    book: Book,
    onPick: (ZevkGeriBildirimi.Neden, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val tema = book.themeIds.firstOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(L.t("Neden sana göre değil?", "Why isn't it for you?")) },
        text = {
            Column {
                Text(
                    L.t("Seçtiğin neden önerilerini değiştirir. Sonradan o yazardan ya da türden sevdiğin bir kitap okursan bu yanıt kendiliğinden yumuşar.",
                        "Your answer changes your suggestions. If you later love a book by that author or in that genre, it softens by itself."),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(Bosluk.s))
                NedenSecenek(L.t("Yazarı: ${book.author}", "The author: ${book.author}")) { onPick(ZevkGeriBildirimi.Neden.YAZAR, null) }
                NedenSecenek(L.t("Türü: ${book.categoryEnum.label}", "The genre: ${book.categoryEnum.label}")) { onPick(ZevkGeriBildirimi.Neden.TUR, null) }
                if (tema != null) {
                    NedenSecenek(L.t("Konusu: ${Themes.label(tema).lowercase(L.locale)}", "The subject: ${Themes.label(tema).lowercase(L.locale)}")) { onPick(ZevkGeriBildirimi.Neden.KONU, tema) }
                }
                NedenSecenek(L.t("Yalnızca bu kitap", "Just this book")) { onPick(ZevkGeriBildirimi.Neden.KITAP, null) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(L.t("Vazgeç", "Cancel")) } },
    )
}

@Composable
private fun NedenSecenek(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(text, modifier = Modifier.fillMaxWidth(), maxLines = 2)
    }
}
