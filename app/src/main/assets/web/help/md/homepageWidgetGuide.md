# 首页组件自定义开发指南

> 适用分支：`origin/261223-feat-homepage-rm-drama`（已落地可编程首页组件运行时）
>
> 本文档以**实际源码**为准，对应 `HomepageWidgetContextBuilder.kt`、`runtime.html`、`CustomWidgetView.kt`、`HomepageWidgetEditorDialog.kt`、`HomepageWidgetStore.kt`。
> 编辑器「更多 → 说明文档」打开的也是本页。

---

## 1. 原理一句话

首页的「书架」「快捷入口」「推荐」三个组件，除了原生 Compose 样式外，还可以由你自己写的 **HTML + CSS + JS** 渲染在一个本地 WebView 沙箱里：

- **你负责**：DOM 结构、样式、动画、点击交互
- **App 负责**：把书架、最近阅读、快捷入口、推荐榜单、主题色等数据以 JSON 注入 `__HP.getContext()`，并接收你的跳转请求

不写自定义代码时自动使用原生组件，不会白屏。三个组件可分别定制，也可以只改其中一个。

---

## 2. 代码写在哪里

首页右上角三点菜单 → **编辑首页组件** → 选择组件（书架 / 快捷入口 / 推荐）→ 全屏编辑器。

编辑器顶部有 **HTML / CSS / JS** 三个标签页，使用 CodeMirror 6 高亮编辑；下方（横屏时右侧）是**实时预览**，修改后约 300ms 自动刷新，不会直接改到线上数据，点右上角「保存」才生效。

右上角「⋮」更多菜单提供：

| 菜单项 | 作用 |
|---|---|
| 选择预设 | 一键套用内置预设（书架卡片 / 快捷入口 / 推荐榜单） |
| 导入 HTML / 导入压缩包 | 从文件导入单文件 HTML 或 `.zip` |
| 导出 HTML / 导出压缩包 | 导出当前草稿供备份或分享 |
| 历史记录 | 查看并回滚最近 5 次保存的版本 |
| 恢复默认 | 清空自定义代码与参数，回到原生 Compose 组件 |
| 说明文档 | 打开本页 |

**落盘目录**（每个组件独立）：

```
filesDir/homepage_widgets/<widgetId>/
├── index.html     # HTML 标签页内容，注入到 #hp-root
├── style.css      # CSS 标签页内容，注入到 #hp-user-css
├── app.js         # JS 标签页内容，作为内联 <script> 执行
├── meta.json      # schemaVersion / id / title / columns / params / updatedAt / sourcePresetId
└── history/       # 最近 5 次快照（按时间戳-序号命名）
```

`<widgetId>` 只能是 `shelf`、`quick`、`recommend` 三者之一。单文件上限 **512KB**，三文件合计上限 **1MB**；导入文件上限 **2MB**。

---

## 3. 数据契约：`__HP.getContext()`

在 JS 中调用 `__HP.getContext()` 获取快照；数据变化或刷新时，`__HP.on("data", render)` 会收到**同一结构**的新快照。

### 3.1 顶层字段

| 字段 | 类型 | 说明 |
|---|---|---|
| `widgetId` | string | 当前组件 id：`shelf` / `quick` / `recommend` |
| `widget` | object | `{ id, title?, columns?, params }`，来自 `meta.json` 与旧模板迁移 |
| `theme` | object | 当前主题颜色，用于日夜自适应 |
| `layout` | object | 屏幕尺寸与字体缩放 |
| `shelf` | Book[] | 书架书籍（空时可读 `recentBooks`） |
| `recentBooks` | Book[] | 最近阅读书籍 |
| `quick` | QuickSource[] | 已勾选的快捷入口源 |
| `recommend` | object | 推荐榜单 |

### 3.2 `theme` / `layout` / `widget`

```json
{
  "widget": { "id": "shelf", "title": "书架", "columns": 3, "params": {} },
  "theme": {
    "isNight": false,
    "primary": "#6750A4",
    "onPrimary": "#FFFFFF",
    "background": "#FEF7FF",
    "surface": "#F3EDF7",
    "onSurface": "#1D1B20",
    "onSurfaceVariant": "#49454F",
    "surfaceVariant": "#E7E0EC"
  },
  "layout": { "widthDp": 360, "screenWidthDp": 360, "fontScale": 1.0, "isLandscape": false }
}
```

