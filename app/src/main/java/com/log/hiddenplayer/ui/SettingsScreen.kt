package com.log.hiddenplayer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.log.hiddenplayer.data.IMAGE_AUTOPLAY_MAX_SEC
import com.log.hiddenplayer.data.IMAGE_AUTOPLAY_MIN_SEC
import com.log.hiddenplayer.data.LivePlayMode
import com.log.hiddenplayer.ui.theme.ThemeColorPalette
import com.log.hiddenplayer.ui.theme.appBackground
import java.io.File
import kotlin.math.roundToInt

internal val TextColorPalette: List<Pair<String, Long>> = listOf(
    "白色" to 0xFFFFFFFFL,
    "浅灰" to 0xFFB0B8C4L,
    "黄色" to 0xFFF2C14EL,
    "橙色" to 0xFFFFA45CL,
    "红色" to 0xFFFF7A7AL,
    "粉色" to 0xFFFF8FB1L,
    "紫色" to 0xFFC6A0FFL,
    "蓝色" to 0xFF6FB7FFL,
    "青色" to 0xFF5FE1D6L,
    "绿色" to 0xFF7CE38BL,
)

private enum class PickTarget { HIDDEN_FOLDER, FAVORITES_DIR }

private enum class PatternStage {
    ENABLE_NEW,
    ENABLE_CONFIRM,
    CHANGE_OLD,
    CHANGE_NEW,
    CHANGE_CONFIRM,
    DISABLE_VERIFY,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    var pickTarget by remember { mutableStateOf<PickTarget?>(null) }
    var showTrash by remember { mutableStateOf(false) }
    var confirmRestore by remember { mutableStateOf(false) }

    var patternStage by remember { mutableStateOf<PatternStage?>(null) }
    var firstPattern by remember { mutableStateOf("") }
    var patternError by remember { mutableStateOf<String?>(null) }
    var patternResetKey by remember { mutableStateOf(0) }

    val bioAvailable = remember { isBiometricAvailable(context) }

    pickTarget?.let { target ->
        FolderPickerScreen(
            onConfirm = { dir ->
                if (target == PickTarget.HIDDEN_FOLDER) {
                    vm.selectFolder(dir)
                } else {
                    vm.changeFavoritesDir(dir)
                }
                pickTarget = null
            },
            onCancel = { pickTarget = null },
        )
        return
    }

    if (showTrash) {
        TrashScreen(vm = vm, onBack = { showTrash = false })
        return
    }

    patternStage?.let { stage ->
        PatternStageScreen(
            stage = stage,
            errorText = patternError,
            resetKey = patternResetKey,
            onCancel = {
                patternStage = null
                patternError = null
                firstPattern = ""
            },
            onCompleted = { pattern ->
                when (stage) {
                    PatternStage.ENABLE_NEW -> {
                        firstPattern = pattern
                        patternError = null
                        patternStage = PatternStage.ENABLE_CONFIRM
                    }
                    PatternStage.ENABLE_CONFIRM -> {
                        if (pattern == firstPattern) {
                            vm.savePattern(pattern)
                            patternStage = null
                            patternError = null
                            firstPattern = ""
                        } else {
                            firstPattern = ""
                            patternError = "两次绘制不一致，请重新设置"
                            patternStage = PatternStage.ENABLE_NEW
                            patternResetKey++
                        }
                    }
                    PatternStage.CHANGE_OLD -> {
                        if (vm.verifyPattern(pattern)) {
                            patternError = null
                            patternStage = PatternStage.CHANGE_NEW
                        } else {
                            patternError = "图案不正确，请重试"
                            patternResetKey++
                        }
                    }
                    PatternStage.CHANGE_NEW -> {
                        firstPattern = pattern
                        patternError = null
                        patternStage = PatternStage.CHANGE_CONFIRM
                    }
                    PatternStage.CHANGE_CONFIRM -> {
                        if (pattern == firstPattern) {
                            vm.savePattern(pattern)
                            patternStage = null
                            patternError = null
                            firstPattern = ""
                        } else {
                            firstPattern = ""
                            patternError = "两次绘制不一致，请重新绘制新图案"
                            patternStage = PatternStage.CHANGE_NEW
                            patternResetKey++
                        }
                    }
                    PatternStage.DISABLE_VERIFY -> {
                        if (vm.verifyPattern(pattern)) {
                            vm.disableLock()
                            patternStage = null
                            patternError = null
                        } else {
                            patternError = "图案不正确，请重试"
                            patternResetKey++
                        }
                    }
                }
            },
        )
        return
    }

    BackHandler(onBack = onBack)

