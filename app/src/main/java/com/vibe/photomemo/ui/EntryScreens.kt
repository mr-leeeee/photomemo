@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.vibe.photomemo.ui

import android.app.TimePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vibe.photomemo.data.Entry
import com.vibe.photomemo.data.Series
import com.vibe.photomemo.media.PhotoStore
import com.vibe.photomemo.util.formatMillis
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

@Composable
fun EntryDetailScreen(
    entry: Entry,
    seriesTitle: String?,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
    siblings: List<Entry> = emptyList(),
    onCompare: (String) -> Unit = {},
) {
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    var viewerOpen by remember { mutableStateOf(false) }
    val viewerEntries = siblings.ifEmpty { listOf(entry) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("기록") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
                    }
                },
                actions = {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Filled.Edit, contentDescription = "수정")
                    }
                    IconButton(onClick = onShare) {
                        Icon(Icons.Filled.Share, contentDescription = "공유")
                    }
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = "삭제")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AsyncImage(
                model = PhotoStore.photoFile(context, entry),
                contentDescription = "사진 크게 보기",
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .clickable { viewerOpen = true },
                contentScale = ContentScale.Fit,
            )
            InfoRow("촬영", formatMillis(entry.takenAt))
            InfoRow("기록", formatMillis(entry.recordedAt))
            InfoRow("위치", entry.place.ifBlank { "위치 정보 없음" })
            if (entry.source == "import") InfoRow("출처", "갤러리에서 가져온 사진")
            val lat = entry.lat
            val lng = entry.lng
            if (lat != null && lng != null) {
                InfoRow("좌표", String.format(Locale.US, "%.6f, %.6f", lat, lng))
            }
            if (seriesTitle != null) InfoRow("비교 묶음", seriesTitle)
            if (entry.note.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text("메모", style = MaterialTheme.typography.labelLarge)
                Text(entry.note, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("기록을 삭제할까요?") },
            text = { Text("사진과 메모가 함께 삭제되며 되돌릴 수 없습니다.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("삭제") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("취소") }
            },
        )
    }

    if (viewerOpen) {
        PhotoViewer(
            entries = viewerEntries,
            startIndex = viewerEntries.indexOfFirst { it.id == entry.id }.coerceAtLeast(0),
            onDismiss = { viewerOpen = false },
            onCompare = { id ->
                viewerOpen = false
                onCompare(id)
            },
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            label,
            modifier = Modifier.width(72.dp),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun EntryFormScreen(
    draft: Entry,
    isNew: Boolean,
    series: List<Series>,
    onSave: (Entry, String?) -> Unit,
    onCancel: () -> Unit,
    suggestedSeriesTitle: String? = null,
) {
    val context = LocalContext.current
    var entry by remember { mutableStateOf(draft) }
    var selectedSeriesId by remember { mutableStateOf(draft.seriesId) }
    var creatingSeries by remember { mutableStateOf(suggestedSeriesTitle != null) }
    var newSeriesTitle by remember { mutableStateOf(suggestedSeriesTitle ?: "") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isNew) "새 기록" else "기록 수정") },
                navigationIcon = {
                    TextButton(onClick = onCancel) { Text("취소") }
                },
                actions = {
                    TextButton(onClick = {
                        onSave(
                            entry.copy(
                                place = entry.place.trim(),
                                note = entry.note.trim(),
                                seriesId = selectedSeriesId,
                            ),
                            if (creatingSeries) newSeriesTitle.trim().ifBlank { null } else null,
                        )
                    }) { Text("저장") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AsyncImage(
                model = PhotoStore.photoFile(context, entry),
                contentDescription = null,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp)
                    .clip(MaterialTheme.shapes.medium),
                contentScale = ContentScale.Fit,
            )
            DateTimeField("촬영 시각", entry.takenAt) { entry = entry.copy(takenAt = it) }
            DateTimeField("기록 시각", entry.recordedAt) { entry = entry.copy(recordedAt = it) }
            OutlinedTextField(
                value = entry.place,
                onValueChange = { entry = entry.copy(place = it) },
                label = { Text("위치") },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = entry.note,
                onValueChange = { entry = entry.copy(note = it) },
                label = { Text("메모") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
            )
            Text("비교 묶음", style = MaterialTheme.typography.labelLarge)
            SeriesPicker(
                series = series,
                selectedSeriesId = selectedSeriesId,
                creatingSeries = creatingSeries,
                onSelect = { selectedSeriesId = it; creatingSeries = false },
                onNew = { selectedSeriesId = null; creatingSeries = true },
            )
            if (creatingSeries) {
                OutlinedTextField(
                    value = newSeriesTitle,
                    onValueChange = { newSeriesTitle = it },
                    label = { Text("새 묶음 이름") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SeriesPicker(
    series: List<Series>,
    selectedSeriesId: String?,
    creatingSeries: Boolean,
    onSelect: (String?) -> Unit,
    onNew: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val label = series.firstOrNull { it.id == selectedSeriesId }?.title
        ?: if (creatingSeries) "새 비교 묶음" else "없음"
    Box {
        OutlinedButton(onClick = { expanded = true }) { Text(label) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("없음") },
                onClick = { expanded = false; onSelect(null) },
            )
            series.forEach { item ->
                DropdownMenuItem(
                    text = { Text(item.title) },
                    onClick = { expanded = false; onSelect(item.id) },
                )
            }
            DropdownMenuItem(
                text = { Text("새 비교 묶음…") },
                onClick = { expanded = false; onNew() },
            )
        }
    }
}

@Composable
private fun DateTimeField(label: String, value: Long, onChange: (Long) -> Unit) {
    val context = LocalContext.current
    var showDate by remember { mutableStateOf(false) }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(formatMillis(value), style = MaterialTheme.typography.bodyLarge)
        }
        TextButton(onClick = { showDate = true }) { Text("변경") }
    }

    if (showDate) {
        val dateState = rememberDatePickerState(initialSelectedDateMillis = value)
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    val picked = dateState.selectedDateMillis
                    showDate = false
                    if (picked != null) {
                        val date = Instant.ofEpochMilli(picked).atZone(ZoneOffset.UTC).toLocalDate()
                        val current = Instant.ofEpochMilli(value).atZone(ZoneId.systemDefault())
                        TimePickerDialog(
                            context,
                            { _, hour, minute ->
                                onChange(
                                    date.atTime(hour, minute)
                                        .atZone(ZoneId.systemDefault())
                                        .toInstant()
                                        .toEpochMilli(),
                                )
                            },
                            current.hour,
                            current.minute,
                            true,
                        ).show()
                    }
                }) { Text("확인") }
            },
            dismissButton = {
                TextButton(onClick = { showDate = false }) { Text("취소") }
            },
        ) {
            DatePicker(state = dateState)
        }
    }
}
