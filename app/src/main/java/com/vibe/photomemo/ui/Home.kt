@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.vibe.photomemo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vibe.photomemo.data.CaptureMode
import com.vibe.photomemo.data.Entry
import com.vibe.photomemo.data.MemoData
import com.vibe.photomemo.data.Series
import com.vibe.photomemo.media.PhotoStore
import com.vibe.photomemo.util.formatMillis
import java.time.LocalDate
import java.time.ZoneId

enum class RangeFilter(val label: String) {
    ALL("전체"),
    TODAY("오늘"),
    WEEK("이번 주"),
    MONTH("이번 달");

    fun start(): Long {
        val zone = ZoneId.systemDefault()
        val date = when (this) {
            ALL -> return Long.MIN_VALUE
            TODAY -> LocalDate.now()
            WEEK -> LocalDate.now().minusDays(6)
            MONTH -> LocalDate.now().withDayOfMonth(1)
        }
        return date.atStartOfDay(zone).toInstant().toEpochMilli()
    }
}

@Composable
fun HomeScreen(
    data: MemoData,
    onOpen: (String) -> Unit,
    onCapture: () -> Unit,
    onCompare: () -> Unit,
    onCompareGallery: () -> Unit,
    onOpenSeries: (String) -> Unit,
    onImport: () -> Unit,
    onBackup: () -> Unit,
    onExport: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var range by rememberSaveable { mutableStateOf(RangeFilter.ALL) }
    var showPhoto by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var showCaptureMode by remember { mutableStateOf(false) }
    var showAddChoice by remember { mutableStateOf(false) }
    var showCompareChoice by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var captureMode by remember { mutableStateOf(CaptureMode.get(context)) }

    val items = remember(data, query, range) {
        val start = range.start()
        val seriesIds = data.series.map { it.id }.toSet()
        val bySeries = data.entries.groupBy { it.seriesId }

        val groups = data.series.mapNotNull { series ->
            val members = bySeries[series.id].orEmpty().sortedBy { it.takenAt }
            val time = members.maxOfOrNull { it.takenAt } ?: series.createdAt
            val matches = query.isBlank() ||
                series.title.contains(query, true) ||
                members.any { it.place.contains(query, true) || it.note.contains(query, true) }
            if (time < start || !matches) null else HomeItem.Group(series, members, time)
        }

        val singles = data.entries
            .filter { it.seriesId == null || it.seriesId !in seriesIds }
            .filter {
                it.takenAt >= start &&
                    (query.isBlank() || it.place.contains(query, true) || it.note.contains(query, true))
            }
            .map { HomeItem.Single(it, it.takenAt) }

        (singles + groups).sortedByDescending { it.time }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("사진메모") },
                actions = {
                    TextButton(onClick = { showPhoto = !showPhoto }) {
                        Text(if (showPhoto) "목록만" else "사진")
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "더보기")
                        }
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("촬영 방식") },
                                onClick = { menuOpen = false; showCaptureMode = true },
                            )
                            DropdownMenuItem(
                                text = { Text("갤러리에서 가져오기") },
                                onClick = { menuOpen = false; onImport() },
                            )
                            DropdownMenuItem(
                                text = { Text("비교 촬영") },
                                onClick = { menuOpen = false; showCompareChoice = true },
                            )
                            DropdownMenuItem(
                                text = { Text("사진 찍기") },
                                onClick = { menuOpen = false; onCapture() },
                            )
                            DropdownMenuItem(
                                text = { Text("사용법") },
                                onClick = { menuOpen = false },
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ExtendedFloatingActionButton(
                    onClick = { showCompareChoice = true },
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ) {
                    Text("비교 촬영")
                }
                ExtendedFloatingActionButton(
                    onClick = { showAddChoice = true },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("사진") },
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                label = { Text("위치·메모 검색") },
                singleLine = true,
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RangeFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = range == filter,
                        onClick = { range = filter },
                        label = { Text(filter.label) },
                    )
                }
            }
            if (items.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (data.entries.isEmpty() && data.series.isEmpty()) {
                            "아직 기록이 없습니다.\n사진 버튼으로 첫 기록을 남겨보세요."
                        } else {
                            "조건에 맞는 기록이 없습니다."
                        },
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(items, key = { it.key }) { item ->
                        when (item) {
                            is HomeItem.Single -> EntryCard(
                                entry = item.entry,
                                showPhoto = showPhoto,
                                onClick = { onOpen(item.entry.id) },
                            )
                            is HomeItem.Group -> SeriesCard(
                                series = item.series,
                                entries = item.entries,
                                showPhoto = showPhoto,
                                onClick = { onOpenSeries(item.series.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddChoice) {
        AlertDialog(
            onDismissRequest = { showAddChoice = false },
            title = { Text("사진 추가") },
            text = { Text("어디서 사진을 가져올까요?") },
            confirmButton = {
                TextButton(onClick = { showAddChoice = false; onImport() }) { Text("갤러리") }
            },
            dismissButton = {
                TextButton(onClick = { showAddChoice = false; onCapture() }) { Text("카메라") }
            },
        )
    }

    if (showCompareChoice) {
        AlertDialog(
            onDismissRequest = { showCompareChoice = false },
            title = { Text("비교 촬영") },
            text = { Text("새 비교 묶음을 무엇으로 시작할까요?") },
            confirmButton = {
                TextButton(onClick = { showCompareChoice = false; onCompareGallery() }) { Text("갤러리") }
            },
            dismissButton = {
                TextButton(onClick = { showCompareChoice = false; onCompare() }) { Text("촬영") }
            },
        )
    }
}

@Composable
private fun CaptureModeOption(
    title: String,
    desc: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(Modifier.padding(start = 8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private sealed interface HomeItem {
    val time: Long
    val key: String

    data class Single(val entry: Entry, override val time: Long) : HomeItem {
        override val key = "e:${entry.id}"
    }

    data class Group(
        val series: Series,
        val entries: List<Entry>,
        override val time: Long,
    ) : HomeItem {
        override val key = "s:${series.id}"
    }
}

@Composable
private fun EntryCard(
    entry: Entry,
    showPhoto: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = if (showPhoto) 12.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showPhoto) {
                AsyncImage(
                    model = PhotoStore.thumbFile(context, entry),
                    contentDescription = null,
                    modifier = Modifier.size(84.dp).clip(MaterialTheme.shapes.small),
                    contentScale = ContentScale.Crop,
                )
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(formatMillis(entry.takenAt), style = MaterialTheme.typography.labelLarge)
                if (entry.place.isNotBlank()) {
                    Text(
                        entry.place,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (entry.note.isNotBlank()) {
                    Text(
                        entry.note,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SeriesCard(
    series: Series,
    entries: List<Entry>,
    showPhoto: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val cover = entries.maxByOrNull { it.takenAt }
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = if (showPhoto) 12.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showPhoto) {
                if (cover != null) {
                    AsyncImage(
                        model = PhotoStore.thumbFile(context, cover),
                        contentDescription = null,
                        modifier = Modifier.size(84.dp).clip(MaterialTheme.shapes.small),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(
                        Modifier
                            .size(84.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                }
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(series.title, style = MaterialTheme.typography.titleSmall)
                Text(
                    "비교 묶음 · 사진 ${entries.size}장",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (cover != null) {
                    Text(formatMillis(cover.takenAt), style = MaterialTheme.typography.labelLarge)
                    if (cover.place.isNotBlank()) {
                        Text(
                            cover.place,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}