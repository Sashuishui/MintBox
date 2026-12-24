package com.mintbox.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import com.mintbox.app.ui.RootScreen
import com.mintbox.app.ui.theme.MintBoxTheme
import com.mintbox.app.update.Update

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MintBoxTheme {
                // 静默检查更新：12 小时内只查一次，没网或失败都不打扰
                LaunchedEffect(Unit) { Update.checkQuietly(applicationContext) }
                RootScreen()
            }
        }
    }
}