颜色均为 `#RRGGBB` 六位十六进制。`widget.columns` 是旧 `data-columns` 迁移过来的列数（1~6），`widget.title` 是旧 `data-title` 迁移过来的标题，可在自定义组件里自由使用或忽略。

### 3.3 Book 对象

| 字段 | 类型 | 说明 |
|---|---|---|
| `name` | string | 书名（扩展卡片时与 `title` 相同） |
| `author` | string | 作者（扩展卡片时为空） |
| `coverUrl` | string | 封面地址，可能为空 |
| `bookUrl` | string | 书籍唯一标识（扩展卡片时为卡片 url） |
| `origin` | string | 来源标识 |
| `sourceName` | string | 来源显示名（推荐榜单有值） |
| `categoryName` | string | 分类名（推荐榜单有值） |
| `rank` | number? | 仅在 `recommend.books` 中出现，从 1 开始 |
| `extra` | boolean | 是否为非书籍扩展卡片 |
| `title` / `subtitle` / `url` / `sourceKey` / `type` | string? | 仅扩展卡片有值 |

### 3.4 `quick` 与 `recommend`

```json
{
  "quick": [
    { "type": "book", "key": "src-1", "name": "精选书源" },
    { "type": "rss", "key": "rss-1", "name": "每日订阅" },
    { "type": "py", "key": "mydouyin", "name": "我的短剧" }
  ],
  "recommend": {
    "selections": [
      { "title": "热门", "sourceName": "某书源", "isExtra": false }
    ],
    "active": "热门",
    "books": [
      { "rank": 1, "name": "活着", "author": "余华", "coverUrl": "", "bookUrl": "...",
        "origin": "...", "sourceName": "...", "categoryName": "...", "extra": false }
    ]
  }
}
```

- `quick[].type` 只会是 `book` / `rss` / `py`，回调 `openSource` 时原样传回。
- `recommend.books` 已包含当前选中榜单的全部条目：普通书籍与扩展卡片**统一放在这个数组里**，用 `extra === true` 区分；扩展卡片可额外读 `subtitle`、`type`、`url`。
- `recommend.selections` 是对象数组，不是字符串数组。

### 3.5 与旧草案字段的差异（重要）

如果你看过早期方案或旧版文档，注意以下字段**在真实实现中并不存在**，不要照旧写法使用：

| 旧草案写法 | 实际实现 |
|---|---|
| `theme.dark` | `theme.isNight` |
| `layout.insets` | 无（高度由运行时自动回传） |
| `recommend.extraCards` | 扩展卡片混在 `recommend.books` 中，`extra: true` |
| `recommend.selections: string[]` | `Array<{ title, sourceName, isExtra }>` |
| `__HP.navigate(url)` | `__HP.openLink(url)` |
| `__HP.on("ready", cb)` | 仅支持 `data` / `theme` / `error` |

---

## 4. `window.__HP` API 速查表

运行时在 `<head>` 中注入 `window.__HP`，可用的方法只有下面这些：

| API | 说明 | 示例 |
|---|---|---|
| `getContext()` | 返回当前数据快照（深拷贝） | `const ctx = __HP.getContext()` |
| `on(event, fn)` | 订阅事件，返回取消订阅函数；`event` 为 `data` / `theme` / `error` | `__HP.on("data", render)` |
| `setHeight(px)` | 主动回传高度（0~20000px）；运行时自带 `ResizeObserver` 自动测量，通常无需手调 | `__HP.setHeight(520)` |
| `openBook(book)` | 打开书籍详情，传 Book 对象；需含 `name` 或 `bookUrl` | `__HP.openBook(book)` |
| `openSource(type, key)` | 打开快捷入口对应的源 | `__HP.openSource(q.type, q.key)` |
| `openShelf()` | 进入书架页 | `__HP.openShelf()` |
| `openHistory()` | 进入阅读记录页 | `__HP.openHistory()` |
| `refresh()` | 触发推荐榜单刷新（原生侧 1.5 秒节流） | `__HP.refresh()` |
| `toast(msg)` | 弹出轻提示（最多 200 字） | `__HP.toast("已收藏")` |
| `openLink(url)` | 打开外部链接，仅允许 `http` / `https` | `__HP.openLink("https://...")` |

事件说明：

- `data`：`__HP_update()` 每次推送新快照时触发。
- `theme`：当前实现中每次 `__HP_update()` 也会触发，payload 为 `ctx.theme`。
- `error`：`window.onerror`、未捕获 Promise 异常或监听器抛错时触发，payload 为 `{ message, stack }`。
- 页面里点击 `<a href="...">` 会被拦截并转为 `__HP.openLink(href)`，不要写 `window.location.href`。

