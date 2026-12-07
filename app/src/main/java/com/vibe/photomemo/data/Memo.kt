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
    /** 겹쳐보기에서 기준으로 쓸 사진 id. null이면 가장 먼저 찍은 사진을 쓴다. */
    val baseId: String? = null,
)

@Serializable
data class MemoData(
    val entries: List<Entry> = emptyList(),
    val series: List<Series> = emptyList(),
) {
    fun seriesOf(id: String?): Series? = series.firstOrNull { it.id == id }

    /** 겹쳐보기·고스트의 기준 사진. 사용자가 지정했으면 그 사진, 아니면 가장 먼저 찍은 사진. */
    fun baseOf(seriesId: String?): Entry? {
        val id = seriesId ?: return null
        val members = entries.filter { it.seriesId == id }
        val chosen = seriesOf(id)?.baseId?.let { baseId -> members.firstOrNull { it.id == baseId } }
        return chosen ?: members.minByOrNull { it.takenAt }
    }
}
