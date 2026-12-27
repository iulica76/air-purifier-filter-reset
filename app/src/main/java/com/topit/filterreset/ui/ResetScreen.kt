package com.topit.filterreset.ui

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.topit.filterreset.LogKind
import com.topit.filterreset.LogLine
import com.topit.filterreset.NfcStatus
import com.topit.filterreset.Phase
import com.topit.filterreset.R
import com.topit.filterreset.UiState
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val TimeFormat = DateTimeFormatter.ofPattern("HH:mm:ss")

/** Everything that changes on screen from one phase to the next. */
private data class PhaseLook(val icon: Int, val button: Int, val status: Int, val hint: Int)

private fun lookOf(state: UiState) = when (state.phase) {
    Phase.IDLE -> if (state.inContact) {
        PhaseLook(R.drawable.ic_reset, R.string.button_reset, R.string.status_ready, R.string.hint_ready)
    } else {
        PhaseLook(R.drawable.ic_contactless, R.string.button_reset, R.string.status_idle, R.string.hint_idle)
    }
    Phase.WAITING -> PhaseLook(R.drawable.ic_contactless, R.string.button_cancel, R.string.status_waiting, R.string.hint_waiting)
    Phase.WORKING -> PhaseLook(R.drawable.ic_contactless, R.string.button_working, R.string.status_working, R.string.hint_working)
    Phase.SUCCESS -> PhaseLook(
        R.drawable.ic_check,
        if (state.inContact) R.string.button_again else R.string.button_done,
        R.string.status_success,
        R.string.hint_success,
    )
    Phase.ERROR -> PhaseLook(
        R.drawable.ic_alert,
        if (state.inContact) R.string.button_retry else R.string.button_failed,
        R.string.status_error,
        R.string.hint_error,
    )
}

@Composable
fun ResetScreen(state: UiState, onButtonPressed: () -> Unit, onOpenNfcSettings: () -> Unit) {
    KeepScreenOn(state.inContact || state.phase == Phase.WAITING || state.phase == Phase.WORKING)
    VibrateOnResult(state.phase)

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() },
            )
            ResetButton(state, onButtonPressed)
            StatusText(state, onOpenNfcSettings)
            Spacer(Modifier.height(16.dp))
            LogCard(state.log, Modifier.weight(1f))
        }
    }
}

