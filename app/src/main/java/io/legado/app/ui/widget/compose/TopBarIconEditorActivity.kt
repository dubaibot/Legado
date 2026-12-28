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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
 * 顶栏：分组切换文字（首页图标 / 发现页图标 / 播放页图标）+ 发现页切换图标；预览 / 保存 / 帮助。
 * 内容：图标预览切换栏、图标大小与线条粗细、描绘方式、SVG / path 输入、效果图与恢复默认。
 */
class TopBarIconEditorActivity : BaseComposeActivity() {

    override fun onActivityCreated(savedInstanceState: Bundle?) = Unit

    @Composable
    override fun ComposeContent() {
        val initialGroup = intent?.getStringExtra(EXTRA_GROUP)
            ?.let { runCatching { IconGroup.valueOf(it) }.getOrNull() }
            ?: IconGroup.HOME
        IconManagerScreen(onBack = ::finish, initialGroup = initialGroup)
    }

    companion object {
        private const val EXTRA_GROUP = "initial_icon_group"
        const val GROUP_HOME = "HOME"
        const val GROUP_DISCOVER = "DISCOVER"

        fun start(context: Context, initialGroup: String = GROUP_HOME) {
            context.startActivity(
                Intent(context, TopBarIconEditorActivity::class.java)
                    .putExtra(EXTRA_GROUP, initialGroup),
            )
        }
    }
}

private enum class IconGroup(val title: String, val ids: List<String>) {
    HOME(
        "首页图标",
        listOf(
            "ic_cfg_source",   // 源管理（我的页面书源管理前面的图标）
            "ic_moon",         // 日/夜间
            "ic_daytime",
            "ic_import",       // 导入（源管理 > 更多 > 网络导入前面的图标）
            "ic_home_shelf",   // 书架（首页「我的书架」后面的图标）
            "ic_m_add",        // 添加（「推荐榜单」后面的图标）
        ),
    ),
    DISCOVER(
        "发现页图标",
        listOf(
            "ic_topbar_arrow_back",  // 返回
            "ic_topbar_arrow_drop",  // 切换
            "ic_topbar_refresh",     // 刷新
            "ic_topbar_search",      // 搜索
            "ic_topbar_person",      // 登录
            "ic_topbar_tune",        // 筛选设置
            "ic_star_border",        // 收藏
            "ic_topbar_more",        // 更多
        ),
    ),
    PLAYER(
        "播放页图标",
        listOf(
            "ic_player_danmaku",       // 弹幕 / 弹窗
            "ic_player_danmaku_off",   // 弹幕关
            "ic_player_download",      // 下载
            "ic_player_float",         // 小屏
        ),
    );
}

private fun AppIcons.Spec.inGroup(group: IconGroup): Boolean = when (group) {
    IconGroup.PLAYER -> group.ids.contains(id) || id.startsWith("ic_player_") ||
        id.startsWith("ic_video_") || id.startsWith("ic_play_mode_")
    else -> group.ids.contains(id)
}

