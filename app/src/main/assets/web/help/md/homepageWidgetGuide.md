# 首页组件说明文档（契约规范）

> 分支：`origin/261223-feat-homepage-rm-drama` · 基线 `88014b4fb` · 规范版本 `v2`（含 A 方案增量 I17 / I18）
>
> 本文件由编辑器「更多 → 说明文档」直接打开，对应 `app/src/main/assets/web/help/md/homepageWidgetGuide.md`。
> **本文件不只是用法说明，而是首页组件系统的契约**：凡标注「必须 / 禁止 / 唯一」的条款，均为功能实现的约束条件；修改运行时、Bridge、存储或编辑器前须先核对本文，不得让实现与契约漂移。
>
> 配套审查与落地清单见 `fix/homepage-widget-spec-enforcement.md`。

---

## 0. 一句话原理与总约束

首页「我的书架 / 快捷入口 / 推荐榜单」三个组件，除原生 Compose 样式外，可由用户编写的 **HTML + CSS + JS** 在受限本地 WebView 沙箱渲染。

> **总约束（C0）：原生拥有数据与能力，模板只拥有表现与意图。**
> 模板拿到的永远是只读数据快照；模板不能访问网络、文件、其它 JS 接口，也不能直接执行页面跳转。一切跨出沙箱的动作都必须通过 `window.__HP` 向原生发出**意图**，由原生校验后决定是否执行。
> 未编写自定义代码时，组件自动使用原生 Compose 样式；自定义渲染失败时自动回退原生，不允许白屏。

---

## 1. 分层架构与职责边界（禁止越层）

| 层 | 唯一负责者 | 必须 | 禁止 |
|---|---|---|---|
| **L0 数据层** | `HomepageWidgetContextBuilder.kt` | 组装只读 JSON 快照；所有屏幕尺寸、颜色、书籍字段在此统一格式化 | 读取模板文件、执行模板 JS、包含 `iconUri` 以外的私有凭证 |
| **L1 存储层** | `HomepageWidgetStore.kt` | 唯一落盘口；ID 白名单、体积校验、原子写、历史快照、版本迁移 | 由编辑器或导入器直接写 `filesDir` |
| **L2 运行时层** | `assets/web/homepage-widget/runtime.html` + `CustomWidgetView.kt` | 独占 `#hp-root`、`#hp-user-css`、`window.__HP`、`window.Android`；负责高度测量、事件分发、错误上报、Bridge 校验 | 反查模板 DOM 抢手势、替模板决定布局或翻页、直接打开 `content://` |
| **L3 模板层** | `index.html` / `style.css` / `app.js` | 在 `#hp-root` 内构建 DOM、绑定事件、订阅 `data` / `theme` / `error` | 覆盖运行时保留标识、外链资源、 `fetch` / `XHR` / `WebSocket`、`window.location.href`、`localStorage` |
| **L4 编辑器层** | `HomepageWidgetEditorDialog.kt` + `HomepageWidgetImportExport.kt` | 维护草稿与落盘分离；保存、导入、预设、历史、恢复默认均须**经 L1 提交** | 绕过 `HomepageWidgetStore.saveFiles()` 写文件；让预览改动直接生效到首页 |

**L2 保留标识（模板不得重定义或占用）**：`window.__HP`、`window.__HP_update`、`window.__HP_apply`、`window.__HP_REPORT_ERROR__`、`window.__HP_BOOT__`、`window.Android`、`#hp-root`、`#hp-user-css`。运行时不保证模板违反后的行为，且校验器应拒绝包含这些定义的导入代码。

---

## 2. 文件与存储契约

### 2.1 落盘布局

```
filesDir/homepage_widgets/<widgetId>/
├── index.html     # HTML 标签页内容，注入 #hp-root
├── style.css      # CSS 标签页内容，注入 #hp-user-css
├── app.js         # JS 标签页内容，作为内联 <script> 执行
├── meta.json      # schemaVersion / id / title / columns / params / updatedAt / sourcePresetId
└── history/<timestamp>-<seq>/   # 最近 5 次保存快照，含上述四文件
```

- `<widgetId>` **必须且只能**是 `shelf`、`quick`、`recommend`。`meta.id` **必须**与目录名一致，导入或读取时强制对齐，不得信任包内 `meta.id`。
- 显示开关与顺序另存于 `SharedPreferences("homepage_widgets")` 的 `widgets` 键（`[{id, visible}]`）；旧版 `homepage_widget_template_<id>` 经 `homepage_widget_migrated_<id>` 标记一次性迁移，迁移后不再回读。

