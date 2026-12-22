package com.kitapkaydir.app.ui.components

import com.kitapkaydir.app.ui.theme.Bosluk

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.ui.L

/**
 * Okuduklarını hızlı ekleme (Faz 10): ekranda 6 kitap; okuduklarına dokun, "Sonraki 6" ile geç.
 * Dokunulmayanlar "okumadım" sayılır. Kart kart kaydırmaya göre aynı sürede çok daha fazla kitap taranır;
 * motor her ekrandan sonra öğrendiğiyle sıradaki 6'yı seçer.
 */
@Composable
fun ArchiveGrid(
    page: List<Book>,
    selected: Set<String>,
    onToggle: (Book) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().padding(horizontal = Bosluk.l)) {
        page.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(Bosluk.s)) {
                row.forEach { b -> GridTile(b, b.id in selected, Modifier.weight(1f)) { onToggle(b) } }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(Bosluk.s))
        }
        Button(
            onClick = onNext,
            modifier = Modifier.fillMaxWidth().padding(vertical = Bosluk.s).testTag("grid-next"),
        ) {
            Text(
                if (selected.isEmpty()) L.t("Hiçbirini okumadım · sonraki 6", "Read none · next 6")
                else L.t("${selected.size} kitabı okudum · sonraki 6", "I read ${selected.size} · next 6"),
            )
        }
    }
}

@Composable
private fun GridTile(book: Book, checked: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.fillMaxSize().clickable(onClick = onClick).testTag("grid-" + book.id),
        shape = RoundedCornerShape(14.dp),
        color = if (checked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        border = if (checked) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Column(Modifier.padding(Bosluk.s), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                BookCover(book, Modifier.alpha(if (checked) 0.85f else 1f), size = CoverSize.Small, elevation = 2.dp)
                if (checked) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Filled.Check, contentDescription = L.t("Okudum", "Read"), tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.padding(Bosluk.s))
                    }
                }
            }
            Text(
                book.title,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = Bosluk.xs),
            )
            Text(
                book.author.substringBefore(","),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * "Bu seriden / yazardan başka hangilerini okudun?" — okunan bir kitabın serisi ya da yazarının diğer
 * kitapları tek ekranda işaretlenir (bir seriyi 7 kart yerine tek dokunuşla eklemek için).
 */
@Composable
fun RelatedPrompt(
    title: String,
    books: List<Book>,
    selected: Set<String>,
    onToggle: (Book) -> Unit,
    onAll: () -> Unit,
    onDone: () -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        // Dışarı dokunma/geri tuşu yarım seçimi "okumadım" olarak kaydetmesin (V2: soru ekranında dokunuş kaybı).
        // Kayıt yalnızca "Kaydet", "Hiçbirini okumadım" ya da "Hepsini okudum" ile yapılır.
        onDismissRequest = {},
        title = { Text(title) },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Bosluk.xs),
            ) {
                Text(
                    L.t("İşaretlemediklerin \"okumadım\" sayılır.", "Unchecked ones count as \"not read\"."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                books.forEach { b ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onToggle(b) }.padding(vertical = Bosluk.s).testTag("rel-" + b.id),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.Checkbox(checked = b.id in selected, onCheckedChange = { onToggle(b) })
                        Text(b.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onDone, modifier = Modifier.testTag("rel-done")) {
                Text(if (selected.isEmpty()) L.t("Hiçbirini okumadım", "Read none") else L.t("Kaydet (${selected.size})", "Save (${selected.size})"))
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onAll, modifier = Modifier.testTag("rel-all")) { Text(L.t("Hepsini okudum", "Read them all")) }
        },
    )
}
