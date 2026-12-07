package com.vibe.photomemo.ui

import android.net.Uri
import com.vibe.photomemo.data.Entry

sealed interface Screen {
    data object Home : Screen
    data object Backup : Screen
    /** 갤러리에서 고른 사진을 회전·배율 조정하는 화면. seriesId가 있으면 그 비교 묶음에 추가한다. */
    data class Adjust(
        val uri: Uri,
        val seriesId: String? = null,
        val baseId: String? = null,
        val newSeriesTitle: String? = null,
    ) : Screen
    data class Detail(val id: String) : Screen
    data class Edit(
        val id: String?,
        val draft: Entry,
        val isNew: Boolean,
        val suggestedSeriesTitle: String? = null,
    ) : Screen
    data class SeriesDetail(val id: String) : Screen
    data class Compare(val seriesId: String, val entryId: String) : Screen
    data class Capture(val seriesId: String?, val newSeriesTitle: String?) : Screen
}
