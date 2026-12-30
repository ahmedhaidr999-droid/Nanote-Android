package com.nanote.core.codec

import com.nanote.core.model.AudioSyncEntry
import com.nanote.core.model.CropRect
import com.nanote.core.model.ImageEl
import com.nanote.core.model.InkPoint
import com.nanote.core.model.PageDoc
import com.nanote.core.model.ShapeEl
import com.nanote.core.model.ShapeType
import com.nanote.core.model.StrokeEl
import com.nanote.core.model.TextAlign
import com.nanote.core.model.TextEl
import com.nanote.core.model.ToolId
import java.util.Base64
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NINK codec tests — including byte-level compatibility against a reference
 * binary produced by the web app's own encodeDoc (scripts/gen-nink-fixture.mjs).
 */
class NinkCodecTest {

    /** Reference doc identical to the JS fixture (scripts/gen-nink-fixture.mjs). */
    private fun referenceDoc(): PageDoc {
        val stroke = StrokeEl(
            id = "selfcheck", tool = ToolId.FOUNTAIN, color = "#1E6FF2", width = 4.0, z = 1.0,
            points = listOf(
                InkPoint(1.5, 2.5, 0.5, 0),
                InkPoint(5.25, 6.75, 0.8125, 30),
            ),
        )
        val text = TextEl(
            id = "t1", x = 10.5, y = 20.25, w = 120.5, text = "Hello نانوت", fontId = "sans",
            size = 18.0, color = "#16233A", bold = true, italic = false, underline = false,
            align = TextAlign.CENTER, z = 2.0,
        )
        val shape = ShapeEl(
            id = "sh1", shape = ShapeType.RECT, x = 30.0, y = 40.0, w = 50.5, h = 60.25,
            stroke = "#1E6FF2", strokeWidth = 3.0, fill = null, z = 3.0,
        )
        val image = ImageEl(
            id = "im1", x = 1.0, y = 2.0, w = 100.0, h = 80.0, imageId = "img-1",
            rotation = 0.5, crop = CropRect(0.1, 0.2, 0.5, 0.25), z = 4.0,
        )
        return PageDoc(
            version = 1,
            elements = listOf(stroke, text, shape, image),
            sync = mapOf("selfcheck" to AudioSyncEntry("rec-1", 100, 200)),
        )
    }

    companion object {
        // node scripts/gen-nink-fixture.mjs output
        private const val WEB_PREFIX_LEN = 71
        private val WEB_B64 =
            "TklOSwEAAQABAAAACQBzZWxmY2hlY2sAHm/yAACAQAAAgD8CAAAAAADAPwAAIEAAAAA/AAAAAAAAqEAAANhAAABQPx4AAAAIAgAAeyJ0ZXh0cyI6W3siaWQiOiJ0MSIsIngiOjEwLjUsInkiOjIwLjI1LCJ3IjoxMjAuNSwidGV4dCI6IkhlbGxvINmG2KfZhtmI2KoiLCJmb250SWQiOiJzYW5zIiwic2l6ZSI6MTgsImNvbG9yIjoiIzE2MjMzQSIsImJvbGQiOnRydWUsIml0YWxpYyI6ZmFsc2UsInVuZGVybGluZSI6ZmFsc2UsImFsaWduIjoiY2VudGVyIiwieiI6Mn1dLCJzaGFwZXMiOlt7ImlkIjoic2gxIiwic2hhcGUiOiJyZWN0IiwieCI6MzAsInkiOjQwLCJ3Ijo1MC41LCJoIjo2MC4yNSwic3Ryb2tlIjoiIzFFNkZGMiIsInN0cm9rZVdpZHRoIjozLCJmaWxsIjpudWxsLCJ6IjozfV0sImltYWdlcyI6W3siaWQiOiJpbTEiLCJ4IjoxLCJ5IjoyLCJ3IjoxMDAsImgiOjgwLCJpbWFnZUlkIjoiaW1nLTEiLCJyb3RhdGlvbiI6MC41LCJ6Ijo0LCJjcm9wIjp7IngiOjAuMSwieSI6MC4yLCJ3IjowLjUsImgiOjAuMjV9fV0sInN5bmMiOnsic2VsZmNoZWNrIjp7InJlY0lkIjoicmVjLTEiLCJ0U3RhcnQiOjEwMCwidEVuZCI6MjAwfX0sIm5leHRaIjo1fQ=="
    }