### 2.2 `meta.json`（`schemaVersion = 1`）

| 字段 | 类型 | 约束 |
|---|---|---|
| `schemaVersion` | int | 读取时 `coerceAtLeast(1)`，保存时固定写 `1` |
| `id` | string | 强制写为所在目录的 `<widgetId>` |
| `title` | string? | 旧 `data-title` 迁移来源；可为 null |
| `columns` | int? | 旧 `data-columns` 迁移来源；读取时钳制 `1..6`，可为 null |
| `params` | Map<String,String> | 用户自定义参数，透传到 `ctx.widget.params` |
| `updatedAt` | long | 每次 `saveFiles` 写当前毫秒时间戳 |
| `sourcePresetId` | string? | 最近一次套用的预设 id |

**元数据所有权规则（必须）**：导入 HTML 不得覆盖已有 `meta`；导入 ZIP 仅当包内含合法 `meta.json` 时才可替换 `title/columns/params`，且 `id` 仍强制对齐；套用预设可更新 `sourcePresetId` 但不静默清空用户参数；回滚恢复快照的 `title/columns`；恢复默认清空目录与参数。任何路径下 `persist()` 都**禁止**用打开编辑器时的旧 `meta` 覆盖当次提交的 `files.meta`。

### 2.3 体积与原子性

| 约束 | 值 |
|---|---|
| 单文件（html / css / js）UTF-8 字节 | ≤ 512KB |
| 三文件合计 | ≤ 1MB |
| 导入单文件或 ZIP 原始体积 | ≤ 2MB |
| ZIP 解压后总计 | ≤ 2MB |
| 历史快照保留 | 最近 5 份 |

写入**必须**经 `atomicWrite`：写 `.tmp` → `fd.sync()` → `ATOMIC_MOVE` 替换；读取单文件超过 512KB 视为空，不加载。历史快照仅在「前一版本存在自定义代码」且「内容确实发生变化」时生成，避免重复导入同一预设把有效版本挤出 5 份窗口。

---

## 3. 数据契约：`__HP.getContext()`

在 JS 中调用 `__HP.getContext()` 获取快照；`__HP.on("data", render)` 收到**同一结构**的新快照。

> **只读约束（C3）**：`getContext()` 与事件 payload 均为深拷贝；修改返回值不会影响原生数据，也不能写回书架、快捷入口或推荐榜单。

### 3.1 顶层字段

| 字段 | 类型 | 说明 |
|---|---|---|
| `widgetId` | string | 当前组件 id：`shelf` / `quick` / `recommend` |
| `widget` | object | `{ id, title?, columns?, params }`，来自 `meta.json` |
| `theme` | object | 当前主题色，见 3.2 |
| `layout` | object | 屏幕尺寸与字体缩放，见 3.2 |
| `shelf` | Book[] | 书架书籍；空时可读 `recentBooks` |
| `recentBooks` | Book[] | 最近阅读书籍 |
| `quick` | QuickSource[] | 已勾选的快捷入口源 |
| `recommend` | object | 推荐榜单，见 3.4 |

### 3.2 `widget` / `theme` / `layout`

```json
{
  "widget": { "id": "shelf", "title": "我的书架", "columns": 3, "params": {} },
  "theme": {
    "isNight": false,
    "primary": "#6750A4", "onPrimary": "#FFFFFF",
    "background": "#FEF7FF", "surface": "#F3EDF7",
    "onSurface": "#1D1B20", "onSurfaceVariant": "#49454F",
    "surfaceVariant": "#E7E0EC"
  },
  "layout": { "widthDp": 360, "screenWidthDp": 360, "fontScale": 1.0, "isLandscape": false }
}
```

颜色统一为 `#RRGGBB` 六位十六进制。`layout.widthDp` 是组件容器可用宽度，模板布局**必须**基于此自适应，不得写死像素宽度。

### 3.3 Book 对象

| 字段 | 类型 | 说明 |
|---|---|---|
| `name` | string | 书名（扩展卡片时与 `title` 相同） |
| `author` | string | 作者（扩展卡片时为空） |
| `coverUrl` | string | 封面地址，可能为空或失效；本地 `file://` / `content://` / 绝对路径会由原生确定性代理为同域 URL，模板按普通图片地址使用 |
| `bookUrl` | string | 书籍唯一标识（扩展卡片时为卡片 url） |
| `origin` | string | 来源标识（扩展卡片时为 `sourceKey`） |
| `sourceName` / `categoryName` | string | 来源显示名 / 分类名；普通书来自推荐卡片，其余为空 |
| `rank` | number? | 仅 `recommend.books` 中出现，从 1 开始 |
| `extra` | boolean | 是否为非书籍扩展卡片 |
| `title` / `subtitle` / `url` / `sourceKey` / `type` | string? | 仅扩展卡片有值 |

