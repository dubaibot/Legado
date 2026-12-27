package io.legado.app.ui.association

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentManager
import io.legado.app.ui.main.homepage.ImportedSourceNotice
import io.legado.app.ui.theme.pageSecondaryTextColor
import io.legado.app.ui.widget.components.dialog.AppAdaptiveDialog
import io.legado.app.ui.widget.components.dialog.BaseComposeDialogFragment

/**
 * 导入成功提示的全局单槽状态。
 *
 * 连续导入只保留最后一次（type, key, name），新导入直接覆盖旧提示并重新计时 3 秒，
 * 不排队、不叠加。首页/发现页由 [ImportedSourcePromptBanner] 呈现；
 * 独立 Activity 由 [ImportedSourcePromptDialogFragment] 呈现。
 */
object ImportedSourcePromptStore {

    private const val AUTO_DISMISS_MS = 3000L

    private val handler = Handler(Looper.getMainLooper())
    private var clearRunnable: Runnable? = null

    var notice by mutableStateOf<ImportedSourceNotice?>(null)
        private set

    fun show(type: String, key: String, name: String, count: Int = 1) {
        clearRunnable?.let { handler.removeCallbacks(it) }
        notice = ImportedSourceNotice(type, key, name, count)
        val runnable = Runnable { notice = null }
        clearRunnable = runnable
        handler.postDelayed(runnable, AUTO_DISMISS_MS)
    }

    fun dismiss() {
        clearRunnable?.let { handler.removeCallbacks(it) }
        clearRunnable = null
        notice = null
    }
}

/**
 * 首页/发现页底部统一成功提示横幅：文字「打开刚导入源」，按钮「取消」「打开」。
 * 3 秒后自动取消由 [ImportedSourcePromptStore] 统一计时。
 */
@Composable
fun ImportedSourcePromptBanner(
    notice: ImportedSourceNotice?,
    bottomPaddingPx: Int = 0,
    onCancel: () -> Unit,
    onOpen: (type: String, key: String) -> Unit,
) {
    if (notice == null) return
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = 16.dp,
                end = 16.dp,
                bottom = with(LocalDensity.current) { bottomPaddingPx.toDp() } + 12.dp,
            ),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "打开刚导入源",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TextButton(onClick = onCancel) {
                Text("取消", color = pageSecondaryTextColor())
            }
            TextButton(onClick = { onOpen(notice.type, notice.key) }) {
                Text("打开")
            }
        }
    }
}

/**
 * 无 Compose 宿主的独立 Activity 使用的统一成功提示。
 * 同样 3 秒后自动取消；「取消」「打开」或超时结束后再回调 [onFinished]（用于 finish Activity）。
 */
class ImportedSourcePromptDialogFragment : BaseComposeDialogFragment() {

    private var notice: ImportedSourceNotice? = null
    private var onFinished: (() -> Unit)? = null
    private val handler = Handler(Looper.getMainLooper())
    private var dismissRunnable: Runnable? = null
    private var finished = false

    fun initialize(
        notice: ImportedSourceNotice,
        onFinished: (() -> Unit)? = null,
    ) {
        this.notice = notice
        this.onFinished = onFinished
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isCancelable = false
        val saved = notice ?: ImportedSourcePromptStore.notice
        if (saved == null) {
            dismissAllowingStateLoss()
        }
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        val runnable = Runnable { dismissAllowingStateLoss() }
        dismissRunnable = runnable
        handler.postDelayed(runnable, 3000L)
    }

    override fun onDestroyView() {
        dismissRunnable?.let { handler.removeCallbacks(it) }
        super.onDestroyView()
    }

    override fun onDismiss(dialog: android.content.DialogInterface) {
        super.onDismiss(dialog)
        dismissRunnable?.let { handler.removeCallbacks(it) }
        if (!finished) {
            finished = true
            onFinished?.invoke()
        }
    }

    @Composable
    override fun DialogContent() {
        val current = notice ?: return
        AppAdaptiveDialog(
            title = "导入成功",
            onDismiss = { dismissAllowingStateLoss() },
            buttons = {
                TextButton(onClick = { dismissAllowingStateLoss() }) {
                    Text("取消")
                }
                TextButton(onClick = {
                    SourceOpenDispatcher.open(requireContext(), current.type, current.key)
                    dismissAllowingStateLoss()
                }) {
                    Text("打开")
                }
            },
        ) {
            Text(
                text = "打开刚导入源",
                style = MaterialTheme.typography.bodyLarge,
            )
            if (current.name.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = current.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = pageSecondaryTextColor(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    companion object {
        const val TAG = "ImportedSourcePromptDialogFragment"

        fun show(
            fragmentManager: FragmentManager,
            notice: ImportedSourceNotice,
            onFinished: (() -> Unit)? = null,
        ) {
            fragmentManager.findFragmentByTag(TAG)?.let { old ->
                (old as? ImportedSourcePromptDialogFragment)?.onFinished = null
                fragmentManager.beginTransaction().remove(old).commitAllowingStateLoss()
            }
            ImportedSourcePromptDialogFragment().apply {
                arguments = Bundle()
                initialize(notice, onFinished)
                show(fragmentManager, TAG)
            }
        }
    }
}
