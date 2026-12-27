package io.legado.app.ui.association

import android.os.Bundle
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.legado.app.ui.main.homepage.HomepageImportDialog
import io.legado.app.ui.widget.components.dialog.BaseComposeDialogFragment

/**
 * 书源 / 订阅源导入确认弹窗。
 *
 * 与首页「网络导入」使用同一套确认界面：展示待导入的草稿列表，可修改名称和分组。
 */
class SourceConfirmImportDialog(
    contents: List<String> = emptyList(),
    finishOnDismiss: Boolean = false,
    private val onImported: ((String, String, String, Int) -> Unit)? = null,
    private val onClosed: (() -> Unit)? = null,
) : BaseComposeDialogFragment() {

    init {
        arguments = Bundle().apply {
            putStringArrayList(ARG_CONTENTS, ArrayList(contents))
            putBoolean(ARG_FINISH_ON_DISMISS, finishOnDismiss)
        }
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
    }

    @Composable
    override fun DialogContent() {
        val contents = remember {
            arguments?.getStringArrayList(ARG_CONTENTS).orEmpty()
        }
        val finishOnDismiss = arguments?.getBoolean(ARG_FINISH_ON_DISMISS) == true
        HomepageImportDialog(
            onDismiss = {
                onClosed?.invoke()
                dismissAllowingStateLoss()
                if (finishOnDismiss) {
                    activity?.finish()
                }
            },
            onImported = { type, key, name, count ->
                onImported?.invoke(type, key, name, count)
            },
            initialContents = contents,
            confirmOnly = true,
        )
    }

    companion object {
        private const val ARG_CONTENTS = "contents"
        private const val ARG_FINISH_ON_DISMISS = "finishOnDismiss"
    }
}
