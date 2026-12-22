package com.kitapkaydir.app.ui.components

import com.kitapkaydir.app.ui.theme.Bosluk

import com.kitapkaydir.app.ui.L
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.categoryEnum
import com.kitapkaydir.app.ui.theme.LocalSwipeColors
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Yönerge v2, Bölüm 4: sağ okudum, sol okumadım, yukarı okumak istiyorum, aşağı emin değilim. */
enum class SwipeDirection(val status: ReadingStatus) {
    RIGHT(ReadingStatus.READ),
    LEFT(ReadingStatus.NOT_READ),
    UP(ReadingStatus.WANT),
    DOWN(ReadingStatus.UNSURE),
}

private class SwipeCardState {
    var dx by mutableFloatStateOf(0f)
    var dy by mutableFloatStateOf(0f)

    fun decide(thresholdX: Float, thresholdY: Float, allowVertical: Boolean): SwipeDirection? {
        val horizontal = abs(dx) >= abs(dy) || !allowVertical
        return when {
            horizontal && dx > thresholdX -> SwipeDirection.RIGHT
            horizontal && dx < -thresholdX -> SwipeDirection.LEFT
            !horizontal && dy < -thresholdY -> SwipeDirection.UP
            !horizontal && dy > thresholdY -> SwipeDirection.DOWN
            else -> null
        }
    }

    suspend fun reset() = coroutineScope {
        launch { animate(dx, 0f, animationSpec = spring(dampingRatio = 0.7f, stiffness = 400f)) { v, _ -> dx = v } }
        launch { animate(dy, 0f, animationSpec = spring(dampingRatio = 0.7f, stiffness = 400f)) { v, _ -> dy = v } }
    }

    suspend fun flyOut(direction: SwipeDirection, width: Float, height: Float, durationMs: Int = 240) = coroutineScope {
        val (tx, ty) = when (direction) {
            SwipeDirection.RIGHT -> width * 1.6f to dy
            SwipeDirection.LEFT -> -width * 1.6f to dy
            SwipeDirection.UP -> dx to -height * 1.4f
            SwipeDirection.DOWN -> dx to height * 1.4f
        }
        launch { animate(dx, tx, animationSpec = tween(durationMs)) { v, _ -> dx = v } }
        launch { animate(dy, ty, animationSpec = tween(durationMs)) { v, _ -> dy = v } }
    }
}

