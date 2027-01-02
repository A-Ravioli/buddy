package buddy.android.surface.creature.stage

import buddy.android.surface.creature.brain.Rect

/**
 * What the screen under the stage has told the creature about itself: the things it must
 * not sit on ([obstacles]), the named things it may walk to ([anchors]) and where the
 * composer is, plus its own spot in the middle ([home]) and what is worth watching
 * ([attention]) when there are any. Filled by `Modifier.creatureAvoid()`, `creatureAnchor(id)` and
 * `creatureComposer()`, `creatureHome()` and `creatureAttention()`, read by the stage once a frame.
 *
 * Pure Kotlin (no Compose) so it is JVM-testable. Rects are in the root's coordinates;
 * [obstacles], [anchors] and [composer] shift them by [origin] into the stage's.
 * Main thread only.
 */
class CreatureRegistry {
    private val avoid = LinkedHashMap<Any, Rect>()
    private val anchorRects = LinkedHashMap<Any, Pair<String, Rect>>()
    private var composerKey: Any? = null
    private var composerRect: Rect? = null
    private var homeKey: Any? = null
    private var homeRect: Rect? = null
    private var attentionKey: Any? = null
    private var attentionRect: Rect? = null

    /** The stage's own top-left in root coordinates. */
    var originX: Float = 0f
    var originY: Float = 0f

    /** Where a finger is on the screen, in root coordinates, or null. He follows it with his eyes. */
    var finger: Rect? = null

    /** How far the screen has scrolled under him since the last frame, in pixels, and whether it ran out. */
    var scrolled = 0f
    var ranOut = false

    val fingerHere: Rect? get() = finger?.let(::local)

    /** Bumped on every change, so a reader can skip rebuilding when nothing moved. */
    var version: Long = 0L
        private set

    /** Registers or moves the obstacle owned by [key]; an empty rect removes it. */
    fun setObstacle(key: Any, rect: Rect) {
        if (rect.isEmpty()) return remove(key)
        if (avoid[key] == rect) return
        avoid[key] = rect
        version++
    }

    /** Registers or moves the anchor [id] owned by [key]. An anchor is an obstacle too. */
    fun setAnchor(key: Any, id: String, rect: Rect) {
        if (rect.isEmpty()) return remove(key)
        val next = id to rect
        if (anchorRects[key] == next) return
        anchorRects[key] = next
        version++
    }

    /** Registers or moves the composer. Last writer wins; it is an obstacle too. */
    fun setComposer(key: Any, rect: Rect) {
        if (rect.isEmpty()) return remove(key)
        if (composerKey === key && composerRect == rect) return
        composerKey = key
        composerRect = rect
        version++
    }

    /** Registers or moves the creature's own spot. Not an obstacle: it is where it belongs. */
    fun setHome(key: Any, rect: Rect) {
        if (rect.isEmpty()) return remove(key)
        if (homeKey === key && homeRect == rect) return
        homeKey = key
        homeRect = rect
        version++
    }

    /** Registers or moves the thing to watch. Not an obstacle. */
    fun setAttention(key: Any, rect: Rect) {
        if (rect.isEmpty()) return remove(key)
        if (attentionKey === key && attentionRect == rect) return
        attentionKey = key
        attentionRect = rect
        version++
    }

    /** Forgets everything [key] registered (the element left the screen). */
    fun remove(key: Any) {
        var changed = avoid.remove(key) != null
        changed = anchorRects.remove(key) != null || changed
        if (composerKey === key) {
            composerKey = null
            composerRect = null
            changed = true
        }
        if (homeKey === key) {
            homeKey = null
            homeRect = null
            changed = true
        }
        if (attentionKey === key) {
            attentionKey = null
            attentionRect = null
            changed = true
        }
        if (changed) version++
    }

    /** Everything the creature must keep off, in stage coordinates: avoids, anchors, composer. */
    val obstacles: List<Rect>
        get() = buildList {
            avoid.values.forEach { add(local(it)) }
            anchorRects.values.forEach { add(local(it.second)) }
            composerRect?.let { add(local(it)) }
        }

    /** Named perch targets in stage coordinates. Two elements with one id: the later wins. */
    val anchors: Map<String, Rect>
        get() = buildMap { anchorRects.values.forEach { (id, r) -> put(id, local(r)) } }

    val composer: Rect? get() = composerRect?.let(::local)

    val home: Rect? get() = homeRect?.let(::local)

    val attention: Rect? get() = attentionRect?.let(::local)

    val size: Int get() = avoid.size + anchorRects.size + (if (composerRect != null) 1 else 0)

    private fun local(r: Rect) =
        if (originX == 0f && originY == 0f) r else Rect(r.left - originX, r.top - originY, r.right - originX, r.bottom - originY)
}

private fun Rect.isEmpty() = right <= left || bottom <= top
