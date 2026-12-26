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

private fun cleanGroupTitle(raw: String): String {
    val extraDecorations = charArrayOf('༺', '༻', '❀', '✿', '↓', '↑', '┃', '│', '｜')
    val sb = StringBuilder(raw.length)
    raw.forEach { ch ->
        val type = Character.getType(ch)
        val isDecoration = type == Character.OTHER_SYMBOL.toInt() ||
            type == Character.MODIFIER_SYMBOL.toInt() ||
            type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.FORMAT.toInt() ||
            type == Character.UNASSIGNED.toInt() ||
            ch in extraDecorations
        if (!isDecoration) sb.append(if (ch.isWhitespace()) ' ' else ch)
    }
    return sb.toString().trim().replace(Regex("\\s+"), " ")
}

private fun cleanKindTitle(raw: String): String =
    cleanGroupTitle(raw).ifBlank { raw.trim() }

private val PLACEHOLDER_SYMBOLS = setOf(
    '※', '*', '·', '•', '—', '-', '–', '━', '─', '☆', '★', '◇', '◆', '○', '●', '□', '■', '✧', '✦'
)

private fun ExploreKind.isLayoutPlaceholderKind(): Boolean {
    if (type != ExploreKind.Type.button) return false
    val actionText = action?.trim().orEmpty()
    if (actionText.contains("占位")) return true
    val titleText = title?.trim().orEmpty()
    if (titleText.isEmpty()) return false
    if (titleText.any { it !in PLACEHOLDER_SYMBOLS && !it.isWhitespace() }) return false
    if (actionText.isEmpty()) return true
    val normalized = actionText.replace(Regex("\\s+"), "")
    return normalized.startsWith("java.toast(", ignoreCase = true) && normalized.endsWith(")")
}

fun buildDiscoverTagItems(
    kinds: List<ExploreKind>,
    allLabel: String,
    otherLabel: String,
): DiscoverTagModel {
    val loadableAfter = BooleanArray(kinds.size + 1)
    for (i in kinds.lastIndex downTo 0) {
        val k = kinds[i]
        loadableAfter[i] = loadableAfter[i + 1] || (
            k.type == ExploreKind.Type.url &&
                !k.url.isNullOrBlank() &&
                k.action.isNullOrBlank()
            )
    }

    var currentGroup: String? = null
    val groupHeaders = mutableListOf<DiscoverTagItem>()
    val result = mutableListOf<DiscoverTagItem>()

    kinds.forEachIndexed { index, kind ->
        if (kind.isLayoutPlaceholderKind()) return@forEachIndexed
        val action = kind.action?.takeIf { it.isNotBlank() }
        val url = kind.url?.trim()?.takeIf { it.isNotBlank() }
        val title = cleanKindTitle(kind.title)
        val isSelect = kind.type == ExploreKind.Type.select
        val isButton = kind.type == ExploreKind.Type.button && !action.isNullOrBlank()
        val isSetting = isSelect || isButton ||
            kind.type == ExploreKind.Type.text ||
            kind.type == ExploreKind.Type.toggle ||
            !action.isNullOrBlank()

        val explicitGroup = kind.group?.let(::cleanGroupTitle)?.takeIf { it.isNotBlank() }
        if (explicitGroup != null) {
            currentGroup = explicitGroup
            if ((url != null && !isButton && !isSelect) || isSetting) {
                result += DiscoverTagItem(
                    text = title.ifBlank { allLabel },
                    url = url,
                    group = explicitGroup,
                    kind = kind,
                )
            }
            return@forEachIndexed
        }

        val isPlainTitleGroup = url == null && action == null &&
            kind.type == ExploreKind.Type.url && loadableAfter[index + 1]
        if (isDiscoverMajorGroupKind(kind, currentGroup != null) || isPlainTitleGroup) {
            val group = cleanGroupTitle(title).takeIf { it.isNotBlank() }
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
            return@forEachIndexed
        }

        if ((url != null && !isButton && !isSelect) || isSetting) {
            result += DiscoverTagItem(
                text = title,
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
    if (!kind.group.isNullOrBlank()) return false
    if (!kind.action.isNullOrBlank()) return false
    if (kind.type == ExploreKind.Type.button || kind.type == ExploreKind.Type.select) return false
    if (kind.type == ExploreKind.Type.text || kind.type == ExploreKind.Type.toggle) return false
    val url = kind.url?.trim().takeUnless { it.isNullOrBlank() }
    if (url == null) return false
    if (!hasStartedGroup) return false
    val style = kind.style()
    if (style.layout_flexBasisPercent >= 0.95f) return true
    if (style.layout_wrapBefore) return true
    return style.layout_flexGrow >= 1f && style.layout_flexBasisPercent < 0f
}

fun buildDiscoverSettingItems(items: List<DiscoverTagItem>): List<DiscoverTagItem> = items.filter {
    !it.kind.isLayoutPlaceholderKind() && (
        it.kind.type == ExploreKind.Type.select ||
            it.kind.type == ExploreKind.Type.text ||
            it.kind.type == ExploreKind.Type.toggle ||
            (it.kind.type == ExploreKind.Type.button && !it.kind.action.isNullOrBlank())
        )
}
