# KotlinPractice / listpage 学习文档索引

本目录把日常调试、日志分析和 DeepSeek 分享对话整理成可回顾的技术笔记。文档之间尽量互相引用，可按需阅读。

## 文档清单

| 文档 | 主要内容 | 适合什么时候看 |
|---|---|---|
| [RecyclerView-局部刷新与缓存机制.md](./RecyclerView-局部刷新与缓存机制.md) | position=12 额外全量绑定的根因（预测动画 pre-layout）、缓存/回收池/预取三大机制、默认值与调参效果 | 想搞懂“为什么局部刷新会连带全量绑定”“缓存/池/预取区别”“16~17 个 ViewHolder 怎么来的” |
| [RecyclerView-Payload局部刷新详解.md](./RecyclerView-Payload局部刷新详解.md) | 两参/三参 `onBindViewHolder`、`getChangePayload`、常量/List/Bundle 三种 payload、`payloads=[[...]]` 双层包裹、滑动后重复 bind 是否正常 | 想搞懂 payload 局部刷新写法与原理 |
| [Kotlin-构造函数与继承.md](./Kotlin-构造函数与继承.md) | 主构造参数 vs 父类构造实参、`ViewHolder`/`ListAdapter` 两个括号、同名 `itemView` 遮蔽、初始化顺序 | 看 Adapter/ViewHolder 代码时对 `class X(...) : Y(...)` 语法有疑问 |
| [RecyclerView-XML布局属性.md](./RecyclerView-XML布局属性.md) | `contentDescription`、`tools:text` vs `android:text`、`tools:` 命名空间、`layout_width="0dp"` + `layout_weight="1"`、ListAdapter 与 RecyclerView 的关系 | 看 `activity_main.xml` / `item_user.xml` 时对属性有疑问 |

## 建议阅读顺序

**初学者 / 想系统回顾**：

1. `RecyclerView-XML布局属性.md` —— 先把布局文件看懂
2. `Kotlin-构造函数与继承.md` —— 再看 Adapter/ViewHolder 的类定义语法
3. `RecyclerView-Payload局部刷新详解.md` —— 理解局部刷新机制
4. `RecyclerView-局部刷新与缓存机制.md` —— 深入预测动画、缓存、预取

**只想排查 position=12 问题**：直接看 `RecyclerView-局部刷新与缓存机制.md`，payload 细节看第 3 份。

## 知识点地图

```text
XML 布局属性
  └── contentDescription / tools:text / 0dp+weight
        ↓
Adapter 类定义（Kotlin 构造与继承）
  └── UserViewHolder(itemView) : ViewHolder(itemView)
  └── UserAdapter() : ListAdapter<...>(DIFF)
        ↓
数据绑定
  ├── onCreateViewHolder：只创建 ViewHolder，不绑数据、不放监听
  ├── onBindViewHolder(两参)：全量绑定
  └── onBindViewHolder(三参 + payloads)：局部刷新
        ↓
复用与性能
  ├── RecycledViewPool：存空壳，复用需重绑
  ├── mCachedViews：存已绑好的近邻，同 position 免绑
  ├── GapWorker 预取：帧间隙提前 bind
  └── 预测动画 pre-layout：可能多绑一个屏外 item（position=12）
```

## 快速结论（方便回忆）

- `clipToPadding="false"`：内容能滚进 padding 区域，视觉更连贯。
- `tools:text`：仅 IDE 预览，不进 APK；`android:text` 才是运行时文本。
- 点击/长按监听放在 `onBindViewHolder`/`bind()`，不要放在 `onCreateViewHolder`（position 不可靠、数据未绑定、复用会错乱）。
- 两参和三参 `onBindViewHolder` 是重载：系统统一走三参，`payloads` 为空时 `super` 到两参做全量绑定。
- `getChangePayload` 返回 `List<String>` 会导致 `payloads=[[payload_name]]` 双层包裹，解析时要拆一层。
- 局部刷新是“只更新变化的 item + item 内只更新变化的控件”。
- 滑动后同一 position 重复 bind 是正常的复用行为，不是 bug。
- position=12 的额外全量绑定来自预测动画的 pre-layout（变化 item 的空间被忽略扣减 → fill 多铺一个）。
- 默认值：`mCachedViews=2`、`RecycledViewPool=5 / viewType`、预取默认开、`initialPrefetchItemCount=2`（仅嵌套有效）。
- 30 条数据只创建 16~17 个 ViewHolder 是正常稳态，数量由“可见 + 缓冲”决定，与总条数无关。

## 来源

- 本地调试：模拟器抓 `UserAdapter` 日志 + RecyclerView 1.3.2 源码。
- DeepSeek 分享对话：
  - `https://chat.deepseek.com/share/yyot07f3zzx8a2elzf`
  - `https://chat.deepseek.com/share/00wey8mkxn9kgcdqgk`
  - `https://chat.deepseek.com/share/htgp0ilfhn2dsc5s4u`
