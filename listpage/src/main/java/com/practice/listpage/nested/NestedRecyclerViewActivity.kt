package com.practice.listpage.nested

import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.practice.listpage.databinding.ActivityNestedRecyclerBinding

/**
 * 嵌套 RecyclerView 示例页面：
 * 模拟应用商店 / 内容推荐首页的「纵向分类楼层 + 横向推荐卡片」结构。
 */
class NestedRecyclerViewActivity : AppCompatActivity() {

    private lateinit var binding: ActivityNestedRecyclerBinding
    private lateinit var sectionAdapter: CategorySectionAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityNestedRecyclerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupToolbar()
        setupRecyclerView()
        sectionAdapter.submitList(createMockSections())
    }

    private fun setupToolbar() {
        binding.toolbar.setNavigationOnClickListener { finish() }
    }

    private fun setupRecyclerView() {
        sectionAdapter = CategorySectionAdapter(
            onSeeAllClick = { section ->
                Toast.makeText(
                    this,
                    "查看「${section.title}」全部 ${section.items.size} 项",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onItemClick = { section, item ->
                Toast.makeText(
                    this,
                    "[${section.title}] 点击了：${item.title}",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onFavoriteClick = { section, item ->
                toggleFavorite(section.id, item.id)
            }
        )

        binding.rvSections.apply {
            layoutManager = LinearLayoutManager(this@NestedRecyclerViewActivity)
            adapter = sectionAdapter
            setHasFixedSize(true)
        }
    }

    private fun toggleFavorite(sectionId: Long, itemId: Long) {
        val updatedSections = sectionAdapter.currentList.map { section ->
            if (section.id != sectionId) {
                section
            } else {
                val updatedItems = section.items.map { item ->
                    if (item.id == itemId) item.copy(isFavorite = !item.isFavorite) else item
                }
                section.copy(items = updatedItems)
            }
        }
        sectionAdapter.submitList(updatedSections)
    }

    private fun createMockSections(): List<CategorySection> {
        val definitions = listOf(
            Triple("热门精选", "本周下载与口碑双高", "#3F51B5"),
            Triple("效率工具", "专注、笔记与任务管理", "#00897B"),
            Triple("精选游戏", "独立佳作与休闲益智", "#E53935"),
            Triple("学习提升", "语言、编程与思维训练", "#FB8C00"),
            Triple("创意设计", "修图、剪辑与矢量绘图", "#8E24AA"),
            Triple("影音娱乐", "播客、音乐与高清视频", "#1E88E5"),
            Triple("生活服务", "出行、饮食与健康习惯", "#43A047"),
            Triple("开发者推荐", "调试、文档与效率插件", "#546E7A")
        )

        var nextItemId = 1L
        return definitions.mapIndexed { sectionIndex, (title, subtitle, colorHex) ->
            val baseColor = Color.parseColor(colorHex)
            val items = (1..10).map { itemIndex ->
                val ratingValue = 4.2 + ((sectionIndex + itemIndex) % 8) * 0.1
                RecommendItem(
                    id = nextItemId++,
                    title = "$title $itemIndex",
                    subtitle = "精选推荐第 $itemIndex 项",
                    rating = String.format("★ %.1f", ratingValue),
                    tag = if (itemIndex % 3 == 0) "编辑推荐" else "免费",
                    accentColor = adjustColorBrightness(baseColor, itemIndex)
                )
            }
            CategorySection(
                id = (sectionIndex + 1).toLong(),
                title = title,
                subtitle = subtitle,
                items = items
            )
        }
    }

    private fun adjustColorBrightness(color: Int, index: Int): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[2] = (0.65f + (index % 4) * 0.08f).coerceAtMost(0.95f)
        return Color.HSVToColor(hsv)
    }
}
