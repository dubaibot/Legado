package io.legado.app.ui.widget.compose

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.base.BaseComposeActivity
import io.legado.app.ui.widget.icons.AppIcons
import io.legado.app.ui.widget.icons.SingleLineIcons
import io.legado.app.ui.widget.icons.SvgIconRenderer

/**
 * 图标管理页：全应用唯一图标库的管理与编辑入口。
 *
 * 顶栏：分组切换文字（首页图标 / 发现页图标 / 播放页图标）+ 切换箭头；保存 / 帮助。
 * 内容：图标切换栏（自动换行、左右间距 12dp、实时反映大小与线条）→ path / SVG 输入 →
 * 大小与线条拉伸条 → 恢复此图默认 / 恢复本页默认。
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

private enum class IconGroup(val title: String) {
    HOME("首页图标"),
    DISCOVER("发现页图标"),
    PLAYER("播放页图标"),
}

private fun AppIcons.Spec.inGroup(group: IconGroup): Boolean = when (group) {
    IconGroup.HOME -> id in SingleLineIcons.HOME_IDS
    IconGroup.DISCOVER -> id in SingleLineIcons.DISCOVER_IDS
    IconGroup.PLAYER -> id in SingleLineIcons.PLAYER_IDS
}

private fun formatNum(value: Float): String =
    if (value - value.toInt() == 0f) value.toInt().toString()
    else "%.1f".format(value)

@Composable
private fun IconManagerScreen(onBack: () -> Unit, initialGroup: IconGroup) {
    val context = LocalContext.current
    var group by remember { mutableStateOf(initialGroup) }
    var specs by remember { mutableStateOf(AppIcons.allSpecs()) }
    var selectedId by remember {
        mutableStateOf(AppIcons.allSpecs().firstOrNull { it.inGroup(initialGroup) }?.id.orEmpty())
    }
    var iconSize by remember { mutableStateOf(AppIcons.iconSize) }
    var strokeWidth by remember { mutableStateOf(AppIcons.strokeWidth) }
    var showGroupMenu by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }

    val iconSizeDp = iconSize.dp

    fun currentSpec(): AppIcons.Spec? = specs.firstOrNull { it.id == selectedId }

    fun updateCurrent(transform: (AppIcons.Spec) -> AppIcons.Spec) {
        specs = specs.map { if (it.id == selectedId) transform(it) else it }
    }

    fun commit() {
        val changed = specs.filter { spec ->
            val base = AppIcons.defaultSpec(spec.id)
            base != null && (base.path != spec.path || base.nameZh != spec.nameZh ||
                base.nameEn != spec.nameEn || base.isFill != spec.isFill ||
                base.baseStroke != spec.baseStroke)
        }
        AppIcons.saveSettings(iconSize, strokeWidth, changed)
    }

    val visible = specs.filter { it.inGroup(group) }
    BackHandler {
        commit()
        onBack()
    }
    // 页面被系统关闭（非返回键）时同样保存，避免拖动大小 / 线条后未生效
    DisposableEffect(Unit) {
        onDispose { commit() }
    }

    val selected = currentSpec()

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // ---- 顶栏：分组切换文字 + 发现页切换图标 + 保存 / 帮助 ----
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
                    size = iconSizeDp,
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
                        size = iconSizeDp,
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
                                specs.firstOrNull { it.inGroup(option) }?.let { selectedId = it.id }
                            },
                        )
                    }
                }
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

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 1. 图标切换栏：左右间距 12dp、自动换行，实时反映大小与线条
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                visible.forEach { spec ->
                    val active = spec.id == selectedId
                    Box(
                        modifier = Modifier
                            .width(iconSizeDp + 16.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (active) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            )
                            .clickable { selectedId = spec.id }
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            // 与各页面实际绘制完全一致：容器 = iconSize，按 18.2 包围盒归一化
                            AppIcons.Icon(
                                id = spec.id,
                                contentDescription = spec.nameZh,
                                tint = if (active) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface,
                                size = iconSizeDp,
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
            }

            if (selected != null) {
                HorizontalDivider()

                // 2. 三页统一单线 stroke（无填充/描边切换）+ path 输入框
                Text(
                    text = "${selected.nameZh}（${selected.id}）· 统一单线 stroke · 基准 ${formatNum(selected.baseStroke)}dp",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val pathError = remember(selected.path, strokeWidth) {
                    SvgIconRenderer.validate(selected.path, strokeWidth, SingleLineIcons.BASE_STROKE_DP, false)
                }
                OutlinedTextField(
                    value = selected.path,
                    onValueChange = { value ->
                        updateCurrent {
                            it.copy(
                                path = value,
                                baseStroke = AppIcons.svgStrokeWidth(value) ?: it.baseStroke,
                                isFill = false,
                            )
                        }
                    },
                    label = { Text("path / SVG 代码") },
                    placeholder = { Text("粘贴完整 <svg> 或 path d 数据，支持 text / transform / stroke-width") },
                    minLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = pathError?.let { "解析失败：$it" }
                            ?: "已识别 ${selected.nameZh} · 修改即时生效到上方切换栏",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (pathError != null) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextButton(onClick = {
                        val clip = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val text = clip?.primaryClip?.getItemAt(0)?.text?.toString()
                        if (!text.isNullOrBlank()) {
                            updateCurrent {
                                it.copy(
                                    path = text,
                                    baseStroke = AppIcons.svgStrokeWidth(text) ?: it.baseStroke,
                                    isFill = false,
                                )
                            }
                        } else {
                            Toast.makeText(context, "剪贴板为空", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Text("粘贴")
                    }
                    TextButton(onClick = {
                        updateCurrent { it.copy(path = "") }
                    }) {
                        Text("清空")
                    }
                }

                // 3. 大小 + 拉伸条、线条 + 拉伸条（两个放一行）
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "大小 ${iconSize.toInt()}dp",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        CompactSlider(
                            value = iconSize,
                            onValueChange = { iconSize = it },
                            valueRange = 12f..48f,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "线条 ${formatNum(strokeWidth)}dp",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        CompactSlider(
                            value = strokeWidth,
                            onValueChange = { strokeWidth = it },
                            valueRange = AppIcons.MIN_STROKE_DP..AppIcons.MAX_STROKE_DP,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                // 4. 恢复默认按钮
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(
                        onClick = {
                            val def = AppIcons.defaultSpec(selected.id) ?: return@TextButton
                            updateCurrent { def }
                            commit()
                            Toast.makeText(context, "已恢复此图默认", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("恢复此图默认")
                    }
                    TextButton(
                        onClick = {
                            val groupIds = visible.map { it.id }.toSet()
                            specs = specs.map { spec ->
                                if (spec.id in groupIds) AppIcons.defaultSpec(spec.id) ?: spec else spec
                            }
                            commit()
                            Toast.makeText(context, "已恢复本页默认", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("恢复本页默认")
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
                        "图标管理说明",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "管理范围：首页 8 个（含与发现页共用的搜索、更多）、发现页 8 个、播放页 33 个。其余界面的图标不受本页影响。",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "切换栏：按各页面真实大小显示（容器 = 「大小」数值，并按统一基准归一化），点选任意图标即可编辑；修改 path 或拖动「大小」「线条」后立即反映。",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "大小：控制这三页图标的显示尺寸（12~48dp），默认 24dp；图标变大时按钮会自动让出空间。",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "线条：控制这三页图标的笔画粗细（0.5~3.5dp），默认 1.5dp。所有图标已归一化到同一视觉大小，线宽会随图标比例自动补偿，因此不同图标之间粗细一致。",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "path / SVG 代码：可粘贴完整 <svg>（支持 viewBox、transform、<text> 等）或裸 path 的 d 数据。裸 path 按单线描边绘制；完整 SVG 内部写明的 fill / stroke 会被原样保留（例如经典刷新图标 = 描边弧线 + 实心箭头），「线条」会同步作用于其中的描边部分。已收藏等状态图标保持填充。",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "恢复此图默认：把当前图标还原为内置外形。恢复本页默认：把当前分组内所有图标还原。离开本页时修改会自动保存。",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "示例（经典刷新）：",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Text(
                        """<svg viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round">
  <path d="M11,2.5A9.5,9.5 0 1 0,19.5,19.5"/>
  <path d="M16.5,9L18.5,7H21.5V10.5H16.5Z" fill="#fff" stroke="none"/>
</svg>""",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showHelp = false }) { Text("知道了") } },
        )
    }
}

/** 短手柄滑块：轨道 4dp、竖线手柄 14dp，拖动与点击定位均与标准 Slider 一致 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
) {
    val active = MaterialTheme.colorScheme.primary
    val inactive = MaterialTheme.colorScheme.surfaceVariant
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    Box(
        modifier
            .height(26.dp)
            .pointerInput(valueRange) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    fun update(x: Float) {
                        val width = size.width.toFloat()
                        if (width <= 0f) return
                        val f = (x / width).coerceIn(0f, 1f)
                        onValueChange(valueRange.start + f * (valueRange.endInclusive - valueRange.start))
                    }
                    update(down.position.x)
                    drag(down.id) { change ->
                        update(change.position.x)
                        change.consume()
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val cy = size.height / 2f
            val trackH = 4.dp.toPx()
            val thumbW = 4.dp.toPx()
            val thumbH = 14.dp.toPx()
            val end = w * fraction
            drawRoundRect(
                color = inactive,
                topLeft = Offset(0f, cy - trackH / 2f),
                size = Size(w, trackH),
                cornerRadius = CornerRadius(trackH / 2f),
            )
            drawRoundRect(
                color = active,
                topLeft = Offset(0f, cy - trackH / 2f),
                size = Size(end, trackH),
                cornerRadius = CornerRadius(trackH / 2f),
            )
            val cx = end.coerceIn(thumbW / 2f, (w - thumbW / 2f).coerceAtLeast(thumbW / 2f))
            drawRoundRect(
                color = active,
                topLeft = Offset(cx - thumbW / 2f, cy - thumbH / 2f),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(thumbW / 2f),
            )
        }
    }
}
