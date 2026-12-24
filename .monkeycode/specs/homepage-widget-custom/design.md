# 首页组件自定义开发设计方案

Updated: 2026-12-24

参考文档：《首页组件自定义开发指南》（https://ae58ac68819463369.app.workbuddy.host/ ，2026-12-24 获取）。本方案把首页「编辑首页组件」从固定 HTML 属性模板升级为可编程组件运行时，并给出与当前仓库代码对应的原生接入、存储、安全、编辑器和分阶段落地设计。

## 1. 现状与改造点

当前实现链路集中在一个统一配置与三个原生组件：

- `HomepageWidgetStore` 使用 SharedPreferences `homepage_widgets` 保存顺序和显隐，`homepage_widget_template_<id>` 保存模板文本，`parseStyle` 仅解析 `data-title` 和 `data-columns`。
- `HomepageScreen.HomepageHomeContent` 遍历组件配置，按 `shelf/quick/recommend` 分派到 `HistoryAndShelfCard`、`HomepageQuickEntries`、`HomepageHotRecommendSection`。
- `HomepageWidgetEditDialog` 负责显隐与拖动排序，其内嵌 `HomepageWidgetTemplateDialog` 仅提供单个 `OutlinedTextField` 编辑 HTML。
- 首页数据来源为 `HomepageUiState.shelfBooks`、`HomepageUiState.recentBooks`、`HomepageQuickSourceStore.load()`、`SearchHotViewModel` 的 `selections/activeSelection/cards/extraCards`。
- 现有 Web 代码编辑器基础设施为 `ui/widget/dialog/WebCodeDialog.kt`、`CodeEditorWebViewPool.kt` 与 `assets/web/code-editor/editor.html`；依赖中已有 `androidx.webkit`、`jsoup`。

改造后每个组件有两种渲染模式：

- 组件目录没有有效自定义文件时，走现有 Compose 原生渲染。
- 组件存在自定义文件时，通过 `HomepageWidgetRuntime` 在独立 WebView 中渲染，应用提供数据快照、主题和受控动作。

## 2. 总体架构

```mermaid
graph TD
    A["HomepageScreen"] --> B["HomepageWidgetStore"]
    B --> C["filesDir/homepage_widgets/:widgetId"]
    A --> D["HomepageWidgetContextBuilder"]
    D --> E["HomepageWidgetSlot"]
    E --> F["CustomWidgetView (WebView)"]
    F --> G["runtime.html + 用户 HTML/CSS/JS"]
    F --> H["HomepageWidgetBridge"]
    H --> I["首页回调 / SearchHotViewModel / Toast / 系统浏览器"]
    A --> J["HomepageWidgetEditorDialog"]
    J --> K["WebCodeDialog 多文件协议"]
    J --> L["HomepageWidgetPreview"]
    K --> M["assets/web/code-editor"]
```

主要新增与改动模块：

| 模块 | 职责 |
| --- | --- |
| `HomepageWidgetStore` | 保留顺序显隐配置，新增文件目录、元数据、历史快照、导入导出、预设和旧配置迁移 |
| `HomepageWidgetContextBuilder` | 将首页状态、推荐状态、快捷源、主题和布局装配为稳定 JSON 上下文 |
| `HomepageWidgetSlot` | 判断走原生回退还是自定义 WebView，管理高度、刷新和销毁 |
| `CustomWidgetView` | 管理单个沙箱 WebView、生命周期、桥接注册和高度回调 |
| `HomepageWidgetBridge` | 实现 `Android` JS 接口，校验参数并分发动作到主线程 |
| `HomepageWidgetHtmlBuilder` | 将运行时模板、用户三文件和初始上下文合成为可加载 HTML |
| `HomepageWidgetEditorDialog` | 三标签编辑、预览、保存、恢复默认、导入导出、预设和历史回滚 |
| `assets/web/homepage-widget/runtime.html` | 定义 `window.__HP` API、错误捕获、ResizeObserver、主题和样式注入 |

## 3. 存储设计

### 3.1 目录结构

```text
filesDir/homepage_widgets/<widgetId>/
  index.html
  style.css
  app.js
  meta.json
  history/<timestamp>-<seq>/
    index.html
    style.css
    app.js
```

`widgetId` 仅允许 `shelf`、`quick`、`recommend`，由白名单映射到目录名，禁止从用户输入拼接路径。

`meta.json` 推荐结构：

