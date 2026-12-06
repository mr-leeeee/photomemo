package com.vibe.photomemo

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vibe.photomemo.data.MemoViewModel
import com.vibe.photomemo.ui.App
import com.vibe.photomemo.ui.PhotoMemoTheme

class MainActivity : ComponentActivity() {

    private val vm: MemoViewModel by viewModels()
    private var captureRequest by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val launch = intent
        if (savedInstanceState == null && launch?.action == ACTION_CAPTURE) {
            captureRequest = true
            // 회전 등으로 액티비티가 다시 만들어질 때 촬영이 재실행되지 않도록 한 번만 소비한다.
            launch.action = null
        }
        setContent {
            PhotoMemoTheme {
                App(vm, captureRequest) { captureRequest = false }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == ACTION_CAPTURE) captureRequest = true
    }

    companion object {
        const val ACTION_CAPTURE = "com.vibe.photomemo.action.CAPTURE"
    }
}
