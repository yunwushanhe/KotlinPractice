/**
 * Copyright (c) 2025 - CARThunder
 * All Rights Reserved by Chengdu CARThunder Intelligent Technology Co., LTD and its affiliates.
 * You may not use, copy, distribute, modify, transmit in any form this file
 * except in compliance with CARThunder in writing by applicable law.
 */
package com.practice.listpage

import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView

/**
 * 不要在 onCreateViewHolder 里用 position（那时 position 不可靠，且复用后错乱）
 * 构造参数是指定传入回调函数
 * 职责分离：创建 View 与绑定数据/逻辑应分开
 * onCreateViewHolder：创建 View、初始化控件引用（findViewById 只做一次）
 * onBindViewHolder / bind()：设置文本、图片、以及依赖数据的交互逻辑（点击监听）
 */
class UserAdapter(
    private val onItemClick: (User) -> Unit,
    private val onItemLongClick : (User) -> Boolean = { false }
): ListAdapter<User, UserAdapter.UserViewHolder>(DIFF) {

    // 实现这个函数就是为 RecyclerView 设定对应的item布局，
    // onCreateViewHolder 只负责创建 ViewHolder 和加载布局，此时还没有绑定任何数据。
    // 这个函数只在 ViewHolder 首次创建时调用，之后复用不会再次调用，position 不可靠，且复用后错乱
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): UserViewHolder {
        Log.d(TAG, "onCreateViewHolder viewType=$viewType")
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_user, parent, false)
        return UserViewHolder(view)
    }

    // 实现这个函数的作用就是为每个 ViewHolder 绑定对应展示的数据(只能绑定一个数据)
    override fun onBindViewHolder(holder: UserViewHolder, position: Int) {
        Log.d(TAG, "全量绑定 position=$position holder=${holder.hashCode()}")
        holder.bind(getItem(position))
    }

    override fun onBindViewHolder(holder: UserViewHolder, position: Int, payloads: List<Any?>) {
        if (payloads.isEmpty()) {
            // 走这个 item 全量刷新的方式：不管这个item里面的控件变没变，直接全量重新设置一遍值。
            super.onBindViewHolder(holder, position, payloads) // 点进去看你会发现里面就是直接调用两参的 onBindViewHolder
        } else {
            Log.d(TAG, "局部刷新 position=$position payloads=$payloads")
            // 走这个 item 局部刷新的方式：只更这个item内部被改变了的控件，避免整个 item 重绘闪烁。
            val user = getItem(position)
            var handled = false
            payloads.forEach { payload ->
                val keys = when(payload) {
                    is String -> listOf(payload)
                    is List<*> -> payload.filterIsInstance<String>()
                    else -> emptyList()
                }
                keys.forEach { key ->
                    when(key) {
                        PAYLOAD_NAME -> {
                            holder.updateName(user.name)
                            handled = true
                            Log.d(TAG, "PAYLOAD_NAME")
                        }
                        PAYLOAD_DESC -> {
                            holder.updateDesc(user.desc)
                            handled = true
                            Log.d(TAG, "PAYLOAD_DESC")
                        }
                    }
                }
            }
            // 兜底：遇到不认识的 payload，回退全量绑定全量刷新的方式，避免漏更新
            if (!handled) {
                holder.bind(user)
                Log.d(TAG, "未识别 payload，兜底全量绑定")
            }
        }
    }

    inner class UserViewHolder(itemView: View): RecyclerView.ViewHolder(itemView) {
        private val ivIcon: ImageView = itemView.findViewById(R.id.ivIcon)
        private val tvName: TextView = itemView.findViewById(R.id.tvName)
        private val tvDesc: TextView = itemView.findViewById(R.id.tvDesc)

        fun bind(user: User) {
            tvName.text = user.name
            tvDesc.text = user.desc
            // 点击：在这里设置（不要写在 onCreateViewHolder 里，因为执行 onCreateViewHolder 时还没有绑定数据）
            tvName.setOnClickListener { onItemClick(user) }
            tvDesc.setOnLongClickListener { onItemLongClick(user) }
        }

        // 供 payload 局部刷新使用
        fun updateName(name: String) { tvName.text = name }
        fun updateDesc(desc: String) { tvDesc.text = desc }
    }

    companion object {
        private const val TAG = "UserAdapter"

        private val DIFF = object: DiffUtil.ItemCallback<User>() {
            // 是否是"同一条数据"
            override fun areItemsTheSame(oldItem: User, newItem: User): Boolean =
                oldItem.id == newItem.id

            // 内容是否完全一致（data class 的 equals）
            override fun areContentsTheSame(oldItem: User, newItem: User): Boolean =
                oldItem == newItem

            // ★ 新增：告诉 DiffUtil "同一条数据但内容变了时，哪些字段变了"
            override fun getChangePayload(oldItem: User, newItem: User): Any? {
                val changed = mutableListOf<String>()
                if (oldItem.name != newItem.name) changed.add(PAYLOAD_NAME)
                if (oldItem.desc != newItem.desc) changed.add(PAYLOAD_DESC)
                // 返回类型使用 UserChanged 这种会好很多
                return changed.ifEmpty { null }
            }
        }

        const val PAYLOAD_NAME = "payload_name"
        const val PAYLOAD_DESC = "payload_desc"
    }
}