package dev.kalebjs.speakr.recorder.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TagColorBucketsTest {

    private fun tag(id: Long, name: String, color: String?) = Tag(id = id, name = name, color = color)

    @Test
    fun `tags that share a color share a bucket`() {
        val buckets = tagColorBuckets(
            listOf(
                tag(1, "Standup", "#3B82F6"),
                tag(2, "One-on-one", "#3b82f6"),
                tag(3, "Sermon", "#A855F7"),
            ),
        )

        assertEquals(2, buckets.size)
        val blue = buckets.single { it.key == "#3b82f6" }
        assertEquals(listOf("One-on-one", "Standup"), blue.tags.map { it.name })
    }

    @Test
    fun `shorthand colors expand to six digits`() {
        assertEquals(0xFF00FF00.toInt(), parseTagColor("#0f0"))
        assertEquals("#00ff00", tagColorKey(tag(1, "Green", "#0F0")))
    }

    @Test
    fun `missing and invalid colors share the neutral bucket`() {
        val buckets = tagColorBuckets(
            listOf(
                tag(1, "No color", null),
                tag(2, "Bad color", "blue"),
                tag(3, "Short color", "#12345"),
            ),
        )

        assertEquals(1, buckets.size)
        val neutral = buckets.single()
        assertEquals(NO_TAG_COLOR, neutral.key)
        assertNull(neutral.argb)
        assertEquals(3, neutral.tags.size)
    }

    @Test
    fun `busiest colors come first`() {
        val buckets = tagColorBuckets(
            listOf(
                tag(1, "Red", "#E22400"),
                tag(2, "Blue", "#3B82F6"),
                tag(3, "Purple one", "#A855F7"),
                tag(4, "Purple two", "#A855F7"),
                tag(5, "Purple three", "#A855F7"),
            ),
        )

        assertEquals(listOf("#a855f7", "#e22400", "#3b82f6"), buckets.map { it.key })
    }

    @Test
    fun `equal sized colors read in hue order`() {
        val buckets = tagColorBuckets(
            listOf(
                tag(1, "Purple", "#A855F7"),
                tag(2, "Red", "#E22400"),
                tag(3, "Blue", "#3B82F6"),
            ),
        )

        assertEquals(listOf("#e22400", "#3b82f6", "#a855f7"), buckets.map { it.key })
    }

    @Test
    fun `every bucket is visible when the row has room`() {
        val shelf = tagColorShelf(
            listOf(
                tag(1, "Red", "#E22400"),
                tag(2, "Blue", "#3B82F6"),
                tag(3, "Purple", "#A855F7"),
            ),
            maxSlots = 5,
        )

        assertEquals(3, shelf.visible.size)
        assertFalse(shelf.hasOverflow)
    }

    @Test
    fun `fullest buckets keep the swatches`() {
        val shelf = tagColorShelf(
            listOf(
                tag(1, "Red one", "#E22400"),
                tag(2, "Red two", "#E22400"),
                tag(3, "Blue", "#3B82F6"),
                tag(4, "Purple one", "#A855F7"),
                tag(5, "Purple two", "#A855F7"),
                tag(6, "Purple three", "#A855F7"),
                tag(7, "Green", "#22C55E"),
            ),
            maxSlots = 3,
        )

        assertEquals(listOf("#a855f7", "#e22400"), shelf.visible.map { it.key })
        assertEquals(listOf("#22c55e", "#3b82f6"), shelf.overflow.map { it.key })
        assertTrue(shelf.hasOverflow)
    }

    @Test
    fun `a single slot still leaves one swatch and the rainbow`() {
        val shelf = tagColorShelf(
            listOf(
                tag(1, "Red", "#E22400"),
                tag(2, "Blue", "#3B82F6"),
                tag(3, "Purple", "#A855F7"),
            ),
            maxSlots = 1,
        )

        assertEquals(1, shelf.visible.size)
        assertEquals(2, shelf.overflow.size)
    }

    @Test
    fun `light colors get dark text`() {
        assertTrue(prefersDarkTextOn(0xFFFFEB3B.toInt()))
        assertTrue(prefersDarkTextOn(0xFFFFFFFF.toInt()))
        assertFalse(prefersDarkTextOn(0xFFA855F7.toInt()))
        assertFalse(prefersDarkTextOn(0xFF000000.toInt()))
    }

    @Test
    fun `color names read for talkback`() {
        assertEquals("Purple", tagColorName(0xFFA855F7.toInt()))
        assertEquals("Blue", tagColorName(0xFF3B82F6.toInt()))
        assertEquals("Red", tagColorName(0xFFE22400.toInt()))
        assertEquals("Yellow", tagColorName(0xFFFFEB3B.toInt()))
        assertEquals("Gray", tagColorName(0xFF808080.toInt()))
        assertEquals("No color", tagColorName(null))
    }
}