```json
{
  "schemaVersion": 1,
  "id": "shelf",
  "title": "我的书架",
  "columns": 3,
  "params": {},
  "updatedAt": 1798099200000,
  "sourcePresetId": "bookshelf-cards"
}
```

- `title`、`columns` 承接旧模板迁移参数，并作为原生回退和上下文 `widget` 字段的输入。
- `params` 预留预设参数；运行时上下文通过 `widget.params` 传给用户代码。
- 自定义文件是否存在由实际文件内容判断，避免元数据与实际状态不一致。

### 3.2 写入与恢复

- 所有保存通过 `File.createTempFile` 或同目录 `.tmp` 文件写入，`File.renameTo` 原子替换；三个文件按 html、css、js、meta 顺序提交，读取时接受部分文件存在，缺失文件按空字符串补齐。
- 保存前检查单文件不超过 512 KB，合计不超过 1 MB，超限直接拒绝并提示。
- 每次保存将上一版三文件复制到 `history/<timestamp>/`，或保存新版本后写入历史，保留最近 5 条，按目录名排序删除最旧目录。
- 回滚时先读取目标快照三文件并校验存在，恢复前将当前内容写入一条新快照，随后原子替换当前文件。
- `meta.json` 解析失败时回退默认元数据，已存在的自定义文件继续保留；页面脚本异常由运行时回退原生渲染。

### 3.3 旧数据迁移

`HomepageWidgetStore` 首次访问某组件时执行迁移：

1. 读取旧 SharedPreferences `homepage_widget_template_<id>`。
2. 用现有 `parseStyle` 得到 `title` 和 `columns`。
3. 若组件目录尚未存在且旧模板非空，创建目录并写入 `meta.json`，带上迁移得到的 `title/columns`；不把旧 HTML 当作可执行模板，避免旧属性文本触发无效渲染。
4. 迁移完成后保持旧 key 不变，保证回退版本可读；新的 `saveTemplate` 写入自定义目录，同时更新旧 key 为空或迁移标记，避免重复迁移覆盖用户新内容。
5. `HomepageWidgetTemplateDialog` 的旧保存入口保留兼容签名，内部转发到新存储的保存逻辑。

## 4. 数据契约

### 4.1 上下文 JSON

`HomepageWidgetContextBuilder` 输出以下结构，字段命名与指南一致，补充字段使用可选节点：

```json
{
  "widgetId": "shelf",
  "widget": { "id": "shelf", "title": "我的书架", "columns": 3, "params": {} },
  "theme": {
    "isNight": false,
    "primary": "#6750A4",
    "onPrimary": "#FFFFFF",
    "background": "#FEF7FF",
    "surface": "#FEF7FF",
    "onSurface": "#1D1B20",
    "onSurfaceVariant": "#49454F",
    "surfaceVariant": "#E7E0EC"
  },
  "layout": {
    "widthDp": 360,
    "screenWidthDp": 411,
    "fontScale": 1.0,
    "isLandscape": false
  },
  "shelf": [
    { "name": "书名", "author": "作者", "coverUrl": "https://...", "bookUrl": "...", "origin": "sourceUrl" }
  ],
  "recentBooks": [],
  "quick": [
    { "type": "book", "key": "sourceUrl", "name": "来源名称" }
  ],
  "recommend": {
    "selections": [
      { "title": "榜单名", "sourceName": "来源名", "isExtra": false }
    ],
    "active": "当前榜单名",
    "books": [
      {
        "rank": 1,
        "name": "书名",
        "author": "作者",
        "coverUrl": "https://...",
        "bookUrl": "...",
        "origin": "sourceUrl",
        "sourceName": "来源名",
        "categoryName": "分类名",
        "extra": false
      },
      {
        "rank": 1,
        "name": "扩展卡片标题",
        "subtitle": "副标题",
        "coverUrl": "",
        "bookUrl": "跳转地址",
        "origin": "sourceKey",
        "url": "跳转地址",
        "sourceKey": "sourceKey",
        "extra": true
      }
    ]
  }
}
```

### 4.2 字段映射