---

## 5. 从零写第一个组件（最小可运行示例）

把下面三段分别粘进 HTML / CSS / JS 标签页，保存后立刻生效。实现「极简文字书架」：跟随主题变色，点击书名打开详情。

**index.html**
```html
<section class="mini-shelf" id="root">
  <h2>我的书架 <button type="button" data-act="shelf">全部 ›</button></h2>
  <ul id="list"></ul>
</section>
```

**style.css**
```css
.mini-shelf {
  padding: 12px 16px;
  background: var(--hp-bg, #faf8f4);
  color: var(--hp-text, #2b2b2b);
  font-family: "Songti SC", Georgia, serif;
}
.mini-shelf h2 {
  display: flex; justify-content: space-between; align-items: center;
  font-size: 16px; margin: 0 0 10px;
}
.mini-shelf button {
  border: 0; background: none; color: var(--hp-primary, #8a6d3b); font-size: 12px; cursor: pointer;
}
.mini-shelf li {
  padding: 10px 0; border-top: 1px solid var(--hp-line, #e7e1d5);
  display: flex; justify-content: space-between; cursor: pointer;
}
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
    var root = document.documentElement.style;
    root.setProperty("--hp-bg", t.isNight ? "#1b1b1f" : "#faf8f4");
    root.setProperty("--hp-text", t.isNight ? "#eee" : "#2b2b2b");
    root.setProperty("--hp-muted", t.isNight ? "#aaa" : "#999");
    root.setProperty("--hp-line", t.isNight ? "#333" : "#e7e1d5");
    root.setProperty("--hp-primary", t.primary || "#8a6d3b");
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
    var ctx = __HP.getContext();
    applyTheme(ctx.theme || {});
    render(ctx);
    var root = document.getElementById("root");
    if (root) root.addEventListener("click", function (e) {
      var li = e.target.closest("li[data-index]");
      if (li) __HP.openBook(books[Number(li.getAttribute("data-index"))]);
      if (e.target.closest("[data-act='shelf']")) __HP.openShelf();
    });
  }

  // 等待 DOM 就绪后再取节点（兼容当前运行时的注入时机）
  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", boot);
  } else {
    boot();
  }
  __HP.on("data", render);
  __HP.on("theme", applyTheme);
})();
```

**编写要点**
1. 用 `esc()` 转义书名、作者等动态文本，防止引号破坏 HTML。
2. 用数组下标 `data-index` 绑定事件，避免把整个 JSON 塞进 HTML 属性。
3. 首次渲染 + `__HP.on("data", render)` 都要写，否则刷新数据不会更新。
4. `coverUrl` 可能为空，务必提供首字占位块或 `<img onerror>` 兜底。
5. 高度由运行时自动测量，不要在根元素上写 `height: 100vh` 或 `overflow-y: auto`，避免双层滚动。

---

## 6. 内置预设与风格差异技巧

编辑器「更多 → 选择预设」内置 3 套完整预设，可直接套用或作为改造起点：

| 预设 id | 适用组件 | 效果 |
|---|---|---|
| `shelf-cards` | `shelf` | 圆角封面网格，点击打开书籍，列数跟随 `widget.columns`（默认 3） |
| `quick-circles` | `quick` | 圆形首字快捷入口网格，列数跟随 `widget.columns`（默认 5） |
| `recommend-list` | `recommend` | 带排名角标的推荐列表，兼容普通书籍与扩展卡片 |

内置预设的标准写法是：用 `document.documentElement.style.setProperty("--hp-...", ...)` 同步 `theme` 颜色，用 `document.addEventListener("click", ...)` 做事件委托，且同时订阅 `data` 与 `theme`。

| 目标风格 | 推荐手段 |
|---|---|
| 影院 / 海报廊 | 深色渐变 + `scroll-snap-type: x mandatory` + 底部渐变遮罩 + 微倾斜动效 |
| 赛博终端 | 等宽字体 + 扫描线 `repeating-linear-gradient` + 霓虹 `box-shadow` + Canvas 网格背景 |
| 纸质杂志 | 米色宣纸底 + 衬线字体 + 大号刊头 + 细线分栏 + 不对称 CSS Grid |
| 瀑布流 | CSS `columns: 2` 或 `grid-auto-rows` + `break-inside: avoid` |
| 跟随日夜主题 | 用 `theme.isNight` 切换 CSS 变量，或监听 `__HP.on("theme", applyTheme)` |