@Composable
private fun ResetButton(state: UiState, onClick: () -> Unit) {
    val look = lookOf(state)
    val colors = MaterialTheme.colorScheme
    val (fill, content) = when {
        state.nfc != NfcStatus.READY || (state.phase == Phase.IDLE && !state.inContact) ->
            colors.outlineVariant to colors.onSurfaceVariant
        state.phase == Phase.SUCCESS -> colors.tertiary to colors.onTertiary
        state.phase == Phase.ERROR -> colors.error to colors.onError
        else -> colors.primary to colors.onPrimary
    }
    val animatedFill by animateColorAsState(fill, tween(400), label = "fill")

    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(288.dp)) {
        when {
            state.nfc != NfcStatus.READY -> Unit
            state.phase == Phase.IDLE && state.inContact -> ReadyRing(colors.primary)
            state.phase == Phase.WAITING -> PulsingRings(colors.primary)
            state.phase == Phase.WORKING -> SpinningArc(colors.primary)
        }
        Surface(
            onClick = onClick,
            enabled = state.canPress,
            shape = CircleShape,
            color = animatedFill,
            contentColor = content,
            modifier = Modifier.size(196.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(painterResource(look.icon), contentDescription = null, modifier = Modifier.size(72.dp))
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(look.button),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/** Two rings that grow out of the button and fade, like a radio signal. */
@Composable
private fun PulsingRings(color: Color) {
    val progress by rememberInfiniteTransition(label = "rings").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "progress",
    )
    Canvas(Modifier.fillMaxSize()) {
        val inner = 98.dp.toPx()
        val outer = size.minDimension / 2
        for (offset in listOf(0f, 0.5f)) {
            val p = (progress + offset) % 1f
            drawCircle(color.copy(alpha = 0.28f * (1f - p)), radius = inner + (outer - inner) * p)
        }
    }
}

/** A solid ring that says the phone is in place. */
@Composable
private fun ReadyRing(color: Color) {
    Canvas(Modifier.size(228.dp)) {
        val stroke = 6.dp.toPx()
        drawCircle(color, radius = (size.minDimension - stroke) / 2, style = Stroke(stroke))
    }
}

@Composable
private fun SpinningArc(color: Color) {
    val angle by rememberInfiniteTransition(label = "arc").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Restart),
        label = "angle",
    )
    Canvas(Modifier.size(224.dp)) {
        val stroke = 5.dp.toPx()
        drawArc(
            color = color,
            startAngle = angle,
            sweepAngle = 100f,
            useCenter = false,
            topLeft = Offset(stroke / 2, stroke / 2),
            size = Size(size.width - stroke, size.height - stroke),
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
    }
}

@Composable
private fun StatusText(state: UiState, onOpenNfcSettings: () -> Unit) {
    val look = lookOf(state)
    val (status, hint) = when (state.nfc) {
        NfcStatus.READY -> look.status to look.hint
        NfcStatus.OFF -> R.string.nfc_off to R.string.nfc_off_hint
        NfcStatus.MISSING -> R.string.nfc_missing to R.string.nfc_missing_hint
    }
    // A minimum height keeps the log from jumping when the hint changes length.
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.heightIn(min = 84.dp),
    ) {
        Text(
            text = stringResource(status),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (state.nfc == NfcStatus.OFF) {
            TextButton(onClick = onOpenNfcSettings) { Text(stringResource(R.string.nfc_settings)) }
        }
    }
}

@Composable
private fun LogCard(log: List<LogLine>, modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()
    LaunchedEffect(log.lastOrNull()?.id) {
        if (log.isNotEmpty()) listState.animateScrollToItem(log.lastIndex)
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
            Text(
                text = stringResource(R.string.log_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            if (log.isEmpty()) {
                Text(
                    text = stringResource(R.string.log_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                    items(log, key = { it.id }) { line -> LogRow(line, Modifier.animateItem()) }
                }
            }
        }
    }
}

@Composable
private fun LogRow(line: LogLine, modifier: Modifier = Modifier) {
    val color = when (line.kind) {
        LogKind.INFO -> MaterialTheme.colorScheme.onSurface
        LogKind.SUCCESS -> MaterialTheme.colorScheme.tertiary
        LogKind.ERROR -> MaterialTheme.colorScheme.error
    }
    // Equal-width digits keep the times aligned in a column.
    val timeStyle = MaterialTheme.typography.bodyMedium.merge(TextStyle(fontFeatureSettings = "tnum"))
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
    ) {
        Text(TimeFormat.format(line.time), style = timeStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = line.text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (line.kind == LogKind.INFO) FontWeight.Normal else FontWeight.SemiBold,
            color = color,
        )
    }
}

@Composable
private fun KeepScreenOn(on: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, on) {
        view.keepScreenOn = on
        onDispose { view.keepScreenOn = false }
    }
}

/** The screen may be hard to see while the phone is on the filter, so results are also felt. */
@Composable
private fun VibrateOnResult(phase: Phase) {
    val context = LocalContext.current
    // Remembering the starting phase avoids vibrating again when the screen is recreated.
    var previous by remember { mutableStateOf(phase) }
    LaunchedEffect(phase) {
        if (phase != previous) {
            when (phase) {
                Phase.SUCCESS -> context.vibrate(0, 180)
                Phase.ERROR -> context.vibrate(0, 90, 90, 90, 90, 90)
                else -> Unit
            }
        }
        previous = phase
    }
}

@Suppress("DEPRECATION") // The replacement, VibratorManager, needs Android 12.
private fun Context.vibrate(vararg timings: Long) {
    val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
    vibrator.vibrate(VibrationEffect.createWaveform(timings, -1))
}

// region Previews

private fun sampleLog(vararg lines: Pair<String, LogKind>) = lines.mapIndexed { i, (text, kind) ->
    LogLine(i.toLong(), LocalTime.of(14, 32, 5 + i / 2), text, kind)
}

@Composable
private fun PreviewScreen(state: UiState, dark: Boolean) = AppTheme(dark) {
    ResetScreen(state, onButtonPressed = {}, onOpenNfcSettings = {})
}

@Preview
@Composable
fun IdlePreview() = PreviewScreen(UiState(), dark = false)

@Preview
@Composable
fun ReadyPreview() = PreviewScreen(UiState(inContact = true), dark = false)

@Preview
@Composable
fun IdleDarkPreview() = PreviewScreen(UiState(), dark = true)

@Preview
@Composable
fun ReadyDarkPreview() = PreviewScreen(UiState(inContact = true), dark = true)

@Preview
@Composable
fun WaitingPreview() = PreviewScreen(
    UiState(Phase.WAITING, log = sampleLog("Waiting for filter…" to LogKind.INFO)),
    dark = true,
)

@Preview
@Composable
fun SuccessPreview() = PreviewScreen(
    UiState(
        Phase.SUCCESS,
        log = sampleLog(
            "Filter detected" to LogKind.INFO,
            "Checking connection, hold still…" to LogKind.INFO,
            "Access granted" to LogKind.INFO,
            "Used so far: 8,449 hours (~352 days)" to LogKind.INFO,
            "Resetting counter…" to LogKind.INFO,
            "Verified: counter is at zero" to LogKind.INFO,
            "Done! Your filter now reads as new" to LogKind.SUCCESS,
        ),
    ),
    dark = true,
)

@Preview
@Composable
fun ErrorPreview() = PreviewScreen(
    UiState(
        Phase.ERROR,
        log = sampleLog(
            "Filter detected" to LogKind.INFO,
            "Checking connection, hold still…" to LogKind.INFO,
            "Access denied. This tag may not be a supported filter." to LogKind.ERROR,
        ),
    ),
    dark = false,
)

// endregion
