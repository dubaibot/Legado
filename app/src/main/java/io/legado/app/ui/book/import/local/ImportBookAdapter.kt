package io.legado.app.ui.book.import.local

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.view.ViewGroup
import io.legado.app.R
import io.legado.app.base.adapter.ItemViewHolder
import io.legado.app.base.adapter.RecyclerAdapter
import io.legado.app.constant.AppConst
import io.legado.app.databinding.ItemImportBookBinding
import io.legado.app.lib.theme.accentColor
import io.legado.app.lib.theme.primaryTextColor
import io.legado.app.utils.ConvertUtils
import io.legado.app.utils.FileDoc
import io.legado.app.utils.gone
import io.legado.app.utils.invisible
import io.legado.app.utils.visible


class ImportBookAdapter(context: Context, val callBack: CallBack) :
    RecyclerAdapter<ImportBook, ItemImportBookBinding>(context) {
    val selected = hashSetOf<ImportBook>()
    var checkableCount = 0

    override fun getViewBinding(parent: ViewGroup): ItemImportBookBinding {
        return ItemImportBookBinding.inflate(inflater, parent, false)
    }

    override fun onCurrentListChanged() {
        upCheckableCount()
    }

    override fun convert(
        holder: ItemViewHolder,
        binding: ItemImportBookBinding,
        item: ImportBook,
        payloads: MutableList<Any>
    ) {
        binding.run {
            if (payloads.isEmpty()) {
                if (item.isDir) {
                    bindFolderIcon(item)
                    ivIcon.visible()
                    cbSelect.visible()
                    llBrief.gone()
                    cbSelect.isChecked = selected.contains(item)
                } else {
                    if (item.isOnBookShelf) {
                        ivIcon.setImageResource(R.drawable.ic_book_has)
                        ivIcon.visible()
                        cbSelect.invisible()
                    } else {
                        ivIcon.invisible()
                        cbSelect.visible()
                    }
                    llBrief.visible()
                    tvTag.text = item.name.substringAfterLast(".")
                    tvSize.text = ConvertUtils.formatFileSize(item.size)
                    tvDate.text = AppConst.dateFormat.format(item.lastModified)
                    cbSelect.isChecked = selected.contains(item)
                }
                tvName.text = item.name
            } else {
                cbSelect.isChecked = selected.contains(item)
                // 文件夹被长按选中 / 取消时，同步切换图标颜色
                if (item.isDir) bindFolderIcon(item)
            }
        }
    }

    /** 文件夹使用轮廓线图标；选中后显示为强调色，未选中为正文色 */
    private fun ItemImportBookBinding.bindFolderIcon(item: ImportBook) {
        ivIcon.setImageResource(R.drawable.ic_folder_outline)
        val color = if (selected.contains(item)) context.accentColor else context.primaryTextColor
        ivIcon.imageTintList = ColorStateList.valueOf(color)
    }

    override fun registerListener(holder: ItemViewHolder, binding: ItemImportBookBinding) {
        holder.itemView.setOnClickListener {
            getItem(holder.layoutPosition)?.let {
                if (it.isDir) {
                    callBack.nextDoc(it.file)
                } else if (!it.isOnBookShelf) {
                    if (!selected.contains(it)) {
                        selected.add(it)
                    } else {
                        selected.remove(it)
                    }
                    notifyItemChanged(holder.layoutPosition, true)
                    callBack.upCountView()
                } else {
                    /* 点击开始阅读 */
                    callBack.startRead(it.file)
                }
            }
        }
        binding.cbSelect.setOnClickListener {
            getItem(holder.layoutPosition)?.takeIf { !it.isOnBookShelf }?.let {
                if (!selected.add(it)) selected.remove(it)
                notifyItemChanged(holder.layoutPosition, true)
                callBack.upCountView()
            }
        }
        holder.itemView.setOnLongClickListener {
            getItem(holder.layoutPosition)?.takeIf { it.isDir && !it.isOnBookShelf }?.let {
                if (!selected.add(it)) selected.remove(it)
                notifyItemChanged(holder.layoutPosition, true)
                callBack.upCountView()
            }
            true
        }
    }

    private fun upCheckableCount() {
        checkableCount = 0
        getItems().forEach {
            if (!it.isOnBookShelf) {
                checkableCount++
            }
        }
        callBack.upCountView()
    }

    @SuppressLint("NotifyDataSetChanged")
    fun selectAll(selectAll: Boolean) {
        if (selectAll) {
            getItems().forEach {
                if (!it.isOnBookShelf) {
                    selected.add(it)
                }
            }
        } else {
            selected.clear()
        }
        notifyDataSetChanged()
        callBack.upCountView()
    }

    fun revertSelection() {
        getItems().forEach {
            if (!it.isOnBookShelf) {
                if (selected.contains(it)) {
                    selected.remove(it)
                } else {
                    selected.add(it)
                }
            }
        }
        notifyItemRangeChanged(0, itemCount, true)
        callBack.upCountView()
    }

    fun removeSelection() {
        for (i in getItems().lastIndex downTo 0) {
            if (getItem(i) in selected) {
                removeItem(i)
            }
        }
    }

    interface CallBack {
        fun nextDoc(fileDoc: FileDoc)
        fun upCountView()
        fun startRead(fileDoc: FileDoc)
    }

}
