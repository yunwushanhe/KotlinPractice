package com.practice.listpage.nested

import androidx.annotation.ColorInt

data class RecommendItem(
    val id: Long,
    val title: String,
    val subtitle: String,
    val rating: String,
    val tag: String,
    @param:ColorInt val accentColor: Int,
    val isFavorite: Boolean = false
)

data class CategorySection(
    val id: Long,
    val title: String,
    val subtitle: String,
    val items: List<RecommendItem>
)
