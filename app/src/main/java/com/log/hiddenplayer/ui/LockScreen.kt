package com.log.hiddenplayer.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.log.hiddenplayer.ui.theme.appBackground
import kotlin.math.min

/** 图案锁最少连接的点数（与系统图案解锁一致） */
internal const val MIN_PATTERN_LENGTH = 4

// 平台 BiometricPrompt 的取消类错误码（SDK 未全部暴露为公开常量）
private const val BIO_ERROR_TIMEOUT = 3
private const val BIO_ERROR_CANCELED = 5
private const val BIO_ERROR_USER_CANCELED = 10
private const val BIO_ERROR_NEGATIVE_BUTTON = 13

/** 启动 / 回到前台时的应用锁界面：九宫格图案解锁 + 可选指纹解锁 */
@Composable
fun AppLockScreen(vm: MainViewModel) {
    BackHandler { /* 锁屏时消费返回键，避免绕过锁屏 */ }

    val context = LocalContext.current
    var error by remember { mutableStateOf<String?>(null) }
    var resetKey by remember { mutableStateOf(0) }
    var prompting by remember { mutableStateOf(false) }
    val bioAvailable = remember { isBiometricAvailable(context) }
    val bioEnabled = vm.settings.biometricUnlock && bioAvailable

    fun launchBiometric() {
        if (!bioEnabled || prompting) return
        prompting = true
        requestBiometric(
            context = context,
            onSuccess = {
                prompting = false
                error = null
                vm.unlock()
            },
            onMessage = { msg ->
                prompting = false
                if (msg != null) error = msg
            },
        )
    }

    LaunchedEffect(bioEnabled) {
        if (bioEnabled) launchBiometric()
    }

    PatternPad(
        title = "隐曜 已锁定",
        subtitle = "绘制图案解锁",
        errorText = error,
        resetKey = resetKey,
        onCompleted = { pattern ->
            if (vm.verifyPattern(pattern)) {
                error = null
                vm.unlock()
            } else {
                error = "图案不正确，请重试"
                resetKey++
            }
        },
        onBiometric = if (bioEnabled) ({ launchBiometric() }) else null,
    )
}

/**
 * 九宫格图案解锁面板：按住并拖动连接至少 4 个点，松手后自动回调 onCompleted，
 * 回调参数形如 "0124"（点的编号按行优先：0~8）。
 * resetKey 变化时清空已绘制的图案（用于提示错误后重输）。
 */