- `shelf` 来自 `HomepageUiState.shelfBooks`，`recentBooks` 来自 `HomepageUiState.recentBooks`，均通过 `SearchBook` 映射；空 URL 保留空字符串。
- `quick` 来自 `HomepageQuickSourceStore.load()`，仅输出 `type/key/name`；`iconUri` 作为后续扩展字段，不进入首版契约。
- `recommend.selections` 来自 `SearchHotViewModel.selections`，并标记 `isExtraSelection`；`active` 来自 `activeSelection?.title`。
- 当当前榜单为扩展榜单时，`recommend.books` 由 `extraCards` 映射，携带 `extra=true`、`subtitle/url/sourceKey`；普通榜单由 `cards` 映射，`book` 字段展开到顶层以匹配指南的 `Book` 结构。
- `layout.widthDp` 通过 `LocalConfiguration.screenWidthDp` 与组件宽度约束计算；主题通过 `MaterialTheme.colorScheme` 和其他页面颜色扩展读取。
- 上下文在 Composable 中按状态构建，使用 `derivedStateOf` 或 `snapshotFlow` 生成稳定对象；Gson 序列化放到 `Dispatchers.Default`，推送前比较 JSON 字符串或哈希，内容未变化时跳过 `evaluateJavascript`。

## 5. 运行时与 JS API

### 5.1 页面加载

`HomepageWidgetHtmlBuilder` 读取 `assets/web/homepage-widget/runtime.html`，将用户 `style.css`、`index.html`、`app.js` 以及初始上下文 JSON 安全嵌入，交给 `WebView.loadDataWithBaseURL("https://appassets.androidplatform.net/", html, "text/html", "UTF-8", null)`。运行时和用户代码均内联注入，不依赖 `file://` 读取。

注入细节：

- 用户代码通过 JSON 字符串常量注入运行时，`</script` 替换为 `<\/script`，防止提前闭合脚本标签。
- 运行时先将 `style.css` 写入 `<style>`，再将 `index.html` 放入 `<div id="hp-root">`，最后在 DOM 就绪后执行 `app.js`。
- `androidx.webkit` 的 `WebViewAssetLoader` 用于后续需要加载内置运行时静态资源时，用户组件文件默认走内联注入。
- 错误捕获覆盖 `window.onerror`、`unhandledrejection` 和运行时注入异常，通过 `__HP.on("error", cb)` 与桥接日志回传。

### 5.2 `window.__HP` 契约

```js
const ctx = __HP.getContext();

const offData = __HP.on("data", (next) => {
  console.log(next.shelf, next.recommend);
});

const offTheme = __HP.on("theme", (theme) => {
  document.body.dataset.theme = theme.isNight ? "dark" : "light";
});

__HP.on("error", (error) => {
  console.warn(error.message);
});

__HP.setHeight(document.body.scrollHeight);
__HP.openBook(book);
__HP.openSource("book", key);
__HP.openShelf();
__HP.openHistory();
__HP.refresh();
__HP.toast("已刷新");
__HP.openLink("https://example.com");
```

- `getContext()` 返回最近一次推送的深拷贝或只读快照对象。
- `on(event, callback)` 返回取消订阅函数；支持 `data`、`theme`、`error` 事件。
- 数据更新采用全量快照推送，组件自行做差异比较；运行时在收到数据事件时同步更新 `getContext()` 返回值。
- `setHeight(height)` 由运行时自动调用，也可由组件手动调用；运行时通过 `ResizeObserver(document.body)` 与图片 `load/error` 事件监听高度，100ms 防抖。
- 所有动作方法是异步安全调用，返回 `true/false` 表示桥接是否接受；网络请求和页面跳转由宿主完成。
- 运行时将 `window.Android` 包装为内部桥接对象，组件只使用 `__HP`，减少直接依赖 Android 接口名的风险。

### 5.3 宿主桥接

`HomepageWidgetBridge` 注册为 `@JavascriptInterface`，只暴露最小方法集：

| JS 方法 | 宿主行为 | 校验 |
| --- | --- | --- |
| `updateHeight(cssHeight)` | 回传高度到 Compose 状态 | `0..20000` 数值，主线程限流 |
| `openBook(bookJson)` | 解析为 `SearchBook` 并调用 `onBookClick`/`onShelfBookClick` | JSON 长度上限、必需 `name`、字段白名单 |
| `openSource(type, key)` | 调用 `onOpenQuickSource` | `type` 仅 `book/rss/py`，`key` 非空且长度受限 |
| `openShelf()` / `openHistory()` | 调用首页既有回调 | 无参数 |
| `refresh()` | 调用 `hotViewModel.refresh(true)` 并刷新首页数据 | 限频，避免组件循环触发 |
| `toast(message)` | 主线程短提示 | 长度截断 |
| `openLink(url)` | 系统浏览器打开 | 仅 `http/https`，禁止 `javascript/file/content/intent` |
| `log(level, message)` | 写入应用日志并通知编辑器 | 长度截断、级别白名单 |

