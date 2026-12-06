@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.vibe.photomemo.ui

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vibe.photomemo.data.BackupItem
import com.vibe.photomemo.data.BackupStore
import com.vibe.photomemo.util.formatMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun BackupScreen(
    version: Int,
    onBack: () -> Unit,
    onPickFolder: () -> Unit,
    onBackup: () -> Unit,
    onRestore: (BackupItem) -> Unit,
    onShare: (BackupItem) -> Unit,
    onDelete: (BackupItem) -> Unit,
) {
    val context = LocalContext.current
    // 드라이브 폴더면 목록 조회가 네트워크를 타므로 화면 스레드에서 부르지 않는다.
    var loaded by remember { mutableStateOf(false) }
    var folder by remember { mutableStateOf<String?>(null) }
    var items by remember { mutableStateOf<List<BackupItem>>(emptyList()) }
    LaunchedEffect(version) {
        val (name, list) = withContext(Dispatchers.IO) {
            BackupStore.folderName(context) to BackupStore.list(context)
        }
        folder = name
        items = list
        loaded = true
    }
    var restoreTarget by remember { mutableStateOf<BackupItem?>(null) }
    var deleteTarget by remember { mutableStateOf<BackupItem?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("백업") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
                    }
                },
            )
        },
    ) { padding ->
        if (!loaded) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("백업 폴더", style = MaterialTheme.typography.labelLarge)
                    Text(
                        folder ?: "아직 선택하지 않았습니다",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "드라이브 폴더를 고르면 구글 드라이브 백업이 됩니다. 최근 5개만 보관합니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onPickFolder) {
                            Text(if (folder == null) "폴더 선택" else "폴더 변경")
                        }
                        if (folder != null) {
                            TextButton(onClick = onBackup) { Text("지금 백업") }
                        }
                    }
                    val last = items.firstOrNull()
                    if (last != null) {
                        Text(
                            "마지막 백업: ${formatMillis(last.modified)}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            if (folder == null) {
                Text(
                    "백업 폴더를 선택하면 ZIP 백업을 만들고, 필요할 때 복원할 수 있습니다.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else if (items.isEmpty()) {
                Text(
                    "백업 파일이 없습니다. `지금 백업`을 눌러 만드세요.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(items, key = { it.name }) { item ->
                        BackupRow(
                            item = item,
                            onShare = { onShare(item) },
                            onRestore = { restoreTarget = item },
                            onDelete = { deleteTarget = item },
                        )
                    }
                }
            }
        }
    }

    restoreTarget?.let { item ->
        AlertDialog(
            onDismissRequest = { restoreTarget = null },
            title = { Text("이 백업을 복원할까요?") },
            text = {
                Text(
                    "현재 기록에 합칩니다. 같은 기록은 건너뛰고, 백업에만 있는 기록과 사진을 추가합니다.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    restoreTarget = null
                    onRestore(item)
                }) { Text("복원") }
            },
            dismissButton = {
                TextButton(onClick = { restoreTarget = null }) { Text("취소") }
            },
        )
    }

    deleteTarget?.let { item ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("백업 파일을 삭제할까요?") },
            text = { Text("${item.name}\n앱의 기록과 사진은 그대로 남습니다.") },
            confirmButton = {
                TextButton(onClick = {
                    deleteTarget = null
                    onDelete(item)
                }) { Text("삭제") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("취소") }
            },
        )
    }
}

@Composable
private fun BackupRow(
    item: BackupItem,
    onShare: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    item.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${formatMillis(item.modified)} · ${formatSize(item.size)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onShare) {
                Icon(Icons.Filled.Share, contentDescription = "공유")
            }
            IconButton(onClick = onRestore) {
                Icon(Icons.Filled.Refresh, contentDescription = "복원")
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "삭제")
            }
        }
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / 1048576.0)
    bytes >= 1024L -> "${bytes / 1024} KB"
    else -> "$bytes B"
}
