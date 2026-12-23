package com.example.rule34video.data

data class VideoItem(
    val id: String,
    val title: String,
    val url: String,
    val thumbnail: String,
    val duration: String,
    val rating: String,
    val views: String,
    val comments: String,
    val submitted: String,
    val isFuta: Boolean,
    val hasSound: Boolean,
    val previewUrl: String = ""
)