本目录的 `preview.html` 是免安装预览台，可切换「影院海报廊」和「极简文字书架」两套风格，并在右侧查看 Bridge 调用日志；`presets/cinema-poster/` 是一套完整三文件示例。

---

## 7. 运行环境的 CSP 限制

运行时 `<meta http-equiv="Content-Security-Policy">` 为：

```
default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline';
img-src data: content: http: https:; font-src data:; connect-src 'none';
media-src 'none'; frame-src 'none'; object-src 'none'; base-uri 'none'; form-action 'none'
```

因此：

| 能力 | 是否可用 | 说明 |
|---|---|---|
| 内联 `<style>` / `style.css` | ✅ | 仅内联样式，不能外链 `<link rel="stylesheet">` |
| 内联 `<script>` / `app.js` | ✅ | 不能外链 `<script src>` |
| `<img>` 加载 `http/https/data/content:` | ✅ | 部分 `http` 封面可能受 WebView 混合内容策略影响 |
| `@font-face` 外链字体 | ❌ | `font-src` 仅允许 `data:`，可用 Base64 内联字体 |
| `fetch` / `XMLHttpRequest` / WebSocket | ❌ | `connect-src 'none'` |
| `<iframe>` / `<video>` / `<audio>` / `<object>` | ❌ | 全部禁止 |
| 表单提交 / 任意跳转 | ❌ | 外链请走 `__HP.openLink(url)` |

JS 运行在本地沙箱，只挂载 `window.Android` 白名单 Bridge，**不暴露** `WebJsExtensions` 等反射接口。外部来源的模板请先读源码再导入。

---

## 8. 导入与导出格式

- **单文件 HTML**：用 Jsoup 解析，把所有 `<style>` 内容合并为 `style.css`、`<body>` 内容作为 `index.html`、**最后一个**内联 `<script>` 作为 `app.js`。导出时由三段拼成独立 HTML，可直接在浏览器打开。
- **`.zip` 压缩包**：仅读取根目录下 `index.html`、`style.css`、`app.js`、`meta.json` 四个文件，其他文件忽略；路径含 `..`、`:` 或开头的 `/` 会被拒绝。
- **限制**：单文件 ≤512KB，组件总大小 ≤1MB；导入文件/压缩包 ≤2MB。
- **历史记录**：每次保存前若草稿非空，自动快照一份，最多保留 5 份，可在「历史记录」中一键回滚。

---

## 9. 调试与常见问题

| 问题 | 处理办法 |
|---|---|
| 保存后没变化 | 确认改的是对应组件标签页，点过右上角「保存」；若组件被设为不显示，先在组件管理里打开 |
| 预览空白 / 提示「脚本错误」 | 看编辑器底部红色错误条，修正后会自动清除；`__HP.on("error", cb)` 可订阅错误信息 |
| 首页组件直接变回原生样式 | 见第 10 节「已知问题」：当前分支任何 `console.error` 或运行时 error 都会触发回退，且需重新编辑保存才恢复 |
| 组件高度不对、底部被裁切 | 检查根容器是否写了固定 `height` 或 `overflow: hidden`；可显式调用 `__HP.setHeight(document.getElementById("root").scrollHeight)` |
| 出现双层滚动条 | 不要在根元素上写 `height: 100vh` 或 `overflow-y: auto`，让首页外层统一滚动 |
| 封面裂图 | `coverUrl` 可能为空或失效，用 `<div>` 首字占位，或给 `<img>` 加 `onerror` 兜底 |
| 代码写乱想重来 | 「历史记录」回滚最近 5 次；「恢复默认」退回原生组件 |
| 切后台耗电 | 避免常驻 `setInterval` / 无限 `requestAnimationFrame`，动画优先用 CSS |

---

## 10. 已知问题（针对当前分支源码）

以下问题已在源码审查中发现，**不影响你按本指南写新代码**，但会影响当前分支的运行效果，建议开发者先按下方补丁修复：

### 10.1 P0：`runtime.html` 初始化早于 `<div id="hp-root">` 创建

`assets/web/homepage-widget/runtime.html` 把初始化脚本放在 `<head>`，而 `#hp-root` 在 `<body>` 中且位于脚本之后。HTML 解析到 `<head>` 时 `#hp-root` 还不存在，导致 `window.__HP_apply(boot.css, boot.html)` 写入失败、用户 `app.js` 取不到任何 DOM 节点，**自定义组件会渲染为空白**。

