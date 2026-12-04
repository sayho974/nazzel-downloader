package com.sayho.sayload.data

data class ChannelInfo(
    val name: String,
    val url: String,
    val thumbnail: String? = null,
    val subscribers: Long = 0
)
