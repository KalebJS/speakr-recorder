package dev.kalebjs.speakr.recorder.data

/**
 * Speakr tags carry a color but no category. The recorder uses that color as
 * the category: tags sharing a hex value form one bucket, and the drawer shows
 * one swatch per bucket.
 */
data class TagColorBucket(
    val key: String,
    /** ARGB, or null when the tag has no usable color. */
    val argb: Int?,
    val tags: List<Tag>,
)

/** What the drawer can show as swatches, and what the rainbow hides. */
data class TagColorShelf(val visible: List<TagColorBucket>, val overflow: List<TagColorBucket>) {
    val hasOverflow: Boolean get() = overflow.isNotEmpty()
}

/** Bucket key for tags with no color (or a color the server should not have sent). */
const val NO_TAG_COLOR = "no-color"

/** Stable grouping key: normalized hex, independent of case and shorthand. */
fun tagColorKey(tag: Tag): String =
    parseTagColor(tag.color)?.let { "#${(it and 0xFFFFFF).toString(16).padStart(6, '0')}" }
        ?: NO_TAG_COLOR

/** One bucket per color, busiest first so the row reads left to right by size. */
fun tagColorBuckets(tags: List<Tag>): List<TagColorBucket> {
    val grouped = LinkedHashMap<String, MutableList<Tag>>()
    for (tag in tags) {
        grouped.getOrPut(tagColorKey(tag)) { mutableListOf() }.add(tag)
    }
    return grouped
        .map { (key, group) ->
            TagColorBucket(
                key = key,
                argb = parseTagColor(key),
                tags = group.sortedBy { it.name.lowercase() },
            )
        }
        .sortedWith(BucketOrder)
}

/**
 * Split the buckets into swatches and rainbow overflow. Buckets stay in
 * busiest-first order; ties fall back to hue so equal-size colors do not jump
 * around between sessions.
 */
fun tagColorShelf(tags: List<Tag>, maxSlots: Int): TagColorShelf {
    val buckets = tagColorBuckets(tags)
    val slots = maxSlots.coerceAtLeast(2)
    if (buckets.size <= slots) return TagColorShelf(visible = buckets, overflow = emptyList())

    val keep = slots - 1
    return TagColorShelf(
        visible = buckets.take(keep),
        overflow = buckets.drop(keep),
    )
}

private val HueOrder = Comparator<TagColorBucket> { a, b ->
    val hueA = hueOf(a.argb) ?: Float.MAX_VALUE
    val hueB = hueOf(b.argb) ?: Float.MAX_VALUE
    if (hueA != hueB) hueA.compareTo(hueB) else a.key.compareTo(b.key)
}

private val BucketOrder = compareByDescending<TagColorBucket> { it.tags.size }.then(HueOrder)
