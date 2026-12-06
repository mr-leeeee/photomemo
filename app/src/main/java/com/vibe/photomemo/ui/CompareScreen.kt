@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.vibe.photomemo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vibe.photomemo.data.Entry
import com.vibe.photomemo.media.PhotoStore
import com.vibe.photomemo.util.formatMillis
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay

/**
 * 기준 사진 위에 다른 사진을 겹쳐 변화를 확인한다.
 * 끌어서 이동, 두 손가락으로 크기·회전을 맞추고, 투명도나 깜빡임으로 차이를 본다.
 */
@Composable
fun CompareScreen(
    base: Entry,
    target: Entry,
    onBack: () -> Unit,
    onSave: (x: Float, y: Float, scale: Float, rotate: Float) -> Unit,
) {
    val context = LocalContext.current
    var box by remember { mutableStateOf(IntSize.Zero) }
    var offset by remember(base.id, target.id) { mutableStateOf(Offset.Zero) }
    // 정렬은 기준 사진에 맞춘 값이다. 기준이 바뀌면(기준 사진을 지웠으면) 저장값을 쓰지 않는다.
    val aligned = target.alignBaseId == base.id
    var scale by remember(base.id, target.id) { mutableStateOf(if (aligned) target.alignScale else 1f) }
    var rotate by remember(base.id, target.id) { mutableStateOf(if (aligned) target.alignRotate else 0f) }
    var alpha by remember { mutableStateOf(0.5f) }
    var blinking by remember { mutableStateOf(false) }
    var overlayOn by remember { mutableStateOf(true) }
    var placed by remember(base.id, target.id) { mutableStateOf(false) }

    // 저장된 위치는 화면 대비 비율이라, 화면 크기를 안 뒤에 픽셀로 바꾼다.
    LaunchedEffect(box, target.id) {
        if (!placed && box.width > 0 && box.height > 0) {
            offset = if (aligned) {
                Offset(target.alignX * box.width, target.alignY * box.height)
            } else {
                Offset.Zero
            }
            placed = true
        }
    }

    LaunchedEffect(blinking) {
        overlayOn = true
        while (blinking) {
            delay(600)
            overlayOn = !overlayOn
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("겹쳐보기") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
                    }
                },
                actions = {
                    TextButton(onClick = {
                        offset = Offset.Zero
                        scale = 1f
                        rotate = 0f
                    }) { Text("초기화") }
                    TextButton(onClick = {
                        onSave(
                            if (box.width == 0) 0f else offset.x / box.width,
                            if (box.height == 0) 0f else offset.y / box.height,
                            scale,
                            rotate,
                        )
                    }) { Text("저장") }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color.Black)
                    .onSizeChanged { box = it }
                    .pointerInput(base.id, target.id) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                val zoom = event.calculateZoom()
                                val spin = event.calculateRotation()
                                val pan = event.calculatePan()
                                if (zoom != 1f) scale = (scale * zoom).coerceIn(0.2f, 5f)
                                if (spin != 0f) rotate += spin
                                if (pan != Offset.Zero) offset += pan
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } while (event.changes.any { it.pressed })
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = PhotoStore.photoFile(context, base),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
                AsyncImage(
                    model = PhotoStore.photoFile(context, target),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            rotationZ = rotate
                            translationX = offset.x
                            translationY = offset.y
                            this.alpha = if (blinking) (if (overlayOn) 1f else 0f) else alpha
                        },
                )
            }

            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(
                    "겹친 사진: ${formatMillis(target.takenAt)} · 기준: ${formatMillis(base.takenAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("투명도", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = alpha,
                        onValueChange = { alpha = it },
                        valueRange = 0.05f..1f,
                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    )
                    TextButton(onClick = { blinking = !blinking }) {
                        Text(if (blinking) "깜빡임 끄기" else "깜빡임")
                    }
                }
                Text(
                    "사진을 끌어서 맞추고, 두 손가락으로 크기·회전을 조정하세요.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
