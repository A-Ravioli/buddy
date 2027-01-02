package buddy.android.surface.creature.stage

import buddy.android.surface.creature.brain.CreatureBrain
import buddy.android.surface.creature.brain.Rect
import buddy.android.surface.creature.brain.World
import buddy.android.surface.creature.rig.Expression
import buddy.android.surface.creature.rig.Pose
import buddy.android.surface.creature.rig.RigLayout
import buddy.android.surface.creature.rig.pose
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min

/** Where he is on the screen and how big: the middle of his box, and its side, in pixels. */
data class Spot(val x: Float, val y: Float, val size: Float)

/**
 * Him getting from one window to another: out of the home and over an app, all the way in one
 * leap, changing size as he goes. It is the same brain that moves him everywhere else, with
 * the whole screen for a world and [to] for his spot in it, which may move while he is on his way.
 *
 * Pure, so the bubble and the shots tool run the same one.
 */
class Crossing(from: Spot, var to: Spot, private val bounds: Rect) {
    private var size = from.size
    private var clock = 0L
    private val brain = CreatureBrain(world(), seed = 1L, startX = from.x, startY = from.y)

    var spot = from
        private set
    var pose: Pose = Expression.RESTING.pose
        private set

    /** He is there, and has stopped. */
    var done = false
        private set

    fun step(dtMs: Float) {
        var left = min(dtMs, 100f)
        while (left > 0f) {
            val h = min(left, 8f)
            left -= h
            size += (to.size - size) * (1f - exp(-h / SHRINK_MS))
            brain.update(world())
            brain.tick(h)
        }
        clock += dtMs.toLong()
        val f = brain.tick(0f)
        spot = Spot(f.x, f.y, size)
        pose = stagePose(Expression.RESTING.pose, f, clock, 0f)
        done = f.landings > 0 && !f.leaping && hypot(f.x - to.x, f.y - to.y) < to.size * 0.25f && abs(size - to.size) < 1f && abs(f.squashX - 1f) < 0.01f || clock > LONGEST_MS
        if (done) {
            spot = to
            pose = Expression.RESTING.pose
        }
    }

    private fun world() = World(bounds, radius = size * RigLayout.BODY_RADIUS / RigLayout.UNITS, home = Rect(to.x - 1f, to.y - 1f, to.x + 1f, to.y + 1f))

    private companion object {
        const val SHRINK_MS = 130f
        const val LONGEST_MS = 2_500L
    }
}
