package com.vibe.photomemo.ui

import android.net.Uri
import com.vibe.photomemo.data.Entry

sealed interface Screen {
    data object Home : Screen
    data object Backup : Screen
    /** 갤러리에서 고른 사진을 회전·배율 조정하는 화면. */
    data class Adjust(val uri: Uri) : Screen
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