桥接实现要求：

- 所有跨线程操作通过 `Handler(Looper.getMainLooper()).post` 切回主线程，异常捕获后记录日志。
- 每个 WebView 持有独立 bridge 实例，销毁时移除引用，禁止静态持有 Activity。
- `openBook` 使用白名单字段构造 `SearchBook`，不把原始 JSON 当作任意对象反序列化到宿主模型。
- URL scheme 校验使用 `Uri.parse` 后比对 scheme；外部链接通过系统 `ACTION_VIEW` 打开，宿主 WebView 不加载外部页面。

## 6. 安全沙箱

- WebView 设置：`javaScriptEnabled = true`、`domStorageEnabled = false`、`allowFileAccess = false`、`allowContentAccess = false`、`allowFileAccessFromFileURLs = false`、`allowUniversalAccessFromFileURLs = false`、`setSupportMultipleWindows(false)`、`setGeolocationEnabled(false)`。
- `WebViewClient.shouldOverrideUrlLoading` 返回 `true` 拦截页面内导航；仅调用 `openLink` 白名单时由宿主打开外部链接。`onCreateWindow` 不创建新窗口。
- CSP 写入 `runtime.html`：`default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; img-src data: content: http: https:; font-src data:; connect-src 'none'; media-src 'none'; frame-src 'none'; object-src 'none'; base-uri 'none'; form-action 'none'`。
- 封面图例外：`img-src` 允许组件用上下文中的 `coverUrl` 渲染远程封面，`connect-src 'none'` 禁止 fetch/XHR/WebSocket 和表单请求。若后续要求完全离线，可由原生预取封面并传入本地 `content://` 或 `file://` 受限路径，同时收紧 `img-src`。
- 用户代码无法读取应用私有文件：文件内容由宿主读取后内联注入，WebView 没有文件访问权限。
- `Android` 接口仅在 `CustomWidgetView` 创建的 WebView 上注册，不修改全局 WebView 配置，不影响应用的 JS 扩展阅读引擎 WebView。
- 对导入 `.zip` 使用 `ZipInputStream` 逐项检查：拒绝绝对路径、`..`、超出目录项、重复项、加密项和超过 2 MB 的压缩包；单文件限制与保存一致。HTML 合并和拆分使用 Jsoup 处理，避免正则解析畸形 HTML。
- WebView 渲染进程异常通过 `onRenderProcessGone` 捕获，销毁当前 WebView 并回退原生渲染，避免整个进程崩溃。

## 7. 原生首页接入

### 7.1 组件槽

新增 `HomepageWidgetSlot` 替换 `HomepageHomeContent` 中的 `when(widget.id)` 分派：

- 读取组件自定义文件；有内容时渲染 `CustomWidgetView`，否则渲染现有原生组件。
- 原生组件继续使用 `HomepageWidgetStore.loadMeta` 的 `title/columns`，对应现有 `HistoryAndShelfCard` 标题、`HomepageQuickEntries` 列数、推荐标题。
- `CustomWidgetView` 使用 `Modifier.fillMaxWidth().height(heightDp)`；初始高度为 0 时先占位，收到 `updateHeight` 后更新，范围限制为 `80..4000dp`，避免无限刷新。
- `HomepageWidgetEditDialog` 保存后重新加载组件配置与模板版本，触发 `HomepageWidgetSlot` 重建 WebView。
- 首页顶栏和编辑入口保持现有结构；`HomepageWidgetEditDialog` 每行增加「编辑代码」按钮，旧模板入口替换为 `HomepageWidgetEditorDialog`。

### 7.2 数据与回调

`HomepageHomeContent` 已有 `onBookClick`、`onShelfBookClick`、`onEnterShelf`、`onOpenReadRecord`、`onOpenQuickSource` 回调，`CustomWidgetView` 直接复用：

- `shelf` 组件的 `openBook` 默认走 `onShelfBookClick`，`recommend` 和 `quick` 走 `onBookClick`，与原生点击语义一致。
- `refresh` 调用 `hotViewModel.refresh(true)`；首页刷新状态通过 `HomepageUiState.isRefreshing` 继续驱动原生骨架和自定义组件上下文。
- 主题变化通过 `MaterialTheme.colorScheme`、`AppConfig.isNightTheme` 驱动上下文重建并触发 `theme` 事件；日夜切换按钮后组件即时更新。
- `HomepageQuickEntries` 内部仍读取 `HomepageQuickSourceStore`，快捷入口选择弹窗关闭后通过版本号或回调通知首页重建上下文。

