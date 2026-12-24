package io.legado.app.ui.main.discovery.explore

import io.legado.app.data.entities.rule.ExploreKind
import io.legado.app.data.entities.rule.FlexChildStyle
import io.legado.app.ui.widget.components.FlexWrapItemSpec

data class DiscoverTagItem(
    val text: String,
    val url: String?,
    val group: String?,
    val kind: ExploreKind,
)

class DiscoverTagModel(
    val items: List<DiscoverTagItem>,
    val groupHeaders: List<DiscoverTagItem>,
)

const val DISCOVER_TAG_EXPAND_THRESHOLD = 12

fun DiscoverTagItem.isLoadableTag(): Boolean =
    url != null && kind.type == ExploreKind.Type.url

fun buildDiscoverTagItems(
    kinds: List<ExploreKind>,
    allLabel: String,
    otherLabel: String,
): DiscoverTagModel {
    var currentGroup: String? = null
    val groupHeaders = mutableListOf<DiscoverTagItem>()
    val result = mutableListOf<DiscoverTagItem>()
    kinds.forEach { kind ->
        val action = kind.action?.takeIf { it.isNotBlank() }
        val url = kind.url?.takeIf { it.isNotBlank() }
        val isSelect = kind.type == ExploreKind.Type.select
        val isButton = kind.type == ExploreKind.Type.button && !action.isNullOrBlank()

        if (isDiscoverMajorGroupKind(kind, currentGroup != null)) {
            val group = kind.title.trim().ifBlank { null }
            currentGroup = group
            if (group != null) {
                groupHeaders += DiscoverTagItem(
                    text = group,
                    url = null,
                    group = group,
                    kind = kind,
                )
            }
            if (!url.isNullOrBlank()) {
                result += DiscoverTagItem(
                    text = allLabel,
                    url = url,
                    group = group,
                    kind = kind,
                )
            }
            return@forEach
        }

        if (!url.isNullOrBlank() && !isButton && !isSelect) {
            result += DiscoverTagItem(
                text = kind.title,
                url = url,
                group = currentGroup,
                kind = kind,
            )
            return@forEach
        }

        if (isSelect ||
            isButton ||
            kind.type == ExploreKind.Type.text ||
            kind.type == ExploreKind.Type.toggle ||
            !action.isNullOrBlank()
        ) {
            result += DiscoverTagItem(
                text = kind.title,
                url = url,
                group = currentGroup,
                kind = kind,
            )
        }
    }
    return DiscoverTagModel(
        items = result
            .map { if (it.group == null) it.copy(group = otherLabel) else it }
            .distinctBy { "${it.group}|${it.kind.type}|${it.kind.title}|${it.kind.url}|${it.kind.action}" },
        groupHeaders = groupHeaders,
    )
}

fun buildDiscoverGroupSpecs(
    groups: List<String>,
    groupHeaders: List<DiscoverTagItem>,
): List<FlexWrapItemSpec> {
    val headerStyles = groupHeaders.associate { it.text to it.kind.style() }
    return groups.map { group ->
        val style = headerStyles[group]
        if (style == null) {
            FlexWrapItemSpec(style = FlexChildStyle.defaultStyle, fillLine = true)
        } else {
            FlexWrapItemSpec(style = style)
        }
    }
}

fun isDiscoverMajorGroupKind(kind: ExploreKind, hasStartedGroup: Boolean): Boolean {
    if (!kind.action.isNullOrBlank()) return false
    if (kind.type == ExploreKind.Type.button || kind.type == ExploreKind.Type.select) return false
    if (!kind.url.isNullOrBlank() && !hasStartedGroup) return false
    val style = kind.style()
    if (style.layout_flexBasisPercent >= 0.95f) return true
    if (style.layout_flexGrow >= 1f &&
        style.layout_flexBasisPercent < 0f &&
        kind.url.isNullOrBlank()
    ) {
        return true
    }
    return false
}

fun buildDiscoverSettingItems(items: List<DiscoverTagItem>): List<DiscoverTagItem> = items.filter {
    it.kind.type == ExploreKind.Type.select ||
        it.kind.type == ExploreKind.Type.text ||
        it.kind.type == ExploreKind.Type.toggle ||
        (it.kind.type == ExploreKind.Type.button && !it.kind.action.isNullOrBlank())
}
