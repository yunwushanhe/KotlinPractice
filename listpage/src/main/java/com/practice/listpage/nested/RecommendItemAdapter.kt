package com.practice.listpage.nested

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.practice.listpage.databinding.ItemRecommendCardBinding

/**
 * 内层横向 RecyclerView 的 Adapter，展示单个分类楼层下的推荐卡片。
 */
class RecommendItemAdapter(
    private val onItemClick: (RecommendItem) -> Unit,
    private val onFavoriteClick: (RecommendItem) -> Unit
) : ListAdapter<RecommendItem, RecommendItemAdapter.ItemViewHolder>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ItemViewHolder {
        val binding = ItemRecommendCardBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ItemViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ItemViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    override fun onBindViewHolder(
        holder: ItemViewHolder,
        position: Int,
        payloads: MutableList<Any>
    ) {
        if (payloads.isEmpty()) {
            super.onBindViewHolder(holder, position, payloads)
            return
        }
        val item = getItem(position)
        val hasFavoritePayload = payloads.any { it == PAYLOAD_FAVORITE }
        if (hasFavoritePayload) {
            holder.bindFavorite(item)
        } else {
            holder.bind(item)
        }
    }

    inner class ItemViewHolder(
        private val binding: ItemRecommendCardBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: RecommendItem) {
            binding.viewCover.setBackgroundColor(item.accentColor)
            binding.tvTag.text = item.tag
            binding.tvTitle.text = item.title
            binding.tvSubtitle.text = item.subtitle
            binding.tvRating.text = item.rating
            bindFavorite(item)
            binding.root.setOnClickListener { onItemClick(item) }
        }

        fun bindFavorite(item: RecommendItem) {
            binding.tvFavorite.text = if (item.isFavorite) "★ 已收藏" else "☆ 收藏"
            binding.tvFavorite.setOnClickListener { onFavoriteClick(item) }
        }
    }

    companion object {
        private const val PAYLOAD_FAVORITE = "payload_favorite"

        private val DIFF = object : DiffUtil.ItemCallback<RecommendItem>() {
            override fun areItemsTheSame(oldItem: RecommendItem, newItem: RecommendItem): Boolean =
                oldItem.id == newItem.id

            override fun areContentsTheSame(
                oldItem: RecommendItem,
                newItem: RecommendItem
            ): Boolean = oldItem == newItem

            override fun getChangePayload(oldItem: RecommendItem, newItem: RecommendItem): Any? {
                return if (oldItem.isFavorite != newItem.isFavorite) {
                    PAYLOAD_FAVORITE
                } else {
                    null
                }
            }
        }
    }
}
