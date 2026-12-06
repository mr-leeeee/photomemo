@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.vibe.photomemo.ui

import android.net.Uri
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vibe.photomemo.data.Entry
import com.vibe.photomemo.media.PhotoStore

/**
 * 갤러리에서 고른 사진을 저장하기 전에 회전·배율(·위치)을 맞춘다.
 * base가 있으면 비교 묶음의 첫 사진을 기준으로 겹쳐 보며 맞추고,
 * 저장 시 기준 사진에 맞춘 위치·배율·회전을 돌려준다.
 */
@Composable
fun GalleryAdjustScreen(
    uri: Uri,
    base: Entry? = null,
    onCancel: () -> Unit,
    onSave: (offsetX: Float, offsetY: Float, scale: Float, rotate: Float) -> Unit,
) {
    val context = LocalContext.current
    var box by remember { mutableStateOf(IntSize.Zero) }
    var rotate by remember { mutableStateOf(0f) }
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var alpha by remember { mutableStateOf(0.5f) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (base != null) "사진 맞추기" else "사진 조정") },
                navigationIcon = {
                    TextButton(onClick = onCancel) { Text("취소") }
                },
                actions = {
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
                    .pointerInput(uri, base?.id) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                val zoom = event.calculateZoom()
                                val spin = event.calculateRotation()
                                val pan = event.calculatePan()
                                if (zoom != 1f) scale = (scale * zoom).coerceIn(0.2f, 5f)
                                if (spin != 0f) rotate = (rotate + spin + 180f).mod(360f) - 180f
                                // 기준 사진이 있을 때만 위치를 맞춘다.
                                if (base != null && pan != Offset.Zero) offset += pan
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } while (event.changes.any { it.pressed })
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (base != null) {
                    AsyncImage(
                        model = PhotoStore.photoFile(context, base),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                AsyncImage(
                    model = uri,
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
                            this.alpha = if (base != null) alpha else 1f
                        },
                )
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                if (base != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("투명도", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = alpha,
                            onValueChange = { alpha = it },
                            valueRange = 0.05f..1f,
                            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                        )
                        Text("${(alpha * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("회전", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = rotate,
                        onValueChange = { rotate = it },
                        valueRange = -180f..180f,
                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    )
                    Text("${rotate.toInt()}°", style = MaterialTheme.typography.labelSmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("배율", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = scale,
                        onValueChange = { scale = it },
                        valueRange = 0.2f..3f,
                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    )
                    Text("${String.format(java.util.Locale.US, "%.1f", scale)}×", style = MaterialTheme.typography.labelSmall)
                }
                TextButton(onClick = {
                    rotate = 0f
                    scale = 1f
                    offset = Offset.Zero
                    alpha = 0.5f
                }) { Text("초기화") }
                Text(
                    if (base != null) "첫 사진에 겹쳐 보고, 사진을 끌거나 두 손가락으로 맞춘 뒤 저장하세요."
                    else "사진을 두 손가락으로 돌리거나 슬라이더로 맞춘 뒤 저장하세요.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
