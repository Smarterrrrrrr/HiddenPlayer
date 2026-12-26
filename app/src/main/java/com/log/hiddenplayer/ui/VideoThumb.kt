package com.log.hiddenplayer.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.log.hiddenplayer.util.VideoThumbCache
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun VideoThumb(
    file: File,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    /** 为 false 时只复用内存缓存，不触发新的解码（播放页使用） */
    allowLoad: Boolean = true,
) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(
        initialValue = VideoThumbCache.peek(file.absolutePath),
        key1 = file.absolutePath,
        key2 = allowLoad,
    ) {
        if (allowLoad && value == null) {
            // 滚动防抖：快速划过的格子 80ms 内就会离开组合、协程随之取消，
            // 不会把没停留的格子排进缩略图解码队列抢占 CPU / 解码器
            delay(80L)
            value = VideoThumbCache.load(context, file)
        }
    }
    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = null,
            contentScale = contentScale,
            modifier = modifier,
        )
    } else {
        Box(modifier.background(Color(0xFF1A1F27)))
    }
}
