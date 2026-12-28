package io.legado.app.ui.widget.compose

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.base.BaseComposeActivity
import io.legado.app.ui.widget.icons.AppIcons

/**
 * 图标管理页：全应用唯一图标库的管理与编辑入口。
 *
 * 顶栏：返回 + 页面分组下拉（首页顶栏/发现页顶栏/订阅正文/我的页面/播放页/通用/全部图标库）+ 预览 / 保存 / 帮助。
 * 内容：统一图标大小、统一线条粗细、搜索、按钮名称栏（点击切换）、当前图标 path 编辑与实时预览、恢复默认。
 */
class TopBarIconEditorActivity : BaseComposeActivity() {

    override fun onActivityCreated(savedInstanceState: Bundle?) = Unit

    @Composable
    override fun ComposeContent() {
        IconManagerScreen(onBack = ::finish)
    }

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, TopBarIconEditorActivity::class.java))
        }
    }
}

private enum class IconGroup(val title: String, val ids: Set<String>? = null) {
    HOME_TOP(
        "首页顶栏",
        setOf("ic_topbar_source_manage", "ic_topbar_search", "ic_moon", "ic_daytime",
            "ic_topbar_import", "ic_topbar_more"),
    ),
    DISCOVER_TOP(
        "发现页顶栏",
        setOf("ic_topbar_arrow_back", "ic_topbar_arrow_drop", "ic_topbar_refresh", "ic_topbar_search",
            "ic_topbar_person", "ic_star_border", "ic_topbar_star_filled", "ic_topbar_tune", "ic_topbar_more"),
    ),
    RSS_TOP(
        "订阅正文顶栏",
        setOf("ic_topbar_arrow_back", "ic_more_vert", "ic_star_border", "ic_topbar_star_filled",
            "ic_topbar_share", "ic_topbar_volume_up", "ic_topbar_more"),
    ),
    MY("我的页面"),
    PLAYER("播放页"),
    COMMON("通用按钮"),
    ALL("全部图标库"),
}

