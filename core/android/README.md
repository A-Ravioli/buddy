# core/android

The buddy system app: perception sources that map platform objects into the snapshot
types in `core/perception`, the ledger opened in credential-encrypted storage, the
cognition and actuation wiring, and the surface: the chat with buddy, the creature,
the timeline, and the first-run walk-through. The surface is the home screen.

buddy is also the setup wizard: the wizard package is dropped from the build in
`Android.bp`, so the first thing a new phone shows is the wake-up. The Wi-Fi and lock
steps appear in the walk-through only while `device_provisioned` is 0. See patch 0014 in
`platform/patches/README.md`.

The viewer chrome goes the same way. Recents has no provider once the launcher is dropped,
quick settings is cut to two tiles by a resource overlay, and the lock screen is stripped
back to buddy's face by secure settings plus one keyguard patch. See 0013 and 0015.

It is **not a Gradle module**. It uses system and platform APIs (the content capture
service, the voice interaction services) that the public Android SDK does not expose,
so it is built by Soong from the `Android.bp` at the repository root when this
repository sits at `vendor/buddy` in the GrapheneOS tree. `platform/scripts/build.sh`
runs the JVM tests first and then the platform build, which compiles this app.

The surface is Jetpack Compose, built from the androidx prebuilts in the platform tree
(see `Android.bp`). The design it ports is the canvas linked from the root README.

`core/android-verify` compiles everything in this directory on the host (`./gradlew
build`), against Robolectric's full framework jar and the Compose API, so a type or API
error shows up in CI rather than on the build host. It does not check the Soong module
names in `Android.bp`. It also runs this directory's unit tests: anything here free of
Android and Compose can be tested on the JVM, which is where the face geometry's rules
are pinned. `./gradlew -Pshots :core:android-shots:run --args=/tmp/shots`
renders the surface's screens to PNGs on the host, from the same sources.

Rule for this directory: no logic. Anything that decides what becomes an event, how
it is keyed, or what it means belongs in `core/perception` or `core/ledger`, where it
is tested on the JVM. Code here should be a thin mapping from framework types to
snapshot types and a call to `Ingest.submit`.

| File | What it does |
|---|---|
| `BuddyApp.kt` | Application and boot receiver; opens the ledger after first unlock |
| `ledger/FrameworkSqlDriver.kt` | The ledger's SQL driver over the framework's SQLite, with typed binding |
| `ledger/LedgerHolder.kt` | Owns the one database in credential-encrypted storage |
| `perception/Ingest.kt` | Single write path; buffers pre-unlock events in memory |
| `perception/BuddyNotificationListener.kt` | Notification stream to snapshots |
| `perception/PerceptionService.kt` | Content observers for SMS, call log, calendar; location; device state |
| `perception/RoleComponents.kt` | SMS delivery (persists incoming SMS as the default SMS app), in-call, screening, and role stubs |
| `capture/BuddyContentCaptureService.kt` | Content capture sessions to capture trees |
| `ui/Activities.kt` | The raw event timeline (debug, reached from the playground) and the role-required stub activities |
| `surface/SurfaceActivity.kt` | The home. First run: the wake-up and the walk-through. After: the chat. Hold the creature to talk |
| `surface/SurfaceStore.kt` | Builds what the screen shows from the ledger and the last plan; sends decisions to the executor |
| `surface/creature/` | buddy, the living creature. `rig/` is the face as data (`Pose`: a body and two eyes; `Shapes`: the twelve silhouettes, which blend into each other; `Skin`: the dithered colour; `Expression`: eight moods and eight reactions; `Spinner`: how he turns while he works; `RigDraw`, the one drawing of it), pure Kotlin so the boot animation and the lock screen share it. `brain/` decides where he goes and what he does (his spot on each screen, the `Leap` between them, the card that needs you, what he notices (`Cue`), how he feels and how late it is, tap, drag, toss); `stage/` is the Compose overlay he lives on, with `CreatureLife`, the one of him that outlives any window he is in, and `Crossing`, the jump from one window to another. `Creature.kt` and `RigPainter.kt` draw him in Compose, `FacePainter.kt` with android.graphics |
| `surface/onboarding/` | The wake sequence, the one-phrase steps, and the bootstrap that infers the profile while they run |
| `surface/setup/` | What a setup wizard would do, since buddy replaces it: joining Wi-Fi, setting the first lock credential, and marking the device provisioned |
| `surface/lockscreen/` | buddy's face as a plain View for SystemUI to host, the settings channel it reads his mood from, the secure settings that strip the lock screen back to it, and the chrome buddy turns off |
| `surface/home/` | Him and what he is saying; the one thing he has brought you; watching him in an app; the phone underneath (apps, calls, texts); the timeline; the network picker; the playground |
| `surface/theme/` | Two looks (light with an orange buddy, dark in black and white; follows the phone unless told otherwise), a companion per domain, the typeface (Geist, OFL) |
| `surface/kit/` | What every screen is built from: floating pills, buttons that give, the icons, and `Aura`, his light round the glass while you watch him use the phone (an AGSL program, run by `Light`) |
| `device/Torch.kt` | The torch, which buddy holds now that the quick settings panel is gone |
| `device/Arrival.kt` | How buddy announces himself: a generated chime and a tap, quiet in quiet hours |
| `device/Apps.kt` | The way into an app, asked for by name, now that there is no launcher |
| `surface/call/` | The call: buddy holds the dialer role, so this is the only in-call UI on the phone |
| `surface/overlay/` | Him over other apps: he jumps out to the edge of the screen, and is the way back to him |
| `automation/` | Using apps for the person: the background display, input to it, and the one job at a time that runs there (`PhoneUse`), driven by `core/automation`'s `Pilot` |
| `voice/VoiceServices.kt` | The voice interaction role holders and the command path they share with the surface |
