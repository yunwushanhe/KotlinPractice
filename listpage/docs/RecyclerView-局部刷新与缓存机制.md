# RecyclerView 局部刷新、预测动画、缓存与预取 —— 完整排查笔记

> 项目：`listpage`（`com.practice.listpage`）
> 依赖：`androidx.recyclerview:recyclerview:1.3.2`
> 设备：Android 模拟器（1080×2400，density 420，一屏约 12 条）
> 结论基于**真机/模拟器抓日志 + RecyclerView 1.3.2 源码**验证，非纯理论。

---

## 目录

- [1. 背景与复现方式](#1-背景与复现方式)
- [2. 疑问一：为什么局部刷新会连带一次 `全量绑定 position=12`](#2-疑问一为什么局部刷新会连带一次全量绑定-position12)
- [3. 疑问二：预测的额外绑定和缓存是一回事吗？它的作用是什么](#3-疑问二预测的额外绑定和缓存是一回事吗它的作用是什么)
- [4. 疑问三：关掉预测动画有什么不好的影响](#4-疑问三关掉预测动画有什么不好的影响)
- [5. 疑问四：三个机制（缓存 / 回收池 / 预取）详解及设置效果](#5-疑问四三个机制缓存--回收池--预取详解及设置效果)
- [6. 疑问五：30 条数据只创建 16~17 个 ViewHolder，这也算缓存吗](#6-疑问五30-条数据只创建-1617-个-viewholder这也算缓存吗)
- [7. 疑问六：预取到底有没有被应用？默认值是多少](#7-疑问六预取到底有没有被应用默认值是多少)
- [8. 速查表与一句话总结](#8-速查表与一句话总结)
- [9. 附录：关键源码位置与调试方法](#9-附录关键源码位置与调试方法)

---

## 1. 背景与复现方式

### 1.1 相关代码

`UserAdapter` 用 `ListAdapter + DiffUtil`，并实现了带 payload 的三参 `onBindViewHolder`：

```kotlin
// UserAdapter.kt
override fun onBindViewHolder(holder: UserViewHolder, position: Int) {
    Log.d(TAG, "全量绑定 position=$position holder=${holder.hashCode()}")
    holder.bind(getItem(position))
}

override fun onBindViewHolder(holder: UserViewHolder, position: Int, payloads: List<Any?>) {
    if (payloads.isEmpty()) {
        super.onBindViewHolder(holder, position, payloads)   // 回退到两参 → 全量绑定
    } else {
        Log.d(TAG, "局部刷新 position=$position payloads=$payloads")
        val user = getItem(position)
        var handled = false
        payloads.forEach { payload ->
            val keys = when (payload) {
                is String -> listOf(payload)
                is List<*> -> payload.filterIsInstance<String>()
                else -> emptyList()
            }
            keys.forEach { key ->
                when (key) {
                    PAYLOAD_NAME -> { holder.updateName(user.name); handled = true }
                    PAYLOAD_DESC -> { holder.updateDesc(user.desc); handled = true }
                }
            }
        }
        if (!handled) holder.bind(user)   // 兜底
    }
}

private val DIFF = object : DiffUtil.ItemCallback<User>() {
    override fun areItemsTheSame(oldItem: User, newItem: User) = oldItem.id == newItem.id
    override fun areContentsTheSame(oldItem: User, newItem: User) = oldItem == newItem
    override fun getChangePayload(oldItem: User, newItem: User): Any? {
        val changed = mutableListOf<String>()
        if (oldItem.name != newItem.name) changed.add(PAYLOAD_NAME)
        if (oldItem.desc != newItem.desc) changed.add(PAYLOAD_DESC)
        return changed.ifEmpty { null }
    }
}
```

`MainActivity`：5 秒后只改第 3 个用户的 name，触发局部刷新：

```kotlin
adapter.submitList(createData())
recyclerView.postDelayed({
    val target = adapter.currentList[2]
    refreshName(target, "用户 3（已改名）")
}, 5000)
```

### 1.2 抓日志方式

```bash
adb logcat -c
adb shell am force-stop com.practice.listpage
adb shell am start -n com.practice.listpage/.MainActivity
sleep 9
adb logcat -d -s UserAdapter:D
```

---

## 2. 疑问一：为什么局部刷新会连带一次 `全量绑定 position=12`

### 2.1 现象

原始日志（初始布局 0~11，一屏 12 条）：

```text
11:47:02.970  onCreateViewHolder viewType=0
11:47:02.985  全量绑定 position=0 holder=139363058
...
11:47:03.088  全量绑定 position=11 holder=140711031

11:47:07.973  onCreateViewHolder viewType=0
11:47:07.976  全量绑定 position=12 holder=114689267   ← 多出来的这一次
11:47:07.978  局部刷新 position=2 payloads=[[payload_name]]
11:47:07.978  PAYLOAD_NAME
```

### 2.2 结论

**这不是 Adapter / DiffUtil 的问题，而是 RecyclerView 的“预测动画（predictive item animations）”在 pre-layout 阶段多布局了一个 item。**

它是一次性的额外绑定，**不是全表刷新**；真正变化的 position=2 仍然走 payload 局部刷新。

### 2.3 调用链（临时插桩抓到的堆栈）

```text
UserAdapter.onBindViewHolder(position=12)
  LinearLayoutManager.fill()
  LinearLayoutManager.onLayoutChildren()
  RecyclerView.dispatchLayoutStep1()      ← 预布局（pre-layout）阶段
  RecyclerView.dispatchLayout()
  RecyclerView.consumePendingUpdateOperations()
  RecyclerView$1.run()                    ← postOnAnimation 触发的更新任务
```

### 2.4 源码根因

1. `notifyItemChanged(2)` 后，因为 ItemAnimator 非空且 LayoutManager 支持预测动画，`mRunPredictiveAnimations = true`（RecyclerView.java:4283-4293），于是 `dispatchLayoutStep1()` 会先跑一遍 **pre-layout**（RecyclerView.java:4580-4591）。

2. pre-layout 里 `LinearLayoutManager.fill()` 逐项布局，循环看 `remainingSpace`（LinearLayoutManager.java:1617）：

   ```java
   int remainingSpace = layoutState.mAvailable + layoutState.mExtraFillSpace;
   while ((layoutState.mInfinite || remainingSpace > 0) && layoutState.hasMore(state)) { ... }
   ```

3. `layoutChunk()` 对“内容变化 / 被移除”的 item 会标记 `mIgnoreConsumed = true`（LinearLayoutManager.java:1726-1729）：

   ```java
   // Consume the available space if the view is not removed OR changed
   if (params.isItemRemoved() || params.isItemChanged()) {
       result.mIgnoreConsumed = true;
   }
   ```

4. 扣减空间时，**pre-layout 且非 scrap** 的情况下会**跳过扣减**（LinearLayoutManager.java:1636-1641）：

   ```java
   if (!layoutChunkResult.mIgnoreConsumed || layoutState.mScrapList != null
           || !state.isPreLayout()) {
       layoutState.mAvailable -= layoutChunkResult.mConsumed;
       remainingSpace -= layoutChunkResult.mConsumed;
   }
   ```

5. 于是变化中的 position=2 占了高度却**没被扣掉**，`remainingSpace` 凭空多出约一个 item 的高度，`fill()` 就顺手把屏幕外下一个 **position=12** 也建出来并全量绑定（新 holder 没有 payload，只能走两参 `onBindViewHolder`）。

6. 正式布局（step2）时 position=12 被复用，不再重绑；而 position=2 才走带 payload 的三参 `onBindViewHolder` → 打印“局部刷新”。

### 2.5 为什么偏偏是 12

- 一屏能显示约 12 条（0~11），position 12 是紧贴屏幕下方的第一条。
- 变化 item 的“被忽略的高度”约等于 1 个 item 高度，所以正好多填 1 条。
- **变化的 item 越高、变化的条数越多，pre-layout 多填的条数就越多。**

### 2.6 对照实验（验证根因）

| 实验 | 结果 |
|---|---|
| 5 秒后仅 `recyclerView.requestLayout()`，不改数据 | 只重排 0~11，**不绑定 12** |
| 正常 `submitList` 改第 3 条 | 绑定 12 + 局部刷新 2 |
| `LayoutManager.supportsPredictiveItemAnimations() = false` | **不再绑定 12**，只剩局部刷新 2 |

> 注：`SimpleItemAnimator.supportsChangeAnimations = false` 在 RecyclerView 1.3.x **不能**关掉预测动画（`mRunPredictiveAnimations` 只看 `supportsPredictiveItemAnimations()` 和 itemAnimator 是否为空），已实测无效。

---

## 3. 疑问二：预测的额外绑定和缓存是一回事吗？它的作用是什么

### 3.1 结论：不是一回事

这里其实有 **三套独立机制**：

| 机制 | 触发时机 | 目的 | 数量可调 | 是否复用 |
|---|---|---|---|---|
| **预测动画 pre-layout**（position=12 那次） | 数据变化后的 layout | 让**动画正确**（记录变化前后位置） | 不能直接调，只能整体关掉 | 顺带复用，但不是为复用设计 |
| **视图缓存** `mCachedViews` | 滑出屏幕时 | 保存**已绑好**的 holder，回来免绑 | 能，`setItemViewCacheSize(n)`，默认 **2** | 是 |
| **回收池** `RecycledViewPool` | 缓存满/被回收 | 按 viewType 存 holder，复用时**需重新 bind** | 能，`pool.setMaxRecycledViews(type, n)`，默认 **5** | 是（要重绑） |
| **预取** `GapWorker` | 滚动时/帧间隙 | 提前把即将进入屏幕的 item **bind 好** | 能，`isItemPrefetchEnabled` | 是 |

“缓存多个、加快显示”对应的是后三行，**不是** position=12 那次绑定。

### 3.2 预测动画（pre-layout）的作用

目的是**给动画提供“变化前”的快照**，不是加速：

1. 数据变化后，RecyclerView 先用**旧数据**跑一遍布局（pre-layout），记录每个 item 变化前的位置。
2. 再用新数据正式布局，对比前后位置 → 才能做移动 / 出现 / 消失 / 变化的动画。
3. 为了拿到“屏幕外即将出现/消失”的 item 的旧位置，pre-layout 可能多铺一些 item（就是 position=12）。

官方文档原话（RecyclerView.java:9061-9076）：

> “A LayoutManager wanting a better item animation experience … should return true from `supportsPredictiveItemAnimations()` … `onLayoutChildren` will be called twice; once as a 'pre' layout step to determine where items would have been prior to a real layout, and again to do the 'real' layout.”

### 3.3 它会不会进缓存

**不会作为“缓存”被设计使用。** 它在正式布局里通常被继续复用并 attach，变成屏幕外一个已绑定的 child（日志里最终 `after=13 last=12`）。所以它**可能顺带**帮你省一次绑定，但那是副作用，不是设计目的；如果你不滚动，它甚至可能是白绑的。

---

## 4. 疑问三：关掉预测动画有什么不好的影响

分两种“关法”，影响差别很大。

### 4.1 只关预测动画（推荐，保留 ItemAnimator）

```kotlin
recyclerView.layoutManager = object : LinearLayoutManager(this) {
    override fun supportsPredictiveItemAnimations(): Boolean = false
}.apply {
    initialPrefetchItemCount = 4
}
```

官方文档（RecyclerView.java:9049-9091）说明：LayoutManager 返回 `false` 是**默认行为**，此时 add / remove / move / change 这些**普通动画照样有**，`DefaultItemAnimator` 就是简单淡入淡出。

会失去的只有“预测型动画”：

- 因为**其他 item 尺寸变化**而被挤出屏幕的 item，不再有滑出/淡出动画，会直接消失。
- 被拉进屏幕的 item 不再有从屏幕外滑入/淡入，会直接出现。
- 即：**只有“被动出现/被动消失”的 item 动画会退化**，主动 add/remove 的动画还在。

**对当前这个例子**（改名字、高度不变、无增删、无滚动）：根本没有可见动画需要它，关掉后视觉上没区别，反而少一次 position=12 的绑定。

### 4.2 `recyclerView.itemAnimator = null`（不推荐）

所有 item 动画全没了，列表会“生硬地跳”。除非完全不要动画。

### 4.3 建议

- 列表以后有**增删/高度变化**且在意“滑入滑出”的顺滑感 → **保留默认**，那次额外绑定成本很低。
- 列表基本是**纯内容更新**、不在意被动出现/消失动画，或那次绑定里做了重活 → **用 4.1 关掉**。
- 不建议用 4.2，除非确定不要任何动画。
- 该开关只影响**动画**，不影响布局正确性和数据刷新。

---

## 5. 疑问四：三个机制（缓存 / 回收池 / 预取）详解及设置效果

### 5.1 先理解“取 ViewHolder 的优先级”

源码 `tryGetViewHolderForPositionByDeadline`（RecyclerView.java:6790-6887），按顺序找：

1. **scrap / hidden / `mCachedViews`** —— 按 **position** 匹配，已绑定，命中**不重新 bind**
2. stable id 匹配的 scrap/cache（若开了 stableIds）
3. `ViewCacheExtension`（自定义缓存，一般不用）
4. **`RecycledViewPool`** —— 按 **viewType** 匹配，先 `resetInternal()`，**必须重新 bind**
5. 都没有 → `onCreateViewHolder`（**inflate**）+ `bind`

| 命中位置 | 省 inflate？ | 省 bind？ |
|---|---|---|
| `mCachedViews` | 省 | **省** |
| `RecycledViewPool` | 省 | 不省（要重绑） |
| 新建 | 不省 | 不省 |

### 5.2 `mCachedViews` —— 已绑定的“近邻缓存”

- **是什么**：被 detach 但还没进回收池的 ViewHolder 列表，**按 position 存**，保持绑定状态。默认 `DEFAULT_CACHE_SIZE = 2`（RecyclerView.java:6528）。
- **命中效果**：同一个 position 再出现时直接拿回来用，**既不 inflate 也不 bind**（RecyclerView.java:6910：已绑定且不需更新就跳过 bind）。
- **淘汰**：超过 `mViewCacheMax` 时，最旧的（index 0）被 `recycleCachedViewAt(0)` 丢进 `RecycledViewPool`（RecyclerView.java:7104-7128）。
- **`setItemViewCacheSize(10)` 的效果**：
  - 最近滑出屏幕的 10 个 item 保持“已绑定”，小范围来回滑、下拉刷新后回滚、列表抖动 → **零 inflate、零 bind**。
  - 按 **position** 缓存：滑很远（position 对不上）就 miss，退到回收池（要重绑）。
  - **实际上限 = 设定值 + 预取观察到的数量**：

    ```java
    mViewCacheMax = mRequestedCacheMax + extraCache; // extraCache = mPrefetchMaxCountObserved
    ```

  - 代价：每个缓存 holder 保留整棵 View 树和绑定数据，内存↑。一般 10~20 足够。
- **适合**：双向小范围滑动、有回滚/局部刷新的列表。

### 5.3 `RecycledViewPool` —— 按 viewType 的“回收池”

- **是什么**：真正被回收的 ViewHolder，**按 viewType 分组**存放，已 `resetInternal()`（position 清空、状态重置），**复用时必须重新 bind**。每种 viewType 默认最多 `DEFAULT_MAX_SCRAP = 5`（RecyclerView.java:6187）。
- **`setMaxRecycledViews(0, 10)` 的效果**：
  - `0` 是单类型列表的 viewType；从 5 提到 10 → 同类型最多留 10 个可复用 holder。
  - 长列表快速滑动时，**减少 `onCreateViewHolder`（inflate）次数**；但每次复用仍走 `onBindViewHolder`。
  - 适合 **inflate 贵**（复杂布局）但 bind 便宜的 item。
  - 代价：内存↑；池太大也可能拖慢 GC。
- **跨 RecyclerView 共享**：

  ```kotlin
  val sharedPool = RecyclerView.RecycledViewPool()
  rv1.recycledViewPool = sharedPool
  rv2.recycledViewPool = sharedPool
  ```

- **适合**：长列表、同类型 item 多、inflate 成本高的场景。

### 5.4 Prefetch（GapWorker）—— 在“帧间隙”提前 bind

- **默认就开启**（`mItemPrefetchEnabled = true`，RecyclerView.java:8509）。
- 滚动/惯性滑动时，`GapWorker` 在**两帧之间的空隙**里，按滑动方向让 LayoutManager 算出马上要进入屏幕的 position，提前创建/绑定好（GapWorker.java:277-308）。
- **它不单独存储**：绑定成功的 holder 会被 `recycler.recycleView(...)` 放进 **`mCachedViews`**（缓存满则进 pool）。预取数量还会撑大缓存：`mPrefetchMaxCountObserved → updateViewCacheSize()`（GapWorker.java:102-105）。
- **关键细节**：
  - **有 deadline**：bind 太慢会被判定来不及，放弃并退回 pool（未绑定）。所以 **bind 很重的 item，预取救不了**。
  - **数据更新后会跳过**：`if (!view.hasPendingAdapterUpdates())` 才预取（GapWorker.java:96）。
  - **`isItemPrefetchEnabled = true` 是默认值**，写不写一样；只有设 `false` 才有意义。
  - **`initialPrefetchItemCount` 只对嵌套 RecyclerView 生效**（`nested==true` 才调 `collectInitialPrefetchPositions`，GapWorker.java:88-93）。独立列表里无效。
  - `LinearLayoutManager` 每帧一般只预取 **1 个** position（LinearLayoutManager.java:1309-1314）。
- **适合**：长列表惯性滑动、bind 不太重；默认开即可。

### 5.5 三者如何配合

```text
手指滑动
  → GapWorker 在帧间隙预取下一个 position
      → 创建/绑定 holder → 放入 mCachedViews（撑大缓存）
  → 真正滑入屏幕时，直接命中 mCachedViews（0 inflate / 0 bind）
  → 滑出屏幕的旧 holder
      → 先进 mCachedViews（满了才丢进 RecycledViewPool）
  → 下次需要同 position → 命中缓存；不同 position → 从 pool 取（重绑）
```

一句话：**Prefetch 负责“提前做”，mCachedViews 负责“存已绑好的”，RecycledViewPool 负责“存可复用的空壳”。**

### 5.6 设置后能达到什么效果（实话）

- `setItemViewCacheSize(10)`：小范围来回滑/回滚 → **省 inflate + bind**，最直观、最稳。
- `setMaxRecycledViews(0, 10)`：长列表滑动 → **减少 inflate 次数**，bind 照旧。对复杂布局收益明显。
- `isItemPrefetchEnabled = true`：默认已开，保持即可；关掉才会变卡。前提是 bind 够快。
- 三者都**不会减少 bind 本身的计算量**。bind 里有重活（加载图片、复杂计算），先优化 bind。

### 5.7 建议写法

```kotlin
// 小范围回滚/抖动多的列表
recyclerView.setItemViewCacheSize(10)

// 长列表、单类型 item（viewType = 0）
recyclerView.recycledViewPool.setMaxRecycledViews(0, 10)

// 预取默认就是 true，无需显式设置；只有想关才写 false
```

---

## 6. 疑问五：30 条数据只创建 16~17 个 ViewHolder，这也算缓存吗

### 6.1 现象

30 条数据，`onCreateViewHolder` 只触发 16~17 次，之后不再创建，30 条数据一直复用这 16~17 个对象。

### 6.2 结论

**是的，这正是 `RecycledViewPool` + `mCachedViews` 在起作用**——池子只重复 bind、不重复创建 ViewHolder。观察到的现象和我前面描述的池/缓存机制一致。

### 6.3 “30 条复用 16 个对象”是什么意思

- 不是“每条数据缓存一个 holder”，而是 **16~17 个物理 ViewHolder 对象被 30 个 position 轮流借用**。
- 同一个 `holder.itemView` 这一刻显示 position 0，滑过去后可能被 bind 成 position 20。
- 所以 `onCreateViewHolder` 只调用 16~17 次，而 `onBindViewHolder` 会被调用很多次。
- 这就是 RecyclerView 的核心设计：**ViewHolder 数量由“同一时刻需要多少个”决定，跟数据总条数无关**。1000 条也是这十几个对象在转。

### 6.4 16~17 是怎么来的

约等于**峰值同时存活数**：

```text
首屏可见数(~12) + mCachedViews(默认2, 滚动时≈3) + RecycledViewPool(默认5) + 预取缓冲
```

实际会因预取时机、回收时机略有出入。关键点：**它是“池子被填满后自给自足”的稳态数量，不是按 30 条算的。**

- 首屏先建 0~11（12 个）。
- 往下滑，前几个滑出的先进 `mCachedViews`（2 个），再滑出的进 `RecycledViewPool`（最多 5 个）。
- 等池子里有了空壳，新进来的 position 就能从池子拿，不再 `new`。
- 创建数停在“可见 + 缓冲”的峰值，之后永远复用。

> 注意：16~17 不是 `12 + 2 + 5 = 19` 的死板相加。池的 5 只是上限，连续滚动时经常“刚放进去就被下一个 position 拿走”，不会同时存满；创建总数是**滚动过程中某一瞬间“同时在世”的 holder 峰值**。

### 6.5 但“缓存”和“池”严格说不是一回事

| | 复用条件 | 要重新 bind 吗 | 缓存的是 |
|---|---|---|---|
| `mCachedViews` | **同一个 position** | **不用** | 内容（已绑好的视图） |
| `RecycledViewPool` | **同一个 viewType**（position 可以不同） | **要** | 空壳（结构） |

- 观察到的“后续只 bind、不 create”，主要是**池**的效果。
- **滑回刚看过的位置**时若命中 `mCachedViews`，连 bind 都不触发——那才是“缓存”的效果。

### 6.6 什么时候会“再次创建”

- **出现新的 viewType**（多类型 item，每种类型各一套池子）。
- **可见数量变多**（item 变矮、屏幕变大、横竖屏切换）。
- **Adapter / RecyclerView 被重建**（Activity 重建、换 adapter）。
- 池子被 `clear()` 或数据整体替换导致大量 holder 失效。

### 6.7 调大池/缓存后 16~17 会怎么变

- `setMaxRecycledViews(0, 10)`：稳态创建数会变大（如 ~20），但快速滑动时更少触发 create。
- `setItemViewCacheSize(10)`：来回滑时 bind 次数减少（同 position 直接命中，不 bind）。
- 这是权衡：**更大的池/缓存 = 更多内存 + 更高稳态 holder 数，换来更少 create/bind**。简单文本 item 收益不大；复杂 item + 长列表才明显。

---

## 7. 疑问六：预取到底有没有被应用？默认值是多少

### 7.1 预取和回收池是同时用的

**预取默认就是开启的，不是没被应用；它和回收池是同时工作的，不是二选一。**

“感觉不到预取”是因为**预取不是一块独立存储**——它只是提前创建/绑定好，然后把结果塞进 `mCachedViews`（满了进 `RecycledViewPool`）。所以你最终看到的还是“缓存/池在复用”，预取藏在幕后。

```text
滚动时：
  GapWorker（帧间隙）提前 bind 下一个 position
        └── 结果放进 mCachedViews / RecycledViewPool
滑到屏幕时：
  直接从缓存/池里拿，不再现场创建
```

### 7.2 预取什么时候生效 / 不生效

| 情况 | 预取是否工作 |
|---|---|
| 手指滑动 / 惯性滑动中 | 工作（`GapWorker` 在帧间隙跑） |
| 列表静止不动 | 不跑（没有滚动，没有“下一个”要预取） |
| 刚 `submitList`、有 pending 更新 | 跳过（`if (!view.hasPendingAdapterUpdates())`） |
| `isItemPrefetchEnabled = false` | 关闭 |
| bind 太慢、超过 deadline | 放弃这次预取，holder 退回池（未绑定） |

### 7.3 准确默认值（别记错）

| 机制 | 默认值 | 源码 |
|---|---|---|
| `mCachedViews` | **2** | `DEFAULT_CACHE_SIZE = 2`（RecyclerView.java:6528） |
| `RecycledViewPool` | **每种 viewType 5 个** | `DEFAULT_MAX_SCRAP = 5`（RecyclerView.java:6187） |
| 预取开关 | **默认开** | `mItemPrefetchEnabled = true`（RecyclerView.java:8509） |
| `initialPrefetchItemCount` | **2**（仅嵌套 RecyclerView 用） | LinearLayoutManager.java:146 |

> **回收池默认不是 4，是 5。**
> 你印象里的“4”应该是代码里自己写的 `initialPrefetchItemCount = 4`——它只对**嵌套** RecyclerView 生效，对这个独立列表**无效**，可以忽略。

补充：`LinearLayoutManager` 的预取**每帧只预取 1 个** position（LinearLayoutManager.java:1309-1314），不像 GridLayoutManager 会预取一整行。预取会把 `mViewCacheMax` 临时撑大，所以滚动时缓存实际可能是 `2 + 1 = 3`。

### 7.4 12 条可见，为什么是 16~17 次创建

默认参数下理论峰值大致：

```text
可见 12 + mCachedViews(2, 滚动时≈3) + 池缓冲(≤5) ≈ 17~20
```

但 16~17 不是死板相加（见 [6.4](#64-1617-是怎么来的)）：池的 5 是上限，连续滚动时不一定同时装满；创建总数是“同时在世”的峰值。12 条可见 + 默认缓存/池稳定在 16~17 是合理的。

---

## 8. 速查表与一句话总结

### 8.1 一句话结论

- **position=12 的全量绑定** = 预测动画 pre-layout 的副作用（变化 item 的空间被 `mIgnoreConsumed` 忽略，fill 多铺一个），不是全表刷新。
- **预测动画 ≠ 缓存**：前者为动画正确性，后者为复用加速。
- **position=12 不会进缓存**，只是可能顺带被复用。
- **关预测动画**（`supportsPredictiveItemAnimations()=false`）只退化“被动出现/消失”动画；当前纯文本改名场景几乎无感。`itemAnimator=null` 才会丢掉所有动画。
- **缓存/池/预取**才是“存多个、加速显示”；默认值：缓存 **2**、池 **每类型 5**、预取 **开**、`initialPrefetchItemCount` **2（仅嵌套）**。
- **30 条复用 16~17 个 holder** 是正常稳态，数量由“可见 + 缓冲”决定，与总条数无关。

### 8.2 各机制默认值与作用

| 机制 | 默认 | 存什么 | 命中省什么 | 调大后的效果 |
|---|---|---|---|---|
| `mCachedViews` | 2 | 同 position 的已绑定 holder | inflate + bind | 小范围回滚/抖动更顺，内存↑ |
| `RecycledViewPool` | 5 / viewType | 同 viewType 的空壳 holder | 只省 inflate | 长列表更少 create，内存↑ |
| Prefetch | 开 | 无（结果进缓存/池） | 提前 bind | 滑动更顺（前提 bind 够快） |

### 8.3 常用配置

```kotlin
// 小范围回滚/抖动多
recyclerView.setItemViewCacheSize(10)

// 长列表、单类型 item
recyclerView.recycledViewPool.setMaxRecycledViews(0, 10)

// 预取默认开，无需设置；要关才写 false
// (recyclerView.layoutManager as LinearLayoutManager).isItemPrefetchEnabled = false

// 想消掉 position=12 的额外绑定（保留普通动画）
recyclerView.layoutManager = object : LinearLayoutManager(this) {
    override fun supportsPredictiveItemAnimations(): Boolean = false
}.apply { initialPrefetchItemCount = 4 }
```

---

## 9. 附录：关键源码位置与调试方法

> 以下行号基于 `androidx.recyclerview:recyclerview:1.3.2`。

### 9.1 关键源码位置

| 主题 | 文件 | 行号 |
|---|---|---|
| 预测动画开关计算 | `RecyclerView.java` | 4283-4293 |
| pre-layout 调用 `onLayoutChildren` | `RecyclerView.java` | 4580-4591 |
| `supportsPredictiveItemAnimations` 说明 | `RecyclerView.java` | 9049-9091 |
| 取 holder 优先级 | `RecyclerView.java` | 6790-6887 |
| 缓存命中跳过 bind | `RecyclerView.java` | 6906-6918 |
| 缓存 vs 池的回收 | `RecyclerView.java` | 7090-7130 |
| 缓存大小 = 设定 + 预取观察 | `RecyclerView.java` | 6544-6558 |
| `DEFAULT_CACHE_SIZE = 2` | `RecyclerView.java` | 6528 |
| `DEFAULT_MAX_SCRAP = 5` | `RecyclerView.java` | 6187 |
| 预取默认开 | `RecyclerView.java` | 8509 |
| pre-layout fill 循环 | `LinearLayoutManager.java` | 1617 |
| 忽略变化 item 的占用 | `LinearLayoutManager.java` | 1636-1641、1726-1729 |
| 预测动画布局 | `LinearLayoutManager.java` | 772-826 |
| 预取位置收集 | `LinearLayoutManager.java` | 1309-1314、1319-1349、1400-1413 |
| `initialPrefetchItemCount` 默认 2 | `LinearLayoutManager.java` | 146 |
| GapWorker 预取 | `GapWorker.java` | 78-108、264-308 |

### 9.2 调试方法

**用现有日志计数**：滑出去再滑回来，看 `全量绑定` 是否减少（验证 `mCachedViews`）；长距离滑动看 `onCreateViewHolder` 次数是否减少（验证池）。

**看池子里有多少空壳**：

```kotlin
recyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
    override fun onScrollStateChanged(rv: RecyclerView, newState: Int) {
        val pooled = rv.recycledViewPool.getRecycledViewCount(0)
        Log.d("RV", "state=$newState attached=${rv.childCount} pooled=$pooled")
    }
})
```

预期：create 数很快封顶，pool 数在 0~5 之间波动，bind 数持续增长。

**看掉帧**：

```bash
adb shell dumpsys gfxinfo com.practice.listpage framestats
```

或用 Android Studio Profiler / Layout Inspector / Perfetto。

---

## 附：本次排查中做过的临时实验（均已还原）

1. 在 `UserAdapter.onBindViewHolder` 打印 `Throwable` 堆栈 → 确认 position=12 来自 `dispatchLayoutStep1 → onLayoutChildren → fill`。
2. 自定义 `LinearLayoutManager` 打印 `state.isPreLayout` 与子 View 范围 → 确认 pre-layout 阶段 `before=12 after=13 first=0 last=12`。
3. 仅 `requestLayout()` 不改数据 → 不绑定 12，排除“单纯剩余空间填充”。
4. `supportsPredictiveItemAnimations() = false` → 不再绑定 12，只剩局部刷新 2，验证根因。
5. `supportsChangeAnimations = false` → 仍会 pre-layout，确认 1.3.x 下该方式无效。

> 所有调试改动已还原，项目源码保持原样。
