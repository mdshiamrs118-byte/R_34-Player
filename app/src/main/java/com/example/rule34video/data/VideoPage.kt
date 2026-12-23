package com.example.rule34video.data

data class VideoPage(
    val title: String,
    val stats: String,
    val about: String,
    val uploader: String,
    val uploaderUrl: String,
    val avatar: String,
    val duration: String,
    val characters: List<String>,
    val artists: List<String>,
    val categories: List<String>,
    val tags: List<String>,
    val streams: List<Stream>,
    val related: List<VideoItem>
)
