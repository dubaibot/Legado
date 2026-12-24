# 发现页间距与快捷入口弹窗胶囊 · 修改说明

> 适用分支：`origin/261223-feat-homepage-rm-drama`（HEAD `e1d3295`）
>
> 对应截图中的两个问题：① 发现页分类栏与书籍卡片上下间距过宽；② 首页「选择快捷入口源」弹窗的类型/分组胶囊偏小。
> 以下给出**精确到行号**的定位、原因分析与可直接套用的 diff，改完即可编译验证。

---

## 一、分类栏间距 & 书籍卡片上下间距太宽

### 1.1 对应页面与文件

截图对应**发现页首页源（`DiscoverSourceType.HOME`）**的 `DiscoverScreen.HomeContent`（`DiscoverScreen.kt:1217`），全部相关代码集中在：

`app/src/main/java/io/legado/app/ui/main/discovery/DiscoverScreen.kt`

### 1.2 根因：三处间距叠加，且 GRID 行距被放大了 8 倍

| 位置 | 现状 | 问题 |
|---|---|---|
| `:168-173` `verticalSpacing` | LIST `6.dp` / CARDS `12.dp` / **GRID `4.dp`** | GRID 的设计行距本就是 4dp |
| `:175` `GridTitleLineHeight = 16.sp` | 用于给 GRID 标题预留行高 | — |
| `:178-184` `resolvedVerticalSpacing()` | GRID 返回 `GridTitleLineHeight.toDp() * 2` ≈ **32dp**（随字体缩放还会更大） | **主因**：把 4dp 的定义放大成约 32dp，直接作用于 `LazyVerticalGrid.verticalArrangement`（`:820`、`:1089`、`:1297`），导致书籍卡片上下间距非常宽 |
| `:1384` `CategoryBar` | `padding(start=8, end=4, top=6, bottom=6)` | 分类栏自身上下各 6dp |
| `:1448` `CategoryChip` | `padding(horizontal=12, vertical=5)` + `labelMedium` | 胶囊内边距偏松 |
| `:189` `contentPadding` | `top = 8.dp` | 与 CategoryBar 底部 6dp 叠加，分类栏到第一排卡片之间约 14dp+ |

> 注：`resolvedVerticalSpacing()` 与 `CategoryBar` 是共用函数，改动会同时影响发现页的书籍列表（`:820`）、文章列表（`:1089`）和视频列表（`:1297`），属于统一收紧，不会出现三种列表风格不一致。

### 1.3 建议修改（逐项 diff）

**① `DiscoverScreen.kt:178-184` — 让 GRID 恢复设计行距**

```diff
 @Composable
 private fun DiscoverLayout.resolvedVerticalSpacing(): Dp {
-    return if (this == DiscoverLayout.GRID) {
-        with(LocalDensity.current) { GridTitleLineHeight.toDp() * 2 }
-    } else {
-        verticalSpacing
-    }
+    return verticalSpacing
 }
```

- 效果：GRID 行距从 ≈32dp 收紧到 **4dp**；LIST 6dp、CARDS 12dp 保持不变。
- 若觉得 4dp 略紧，可改为 `maxOf(verticalSpacing, 8.dp)` 或直接把 `:172` 的 `GRID -> 4.dp` 调为 `8.dp`。

**② `DiscoverScreen.kt:186-191` — 收紧顶部内边距**

```diff
 private fun DiscoverLayout.contentPadding(bottomPadding: Dp): PaddingValues = PaddingValues(
     start = if (this == DiscoverLayout.CARDS) 10.dp else 8.dp,
     end = if (this == DiscoverLayout.CARDS) 10.dp else 8.dp,
-    top = 8.dp,
+    top = 4.dp,
     bottom = 8.dp + bottomPadding,
 )
```

**③ `DiscoverScreen.kt:1384` — 分类栏上下收紧**

```diff
     Row(
-        Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
+        Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
         verticalAlignment = Alignment.CenterVertically,
     ) {
```

**④ `DiscoverScreen.kt:1448` — 分类胶囊更紧凑**

```diff
             .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
             .clickable(onClick = onClick)
-            .padding(horizontal = 12.dp, vertical = 5.dp),
+            .padding(horizontal = 12.dp, vertical = 4.dp),
```

### 1.4 间距变化对照

| 项 | 修改前 | 修改后 | 减少 |
|---|---|---|---|
| GRID 卡片行距 | ≈32dp | 4dp | ≈28dp |
| 分类栏上/下 padding | 6dp / 6dp | 2dp / 2dp | 各 4dp |
| 分类胶囊上/下 padding | 5dp / 5dp | 4dp / 4dp | 各 1dp |
| 列表顶部 contentPadding | 8dp | 4dp | 4dp |
| 分类栏 → 首行卡片合计 | ≈14dp+ | ≈6dp | ≈8dp+ |

