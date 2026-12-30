package com.nanote.core.codec

import com.nanote.core.model.AudioSyncEntry
import com.nanote.core.model.ImageEl
import com.nanote.core.model.InkPoint
import com.nanote.core.model.PageDoc
import com.nanote.core.model.ShapeEl
import com.nanote.core.model.TextEl
import com.nanote.core.util.HexColor
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * NINK v1 binary page-document codec — byte-compatible with the web app's ink.ts.
 *
 * Layout (little-endian):
 *   magic "NINK" (u32 LE 0x4B4E494E) | version u16 (1) | flags u16 (bit0 = JSON present)
 *   strokeCount u32
 *   per stroke: idLen u16 | id utf8 | tool u8 | colorRGB u24 | width f32 | z f32 | pointCount u32
 *               | points (f32 x, f32 y, f32 p, u32 tDelta)*
 *   jsonLen u32 | json utf8  { texts, shapes, images, sync, nextZ }
 */
object NinkCodec {

    private const val MAGIC = 0x4B4E494E   // "NINK" as LE u32
    private const val VERSION = 1
    private const val FLAG_JSON = 1

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        isLenient = true
    }

    @Serializable
    private data class NinkJson(
        val texts: List<TextEl> = emptyList(),
        val shapes: List<ShapeEl> = emptyList(),
        val images: List<ImageEl> = emptyList(),
        val sync: Map<String, AudioSyncEntry> = emptyMap(),
        val nextZ: Double = 0.0,
    )

    fun encode(doc: PageDoc): ByteArray {
        val strokes = doc.elements.filterIsInstance<com.nanote.core.model.StrokeEl>()
        val texts = doc.elements.filterIsInstance<TextEl>()
        val shapes = doc.elements.filterIsInstance<ShapeEl>()
        val images = doc.elements.filterIsInstance<ImageEl>()

        val jsonSection = NinkJson(
            texts = texts,
            shapes = shapes,
            images = images,
            sync = doc.sync,
            nextZ = (doc.elements.maxOfOrNull { it.z } ?: 0.0) + 1.0,
        )
        val jsonBytes = json.encodeToString(NinkJson.serializer(), jsonSection).toByteArray(Charsets.UTF_8)

        val out = ByteArrayOutputStream(64 + strokes.sumOf { 32 + it.points.size * 16 })
        val buf = ByteBuffer.wrap(ByteArray(16)).order(ByteOrder.LITTLE_ENDIAN)

        fun u16(v: Int) {
            buf.clear(); buf.putShort(v.toShort()); out.write(buf.array(), 0, 2)
        }
        fun u32(v: Long) {
            buf.clear(); buf.putInt(v.toInt()); out.write(buf.array(), 0, 4)
        }
        fun f32(v: Double) {
            buf.clear(); buf.putFloat(v.toFloat()); out.write(buf.array(), 0, 4)
        }

        u32(MAGIC.toLong())
        u16(VERSION)
        u16(FLAG_JSON)
        u32(strokes.size.toLong())

        for (s in strokes) {
            val idBytes = s.id.toByteArray(Charsets.UTF_8)
            u16(idBytes.size)
            out.write(idBytes)
            out.write(com.nanote.core.model.ToolId.toNinkIndex(s.tool))
            val rgb = HexColor.hexToRgb24(s.color)
            // web writes R,G,B (MSB byte first): u8[o]=rgb>>16, u8[o+1]=rgb>>8, u8[o+2]=rgb
            out.write((rgb ushr 16) and 0xFF); out.write((rgb ushr 8) and 0xFF); out.write(rgb and 0xFF)
            f32(s.width)
            f32(s.z)
            u32(s.points.size.toLong())
            var prevT = 0L
            for (pt in s.points) {
                f32(pt.x); f32(pt.y); f32(pt.p)
                val dt = (pt.t - prevT).coerceIn(0L, 0xFFFFFFFFL)
                u32(dt)
                prevT += dt
            }
        }
        u32(jsonBytes.size.toLong())
        out.write(jsonBytes)
        return out.toByteArray()
    }

    fun decode(bytes: ByteArray): PageDoc {
        if (bytes.size < 12) throw IllegalArgumentException("NINK too short")
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (bb.int != MAGIC) throw IllegalArgumentException("NINK bad magic")
        val version = bb.short.toInt()
        if (version != VERSION) throw IllegalArgumentException("NINK unsupported version $version")
        val flags = bb.short.toInt() and 0xFFFF
        val strokeCount = bb.int.toLong().toInt()
        val elements = ArrayList<com.nanote.core.model.PageElement>(strokeCount)

        repeat(strokeCount) {
            val idLen = bb.short.toInt() and 0xFFFF
            require(idLen >= 0 && bb.remaining() >= idLen) { "NINK truncated id" }
            val idBytes = ByteArray(idLen).also { bb.get(it) }
            val id = String(idBytes, Charsets.UTF_8)
            val toolIdx = bb.get().toInt() and 0xFF
            val b0 = bb.get().toInt() and 0xFF
            val b1 = bb.get().toInt() and 0xFF
            val b2 = bb.get().toInt() and 0xFF
            val rgb = (b0 shl 16) or (b1 shl 8) or b2
            val width = bb.float.toDouble()
            val z = bb.float.toDouble()
            val pointCount = bb.int
            require(pointCount >= 0 && bb.remaining() >= pointCount * 16) { "NINK truncated points" }
            val points = ArrayList<InkPoint>(minOf(pointCount, 1 shl 16))
            var t = 0L
            repeat(pointCount) {
                val x = bb.float.toDouble()
                val y = bb.float.toDouble()
                val p = bb.float.toDouble()
                val tDelta = bb.int.toLong() and 0xFFFFFFFFL
                t += tDelta
                points.add(InkPoint(x, y, p, t))
            }
            elements.add(
                com.nanote.core.model.StrokeEl(
                    id = id,
                    tool = com.nanote.core.model.ToolId.fromNinkIndex(toolIdx),
                    color = HexColor.rgb24ToHex(rgb),
                    width = width,
                    points = points,
                    z = z,
                )
            )
        }

        var sync: Map<String, AudioSyncEntry> = emptyMap()
        if (flags and FLAG_JSON != 0 && bb.remaining() >= 4) {
            val jsonLen = bb.int
            require(jsonLen >= 0 && bb.remaining() >= jsonLen) { "NINK truncated JSON" }
            val jsonBytes = ByteArray(jsonLen).also { bb.get(it) }
            val section = json.decodeFromString(NinkJson.serializer(), String(jsonBytes, Charsets.UTF_8))
            elements.addAll(section.texts)
            elements.addAll(section.shapes)
            elements.addAll(section.images)
            sync = section.sync
        }
        return PageDoc(version = 1, elements = elements, sync = sync)
    }

    /** Convenience — round trip for tests. */
    fun roundTrip(doc: PageDoc): PageDoc = decode(encode(doc))
}
