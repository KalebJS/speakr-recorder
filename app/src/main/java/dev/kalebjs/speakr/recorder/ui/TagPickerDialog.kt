package dev.kalebjs.speakr.recorder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.kalebjs.speakr.recorder.R
import dev.kalebjs.speakr.recorder.data.Tag
import dev.kalebjs.speakr.recorder.data.TagColorBucket
import dev.kalebjs.speakr.recorder.data.parseTagColor
import dev.kalebjs.speakr.recorder.data.prefersDarkTextOn
import dev.kalebjs.speakr.recorder.data.tagColorName

/**
 * Floating tag browser for one color, or for all colors behind the rainbow.
 * Picking a tag closes the dialog and replaces the drawer's swatch row.
 */
@Composable
internal fun TagPickerDialog(
    sections: List<TagColorBucket>,
    selectedId: Long?,
    onSelect: (Tag) -> Unit,
    onDismiss: () -> Unit,
) {
    if (sections.isEmpty()) return
    val total = sections.sumOf { it.tags.size }
    val title = pluralStringResource(R.plurals.tag_picker_count, total, total)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            val scrollHeight = maxHeight * 0.55f
            Surface(
                modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                shadowElevation = 12.dp,
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    PickerHeader(
                        bucket = sections.singleOrNull(),
                        title = title,
                        onDismiss = onDismiss,
                    )
                    Spacer(Modifier.height(16.dp))
                    PickerSections(
                        sections = sections,
                        selectedId = selectedId,
                        scrollHeight = scrollHeight,
                        onSelect = onSelect,
                    )
                }
            }
        }
    }
}

@Composable
private fun PickerHeader(bucket: TagColorBucket?, title: String, onDismiss: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (bucket != null) {
            ColorDot(argb = bucket.argb, size = 24.dp)
        } else {
            RainbowDot()
        }
        Spacer(Modifier.width(12.dp))
        Text(text = title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector = LucideIcons.x,
                contentDescription = stringResource(R.string.action_close),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PickerSections(
    sections: List<TagColorBucket>,
    selectedId: Long?,
    scrollHeight: Dp,
    onSelect: (Tag) -> Unit,
) {
    Column(
        modifier = Modifier.heightIn(max = scrollHeight).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        sections.forEach { bucket ->
            if (sections.size > 1) {
                ColorSectionHeader(bucket = bucket)
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth().selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                bucket.tags.forEach { tag ->
                    TagOptionChip(
                        tag = tag,
                        selected = tag.id == selectedId,
                        onClick = { onSelect(tag) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorSectionHeader(bucket: TagColorBucket) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        ColorDot(argb = bucket.argb, size = 18.dp)
        Spacer(Modifier.width(10.dp))
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
    }
}

@Composable
internal fun TagOptionChip(tag: Tag, selected: Boolean, onClick: () -> Unit) {
    val argb = parseTagColor(tag.color)
    val color = argb?.let(::Color) ?: MaterialTheme.colorScheme.onSurfaceVariant
    val shape = RoundedCornerShape(20.dp)
    val background = if (selected) {
        argb?.let(::Color) ?: MaterialTheme.colorScheme.secondaryContainer
    } else {
        color.copy(alpha = 0.16f)
    }
    val foreground = when {
        !selected -> MaterialTheme.colorScheme.onSurface
        argb == null -> MaterialTheme.colorScheme.onSecondaryContainer
        prefersDarkTextOn(argb) -> Color.Black
        else -> Color.White
    }
    val description = stringResource(R.string.cd_tag_option, tag.name, tagColorName(argb))
    Row(
        modifier = Modifier
            .clip(shape)
            .background(background)
            .border(
                1.dp,
                color.copy(alpha = if (selected) 0f else 0.32f),
                shape,
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = description }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected) {
            Icon(
                imageVector = LucideIcons.check,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = foreground,
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = tag.name,
            color = foreground,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 200.dp),
        )
    }
}

@Composable
private fun ColorDot(argb: Int?, size: Dp) {
    val color = argb?.let(::Color) ?: MaterialTheme.colorScheme.surfaceVariant
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(color)
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f), CircleShape),
    )
}

@Composable
private fun RainbowDot() {
    Box(
        modifier = Modifier.size(24.dp).clip(CircleShape).background(rainbowBrush()),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FlatTagRow(tags: List<Tag>, selectedTag: Tag?, onSelect: (Tag) -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tags.forEach { tag ->
            TagOptionChip(
                tag = tag,
                selected = tag.id == selectedTag?.id,
                onClick = { onSelect(tag) },
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF7F3FA)
@Composable
private fun TagOptionChipPreview() {
    SpeakrTheme {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TagOptionChip(tag = Tag(1, "Sermon", "#A855F7"), selected = false, onClick = {})
            TagOptionChip(tag = Tag(2, "Sermon", "#A855F7"), selected = true, onClick = {})
            TagOptionChip(tag = Tag(3, "Whiteboard", "#FFFFFF"), selected = true, onClick = {})
            TagOptionChip(tag = Tag(4, "Uncolored", null), selected = true, onClick = {})
        }
    }
}
