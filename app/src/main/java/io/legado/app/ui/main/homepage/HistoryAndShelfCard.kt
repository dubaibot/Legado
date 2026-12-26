package io.legado.app.ui.main.homepage

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.data.entities.SearchBook
import io.legado.app.ui.main.homepage.modules.HomepageBookCover
import io.legado.app.ui.theme.pageSecondaryTextColor
import io.legado.app.ui.theme.subtitleLarge

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HistoryAndShelfCard(
    recentBooks: List<HomepageBookItemUi>,
    onBookClick: (SearchBook) -> Unit,
    onBookLongClick: (SearchBook) -> Unit = {},
    title: String = "我的书架",
    onShelfClick: (() -> Unit)? = null,
    onTitleLongClick: (() -> Unit)? = null,
    onHistoryClick: (() -> Unit)? = null,
    recommendColumns: Int = 2,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    modifier = if (onShelfClick != null) {
                        Modifier.combinedClickable(
                            onClick = onShelfClick,
                            onLongClick = { onTitleLongClick?.invoke() },
                        )
                    } else Modifier,
                    style = MaterialTheme.typography.subtitleLarge,
                    fontWeight = FontWeight.Bold,
                )
                if (onShelfClick != null) {
                    Spacer(Modifier.width(4.dp))
                    StandingBooksIcon(onClick = onShelfClick)
                }
            }
            if (onHistoryClick != null) {
                HomepageLinkAction(text = "记录", onClick = onHistoryClick)
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 10.dp)) {
            val horizontalPadding = 16.dp
            val spacing = 12.dp
            val columns = recommendColumns.coerceIn(1, 4)
            val columnWidth = (
                maxWidth - horizontalPadding * 2f - spacing * (columns - 1).toFloat()
            ) / columns.toFloat()
            // 推荐卡片封面在卡片内左右各有 6dp 内边距，书架封面宽度与之对齐后整体缩小 20%
            val coverWidth = ((columnWidth - 12.dp) * 0.8f).coerceAtLeast(56.dp)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            ) {
                Row(
                    Modifier.padding(horizontal = horizontalPadding),
                    horizontalArrangement = Arrangement.spacedBy(spacing),
                ) {
                    recentBooks.take(8).forEach { item ->
                        BookPreview(
                            item,
                            onBookClick,
                            onBookLongClick,
                            Modifier.width(coverWidth),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StandingBooksIcon(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint = pageSecondaryTextColor()
    Box(
        modifier = modifier
            .size(28.dp)
            .clickable(onClick = onClick)
            .semantics { contentDescription = "书架" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(18.dp)) {
            val stroke = Stroke(
                width = 1.4.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            )
            val corner = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx())
            val bottom = 16f.dp.toPx()
            val books = listOf(
                Triple(1.5f, 4.5f, 5f),
                Triple(6.75f, 2.5f, 5.5f),
                Triple(12.25f, 5.5f, 4.5f),
            )
            books.forEach { (left, top, width) ->
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(left.dp.toPx(), top.dp.toPx()),
                    size = Size(width.dp.toPx(), bottom - top.dp.toPx()),
                    cornerRadius = corner,
                    style = stroke,
                )
            }
        }
    }
}

@Composable
internal fun HomepageLinkAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint = pageSecondaryTextColor()
    Row(
        modifier = modifier.clickable(onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = tint,
        )
        Spacer(Modifier.width(2.dp))
        ThinChevronRight(tint = tint)
    }
}

@Composable
private fun ThinChevronRight(tint: Color) {
    Canvas(Modifier.size(12.dp)) {
        val strokeWidth = 1.dp.toPx()
        val path = Path().apply {
            moveTo(size.width * 0.32f, size.height * 0.18f)
            lineTo(size.width * 0.68f, size.height * 0.5f)
            lineTo(size.width * 0.32f, size.height * 0.82f)
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(
                width = strokeWidth,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookPreview(
    item: HomepageBookItemUi,
    onBookClick: (SearchBook) -> Unit,
    onBookLongClick: (SearchBook) -> Unit,
    modifier: Modifier,
) {
    val book = item.book
    Column(
        modifier.combinedClickable(
            onClick = { onBookClick(book) },
            onLongClick = { onBookLongClick(book) },
        )
    ) {
        HomepageBookCover(
            name = book.name,
            author = book.author,
            coverUrl = book.coverUrl,
            identity = book.bookUrl,
            modifier = Modifier.fillMaxWidth().aspectRatio(0.75f).clip(RoundedCornerShape(10.dp)),
        )
        Text(
            book.name,
            Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