@Composable
fun PatternPad(
    title: String,
    subtitle: String,
    errorText: String?,
    resetKey: Int,
    onCompleted: (String) -> Unit,
    onCancel: (() -> Unit)? = null,
    onBiometric: (() -> Unit)? = null,
) {
    var selected by remember { mutableStateOf<List<Int>>(emptyList()) }
    var pointer by remember { mutableStateOf<Offset?>(null) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(resetKey) {
        selected = emptyList()
        pointer = null
        dragging = false
    }

    val latestOnCompleted by rememberUpdatedState(onCompleted)
    val haptic = LocalHapticFeedback.current
    val primary = MaterialTheme.colorScheme.primary
    val idleRing = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.26f)
    val idleDot = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.42f)
    // 整体下移（约屏高的 13%，限制在 56~150dp）：原先图标与九宫格偏上，单手/拇指不容易够到，
    // 下移后九宫格落在屏幕中下部更顺手的位置；小屏或横屏也不会被挤出滚动区域
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val contentShift = (screenHeightDp * 0.13f).coerceIn(56f, 150f).dp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .appBackground()
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (onCancel != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onCancel) {
                    Text("取消", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            Spacer(Modifier.height(48.dp))
        }
        Spacer(Modifier.height(contentShift))
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .size(60.dp)
                .clip(CircleShape)
                .background(primary.copy(alpha = 0.18f))
                .border(1.dp, primary.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = primary,
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(text = title, color = MaterialTheme.colorScheme.onBackground, fontSize = 18.sp)
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = errorText ?: " ",
            color = Color(0xFFFF7A7A),
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.height(18.dp),
        )
        Spacer(Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .aspectRatio(1f)
                .pointerInput(Unit) {
                    fun centerOf(index: Int): Offset {
                        val cell = min(size.width, size.height) / 3f
                        val col = index % 3
                        val row = index / 3
                        return Offset((col + 0.5f) * cell, (row + 0.5f) * cell)
                    }

                    fun hitTest(pos: Offset): Int? {
                        val cell = min(size.width, size.height) / 3f
                        val maxDist = cell * 0.38f
                        var best: Int? = null
                        var bestDist = Float.MAX_VALUE
                        for (i in 0 until 9) {
                            val d = (pos - centerOf(i)).getDistanceSquared()
                            if (d <= maxDist * maxDist && d < bestDist) {
                                bestDist = d
                                best = i
                            }
                        }
                        return best
                    }

                    // 经过中间点时自动补上（例如 0 → 2 会带上 1），与系统图案解锁一致
                    fun appendDot(index: Int) {
                        val current = selected
                        if (index in current) return
                        var next = current
                        val last = current.lastOrNull()
                        if (last != null) {
                            val r1 = last / 3
                            val c1 = last % 3
                            val r2 = index / 3
                            val c2 = index % 3
                            if ((r1 + r2) % 2 == 0 && (c1 + c2) % 2 == 0) {
                                val mid = ((r1 + r2) / 2) * 3 + ((c1 + c2) / 2)
                                if (mid != last && mid != index && mid !in current) {
                                    next = next + mid
                                }
                            }
                        }
                        next = next + index
                        selected = next
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        dragging = true
                        selected = emptyList()
                        pointer = down.position
                        hitTest(down.position)?.let { appendDot(it) }
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            pointer = change.position
                            hitTest(change.position)?.let { appendDot(it) }
                            if (!change.pressed) break
                            change.consume()
                        }
                        dragging = false
                        val drawn = selected
                        pointer = null
                        selected = emptyList()
                        if (drawn.size >= MIN_PATTERN_LENGTH) {
                            latestOnCompleted(drawn.joinToString("") { it.toString() })
                        }
                    }
                },
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val cell = min(size.width, size.height) / 3f
                fun centerOf(index: Int): Offset = Offset(
                    ((index % 3) + 0.5f) * cell,
                    ((index / 3) + 0.5f) * cell,
                )

                val lineWidth = cell * 0.052f
                // 已连成的线
                for (i in 0 until selected.size - 1) {
                    drawLine(
                        color = primary,
                        start = centerOf(selected[i]),
                        end = centerOf(selected[i + 1]),
                        strokeWidth = lineWidth,
                        cap = StrokeCap.Round,
                    )
                }
                // 正在拖动的线
                val last = selected.lastOrNull()
                val currentPointer = pointer
                if (dragging && last != null && currentPointer != null) {
                    drawLine(
                        color = primary.copy(alpha = 0.75f),
                        start = centerOf(last),
                        end = currentPointer,
                        strokeWidth = lineWidth,
                        cap = StrokeCap.Round,
                    )
                }
                // 九个点
                val ringRadius = cell * 0.115f
                val ringWidth = cell * 0.032f
                val dotRadius = cell * 0.055f
                for (i in 0 until 9) {
                    val center = centerOf(i)
                    val active = i in selected
                    drawCircle(
                        color = if (active) primary else idleRing,
                        radius = ringRadius,
                        center = center,
                        style = Stroke(width = ringWidth),
                    )
                    drawCircle(
                        color = if (active) primary else idleDot,
                        radius = if (active) dotRadius * 1.35f else dotRadius,
                        center = center,
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Text(
            text = "按住拖动连接至少 $MIN_PATTERN_LENGTH 个点",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
        )
        if (onBiometric != null) {
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = onBiometric) {
                Text("指纹解锁", color = primary, fontSize = 14.sp)
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

/** 本机是否可用指纹（已录入且硬件可用） */
internal fun isBiometricAvailable(context: Context): Boolean {
    return try {
        val bm = context.getSystemService(BiometricManager::class.java)
        bm != null &&
            bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS
    } catch (e: Exception) {
        false
    }
}

/** 平台指纹验证；取消/失败不视为错误，交给页面上的图案面板兜底 */
private fun requestBiometric(
    context: Context,
    onSuccess: () -> Unit,
    onMessage: (String?) -> Unit,
) {
    try {
        val activity = context.findActivity() ?: return onMessage(null)
        val executor = ContextCompat.getMainExecutor(context)
        val prompt = BiometricPrompt.Builder(activity)
            .setTitle("解锁隐曜")
            .setSubtitle("验证指纹以继续")
            .setNegativeButton("使用图案", executor) { _, _ -> onMessage(null) }
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            .build()
        prompt.authenticate(
            CancellationSignal(),
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                    val benign =
                        errorCode == BIO_ERROR_NEGATIVE_BUTTON ||
                            errorCode == BIO_ERROR_USER_CANCELED ||
                            errorCode == BIO_ERROR_CANCELED ||
                            errorCode == BIO_ERROR_TIMEOUT
                    onMessage(if (benign) null else "指纹不可用，请绘制图案")
                }
            },
        )
    } catch (e: Exception) {
        onMessage(null)
    }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