@Composable
fun SwipeDeck(
    books: List<Book>,
    allowVertical: Boolean,
    onSwiped: (Book, SwipeDirection) -> Unit,
    onOpen: (Book) -> Unit,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false,
    /** Kitap kimliği → "neden bu kitap" gerekçesi (Keşfet modunda). */
    reasons: Map<String, String> = emptyMap(),
) {
    val top = books.getOrNull(0)
    val next = books.getOrNull(1)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var busy by remember { mutableStateOf(false) }
    var areaW by remember { mutableFloatStateOf(1f) }
    var areaH by remember { mutableFloatStateOf(1f) }
    val state = remember(top?.id) { SwipeCardState() }

    LaunchedEffect(top?.id) { busy = false }

    val thresholdX = areaW * 0.26f
    val thresholdY = areaH * 0.16f

    fun commit(direction: SwipeDirection) {
        val book = top ?: return
        if (busy) return
        busy = true
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            state.flyOut(direction, areaW, areaH, if (reduceMotion) 60 else 240)
            onSwiped(book, direction)
        }
    }

    val openLabel = L.t("Kitabın ayrıntısını aç", "Open book details")
    val deckDirections = if (allowVertical) {
        listOf(SwipeDirection.RIGHT, SwipeDirection.UP, SwipeDirection.DOWN, SwipeDirection.LEFT)
    } else {
        listOf(SwipeDirection.RIGHT, SwipeDirection.LEFT)
    }

    val horizontal = abs(state.dx) >= abs(state.dy) || !allowVertical
    val progress = if (horizontal) {
        (abs(state.dx) / thresholdX).coerceIn(0f, 1f)
    } else {
        (abs(state.dy) / thresholdY).coerceIn(0f, 1f)
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalDiscoverDeck provides allowVertical) {
        Column(modifier) {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("kart-destesi")
                    .onSizeChanged {
                        areaW = it.width.toFloat().coerceAtLeast(1f)
                        areaH = it.height.toFloat().coerceAtLeast(1f)
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (next != null) {
                    val scale = 0.93f + 0.07f * progress
                    BookCard(
                        book = next,
                        reason = reasons[next.id],
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = Bosluk.kenar, vertical = Bosluk.s)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                alpha = 0.6f + 0.4f * progress
                            }
                            // Alttaki kart yalnızca görsel; ekran okuyucu yalnızca üstteki kartı okur.
                            .clearAndSetSemantics { },
                    )
                }

                if (top != null) {
                    BookCard(
                        book = top,
                        reason = reasons[top.id],
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = Bosluk.kenar, vertical = Bosluk.s)
                            .graphicsLayer {
                                translationX = state.dx
                                translationY = state.dy
                                rotationZ = (state.dx / areaW) * 14f
                            }
                            // V4 erişilebilirlik: kaydırma hareketi yapamayan (TalkBack) kullanıcı kartı
                            // açabilir ve dört kararı özel eylem olarak seçebilir.
                            .semantics(mergeDescendants = true) {
                                onClick(label = openLabel) { onOpen(top); true }
                                customActions = deckDirections.map { dir ->
                                    CustomAccessibilityAction(dir.actionLabel(allowVertical)) { commit(dir); true }
                                }
                            }
                            .pointerInput(top.id) { detectTapGestures(onTap = { onOpen(top) }) }
                            .pointerInput(top.id, allowVertical) {
                                detectDragGestures(
                                    onDragEnd = {
                                        val dir = state.decide(areaW * 0.26f, areaH * 0.16f, allowVertical)
                                        if (dir != null) commit(dir) else scope.launch { state.reset() }
                                    },
                                    onDragCancel = { scope.launch { state.reset() } },
                                ) { change, amount ->
                                    if (!busy) {
                                        change.consume()
                                        state.dx += amount.x
                                        state.dy += if (allowVertical) amount.y else amount.y * 0.25f
                                    }
                                }
                            },
                        stamp = when {
                            progress < 0.08f -> null
                            horizontal && state.dx > 0 -> SwipeDirection.RIGHT
                            horizontal -> SwipeDirection.LEFT
                            state.dy < 0 -> SwipeDirection.UP
                            else -> SwipeDirection.DOWN
                        },
                        stampAlpha = progress,
                    )
                }
            }

            Spacer(Modifier.height(Bosluk.m))
            DeckButtons(
                enabled = top != null,
                allowVertical = allowVertical,
                onAction = { commit(it) },
            )
        }
    }
}

@Composable
private fun BookCard(
    book: Book,
    reason: String? = null,
    modifier: Modifier = Modifier,
    stamp: SwipeDirection? = null,
    stampAlpha: Float = 0f,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shadowElevation = 10.dp,
        tonalElevation = 0.dp,
    ) {
        Box(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(Bosluk.kenar),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BoxWithConstraints(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    val coverHeight = minOf(maxHeight, maxWidth * 1.5f) * 0.94f
                    BookCover(book, Modifier.height(coverHeight), size = CoverSize.Large, elevation = 12.dp)
                }
                Spacer(Modifier.height(Bosluk.l))
                Text(
                    book.title,
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(Bosluk.xs))
                Text(
                    book.author,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                book.description?.let {
                    Spacer(Modifier.height(Bosluk.s))
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                // Genel ("Keşfetmeye değer") gerekçe gösterilmez; yalnızca profile dayanan gerekçeler.
                reason?.takeIf { it != L.t("Keşfetmeye değer", "Worth discovering") }?.let {
                    Spacer(Modifier.height(Bosluk.s))
                    Text(
                        "✦ $it",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(Bosluk.s))
                Row(horizontalArrangement = Arrangement.spacedBy(Bosluk.s)) {
                    if (book.source == com.kitapkaydir.app.data.SOURCE_ONLINE) MetaChip(L.t("✦ Yeni", "✦ New"))
                    MetaChip(book.categoryEnum.label)
                    book.year?.let { MetaChip(it.toString()) }
                    book.pages?.let { MetaChip(L.t("$it s.", "$it p.")) }
                    if (book.easyEntry) MetaChip(L.t("Kolay", "Easy"), highlight = true)
                }
            }
            if (stamp != null) {
                SwipeStamp(stamp, Modifier.align(Alignment.TopCenter).padding(top = Bosluk.xl), stampAlpha)
            }
        }
    }
}

@Composable
fun MetaChip(text: String, highlight: Boolean = false) {
    val bg = if (highlight) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainer
    val fg = if (highlight) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = fg,
        modifier = Modifier
            .background(bg, RoundedCornerShape(50))
            .padding(horizontal = Bosluk.s, vertical = Bosluk.xs),
        maxLines = 1,
    )
}

