package com.vibe.photomemo.data

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vibe.photomemo.media.PhotoStore
import com.vibe.photomemo.ui.Screen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class MemoViewModel(app: Application) : AndroidViewModel(app) {

    private val context = app.applicationContext
    private val store = MemoStore(File(context.filesDir, "memo.json"))
    private val mutex = Mutex()

    /** 최초 로드가 끝나기 전에 저장하면 기존 기록을 덮어쓸 수 있어 저장을 대기시킨다. */
    private val ready = CompletableDeferred<Unit>()

    private val _data = MutableStateFlow(MemoData())
    val data: StateFlow<MemoData> = _data.asStateFlow()

    var screen by mutableStateOf<Screen>(Screen.Home)
        private set

    fun go(target: Screen) {
        screen = target
    }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val loaded = store.load()
                _data.value = loaded.data
                // 읽기에 실패한 상태에서 정리하면 사진이 전부 삭제될 수 있다.
                if (loaded.ok) PhotoStore.cleanup(context, loaded.data)
            }
            ready.complete(Unit)
        }
    }

    /** 찍은 사진에서 촬영 시각·위치를 읽어 편집 폼의 초안을 만든다. */
    suspend fun newDraft(photo: String): Entry = withContext(Dispatchers.IO) {
        val info = PhotoStore.readInfo(File(PhotoStore.dir(context), photo))
        val location = if (info.lat != null && info.lng != null) {
            info.lat!! to info.lng!!
        } else {
            PhotoStore.lastLocation(context)
        }
        val now = System.currentTimeMillis()
        Entry(
            id = photo.substringBeforeLast('.'),
            photo = photo,
            takenAt = info.takenAt ?: now,
            recordedAt = now,
            lat = location?.first,
            lng = location?.second,
            place = location?.let { PhotoStore.place(context, it.first, it.second) } ?: "",
        )
    }

    suspend fun add(entry: Entry, newSeriesTitle: String?): Entry = mutate { data ->
        val series = newSeriesTitle?.trim()?.takeIf { it.isNotEmpty() }?.let {
            Series(UUID.randomUUID().toString(), it, System.currentTimeMillis())
        }
        val withSeries = entry.copy(seriesId = series?.id ?: entry.seriesId)
        val saved = withSeries.copy(thumb = PhotoStore.makeThumb(context, withSeries))
        data.copy(
            entries = data.entries + saved,
            series = data.series + listOfNotNull(series),
        ) to saved
    }

    suspend fun update(entry: Entry, newSeriesTitle: String?): Entry = mutate { data ->
        val series = newSeriesTitle?.trim()?.takeIf { it.isNotEmpty() }?.let {
            Series(UUID.randomUUID().toString(), it, System.currentTimeMillis())
        }
        val updated = entry.copy(
            seriesId = series?.id ?: entry.seriesId,
            thumb = entry.thumb ?: PhotoStore.makeThumb(context, entry),
        )
        data.copy(
            entries = data.entries.map { if (it.id == updated.id) updated else it },
            series = data.series + listOfNotNull(series),
        ) to updated
    }

    suspend fun delete(entry: Entry) {
        mutate { data ->
            val entries = data.entries.filterNot { it.id == entry.id }
            val used = entries.mapNotNull { it.seriesId }.toSet()
            // 마지막 사진이 사라진 묶음은 빈 카드로 남기지 않는다.
            data.copy(entries = entries, series = data.series.filter { it.id in used }) to Unit
        }
        withContext(Dispatchers.IO) { PhotoStore.deleteFiles(context, entry) }
    }

    /** 시리즈 내 개별 사진 삭제. 정렬값도 함께 정리한다. */
    suspend fun deleteEntry(entryId: String) {
        val deleted = data.value.entries.find { it.id == entryId } ?: return
        mutate { data ->
            val entries = data.entries.filterNot { it.id == entryId }
            val used = entries.mapNotNull { it.seriesId }.toSet()
            data.copy(
                entries = entries,
                series = data.series.filter { it.id in used },
            ) to Unit
        }
        withContext(Dispatchers.IO) { PhotoStore.deleteFiles(context, deleted) }
    }

    /** 비교 묶음의 기준 사진을 지정한다. 이후 겹쳐보기·갤러리 정렬이 이 사진을 기준으로 한다. */
    suspend fun setSeriesBase(seriesId: String, entryId: String) {
        mutate { data ->
            data.copy(
                series = data.series.map {
                    if (it.id == seriesId) it.copy(baseId = entryId) else it
                },
            ) to Unit
        }
    }

    suspend fun deleteSeries(seriesId: String) {
        mutate { data ->
            data.copy(
                series = data.series.filterNot { it.id == seriesId },
                entries = data.entries.map {
                    if (it.seriesId == seriesId) it.copy(seriesId = null) else it
                },
            ) to Unit
        }
    }

    suspend fun discardDraft(entry: Entry) {
        withContext(Dispatchers.IO) { PhotoStore.deleteFiles(context, entry) }
    }

    /** 갤러리에서 고른 사진들을 기록으로 추가한다. seriesId가 있으면 그 비교 묶음에 넣는다. */
    suspend fun importPhotos(
        uris: List<Uri>,
        rotate: Float = 0f,
        scale: Float = 1f,
        seriesId: String? = null,
        newSeriesTitle: String? = null,
    ): List<Entry> {
        val entries = withContext(Dispatchers.IO) {
            uris.mapNotNull { uri -> runCatching { importOne(uri, rotate, scale, seriesId) }.getOrNull() }
        }
        if (entries.isEmpty()) return emptyList()
        return mutate { data ->
            val series = newSeriesTitle?.trim()?.takeIf { it.isNotEmpty() }?.let {
                Series(UUID.randomUUID().toString(), it, System.currentTimeMillis())
            }
            val added = if (series != null) entries.map { it.copy(seriesId = series.id) } else entries
            data.copy(entries = data.entries + added, series = data.series + listOfNotNull(series)) to added
        }
    }

    private suspend fun importOne(uri: Uri, rotate: Float, scale: Float, seriesId: String?): Entry {
        val mime = context.contentResolver.getType(uri)
        val id = UUID.randomUUID().toString()
        val transformed = rotate % 360f != 0f || scale != 1f
        val name = if (transformed) "$id.jpg" else "$id.${PhotoStore.extensionFor(mime)}"
        val target = File(PhotoStore.dir(context), name)
        try {
            if (transformed) {
                PhotoStore.writeTransformed(context, uri, target, rotate, scale)
            } else {
                val input = context.contentResolver.openInputStream(uri)
                    ?: error("사진을 열 수 없습니다")
                input.use { src -> target.outputStream().use { src.copyTo(it) } }
            }
            if (target.length() == 0L) error("빈 사진 파일입니다")
            val info = PhotoStore.readInfo(target)
            // 가져온 사진은 촬영 장소가 아니므로 마지막Known 위치를 쓰지 않는다.
            val location = if (info.lat != null && info.lng != null) {
                info.lat!! to info.lng!!
            } else {
                null
            }
            val now = System.currentTimeMillis()
            val entry = Entry(
                id = id,
                photo = name,
                takenAt = info.takenAt ?: now,
                recordedAt = now,
                lat = location?.first,
                lng = location?.second,
                place = location?.let { PhotoStore.place(context, it.first, it.second) } ?: "",
                source = "import",
                seriesId = seriesId,
            )
            return entry.copy(thumb = PhotoStore.makeThumb(context, entry))
        } catch (e: Exception) {
            target.delete()
            throw e
        }
    }

    suspend fun backupNow(): BackupItem = withContext(Dispatchers.IO) {
        ready.await()
        mutex.withLock { BackupStore.create(context, _data.value) }
    }

    suspend fun restoreBackup(uri: Uri): RestoreResult = mutate { data ->
        val (merged, result) = BackupStore.restore(context, uri, data)
        merged to result
    }

    /** 겹쳐보기에서 맞춘 위치·배율·회전을 기록에 저장한다. */
    suspend fun saveAlignment(
        entry: Entry,
        baseId: String,
        x: Float,
        y: Float,
        scale: Float,
        rotate: Float,
    ) {
        mutate { data ->
            data.copy(
                entries = data.entries.map {
                    if (it.id == entry.id) {
                        it.copy(
                            alignX = x,
                            alignY = y,
                            alignScale = scale,
                            alignRotate = rotate,
                            alignBaseId = baseId,
                        )
                    } else {
                        it
                    }
                },
            ) to Unit
        }
    }

    private suspend fun <T> mutate(block: suspend (MemoData) -> Pair<MemoData, T>): T =
        withContext(Dispatchers.IO) {
            ready.await()
            mutex.withLock {
                val (next, result) = block(_data.value)
                store.save(next)
                _data.value = next
                result
            }
        }
}