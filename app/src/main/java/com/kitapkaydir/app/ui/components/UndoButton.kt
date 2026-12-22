package com.kitapkaydir.app.ui.components

import com.kitapkaydir.app.ui.theme.Bosluk

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kitapkaydir.app.ui.L

/**
 * Çok adımlı geri al düğmesi: her basışta bir eylem geri sarılır; kaç adım geri gidilebileceği düğmede yazar.
 * Ekrem'in notu (21.12.2026): ilk açılıştaki kaydırmada geri al yoktu, tek adım da yetmiyordu.
 */
@Composable
fun UndoButton(depth: Int, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    val label = L.t("Geri al", "Undo")
    val a11y = if (depth > 0) L.t("Son kaydırmayı geri al, $depth adım geri alınabilir", "Undo last swipe, $depth steps available")
    else L.t("Geri alınacak kaydırma yok", "Nothing to undo")
    OutlinedButton(
        onClick = onUndo,
        enabled = depth > 0,
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag("undo")
            .semantics { contentDescription = a11y },
    ) {
        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null)
        Spacer(Modifier.width(Bosluk.s))
        Text(if (depth > 0) "$label ($depth)" else label, maxLines = 1)
    }
}
