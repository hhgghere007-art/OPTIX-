package com.nexora.optix

import kotlin.math.abs

/** Subject area in 0..1 preview coordinates. Plain Kotlin so it can be unit tested. */
data class Area(val label: String, val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    val cx get() = (left + right) / 2
    val cy get() = (top + bottom) / 2
    val size get() = width * height
}

data class Advice(val subject: Area, val target: Area, val tips: List<String>, val zoom: Float, val good: Boolean)

/** People first, then size and centrality. Sticks with the previous subject to stop flicker. */
private fun choose(areas: List<Area>, previous: Area?): Area? {
    val people = areas.filter { it.label == "person" }
    if (people.size > 1) return Area(
        "group", people.minOf { it.left }, people.minOf { it.top },
        people.maxOf { it.right }, people.maxOf { it.bottom }
    )
    return people.firstOrNull() ?: areas.maxByOrNull {
        val sticky = if (previous != null && previous.label == it.label &&
            abs(previous.cx - it.cx) < 0.15f && abs(previous.cy - it.cy) < 0.15f) 1.5f else 1f
        it.size * (1f - abs(it.cx - 0.5f)) * sticky
    }
}

fun compose(areas: List<Area>, previous: Advice?): Advice? {
    val s = choose(areas, previous?.subject) ?: return null
    val person = s.label == "person" || s.label == "group"
    // Groups and near-centred subjects stay centred; others go to the nearest third.
    val tx = if (s.label == "group") 0.5f else listOf(1f / 3, 0.5f, 2f / 3).minBy { abs(it - s.cx) }

    val extent = if (person) s.height else maxOf(s.width, s.height)
    val zoom = when {
        s.width > 0.92f || extent > 0.95f -> 0.8f
        extent < (if (person) 0.45f else 0.3f) -> ((if (person) 0.65f else 0.5f) / extent).coerceAtMost(3f)
        else -> 1f
    }
    val width = (s.width * zoom).coerceAtMost(1f)
    val height = (s.height * zoom).coerceAtMost(1f)
    // People are placed by headroom, other subjects by their centre.
    val top = if (person) s.top.coerceIn(0.06f, 0.2f).coerceAtMost(1f - height)
        else 0.5f - height / 2
    val ty = if (person) top + s.height / 2 else 0.5f

    val limit = if (previous?.good == true) 0.1f else 0.06f
    val dx = s.cx - tx
    val dy = s.cy - ty
    val tips = mutableListOf<String>()
    if (abs(dx) > limit) tips += if (dx > 0) "Move right" else "Move left"
    // A very large person cannot satisfy headroom, so only zoom advice applies.
    if (extent <= 0.95f && abs(dy) > limit) tips += if (dy > 0) "Tilt down" else "Tilt up"
    if (zoom > 1.15f) tips += "Zoom in" else if (zoom < 0.9f) tips += "Zoom out or step back"

    val target = Area(s.label, tx - width / 2, top, tx + width / 2, top + height)
    return Advice(s, target, tips, zoom, tips.isEmpty())
}
