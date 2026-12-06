@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.vibe.photomemo.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

/**
 * 갤러리에서 가져온 사진을 저장하기 전에 회전·배율을 맞춘다.
 * 두 손가락 제스처와 슬라이더로 조정하고, 저장 시 사진에 구워 넣는다.
 */
@Composable
fun GalleryAdjustScreen(
    uri: Uri,
    onCancel: () -> Unit,
    onSave: (rotate: Float, scale: Float) -> Unit,
) {
    var rotate by remember { mutableStateOf(0f) }
    var scale by remember { mutableStateOf(1f) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("사진 조정") },
                navigationIcon = {
                    TextButton(onClick = onCancel) { Text("취소") }
                },
                actions = {
                    TextButton(onClick = { onSave(rotate, scale) }) { Text("저장") }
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
                    .pointerInput(uri) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                val zoom = event.calculateZoom()
                                val spin = event.calculateRotation()
                                if (zoom != 1f) scale = (scale * zoom).coerceIn(0.2f, 3f)
                                if (spin != 0f) rotate = (rotate + spin + 180f).mod(360f) - 180f
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } while (event.changes.any { it.pressed })
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = uri,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            rotationZ = rotate
                            scaleX = scale
                            scaleY = scale
                        },
                )
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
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
                TextButton(onClick = { rotate = 0f; scale = 1f }) { Text("초기화") }
                Text(
                    "사진을 두 손가락으로 돌리거나 슬라이더로 맞춘 뒤 저장하세요.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