/** Keşfet modunda sola kaydırma "ilgimi çekmedi", arşiv modunda "okumadım" anlamına gelir. */
private val LocalDiscoverDeck = androidx.compose.runtime.staticCompositionLocalOf { false }

@Composable
private fun SwipeDirection.label(): String = when (this) {
    SwipeDirection.RIGHT -> L.t("OKUDUM", "READ IT")
    SwipeDirection.LEFT -> if (LocalDiscoverDeck.current) L.t("İLGİMİ ÇEKMEDİ", "NOT FOR ME") else L.t("OKUMADIM", "NOT READ")
    SwipeDirection.UP -> L.t("OKUMAK İSTİYORUM", "WANT TO READ")
    SwipeDirection.DOWN -> L.t("EMİN DEĞİLİM", "NOT SURE")
}

/** TalkBack özel eylem adı; düğme yazılarıyla aynı sözcükler. */
internal fun SwipeDirection.actionLabel(discover: Boolean): String = when (this) {
    SwipeDirection.RIGHT -> L.t("Okudum", "Read it")
    SwipeDirection.LEFT -> if (discover) L.t("İlgimi çekmedi", "Not for me") else L.t("Okumadım", "Not read")
    SwipeDirection.UP -> L.t("Okumak istiyorum", "Want to read")
    SwipeDirection.DOWN -> L.t("Emin değilim", "Not sure")
}

@Composable
private fun SwipeDirection.color(): Color {
    val c = LocalSwipeColors.current
    return when (this) {
        SwipeDirection.RIGHT -> c.read
        SwipeDirection.LEFT -> c.notRead
        SwipeDirection.UP -> c.want
        SwipeDirection.DOWN -> c.unsure
    }
}

@Composable
private fun SwipeStamp(direction: SwipeDirection, modifier: Modifier, alpha: Float) {
    val color = direction.color()
    Text(
        direction.label(),
        style = MaterialTheme.typography.titleMedium,
        color = color,
        modifier = modifier
            .graphicsLayer {
                this.alpha = alpha
                rotationZ = when (direction) {
                    SwipeDirection.RIGHT -> -8f
                    SwipeDirection.LEFT -> 8f
                    else -> 0f
                }
            }
            .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f), RoundedCornerShape(12.dp))
            .border(2.dp, color, RoundedCornerShape(12.dp))
            .padding(horizontal = Bosluk.l, vertical = Bosluk.s),
    )
}

@Composable
private fun DeckButtons(
    enabled: Boolean,
    allowVertical: Boolean,
    onAction: (SwipeDirection) -> Unit,
) {
    val c = LocalSwipeColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Bosluk.l),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.Top,
    ) {
        ActionButton(
            Icons.Filled.Close,
            if (allowVertical) L.t("İlgimi\nçekmedi", "Not for\nme") else L.t("Okumadım", "Not read"),
            c.notRead,
            enabled,
        ) { onAction(SwipeDirection.LEFT) }
        if (allowVertical) {
            ActionButton(Icons.Filled.QuestionMark, L.t("Emin değilim", "Not sure"), c.unsure, enabled) { onAction(SwipeDirection.DOWN) }
            ActionButton(Icons.Filled.Bookmark, L.t("Okumak\nistiyorum", "Want to\nread"), c.want, enabled) { onAction(SwipeDirection.UP) }
        }
        ActionButton(Icons.Filled.Check, L.t("Okudum", "Read it"), c.read, enabled, large = true) { onAction(SwipeDirection.RIGHT) }
    }
}

@Composable
private fun ActionButton(
    icon: ImageVector,
    label: String,
    color: Color,
    enabled: Boolean,
    large: Boolean = false,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.widthIn(min = 72.dp),
    ) {
        Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
            FilledTonalIconButton(
                onClick = onClick,
                enabled = enabled,
                shape = CircleShape,
                modifier = Modifier.size(if (large) 64.dp else 56.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = color.copy(alpha = if (large) 0.2f else 0.14f),
                    contentColor = color,
                ),
            ) {
                // Etiket düğmenin kendisinde: TalkBack "Okudum, düğme" okur (V4 ölçüt 3).
                Icon(icon, contentDescription = label.replace("\n", " "), modifier = Modifier.size(if (large) 30.dp else 24.dp))
            }
        }
        Spacer(Modifier.height(Bosluk.s))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
    }
}
