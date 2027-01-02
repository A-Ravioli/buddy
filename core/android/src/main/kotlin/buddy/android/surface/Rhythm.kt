package buddy.android.surface

import kotlin.math.abs

/**
 * How late it is for him, 0 to 1, from the clock and the person's quiet hours: wide awake in
 * the day, heavier through the hour before they start, asleep on his feet inside them, and
 * half an hour coming round after.
 */
fun drowsiness(minuteOfDay: Int, quietStartHour: Int, quietEndHour: Int): Float {
    if (quietStartHour == quietEndHour) return 0f
    val day = 24 * 60
    val since = Math.floorMod(minuteOfDay - quietStartHour * 60, day)
    val length = Math.floorMod((quietEndHour - quietStartHour) * 60, day)
    return when {
        since < length -> 1f
        since < length + COMES_ROUND -> 1f - (since - length) / COMES_ROUND.toFloat()
        day - since < WINDS_DOWN -> 1f - (day - since) / WINDS_DOWN.toFloat()
        else -> 0f
    }
}

private const val WINDS_DOWN = 60
private const val COMES_ROUND = 30

/** Notices the phone being picked up: it lay still a while, and now it doesn't. Fed the accelerometer. */
class PickedUp {
    private var x = 0f
    private var y = 0f
    private var z = 0f
    private var stillSince = -1L
    private var started = false

    /** True once, when it is lifted. */
    fun feel(atMs: Long, ax: Float, ay: Float, az: Float): Boolean {
        val moved = abs(ax - x) + abs(ay - y) + abs(az - z)
        x = ax; y = ay; z = az
        if (!started) {
            started = true
            stillSince = atMs
            return false
        }
        if (moved < STILL) return false
        val lay = atMs - stillSince
        stillSince = atMs
        return lay > LAY_MS && moved > LIFT
    }

    private companion object {
        /** In m/s², across the three axes: less than a resting phone's jitter, and a hand taking hold of it. */
        const val STILL = 0.35f
        const val LIFT = 1.1f
        const val LAY_MS = 4_000L
    }
}
