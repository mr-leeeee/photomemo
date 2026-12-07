@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.vibe.photomemo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vibe.photomemo.data.Entry
import com.vibe.photomemo.data.Series
import com.vibe.photomemo.media.PhotoStore
import com.vibe.photomemo.util.formatMillis

@Composable
fun SeriesDetailScreen(
    series: Series,
    entries: List<Entry>,
    onBack: () -> Unit,
    onAddCapture: () -> Unit,
    onAddGallery: () -> Unit,
    onOpen: (String) -> Unit,
    onDelete: () -> Unit,
    baseId: String? = null,
    onSetBase: (String) -> Unit = {},
    onDeleteEntry: (String) -> Unit = {},
    onCompare: (String) -> Unit = {},
) {
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    var showAddChoice by remember { mutableStateOf(false) }
    var entryToDelete by remember { mutableStateOf<String?>(null) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }

    val openAddChoice: () -> Unit = { showAddChoice = true }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(series.title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
                    }
                },
                actions = {
                    TextButton(onClick = openAddChoice) { Text("사진 추가") }
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = "묶음 삭제")
                    }
                },
            )
        },
    ) { padding ->
        if (entries.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(padding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("아직 사진이 없습니다.", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = openAddChoice) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("사진 추가")
                }
            }
        } else {
            LazyRow(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(entries, key = { _, entry -> entry.id }) { index, entry ->
                    Card(
                        modifier = Modifier
                            .width(280.dp)
                            .clickable { viewerIndex = index },
                    ) {
                        Column {
                            Box(Modifier.fillMaxWidth()) {
                                AsyncImage(
                                    model = PhotoStore.thumbFile(context, entry),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(240.dp)
                                        .clickable { viewerIndex = index },
                                    contentScale = ContentScale.Crop,
                                )
                                IconButton(
                                    onClick = {
                                        entryToDelete = entry.id
                                    },
                                    modifier = Modifier.align(Alignment.TopEnd),
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = "삭제")
                                }
                                IconButton(
                                    onClick = { onSetBase(entry.id) },
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(4.dp)
                                        .background(Color.Black.copy(alpha = 0.45f), CircleShape),
                                ) {
                                    Icon(
                                        Icons.Filled.Star,
                                        contentDescription = if (entry.id == baseId) "기준 사진" else "기준 사진으로 지정",
                                        tint = if (entry.id == baseId) MaterialTheme.colorScheme.primary
                                        else Color.White.copy(alpha = 0.85f),
                                    )
                                }
                            }
                            Column(
                                Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(formatMillis(entry.takenAt), style = MaterialTheme.typography.labelLarge)
                                Text(
                                    entry.place.ifBlank { "위치 정보 없음" },
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (entry.note.isNotBlank()) {
                                    Text(
                                        entry.note,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
                item {
                    OutlinedCard(onClick = openAddChoice, modifier = Modifier.width(160.dp).height(240.dp)) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Filled.Add, contentDescription = null)
                                Text("사진 추가", style = MaterialTheme.typography.labelLarge)
                            }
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
                TextButton(onClick = { showAddChoice = false; onAddGallery() }) { Text("갤러리") }
            },
            dismissButton = {
                TextButton(onClick = { showAddChoice = false; onAddCapture() }) { Text("촬영") }
            },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("묶음을 삭제할까요?") },
            text = { Text("사진은 그대로 남고 비교 묶음만 해제됩니다.") },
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

    viewerIndex?.let { index ->
        PhotoViewer(
            entries = entries,
            startIndex = index,
            onDismiss = { viewerIndex = null },
            onCompare = { id ->
                viewerIndex = null
                onCompare(id)
            },
        )
    }

    if (entryToDelete != null) {
        AlertDialog(
            onDismissRequest = { entryToDelete = null },
            title = { Text("사진을 삭제할까요?") },
            text = { Text("삭제한 사진은 시리즈에서 제외되고, 겹쳐보기 정렬값도 초기화됩니다.") },
            confirmButton = {
                TextButton(onClick = {
                    entryToDelete?.let { onDeleteEntry(it) }
                    entryToDelete = null
                }) { Text("삭제") }
            },
            dismissButton = {
                TextButton(onClick = { entryToDelete = null }) { Text("취소") }
            },
        )
    }
}
