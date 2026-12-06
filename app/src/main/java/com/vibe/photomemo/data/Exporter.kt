package com.vibe.photomemo.data

import android.content.Context
import android.net.Uri
import com.vibe.photomemo.media.PhotoStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 기록 JSON과 원본 사진을 ZIP 하나로 내보낸다. */
object Exporter {
    suspend fun export(context: Context, uri: Uri, data: MemoData): Int = withContext(Dispatchers.IO) {
        val stream = context.contentResolver.openOutputStream(uri)
            ?: error("내보낼 파일을 열 수 없습니다")
        write(context, stream, data)
    }

    /** 스트림을 닫는 것까지 책임진다. 백업 폴더(SAF)에도 그대로 쓴다. */
    fun write(context: Context, out: OutputStream, data: MemoData): Int {
        var photoCount = 0
        ZipOutputStream(BufferedOutputStream(out)).use { zip ->
            // 사진(JPEG 등)은 이미 압축돼 있어 다시 압축하면 시간만 쓰고 크기는 거의 줄지 않는다.
            zip.setLevel(Deflater.NO_COMPRESSION)
            zip.putNextEntry(ZipEntry("memo.json"))
            zip.write(MemoStore.encode(data).toByteArray())
            zip.closeEntry()
            for (entry in data.entries) {
                val file = PhotoStore.photoFile(context, entry)
                if (!file.exists()) continue
                zip.putNextEntry(ZipEntry("photos/${file.name}"))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
                photoCount++
            }
        }
        return photoCount
    }
}
