package io.legado.app.ui.main.discovery.explore

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.legado.app.lib.theme.eInkGrayscale
import io.legado.app.data.entities.rule.ExploreKind
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.widget.components.FlexWrapItemSpec
import io.legado.app.ui.widget.components.FlexWrapLayout

/**
 * 发现页书源筛选设置弹窗（对齐阅读 Max 的设置表单）。
 *
 * 只展示 select / text / toggle / button 类型的分类项，改动后关闭弹窗时刷新分类与内容。
 */
@Composable
fun ExploreSettingsDialog(
    sourceUrl: String,
    items: List<ExploreKind>,
    controller: DiscoverExploreKindsController,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
) {
    var formChanged by remember { mutableStateOf(false) }

    fun dismissWithRefresh() {
        if (formChanged) {
            onRefresh()
        }
        onDismiss()
    }

    AlertDialog(
        modifier = Modifier.eInkGrayscale(),
        onDismissRequest = { dismissWithRefresh() },
        title = { Text(text = "设置") },
        text = {
            FlexWrapLayout(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                items = items.map { item ->
                    val style = item.style()
                    FlexWrapItemSpec(
                        style = style,
                        fillLine = style.layout_flexBasisPercent < 0f && style.layout_flexGrow <= 0f,
                    )
                },
                horizontalSpacing = AppDimens.exploreFormItemSpacingHorizontal,
                verticalSpacing = AppDimens.exploreFormItemSpacingVertical,
            ) { index ->
                val kind = items[index]
                when (kind.type) {
                    ExploreKind.Type.select -> ExploreKindSelectField(
                        kind = kind,
                        sourceUrl = sourceUrl,
                        controller = controller,
                        onSelected = {
                            formChanged = true
                            dismissWithRefresh()
                        },
                    )

                    ExploreKind.Type.text -> ExploreKindTextField(
                        kind = kind,
                        sourceUrl = sourceUrl,
                        controller = controller,
                        onFormChanged = { formChanged = true },
                    )

                    ExploreKind.Type.toggle -> ExploreKindToggleChip(
                        kind = kind,
                        sourceUrl = sourceUrl,
                        controller = controller,
                        onFormChanged = { formChanged = true },
                    )

                    ExploreKind.Type.button -> ExploreKindActionChip(
                        kind = kind,
                        sourceUrl = sourceUrl,
                        controller = controller,
                        onClick = {
                            formChanged = true
                            kind.action?.takeIf { it.isNotBlank() }?.let {
                                controller.evalAction(sourceUrl, it, kind.title)
                            }
                        },
                    )

                    else -> Unit
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { dismissWithRefresh() }) {
                Text(text = "确定")
            }
        },
        dismissButton = {},
    )
}
