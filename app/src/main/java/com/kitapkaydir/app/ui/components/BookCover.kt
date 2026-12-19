package com.kitapkaydir.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.unit.Dp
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
    val dark = lerp(base, Color.Black, 0.35f)  // tasarım: tipografik kapak sanatı, temadan bağımsız
    val light = lerp(base, Color.White, 0.12f)  // tasarım: tipografik kapak sanatı, temadan bağımsız
    val radius = when (size) {
        CoverSize.Small -> 6.dp
        CoverSize.Medium -> 10.dp
        CoverSize.Large -> 16.dp
    }
    val shape = RoundedCornerShape(topStart = radius / 2, bottomStart = radius / 2, topEnd = radius, bottomEnd = radius)
    // Uzun kelimeler kapakta ortadan bölünmesin diye yazı boyutu en uzun kelimeye göre küçültülür.
    val maxCharsPerLine = when (size) {
        CoverSize.Small -> 9f
        CoverSize.Medium -> 10.5f
        CoverSize.Large -> 14f
    }
    val longestWord = book.title.split(' ', '-').maxOfOrNull { it.length } ?: 1
    val fit = (maxCharsPerLine / longestWord).coerceIn(0.6f, 1f)
    val titleSize = when (size) {
        CoverSize.Small -> 11.sp
        CoverSize.Medium -> 15.sp
        CoverSize.Large -> 26.sp
    } * fit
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
                val c = Color.White.copy(alpha = 0.18f)  // tasarım: tipografik kapak sanatı, temadan bağımsız
                drawLine(c, Offset(inset, h * 0.12f), Offset(w - inset, h * 0.12f), stroke)
                drawLine(c, Offset(inset, h * 0.88f), Offset(w - inset, h * 0.88f), stroke)
            },
    ) {
        // Sırt gölgesi
        Box(
            Modifier
                .fillMaxHeight()
                .width(radius)
                .background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.28f), Color.Transparent))),  // tasarım: tipografik kapak sanatı, temadan bağımsız
        )
        Column(
            Modifier
                .fillMaxSize()
                .padding(start = pad + 2.dp, end = pad, top = pad * 1.6f, bottom = pad * 1.6f),
        ) {
            Text(
                text = book.title,
                color = Color.White,  // tasarım: tipografik kapak sanatı, temadan bağımsız
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
                fontSize = titleSize,
                lineHeight = titleSize * 1.18f,
                maxLines = if (size == CoverSize.Small) 4 else 5,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .width(if (size == CoverSize.Large) 36.dp else 18.dp)
                    .height(2.dp)
                    .background(Color.White.copy(alpha = 0.7f)),  // tasarım: tipografik kapak sanatı, temadan bağımsız
            )
            Spacer(Modifier.height(if (size == CoverSize.Large) 10.dp else 5.dp))
            Text(
                text = book.author,
                color = Color.White.copy(alpha = 0.88f),  // tasarım: tipografik kapak sanatı, temadan bağımsız
                fontSize = authorSize,
                lineHeight = authorSize * 1.25f,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        // Gerçek kapak (Open Library, kapak kimliğiyle). Yüklenene kadar ya da bulunamazsa
        // altındaki özgün tipografik kapak görünür (Yönerge v2, 6.4).
        val url = book.coverUrl(large = size == CoverSize.Large)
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

/** Kapak + ad + yazar; ızgara ve raflarda kullanılır. */
@Composable
fun BookTile(
    book: Book,
    modifier: Modifier = Modifier,
    caption: String? = null,
) {
    Column(modifier) {
        BookCover(book, Modifier.fillMaxWidth(), size = CoverSize.Medium)
        Spacer(Modifier.height(8.dp))
        Text(
            book.title,
            style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            book.author,
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (caption != null) {
            Spacer(Modifier.height(4.dp))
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

@Composable
internal fun CenteredBox(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier, contentAlignment = Alignment.Center) { content() }
}