**封面兜底约束（C3.1）**：`coverUrl` 可为空、可裂图；模板**必须**提供首字占位块或 `<img onerror>` 兜底，不得假设图片一定加载成功。

**本地资源约束（C3.2）**：`coverUrl` 与 `quick[].iconUri` 中的本地资源（`file://`、`content://`、绝对路径）会被原生 `HomepageWidgetResourceRegistry` 以 `sha256(uri).take(16)` 确定性映射为 `https://appassets.androidplatform.net/homepage-widget/res/<hash>.<ext>` 同域地址；同一 URI 在任意重组、旋转屏幕后都得到同一字符串，`http://`、`https://`、`data:` 原样输出。模板**只需按普通字段使用**，不得自行拼接代理地址；原生 `openBook` 回传前会自动还原为原始 URI。代理只读 `filesDir` / `cacheDir` 内文件与 `content://`（单文件上限 5MB、响应 `Cache-Control: no-store`），未注册 hash 或越界路径一律 404。

### 3.4 `quick` 与 `recommend`

```json
{
  "quick": [
    { "type": "book", "key": "src-1", "name": "精选书源", "iconUri": null },
    { "type": "rss", "key": "rss-1", "name": "每日订阅", "iconUri": "file:///..." },
    { "type": "py", "key": "mydouyin", "name": "我的短剧", "iconUri": null }
  ],
  "recommend": {
    "selections": [{ "title": "热门", "sourceName": "某书源", "isExtra": false }],
    "active": "热门",
    "books": [
      { "rank": 1, "name": "活着", "author": "余华", "coverUrl": "", "bookUrl": "...",
        "origin": "...", "sourceName": "...", "categoryName": "...", "extra": false }
    ]
  }
}
```

- `quick[].type` **只可能**是 `book` / `rss` / `py`，`key` 非空；`iconUri` 为用户长按设置的持久化本地图标路径（可为 null），**必须**透出给自定义快捷入口组件，与原生入口保持一致；本地路径经 C3.2 同域代理后输出，模板按普通 `<img src>` 使用即可。
- `recommend.books` 已包含当前选中榜单的全部条目，普通书籍与扩展卡片**混在同一数组**，以 `extra === true` 区分；扩展卡片可额外读 `subtitle`、`type`、`url`、`sourceKey`。
- `recommend.selections` 是对象数组，不是字符串数组。

### 3.5 不存在于真实实现的旧草案字段（禁止使用）

| 旧草案写法 | 实际契约 |
|---|---|
| `theme.dark` | `theme.isNight` |
| `layout.insets` | 无（高度由运行时回传） |
| `recommend.extraCards` | 混在 `recommend.books`，`extra: true` |
| `recommend.selections: string[]` | `Array<{ title, sourceName, isExtra }>` |
| `__HP.navigate(url)` | `__HP.openLink(url)` |
| `__HP.on("ready", cb)` | 仅支持 `data` / `theme` / `error` |

### 3.6 上下文快照时机（约束）

首页渲染时，上下文随数据变化实时推送；**编辑器打开期间**，`contextJson` 在打开瞬间采集一次并传入预览，用于稳定预览，不随后台阅读或榜单刷新变化。模板不得依赖编辑器内预览的实时数据更新；需验证真实数据请保存后回首页查看。

---

## 4. Bridge / API 契约

### 4.1 模板可调用 API（`window.__HP`，白名单）

