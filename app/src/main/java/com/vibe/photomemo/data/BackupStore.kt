package com.vibe.photomemo.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.vibe.photomemo.media.PhotoStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipInputStream

data class BackupItem(
    val uri: Uri,
    val name: String,
    val size: Long,
    val modified: Long,
)

data class RestoreResult(
    val addedEntries: Int,
    val restoredPhotos: Int,
)

/**
 * 사용자가 한 번 고른 폴더(SAF)에 ZIP 백업을 쌓는다.
 * 그 폴더가 구글 드라이브 폴더면 그대로 드라이브 백업이 된다.
 */
object BackupStore {

    private const val PREFS = "backup"
    private const val KEY_URI = "tree_uri"
    private const val KEEP = 5
    private const val NAME_PREFIX = "photomemo-"

    fun folderUri(context: Context): Uri? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_URI, null) ?: return null
        val uri = Uri.parse(raw)
        val granted = context.contentResolver.persistedUriPermissions.any {
            it.uri == uri && it.isWritePermission
        }
        return if (granted) uri else null
    }

    fun folderName(context: Context): String? =
        folderUri(context)?.let { DocumentFile.fromTreeUri(context, it)?.name }

    fun setFolder(context: Context, uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        context.contentResolver.takePersistableUriPermission(uri, flags)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_URI, uri.toString())
            .apply()
    }

    fun list(context: Context): List<BackupItem> {
        val tree = tree(context) ?: return emptyList()
        return runCatching {
            tree.listFiles()
                .filter { it.isFile && it.name?.endsWith(".zip", true) == true }
                .mapNotNull { doc ->
                    val name = doc.name ?: return@mapNotNull null
                    BackupItem(doc.uri, name, doc.length(), doc.lastModified())
                }
                // 파일명에 시각이 들어 있다. 드라이브 등이 수정 시각을 0으로 주어도 순서가 유지된다.
                .sortedByDescending { it.name }
        }.getOrDefault(emptyList())
    }

    suspend fun create(context: Context, data: MemoData): BackupItem = withContext(Dispatchers.IO) {
        val tree = tree(context) ?: error("백업 폴더를 먼저 선택하세요")
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val name = "$NAME_PREFIX$stamp.zip"
        val doc = tree.createFile("application/zip", name) ?: error("백업 파일을 만들 수 없습니다")
        try {
            val out = context.contentResolver.openOutputStream(doc.uri)
                ?: error("백업 파일을 열 수 없습니다")
            Exporter.write(context, out, data)
        } catch (e: Exception) {
            runCatching { doc.delete() }
            throw e
        }
        prune(context)
        BackupItem(doc.uri, doc.name ?: name, doc.length(), doc.lastModified())
    }

    suspend fun restore(context: Context, uri: Uri, current: MemoData): Pair<MemoData, RestoreResult> =
        withContext(Dispatchers.IO) {
            val photosDir = PhotoStore.dir(context)
            var incoming: MemoData? = null
            var restoredPhotos = 0
            val input = context.contentResolver.openInputStream(uri)
                ?: error("백업 파일을 열 수 없습니다")
            BufferedInputStream(input).use { raw ->
                ZipInputStream(raw).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        when {
                            entry.name == "memo.json" -> {
                                val text = zip.readBytes().toString(Charsets.UTF_8)
                                incoming = MemoStore.decode(text)
                            }
                            entry.name.startsWith("photos/") -> {
                                val name = File(entry.name).name
                                if (name.isNotBlank()) {
                                    val dst = File(photosDir, name)
                                    if (!dst.exists() || dst.length() == 0L) {
                                        dst.outputStream().use { zip.copyTo(it) }
                                        restoredPhotos++
                                    }
                                }
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            }
            val backup = incoming ?: error("백업 파일에 기록이 없습니다")
            val merged = BackupMerge.merge(current, backup)
            // ZIP에는 원본만 있으므로, 복원된 기록의 썸네일을 다시 만든다.
            val entries = merged.data.entries.map { e ->
                val thumb = e.thumb?.let { File(context.filesDir, "thumbs/$it") }
                if (thumb != null && thumb.exists()) e else e.copy(thumb = PhotoStore.makeThumb(context, e))
            }
            merged.data.copy(entries = entries) to RestoreResult(merged.addedEntries, restoredPhotos)
        }

    suspend fun delete(context: Context, item: BackupItem): String? = withContext(Dispatchers.IO) {
        val tree = tree(context) ?: return@withContext "백업 폴더를 찾을 수 없습니다"
        val target = runCatching {
            tree.listFiles().firstOrNull { it.uri == item.uri }
        }.getOrNull() ?: return@withContext "백업 파일을 찾을 수 없습니다"
        if (target.delete()) null else "삭제가 거부되었습니다"
    }

    /** SAF URI를 다른 앱이 읽지 못하는 경우가 있어 캐시 사본을 만들어 공유한다. */
    suspend fun share(context: Context, item: BackupItem): String? = withContext(Dispatchers.IO) {
        runCatching {
            val dst = File(PhotoStore.shareDir(context), item.name)
            context.contentResolver.openInputStream(item.uri)?.use { input ->
                dst.outputStream().use { input.copyTo(it) }
            } ?: error("백업 파일을 열 수 없습니다")
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                dst,
            )
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(send, "백업 공유"))
            null
        }.getOrElse { "공유 실패: ${it.message}" }
    }

    private fun prune(context: Context) {
        val tree = tree(context) ?: return
        runCatching {
            tree.listFiles()
                .filter {
                    it.isFile && it.name?.startsWith(NAME_PREFIX) == true &&
                        it.name?.endsWith(".zip", true) == true
                }
                .sortedByDescending { it.name }
                .drop(KEEP)
                .forEach { it.delete() }
        }
    }

    private fun tree(context: Context): DocumentFile? =
        folderUri(context)?.let { DocumentFile.fromTreeUri(context, it) }
}
