# The boot animation

The first thing the phone shows is buddy opening his eyes.

    ./gradlew :platform:bootanimation:bootAnimation     # writes build/bootanimation.zip

It is drawn, not designed: every frame is a pose of the creature rig
(`core/android/.../surface/creature/rig/`), the same pure-Kotlin face the app's creature
and the lock screen's `BuddyFaceView` draw, so the face on the boot screen cannot drift
from the face that follows it. `Boot.wake(t)` and `Boot.loop(frame, frames)` (in
`rig/InPlace.kt`) say what each frame is; `BootAnimation.kt` only paints them, through a
Java2D implementation of the rig's `RigCanvas` and `RigDraw`, the same calls the phone's
painters answer. Only `creature/rig/**` and `CreatureState.kt` are compiled in here;
everything else under `core/android` needs Compose or the framework, neither of which
exists at this point in a boot. He wears the same white halftone skin (`rig/Skin.kt`) as on the lock screen.

Two parts, which is the format surfaceflinger reads from `desc.txt`:

| Part | Plays | What |
|---|---|---|
| `part0` | once | Black. A rounded square grows out of it, melts into the scalloped sun he is, and his eyes appear shut and open (`Boot.SHUT` eases into the resting pose, `Boot.AWAKE`). |
| `part1` | loops | One breath (`InPlace.BREATH_MS`, the lock screen's breath) with one blink, until the system is up. |

It ends on the same frame the lock screen begins with — the resting pose,
`InPlace.pose(RESTING)`, at the start of a breath — so a cold boot is one movement rather
than an animation that stops and a screen that starts. `LockFaceTest` pins that.

`scripts/build.sh` runs the task and copies the zip into `vendor/buddy` in the tree;
`platform/product/buddy_mustang.mk` copies it from there into `/product/media`. A tree
without it builds anyway and warns, falling back to the base animation.

The zip is not committed. It is a render of the rig, and the rig is the source.
