package com.practice.listpage

data class User(
    val id: Long,
    val name: String,
    val desc: String
)

data class UserChanged(
    val nameChanged: Boolean,
    val descChanged: Boolean
)
