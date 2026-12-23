package com.kitapkaydir.app.ui.components

import com.kitapkaydir.app.ui.theme.Bosluk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.categoryEnum
import com.kitapkaydir.app.data.coverUrl
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext

enum class CoverSize { Small, Medium, Large }

/** V11.4: Ayarlar → Kapaklar. false iken her kitapta yazılı kapak çizilir ve kapak indirilmez. */
val LocalKitapKapagi = androidx.compose.runtime.staticCompositionLocalOf { true }

/**
 * Özgün tipografik kapak (yönerge v2, Bölüm 6.4). Gerçek kapak bulunamadığında ya da örnek
 * katalogda kullanılır. Yayınevi kapaklarını taklit etmez; uygulamaya ait bir tasarımdır.
 */
@Composable
fun BookCover(
    book: Book,
    modifier: Modifier = Modifier,
    size: CoverSize = CoverSize.Medium,
    elevation: Dp = 6.dp,
) {
    val base = Color(book.categoryEnum.color)
    val dark = lerp(base, Color.Black, 0.35f)
    val light = lerp(base, Color.White, 0.12f)
    val radius = when (size) {
        CoverSize.Small -> 6.dp
        CoverSize.Medium -> 10.dp
        CoverSize.Large -> 16.dp
    }
    val shape = RoundedCornerShape(topStart = radius / 2, bottomStart = radius / 2, topEnd = radius, bottomEnd = radius)
    // Başlık yazısının boyutu kapakta gerçekten çizildiği genişliğe göre ölçülür (aşağıda, BoxWithConstraints).
    val authorSize = when (size) {
        CoverSize.Small -> 8.sp
        CoverSize.Medium -> 10.sp
        CoverSize.Large -> 14.sp
    }
    val pad = when (size) {
        CoverSize.Small -> 7.dp
        CoverSize.Medium -> 11.dp
        CoverSize.Large -> 22.dp
    }

    Box(
        modifier = modifier
            .aspectRatio(2f / 3f)
            .shadow(elevation, shape, clip = false)
            .clip(shape)
            .background(Brush.linearGradient(listOf(light, base, dark), start = Offset.Zero, end = Offset.Infinite))
            .drawBehind {
                // İnce çerçeve ve yatay süs çizgileri.
                val stroke = 1.dp.toPx()
                val w = this.size.width
                val h = this.size.height
                val inset = w * 0.07f
                val c = Color.White.copy(alpha = 0.18f)
                drawLine(c, Offset(inset, h * 0.12f), Offset(w - inset, h * 0.12f), stroke)
                drawLine(c, Offset(inset, h * 0.88f), Offset(w - inset, h * 0.88f), stroke)
            },
    ) {
        // Sırt gölgesi
        Box(
            Modifier
                .fillMaxHeight()
                .width(radius)
                .background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.28f), Color.Transparent))),
        )
        BoxWithConstraints(Modifier.fillMaxSize()) {
          // Kenar boşluğu kapağın çizildiği genişlikle orantılı: büyük türde ama küçük çizilen kapakta (ör. küçük
          // ekranda deste kartı) yazı alanı boşluğa gitmez.
          val p = minOf(pad, maxWidth * 0.085f)
          val innerW = constraints.maxWidth - with(androidx.compose.ui.platform.LocalDensity.current) { (p * 2 + 2.dp).roundToPx() }
          val innerH = constraints.maxHeight - with(androidx.compose.ui.platform.LocalDensity.current) { (p * 3.2f).roundToPx() }
          val titleLines = if (size == CoverSize.Small) 4 else 5
          val titleSize = coverTitleSize(book.title, size, innerW.coerceAtLeast(1), (innerH * 0.62f).toInt(), titleLines)
          Column(Modifier.fillMaxSize().padding(start = p + Bosluk.xxs, end = p, top = p * 1.6f, bottom = p * 1.6f)) {
            Text(
                text = book.title,
                color = Color.White,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
                fontSize = titleSize,
                lineHeight = titleSize * 1.18f,
                maxLines = titleLines,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .width(if (size == CoverSize.Large) 36.dp else 18.dp)
                    .height(2.dp)
                    .background(Color.White.copy(alpha = 0.7f)),
            )
            Spacer(Modifier.height(if (size == CoverSize.Large) 10.dp else 5.dp))
            WholeWordText(
                book.author,
                style = androidx.compose.ui.text.TextStyle(fontSize = authorSize, lineHeight = authorSize * 1.25f),
                color = Color.White.copy(alpha = 0.88f),
                maxLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
          }
        }
        // Gerçek kapak (Open Library, kapak kimliğiyle). Yüklenene kadar ya da bulunamazsa
        // altındaki özgün tipografik kapak görünür (Yönerge v2, 6.4).
        val url = if (LocalKitapKapagi.current) book.coverUrl(large = size == CoverSize.Large) else null
        if (url != null) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(url).crossfade(true).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

/**
 * Kapak başlığının yazı boyutu: kapağın gerçek genişliğinde hiçbir kelime ortadan bölünmeyecek ve başlık [maxLines]
 * satıra sığacak en büyük boyut. Önceden boyut kapak türüne göre sabitti; dar kapaklarda "Kuyuc / aklı Yusuf",
 * "Dönüş / üm" gibi kesilmeler oluyordu. Kapak süs öğesidir: telefonun yazı ölçeği kapağı büyütüp kelime bölmez.
 */
@Composable
private fun coverTitleSize(title: String, size: CoverSize, widthPx: Int, heightPx: Int, maxLines: Int): androidx.compose.ui.unit.TextUnit {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer(cacheSize = 8)
    val density = androidx.compose.ui.platform.LocalDensity.current
    return androidx.compose.runtime.remember(title, size, widthPx, heightPx, density) {
        val upper = when (size) {
            CoverSize.Small -> 12f
            CoverSize.Medium -> 16f
            CoverSize.Large -> 28f
        } * density.density
        // Kapak genişliğiyle orantılı üst sınır (büyük kapakta büyük yazı, küçük kapakta küçük).
        var px = minOf(upper, widthPx * 0.2f).coerceAtLeast(6f * density.density)
        val minPx = 6f * density.density
        val words = title.split(' ').filter { it.isNotBlank() } // V9.3: kısa çizgili ad (Fatih-Harbiye) tek kelime: Android satırı çizgiden bölmeyebiliyor
        fun style(p: Float) = androidx.compose.ui.text.TextStyle(
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.SemiBold,
            fontSize = with(density) { p.toSp() },
            lineHeight = with(density) { (p * 1.18f).toSp() },
        )
        if (widthPx > 0) {
            while (px > minPx) {
                val st = style(px)
                val wordsFit = words.all { w -> measurer.measure(w, st, softWrap = false, maxLines = 1).size.width <= widthPx }
                val layout = measurer.measure(
                    title, st, maxLines = maxLines,
                    constraints = androidx.compose.ui.unit.Constraints(maxWidth = widthPx, maxHeight = heightPx.coerceAtLeast(1)),
                )
                if (wordsFit && !layout.hasVisualOverflow) break
                px *= 0.92f
            }
        }
        with(density) { px.coerceAtLeast(minPx).toSp() }
    }
}

/** Kapak + ad + yazar; ızgara ve raflarda kullanılır. */
@Composable
fun BookTile(
    book: Book,
    modifier: Modifier = Modifier,
    caption: String? = null,
) {
    Column(modifier) {
        BookCover(book, Modifier.fillMaxWidth(), size = CoverSize.Medium)
        Spacer(Modifier.height(Bosluk.s))
        WholeWordText(
            book.title,
            style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
            maxLines = 2,
        )
        Text(
            book.author,
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (caption != null) {
            Spacer(Modifier.height(Bosluk.xs))
            Text(
                caption,
                style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                color = androidx.compose.material3.MaterialTheme.colorScheme.secondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Dar alanda kelimeyi ortadan bölmeyen başlık ("Tutunamayanl / ar" yerine): en uzun kelime sığmıyorsa yazı en çok
 * %20 küçülür; yine sığmıyorsa tek satırda üç noktayla biter.
 */
@Composable
fun WholeWordText(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    maxLines: Int,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer(cacheSize = 4)
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        val w = constraints.maxWidth
        val (fitted, lines) = androidx.compose.runtime.remember(text, style, w) {
            val longest = text.split(' ').filter { it.isNotBlank() }.maxByOrNull { it.length } ?: text
            fun fits(st: androidx.compose.ui.text.TextStyle) =
                measurer.measure(longest, st, softWrap = false, maxLines = 1).size.width <= w
            var st = style
            var scale = 1f
            while (w != Constraints.Infinity && !fits(st) && scale > 0.8f) {
                scale -= 0.05f
                st = style.copy(fontSize = style.fontSize * scale, lineHeight = if (style.lineHeight.isSpecified) style.lineHeight * scale else style.lineHeight)
            }
            st to (if (w == Constraints.Infinity || fits(st)) maxLines else 1)
        }
        Text(text, style = fitted, color = color, maxLines = lines, overflow = TextOverflow.Ellipsis, softWrap = lines > 1)
    }
}

@Composable
internal fun CenteredBox(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier, contentAlignment = Alignment.Center) { content() }
}
