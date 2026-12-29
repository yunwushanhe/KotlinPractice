# Kotlin 构造函数、继承与初始化顺序（结合 RecyclerView.Adapter / ViewHolder）

> 来源：DeepSeek 分享对话 `https://chat.deepseek.com/share/00wey8mkxn9kgcdqgk`
> 整理说明：对话文本由无头浏览器提取，代码缩进已还原。末尾几个问题在提取稿中被截断，相关章节按 Kotlin 语言规则补全，并用“补充”标出。

---

## 目录

- [一、块体函数必须有 return：为什么 `areItemsTheSame` 那样写会报错](#一块体函数必须有-return为什么-areitemsthesame-那样写会报错)
- [二、`class UserViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView)` 两个括号分别是什么](#二-class-userviewholderitemview-view--recyclerviewviewholderitemview-两个括号分别是什么)
- [三、`class UserAdapter() : ListAdapter<User, ...>(DIFF)` 的三处括号](#三-class-useradapter--listadapteruser-viewholderdiff-的三处括号)
- [四、`ViewHolder` 是抽象类吗？空括号调用父构造会怎样](#四-viewholder-是抽象类吗空括号调用父构造会怎样)
- [五、`itemView` 到底是子类的参数还是父类的属性（同名遮蔽）](#五-itemview-到底是子类的参数还是父类的属性同名遮蔽)
- [六、父类构造的实参能传什么？普通成员变量行不行](#六父类构造的实参能传什么普通成员变量行不行)
- [七、初始化顺序：子类一定在父类之后](#七初始化顺序子类一定在父类之后)
- [八、`val myView` 和“先计算再传给父类”能不能做](#八-val-myview-和先计算再传给父类能不能做)
- [九、知识点速查表](#九知识点速查表)

---

## 一、块体函数必须有 return：为什么 `areItemsTheSame` 那样写会报错

> ❓ 提问：`override fun areItemsTheSame(oldItem: User, newItem: User): Boolean { oldItem.id == newItem.id }` 这么写什么会报错吗？

### 结论

**会编译报错，报错原因是整个函数缺 `return`，不是那行比较表达式语法错误。**

```text
A 'return' expression required in a function with a block body ('{...}')
```

### 解释

Kotlin 中：

- **单表达式函数**（用 `=`）可以把最后一个表达式隐式作为返回值；
- **块体函数**（用 `{ ... }`）必须**显式 `return`**，即使只有一行表达式。

那行 `oldItem.id == newItem.id` 本身是一个合法的“表达式语句”，和 `a = b`、`foo()` 一样可以单独存在；编译器会求值然后丢弃结果。Kotlin 通常不警告“表达式结果没用”，所以它静默通过，问题只出在函数级别没有 `return`。

### 用户纠正与进一步澄清

> ❓ 提问：但是赋值语句可以这么写（`fun foo() { val a = 1 }`），为什么这个不行？

关键区别在于**函数声明的返回类型**：

- `fun foo() { val a = 1 }` 返回 `Unit`，不需要 `return`；
- `areItemsTheSame(...): Boolean` 声明返回 `Boolean`，块体里就必须 `return`。

所以准确说法是：

| 说法 | 是否正确 |
|---|---|
| “这行 `oldItem.id == newItem.id` 语法错误” | ❌ 不对，这行是合法语句 |
| “函数块体缺 return，整体编译报错” | ✅ 正确 |
| “表达式语句不能单独存在” | ❌ 不对，可以单独存在，只是结果被丢弃 |

### 正确写法（任选其一）

```kotlin
// 单表达式函数（最简洁）
override fun areItemsTheSame(oldItem: User, newItem: User): Boolean =
    oldItem.id == newItem.id

// 块体函数（必须 return）
override fun areItemsTheSame(oldItem: User, newItem: User): Boolean {
    return oldItem.id == newItem.id
}
```

### 易错点

- `areItemsTheSame` 的语义：判断两个 item 是否是**同一个实体**（通常比较唯一 ID）。返回 `true` 时后续不会调用 `areContentsTheSame` 比对内容。比较 `id` 是正确用法。
- `==` 等价于 `equals`，`Long` / `String` 等都没问题；可空类型也能编译通过，一般也没问题。

---

## 二、`class UserViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView)` 两个括号分别是什么

> ❓ 提问：这个写法中，`class UserViewHolder(itemView: View): RecyclerView.ViewHolder(itemView)` 为什么继承的那个括号也要填？填的变量就是前一个括号传进来的吗？

### 结论

**是的，第二个括号里的 `itemView` 就是第一个括号声明的那个主构造参数。**

```kotlin
class UserViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView)
//                  ↑ 主构造函数参数声明          ↑ 父类构造器调用实参
```

### 两个括号的分工

| 位置 | 含义 |
|---|---|
| `(itemView: View)` | **声明**主构造参数：有一个叫 `itemView`、类型为 `View` 的参数 |
| `RecyclerView.ViewHolder(itemView)` | **调用父类构造器**，把 `itemView` 作为实参传进去 |

### 为什么必须调用

`RecyclerView.ViewHolder` **没有无参构造器**，要求必须传入一个 `View`。所以子类继承时必须显式调用并传参：

```kotlin
// 报错：父类没有无参构造
class UserViewHolder(itemView: View) : RecyclerView.ViewHolder()

// 正确
class UserViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView)
```

### 参数名不必相同

父类构造实参不必和子类参数同名，也不一定非得传子类的参数，只是这里恰好同名且直接透传：

```kotlin
class UserViewHolder(v: View) : RecyclerView.ViewHolder(v)   // 名字不同也 OK
```

---

## 三、`class UserAdapter() : ListAdapter<User, ...>(DIFF)` 的三处括号

> ❓ 提问：`class UserAdapter(): ListAdapter<User, UserAdapter.UserViewHolder>(DIFF)` 这个又是怎么回事？

### 1. `UserAdapter()` 空括号

可以省略，写成 `class UserAdapter : ListAdapter<...>(DIFF)` 完全一样。表示“主构造函数没有参数”，写 `()` 没实际意义（IDE 有时自动生成，无害但可删）。

### 2. `ListAdapter<User, UserAdapter.UserViewHolder>` 泛型参数

`ListAdapter` 定义大致是：

```kotlin
abstract class ListAdapter<T, VH : RecyclerView.ViewHolder>(
    diffCallback: DiffUtil.ItemCallback<T>
) : RecyclerView.Adapter<VH>()
```

- `T` = 列表 item 的数据类型 → `User`
- `VH` = ViewHolder 类型 → `UserAdapter.UserViewHolder`

`UserAdapter.UserViewHolder` 用点号是因为它是 `UserAdapter` 的 `inner class`（内部类），全限定名就是 `外部类.内部类`。

### 3. `(DIFF)` 父类构造器实参

和 `ViewHolder(itemView)` 完全同理：调用父类 `ListAdapter` 的构造器，传入 `DIFF` 作为 `diffCallback`。`ListAdapter` 需要它才能在 `submitList` 时做差分更新。

`DIFF` 定义在 `companion object` 里，属于类级别，**不依赖实例**，实例构造阶段能安全访问。

### 顺带的代码提醒

- `onBindViewHolder(holder, position)` 里是 `TODO()` → 运行到绑定时抛 `NotImplementedError` 崩溃，记得实现。
- 三参 `onBindViewHolder` 只调 `super` 没问题，但要用 `PAYLOAD_NAME` 做局部刷新就得在这里判断 payload。
- `inner class` 是因为要访问外部类成员；不需要的话可去掉 `inner` 改成普通 `class`，更轻量。

---

## 四、`ViewHolder` 是抽象类吗？空括号调用父构造会怎样

> ❓ 提问：`UserViewHolder` 继承的是 `RecyclerView` 内部的一个抽象类 `ViewHolder` 吗？只要往 `()` 里面写入变量就是在调用父构造函数吗，没有写入就没有调用父构造函数吗？

### 结论

- **是的**，`RecyclerView.ViewHolder` 是 `public abstract class`，继承它必须调用其构造函数。
- **冒号后类名旁的括号就是父类构造器的实参列表**。
  - 写入变量：调用父类构造器并传值，如 `ViewHolder(itemView)`。
  - 空括号 `()`：**同样是在调用父类构造器**，只是调用的是父类的**无参构造器**。前提是父类确实有无参构造器；`ViewHolder` 没有，所以写 `ViewHolder()` 会直接编译报错。

Kotlin 规定：子类有主构造函数时，基类必须在那里就地初始化。

---

## 五、`itemView` 到底是子类的参数还是父类的属性（同名遮蔽）

> ❓ 提问：你说下面 `itemView.findViewById` 用的是父类 `itemView` 这个变量，而不是 `UserViewHolder` 的主构造参数 `itemView`，怎么区分？不把参数名取成一样举个例子，同时这两个变量各自的作用是什么？

```kotlin
inner class UserViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
    val nameText: TextView = itemView.findViewById(R.id.tvName)
}
```

### 结论

`itemView.findViewById(...)` 里的 `itemView` 用的是**父类 `ViewHolder` 的属性**，不是子类主构造参数。

### 如何区分

Kotlin 中主构造参数如果**不加 `val` / `var`**（如 `class UserViewHolder(itemView: View)`），它**仅仅是参数，不是类的属性**，作用域仅限于构造函数本身（以及调用父类构造器时），在类的其他方法或属性初始化器里无法直接访问。

父类 `RecyclerView.ViewHolder` 接收这个 View 后，把它存为自己的一个 `public final` 属性 `itemView`。所以在 `UserViewHolder` 内部写的 `itemView`，编译器解析到的是父类那个可访问的属性。

### 参数名不同的例子（更清楚）

```kotlin
inner class UserViewHolder(v: View) : RecyclerView.ViewHolder(v) {
    // 这里不能用 v，因为 v 只是构造参数，作用域已结束
    // 只能用父类继承来的 itemView 属性
    val nameText: TextView = itemView.findViewById(R.id.tvName)
}
```

如果想在子类里自己存一份引用，得加 `val`：

```kotlin
inner class UserViewHolder(val myView: View) : RecyclerView.ViewHolder(myView)
```

但通常没必要，父类的 `itemView` 已经够用。

### 各自作用（一个形象的类比）

| | 作用 |
|---|---|
| 子类构造参数 `itemView` | “临时快递员”：把外面创建的 View 递送给父类构造器 |
| 父类属性 `itemView` | “长期仓库”：父类存下来，供整个类后续使用（如 `findViewById`） |

---

## 六、父类构造的实参能传什么？普通成员变量行不行

> ❓ 提问：`(DIFF)` 这个括号是在调用父类 `ListAdapter` 的构造函数，传入的变量可以不是子类的构造参数，而是子类的其他变量吗？普通成员变量可以吗？

### 结论

**可以不是子类的构造参数，但“普通实例成员变量”风险很大，取决于初始化顺序。**

### 可以安全传的

- 构造参数（如 `itemView`）
- `companion object` 里的常量 / 单例（如 `DIFF`）
- 字面量或直接 new 出来的对象

### 不要传的

```kotlin
class MyAdapter : ListAdapter<User, VH>(myNormalMember)  // ❌ 危险
```

`myNormalMember` 是子类的**普通实例属性**（`private val myNormalMember = ...`）时，父类构造器执行的那一刻，子类的属性初始化还没发生，它还是默认值（如 `null`），传进去父类会拿到空引用或错误值。

`DIFF` 之所以安全，是因为它在 `companion object` 里，属于类级别，跳出了实例初始化顺序的限制。

---

## 七、初始化顺序：子类一定在父类之后

> ❓ 提问：子类实例的初始化一定在父类实例初始化后面吗？

### 结论

**是的，严格在父类之后。**

顺序：

1. **父类构造器**执行（包括父类的属性初始化、init 块）
2. **子类属性初始化**和 **init 块**执行
3. **子类构造器体**（如果有）执行

因此，任何在子类属性初始化器或 init 块里才能准备好的值，都不能安全地用在父类构造器的实参里。

---

## 八、`val myView` 和“先计算再传给父类”能不能做

> ❓ 提问：在子类构造函数里面声明的那些属性也可以吗？初始化顺序也是在父类前面吗？在里面定义函数、执行代码计算结果再次传入父类可以吗？也就是说像 `class UserViewHolder(val myView: View) : RecyclerView.ViewHolder(myView)` 这种是不能传入父构造的吗？

### 结论（补充：源文本在此处截断，以下按 Kotlin 通用规则整理）

- **子类属性（含主构造里的 `val` 属性）的赋值发生在父类构造器执行之后**，所以不能指望“先在子类里算好，再传给父类构造”。
- `class UserViewHolder(val myView: View) : RecyclerView.ViewHolder(myView)` **是可以编译的**：这里传给父类的是**主构造参数 `myView` 的值**（参数在调用父类构造时已可用），而不是“子类属性初始化完成后的值”。
- 但父类构造执行时，子类属性 `myView` 的初始化（作为属性存储）尚未完成；由于 `val myView` 与主构造参数同名且来自同一入参，父构造拿到的仍是那个入参值，不会是 `null`。
- 真正危险的是**先定义普通成员、在 init 块里计算、再想传给父类**——这不可能，因为父类构造先执行。
- 如果确实需要“计算后再传给父类”，正确做法是把计算放到**父类构造参数列表的表达式**里（例如传构造参数或 companion 里的函数结果），或让调用方在外部算好再作为构造参数传入。

---

## 九、知识点速查表

| 问题 | 结论 |
|---|---|
| 块体函数只有一行表达式 | 必须 `return`，或用 `=` 单表达式写法 |
| 表达式语句单独存在 | 合法，只是结果被丢弃；不会因此报错 |
| `UserViewHolder(itemView) : ViewHolder(itemView)` | 第一个括号声明主构造参数，第二个括号调用父类构造并传参 |
| 两个括号里的 `itemView` 是同一个吗 | 是；但类体内可见的 `itemView` 是父类的属性 |
| 主构造参数不加 `val/var` | 只是参数，不是属性，类体内不可访问 |
| `ViewHolder` 是抽象类吗 | 是，且没有无参构造，必须传 `View` |
| 空括号 `ViewHolder()` | 调用父类无参构造；`ViewHolder` 没有，会报错 |
| 父类构造实参能传普通成员吗 | 尽量不传，子类成员初始化在父类构造之后 |
| `DIFF` 为什么安全 | 在 `companion object`，类级别，不依赖实例 |
| 初始化顺序 | 父类构造 → 子类属性/init → 子类构造体 |
| `inner class` | 可访问外部类成员；不需要时可去掉 |
| `TODO()` | 运行到会抛 `NotImplementedError`，必须实现 |
