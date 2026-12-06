package com.vibe.photomemo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.vibe.photomemo.data.Entry
import com.vibe.photomemo.media.PhotoStore
import com.vibe.photomemo.util.formatMillis
import java.io.File
import kotlin.math.max

/**
 * 전체 화면 사진 보기. 좌우로 넘겨 다음/이전 사진, 두 손가락으로 확대·이동.
 * 확대하지 않은 상태에서만 페이지 넘김이 동작한다.
 */
@Composable
fun PhotoViewer(
    entries: List<Entry>,
    startIndex: Int,
    onDismiss: () -> Unit,
    onCompare: ((String) -> Unit)? = null,
) {
    if (entries.isEmpty()) return
    val context = LocalContext.current
    val pager = rememberPagerState(
        initialPage = startIndex.coerceIn(0, entries.lastIndex),
    ) { entries.size }
    val shown = entries[pager.currentPage]

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                ZoomablePhoto(PhotoStore.photoFile(context, entries[page]))
            }

            Row(
                Modifier.fillMaxWidth().padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "닫기", tint = Color.White)
                }
                Spacer(Modifier.weight(1f))
                if (onCompare != null && entries.size > 1 && shown.id != entries.first().id) {
                    TextButton(onClick = { onCompare(shown.id) }) {
                        Text("겹쳐보기", color = Color.White)
                    }
                }
                Text(
                    "${pager.currentPage + 1} / ${entries.size}",
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(end = 12.dp),
                )
            }

            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    formatMillis(shown.takenAt),
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    shown.place.ifBlank { "위치 정보 없음" },
                    color = Color.White.copy(alpha = 0.75f),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun ZoomablePhoto(file: File) {
    val context = LocalContext.current
    // 확대해도 뭉개지지 않도록 화면 해상도보다 큰 비트맵으로 디코딩한다.
    val request = remember(file) {
        ImageRequest.Builder(context).data(file).size(2304).build()
    }
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }

    fun clamp(next: Offset, s: Float): Offset {
        val maxX = max(0f, (s - 1f) * box.width / 2f)
        val maxY = max(0f, (s - 1f) * box.height / 2f)
        return Offset(next.x.coerceIn(-maxX, maxX), next.y.coerceIn(-maxY, maxY))
    }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { box = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var pinching = false
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.count { it.pressed } > 1) pinching = true
                        if (pinching || scale > 1f) {
                            val zoomChange = event.calculateZoom()
                            val pan = event.calculatePan()
                            val next = if (zoomChange == 1f) scale else (scale * zoomChange).coerceIn(1f, 6f)
                            if (next != scale) {
                                scale = next
                                offset = clamp(offset, next)
                            }
                            if (pan != Offset.Zero) {
                                offset = if (next == 1f) Offset.Zero else clamp(offset + pan, next)
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        )
    }
}
