package com.example.yingshizhuizong

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.yingshizhuizong.ui.navigation.AppRoot
import com.example.yingshizhuizong.ui.theme.YingshizhuizongTheme

class MainActivity : ComponentActivity() {

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) {
                Toast.makeText(
                    this,
                    "未开启通知权限，上映提醒不会弹出；可随时在「设置 → 通知权限」中开启",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

    /** 分享链接里的影片（tmdbId + 类型），为 null 表示普通启动 */
    private var sharedTmdbId by mutableStateOf<Int?>(null)
    private var sharedType by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // 只在首次启动时请求，避免每次打开都弹；之后可在设置页重新申请
            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        handleDeepLink(intent)

        setContent {
            YingshizhuizongTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppRoot(sharedTmdbId = sharedTmdbId, sharedType = sharedType)
                }
            }
        }
    }

    /** App 已在运行时的分享链接点击 */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLink(intent)
    }

    /**
     * 解析 yingshi://shared?tmdbId=123&type=MOVIE
     * scheme = yingshi，host = shared。
     */
    private fun handleDeepLink(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme != "yingshi" || data.host != "shared") return
        val tmdbId = data.getQueryParameter("tmdbId")?.toIntOrNull() ?: return
        val type = data.getQueryParameter("type") ?: "MOVIE"
        sharedTmdbId = tmdbId
        sharedType = type
    }
}