### 7.3 快捷入口选择弹窗

`HomepageQuickEntries` 当前直接用 `HomepageQuickSourceStore.load()` 作为初始值。自定义组件启用时，上下文构建需要感知快捷源变化：

- 在 `HomepageQuickSourceStore` 增加轻量版本号或 `StateFlow` 通知，首页上下文监听其变化。
- 快捷源选择弹窗保存后递增版本号，触发上下文重建并推送 `data` 事件；原生快捷入口逻辑保持原样。

## 8. 编辑器设计

### 8.1 交互结构

`HomepageWidgetEditorDialog` 采用全屏 DialogFragment，复用 `WebCodeDialog` 和 `CodeEditorWebViewPool` 的 WebView 管理方式：

- 顶部栏：组件名称、HTML/CSS/JS 标签、预览开关、预设、导入、导出、历史、恢复默认、保存。
- 编辑区：`assets/web/code-editor/editor.html` 扩展为多文档模式，暴露 `__setDocuments(files, active)`、`__getDocuments()`、`__switchTab(name)`、`__setReadOnly(bool)`。
- 预览区：独立 `HomepageWidgetPreview` WebView，使用 `HomepageWidgetHtmlBuilder` 和当前上下文渲染；竖屏上下分屏，宽屏左右分屏，可折叠。
- 预览数据：直接使用当前首页上下文；编辑时 300ms 防抖刷新；保存前提供「仅预览当前草稿」，保存后写盘并刷新首页。

### 8.2 编辑器协议扩展

现有单字符串协议：

- `WebCodeDialog.show(manager, code, requestId, title)` 继续保留。
- 新增 `EditorDocuments(files: Map<String, String>, active: String)` 与 `WebCodeDialog.showDocuments(manager, documents, requestId, title)`。

`editor.html` 改动：

- 维护 `files` 对象和当前标签，切换标签时更换 CodeMirror 模式；保存时一次返回全部文件，避免多次跨 WebView 调用。
- 加载 CodeMirror 的 HTML mixed、CSS、JavaScript、JSON 模式；资源全部来自本地 `assets/web/code-editor/`，不引入 CDN。
- 对 HTML 标签显示结构高亮，对 CSS/JS 保持现有自动补全；错误仍由预览区反馈。
- 兼容旧 `__getCode`/`__setCode` 接口，避免影响现有调用方。

### 8.3 导入、导出、预设与历史

- 导出单文件 HTML：由 `HomepageWidgetHtmlBuilder` 将三文件包装为带 `<style>`、`<body>`、`<script>` 的独立 HTML，使用 SAF `ACTION_CREATE_DOCUMENT` 写入；导出 zip 打包三个文件与 `meta.json`。
- 导入单文件 HTML：Jsoup 解析后提取 `<style>`、`<body>` 和最后一个内联 `<script>`，分别写入 CSS、HTML、JS；用户确认后保存并生成历史快照。
- 导入 zip：逐项校验后读取 `index.html/style.css/app.js`，缺失项补空；存在 `meta.json` 时校验 id 与当前组件一致，不一致则忽略该字段。
- 预设：内置目录 `assets/web/homepage-widget/presets/<presetId>/` 与 `presets.json` 描述名称、说明和适用组件；选择预设时复制三文件到当前组件，不直接绑定只读预设。
- 历史：编辑器打开历史列表，显示时间、文件大小摘要和来源；回滚前确认，回滚后保留当前版本作为新快照。
- 恢复默认：清空当前组件三文件与 `meta.json` 中的自定义字段/参数，保留显隐与顺序，首页立即回退原生渲染。
- 分享入口：复用现有 `DeepLink`/导入导出路由，支持 `legado://import/homepage_widget?src=...`，在导入确认弹窗中解析本地或远程地址，远程下载设置超时与大小上限。

## 9. 性能与生命周期