private fun AppIcons.Spec.inGroup(group: IconGroup): Boolean = when (group) {
    IconGroup.MY -> this.group == "my" || id.startsWith("ic_cfg_")
    IconGroup.PLAYER -> this.group == "player"
    IconGroup.COMMON -> this.group == "common" && !id.startsWith("ic_m_")
    IconGroup.ALL -> true
    else -> group.ids?.contains(id) == true
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IconManagerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var group by remember { mutableStateOf(IconGroup.HOME_TOP) }
    var specs by remember { mutableStateOf(AppIcons.allSpecs()) }
    var selectedId by remember { mutableStateOf(specs.firstOrNull()?.id.orEmpty()) }
    var iconSizeText by remember { mutableFloatStateOf(AppIcons.iconSize) }
    var strokeWidthText by remember { mutableFloatStateOf(AppIcons.strokeWidth) }
    var searchText by remember { mutableStateOf("") }
    var showGroupMenu by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }

    fun currentSpec(): AppIcons.Spec? = specs.firstOrNull { it.id == selectedId }

    fun updateCurrent(transform: (AppIcons.Spec) -> AppIcons.Spec) {
        specs = specs.map { if (it.id == selectedId) transform(it) else it }
    }

    fun commit() {
        val original = AppIcons.ALL.associateBy { it.id }
        val changed = specs.filter { spec ->
            val base = original[spec.id]
            base != null && (base.path != spec.path || base.nameZh != spec.nameZh ||
                base.nameEn != spec.nameEn || base.isFill != spec.isFill)
        }
        AppIcons.saveSettings(iconSizeText, strokeWidthText, changed)
    }

    fun groupSpecs(): List<AppIcons.Spec> {
        val q = searchText.trim()
        return specs.filter { spec ->
            spec.inGroup(group) && (q.isEmpty() || spec.nameZh.contains(q, true) ||
                spec.nameEn.contains(q, true) || spec.id.contains(q, true))
        }
    }

    val visible = groupSpecs()
    BackHandler {
        commit()
        onBack()
    }

    val selected = currentSpec()
    val iconSizeDp = iconSizeText.coerceIn(12f, 48f).dp

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // ---- 顶栏：返回 + 页面分组下拉 + 预览 / 保存 / 帮助 ----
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
                AppIcons.Icon(
                    id = "ic_topbar_arrow_back",
                    contentDescription = "返回",
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(iconSizeDp),
                )
            }
            Box(Modifier.weight(1f)) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showGroupMenu = true }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "图标管理 · ${group.title}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(
                        AppIcons.KeyboardArrowDown,
                        contentDescription = "切换分组",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(22.dp),
                    )
                }
                DropdownMenu(
                    expanded = showGroupMenu,
                    onDismissRequest = { showGroupMenu = false },
                ) {
                    IconGroup.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.title) },
                            onClick = {
                                showGroupMenu = false
                                group = option
                                searchText = ""
                                specs.firstOrNull { it.inGroup(option) }?.let { selectedId = it.id }
                            },
                        )
                    }
                }
            }
            IconButton(onClick = { showPreview = !showPreview }) {
                Icon(
                    if (showPreview) AppIcons.Visibility else AppIcons.VisibilityOff,
                    contentDescription = "预览",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            IconButton(onClick = {
                commit()
                Toast.makeText(context, "已保存并应用", Toast.LENGTH_SHORT).show()
            }) {
                Icon(
                    AppIcons.Save,
                    contentDescription = "保存",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            IconButton(onClick = { showHelp = true }) {
                Icon(
                    AppIcons.Help,
                    contentDescription = "帮助",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        if (showPreview) {
            IconGroupPreview(
                specs = visible.take(12),
                iconSize = iconSizeDp,
                specOverride = selected,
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
                text = "全应用唯一图标库：首页 / 发现页 / 订阅正文 / 我的 / 播放页共用一套规格（以发现页登录图标为基准）",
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

            OutlinedTextField(
                value = searchText,
                onValueChange = { searchText = it },
                label = { Text("搜索图标（中文名 / 英文名 / id）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Text(
                text = "按钮名称栏（点击切换，共 ${visible.size} 个）",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(visible, key = { it.id }) { spec ->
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
                    text = "编辑：${selected.nameZh}（${selected.nameEn}）  id=${selected.id}  group=${selected.group}",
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
                                .clickable { updateCurrent { it.copy(isFill = fillMode) } }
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
                    label = { Text("SVG path（viewBox: 0 0 24 24）") },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.size(52.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            AppIcons.Icon(
                                id = selected.id,
                                contentDescription = selected.nameZh,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(iconSizeDp),
                                specOverride = selected,
                            )
                        }
                    }
                    TextButton(onClick = {
                        val base = AppIcons.spec(selected.id)
                        if (base != null) updateCurrent { base }
                    }) {
                        Text("恢复此图标默认")
                    }
                    TextButton(onClick = {
                        AppIcons.resetAll()
                        specs = AppIcons.allSpecs()
                        selectedId = visible.firstOrNull()?.id ?: specs.firstOrNull()?.id.orEmpty()
                        iconSizeText = AppIcons.DEFAULT_SIZE_DP
                        strokeWidthText = AppIcons.DEFAULT_STROKE_DP
                        Toast.makeText(context, "已恢复图标库默认", Toast.LENGTH_SHORT).show()
                    }) {
                        Text("恢复全部默认")
                    }
                }
            }
        }
    }

    if (showHelp) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            title = { Text("图标管理帮助") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "全应用所有按钮图标统一来自唯一图标库，首页 / 发现页 / 订阅正文 / 我的 / 播放页 / 底部导航共用同一套外形与规格（以「我的」页面 Material 实心图标为设计基准，以发现页登录图标包围盒归一化为统一尺寸）。",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "顶部下拉可切换页面分组，搜索框可按中文名 / 英文名 / id 过滤；点击按钮名称栏切换要编辑的图标，修改 path 后可点预览查看效果，点保存立即应用到全应用。",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "JSON 字段结构示例：",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Text(
                        """
{
  "id": "ic_topbar_arrow_back",
  "name_zh": "返回",
  "name_en": "Back",
  "group": "top_bar",
  "viewBox": "0 0 24 24",
  "path": "M21.1,10.863 L7.257,10.863 L13.615,4.504 L12,2.9 L2.9,12 L12,21.1 L13.604,19.496 L7.257,13.138 L21.1,13.138 L21.1,10.863 Z",
  "isFill": true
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
private fun IconGroupPreview(
    specs: List<AppIcons.Spec>,
    iconSize: androidx.compose.ui.unit.Dp,
    specOverride: AppIcons.Spec? = null,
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
                text = "分组预览（统一大小 ${iconSize.value.toInt()}dp）",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                specs.forEach { spec ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        AppIcons.Icon(
                            id = spec.id,
                            contentDescription = spec.nameZh,
                            tint = tint,
                            modifier = Modifier.size(iconSize),
                            specOverride = if (specOverride?.id == spec.id) specOverride else spec,
                        )
                        Text(
                            text = spec.nameZh,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