private fun formatNum(value: Float): String =
    if (value - value.toInt() == 0f) value.toInt().toString()
    else "%.1f".format(value)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IconManagerScreen(onBack: () -> Unit, initialGroup: IconGroup) {
    val context = LocalContext.current
    var group by remember { mutableStateOf(initialGroup) }
    var specs by remember { mutableStateOf(AppIcons.allSpecs()) }
    var selectedId by remember {
        mutableStateOf(AppIcons.allSpecs().firstOrNull { it.inGroup(initialGroup) }?.id.orEmpty())
    }
    var iconSizeInput by remember { mutableStateOf(formatNum(AppIcons.iconSize)) }
    var strokeWidthInput by remember { mutableStateOf(formatNum(AppIcons.strokeWidth)) }
    var searchText by remember { mutableStateOf("") }
    var showGroupMenu by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }

    val iconSize = iconSizeInput.toFloatOrNull()?.coerceIn(12f, 48f) ?: AppIcons.DEFAULT_SIZE_DP
    val strokeWidth = strokeWidthInput.toFloatOrNull()
        ?.coerceIn(AppIcons.MIN_STROKE_DP, AppIcons.MAX_STROKE_DP) ?: AppIcons.DEFAULT_STROKE_DP
    val iconSizeDp = iconSize.dp

    fun currentSpec(): AppIcons.Spec? = specs.firstOrNull { it.id == selectedId }

    fun updateCurrent(transform: (AppIcons.Spec) -> AppIcons.Spec) {
        specs = specs.map { if (it.id == selectedId) transform(it) else it }
    }

    fun commit() {
        val original = AppIcons.ALL.associateBy { it.id }
        val changed = specs.filter { spec ->
            val base = original[spec.id]
            base != null && (base.path != spec.path || base.nameZh != spec.nameZh ||
                base.nameEn != spec.nameEn || base.isFill != spec.isFill ||
                base.baseStroke != spec.baseStroke)
        }
        AppIcons.saveSettings(iconSize, strokeWidth, changed)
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

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // ---- 顶栏：分组切换文字 + 发现页切换图标 + 预览 / 保存 / 帮助 ----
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
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = group.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    AppIcons.Icon(
                        id = "ic_topbar_arrow_drop",
                        contentDescription = "切换分组",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(iconSizeDp),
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
                specs = visible.take(24),
                iconSize = iconSizeDp,
                strokeWidth = strokeWidth,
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
            // 1. 图标预览图作为切换栏，点击切换
            OutlinedTextField(
                value = searchText,
                onValueChange = { searchText = it },
                label = { Text("搜索图标（中文名 / 英文名 / id）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = "图标预览切换栏（点击切换，共 ${visible.size} 个）",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                visible.forEach { spec ->
                    val active = spec.id == selectedId
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (active) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            )
                            .clickable { selectedId = spec.id }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .widthIn(min = 64.dp),
                    ) {
                        AppIcons.Icon(
                            id = spec.id,
                            contentDescription = spec.nameZh,
                            tint = if (active) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(iconSizeDp),
                            specOverride = spec,
                            strokeWidthOverride = strokeWidth,
                        )
                        Text(
                            text = spec.nameZh,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            HorizontalDivider()

            // 2. 图标大小 / 线条粗细：自由输入 + 步进 + 滑块
            NumericSettingRow(
                label = "图标大小 (dp)",
                valueText = iconSizeInput,
                onValueTextChange = { iconSizeInput = it },
                value = iconSize,
                range = 12f..48f,
                step = 1f,
            )
            NumericSettingRow(
                label = "线条粗细 (dp)",
                valueText = strokeWidthInput,
                onValueTextChange = { strokeWidthInput = it },
                value = strokeWidth,
                range = AppIcons.MIN_STROKE_DP..AppIcons.MAX_STROKE_DP,
                step = 0.1f,
            )

            HorizontalDivider()

            if (selected != null) {
                // 3. 描绘方式
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("描绘方式", style = MaterialTheme.typography.bodyMedium)
                    listOf(false to "描边 stroke", true to "填充 fill").forEach { (fillMode, label) ->
                        val active = selected.isFill == fillMode
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                )
                                .clickable { updateCurrent { it.copy(isFill = fillMode) } }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // 4. path 输入框
                Text(
                    text = "当前基准线宽 ${selected.baseStroke}dp；SVG 中的 stroke-width 会自动作为基准线宽，与上方「线条粗细」叠加生效",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = selected.path,
                    onValueChange = { value ->
                        updateCurrent {
                            it.copy(
                                path = value,
                                baseStroke = AppIcons.svgStrokeWidth(value) ?: it.baseStroke,
                                isFill = AppIcons.svgFillMode(value) ?: it.isFill,
                            )
                        }
                    },
                    label = { Text("SVG 代码或 path（支持 <svg>、stroke-width、fill / stroke、多段 path）") },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                )

                HorizontalDivider()

                // 5. 效果图 + 恢复默认
                Text(
                    text = "效果图：${selected.nameZh}（${selected.nameEn}）  id=${selected.id}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.size(72.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            AppIcons.Icon(
                                id = selected.id,
                                contentDescription = selected.nameZh,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(iconSizeDp),
                                specOverride = selected,
                                strokeWidthOverride = strokeWidth,
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "基准线宽 ${selected.baseStroke}dp · 显示 ${iconSize.toInt()}dp",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = {
                            val def = AppIcons.defaultSpec(selected.id) ?: return@TextButton
                            updateCurrent { def }
                            commit()
                            Toast.makeText(context, "已恢复此默认图标", Toast.LENGTH_SHORT).show()
                        }) {
                            Text("恢复此默认图标")
                        }
                        TextButton(onClick = {
                            val groupIds = specs.filter { it.inGroup(group) }.map { it.id }.toSet()
                            specs = specs.map { spec ->
                                if (spec.id in groupIds) AppIcons.defaultSpec(spec.id) ?: spec else spec
                            }
                            commit()
                            Toast.makeText(context, "已恢复${group.title}", Toast.LENGTH_SHORT).show()
                        }) {
                            Text("恢复本页图标")
                        }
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
                        "图标还原为「自定义组件」时期的原始外形，由每个图标自身的填充 / 描边方式决定显示效果。本页只管理三组：首页 6 个、发现页 8 个、播放页面 33 个。",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "「图标大小」控制全应用图标尺寸（12~48dp）；「线条粗细」默认 1.5dp（0.5~3.5dp），对全部图标生效：描边型直接改变描边宽度，填充型以原图基准线宽做保形线宽偏移（加粗用同色膨胀、变细用离屏腐蚀），外形保持原图标，不产生中空双线。SVG 代码中的 stroke-width 会自动识别为该图标的基准线宽，fill=\"none\" + stroke 会自动识别为描边型；完整支持 <svg viewBox>、根标签属性继承、<text> 透视文字、transform、注释及多段 path；全局粗细在此基础上统一调节。顶部下拉切换三组，点击图标预览切换栏选择图标，修改后在效果图区查看，点保存立即生效。",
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
  "path": "M20,12H5m0,0l6,-6m-6,6l6,6",
  "stroke": "#fff",
  "stroke_width": 1.5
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
private fun NumericSettingRow(
    label: String,
    valueText: String,
    onValueTextChange: (String) -> Unit,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = { onValueTextChange(formatNum((value - step).coerceIn(range))) },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            ) { Text("−") }
            OutlinedTextField(
                value = valueText,
                onValueChange = onValueTextChange,
                singleLine = true,
                modifier = Modifier.width(72.dp),
                textStyle = MaterialTheme.typography.bodyMedium,
            )
            TextButton(
                onClick = { onValueTextChange(formatNum((value + step).coerceIn(range))) },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            ) { Text("+") }
        }
        Slider(
            value = value.coerceIn(range),
            onValueChange = { onValueTextChange(formatNum(it)) },
            valueRange = range,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun IconGroupPreview(
    specs: List<AppIcons.Spec>,
    iconSize: androidx.compose.ui.unit.Dp,
    strokeWidth: Float,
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
                            strokeWidthOverride = strokeWidth,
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
