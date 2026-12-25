package io.legado.app.ui.main.discovery

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.legado.app.constant.AppPattern
import io.legado.app.lib.theme.eInkGrayscale
import io.legado.app.ui.theme.pageSecondaryTextColor
import io.legado.app.utils.splitNotBlank

@Composable
fun SourcePickerDialog(
    visible: Boolean,
    sources: List<DiscoverSourceItem>,
    currentSource: DiscoverSourceItem?,
    onDismiss: () -> Unit,
    onSelected: (DiscoverSourceItem) -> Unit,
    onRssSelected: (DiscoverSourceItem) -> Unit,
) {
    val kinds = listOf("ALL" to "全部", "BOOK" to "书源", "RSS" to "订阅源", "PY" to "py源")
    var selectedKind by remember { mutableStateOf(currentSource?.pickerType ?: "BOOK") }
    val selectedGroups = remember { mutableStateMapOf<String, String>() }
    val queries = remember { mutableStateMapOf<String, String>() }
    LaunchedEffect(visible) {
        if (visible) selectedKind = currentSource?.pickerType ?: "BOOK"
    }
    if (!visible) return
    val selectedGroup = selectedGroups[selectedKind] ?: "全部"
    val query = queries[selectedKind].orEmpty()
    val kindSources = if (selectedKind == "ALL") sources else sources.filter { it.pickerType == selectedKind }
    val sourceGroups = kindSources.associate { source ->
        source.key to source.group?.splitNotBlank(AppPattern.splitGroupRegex).orEmpty().toList()
            .ifEmpty { listOf("未分组") }
    }
    val groups = listOf("全部", "未分组") + sourceGroups.values.flatten().distinct().filter { it != "未分组" }
    val visibleGroup = selectedGroup.takeIf { it in groups } ?: "全部"
    val filteredSources = kindSources.filter { source ->
        (visibleGroup == "全部" || visibleGroup in sourceGroups.getValue(source.key)) &&
            source.name.contains(query, ignoreCase = true)
    }.sortedByDescending { it.key == currentSource?.key }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.85f).widthIn(max = 560.dp)
                .eInkGrayscale(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
        ) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { queries[selectedKind] = it },
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                    singleLine = true,
                    label = { Text("搜索源") },
                )
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    kinds.forEach { (kind, label) ->
                        PickerChip(label, selectedKind == kind) {
                            selectedKind = kind
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    groups.forEach { group ->
                        PickerChip(group, visibleGroup == group) { selectedGroups[selectedKind] = group }
                    }
                }
                if (filteredSources.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("没有匹配的源", color = pageSecondaryTextColor())
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(15.dp),
                    ) {
                        items(filteredSources, key = { it.key }) { source ->
                            val selected = source.key == currentSource?.key
                            Surface(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    if (source.type == DiscoverSourceType.RSS) onRssSelected(source)
                                    else onSelected(source)
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, Color.Black),
                            ) {
                                Text(
                                    source.name,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerChip(name: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier
            .clip(shape)
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
            .border(
                1.dp,
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outlineVariant,
                shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.4.dp, vertical = 6.dp),
    ) {
        Text(
            name.ifBlank { "全部" },
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 14.4.sp),
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) Color.White else pageSecondaryTextColor(),
        )
    }
}
