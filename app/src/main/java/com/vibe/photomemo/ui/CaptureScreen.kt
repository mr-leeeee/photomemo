@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.vibe.photomemo.ui

import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.vibe.photomemo.data.Entry
import com.vibe.photomemo.media.PhotoStore
import java.io.File

/**
 * 앱 안 카메라. 이전 사진을 반투명으로 겹쳐 보여줘 같은 구도로 다시 찍게 돕는다.
 * 촬영 결과는 photos/ 에 저장되고 파일명을 onDone으로 넘긴다.
 */
@Composable
fun CaptureScreen(
    ghost: Entry?,
    onDone: (String) -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var ghostAlpha by remember { mutableStateOf(0.35f) }
    var capturing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val executor = remember { ContextCompat.getMainExecutor(context) }
    val controller = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE)
        }
    }

    DisposableEffect(lifecycleOwner) {
        runCatching { controller.bindToLifecycle(lifecycleOwner) }
            .onFailure { error = "카메라를 열 수 없습니다: ${it.message}" }
        onDispose { runCatching { controller.unbind() } }
    }

    fun shoot() {
        if (capturing) return
        capturing = true
        error = null
        val (name, _) = PhotoStore.newTarget(context)
        val file = File(PhotoStore.dir(context), name)
        val options = ImageCapture.OutputFileOptions.Builder(file).build()
        controller.takePicture(
            options,
            executor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    if (file.length() == 0L) {
                        file.delete()
                        capturing = false
                        error = "사진을 저장하지 못했습니다"
                    } else {
                        onDone(name)
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    file.delete()
                    capturing = false
                    error = "촬영 실패: ${exception.message}"
                }
            },
        )
    }

    Scaffold(
        containerColor = Color.Black,
        topBar = {
            TopAppBar(
                title = { Text("사진 촬영") },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Filled.Close, contentDescription = "닫기", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                ),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color.Black),
        ) {
            Box(
                Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                // 촬영 결과(4:3)와 같은 비율의 틀. 미리보기와 가이드를 이 안에만 그린다.
                Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f).clipToBounds()) {
                    AndroidView(
                        factory = { ctx ->
                            PreviewView(ctx).apply {
                                scaleType = PreviewView.ScaleType.FILL_CENTER
                                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                this.controller = controller
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (ghost != null) {
                        AsyncImage(
                            model = PhotoStore.photoFile(context, ghost),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().alpha(ghostAlpha),
                        )
                        Canvas(Modifier.fillMaxSize()) {
                            val color = Color.White.copy(alpha = 0.35f)
                            for (i in 1..2) {
                                val x = size.width * i / 3f
                                val y = size.height * i / 3f
                                drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2f)
                                drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = 2f)
                            }
                        }
                    }
                }
            }

            if (ghost != null) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("이전 사진", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = ghostAlpha,
                        onValueChange = { ghostAlpha = it },
                        valueRange = 0f..0.85f,
                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    )
                }
            }

            error?.let {
                Text(
                    it,
                    color = Color(0xFFFF6B6B),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            Box(
                Modifier.fillMaxWidth().padding(vertical = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Button(
                    onClick = { shoot() },
                    enabled = !capturing,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        disabledContainerColor = Color.Gray,
                    ),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                    modifier = Modifier.size(72.dp),
                ) { }
            }
        }
    }
}