    @Test
    fun `decodes web reference binary`() {
        val ref = Base64.getDecoder().decode(WEB_B64)
        val doc = NinkCodec.decode(ref)

        assertEquals(4, doc.elements.size)
        val stroke = doc.elements[0] as StrokeEl
        assertEquals("selfcheck", stroke.id)
        assertEquals(ToolId.FOUNTAIN, stroke.tool)
        assertEquals("#1e6ff2", stroke.color)
        assertEquals(4.0, stroke.width, 1e-6)
        assertEquals(1.0, stroke.z, 1e-6)
        assertEquals(2, stroke.points.size)
        assertEquals(1.5, stroke.points[0].x, 1e-6)
        assertEquals(2.5, stroke.points[0].y, 1e-6)
        assertEquals(0.5, stroke.points[0].p, 1e-6)
        assertEquals(0L, stroke.points[0].t)
        assertEquals(5.25, stroke.points[1].x, 1e-6)
        assertEquals(6.75, stroke.points[1].y, 1e-6)
        assertEquals(0.8125, stroke.points[1].p, 1e-6)
        assertEquals(30.0, stroke.points[1].t.toDouble(), 1e-9)

        val text = doc.elements[1] as TextEl
        assertEquals("Hello نانوت", text.text)
        assertEquals(TextAlign.CENTER, text.align)
        assertTrue(text.bold)
        assertEquals(18.0, text.size, 1e-6)
        assertEquals("#16233A", text.color)

        val shape = doc.elements[2] as ShapeEl
        assertEquals(ShapeType.RECT, shape.shape)
        assertEquals(3.0, shape.strokeWidth, 1e-6)
        assertEquals(null, shape.fill)

        val image = doc.elements[3] as ImageEl
        assertEquals("img-1", image.imageId)
        assertEquals(0.5, image.rotation, 1e-9)
        assertEquals(CropRect(0.1, 0.2, 0.5, 0.25), image.crop)

        assertEquals(1, doc.sync.size)
        assertEquals(AudioSyncEntry("rec-1", 100, 200), doc.sync["selfcheck"])
    }

    @Test
    fun `encode matches web binary prefix byte for byte`() {
        val ref = Base64.getDecoder().decode(WEB_B64)
        val mine = NinkCodec.encode(referenceDoc())
        // The binary header + stroke section must be byte-identical; only the
        // trailing JSON section may differ in number formatting.
        assertArrayEquals(
            "binary prefix must match the web app byte-for-byte",
            ref.copyOfRange(0, WEB_PREFIX_LEN),
            mine.copyOfRange(0, WEB_PREFIX_LEN),
        )
        // and my own encoding must decode back to the same document
        val doc = NinkCodec.decode(mine)
        assertEquals("selfcheck", (doc.elements[0] as StrokeEl).id)
        assertEquals(TextAlign.CENTER, (doc.elements[1] as TextEl).align)
        assertEquals(ShapeType.RECT, (doc.elements[2] as ShapeEl).shape)
        assertEquals(CropRect(0.1, 0.2, 0.5, 0.25), (doc.elements[3] as ImageEl).crop)
        assertEquals(AudioSyncEntry("rec-1", 100, 200), doc.sync["selfcheck"])
    }

    @Test
    fun `roundtrip preserves f32-exact values`() {
        val doc = PageDoc(
            elements = listOf(
                StrokeEl(
                    id = "s1", tool = ToolId.BALLPOINT, color = "#16233A", width = 2.5, z = 3.0,
                    points = listOf(
                        InkPoint(0.0, 0.0, 0.25, 0),
                        InkPoint(100.5, 50.25, 0.75, 40),
                        InkPoint(200.0, 100.0, 0.5, 90),
                    ),
                    groupId = "g1",
                ),
                TextEl(
                    id = "t", x = 1.0, y = 2.0, w = 3.0, text = "مرحبا", fontId = "arabic",
                    size = 14.0, color = "#000000", bold = false, italic = true,
                    underline = true, align = TextAlign.END, z = 4.0, groupId = "g1",
                ),
            ),
            sync = mapOf("s1" to AudioSyncEntry("r", 0, 50)),
        )
        val back = NinkCodec.roundTrip(doc)
        assertEquals(2, back.elements.size)
        val s = back.elements[0] as StrokeEl
        assertEquals(ToolId.BALLPOINT, s.tool)
        assertEquals("#16233a", s.color)
        // NOTE: NINK v1 (like the web app) does not persist stroke groupId —
        // grouping is a session feature for strokes. Text/shape/image groups survive.
        assertEquals(null, s.groupId)
        assertEquals(3, s.points.size)
        assertEquals(100.5, s.points[1].x, 1e-6)
        assertEquals(50.25, s.points[1].y, 1e-6)
        assertEquals(90.0, s.points[2].t.toDouble(), 1e-9)
        val t = back.elements[1] as TextEl
        assertEquals("مرحبا", t.text)
        assertTrue(t.italic)
        assertEquals(TextAlign.END, t.align)
        assertEquals(AudioSyncEntry("r", 0, 50), back.sync["s1"])
    }

    @Test(expected = IllegalArgumentException::class)
    fun `bad magic throws`() {
        NinkCodec.decode("XXXX".toByteArray(Charsets.ISO_8859_1) + ByteArray(8))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `truncated throws`() {
        val full = NinkCodec.encode(PageDoc.empty())
        NinkCodec.decode(full.copyOf(8))
    }

    @Test
    fun `empty doc encodes and decodes`() {
        val doc = NinkCodec.roundTrip(PageDoc.empty())
        assertTrue(doc.elements.isEmpty())
        assertTrue(doc.sync.isEmpty())
    }
}