| API | 语义 | 原生侧强校验 |
|---|---|---|
| `getContext()` | 返回当前快照深拷贝 | 无副作用 |
| `on(event, fn)` | 订阅 `data` / `theme` / `error`，返回取消订阅函数 | 非法事件或回调返回空函数 |
| `setHeight(px)` | 主动回传高度 | 运行时先钳制 `0..20000`，原生再钳制 `80..4000` dp；变化 ≤1px 忽略 |
| `openBook(book)` | 打开书籍详情 | JSON ≤4096 字符；`name` ≤200 且 `bookUrl` ≤2048，两者不可同时为空；其它字段按上限截断 |
| `openSource(type, key)` | 打开快捷入口对应源 | `type ∈ {book, rss, py}`；`key` 非空且 ≤2048 |
| `openShelf()` | 进入书架页 | 无参 |
| `openHistory()` | 进入阅读记录页 | 无参 |
| `refresh()` | 触发推荐榜单刷新 | 1.5 秒节流（按 `uptimeMillis`） |
| `toast(msg)` | 轻提示 | 非空，截断 200 字 |
| `openLink(url)` | 打开外部链接 | 仅 `http` / `https`，≤2048 字符；`<a href>` 点击自动转入此 API |
| `setBackInterceptor(enabled)` | 注册 / 注销返回键拦截意图 | 仅接受布尔；原生 `@Volatile` 同步状态，单次消费后自动清零，需再次声明；`__HP_reload` / 组件销毁时自动注销 |
| `onBack(fn)` | 注册返回键回调（仅保留 1 个，重复注册覆盖），返回取消订阅函数 | 非函数回调返回空函数；必须与 `setBackInterceptor(true)` 配对，否则返回键被消费一次且无反馈 |

**返回键仲裁约束（I18）**：宿主在 `HomepageScreen` 层注册 `BackHandler`，仅当存在活跃组件且未打开搜索页 / 管理弹窗 / 书籍弹窗时启用；同一时刻只允许一个组件槽活跃（后注册者替换前者）。按键命中时原生先原子置 `false` 再异步调用 `window.__HP_dispatchBack()` 通知模板，模板若需继续拦截必须重新调用 `setBackInterceptor(true)`；`__HP_reload` 与 `DisposableEffect onDispose`、渲染进程退出、失败回退时均自动注销。模板可借此实现浮层 / 弹窗 / 看图态先关闭，**禁止**常驻注册不释放；手势与模板内部横滑仍由模板 DOM 自行处理，不做原生仲裁。

**Bridge 生命周期约束（C4）**：`HomepageWidgetBridge` 设置 `@Volatile destroyed`；`DisposableEffect` 卸载时先 `destroy()`，再 `stopLoading()` → `removeJavascriptInterface("Android")` → `webView.destroy()`。销毁后所有 `@JavascriptInterface` 立即返回，不得再向 Compose 回调或 `Handler` 投递消息。

### 4.2 事件契约

| 事件 | 触发时机 | payload |
|---|---|---|
| `data` | 每次 `window.__HP_update(next)` | 新上下文深拷贝 |
| `theme` | 每次 `window.__HP_update(next)`（与 `data` 同帧） | `next.theme` |
| `error` | `window.onerror`、未捕获 Promise 异常、监听器抛错 | `{ message, stack }` |

`error` 事件**必须**同时调用 `bridge.log("error", <message + stack 首帧>)`，以便预览错误条定位；首页渲染中 error 日志触发原生错误回调并回退原生，预览中不触发回退，仅展示错误条。运行时不应把监听器的异常吞掉导致后续监听器不执行。

**热更新监听器约束**：每次 `__HP_reload` 执行新 JS 前，运行时清空模板通过 `on()` 注册的 `data` / `theme` / `error` 监听器，避免重复订阅累积；模板重新执行时应重新订阅，运行时自身的 `window.onerror`、`ResizeObserver` 与 Bridge 只注册一次。

### 4.3 高度契约（唯一来源）

高度**只能**由运行时测量回传：`ResizeObserver` + 100ms 防抖，取 `#hp-root` 的 `getBoundingClientRect().height` / `scrollHeight` / `offsetHeight` 最大值，向上取整后经 Bridge 钳制到 `80..4000` dp。模板**禁止**在根容器写 `height: 100vh`、`overflow-y: auto` 或固定高度，避免与首页外层滚动冲突形成双层滚动或底部裁切。

---

## 5. 运行时生命周期与失败回退

```
NATIVE ──(有自定义文件且 revision 变更)──> CUSTOM_LOADING
CUSTOM_LOADING ──(onPageFinished)──> CUSTOM_READY ──(evaluateJavascript __HP_update)──> CUSTOM_LIVE
CUSTOM_LIVE ──(error 日志 / onRenderProcessGone)──> NATIVE（仅首页；预览留在错误态）
CUSTOM_LIVE ──(revision 变更 / 组件卸载)──> dispose(): destroy bridge + destroy WebView
```

