package com.log.hiddenplayer.ui

import android.view.WindowManager
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable
fun HiddenPlayerApp(vm: MainViewModel) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> vm.refreshAccess()
                Lifecycle.Event.ON_STOP -> vm.lockNow()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 开启应用锁时禁止截屏，并让最近任务里不显示内容
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lockEnabled = vm.settings.lockEnabled
    DisposableEffect(activity, lockEnabled) {
        val window = activity?.window
        if (window != null) {
            if (lockEnabled) {
                window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
        onDispose {
            if (lockEnabled) window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        when {
            lockEnabled && vm.locked -> AppLockScreen(vm)
            !vm.hasAccess -> PermissionScreen(onRecheck = vm::refreshAccess)
            vm.selectedFolderPath == null -> FolderPickerScreen(onConfirm = vm::selectFolder)
            else -> GalleryFlow(vm = vm)
        }
    }
}
