package com.nanote.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One sampled ink point. t = ms since stroke start (persisted in NINK). */
@Serializable
data class InkPoint(
    val x: Double,
    val y: Double,
    val p: Double,
    val t: Long,
)

/** Page elements — sealed, persisted through the NINK codec (strokes binary, the rest JSON). */
sealed interface PageElement {
    val id: String
    val z: Double
    val groupId: String?
}

@Serializable
@SerialName("stroke")
data class StrokeEl(
    override val id: String,
    val tool: ToolId,
    val color: String,
    val width: Double,
    val points: List<InkPoint>,
    override val z: Double,
    override val groupId: String? = null,
) : PageElement

@Serializable
@SerialName("text")
data class TextEl(
    override val id: String,
    val x: Double,
    val y: Double,
    val w: Double,
    val text: String,
    val fontId: String,
    val size: Double,
    val color: String,
    val bold: Boolean,
    val italic: Boolean,
    val underline: Boolean,
    val align: TextAlign,
    override val z: Double,
    override val groupId: String? = null,
) : PageElement

@Serializable
data class FreeformPt(val x: Double, val y: Double)

@Serializable
data class CropRect(val x: Double, val y: Double, val w: Double, val h: Double)

@Serializable
@SerialName("shape")
data class ShapeEl(
    override val id: String,
    val shape: ShapeType,
    val x: Double,
    val y: Double,
    val w: Double,
    val h: Double,
    val stroke: String,
    val strokeWidth: Double,
    val fill: String? = null,
    val fillOpacity: Double = 1.0,
    val rotation: Double = 0.0,
    val sides: Int = 5,
    val pts: List<FreeformPt>? = null,
    val closed: Boolean = false,
    override val z: Double,
    override val groupId: String? = null,
) : PageElement

@Serializable
@SerialName("image")
data class ImageEl(
    override val id: String,
    val x: Double,
    val y: Double,
    val w: Double,
    val h: Double,
    val imageId: String,
    val rotation: Double,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val cornerRadius: Double = 0.0,
    val crop: CropRect? = null,
    override val z: Double,
    override val groupId: String? = null,
) : PageElement

/** StrokeId -> audio sync timing (ms relative to recording start). */
@Serializable
data class AudioSyncEntry(
    val recId: String,
    val tStart: Long,
    val tEnd: Long,
)

/** The per-page document (NINK v1 payload). */
@Serializable
data class PageDoc(
    val version: Int = 1,
    val elements: List<PageElement> = emptyList(),
    val sync: Map<String, AudioSyncEntry> = emptyMap(),
) {
    companion object {
        fun empty(): PageDoc = PageDoc(version = 1, elements = emptyList(), sync = emptyMap())
    }
}