- `HomepageWidgetSlot` 是首页唯一分流点：`files.hasCustomFiles && !renderFailed` 才渲染 `CustomWidgetView`，否则渲染 `nativeContent()`；`fallbackOnError = true`。
- `CustomWidgetView` 的 WebView 与 `HomepageWidgetBridge` **只**随 `(widgetId, revision)` 重建；数据变化走 `__HP_update`，代码热更新走 `__HP_apply` / `__HP_reload`，**禁止**通过递增 `revision` 来更新代码。
- `loadDataWithBaseURL("https://appassets.androidplatform.net/", ...)`；WebView 关闭 `domStorage`、`fileAccess`、`contentAccess`、`universalAccessFromFileURLs`、多窗口与定位，且 `shouldOverrideUrlLoading` 一律返回 `true`（拦截所有外链）。
- 所有注入脚本的 JSON **必须**转义 `</`、U+2028、U+2029，防止提前闭合 `<script>` 或破坏 JS 语法；`build()` 与 `evaluateJavascript("window.__HP_update(...)")` 两处均须转义。

---

## 6. 编辑器行为契约

### 6.1 入口与基本交互

首页右上角三点菜单 → **编辑首页组件** → 勾选显示 / 长按拖动排序 / 点编辑图标进入全屏编辑器。

编辑器顶栏顺序固定为：**预览（眼睛）→ 保存（软盘）→ 更多（⋮）**。
- HTML / CSS / JS 三标签页，使用 Compose 原生文本框（**不是** CodeMirror，无 `editor.html` 依赖）。
- **预览默认关闭**，**修改不自动保存**，必须点顶栏「保存」才写入磁盘并应用到首页。
- 更多菜单：选择预设 / 导入 HTML / 导入压缩包 / 导出 HTML / 导出压缩包 / 历史记录 / 恢复默认 / 说明文档。

### 6.2 编辑器状态机（必须）

```
CLEAN ──(编辑代码)──> DIRTY ──(点保存)──> SAVING ──(成功)──> CLEAN
  ↑                     │                    │
  └────(保存成功)────────┘                    └──(失败)──> DIRTY + 错误提示
DIRTY ──(返回/关闭)──> 退出确认弹窗（保存 / 放弃 / 取消）
```

> **不变量（C6.1）**：`draft` 是唯一编辑事实来源；`persist(snapshot)` 只提交**入口快照**。保存成功后允许 `lastSaved = snapshot`，但**禁止**用 `snapshot` 回退已更新的 `draft` 或预览内容；若保存期间草稿已变化，须提示「已保存，但仍有未保存修改」。
>
> **不变量（C6.2）**：所有 `remember` / `mutableStateOf` **必须**无条件位于 Composable 顶层，不得写在 `if (showPresets)` / `if (showHistory)` 等条件分支内。
>
> **不变量（C6.3）**：预览 WebView 生命周期与 `LaunchedEffect(draft)` 解耦——代码变更只推热更新，**不得递增 `previewRevision` 重建 WebView**；且预览关闭时不得空转定时器。
>
> **不变量（C6.4）**：预设、导入、回滚、恢复默认、保存是互斥的原子事务；事务进行中禁用其它写操作，成功后同步 `draft`、`lastSaved`、`meta` 三者，并触发一次 `onWidgetChanged()`。

### 6.3 各操作语义

| 操作 | 是否立即落盘 | 对 `meta` 的影响 | 是否写历史 |
|---|---|---|---|
| 保存 | 是 | 以 `files.meta` 为准，强制 `id` | 是（内容有变时） |
| 导入 HTML | 是 | 保留原 `meta`，不覆盖 | 是 |
| 导入 ZIP | 是 | 仅合法 `meta.json` 可替换 `title/columns/params`，`id` 强制对齐 | 是 |
| 选择预设 | 是 | 更新 `sourcePresetId`，不清空用户参数 | 是（内容有变时） |
| 历史回滚 | 是（作为新版本） | 恢复快照的 `title/columns` | 是 |
| 恢复默认 | 删除目录 | 清空全部自定义与参数 | 否 |

**导出语义**：导出 HTML 为三段拼成的独立文件，可直接在浏览器打开（因无 Bridge，点击仅表现为普通 DOM 事件）；导出 ZIP 固定包含 `index.html`、`style.css`、`app.js`、`meta.json` 四文件，可再导入还原。

---

## 7. 导入与导出确定性规范

### 7.1 单文件 HTML

1. 用 Jsoup 解析；空内容或 UTF-8 > 2MB 拒绝。
2. `<style>` 按文档顺序合并为 `style.css`（含内联 `<style>`，忽略带 `src` 的外链）。
3. `<body>` 内容作为 `index.html`。
4. 所有内联 `<script>`（不带 `src`）按文档顺序合并为 `app.js`，**必须保持执行顺序**，不得只取最后一个；脚本中不得出现运行时保留标识。
5. 结果须通过 `HomepageWidgetStore.validateFiles()` 体积校验。