    val settings = vm.settings
    val knownFolders = vm.knownFolders

    Scaffold(
        modifier = Modifier.appBackground(),
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                        )
                    }
                },
                title = { Text("设置") },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            SectionTitle("主题颜色")
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(vertical = 14.dp)) {
                    Text(
                        text = "19 种强调色可选，背景、卡片、按钮和图标都会跟着变色；点选立即生效。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(ThemeColorPalette, key = { it.first }) { pair ->
                            val selected = pair.second == settings.themeAccentArgb
                            val swatch = Color(pair.second.toInt())
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(swatch)
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) Color.White else MaterialTheme.colorScheme.outline,
                                            shape = CircleShape,
                                        )
                                        .clickable { vm.setThemeAccent(pair.second) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = "已选",
                                            tint = if (swatch.luminance() > 0.55f) {
                                                Color(0xCC11151A)
                                            } else {
                                                Color.White
                                            },
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = pair.first,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            SectionTitle("存储位置")
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
            ) {
                Column {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { pickTarget = PickTarget.HIDDEN_FOLDER }
                            .padding(14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "隐藏文件夹",
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "更换",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = vm.selectedFolderPath ?: "未设置",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "应用只读取这个以 . 开头的文件夹（含子文件夹）里的媒体文件。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = "已记住的隐藏文件夹",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        if (knownFolders.isEmpty()) {
                            Text(
                                text = "还没有记住的文件夹",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        knownFolders.forEach { path ->
                            val current = path == vm.selectedFolderPath
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = File(path).name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (current) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = path,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (current) {
                                    Text(
                                        text = "当前",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                    )
                                } else {
                                    TextButton(onClick = { vm.switchFolder(path) }) { Text("切换") }
                                }
                                TextButton(onClick = { vm.removeKnownFolder(path) }) { Text("移除") }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { pickTarget = PickTarget.FAVORITES_DIR }
                            .padding(14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "收藏文件夹",
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "更换",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = vm.favoritesDir.absolutePath,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "真实存在的隐藏目录，里面的媒体会自动视为收藏；取消收藏时文件会移回隐藏文件夹。更换前旧收藏文件夹需为空。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("收藏时自动移动文件", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = "开启后点收藏会把文件移入收藏文件夹；关闭则只在应用内标记。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.autoMoveFavorite,
                            onCheckedChange = vm::setAutoMoveFavorite,
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            SectionTitle("播放与浏览")
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Text("Live 图播放方式", style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "滑到 Live 图时：自动播放一次后停在封面、循环播放，或只显示封面等你点击。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                        val modes = LivePlayMode.entries
                        ChoiceRow(
                            options = modes.map { it.label },
                            selectedIndex = modes.indexOf(settings.livePlayMode).coerceAtLeast(0),
                            onSelect = { vm.setLivePlayMode(modes[it]) },
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "自动播放时图片停留时间",
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${settings.imageAutoPlaySec} 秒",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "开启自动播放后，停在图片上等待这么久会自动滑到下一张；视频和 Live 图仍按播放进度自动下滑。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(2.dp))
                        Slider(
                            value = settings.imageAutoPlaySec.toFloat(),
                            onValueChange = { vm.setImageAutoPlaySec(it.roundToInt()) },
                            valueRange = IMAGE_AUTOPLAY_MIN_SEC.toFloat()..IMAGE_AUTOPLAY_MAX_SEC.toFloat(),
                            steps = IMAGE_AUTOPLAY_MAX_SEC - IMAGE_AUTOPLAY_MIN_SEC - 1,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "$IMAGE_AUTOPLAY_MIN_SEC 秒",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = "$IMAGE_AUTOPLAY_MAX_SEC 秒",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Text("网格列数", style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "缩略图每行显示的列数，列数越少缩略图越大。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                        val cols = listOf(2, 3, 4, 5)
                        ChoiceRow(
                            options = cols.map { "$it 列" },
                            selectedIndex = cols.indexOf(settings.gridColumns.coerceIn(2, 5)).coerceAtLeast(0),
                            onSelect = { vm.setGridColumns(cols[it]) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            SectionTitle("隐私与安全")
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("应用锁", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = "启动或从后台返回时需绘制图案解锁；开启期间禁止截屏、最近任务不显示画面。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.lockEnabled,
                            onCheckedChange = { checked ->
                                patternError = null
                                firstPattern = ""
                                patternStage = if (checked) PatternStage.ENABLE_NEW else PatternStage.DISABLE_VERIFY
                            },
                        )
                    }

                    if (settings.lockEnabled) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("指纹解锁", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = if (bioAvailable) {
                                        "解锁时优先弹出指纹，也可点“使用图案”。"
                                    } else {
                                        "本机未录入指纹或指纹不可用。"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = settings.biometricUnlock && bioAvailable,
                                onCheckedChange = vm::setBiometricUnlock,
                                enabled = bioAvailable,
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    patternError = null
                                    firstPattern = ""
                                    patternStage = PatternStage.CHANGE_OLD
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "修改图案",
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "修改",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            SectionTitle("回收站")
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showTrash = true }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("应用内回收站", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = "${vm.trashRecords.size} 个文件 · 在网格长按多选删除的文件先放到这里",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = "查看",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            SectionTitle("备份与恢复")
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
            ) {
                Column {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { vm.backupToSelectedFolder() }
                            .padding(14.dp),
                    ) {
                        Text("备份到当前隐藏文件夹", style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "把收藏、观看记录、播放进度、颜色设置等保存为隐藏文件夹里的 .hiddenplayer_backup_*.json（不含应用锁）。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { confirmRestore = true }
                            .padding(14.dp),
                    ) {
                        Text("从隐藏文件夹恢复", style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "读取当前隐藏文件夹里最新的备份并覆盖上述记录；隐藏文件夹路径与收藏文件夹路径保持不变。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            SectionTitle("播放画面文字颜色")
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = Color(settings.nameColorArgb.toInt()))) {
                            append("IMG_20241226_101010")
                        }
                        withStyle(SpanStyle(color = Color(settings.extColorArgb.toInt()))) {
                            append(".jpg")
                        }
                    },
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(14.dp),
                )
            }

            Spacer(Modifier.height(14.dp))
            ColorSettingRow(
                title = "文件名颜色",
                selectedArgb = settings.nameColorArgb,
                onSelect = vm::setNameColor,
            )
            Spacer(Modifier.height(14.dp))
            ColorSettingRow(
                title = "扩展名颜色",
                selectedArgb = settings.extColorArgb,
                onSelect = vm::setExtColor,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "颜色立即生效：播放页面底部显示文件名（不含扩展名）和扩展名，分别使用这里的颜色。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text("恢复备份？") },
            text = {
                Text("将用当前隐藏文件夹里最新的备份覆盖收藏、观看记录、播放进度、颜色设置和隐藏文件夹列表（不含应用锁图案）。")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestore = false
                    vm.restoreFromSelectedFolder()
                }) { Text("恢复") }
            },
            dismissButton = {
                TextButton(onClick = { confirmRestore = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun PatternStageScreen(
    stage: PatternStage,
    errorText: String?,
    resetKey: Int,
    onCancel: () -> Unit,
    onCompleted: (String) -> Unit,
) {
    val (title, subtitle) = when (stage) {
        PatternStage.ENABLE_NEW -> "设置应用锁图案" to "按住拖动连接至少 $MIN_PATTERN_LENGTH 个点"
        PatternStage.ENABLE_CONFIRM -> "确认应用锁图案" to "再绘制一次刚才的图案"
        PatternStage.CHANGE_OLD -> "验证当前图案" to "绘制现在的图案"
        PatternStage.CHANGE_NEW -> "设置新图案" to "绘制至少 $MIN_PATTERN_LENGTH 个点的新图案"
        PatternStage.CHANGE_CONFIRM -> "确认新图案" to "再绘制一次刚才的新图案"
        PatternStage.DISABLE_VERIFY -> "关闭应用锁" to "绘制当前图案以关闭应用锁"
    }
    BackHandler(onBack = onCancel)
    PatternPad(
        title = title,
        subtitle = subtitle,
        errorText = errorText,
        resetKey = resetKey,
        onCompleted = onCompleted,
        onCancel = onCancel,
    )
}

@Composable
private fun SectionTitle(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 9.dp),
    ) {
        Box(
            modifier = Modifier
                .size(width = 3.dp, height = 14.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.primary),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun ChoiceRow(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant,
                    )
                    .clickable { onSelect(index) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ColorSettingRow(
    title: String,
    selectedArgb: Long,
    onSelect: (Long) -> Unit,
) {
    val currentName = TextColorPalette.firstOrNull { it.second == selectedArgb }?.first ?: "自定义"
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = currentName,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(TextColorPalette, key = { it.first }) { pair ->
                val argb = pair.second
                val selected = argb == selectedArgb
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(argb.toInt()))
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) Color.White else MaterialTheme.colorScheme.outline,
                            shape = CircleShape,
                        )
                        .clickable { onSelect(argb) },
                )
            }
        }
    }
}
