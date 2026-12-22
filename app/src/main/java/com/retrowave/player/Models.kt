package com.retrowave.player

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val coverUrl: String?,
    val url: String,
    val durationSec: Int,
    val addedSec: Long,
    val folder: String,
)

data class Playlist(val name: String, val ids: List<String>)

/** Название встроенного плейлиста для кнопки «сердце». */
const val FAVORITES = "Избранное"

/** Начало id трека, открытого из другого приложения: в библиотеке его нет. */
const val EXTERNAL_PREFIX = "ext_"

enum class SortKey(val label: String) {
    TITLE("По названию"),
    ARTIST("По исполнителю"),
    DURATION("По длительности"),
    ADDED("По дате добавления"),
}