### 7.2 `.zip` 压缩包

1. 原始体积 ≤ 2MB，解压后总计 ≤ 2MB，单文件 ≤ 512KB。
2. 仅读取根目录或任意层级下文件名为 `index.html` / `style.css` / `app.js` / `meta.json` 的条目，其余忽略。
3. 路径把 `\` 归一为 `/`；含前导 `/`、`..`、`:` 或同名重复文件一律拒绝。
4. `meta.json` 解析失败时回退默认 meta，且 `id` 强制对齐当前 `widgetId`。
5. 结果须通过体积校验。

---

## 8. 安全边界与 CSP

运行时 `<meta http-equiv="Content-Security-Policy">` 固定为：

```
default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline';
img-src data: content: http: https:; font-src data:; connect-src 'none';
media-src 'none'; frame-src 'none'; object-src 'none'; base-uri 'none'; form-action 'none'
```

| 能力 | 状态 | 说明 |
|---|---|---|
| 内联 `<style>` / `style.css` | ✅ | 禁止外链 `<link rel="stylesheet">` |
| 内联 `<script>` / `app.js` | ✅ | 禁止外链 `<script src>` |
| `<img>` 加载 `http/https/data/content:` | ✅ | `http` 封面受 WebView 混合内容策略影响 |
| `@font-face` 外链字体 | ❌ | `font-src` 仅 `data:`，可 Base64 内联 |
| `fetch` / `XHR` / `WebSocket` | ❌ | `connect-src 'none'` |
| `<iframe>` / `<video>` / `<audio>` / `<object>` | ❌ | 全部禁止 |
| 表单提交 / 任意跳转 | ❌ | 外链走 `__HP.openLink(url)` |
| 本地存储 / Cookie | ❌ | `domStorageEnabled = false` |
| 本地图片经同域代理加载（I17） | ✅ | 仅 `/homepage-widget/res/<16位hash>.<ext>`；只读 `filesDir`/`cacheDir` 与 `content://`，单文件 ≤5MB，`no-store`；`http/https/data` 原样透传；CSP 不需放宽 |

JS 只挂载 `window.Android` 白名单 Bridge，**不暴露** `WebJsExtensions` 等反射接口。外部来源模板请先读源码再导入。

---

## 9. 底层不变量总表（实现与验收依据）

| 编号 | 约束 | 归属 | 违反后果 |
|---|---|---|---|
| **I1** | `widgetId ∈ {shelf, quick, recommend}`，`meta.id` 强制对齐目录名 | L1 | 越权读写其它组件目录 |
| **I2** | 单文件 ≤512KB、合计 ≤1MB、导入 ≤2MB、ZIP 解压 ≤2MB、路径无 `..` / `:` / 前导 `/` / 重复 | L1 / L4 | 存储膨胀或路径穿越 |
| **I3** | 四文件原子写；历史 ≤5 份；仅内容有变才快照 | L1 | 断电半写、历史被无效版本挤空 |
| **I4** | `meta` 所有权按 6.3 表；`persist()` 不得用旧 `meta` 覆盖提交的 `files.meta` | L1 / L4 | 导入/预设后 `title/columns/params` 失效 |
| **I5** | 上下文只读且深拷贝；`quick[]` 透出 `iconUri`；`recommend` 混排 + `extra` | L0 | 模板篡改数据、自定义快捷入口无图标 |
| **I6** | Bridge 参数白名单 + 长度上限 + 1.5s 刷新节流 + `destroyed` 后静默 | L2 | 越权跳转、ANR、Activity 泄漏 |
| **I7** | 高度唯一来源为 Runtime 测量，原生钳制 `80..4000` dp | L2 / L3 | 双层滚动、底部裁切 |
| **I8** | `on` 仅 `data/theme/error`；`__HP_update` 同帧发 `data` 与 `theme`；错误必上报 | L2 | 刷新不更新、错误静默 |
| **I9** | 首页 `fallbackOnError = true`；预览 `false`；`onRenderProcessGone` 必回退 | L2 / L4 | 首页白屏 |
| **I10** | 注入 JSON 转义 `</`、U+2028、U+2029（build 与 `__HP_update` 两处） | L2 | 脚本提前闭合 / 语法错误 |
| **I11** | 所有 `remember` 位于 Composable 顶层 | L4 | 打开弹窗后 slot table 错位 |
| **I12** | 预览代码变更走热更新，禁止 `revision++` 重建 WebView；预览关闭不空转 | L4 | 每敲字白屏、渲染进程退出 |
| **I13** | `persist()` 只提交入口快照，成功后不得回退更新的 `draft` | L4 | 保存吞掉新输入、提示与实际不符 |
| **I14** | `DIRTY` 状态退出必须确认；导入多 `<script>` 保持顺序 | L4 | 误丢草稿、导入代码静默缺失 |
| **I15** | CSP 封闭 + 保留标识不可覆盖 + 禁止外链与网络 | L2 / L3 / L4 | 模板逃逸沙箱 |
| **I16** | 文档与实现同源：改编辑器、运行时或契约必须同步更新本文 | 全部 | 用户照文档操作失败 |
| **I17** | 本地 `file://`/`content://`/绝对路径资源经确定性 hash 代理为同域 URL；`file://` 限制在 `filesDir`/`cacheDir`；`content://` 限 5MB；`openBook` 回传前还原；`contextJson` 不因重组抖动 | L0 / L2 | 封面与图标裂图、任意文件读取、`__HP_update` 风暴、详情页裂图 |
| **I18** | 返回键仲裁为同步状态 + 异步通知 + 单次消费 + 单槽活跃；搜索页/弹窗/预览态让位；`__HP_reload` 与 dispose 自动注销；手势不做原生仲裁 | L2 / L4 | 返回键被永久劫持、退不出搜索页、模板弹窗关不掉 |