修复方式：把 `runtime.html` 末尾的初始化块（约 135~152 行）包进 DOM 就绪回调：

```js
function initRuntime() {
  try {
    window.__HP_apply(boot.css || "", boot.html || "");
    if (boot.js) {
      var scriptEl = document.createElement("script");
      scriptEl.textContent = boot.js;
      document.body.appendChild(scriptEl);
    }
  } catch (e) {
    reportError(e);
  }
  scheduleMeasure();
  var rootEl = document.getElementById("hp-root");
  if (window.ResizeObserver) {
    resizeObserver = new ResizeObserver(scheduleMeasure);
    if (rootEl) resizeObserver.observe(rootEl);
    if (document.body) resizeObserver.observe(document.body);
  }
}
if (document.readyState === "loading") {
  document.addEventListener("DOMContentLoaded", initRuntime);
} else {
  initRuntime();
}
```

本目录配套发布的 `runtime.html` 已采用此修复。

### 10.2 P1：任何 `console.error` / 运行时 error 都会让首页组件回退原生

`HomepageWidgetSlot.kt` 传入 `fallbackOnError = true`，`CustomWidgetView.kt` 在 `level == "error"` 时调用 `currentRenderFailed()`，且 `renderFailed` 一直保持到 `revision` 变化。建议只对初始化或渲染进程崩溃回退，普通脚本报错仅上报编辑器错误面板（预览模式已是 `fallbackOnError = false`）。

### 10.3 P1：`forEach` 内直接调用 `remember`

`HomepageScreen.kt` 在 `widgetConfigs.forEach` 中直接调用 `remember(widget.id, widgetRevision)` 读取文件与样式，显隐/排序变化会造成 remember 槽位错位。应在外层包 `key(widget.id) { ... }`。

### 10.4 其他

- `HomepageWidgetHtmlBuilder.buildStandalone()` 中把 CSS 的 `</style` 替换成 `<\/style` 不是合法 CSS 转义，可能破坏导出样式；建议改为 `<\/style` 仅在 JS 字符串中处理，或对 CSS 做 HTML 转义。
- `CustomWidgetView` 高度被 `coerceIn(80, 4000)` 钳制，低于 80dp 的组件会被撑高，初始 120dp 可能短暂闪烁。
- 封面若为 `http://`，可能受 WebView 混合内容策略拦截；建议为组件 WebView 设置 `mixedContentMode = MIXED_CONTENT_ALWAYS_ALLOW`。
- 说明文档已内置到应用（`assets/web/help/md/homepageWidgetGuide.md` 与 `homepageUiFixes.md`），通过首页组件编辑入口在应用内阅读；文档更新后需同步替换对应资产文件。

---

## 11. 原生实现文件索引（供开发者参考）

| 文件 | 职责 |
|---|---|
| `ui/main/homepage/HomepageWidgetStore.kt` | 多文件读写、meta、历史快照、旧 `data-title`/`data-columns` 迁移 |
| `ui/main/homepage/HomepageWidgetImportExport.kt` | 单文件 HTML / zip 导入导出 |
| `ui/main/homepage/HomepageWidgetContextBuilder.kt` | 构建第 3 节的数据契约 JSON |
| `ui/main/homepage/HomepageWidgetHtmlBuilder.kt` | 把 `runtime.html` 与 `__HP_BOOT__` 合并为完整页面 |
| `ui/main/homepage/HomepageWidgetPresets.kt` | 加载内置预设 |
| `ui/main/homepage/CustomWidgetView.kt` | `WebView` + `HomepageWidgetBridge` 白名单桥接、高度回传、错误处理 |
| `ui/main/homepage/HomepageWidgetSlot.kt` | 决定走自定义 WebView 还是原生组件，提供内置说明文档阅读入口 |
| `ui/main/homepage/HomepageWidgetEditorDialog.kt` | 全屏编辑器 + 预览 + 预设 / 历史 / 导入导出 / 恢复默认 |
| `assets/web/homepage-widget/runtime.html` | 沙箱运行时与 `window.__HP` |
| `assets/web/homepage-widget/editor.html` | CodeMirror 6 三标签编辑器 |
| `assets/web/homepage-widget/presets/` | 3 套内置预设与 `presets.json` |
