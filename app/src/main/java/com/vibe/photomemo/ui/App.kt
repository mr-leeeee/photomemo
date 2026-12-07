@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.vibe.photomemo.ui

import android.Manifest
import android.content.Intent
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.vibe.photomemo.data.BackupStore
import com.vibe.photomemo.data.CaptureMode
import com.vibe.photomemo.data.Exporter
import com.vibe.photomemo.data.MemoViewModel
import com.vibe.photomemo.media.PhotoStore
import com.vibe.photomemo.media.Sharing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun App(vm: MemoViewModel, captureRequest: Boolean, onCaptureHandled: () -> Unit) {
    val data by vm.data.collectAsState()
    val screen = vm.screen
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var pendingPhoto by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingSeries by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingNewSeriesTitle by rememberSaveable { mutableStateOf<String?>(null) }
    var requestedSeries by remember { mutableStateOf<String?>(null) }
    var requestedNewSeriesTitle by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingImportSeriesId by remember { mutableStateOf<String?>(null) }
    var pendingImportBaseId by remember { mutableStateOf<String?>(null) }
    var pendingImportNewSeriesTitle by remember { mutableStateOf<String?>(null) }
    var backupVersion by remember { mutableStateOf(0) }

    fun tell(text: String) {
        message = text
    }

    fun finishCapture(
        name: String?,
        seriesId: String?,
        newSeriesTitle: String?,
        tagExif: Boolean = false,
    ) {
        val file = name?.let { File(PhotoStore.dir(context), it) }
        if (file == null || !file.exists() || file.length() == 0L) {
            file?.delete()
            tell("사진을 저장하지 못했습니다")
            return
        }
        busy = true
        scope.launch {
            try {
                if (tagExif) {
                    withContext(Dispatchers.IO) {
                        PhotoStore.writeCaptureTags(
                            file,
                            System.currentTimeMillis(),
                            PhotoStore.lastLocation(context),
                        )
                    }
                }
                val draft = vm.newDraft(file.name).copy(seriesId = seriesId)
                vm.go(Screen.Edit(draft.id, draft, true, newSeriesTitle))
            } catch (e: Exception) {
                file.delete()
                tell("사진 정보를 읽지 못했습니다")
            } finally {
                busy = false
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val name = pendingPhoto
        val seriesId = pendingSeries
        val newSeriesTitle = pendingNewSeriesTitle
        pendingPhoto = null
        pendingSeries = null
        pendingNewSeriesTitle = null
        finishCapture(name, seriesId, newSeriesTitle)
    }

    fun launchSystemCamera(seriesId: String?, newSeriesTitle: String? = null) {
        val target = runCatching { PhotoStore.newTarget(context) }.getOrElse {
            tell("사진 파일을 만들 수 없습니다")
            return
        }
        pendingPhoto = target.first
        pendingSeries = seriesId
        pendingNewSeriesTitle = newSeriesTitle
        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, target.second)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (intent.resolveActivity(context.packageManager) == null) {
            File(PhotoStore.dir(context), target.first).delete()
            pendingPhoto = null
            pendingNewSeriesTitle = null
            tell("카메라 앱을 찾을 수 없습니다")
            return
        }
        cameraLauncher.launch(intent)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        val series = requestedSeries
        val title = requestedNewSeriesTitle
        requestedSeries = null
        requestedNewSeriesTitle = null
        if (CaptureMode.get(context) == CaptureMode.INAPP && PhotoStore.hasCameraPermission(context)) {
            vm.go(Screen.Capture(series, title))
            return@rememberLauncherForActivityResult
        }
        if (CaptureMode.get(context) == CaptureMode.INAPP) {
            tell("카메라 권한이 없어 기본 카메라로 엽니다")
        }
        launchSystemCamera(series, title)
    }

    fun startCapture(seriesId: String?, newSeriesTitle: String? = null) {
        val inApp = CaptureMode.get(context) == CaptureMode.INAPP
        val permissions = arrayListOf<String>()
        if (inApp && !PhotoStore.hasCameraPermission(context)) {
            permissions += Manifest.permission.CAMERA
        }
        if (!PhotoStore.hasLocationPermission(context)) {
            permissions += Manifest.permission.ACCESS_FINE_LOCATION
            permissions += Manifest.permission.ACCESS_COARSE_LOCATION
        }
        if (permissions.isNotEmpty()) {
            requestedSeries = seriesId
            requestedNewSeriesTitle = newSeriesTitle
            permissionLauncher.launch(permissions.toTypedArray())
        } else if (inApp) {
            vm.go(Screen.Capture(seriesId, newSeriesTitle))
        } else {
            launchSystemCamera(seriesId, newSeriesTitle)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            val result = runCatching { Exporter.export(context, uri, vm.data.value) }
            busy = false
            result.onSuccess { tell("사진 ${it}장을 내보냈습니다") }
                .onFailure { tell("내보내기 실패: ${it.message}") }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        vm.go(Screen.Adjust(uri, pendingImportSeriesId, pendingImportBaseId, pendingImportNewSeriesTitle))
        pendingImportSeriesId = null
        pendingImportBaseId = null
        pendingImportNewSeriesTitle = null
    }

    val folderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching { BackupStore.setFolder(context, uri) }
            .onSuccess { backupVersion++ }
            .onFailure { tell("폴더를 사용할 수 없습니다: ${it.message}") }
    }

    LaunchedEffect(captureRequest) {
        if (captureRequest) {
            onCaptureHandled()
            startCapture(null)
        }
    }

    LaunchedEffect(message) {
        val text = message ?: return@LaunchedEffect
        snackbar.showSnackbar(text)
        message = null
    }

    BackHandler(enabled = screen !is Screen.Home) {
        when (val current = screen) {
            is Screen.Detail -> vm.go(Screen.Home)
            is Screen.Edit -> {
                if (current.isNew) scope.launch { vm.discardDraft(current.draft) }
                vm.go(if (current.isNew) Screen.Home else Screen.Detail(current.draft.id))
            }
            is Screen.SeriesDetail -> vm.go(Screen.Home)
            is Screen.Adjust -> vm.go(current.seriesId?.let { Screen.SeriesDetail(it) } ?: Screen.Home)
            is Screen.Compare -> vm.go(Screen.SeriesDetail(current.seriesId))
            is Screen.Capture -> vm.go(
                if (current.seriesId != null) Screen.SeriesDetail(current.seriesId) else Screen.Home,
            )
            Screen.Backup -> vm.go(Screen.Home)
            Screen.Home -> Unit
        }
    }

    Box(Modifier.fillMaxSize()) {
        when (val current = screen) {
            Screen.Home -> HomeScreen(
                data = data,
                onOpen = { vm.go(Screen.Detail(it)) },
                onCapture = { startCapture(null) },
                onCompare = { startCapture(null, "새 비교 묶음") },
                onCompareGallery = {
                    pendingImportSeriesId = null
                    pendingImportBaseId = null
                    pendingImportNewSeriesTitle = "새 비교 묶음"
                    importLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
                onOpenSeries = { vm.go(Screen.SeriesDetail(it)) },
                onImport = {
                    pendingImportSeriesId = null
                    pendingImportBaseId = null
                    pendingImportNewSeriesTitle = null
                    importLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
                onBackup = { vm.go(Screen.Backup) },
                onExport = {
                    val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                    exportLauncher.launch("photomemo-$stamp.zip")
                },
            )

            is Screen.Adjust -> {
                val baseEntry = current.baseId?.let { id -> data.entries.firstOrNull { it.id == id } }
                GalleryAdjustScreen(
                    uri = current.uri,
                    base = baseEntry,
                    onCancel = {
                        vm.go(current.seriesId?.let { Screen.SeriesDetail(it) } ?: Screen.Home)
                    },
                    onSave = { offsetX, offsetY, scale, rotate ->
                        if (!busy) {
                            busy = true
                            scope.launch {
                                var nextSeriesId = current.seriesId
                                try {
                                    val imported = if (baseEntry != null) {
                                        // 기준 사진에 맞춘 정렬값을 저장하므로 원본 사진을 그대로 가져온다.
                                        vm.importPhotos(listOf(current.uri), seriesId = current.seriesId)
                                    } else {
                                        vm.importPhotos(
                                            listOf(current.uri),
                                            rotate = rotate,
                                            scale = scale,
                                            seriesId = current.seriesId,
                                            newSeriesTitle = current.newSeriesTitle,
                                        )
                                    }
                                    nextSeriesId = nextSeriesId ?: imported.firstOrNull()?.seriesId
                                    if (baseEntry != null) {
                                        imported.forEach {
                                            vm.saveAlignment(it, baseEntry.id, offsetX, offsetY, scale, rotate)
                                        }
                                    }
                                    tell(
                                        if (imported.isNotEmpty()) "사진 ${imported.size}장을 가져왔습니다. 촬영 시각과 위치를 확인하세요."
                                        else "가져온 사진이 없습니다",
                                    )
                                } catch (e: Exception) {
                                    tell("가져오기 실패: ${e.message}")
                                } finally {
                                    busy = false
                                    vm.go(nextSeriesId?.let { Screen.SeriesDetail(it) } ?: Screen.Home)
                                }
                            }
                        }
                    },
                )
            }

            Screen.Backup -> BackupScreen(
                version = backupVersion,
                onBack = { vm.go(Screen.Home) },
                onPickFolder = { folderLauncher.launch(null) },
                onBackup = {
                    if (!busy) {
                        busy = true
                        scope.launch {
                            try {
                                val item = vm.backupNow()
                                tell("백업했습니다: ${item.name}")
                            } catch (e: Exception) {
                                tell("백업 실패: ${e.message}")
                            } finally {
                                busy = false
                                backupVersion++
                            }
                        }
                    }
                },
                onRestore = { item ->
                    if (!busy) {
                        busy = true
                        scope.launch {
                            try {
                                val result = vm.restoreBackup(item.uri)
                                tell(
                                    "기록 ${result.addedEntries}개, 사진 ${result.restoredPhotos}장을 복원했습니다",
                                )
                            } catch (e: Exception) {
                                tell("복원 실패: ${e.message}")
                            } finally {
                                busy = false
                                backupVersion++
                            }
                        }
                    }
                },
                onShare = { item ->
                    if (!busy) {
                        busy = true
                        scope.launch {
                            val error = BackupStore.share(context, item)
                            busy = false
                            tell(error ?: "공유 창을 열었습니다")
                        }
                    }
                },
                onDelete = { item ->
                    scope.launch {
                        val error = BackupStore.delete(context, item)
                        backupVersion++
                        tell(error ?: "백업을 삭제했습니다")
                    }
                },
            )

            is Screen.Detail -> {
                val entry = data.entries.firstOrNull { it.id == current.id }
                if (entry == null) {
                    LaunchedEffect(current.id) { vm.go(Screen.Home) }
                } else {
                    EntryDetailScreen(
                        entry = entry,
                        seriesTitle = data.seriesOf(entry.seriesId)?.title,
                        siblings = data.entries
                            .filter { entry.seriesId != null && it.seriesId == entry.seriesId }
                            .sortedBy { it.takenAt },
                        onBack = { vm.go(Screen.Home) },
                        onCompare = { id ->
                            entry.seriesId?.let { vm.go(Screen.Compare(it, id)) }
                        },
                        onEdit = { vm.go(Screen.Edit(entry.id, entry, false)) },
                        onDelete = {
                            scope.launch {
                                runCatching { vm.delete(entry) }
                                    .onSuccess { vm.go(Screen.Home) }
                                    .onFailure { tell("삭제 실패: ${it.message}") }
                            }
                        },
                        onShare = {
                            if (!busy) {
                                busy = true
                                scope.launch {
                                    val error = Sharing.share(context, entry)
                                    busy = false
                                    tell(error ?: "공유 창을 열었습니다")
                                }
                            }
                        },
                    )
                }
            }

            is Screen.Edit -> {
                EntryFormScreen(
                    draft = current.draft,
                    isNew = current.isNew,
                    series = data.series,
                    onSave = { entry, newSeriesTitle ->
                        if (!busy) {
                            busy = true
                            scope.launch {
                                val result = runCatching {
                                    if (current.isNew) vm.add(entry, newSeriesTitle)
                                    else vm.update(entry, newSeriesTitle)
                                }
                                busy = false
                                result.onSuccess { saved ->
                                    vm.go(Screen.Detail(saved.id))
                                    tell("저장했습니다")
                                }.onFailure { tell("저장 실패: ${it.message}") }
                            }
                        }
                    },
                    onCancel = {
                        if (current.isNew) scope.launch { vm.discardDraft(current.draft) }
                        vm.go(if (current.isNew) Screen.Home else Screen.Detail(current.draft.id))
                    },
                    suggestedSeriesTitle = current.suggestedSeriesTitle,
                )
            }

            is Screen.SeriesDetail -> {
                val series = data.seriesOf(current.id)
                if (series == null) {
                    LaunchedEffect(current.id) { vm.go(Screen.Home) }
                } else {
                    val entries = data.entries
                        .filter { it.seriesId == series.id }
                        .sortedBy { it.takenAt }
                    val base = data.baseOf(series.id)
                    SeriesDetailScreen(
                        series = series,
                        entries = entries,
                        baseId = base?.id,
                        onSetBase = { entryId ->
                            scope.launch {
                                runCatching { vm.setSeriesBase(series.id, entryId) }
                                    .onSuccess { tell("기준 사진을 바꿨습니다") }
                                    .onFailure { tell("기준 변경 실패: ${it.message}") }
                            }
                        },
                        onBack = { vm.go(Screen.Home) },
                        onAddCapture = { startCapture(series.id) },
                        onAddGallery = {
                            pendingImportSeriesId = series.id
                            pendingImportBaseId = base?.id
                            importLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        onOpen = { vm.go(Screen.Detail(it)) },
                        onCompare = { vm.go(Screen.Compare(series.id, it)) },
                        onDelete = {
                            scope.launch {
                                runCatching { vm.deleteSeries(series.id) }
                                    .onSuccess { vm.go(Screen.Home) }
                                    .onFailure { tell("삭제 실패: ${it.message}") }
                            }
                        },
                        onDeleteEntry = {
                            scope.launch {
                                runCatching { vm.deleteEntry(it) }
                                    .onSuccess { tell("사진을 삭제했습니다") }
                                    .onFailure { tell("삭제 실패: ${it.message}") }
                            }
                        },
                    )
                }
            }

            is Screen.Compare -> {
                val series = data.seriesOf(current.seriesId)
                val members = data.entries
                    .filter { it.seriesId == current.seriesId }
                    .sortedBy { it.takenAt }
                val base = data.baseOf(current.seriesId)
                val target = members.firstOrNull { it.id == current.entryId }
                if (series == null || base == null || target == null) {
                    LaunchedEffect(current.seriesId, current.entryId) { vm.go(Screen.Home) }
                } else {
                    CompareScreen(
                        base = base,
                        target = target,
                        onBack = { vm.go(Screen.SeriesDetail(series.id)) },
                        onSave = { x, y, scale, rotate ->
                            scope.launch {
                                runCatching { vm.saveAlignment(target, base.id, x, y, scale, rotate) }
                                    .onSuccess { tell("정렬을 저장했습니다") }
                                    .onFailure { tell("정렬 저장 실패: ${it.message}") }
                            }
                        },
                    )
                }
            }

            is Screen.Capture -> CaptureScreen(
                ghost = current.seriesId?.let { id -> data.baseOf(id) },
                onDone = { name ->
                    finishCapture(name, current.seriesId, current.newSeriesTitle, tagExif = true)
                },
                onCancel = {
                    vm.go(
                        if (current.seriesId != null) Screen.SeriesDetail(current.seriesId)
                        else Screen.Home,
                    )
                },
            )
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
        )

        if (busy) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.2f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {},
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
    }
}