---

## 10. 从零写第一个组件（最小可运行示例）

三段分别粘进 HTML / CSS / JS 标签页，点顶栏「保存」生效；实现「极简文字书架」。

**index.html**
```html
<section class="mini-shelf" id="root">
  <h2><span data-act="shelf">我的书架</span> <button type="button" data-act="history">记录 ›</button></h2>
  <ul id="list"></ul>
</section>
```

**style.css**
```css
.mini-shelf { padding: 12px 16px; background: var(--hp-bg, #faf8f4);
  color: var(--hp-text, #2b2b2b); font-family: "Songti SC", Georgia, serif; }
.mini-shelf h2 { display: flex; justify-content: space-between; align-items: center;
  font-size: 16px; margin: 0 0 10px; }
.mini-shelf h2 span { cursor: pointer; }
.mini-shelf button { border: 0; background: none; color: var(--hp-primary, #8a6d3b);
  font-size: 12px; cursor: pointer; }
.mini-shelf li { padding: 10px 0; border-top: 1px solid var(--hp-line, #e7e1d5);
  display: flex; justify-content: space-between; cursor: pointer; }
.mini-shelf li:active { opacity: .7; }
.mini-shelf small { color: var(--hp-muted, #999); }
```

**app.js**
```js
(function () {
  function esc(s) {
    return String(s == null ? "" : s).replace(/[&<>"']/g, function (c) {
      return { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c];
    });
  }
  function applyTheme(t) {
    var s = document.documentElement.style;
    s.setProperty("--hp-bg", t.isNight ? "#1b1b1f" : "#faf8f4");
    s.setProperty("--hp-text", t.isNight ? "#eee" : "#2b2b2b");
    s.setProperty("--hp-muted", t.isNight ? "#aaa" : "#999");
    s.setProperty("--hp-line", t.isNight ? "#333" : "#e7e1d5");
    s.setProperty("--hp-primary", t.primary || "#8a6d3b");
  }
  var books = [];
  function render(ctx) {
    applyTheme(ctx.theme || {});
    books = (ctx.shelf && ctx.shelf.length) ? ctx.shelf : (ctx.recentBooks || []);
    var list = document.getElementById("list");
    if (!list) return;
    list.innerHTML = books.length
      ? books.map(function (b, i) {
          return '<li data-index="' + i + '"><span>' + esc(b.name) +
            '</span><small>' + esc(b.author || "") + "</small></li>";
        }).join("")
      : "<li>书架还是空的</li>";
  }
  function boot() {
    render(__HP.getContext());
    var root = document.getElementById("root");
    if (root) root.addEventListener("click", function (e) {
      var li = e.target.closest("li[data-index]");
      if (li) __HP.openBook(books[Number(li.getAttribute("data-index"))]);
      if (e.target.closest("[data-act='history']")) __HP.openHistory();
      if (e.target.closest("[data-act='shelf']")) __HP.openShelf();
    });
  }
  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", boot);
  } else {
    boot();
  }
  __HP.on("data", render);
  __HP.on("theme", applyTheme);
})();
```

### 模板自检清单（保存前逐条核对）

