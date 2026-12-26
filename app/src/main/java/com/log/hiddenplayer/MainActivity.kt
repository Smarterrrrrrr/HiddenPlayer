package com.log.hiddenplayer

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.log.hiddenplayer.ui.HiddenPlayerApp
import com.log.hiddenplayer.ui.MainViewModel
import com.log.hiddenplayer.ui.theme.HiddenPlayerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        setContent {
            val vm: MainViewModel = viewModel()
            HiddenPlayerTheme(accentArgb = vm.settings.themeAccentArgb) {
                HiddenPlayerApp(vm)
            }
        }
    }
}
