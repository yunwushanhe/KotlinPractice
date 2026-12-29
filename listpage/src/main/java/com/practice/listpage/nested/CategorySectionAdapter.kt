package com.practice.listpage.nested

import android.os.Parcelable
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.practice.listpage.databinding.ItemCategorySectionBinding

/**
 * 外层纵向 RecyclerView 的 Adapter。
 * 每个 Item 代表一个分类楼层，内部嵌套一个横向 RecyclerView。
 *
 * 嵌套优化要点：
 * 1. 所有内层 RecyclerView 共享同一个 RecycledViewPool，减少 ViewHolder 重复创建。
 * 2. 设置 initialPrefetchItemCount，让 GapWorker 在外层滑动时提前预取内层卡片。
 * 3. 按 sectionId 保存/恢复内层横向滚动位置，避免 ViewHolder 复用后滚动位置错乱。
 * 4. 关闭内层 isNestedScrollingEnabled，避免与外层产生多余的嵌套滚动事件分发。
 */
class CategorySectionAdapter(
    private val onSeeAllClick: (CategorySection) -> Unit,
    private val onItemClick: (CategorySection, RecommendItem) -> Unit,
    private val onFavoriteClick: (CategorySection, RecommendItem) -> Unit
) : ListAdapter<CategorySection, CategorySectionAdapter.SectionViewHolder>(DIFF) {

    // 1. 所有楼层的横向列表共享同一个回收池
    private val sharedViewPool = RecyclerView.RecycledViewPool().apply {
        setMaxRecycledViews(0, 16)
    }

    // 3. 记录每个分类楼层的横向滚动位置
    private val scrollStates = mutableMapOf<Long, Parcelable>()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SectionViewHolder {
        val binding = ItemCategorySectionBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return SectionViewHolder(binding)
    }

    override fun onBindViewHolder(holder: SectionViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    override fun onViewRecycled(holder: SectionViewHolder) {
        super.onViewRecycled(holder)
        holder.saveScrollState()
    }

    inner class SectionViewHolder(
        private val binding: ItemCategorySectionBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        private var currentSection: CategorySection? = null

        private val innerLayoutManager = LinearLayoutManager(
            binding.root.context,
            RecyclerView.HORIZONTAL,
            false
        ).apply {
            // 2. 开启内层预取，一屏大概展示 3~4 张卡片
            initialPrefetchItemCount = 4
        }

        private val innerAdapter = RecommendItemAdapter(
            onItemClick = { item ->
                currentSection?.let { section -> onItemClick(section, item) }
            },
            onFavoriteClick = { item ->
                currentSection?.let { section -> onFavoriteClick(section, item) }
            }
        )

        init {
            binding.rvHorizontalItems.apply {
                layoutManager = innerLayoutManager
                adapter = innerAdapter
                setRecycledViewPool(sharedViewPool)
                setHasFixedSize(true)
                // 4. 横向内层不需要参与纵向外层的 NestedScrolling
                isNestedScrollingEnabled = false
            }
        }

        fun bind(section: CategorySection) {
            // 复用前先保存上一个楼层的滚动位置
            if (currentSection != null && currentSection?.id != section.id) {
                saveScrollState()
            }
            currentSection = section

            binding.tvSectionTitle.text = section.title
            binding.tvSectionSubtitle.text = section.subtitle
            binding.tvSeeAll.setOnClickListener { onSeeAllClick(section) }

            val savedState = scrollStates[section.id]
            innerAdapter.submitList(section.items) {
                if (savedState != null) {
                    innerLayoutManager.onRestoreInstanceState(savedState)
                } else {
                    innerLayoutManager.scrollToPositionWithOffset(0, 0)
                }
            }
        }

        fun saveScrollState() {
            val sectionId = currentSection?.id ?: return
            val state = innerLayoutManager.onSaveInstanceState() ?: return
            scrollStates[sectionId] = state
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<CategorySection>() {
            override fun areItemsTheSame(
                oldItem: CategorySection,
                newItem: CategorySection
            ): Boolean = oldItem.id == newItem.id

            override fun areContentsTheSame(
                oldItem: CategorySection,
                newItem: CategorySection
            ): Boolean = oldItem == newItem
        }
    }
}
