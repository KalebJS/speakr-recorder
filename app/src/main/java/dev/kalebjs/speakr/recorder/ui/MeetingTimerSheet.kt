package dev.kalebjs.speakr.recorder.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.kalebjs.speakr.recorder.App
import dev.kalebjs.speakr.recorder.R
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

private const val DEFAULT_TIMER_MINUTES = 30
private const val MIN_TIMER_MINUTES = 1
private const val MAX_TIMER_MINUTES = 120
private const val PRESET_HOUR_MINUTES = 60
private const val SECONDS_PER_MINUTE = 60L
private const val DIAL_ANIMATION_MILLIS = 250

@Suppress("MagicNumber") // Preset durations are self-explanatory.
private val TIMER_PRESETS = listOf(5, 10, 15, 25, 30, 45, 60)

/**
 * Bottom-sheet picker for the meeting timer: a dial preview, quick presets,
 * and a one-minute-step slider. When a timer is already armed, the live
 * remaining time and a cancel action sit above the picker.
 */
@Composable
internal fun MeetingTimerSheet(initialTotalSeconds: Long?, onSet: (Long) -> Unit, onCancelTimer: () -> Unit) {
    val remainingFlow = remember {
        App.recorder.state
            .map { it.timerRemainingSeconds }
            .distinctUntilChanged()
    }
    val initialRemaining = remember { App.recorder.state.value.timerRemainingSeconds }
    val activeRemaining by remainingFlow.collectAsStateWithLifecycle(initialRemaining)

    var selectedMinutes by rememberSaveable {
        mutableStateOf(
            ((initialTotalSeconds ?: (DEFAULT_TIMER_MINUTES * SECONDS_PER_MINUTE)) / SECONDS_PER_MINUTE)
                .toInt()
                .coerceIn(MIN_TIMER_MINUTES, MAX_TIMER_MINUTES),
        )
    }
    MeetingTimerSheetContent(
        selectedMinutes = selectedMinutes,
        activeRemainingSeconds = activeRemaining,
        onSelectMinutes = { selectedMinutes = it.coerceIn(MIN_TIMER_MINUTES, MAX_TIMER_MINUTES) },
        onSet = { onSet(selectedMinutes * SECONDS_PER_MINUTE) },
        onCancelTimer = onCancelTimer,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MeetingTimerSheetContent(
    selectedMinutes: Int,
    activeRemainingSeconds: Long?,
    onSelectMinutes: (Int) -> Unit,
    onSet: () -> Unit,
    onCancelTimer: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        TimerSheetHeader()
        if (activeRemainingSeconds != null) {
            ActiveTimerBanner(remainingSeconds = activeRemainingSeconds, onCancelTimer = onCancelTimer)
        }
        DurationDial(minutes = selectedMinutes)
        PresetRow(selectedMinutes = selectedMinutes, onSelectMinutes = onSelectMinutes)
        CustomDurationSlider(minutes = selectedMinutes, onSelectMinutes = onSelectMinutes)
        EndsAtCaption(minutes = selectedMinutes)
        Button(
            onClick = onSet,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Icon(
                LucideIcons.timer,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(
                    if (activeRemainingSeconds != null) R.string.timer_update else R.string.timer_start,
                ),
            )
        }
    }
}

@Composable
private fun TimerSheetHeader(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                LucideIcons.timer,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(stringResource(R.string.timer_title), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.timer_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ActiveTimerBanner(remainingSeconds: Long, onCancelTimer: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(LucideIcons.timer, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.timer_active_title),
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    stringResource(R.string.timer_active_remaining, formatElapsed(remainingSeconds)),
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                )
            }
            TextButton(onClick = onCancelTimer) {
                Text(stringResource(R.string.timer_cancel))
            }
        }
    }
}

@Composable
private fun DurationDial(minutes: Int, modifier: Modifier = Modifier) {
    val progress by animateFloatAsState(
        targetValue = minutes.toFloat() / MAX_TIMER_MINUTES,
        animationSpec = tween(DIAL_ANIMATION_MILLIS),
        label = "timerProgress",
    )
    val description = pluralStringResource(R.plurals.timer_minutes, minutes, minutes)
    Box(
        modifier = modifier
            .size(188.dp)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxSize(),
            strokeWidth = 10.dp,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round,
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = minutes.toString(),
                style = MaterialTheme.typography.displayLarge,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                text = stringResource(R.string.timer_unit),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PresetRow(selectedMinutes: Int, onSelectMinutes: (Int) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TIMER_PRESETS.forEach { minutes ->
            FilterChip(
                selected = selectedMinutes == minutes,
                onClick = { onSelectMinutes(minutes) },
                label = {
                    Text(
                        if (minutes >= PRESET_HOUR_MINUTES) {
                            stringResource(R.string.timer_preset_hour, minutes / PRESET_HOUR_MINUTES)
                        } else {
                            stringResource(R.string.timer_value_minutes, minutes)
                        },
                    )
                },
            )
        }
    }
}

@Composable
private fun CustomDurationSlider(minutes: Int, onSelectMinutes: (Int) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                stringResource(R.string.timer_custom),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.timer_value_minutes, minutes),
                style = MaterialTheme.typography.labelLarge,
            )
        }
        Slider(
            value = minutes.toFloat(),
            onValueChange = { onSelectMinutes(it.roundToInt()) },
            valueRange = MIN_TIMER_MINUTES.toFloat()..MAX_TIMER_MINUTES.toFloat(),
            steps = MAX_TIMER_MINUTES - MIN_TIMER_MINUTES - 1,
        )
    }
}

@Composable
private fun EndsAtCaption(minutes: Int, modifier: Modifier = Modifier) {
    val endsAt = remember(minutes) {
        LocalTime.now()
            .plusMinutes(minutes.toLong())
            .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
    }
    Text(
        text = stringResource(R.string.timer_ends_at, endsAt),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier,
    )
}

@Preview(showBackground = true, heightDp = 720)
@Composable
private fun MeetingTimerSheetPreview() {
    SpeakrTheme {
        MeetingTimerSheetContent(
            selectedMinutes = 30,
            activeRemainingSeconds = null,
            onSelectMinutes = {},
            onSet = {},
            onCancelTimer = {},
        )
    }
}
