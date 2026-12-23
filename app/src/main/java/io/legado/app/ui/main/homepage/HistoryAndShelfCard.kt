package io.legado.app.ui.main.homepage

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.data.entities.SearchBook
import io.legado.app.ui.main.homepage.modules.HomepageBookCover
import io.legado.app.ui.theme.pageSecondaryTextColor

@Composable
fun HistoryAndShelfCard(
    recentBooks: List<HomepageBookItemUi>,
    onBookClick: (SearchBook) -> Unit,
    title: String = "我的书架",
    onShelfClick: (() -> Unit)? = null,
    onHistoryClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                title,
                modifier = if (onShelfClick != null) Modifier.clickable(onClick = onShelfClick) else Modifier,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            if (onHistoryClick != null) {
                Row(
                    modifier = Modifier.clickable(onClick = onHistoryClick).padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "历史",
                        style = MaterialTheme.typography.bodyMedium,
                        color = pageSecondaryTextColor(),
                    )
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "阅读历史",
                        tint = pageSecondaryTextColor(),
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp).horizontalScroll(rememberScrollState()),
        ) {
            Row(
                Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                recentBooks.take(8).forEach { item ->
                    BookPreview(item, onBookClick, Modifier.width(100.dp))
                }
            }
        }
    }
}

@Composable
private fun BookPreview(item: HomepageBookItemUi, onBookClick: (SearchBook) -> Unit, modifier: Modifier) {
    val book = item.book
    Column(modifier.clickable { onBookClick(book) }) {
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
        if (!item.progressText.isNullOrEmpty()) {
            Text(
                item.progressText,
                style = MaterialTheme.typography.labelSmall,
                color = pageSecondaryTextColor(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
