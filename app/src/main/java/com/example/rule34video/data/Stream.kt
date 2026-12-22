package com.example.rule34video.data

data class Stream(val quality: Int, val url: String) {
    val label get() = if (quality > 0) "${quality}p" else "Default"
}
