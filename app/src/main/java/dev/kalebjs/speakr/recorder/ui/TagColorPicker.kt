package dev.kalebjs.speakr.recorder.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kalebjs.speakr.recorder.R
import dev.kalebjs.speakr.recorder.data.Tag
import dev.kalebjs.speakr.recorder.data.TagColorBucket
import dev.kalebjs.speakr.recorder.data.TagColorShelf
import dev.kalebjs.speakr.recorder.data.parseTagColor
import dev.kalebjs.speakr.recorder.data.prefersDarkTextOn
import dev.kalebjs.speakr.recorder.data.tagColorName
import dev.kalebjs.speakr.recorder.data.tagColorShelf

private val SwatchSize = 48.dp
private val SwatchGap = 10.dp

/**
 * Color-first tag picker. Speakr tags have no category, but they do have a
 * color, so the drawer shows one swatch per tag color. A tap drills into that
 * color's tags; the chosen tag replaces the whole row until it is cleared.
 * Exactly one tag can be selected for a recording.
 */
@Composable
internal fun TagColorPicker(
    tags: List<Tag>,
    selectedTag: Tag?,
    onSelect: (Tag) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tags.isEmpty()) {
        Text(
            stringResource(R.string.drawer_no_tags),
            style = MaterialTheme.typography.bodySmall,
        )
        return
    }

    var openKey by rememberSaveable { mutableStateOf<String?>(null) }
    var overflowOpen by rememberSaveable { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val maxSlots = maxColorSlots(maxWidth)
        val shelf = remember(tags, maxSlots) { tagColorShelf(tags, maxSlots) }
        val buckets = remember(shelf) { shelf.visible + shelf.overflow }
        val openBucket = buckets.firstOrNull { it.key == openKey }

        TagPickerBody(selectedTag = selectedTag, onClear = onClear) {
            if (buckets.size <= 1) {
                FlatTagRow(tags = tags, selectedTag = selectedTag, onSelect = onSelect)
            } else {
                ColorShelf(
                    shelf = shelf,
                    onBucket = { openKey = it.key },
                    onOverflow = { overflowOpen = true },
                )
            }
        }

        if (openBucket != null) {
            TagPickerDialog(
                sections = listOf(openBucket),
                selectedId = selectedTag?.id,
                onSelect = { tag ->
                    openKey = null
                    onSelect(tag)
                },
                onDismiss = { openKey = null },
            )
        }
        if (overflowOpen && shelf.hasOverflow) {
            TagPickerDialog(
                sections = shelf.overflow,
                selectedId = selectedTag?.id,
                onSelect = { tag ->
                    overflowOpen = false
                    onSelect(tag)
                },
                onDismiss = { overflowOpen = false },
            )
        }
    }
}

@Composable
private fun TagPickerBody(selectedTag: Tag?, onClear: () -> Unit, picker: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.drawer_tag_title),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TagSelectionSwap(selectedTag = selectedTag, onClear = onClear, picker = picker)
    }
}

@Composable
private fun TagSelectionSwap(selectedTag: Tag?, onClear: () -> Unit, picker: @Composable () -> Unit) {
    AnimatedContent(
        targetState = selectedTag,
        transitionSpec = {
            (fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.94f)) togetherWith
                (fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.94f))
        },
        label = "tag-picker",
    ) { tag ->
        if (tag != null) SelectedTagChip(tag = tag, onClear = onClear) else picker()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorShelf(shelf: TagColorShelf, onBucket: (TagColorBucket) -> Unit, onOverflow: () -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SwatchGap),
        verticalArrangement = Arrangement.spacedBy(SwatchGap),
    ) {
        shelf.visible.forEach { bucket ->
            ColorSwatch(bucket = bucket, onClick = { onBucket(bucket) })
        }
        if (shelf.hasOverflow) {
            RainbowSwatch(onClick = onOverflow)
        }
    }
}

@Composable
private fun ColorSwatch(bucket: TagColorBucket, onClick: () -> Unit) {
    val color = bucket.argb?.let(::Color) ?: MaterialTheme.colorScheme.surfaceVariant
    val description = if (bucket.argb != null) {
        pluralStringResource(
            R.plurals.cd_color_swatch,
            bucket.tags.size,
            tagColorName(bucket.argb),
            bucket.tags.size,
        )
    } else {
        pluralStringResource(R.plurals.cd_uncolored_swatch, bucket.tags.size, bucket.tags.size)
    }
    Box(
        modifier = Modifier
            .size(SwatchSize)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .background(color)
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f), CircleShape)
            .semantics { contentDescription = description },
    )
}

@Composable
private fun RainbowSwatch(onClick: () -> Unit) {
    val description = stringResource(R.string.cd_more_colors)
    Box(
        modifier = Modifier
            .size(SwatchSize)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .background(rainbowBrush())
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f), CircleShape)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = LucideIcons.moreHorizontal,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SelectedTagChip(tag: Tag, onClear: () -> Unit) {
    val argb = parseTagColor(tag.color)
    val background = argb?.let(::Color) ?: MaterialTheme.colorScheme.secondaryContainer
    val foreground = when {
        argb == null -> MaterialTheme.colorScheme.onSecondaryContainer
        prefersDarkTextOn(argb) -> Color.Black
        else -> Color.White
    }
    val shape = RoundedCornerShape(24.dp)
    val clearLabel = stringResource(R.string.cd_clear_tag, tag.name)
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(background)
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), shape)
            .padding(start = 20.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = tag.name,
            color = foreground,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 200.dp),
        )
        Spacer(Modifier.width(4.dp))
        IconButton(onClick = onClear, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector = LucideIcons.x,
                contentDescription = clearLabel,
                modifier = Modifier.size(18.dp),
                tint = foreground,
            )
        }
    }
}

/** Shared by the rainbow swatch and the overflow dialog header. */
internal fun rainbowBrush(): Brush = Brush.sweepGradient(
    listOf(
        Color(0xFFF87171),
        Color(0xFFFBBF24),
        Color(0xFF34D399),
        Color(0xFF60A5FA),
        Color(0xFFA78BFA),
        Color(0xFFF472B6),
        Color(0xFFF87171),
    ),
)

/** How many 48dp swatches fit on one line, leaving room for the rainbow. */
@Composable
private fun maxColorSlots(availableWidth: Dp): Int {
    val density = LocalDensity.current
    return with(density) {
        val slot = SwatchSize.toPx()
        val gap = SwatchGap.toPx()
        ((availableWidth.toPx() + gap) / (slot + gap)).toInt().coerceIn(2, 6)
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F3FA)
@Composable
private fun TagColorPickerPreview() {
    val tags = listOf(
        Tag(id = 1, name = "Standup", color = "#3B82F6"),
        Tag(id = 2, name = "One-on-one", color = "#3B82F6"),
        Tag(id = 3, name = "Sermon", color = "#A855F7"),
        Tag(id = 4, name = "Potluck", color = "#E22400"),
    )
    val overflowColors = listOf("#E22400", "#22C55E", "#3B82F6", "#A855F7", "#F59E0B", "#14B8A6", "#EC4899")
    val overflowTags = overflowColors.mapIndexed { index, color ->
        Tag(id = index.toLong() + 10, name = "Tag ${index + 1}", color = color)
    }
    SpeakrTheme {
        Column(
            modifier = Modifier.padding(24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            TagColorPicker(tags = tags, selectedTag = null, onSelect = {}, onClear = {})
            TagColorPicker(tags = tags, selectedTag = tags[2], onSelect = {}, onClear = {})
            TagColorPicker(tags = overflowTags, selectedTag = null, onSelect = {}, onClear = {})
        }
    }
}
