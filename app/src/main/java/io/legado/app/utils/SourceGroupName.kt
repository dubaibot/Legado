package io.legado.app.utils

import io.legado.app.constant.AppPattern
/**
 * 源分类（分组）名称的显示清洗。
 *
 * 书源 / 订阅源导入后 bookSourceGroup / sourceGroup 里经常混有装饰符号或无意义内容，
 * 例如「★精品★」「【精品】」「精品、」「1」「--」「✅ 优选 ✅」，直接显示会让分类栏很杂乱。
 * 这里统一去掉标点、符号与空白，并过滤纯数字、单字母等没有区分意义的名称。
 */
object SourceGroupName {

    private val symbolRegex = Regex("""[\p{P}\p{S}\s]+""")
    private val digitsOnlyRegex = Regex("""\d+""")
    private val lettersOnlyRegex = Regex("""[A-Za-z]+""")

    /**
     * 返回适合显示与筛选的分类名；无意义时返回 null。
     * 「未分组」是特殊分组，原样保留。
     */
    fun clean(raw: String?): String? {
        val text = raw?.trim()?.removePrefix("\uFEFF")?.trim().orEmpty()
        if (text.isEmpty()) return null
        if (text == "未分组") return text
        val name = symbolRegex.replace(text, "")
        if (name.isEmpty()) return null
        if (digitsOnlyRegex.matches(name)) return null
        if (lettersOnlyRegex.matches(name) && name.length <= 1) return null
        return name
    }

    /** 批量清洗并去重，保持原有顺序 */
    fun cleanAll(groups: Collection<String>): List<String> =
        groups.mapNotNull { clean(it) }.distinct()

    /** 源的分组字段拆分 + 清洗，供分类栏匹配使用 */
    fun parse(raw: String?): List<String> =
        raw?.splitNotBlank(AppPattern.splitGroupRegex).orEmpty()
            .mapNotNull { clean(it) }
            .distinct()
}
