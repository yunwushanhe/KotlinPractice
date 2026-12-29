package com.practice.listpage

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.Toast
import androidx.annotation.UiThread
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.practice.listpage.nested.NestedRecyclerViewActivity

class MainActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: UserAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        findViewById<Button>(R.id.btnOpenNested).setOnClickListener {
            startActivity(Intent(this, NestedRecyclerViewActivity::class.java))
        }

        recyclerView = findViewById(R.id.recyclerView)

        // 1. 先设置 LayoutManager
        recyclerView.layoutManager = LinearLayoutManager(this)

        // 2. 创建 Adapter（带点击回调）
        adapter = UserAdapter(
            onItemClick = { user ->
                Toast.makeText(this, "点击：${user.name}", Toast.LENGTH_SHORT).show()
            },
            onItemLongClick = { user ->
                Toast.makeText(this, "长按：${user.name}", Toast.LENGTH_SHORT).show()
                true
            }
        )
        recyclerView.adapter = adapter

        // 3. 固定高度时开启，可减少测量开销（内容不变高才可开启）
        recyclerView.setHasFixedSize(true)

        // 4. 分割线
        recyclerView.addItemDecoration(
            DividerItemDecoration(this, DividerItemDecoration.VERTICAL)
        )

        // 5. 首次数据
        adapter.submitList(createData())

        // 演示：5 秒后只改第 3 个用户的 name，触发局部刷新
        recyclerView.postDelayed({
            val target3 = adapter.currentList[2]
            val target5 = adapter.currentList[4]
            refreshNameMultiple(
                mapOf(
                    target3 to "用户 3（已改名）",
                    target5 to "用户 5（已改名）")
            )
        }, 4000)

        recyclerView.postDelayed({
            val target = adapter.currentList[6]
            refreshName(target, "用户 7（已改名）")
        }, 6000)

        recyclerView.postDelayed({
            val target = adapter.currentList[8]
            refreshName(target, "用户 9（已改名）")
        }, 8000)

        recyclerView.postDelayed({
            val target10 = adapter.currentList[9]
            val target11 = adapter.currentList[10]
            refreshName(target10, "用户 10（已改名）") // 这个改动没有生效，应该是 submitList 太密集了
            refreshName(target11, "用户 11（已改名）")
        }, 10000)


    }

    private fun createData(): List<User> =
        // 这个map的作用是将原本 (1..30) 这个集合中的 Int 类型转换成 User 类型，最终得到的还是一个List集合
        (1..30).map {
            User(
                id = it.toLong(),
                name = "用户 $it",
                desc = "这是第 $it 个用户描述信息！"
            )
        }

    @UiThread
    private fun refreshName(user: User, newName: String) {
        val newList = adapter.currentList.map {
            if (it.id == user.id) it.copy(name = newName) else it
        }
        adapter.submitList(newList) // ★ DiffUtil 检测 name 变化 → payload = PAYLOAD_NAME
    }

    @UiThread
    private fun refreshNameMultiple(userMap: Map<User, String>) {
        val newList = adapter.currentList.map {
            if (userMap.contains(it)) {
                val newName = userMap[it]
                if(newName != null) it.copy(name = newName) else it
                // if(userMap[it] != null) it.copy(name = userMap[it]) // 这么写通过不了空语法的检查
            } else it
        }
        adapter.submitList(newList)
    }
}