1. [ ] 用 `esc()` 转义所有动态文本，不把整段 JSON 塞进 HTML 属性。
2. [ ] 首次渲染 + `__HP.on("data", render)` 都写了，刷新数据会更新。
3. [ ] 订阅了 `theme` 或用 `theme.isNight` 适配日夜，颜色跟随 `theme.primary`。
4. [ ] `coverUrl` 有首字占位或 `<img onerror>` 兜底。
5. [ ] 根容器无 `height: 100vh`、`overflow-y: auto`、固定像素高度。
6. [ ] 布局基于 `layout.widthDp` 自适应，不写死宽度。
7. [ ] 未覆盖 `window.__HP` / `window.Android` / `#hp-root` / `#hp-user-css`。
8. [ ] 无外链资源、`fetch`、`localStorage`、`window.location.href`。
9. [ ] 无常驻 `setInterval` 或无限 `requestAnimationFrame`。
10. [ ] 事件委托绑定在容器内，跳转只调 `__HP.openBook / openSource / openShelf / openHistory / openLink`。
11. [ ] 若使用返回键关闭浮层 / 弹窗，必须配对 `__HP.setBackInterceptor(true)` 与 `__HP.onBack(fn)`，每次关闭后按需重新声明；不常驻注册。

---

## 11. 内置预设与常见问题

### 11.1 内置预设

`assets/web/homepage-widget/presets.json` 声明 3 套预设，源码位于 `presets/<id>/` 三文件：

| 预设 id | 适用组件 | 效果 |
|---|---|---|
| `shelf-cards` | `shelf` | 圆角封面网格，点击打开书籍，列数跟随 `widget.columns`（默认 3） |
| `quick-circles` | `quick` | 圆形快捷入口网格，列数跟随 `widget.columns`（默认 5） |
| `recommend-list` | `recommend` | 带排名角标的推荐列表，兼容普通书籍与扩展卡片 |

内置预设的标准写法：`document.documentElement.style.setProperty("--hp-...", ...)` 同步主题、事件委托、同时订阅 `data` 与 `theme`。可套用后作为改造起点。

| 目标风格 | 推荐手段 |
|---|---|
| 影院 / 海报廊 | 深色渐变 + `scroll-snap-type: x mandatory` + 底部渐变遮罩 |
| 赛博终端 | 等宽字体 + 扫描线 `repeating-linear-gradient` + 霓虹 `box-shadow` |
| 纸质杂志 | 米色宣纸底 + 衬线字体 + 细线分栏 + 不对称 CSS Grid |
| 瀑布流 | CSS `columns: 2` 或 `grid-auto-rows` + `break-inside: avoid` |

### 11.2 诊断表

| 现象 | 按契约排查 |
|---|---|
| 保存后没变化 | 是否点了顶栏「保存」；组件是否在「编辑首页组件」中被勾选显示；是否命中体积上限 |
| 预览空白 / 提示脚本错误 | 看底部红色错误条与 `__HP.on("error")` 的 `stack`；检查是否覆盖保留标识或注入被 CSP 拦截 |
| 首页组件变回原生样式 | 触发了 I9 失败回退（脚本 error 日志或渲染进程退出），按错误日志修复后重新保存 |
| 高度不对 / 底部裁切 | 检查根容器是否写了固定高度或 `overflow`；确认未绕过 4.3 高度契约 |
| 双层滚动条 | 根容器写了 `height: 100vh` 或 `overflow-y: auto`，删除后由首页外层统一滚动 |
| 封面裂图 | `coverUrl` 为空或失效，补首字占位或 `onerror` 兜底 |
| 导入后代码少了 | 检查是否含多个 `<script>` / `<style>`；应依 7.1 全量按序合并 |
| 导入后 `title/columns/params` 失效 | 检查是否违反 I4 元数据所有权 |
| 快捷入口读不到自定义图标 | 检查 `quick[].iconUri` 是否按 I5 透出，以及本地路径是否被代理为同域 URL（I17） |
| 本地封面 / 图标裂图 | 确认只使用 `file://` / `content://` / 绝对路径或普通 URL，不要手工拼代理地址；检查原生 `openBook` 是否还原 `coverUrl`（I17） |
| 返回键退不出 / 模板浮层关不掉 | 检查 `setBackInterceptor(true)` 与 `onBack(fn)` 是否配对、是否常驻注册；`__HP_reload` 后需重新声明意图（I18） |
| 代码写乱想重来 | 「历史记录」回滚最近 5 次；「恢复默认」退回原生组件 |
