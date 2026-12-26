package com.log.hiddenplayer.ui

import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.log.hiddenplayer.ui.theme.appBackground
import com.log.hiddenplayer.util.StorageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderPickerScreen(onConfirm: (File) -> Unit, onCancel: (() -> Unit)? = null) {
    val context = LocalContext.current
    val roots = remember { StorageUtils.storageRoots(context) }
    var currentDir by remember { mutableStateOf<File?>(if (roots.size == 1) roots.first() else null) }
    var children by remember { mutableStateOf<List<File>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }

    val dir = currentDir
    val isRoot = dir != null && roots.any { it.absolutePath == dir.absolutePath }
    val canGoUp = dir != null && (!isRoot || roots.size > 1)

    fun goUp() {
        val d = currentDir ?: return
        val parent = d.parentFile
        currentDir = when {
            roots.any { it.absolutePath == d.absolutePath } -> if (roots.size > 1) null else d
            parent != null -> parent
            else -> null
        }
    }

    BackHandler(enabled = canGoUp || onCancel != null) {
        if (canGoUp) goUp() else onCancel?.invoke()
    }

    LaunchedEffect(dir) {
        if (dir == null) {
            children = emptyList()
            loading = false
            return@LaunchedEffect
        }
        loading = true
        children = withContext(Dispatchers.IO) {
            val list = dir.listFiles()?.filter { it.isDirectory } ?: emptyList()
            list.sortedWith(
                compareByDescending<File> { it.name.startsWith(".") }
                    .thenBy { it.name.lowercase(Locale.ROOT) },
            )
        }
        loading = false
    }

    val canConfirm = dir?.name?.startsWith(".") == true

    Scaffold(
        modifier = Modifier.appBackground(),
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = androidx.compose.ui.graphics.Color.Transparent,
                ),
                navigationIcon = {
                    if (canGoUp) {
                        IconButton(onClick = { goUp() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回上一级")
                        }
                    }
                },
                title = {
                    Column {
                        Text(
                            text = dir?.let { displayName(it) } ?: "选择存储位置",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (dir != null) {
                            Text(
                                text = dir.absolutePath,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                actions = {
                    if (onCancel != null) {
                        TextButton(onClick = onCancel) {
                            Text("取消")
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (dir != null) {
                Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        if (!canConfirm) {
                            Text(
                                text = "只能读取以 . 开头的隐藏文件夹，请点进一个带“隐藏”标记的文件夹。",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                        }
                        Button(
                            onClick = { onConfirm(dir) },
                            enabled = canConfirm,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (canConfirm) "读取这个隐藏文件夹" else "选择隐藏文件夹")
                        }
                    }
                }
            }
        },
    ) { padding ->
        Box(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            when {
                dir == null -> {
                    LazyColumn(Modifier.fillMaxSize()) {
                        item { SectionHint("选择一个存储位置") }
                        items(roots, key = { it.absolutePath }) { root ->
                            PickerRow(
                                name = displayName(root),
                                subtitle = root.absolutePath,
                                hidden = false,
                                badge = null,
                                onClick = { currentDir = root },
                            )
                        }
                    }
                }

                loading -> CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = MaterialTheme.colorScheme.primary,
                )

                children.isEmpty() -> Text(
                    text = "这个文件夹是空的，或者没有访问权限",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center),
                )

                else -> {
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(children, key = { it.absolutePath }) { child ->
                            val hidden = child.name.startsWith(".")
                            PickerRow(
                                name = child.name,
                                subtitle = null,
                                hidden = hidden,
                                badge = if (hidden) "隐藏" else null,
                                onClick = { currentDir = child },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 6.dp),
    )
}

@Composable
private fun PickerRow(
    name: String,
    subtitle: String?,
    hidden: Boolean,
    badge: String?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyLarge,
                color = if (hidden) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (badge != null) {
            Surface(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                shape = RoundedCornerShape(4.dp),
            ) {
                Text(
                    text = badge,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Spacer(Modifier.width(6.dp))
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        modifier = Modifier.padding(start = 20.dp),
    )
}

@Suppress("DEPRECATION")
private fun displayName(dir: File): String {
    val primary = Environment.getExternalStorageDirectory().absolutePath
    return when {
        dir.absolutePath == primary -> "内部存储"
        dir.absolutePath == "/storage" -> "存储"
        dir.parentFile?.absolutePath == "/storage" -> "存储卡"
        else -> dir.name
    }
}
