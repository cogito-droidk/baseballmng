package com.example.baseballscoresheet

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.example.baseballscoresheet.data.AppSettings
import com.example.baseballscoresheet.data.DefaultDataRepository
import com.example.baseballscoresheet.data.ThemeMode
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import com.example.baseballscoresheet.ui.components.AppToastHost
import com.example.baseballscoresheet.ui.components.SplashOverlay
import com.example.baseballscoresheet.ui.share.ShareFileHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var repository: DefaultDataRepository
    var volumeKeyListener: ((android.view.KeyEvent) -> Boolean)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repository = (application as BaseballScoreSheetApp).repository
        lifecycleScope.launch(Dispatchers.IO) {
            ShareFileHelper.cleanupOldSharedFiles(applicationContext)
        }

        enableEdgeToEdge()
        setContent {
            val appSettings by repository.appSettings.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val isDarkTheme = when (appSettings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            LaunchedEffect(isDarkTheme) {
                val barStyle = if (isDarkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            BaseballScoreSheetTheme(
                darkTheme = isDarkTheme,
                themeColor = appSettings.themeColor,
                useRefinedUi = appSettings.useRefinedUi
            ) {
                var showSplash by rememberSaveable { mutableStateOf(true) }
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        MainNavigation(repository)
                        AppToastHost(
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                        SplashOverlay(
                            visible = showSplash,
                            onFinished = { showSplash = false }
                        )
                    }
                }
            }
        }
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        val keyCode = event.keyCode
        if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP || keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (volumeKeyListener?.invoke(event) == true) {
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onStop() {
        super.onStop()
        if (::repository.isInitialized) {
            repository.autoBackupManager.triggerOnBackgroundIfEnabled(applicationContext)
        }
    }
}
