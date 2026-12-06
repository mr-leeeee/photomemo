package com.vibe.photomemo.media

import android.content.Context
import android.content.Intent
import com.vibe.photomemo.data.Entry
import com.vibe.photomemo.util.formatMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object Sharing {

    /** 위치 정보를 지운 사본을 공유 시트로 넘긴다. 실패 시 오류 메시지. */
    suspend fun share(context: Context, entry: Entry): String? {
        val uri = withContext(Dispatchers.IO) { PhotoStore.shareUri(context, entry) }
            ?: return "사진 파일이 없습니다"
        val text = buildString {
            append(formatMillis(entry.takenAt))
            if (entry.place.isNotBlank()) append("\n").append(entry.place)
            if (entry.note.isNotBlank()) append("\n").append(entry.note)
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = PhotoStore.mimeOf(entry.photo)
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return runCatching {
            context.startActivity(Intent.createChooser(send, "사진 공유"))
            null
        }.getOrElse { "공유 실패: ${it.message}" }
    }
}
