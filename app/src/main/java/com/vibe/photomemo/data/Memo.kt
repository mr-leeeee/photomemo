package com.vibe.photomemo.data

import kotlinx.serialization.Serializable

@Serializable
data class Entry(
    val id: String,
    val photo: String,
    val thumb: String? = null,
    val takenAt: Long,
    val recordedAt: Long,
    val lat: Double? = null,
    val lng: Double? = null,
    val place: String = "",
    val note: String = "",
    val seriesId: String? = null,
    /** camera: 앱에서 촬영, import: 갤러리에서 가져옴 */
    val source: String = "camera",
    /** 겹쳐보기에서 기준 사진 위에 맞춘 위치(화면 대비 비율)·배율·회전 */
    val alignX: Float = 0f,
    val alignY: Float = 0f,
    val alignScale: Float = 1f,
    val alignRotate: Float = 0f,
    /** 정렬을 맞춘 기준 사진 id. 기준이 바뀌면 저장값을 쓰지 않는다. */
    val alignBaseId: String? = null,
)

@Serializable
data class Series(
    val id: String,
    val title: String,
    val createdAt: Long,
)

@Serializable
data class MemoData(
    val entries: List<Entry> = emptyList(),
    val series: List<Series> = emptyList(),
) {
    fun seriesOf(id: String?): Series? = series.firstOrNull { it.id == id }

    /** 겹쳐보기·고스트의 기준이 되는, 묶음에서 가장 먼저 찍은 사진. */
    fun baseOf(seriesId: String?): Entry? =
        seriesId?.let { id -> entries.filter { it.seriesId == id }.minByOrNull { it.takenAt } }
}