- 首版每个自定义组件一个 WebView；三个组件全部自定义时最多 3 个。默认原生组件不创建 WebView，内存开销只发生在启用自定义代码的组件上。
- 首页组件区使用 `Column` + `verticalScroll`，WebView 高度由宿主控制，避免 WebView 内部滚动嵌套；高度更新做 100ms 防抖和 1px 阈值过滤。
- 上下文只在相关状态变化时重建；推荐榜加载中或加载失败时仍推送可用字段，组件自行显示空态。
- WebView 在组合销毁时 `stopLoading`、`removeJavascriptInterface`、`destroy`；应用退后台或配置变化时按 Compose 生命周期释放并重建。
- 低内存优化：在 `onTrimMemory` 或首页不可见时销毁非首屏自定义 WebView，返回首页时按需重建；若 3 个 WebView 实测内存超标，再评估单 WebView + iframe 隔离方案。
- 编辑预览与首页 WebView 使用不同实例；关闭编辑器时释放预览实例，避免与首页实例叠加。

## 10. 错误处理

| 场景 | 处理 |
| --- | --- |
| 组件文件不存在或全部为空 | 原生渲染 |
| 文件读取失败或编码异常 | 回退原生渲染，记录错误，编辑器保留错误提示 |
| JS 抛出异常或未处理 Promise 拒绝 | 运行时捕获并通知编辑器，首页显示原生回退或错误占位 |
| WebView 渲染进程退出 | 销毁实例并回退原生渲染 |
| 元数据损坏 | 使用默认元数据，保留文件供导入修复 |
| 桥接参数非法 | 忽略动作并记录日志，不向组件抛出宿主异常 |
| 导入包非法或超限 | 拒绝导入并提示具体原因 |
| 保存历史失败 | 回滚当前写入并提示，不破坏上一版文件 |
| 刷新被高频调用 | 宿主限频，忽略重复请求 |

## 11. 测试与验证

- 单元测试：
  - `HomepageWidgetStore` 原子写入、历史保留 5 条与剪枝、回滚、恢复默认、旧 `data-title/data-columns` 迁移、损坏 `meta.json` 恢复。
  - `HomepageWidgetContextBuilder` 字段映射、空值处理、扩展榜单分支、JSON 转义。
  - `HomepageWidgetBridge` 参数校验、scheme 白名单、JSON 长度限制。
  - 导入导出：单 HTML 拆分、zip 路径穿越、超限文件、缺失文件补空。
- UI/设备测试：
  - 三个组件分别留空、简单模板、复杂交互模板的显示和点击。
  - 高度自适应、防抖、滚动交互、日夜主题切换、推荐榜单切换、快捷入口修改。
  - 编辑器三标签切换、分屏预览、保存、预设、历史回滚、导入导出。
  - JS 异常、渲染进程退出、低内存回收后的恢复。
- 安全验证：
  - 用户脚本尝试 `fetch`、`XMLHttpRequest`、`window.open`、`file://`、`javascript:`、iframe、表单提交均被阻止。
  - 桥接非法参数与高频刷新被拦截。
- 性能验证：
  - 三个自定义组件同时启用时首页内存、首屏耗时和滚动帧率对比原生基线。
  - 反复进出首页和编辑器无 WebView 泄漏。
- 验证命令使用现有 Gradle 流程：`./gradlew :app:testAppDebugUnitTest`、`./gradlew :app:compileAppDebugKotlin`、`./gradlew :app:assembleAppDebug`。

## 12. 实施阶段

1. 阶段一：运行时核心与原生接入。完成存储扩展、旧配置迁移、上下文构建、`CustomWidgetView`、JS 桥接、沙箱、`HomepageWidgetSlot` 接入和基础三文件编辑器；优先保证留空回退、数据推送、动作跳转和高度自适应。
2. 阶段二：编辑器增强。复用并扩展 `WebCodeDialog`/`code-editor`，补齐多文件标签、语法高亮、分屏预览、导入导出、内置预设、历史回滚和错误展示。
3. 阶段三：稳定性与性能。补齐异常回退、内存回收、限频、安全测试、单元测试和真机性能数据；根据实测决定是否合并为单 WebView 方案。

## 13. 待确认决策

- 封面图远程加载：本方案默认允许 `img-src http/https/data` 以支持 `coverUrl`，同时禁止 fetch/XHR/表单等网络能力；若要求严格全离线，需要在阶段一前确认改由原生预取封面。
- 预设清单：需要确认首批预置模板数量与名称；设计上先按 `presets.json` 可扩展结构落盘。
- `meta.json` 参数：旧 `data-title/data-columns` 迁移后保留为原生回退与 `widget` 上下文字段；若希望编辑器直接提供标题/列数表单，可在阶段二增加。
