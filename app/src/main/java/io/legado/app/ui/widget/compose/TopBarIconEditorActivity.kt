package io.legado.app.ui.widget.compose

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Help
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity

/**
 * 顶栏自定义组件编辑页。
 *
 * 顶栏：返回 + 首页/发现页下拉切换 + 预览 / 保存 / 帮助。
 * 内容：统一图标大小、统一线条粗细、按钮名称栏（点击切换）、当前按钮 path 编辑与预览。
 */
class TopBarIconEditorActivity : BaseComposeActivity() {

    override fun onActivityCreated(savedInstanceState: Bundle?) = Unit

    @Composable
    override fun ComposeContent() {
        TopBarIconEditorScreen(onBack = ::finish)
    }

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, TopBarIconEditorActivity::class.java))
        }
    }
}

@Composable
private fun TopBarIconEditorScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var scope by remember { mutableStateOf(TopBarIconScope.DISCOVER) }
    var specs by remember(scope) { mutableStateOf(TopBarCustomIcons.specs(scope)) }
    var selectedId by remember(scope) { mutableStateOf(specs.firstOrNull()?.id.orEmpty()) }
    var iconSizeText by remember { mutableFloatStateOf(TopBarCustomIcons.iconSize) }
    var strokeWidthText by remember { mutableFloatStateOf(TopBarCustomIcons.strokeWidth) }
    var showScopeMenu by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }

    fun currentSpec(): TopBarIconSpec? = specs.firstOrNull { it.id == selectedId }

    fun updateCurrent(transform: (TopBarIconSpec) -> TopBarIconSpec) {
        specs = specs.map { if (it.id == selectedId) transform(it) else it }
    }

    fun commit() {
        TopBarCustomIcons.save(
            scope = scope,
            specs = specs,
            iconSize = iconSizeText,
            strokeWidth = strokeWidthText,
        )
    }

    fun switchScope(target: TopBarIconScope) {
        if (target == scope) return
        commit()
        scope = target
        specs = TopBarCustomIcons.specs(target)
        selectedId = specs.firstOrNull()?.id.orEmpty()
        iconSizeText = TopBarCustomIcons.iconSize
        strokeWidthText = TopBarCustomIcons.strokeWidth
    }

    BackHandler {
        commit()
        onBack()
    }

    val selected = currentSpec()
    val selectedKind = TopBarCustomIcons.findKind(selectedId)
    val iconSizeDp = iconSizeText.coerceIn(12f, 48f).dp
    val strokeWidthValue = strokeWidthText.coerceIn(0.5f, 6f)

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // ---- 顶栏：返回 + 首页/发现页下拉切换 + 预览 / 保存 / 帮助 ----
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.statusBars)
                .height(48.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = {
                commit()
                onBack()
            }) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = "返回",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            Box(Modifier.weight(1f)) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showScopeMenu = true }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = scope.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "切换页面",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(22.dp),
                    )
                }
                DropdownMenu(
                    expanded = showScopeMenu,
                    onDismissRequest = { showScopeMenu = false },
                ) {
                    TopBarIconScope.entries.filter { it != scope }.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.title) },
                            onClick = {
                                showScopeMenu = false
                                switchScope(option)
                            },
                        )
                    }
                }
            }
            IconButton(onClick = { showPreview = !showPreview }) {
                Icon(
                    if (showPreview) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    contentDescription = "预览",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            IconButton(onClick = {
                commit()
                Toast.makeText(context, "已保存并应用", Toast.LENGTH_SHORT).show()
            }) {
                Icon(
                    Icons.Default.Save,
                    contentDescription = "保存",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            IconButton(onClick = { showHelp = true }) {
                Icon(
                    Icons.Default.Help,
                    contentDescription = "帮助",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        if (showPreview) {
            TopBarPreview(
                scope = scope,
                specs = specs,
                iconSize = iconSizeDp,
                strokeWidth = strokeWidthValue,
            )
        }

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "统一设置（首页 / 发现页 / 订阅正文共用一套规格，以发现页登录图标为基准）",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = iconSizeText.toString(),
                    onValueChange = { iconSizeText = it.toFloatOrNull() ?: 0f },
                    label = { Text("图标大小 (dp)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = strokeWidthText.toString(),
                    onValueChange = { strokeWidthText = it.toFloatOrNull() ?: 0f },
                    label = { Text("线条粗细 (dp)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            HorizontalDivider()

            Text(
                text = "按钮名称栏（点击切换）",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                specs.forEach { spec ->
                    val active = spec.id == selectedId
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .clickable { selectedId = spec.id }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = spec.nameZh,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (active) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (selected != null) {
                HorizontalDivider()
                Text(
                    text = "编辑：${selected.nameZh}（${selected.nameEn}）  order=${selected.order}  id=${selected.id}  ${selected.groupLabel}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = selected.nameZh,
                        onValueChange = { value -> updateCurrent { it.copy(nameZh = value) } },
                        label = { Text("中文名") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = selected.nameEn,
                        onValueChange = { value -> updateCurrent { it.copy(nameEn = value) } },
                        label = { Text("英文名") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("绘制方式", style = MaterialTheme.typography.bodyMedium)
                    listOf(false to "描边 stroke", true to "填充 fill").forEach { (fillMode, label) ->
                        val active = selected.isFill == fillMode
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable {
                                    updateCurrent {
                                        it.copy(
                                            fill = if (fillMode) "#fff" else null,
                                            stroke = if (fillMode) null else "#fff",
                                        )
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = selected.path,
                    onValueChange = { value -> updateCurrent { it.copy(path = value) } },
                    label = { Text("SVG path（viewBox: ${selected.viewBox}）") },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (selectedKind != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.size(52.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                TopBarIcon(
                                    kind = selectedKind,
                                    contentDescription = selected.nameZh,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(iconSizeDp),
                                    scope = scope,
                                    specOverride = selected,
                                    sizeOverride = iconSizeDp,
                                    strokeOverride = strokeWidthValue,
                                )
                            }
                        }
                    }
                    TextButton(onClick = {
                        selectedKind?.let { kind ->
                            updateCurrent {
                                kind.toSpec(selected.order).copy(nameZh = it.nameZh, nameEn = it.nameEn)
                            }
                        }
                    }) {
                        Text("恢复此按钮默认")
                    }
                    TextButton(onClick = {
                        specs = TopBarCustomIcons.defaultSpecs(scope)
                        selectedId = specs.firstOrNull()?.id.orEmpty()
                        iconSizeText = 24f
                        strokeWidthText = 1.5f
                        Toast.makeText(context, "已恢复本页默认，点击保存生效", Toast.LENGTH_SHORT).show()
                    }) {
                        Text("恢复本页默认")
                    }
                }
            }
        }
    }

    if (showHelp) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            title = { Text("自定义组件帮助") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "首页 / 发现页 / 订阅正文顶栏共用一套图标大小与线条粗细，以发现页「登录」图标包围盒为基准自动等比归一化，不再单独设置每个图标的尺寸。",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "path 使用 0 0 24 24 的 SVG 路径语法；「描边」按统一线条粗细绘制，「填充」按实心绘制。修改后点预览查看效果，点保存立即应用。",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "JSON 字段结构示例：",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Text(
                        """
{
  "order": 1,
  "id": "back",
  "name_zh": "返回",
  "name_en": "Back",
  "group": "top",
  "group_label": "顶部栏",
  "element_id": null,
  "viewBox": "0 0 24 24",
  "path": "M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z",
  "fill": "#fff",
  "stroke": null,
  "stroke_width": null,
  "source": "generatePlayerHtml() DOM"
}
                        """.trimIndent(),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showHelp = false }) { Text("知道了") } },
        )
    }
}

@Composable
private fun TopBarPreview(
    scope: TopBarIconScope,
    specs: List<TopBarIconSpec>,
    iconSize: androidx.compose.ui.unit.Dp,
    strokeWidth: Float,
) {
    val tint = MaterialTheme.colorScheme.onSurface
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = "${scope.title}顶栏预览",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .height(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (scope == TopBarIconScope.DISCOVER) {
                    Text(
                        text = "独阅读（知秋）",
                        style = MaterialTheme.typography.titleMedium,
                        color = tint,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    TopBarPreviewIcon(
                        specs, "source_manage", TopBarIconKind.SOURCE_MANAGE,
                        scope, iconSize, strokeWidth, tint, "源管理",
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(RoundedCornerShape(17.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        TopBarPreviewIcon(
                            specs, "search", TopBarIconKind.SEARCH,
                            scope, iconSize, strokeWidth,
                            MaterialTheme.colorScheme.onSurfaceVariant, "搜索",
                        )
                    }
                }
                if (scope == TopBarIconScope.DISCOVER) {
                    listOf(
                        "refresh" to TopBarIconKind.REFRESH,
                        "search" to TopBarIconKind.SEARCH,
                        "person" to TopBarIconKind.PERSON,
                        "tune" to TopBarIconKind.TUNE,
                        "more" to TopBarIconKind.MORE,
                    ).forEach { (id, kind) ->
                        TopBarPreviewIcon(specs, id, kind, scope, iconSize, strokeWidth, tint, kind.nameZh)
                    }
                } else {
                    listOf(
                        "theme_night" to TopBarIconKind.THEME_NIGHT,
                        "import" to TopBarIconKind.IMPORT,
                        "more" to TopBarIconKind.MORE,
                    ).forEach { (id, kind) ->
                        TopBarPreviewIcon(specs, id, kind, scope, iconSize, strokeWidth, tint, kind.nameZh)
                    }
                }
            }
        }
    }
}

@Composable
private fun TopBarPreviewIcon(
    specs: List<TopBarIconSpec>,
    id: String,
    kind: TopBarIconKind,
    scope: TopBarIconScope,
    iconSize: androidx.compose.ui.unit.Dp,
    strokeWidth: Float,
    tint: Color,
    description: String,
) {
    val spec = specs.firstOrNull { it.id == id }
    if (spec == null && id == "theme_night") return
    TopBarIcon(
        kind = kind,
        contentDescription = description,
        tint = tint,
        modifier = Modifier.size(iconSize),
        scope = scope,
        specOverride = spec,
        sizeOverride = iconSize,
        strokeOverride = strokeWidth,
    )
}
