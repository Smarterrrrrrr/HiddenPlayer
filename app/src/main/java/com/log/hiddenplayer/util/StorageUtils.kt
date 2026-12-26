package com.log.hiddenplayer.util

import android.content.Context
import android.os.Environment
import java.io.File

object StorageUtils {
    @Suppress("DEPRECATION")
    fun storageRoots(context: Context): List<File> {
        val seen = HashSet<String>()
        val roots = ArrayList<File>()

        fun add(dir: File?) {
            if (dir == null || !dir.exists() || !dir.isDirectory) return
            val key = runCatching { dir.canonicalPath }.getOrElse { dir.absolutePath }
            if (seen.add(key)) roots += dir
        }

        add(Environment.getExternalStorageDirectory())

        // 可移动存储（SD 卡）：/storage/XXXX-XXXX/Android/data/<pkg>/files -> 向上 4 级
        val appDirs = context.getExternalFilesDirs(null)
        for (dir in appDirs) {
            var p: File? = dir
            repeat(4) { p = p?.parentFile }
            add(p)
        }
        return roots
    }
}
