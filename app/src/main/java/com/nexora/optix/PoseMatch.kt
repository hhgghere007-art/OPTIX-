package com.nexora.optix

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

data class Joint(val x: Float, val y: Float)

/** Joint order: shoulders, elbows, wrists, hips, knees, ankles; subject's left before right. */
data class Pose(val name: String, val category: String, val people: List<List<Joint>>)

private fun pose(name: String, category: String, vararg people: String) = Pose(name, category, people.map { text ->
    text.split(" ").map { pair -> pair.split(",").let { Joint(it[0].toFloat() / 100, it[1].toFloat() / 100) } }
})

private const val STAND = "60,25 40,25 66,40 34,40 68,54 32,54 56,52 44,52 57,72 43,72 58,92 42,92"
private const val WALK = "58,25 42,25 68,38 34,40 70,50 30,52 55,52 45,52 66,70 42,72 76,90 34,92"

val POSES = listOf(
    pose("Natural portrait", "Portrait", "68,40 32,40 74,64 26,64 72,88 28,88"),
    pose("Hands on hips", "Portrait", "68,38 32,38 86,58 14,58 66,74 34,74"),
    pose("Arms crossed", "Portrait", "68,40 32,40 74,66 26,66 38,60 62,60"),
    pose("Hand near face", "Portrait", "68,42 32,42 70,68 26,66 58,38 28,90"),
    pose("Casual lean", "Portrait", "64,42 36,38 68,66 16,54 62,82 34,68"),
    pose("Side profile", "Portrait", "54,40 46,40 56,64 44,64 58,86 42,86"),
    pose("Leaning", "Full body", "66,26 46,22 72,42 34,36 70,56 40,50 58,54 46,52 54,72 40,72 44,92 52,92"),
    pose("Fashion stance", "Full body", "60,24 40,26 82,36 34,40 62,50 30,54 56,52 44,52 66,72 42,72 76,92 40,92"),
    pose("Seated together", "Couple",
        "60,25 40,25 66,40 34,40 62,54 38,54 56,54 44,54 72,58 28,58 70,82 30,82",
        "60,25 40,25 66,40 34,40 62,54 38,54 56,54 44,54 72,58 28,58 70,82 30,82"),
    pose("Relaxed stand", "Full body", STAND),
    pose("Walking", "Full body", WALK),
    pose("Seated", "Full body", "60,25 40,25 66,40 34,40 62,54 38,54 56,54 44,54 72,58 28,58 70,82 30,82"),
    pose("Arms raised", "Full body", "60,28 40,28 74,18 26,18 80,4 20,4 56,54 44,54 60,73 40,73 66,92 34,92"),
    pose("Side by side", "Couple", STAND, STAND),
    pose("Walking together", "Couple", WALK, WALK)
)

private val SEGMENTS = listOf(
    Triple(0, 2, "left upper arm"), Triple(2, 4, "left forearm"), Triple(1, 3, "right upper arm"),
    Triple(3, 5, "right forearm"), Triple(0, 6, "left side of torso"), Triple(1, 7, "right side of torso"),
    Triple(6, 8, "left thigh"), Triple(8, 10, "left shin"), Triple(7, 9, "right thigh"), Triple(9, 11, "right shin")
)

data class Match(val aligned: Int, val compared: Int, val total: Int, val tip: String?)

/** Compares limb directions, so body size and position in the frame do not matter. */
fun match(live: List<Joint?>, target: List<Joint>): Match {
    var aligned = 0
    var compared = 0
    var total = 0
    var worst = 0f
    var tip: String? = null
    for ((from, to, name) in SEGMENTS) {
        if (from >= target.size || to >= target.size) continue
        total++
        val a = live.getOrNull(from) ?: continue
        val b = live.getOrNull(to) ?: continue
        val dx = b.x - a.x
        val dy = b.y - a.y
        val tx = target[to].x - target[from].x
        val ty = target[to].y - target[from].y
        val length = hypot(dx, dy)
        val goal = hypot(tx, ty)
        if (length == 0f || goal == 0f) continue
        compared++
        val error = abs(atan2(dx * ty - dy * tx, dx * tx + dy * ty))
        if (error < 0.38f) aligned++ // about 22 degrees
        else if (error > worst) {
            worst = error
            val rise = ty / goal - dy / length
            val side = if (to % 2 == 0) 1 else -1
            val verb = when {
                rise < -0.2f -> "Raise"
                rise > 0.2f -> "Lower"
                (tx / goal - dx / length) * side > 0 -> "Move out"
                else -> "Move in"
            }
            tip = "$verb the $name"
        }
    }
    return Match(aligned, compared, total, tip)
}
