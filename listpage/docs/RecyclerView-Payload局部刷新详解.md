# RecyclerView Payload 局部刷新详解

> 来源：[DeepSeek 分享对话](https://chat.deepseek.com/share/yyot07f3zzx8a2elzf)
>
> 整理说明：本文根据该对话的纯文本提取稿重新排版，行内代码与丢失的缩进已还原为可读的 Kotlin / XML。源文本在最后一个“双层包裹”提问处中断，最后几个问题的回答未保留在提取稿中；相关章节按 RecyclerView 通用机制补全，并用“补充”标出，便于区分对话原文与后补内容。

---

## 一、先看涉及的代码

### 1.1 布局文件

```xml
<androidx.recyclerview.widget.RecyclerView
    xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/recyclerView"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:clipToPadding="false"
    android:paddingTop="8dp"
    android:paddingBottom="8dp"
    android:scrollbars="vertical" />
```

### 1.2 Adapter 骨架

```kotlin
class UserAdapter : ListAdapter<User, UserAdapter.UserViewHolder>(DIFF) {

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): UserViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_user, parent, false)
        return UserViewHolder(view)
    }

    override fun onBindViewHolder(holder: UserViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    override fun onBindViewHolder(
        holder: UserViewHolder,
        position: Int,
        payloads: List<Any?>
    ) {
        if (payloads.isEmpty()) {
            super.onBindViewHolder(holder, position, payloads)
        } else {
            // 局部刷新分支
        }
    }

    inner class UserViewHolder(itemView: View) :
        RecyclerView.ViewHolder(itemView) {

        private val tvName: TextView = itemView.findViewById(R.id.tvName)
        private val tvDesc: TextView = itemView.findViewById(R.id.tvDesc)

        fun bind(user: User) {
            tvName.text = user.name
            tvDesc.text = user.desc
            // 点击/长按监听放在这里，见第四节
        }

        fun updateName(name: String) {
            tvName.text = name
        }

        fun updateDesc(desc: String) {
            tvDesc.text = desc
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<User>() {
            override fun areItemsTheSame(oldItem: User, newItem: User): Boolean =
                oldItem.id == newItem.id

            override fun areContentsTheSame(oldItem: User, newItem: User): Boolean =
                oldItem == newItem
        }
    }
}
```

---

## 二、`android:clipToPadding="false"` 的作用

> ❓ 提问：`android:clipToPadding="false"` 这个属性的作用是什么？

### 结论先行

`padding` 决定内容的布局范围，`clipToPadding` 决定内容能不能绘制/滚动到 `padding` 区域里。

- 默认 `clipToPadding="true"`：内容被裁剪在 padding 内部，padding 区域是“空白禁区”。
- 设为 `false`：内容仍按 padding 留出初始边距，但滚动时可以进入 padding 区域，不被硬裁剪。

### 解释

`padding` 本身不会消失，它依然影响：

- 第一个 item 的起始位置；
- 最后一个 item 的结束位置；
- 内容可滚动的范围。

`clipToPadding="false"` 只是关闭“裁剪”这一行为。可以把它理解为：padding 还在，但内容允许画到 padding 上面。

### 典型效果

配合：

```xml
android:clipToPadding="false"
android:paddingTop="8dp"
android:paddingBottom="8dp"
```

- **静止时**：第一个 item 距离顶部 8dp，最后一个 item 距离底部 8dp。
- **滚动时**：item 可以滚进这 8dp 区域，直到完全滑出屏幕才消失，不会在 padding 边界处被突兀地“切掉”。

### 常见使用场景

1. 列表需要内边距，但滚动时不想在边距处硬裁剪。
2. 让第一项有顶部间距，同时滚动时能平滑滚出。
3. 底部有 FAB / 底部导航栏：给 RecyclerView 加 `paddingBottom` 并设 `clipToPadding="false"`，最后一项可以完整滚到可见区域，不被遮挡。

### 易错点

- `clipToPadding="false"` 不等于“没有 padding”。padding 仍然参与布局。
- 它解决的是“裁剪”和“滚动视觉连贯性”，不解决遮挡本身；遮挡问题还要靠足够的 `paddingBottom`。
- 该属性对普通 ViewGroup 也适用，不限于 RecyclerView。

---

## 三、`android:scrollbars="vertical"` 的作用

> ❓ 提问：`android:scrollbars="vertical"` 的作用是什么？

### 结论先行

让 View 显示一条垂直滚动条，向用户提示“内容超出一屏，还可以继续滚动”。

### 解释

RecyclerView、ScrollView、ListView 等可滚动 View 都支持这个属性。RecyclerView 在内容超出一屏时，通常也会按主题/系统默认行为显示滚动条；显式写 `vertical` 的作用是语义明确、保证显示，不受某些主题默认值影响。

滚动条的行为：

- 通常只在滚动时短暂显示，随后淡出（Material Design 的交互惯例），不需要手动处理。
- 绘制在内容之上，**不占布局空间**，不会影响 item 的宽度。这一点和 padding 不同。
- 可以通过 `setVerticalScrollBarEnabled(true/false)` 在代码中动态控制。

### 可配置的样式属性

| 属性 | 作用 |
|---|---|
| `android:scrollbarStyle` | 滚动条位置，如 `outsideOverlay`、`insideOverlay`、`insideInset` 等 |
| `android:scrollbarFadeDuration` | 淡出时长 |
| `android:scrollbarDefaultDelayBeforeFade` | 开始淡出前的延迟 |
| `android:scrollbarThumbVertical` | 自定义滑块（thumb）drawable |
| `android:scrollbarTrackVertical` | 自定义轨道（track）drawable |

### 其他取值

```xml
android:scrollbars="none"                 <!-- 不显示 -->
android:scrollbars="horizontal"           <!-- 水平滚动条 -->
android:scrollbars="horizontal|vertical"  <!-- 两个方向都显示 -->
```

### 易错点

- 滚动条“时隐时现”是正常设计，不是没生效。
- 滚动条不占布局空间；如果需要内容避让，应该用 padding，而不是指望滚动条。
- 它只是视觉提示，不代表内容一定可滚动；内容不足一屏时通常不会出现。

---

## 四、为什么点击/长按监听不要写在 `onCreateViewHolder` 里

> ❓ 提问：为什么监听事件不要写在 `onCreateViewHolder` 里面？

### 结论先行

`onCreateViewHolder` 负责“造壳”，`bind()` 负责“填数据 + 绑逻辑”。点击/长按回调依赖具体数据，应放在 `onBindViewHolder` / `bind()` 里，否则要么拿不到数据，要么拿到过期数据或错乱的位置。

### 原因一：创建时数据还没绑定

`onCreateViewHolder` 只负责创建 ViewHolder、加载布局，此时还没有绑定任何 item 数据。你在里面写：

```kotlin
holder.itemView.setOnClickListener {
    onItemClick(user) // user 从哪来？
}
```

`user` 根本没有来源。

### 原因二：`position` 不可靠

准确说，`onCreateViewHolder` **根本没有 `position` 参数**。它只在 ViewHolder 首次创建时调用，之后复用不会再次调用。

如果你在创建时自己算了一个位置并捕获进 lambda，这个位置会随着复用变成错乱的值；如果你在点击时用 `holder.adapterPosition` 动态取，则要注意判断 `NO_POSITION`，并且理解它取的是“点击当下”的位置，不是“创建时”的位置。

### 原因三：ViewHolder 会被复用

RecyclerView 的核心优化就是复用 ViewHolder：

- `onCreateViewHolder`：只在需要新建 ViewHolder 时调用，数量约为屏幕可见 item 数（再加缓存/回收池）。
- `onBindViewHolder`：每次 item 滑入可见区域、数据变化时都会调用，把新数据绑定到复用的 View 上。

监听器回调里需要的是“当前绑定到该 View 的数据”。放在 `bind()` 里，每次绑定都用最新的 `user` 重设监听器，复用后不会错乱。

### 原因四：职责分离

| 方法 | 职责 |
|---|---|
| `onCreateViewHolder` | 创建 View、初始化控件引用（`findViewById` 只做一次） |
| `onBindViewHolder` / `bind()` | 设置文本、图片，以及依赖数据的交互逻辑 |

点击回调依赖具体数据，属于“绑定数据”的范畴。

### 错误写法示例

```kotlin
// ❌ 错误：在 onCreateViewHolder 里绑监听
override fun onCreateViewHolder(
    parent: ViewGroup,
    viewType: Int
): UserViewHolder {
    val view = LayoutInflater.from(parent.context)
        .inflate(R.layout.item_user, parent, false)
    val holder = UserViewHolder(view)

    // 这里拿不到 user；用 position 也会随复用错乱
    holder.itemView.setOnClickListener {
        val pos = holder.adapterPosition // 可能已错乱，且可能是 NO_POSITION
        onItemClick(getItem(pos))        // 可能点到别的数据
    }
    return holder
}
```

问题在于：点击时拿到的位置和 ViewHolder 创建时的位置可能不一致，列表滚动复用后，点击 A 行可能回调 B 行的数据。

### 正确写法

```kotlin
fun bind(user: User) {
    tvName.text = user.name
    tvDesc.text = user.desc

    // ✅ 每次绑定都用本次的 user 重新设置监听
    tvName.setOnClickListener {
        onItemClick(user)
    }
    tvDesc.setOnLongClickListener {
        onItemLongClick(user)
        true
    }
}
```

每次 `bind` 都重新赋值监听器，`user` 通过闭包捕获的是**本次绑定**的数据，复用后不会错乱。

### 易错点与优化

- 每次 `bind` 都 `setOnClickListener` 会创建新的 lambda 对象，有轻微开销，但通常可以忽略。
- 如果想优化，可以在 `onCreateViewHolder` 里设置一个**与数据无关**的监听器，在回调里通过 `bindingAdapterPosition` 动态取数据；但必须判断 `RecyclerView.NO_POSITION`。
- 不要在回调里使用创建时捕获的旧 `user` 或旧 `position`。
- 一句话总结：`onCreateViewHolder` 负责“造壳”，`bind()` 负责“填数据 + 绑逻辑”。

---

## 五、两参与三参 `onBindViewHolder` 的区别与调用时机

> ❓ 提问：`override fun onBindViewHolder(holder: UserViewHolder, position: Int, payloads: List<Any?>) {}` 的作用是什么？与 `override fun onBindViewHolder(holder: UserViewHolder, position: Int) {}` 的区别体现在哪里？

### 结论先行

两者是**重载**关系，不是替代关系。RecyclerView 绑定时统一调用带 `payloads` 的三参版本：

- `payloads` 为空：三参版本调用 `super`，默认实现转调两参版本，做全量绑定。
- `payloads` 非空：这是一次局部刷新，可以只更新发生变化的控件。

### 两个重载

```kotlin
// A：标准版本，全量绑定
override fun onBindViewHolder(holder: UserViewHolder, position: Int) {
    holder.bind(getItem(position))
}

// B：带 payloads 的版本，全量 + 局部的统一入口
override fun onBindViewHolder(
    holder: UserViewHolder,
    position: Int,
    payloads: List<Any?>
) {
    if (payloads.isEmpty()) {
        super.onBindViewHolder(holder, position, payloads) // 转调 A
    } else {
        val user = getItem(position)
        payloads.forEach { payload ->
            if (payload == PAYLOAD_NAME) {
                holder.updateName(user.name) // 只更新名字
            }
        }
    }
}
```

### 调用时机

| 场景 | 实际调用 | 效果 |
|---|---|---|
| 首次显示 / 普通滚动进入可见区 | 三参（`payloads` 为空） | `super` → 两参 → 全量 `bind` |
| `submitList` 后 DiffUtil 检测到内容变化，且 `getChangePayload` 返回非 null | 三参（`payloads` 非空） | 进入局部刷新分支 |
| 内容变化但 `getChangePayload` 返回 null | 三参（`payloads` 为空） | 该 item 全量 `bind` |
| 主动 `notifyItemChanged(position, payload)` | 三参（`payloads` 非空） | 局部刷新 |

### 关键机制

`RecyclerView.Adapter` 中三参版本的默认实现就是转调两参版本。因此：

- 如果你重写了三参版本，并且在 `payloads` 为空时**没有**调用 `super`，两参版本就不会执行。
- 如果你在三参版本里无条件调用 `super`，局部刷新能力就丢了。
- 如果两参里是 `TODO()`，第一次普通绑定就会抛 `NotImplementedError`，记得实现。

### 补充：两参版本还会被“直接调用”吗

在重写了三参版本的情况下，系统绑定入口仍是三参；两参是通过三参的 `super` 被间接触发的。所以日志里看到两参执行，通常意味着“这次 `payloads` 为空，走了一次全量绑定”。

### 易错点

- 不要把三参版本理解成“只有局部刷新才调用”；它其实是所有绑定的统一入口。
- 不要在 `payloads` 非空时又调用 `holder.bind(...)`，否则局部刷新退化成整条 item 全量绑定。
- 两参和三参的绑定逻辑要保持一致；通常两参只调用 `bind`，三参只处理差异。

---

## 六、`getChangePayload` 的作用与两种标记方式

> ❓ 提问：能结合前面的代码写一个示例，把三参 `onBindViewHolder` 真正用起来吗？

### 结论先行

`payloads` 只有在**数据变化由 DiffUtil 检测到，并且 `ItemCallback` 实现了 `getChangePayload` 且返回非 null** 时才会有内容。

要启用局部刷新，需要两步：

1. 在 `DiffUtil.ItemCallback` 中实现 `getChangePayload`，告诉 DiffUtil“这个 item 哪些字段变了”。
2. 通过 `submitList` 提交新列表，让 DiffUtil 做差分。

### 第一步：实现 `getChangePayload`

单一字段变化时，返回一个常量字符串即可：

```kotlin
companion object {
    const val PAYLOAD_NAME = "payload_name"

    private val DIFF = object : DiffUtil.ItemCallback<User>() {

        override fun areItemsTheSame(oldItem: User, newItem: User): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: User, newItem: User): Boolean =
            oldItem == newItem

        // 返回非 null 表示“同一条数据但内容有差异，可以局部刷新”
        override fun getChangePayload(oldItem: User, newItem: User): Any? {
            return when {
                oldItem.name != newItem.name -> PAYLOAD_NAME
                else -> null
            }
        }
    }
}
```

### 第二步：通过 `submitList` 提交变更列表

```kotlin
private fun refreshName(user: User, newName: String) {
    val newList = adapter.currentList.map {
        if (it.id == user.id) it.copy(name = newName) else it
    }
    adapter.submitList(newList)
    // DiffUtil 检测到 name 变化 → getChangePayload 返回 PAYLOAD_NAME
}
```

### 完整流程

```text
submitList
  → DiffUtil 比对
  → areItemsTheSame 相同、areContentsTheSame 不同
  → 调用 getChangePayload 拿到 PAYLOAD_NAME
  → onBindViewHolder(holder, position, listOf(PAYLOAD_NAME))   // 三参，payloads 非空
  → 只执行 holder.updateName(...)，不重绘 desc、不重设监听
```

### 三参中处理 payload

```kotlin
override fun onBindViewHolder(
    holder: UserViewHolder,
    position: Int,
    payloads: List<Any?>
) {
    if (payloads.isEmpty()) {
        super.onBindViewHolder(holder, position, payloads)
        return
    }

    val user = getItem(position)
    var handled = false

    payloads.forEach { payload ->
        when (payload) {
            is String -> when (payload) {
                PAYLOAD_NAME -> {
                    holder.updateName(user.name)
                    handled = true
                }
                PAYLOAD_DESC -> {
                    holder.updateDesc(user.desc)
                    handled = true
                }
            }
        }
    }

    if (!handled) {
        holder.bind(user) // 兜底：未识别的 payload，回退全量
    }
}
```

### 用常量 / List 标记变化字段

多个字段都可能变化时，可以返回一个列表：

```kotlin
const val PAYLOAD_NAME = "payload_name"
const val PAYLOAD_DESC = "payload_desc"

override fun getChangePayload(oldItem: User, newItem: User): Any? {
    val changed = mutableListOf<String>()
    if (oldItem.name != newItem.name) changed.add(PAYLOAD_NAME)
    if (oldItem.desc != newItem.desc) changed.add(PAYLOAD_DESC)
    return changed.ifEmpty { null }
}
```

这样一次可以携带多个字段的变化标记。注意：返回 `List<String>` 会导致后面第七节说的“双层包裹”。

### 用 `Bundle` 标记变化字段

用户给出的思路是把字段标记放进 `Bundle`：

```kotlin
override fun getChangePayload(oldItem: User, newItem: User): Any? {
    val payload = Bundle()
    if (oldItem.name != newItem.name) payload.putBoolean(PAYLOAD_NAME, true)
    if (oldItem.desc != newItem.desc) payload.putBoolean(PAYLOAD_DESC, true)
    return if (payload.isEmpty) null else payload
}
```

> 注意：原提问里写的是：
>
> ```kotlin
> val payload = Bundle()
> if (oldItem.name != newItem.name) payload.putBoolean(PAYLOAD_NAME, true)
> return changed.ifEmpty { null }
> ```
>
> 这里 `changed` 并不存在（应该是 `payload`），而且 `Bundle` 不是集合，不能调用 `ifEmpty`。上面给出的才是可编译的写法。

三参中处理 `Bundle`：

```kotlin
override fun onBindViewHolder(
    holder: UserViewHolder,
    position: Int,
    payloads: List<Any?>
) {
    if (payloads.isEmpty()) {
        super.onBindViewHolder(holder, position, payloads)
        return
    }

    val user = getItem(position)
    var handled = false

    payloads.forEach { payload ->
        if (payload is Bundle) {
            if (payload.getBoolean(PAYLOAD_NAME, false)) {
                holder.updateName(user.name)
                handled = true
            }
            if (payload.getBoolean(PAYLOAD_DESC, false)) {
                holder.updateDesc(user.desc)
                handled = true
            }
        }
    }

    if (!handled) holder.bind(user)
}
```

### List 与 Bundle 怎么选

> ❓ 提问：用常量 / List 那种，还是用 `Bundle` 更好？

| 方式 | 优点 | 缺点 / 注意 |
|---|---|---|
| 单个 `String` 常量 | 最简单，解析直接 | 只能表达一种变化；多字段需要多个常量 |
| `List<String>` | 可一次表达多个字段 | 会产生双层 `payloads`，解析要拆一层 |
| `Bundle` | 键值明确，可带 boolean/int/string，天然支持多字段 | 比 `String` 略重，但对进程内 payload 来说可忽略 |

结论：

- 只改一个字段：用单个 `String` 常量最清晰。
- 多字段变化：`Bundle` 或 `Set<String>` 都合适；`Bundle` 可读性更好。
- 用 `List<String>` 也可以，但必须正确处理“双层包裹”。

### 易错点

- `getChangePayload` 只覆盖了部分字段，但三参分支只处理了部分 payload，会导致其他字段变化没被更新。要么覆盖所有可能变化的字段，要么在未识别 payload 时回退到 `holder.bind(...)`。
- `areContentsTheSame` 必须正确反映内容是否变化；它返回 `true` 时不会触发更新。
- 局部刷新不是自动的：没有 `getChangePayload`，`payloads` 永远为空。
- 不要用 `notifyDataSetChanged()` 代替 `submitList`，后者才能让 DiffUtil 算出 payload。

---

## 七、`payloads` 为什么会是“双层包裹”，如何正确解析

> ❓ 提问：我没有搞懂为什么会是双层包裹，按理说应该是单层呀，`val changed = mutableListOf<String>()`。

### 结论先行

`payloads` 本身是“每个变化 item 的 payload 列表”。DiffUtil 会把 `getChangePayload` 返回的**一个对象**放进这个列表。

- `getChangePayload` 返回 `String`：`payloads = [PAYLOAD_NAME]`，单层。
- `getChangePayload` 返回 `List<String>`：`payloads = [[PAYLOAD_NAME]]`，双层。

日志里的 `[[payload_name]]` 正是因为 `getChangePayload` 返回了一个 `List<String>`。

### 两层分别是什么

```text
第一层：RecyclerView / DiffUtil 收集的 payload 列表
        ↓
payloads = [ 每个变化 item 的 payload ]
        ↓
第二层：你在 getChangePayload 里返回的 List<String>
        ↓
[ [PAYLOAD_NAME, PAYLOAD_DESC] ]
```

拆开看：

```kotlin
// getChangePayload 返回的是一个 List
val changed = mutableListOf<String>()
changed.add(PAYLOAD_NAME)
return changed

// DiffUtil 把它作为“这个 item 的 payload”放进外层列表
// 于是 Adapter 收到：
payloads == listOf(listOf(PAYLOAD_NAME))
```

### 正确解析方式

不要假设 `payloads[0]` 一定是 `String`。要兼容 `String`、`List<*>`（以及 `Bundle`）：

```kotlin
override fun onBindViewHolder(
    holder: UserViewHolder,
    position: Int,
    payloads: List<Any?>
) {
    if (payloads.isEmpty()) {
        super.onBindViewHolder(holder, position, payloads)
        return
    }

    val user = getItem(position)
    val changedKeys = mutableSetOf<String>()

    payloads.forEach { payload ->
        when (payload) {
            is String -> changedKeys.add(payload)
            is List<*> -> changedKeys.addAll(payload.filterIsInstance<String>())
            is Bundle -> {
                if (payload.getBoolean(PAYLOAD_NAME, false)) changedKeys.add(PAYLOAD_NAME)
                if (payload.getBoolean(PAYLOAD_DESC, false)) changedKeys.add(PAYLOAD_DESC)
            }
        }
    }

    if (changedKeys.isEmpty()) {
        holder.bind(user) // 完全不认识，兜底全量
        return
    }

    changedKeys.forEach { key ->
        when (key) {
            PAYLOAD_NAME -> holder.updateName(user.name)
            PAYLOAD_DESC -> holder.updateDesc(user.desc)
        }
    }
}
```

如果确定只用 `List<String>`，也可以先“拍平”：

```kotlin
val keys = payloads.flatMap { payload ->
    when (payload) {
        is String -> listOf(payload)
        is List<*> -> payload.filterIsInstance<String>()
        else -> emptyList()
    }
}
```

### 何时是单层，何时是双层

| `getChangePayload` 返回 | Adapter 收到的 `payloads` | 日志形态 |
|---|---|---|
| `PAYLOAD_NAME`（String） | `[PAYLOAD_NAME]` | `[payload_name]` |
| `listOf(PAYLOAD_NAME)` | `[[PAYLOAD_NAME]]` | `[[payload_name]]` |
| `Bundle` | `[Bundle]` | `[Bundle{...}]` |
| 多个 item 都变化 | `[payloadA, payloadB, ...]` | 每个元素对应一个 item |

### 易错点

- `payloads[0] as String` 在双层情况下会抛 `ClassCastException`。
- 不要看到 `[[...]]` 就以为是框架多包了一层；先检查自己的 `getChangePayload` 是不是返回了集合。
- 如果同时支持多种 payload 类型，务必写 `when` 分支并保留兜底全量绑定。
- `payloads` 的“外层列表”是框架行为，“内层列表”是你自己的返回值，两者职责不同。

---

## 八、payload 局部刷新到底“局部”到什么程度

> ❓ 提问：它这个只更新局部，是指只更新一个 `itemView` 的局部吗？我以为的是整个 RecyclerView 的几个 `itemView` 发生变化了，就更新那几个 `itemView`，而不是更新某一个 `itemView` 中每个控件的显示。

### 结论先行

两个层面都存在，你的理解和对话里的说法各对了一半：

1. **item 级局部**：只有内容发生变化的 item 会重新绑定，其他 item 完全不动。
2. **控件级局部**：对发生变化的 item，三参 `onBindViewHolder` 可以只更新变化的那几个控件。

payload 的真正价值在第二层；第一层是 RecyclerView + DiffUtil 自动完成的。

### 第一层：只更新变化的 item

DiffUtil 比对后，只对“同一条数据但内容不同”的 item 触发 `notifyItemChanged(position, payload)`。未变化的 item 不会被重新绑定。

所以“整个 RecyclerView 中只有变化的几个 item 被更新”这个理解是正确的。

### 第二层：item 内部只更新变化的控件

对发生变化的那几个 item，RecyclerView 调用三参 `onBindViewHolder`，并把 payload 传进来。你可以在里面只调用：

```kotlin
holder.updateName(user.name)
```

而不调用：

```kotlin
holder.bind(user) // 会重设 name、desc、监听器等
```

这样 item 内部的 `desc`、监听器、图片等都可以跳过。

### 对比表

| 操作 | 更新哪些 item | item 内部更新哪些控件 |
|---|---|---|
| `notifyDataSetChanged()` | 全部 | 全部 |
| `notifyItemChanged(position)` | 该 position | 该 item 全部（走全量 bind） |
| `notifyItemChanged(position, payload)` | 该 position | 由你在三参里决定，可只更新部分控件 |
| `submitList` + `getChangePayload` | 只有内容变化的 item | 由你在三参里决定 |

### 易错点

- “局部刷新”不等于“没有布局/测量开销”；变化的 item 仍然会重新测量、布局、绘制。
- 如果在三参的 payload 分支里调用 `holder.bind(...)`，就等于放弃了控件级局部刷新，只剩 item 级局部。
- 如果 `getChangePayload` 返回 null，变化 item 会走全量绑定；这仍然是 item 级局部，不会影响其他 item。
- 多个 item 同时变化时，每个 item 会各自收到自己的 payload，不是共用一份。

---

## 九、滑动后同一个 position 被重复 bind 是否正常

> ❓ 提问：通过日志我发现，两参 `onBindViewHolder(holder, position)` 只要滑动屏幕之后就会被执行，每个 position 会被重复绑定，这是正常的吗？和我想象中的复用不一样呀，同一个 position 之前绑定过了，重新滑动过来还走一次绑定，合理吗？

### 结论先行

正常，而且这正是 RecyclerView 的复用机制在工作。

“同一个 position 绑定过”不代表“以后不用再绑”。ViewHolder 是按“当前可见/缓存需要”复用的，position 只是数据位置；同一个 ViewHolder 可能先后显示不同 position，同一个 position 也可能在不同时间被不同 ViewHolder 绑定。

### 为什么会重复绑定

1. **滑出屏幕的 ViewHolder 会被回收**
   - 先进 `mCachedViews`（默认容量 2，按 position 保存已绑定的 holder）。
   - 超出容量后进入 `RecycledViewPool`（默认每种 viewType 5 个），进入池时会重置状态。
2. **滑回来时不一定命中“同 position 的已绑定缓存”**
   - 命中 `mCachedViews`：同 position，且已绑定，可能不重新 bind。
   - 命中 `RecycledViewPool`：只保证 viewType 相同，position 可能不同，**必须重新 bind**。
   - 缓存被挤掉 / 滑得太远：只能重新创建或从池里取，同样要 bind。
3. **预取（Prefetch）会提前绑定**
   - GapWorker 在帧间隙提前把即将进入屏幕的 item 创建/绑定好，这也会产生 bind 日志。
4. **数据更新 / 预测动画**
   - `submitList`、`notifyItemChanged`、预测动画的 pre-layout 等，都可能让某些 position 再次绑定。

补充：默认值 `mCachedViews = 2`、`RecycledViewPool` 每种 viewType 5 个、预取默认开启，是 RecyclerView 的通用机制；即使不调参数，也会出现“同一个 position 多次 bind”。

### 为什么日志里是两参被执行

如果你的三参版本在 `payloads.isEmpty()` 时调用了 `super`，那么普通滚动绑定最终会走到两参版本。所以日志里的“两参执行”本质上是一次**全量绑定**，不是框架绕过了三参。

### “复用”的正确理解

- 复用复用的是 **ViewHolder / itemView 这棵 View 树**，不是“position 与 holder 的固定绑定关系”。
- `onCreateViewHolder` 的调用次数约等于“同一时刻需要的 holder 数量”（可见 + 缓存 + 池 + 预取），与数据总条数无关。
- `onBindViewHolder` 会被反复调用，因为每次 holder 显示新数据都要重新绑定。
- 30 条数据只创建十几个 ViewHolder，是正常的稳态；它们被不同 position 轮流借用。

### 怎样减少重复绑定（可选）

```kotlin
// 小范围来回滑动：让更多滑出的 holder 保持已绑定状态
recyclerView.setItemViewCacheSize(10)

// 长列表、单类型 item：减少 onCreateViewHolder 次数
recyclerView.recycledViewPool.setMaxRecycledViews(0, 10)

// 预取默认开启，通常不需要设置；只有想关时才设 false
```

但要注意：

- 调大缓存/池会增加内存占用和稳态 holder 数量。
- 这些设置**不会减少 bind 本身的计算量**；如果 bind 里有重活（加载大图、复杂计算），应先优化 bind。
- 用 payload 局部刷新可以减少“变化时”的重复工作，但普通滚动进入屏幕仍然需要绑定。

### 易错点

- 不要把 `onCreateViewHolder` 当成“每个 position 只创建一次”的钩子。
- 不要在 `bind()` 里假设“这个 holder 之前显示的是哪个 position”。
- `bind()` 必须是幂等的：每次都要完整设置文本、图片、可见性、监听器等；不能因为“上次设置过”就跳过。
- 点击回调里优先使用 `bindingAdapterPosition`（并判断 `NO_POSITION`），不要依赖创建时捕获的 position。
- 同一个 position 多次 bind 是正常现象，不是 bug；真正异常的是 `onCreateViewHolder` 次数随数据量线性增长（通常说明没有复用）。

---

## 十、完整示例：常量、List、Bundle 三种 payload

### 10.1 常量方式（单字段）

```kotlin
companion object {
    const val PAYLOAD_NAME = "payload_name"
}

override fun getChangePayload(oldItem: User, newItem: User): Any? {
    return if (oldItem.name != newItem.name) PAYLOAD_NAME else null
}

override fun onBindViewHolder(
    holder: UserViewHolder,
    position: Int,
    payloads: List<Any?>
) {
    if (payloads.isEmpty()) {
        super.onBindViewHolder(holder, position, payloads)
        return
    }

    val user = getItem(position)
    payloads.forEach { payload ->
        if (payload == PAYLOAD_NAME) holder.updateName(user.name)
    }
}
```

### 10.2 List 方式（多字段，注意双层）

```kotlin
companion object {
    const val PAYLOAD_NAME = "payload_name"
    const val PAYLOAD_DESC = "payload_desc"
}

override fun getChangePayload(oldItem: User, newItem: User): Any? {
    val changed = mutableListOf<String>()
    if (oldItem.name != newItem.name) changed.add(PAYLOAD_NAME)
    if (oldItem.desc != newItem.desc) changed.add(PAYLOAD_DESC)
    return changed.ifEmpty { null }
}

override fun onBindViewHolder(
    holder: UserViewHolder,
    position: Int,
    payloads: List<Any?>
) {
    if (payloads.isEmpty()) {
        super.onBindViewHolder(holder, position, payloads)
        return
    }

    val user = getItem(position)
    val keys = payloads.flatMap { payload ->
        when (payload) {
            is String -> listOf(payload)
            is List<*> -> payload.filterIsInstance<String>()
            else -> emptyList()
        }
    }

    var handled = false
    keys.forEach { key ->
        when (key) {
            PAYLOAD_NAME -> {
                holder.updateName(user.name)
                handled = true
            }
            PAYLOAD_DESC -> {
                holder.updateDesc(user.desc)
                handled = true
            }
        }
    }

    if (!handled) holder.bind(user)
}
```

### 10.3 Bundle 方式（多字段，键值清晰）

```kotlin
companion object {
    const val PAYLOAD_NAME = "payload_name"
    const val PAYLOAD_DESC = "payload_desc"
}

override fun getChangePayload(oldItem: User, newItem: User): Any? {
    val payload = Bundle()
    if (oldItem.name != newItem.name) payload.putBoolean(PAYLOAD_NAME, true)
    if (oldItem.desc != newItem.desc) payload.putBoolean(PAYLOAD_DESC, true)
    return if (payload.isEmpty) null else payload
}

override fun onBindViewHolder(
    holder: UserViewHolder,
    position: Int,
    payloads: List<Any?>
) {
    if (payloads.isEmpty()) {
        super.onBindViewHolder(holder, position, payloads)
        return
    }

    val user = getItem(position)
    var handled = false

    payloads.forEach { payload ->
        if (payload is Bundle) {
            if (payload.getBoolean(PAYLOAD_NAME, false)) {
                holder.updateName(user.name)
                handled = true
            }
            if (payload.getBoolean(PAYLOAD_DESC, false)) {
                holder.updateDesc(user.desc)
                handled = true
            }
        }
    }

    if (!handled) holder.bind(user)
}
```

### 10.4 选择建议

- 单字段：常量 `String`。
- 多字段、追求可读性：`Bundle`。
- 多字段、想保持轻量：`Set<String>` 或 `List<String>`，但要正确解析双层。
- 无论哪种，都建议保留“未识别 payload → 全量 `bind`”的兜底。

---

## 十一、知识点速查表

| 知识点 | 作用 / 结论 | 易错点 |
|---|---|---|
| `android:clipToPadding="false"` | 内容可绘制/滚动到 padding 区域；padding 仍影响布局 | 不等于没有 padding；不解决遮挡，只解决裁剪 |
| `android:scrollbars="vertical"` | 显示垂直滚动条，提示可滚动 | 滚动条会淡出、不占布局空间；内容不足一屏时通常不显示 |
| `onCreateViewHolder` | 创建 ViewHolder、加载布局、“造壳” | 没有 position 参数；不要在这里绑依赖数据的监听 |
| 两参 `onBindViewHolder` | 全量绑定入口 | 三参重写后，系统不直接调用它；由三参 `super` 间接触发 |
| 三参 `onBindViewHolder` | 全量 + 局部的统一入口 | `payloads` 为空要 `super`；非空不要无条件 `bind` |
| `getChangePayload` | 告诉 DiffUtil 哪些字段变化，返回非 null 才有 payload | 不实现则 `payloads` 永远为空；只覆盖部分字段会漏更新 |
| `payloads` 双层 | 外层是框架收集的 payload 列表，内层可能是你返回的 `List` | 不要直接 `payloads[0] as String`；用 `when` / `flatten` |
| 局部刷新粒度 | item 级：只更新变化的 item；控件级：item 内只更新变化控件 | 仍会测量/布局；调用 `bind` 会退化为整条 item 更新 |
| 重复 bind | 滑动、回收、缓存未命中、预取、数据更新都会导致重复绑定 | 正常现象；`bind` 必须幂等，不能依赖旧状态 |
| ViewHolder 复用 | 复用 View 树，不是固定“position ↔ holder”关系 | `onCreateViewHolder` 次数约等于可见 + 缓存/池，不是数据条数 |
| `position` vs `bindingAdapterPosition` | 点击时优先用后者动态取位置 | 判断 `NO_POSITION`；不要用创建时捕获的旧 position |
| 标记方式选择 | 单字段用 `String`；多字段用 `Bundle` / `Set` / `List` | `Bundle` 写法注意 `changed` 变量名与 `ifEmpty` 误用 |
| 兜底策略 | 未识别的 payload 回退到全量 `bind` | 避免新增字段后局部刷新漏更新 |

---

## 十二、一句话总结

- `clipToPadding="false"` 让内容能滚进 padding，视觉更连贯；`scrollbars="vertical"` 只是显示滚动条。
- 点击监听依赖数据，放在 `bind()`；`onCreateViewHolder` 只负责造壳。
- 两参和三参是重载；系统统一走三参，`payloads` 为空时 `super` 到两参做全量绑定。
- `getChangePayload` 是局部刷新的开关；返回 `List` 会出现双层 `payloads`，解析时要拆层。
- 局部刷新既是“只更新变化的 item”，也是“item 内只更新变化的控件”。
- 滑动后同一个 position 重复 bind 是正常的 ViewHolder 复用/缓存/预取行为，不是 bug。