---

## 二、快捷入口源弹窗：类型/分组胶囊改大一号

### 2.1 对应位置

`app/src/main/java/io/legado/app/ui/main/homepage/HomepageScreen.kt:1023` 的 `HomepageQuickSourceSelectDialog`：

- 第一排「类型」胶囊（全部 / 书源 / 订阅源 / py源）：`:1090-1116`，`Text` 在 `:1104-1114`
- 第二排「分组」胶囊：`:1122-1145`，`Text` in `:1133-1143`

两排目前都是 `padding(horizontal = 12.dp, vertical = 4.dp)` + `labelMedium`，文字偏小、点击热区也偏窄。

### 2.2 建议修改（逐项 diff）

**① 第一排类型胶囊（`:1104-1114`）**

```diff
                             Text(
                                 text = label,
-                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
+                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                                 color = if (selected) {
                                     MaterialTheme.colorScheme.onPrimary
                                 } else {
                                     pageSecondaryTextColor()
                                 },
-                                style = MaterialTheme.typography.labelMedium,
+                                style = MaterialTheme.typography.labelLarge,
                                 maxLines = 1,
                             )
```

**② 第二排分组胶囊（`:1118-1143`）**

```diff
                 Row(
-                    Modifier.fillMaxWidth().padding(top = 4.dp).horizontalScroll(rememberScrollState()),
+                    Modifier.fillMaxWidth().padding(top = 8.dp).horizontalScroll(rememberScrollState()),
                     horizontalArrangement = Arrangement.spacedBy(8.dp),
                 ) {
...
                             Text(
                                 text = group,
-                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
+                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                                 color = if (selected) {
                                     MaterialTheme.colorScheme.onPrimary
                                 } else {
                                     pageSecondaryTextColor()
                                 },
-                                style = MaterialTheme.typography.labelMedium,
+                                style = MaterialTheme.typography.labelLarge,
                                 maxLines = 1,
                             )
```

### 2.3 变化对照

| 项 | 修改前 | 修改后 |
|---|---|---|
| 胶囊水平 padding | 12dp | 16dp |
| 胶囊垂直 padding | 4dp | 7dp |
| 字体样式 | `labelMedium` | `labelLarge` |
| 两排之间间距 | 4dp | 8dp |
| 胶囊之间间距 | 8dp | 8dp（保持不变，可按需调 10dp） |

> 两排都使用 `horizontalScroll`，胶囊变大后仍可横向滑动，不会换行挤压；`maxLines = 1` 保持不变，长分组名不会撑高弹窗。

---

## 三、补充：如果你看的是另一套首页

仓库里还存在 `PyHomepageScreen.HomeContent`（`ui/main/homepage/PyHomepageScreen.kt:570` 附近）的两行分类栏，但它**未挂在主 tab**，当前首页走的是 `DiscoverScreen.HomeContent`。若将来切到该页，可同方向微调：

| 位置 | 现状 | 建议 |
|---|---|---|
| `PyHomepageScreen.kt:590` / `:612` | 分类行 `vertical = 6.dp` / `2.dp` | 可各减 1~2dp |
| `PyHomepageScreen.kt:778` `CategoryChip` | `vertical = 4.dp` | 保持或改 3dp |
| GRID `verticalArrangement` | `4.dp` | 已较紧凑，无需改 |

---

## 四、验收清单

改完后在真机/模拟器上确认：

1. 发现页首页源 → 分类栏紧贴顶部，分类胶囊与首行卡片之间不再有大片空白。
2. 三列网格下相邻两行书籍卡片间距明显收紧，书名与封面不重叠、不裁切。
3. 切换列表 / 卡片 / 网格三种布局，行距各自合理（6 / 12 / 4dp），无异常挤压。
4. 首页 → 编辑首页组件 → 选择快捷入口源，弹窗中「全部 / 书源 / 订阅源 / py源」与分组胶囊字号、热区明显变大；长分组名可横向滚动，不换行、不溢出。
5. 清空搜索词、切换类型与分组、勾选源后确认，弹窗交互逻辑未受影响。

---

## 五、与「首页组件代码控制样式」的关系

以上两处属于**原生 Compose 布局**，不受自定义组件 HTML/CSS/JS 影响。若给对应组件写入了自定义代码，首页会改用沙箱 WebView 渲染，此时这些间距由组件自己的 CSS 控制；「恢复默认」后才会回到这里修改后的原生间距。自定义组件的开发契约见同目录下的《首页组件自定义开发指南》。
