# buddy

**A phone that is someone.**

buddy is an agent-first version of Android. There is an ordinary Android phone in there, with
all its apps, but what you hold is a creature. He reads what the apps produce, holds the
context of your life, and uses the phone for you: in the background, on a screen of his own.
You can watch him do it, talk to him while he does, or take it off him. And when you would
rather do something yourself, the phone is right behind him.

## What it looks like

Nothing below is a mockup. `core/android-shots` draws the real screens from the app's own
source on a host, so these are the screens the phone draws, rendered by the same code. The app
he is using is made up, so as not to borrow anyone's.

<table>
<tr>
<td width="50%" align="center"><img src="docs/shots/alive.gif" width="260" alt="buddy filling the screen: he drifts, blinks and looks about, follows a finger with his eyes, leans out towards it, and dents where it touches him"></td>
<td width="50%" align="center"><img src="docs/shots/use.gif" width="260" alt="Asked to book a table, buddy turns while he works; Watch is pressed and the app fills the phone with his light glowing round its edge; he hops in, taps through it, stops to ask before reserving, and comes back to say it is booked"></td>
</tr>
<tr>
<td align="center"><b>He is the phone.</b> He drifts, breathes and looks about. His eyes follow your finger; his body reaches for it, and gives when you touch him.</td>
<td align="center"><b>He uses it for you.</b> Ask, and he gets on with it in the background. Press Watch, and the phone is his while you look on.</td>
</tr>
</table>

### There is no home screen, there is him

![Nothing going on; something that needs you; a reply to send](docs/shots/home.png)

No header, no clock of ours, no list. Left: the usual state, which is nothing needing you.
Middle and right: when something does, he fetches it, one thing at a time, and sits on it until
it is settled.

### There is one of him

<table>
<tr>
<td width="50%" align="center"><img src="docs/shots/trip.gif" width="260" alt="buddy at home; your apps open and he looks up, crouches, leaps and lands small in the corner; an app opens and he jumps out over it to the edge of the screen; tapped, he jumps back and is big again"></td>
<td width="50%" align="center"><img src="docs/shots/perch.gif" width="260" alt="The edge of a card shows at the foot of the screen; buddy jumps down onto it and it springs up with him riding on top"></td>
</tr>
<tr>
<td align="center"><b>He is always somewhere.</b> Home, your apps, out over one of them, and back, without once disappearing.</td>
<td align="center"><b>He does things to the screen.</b> The card comes up because he jumped on it.</td>
</tr>
</table>

He never pops in or fades out. His eyes go where he is going, he gathers himself, he leaps in
an arc and lands with his weight. On a screen about something else he has a seat in the corner;
over another app he is at the edge, where you last left him. Lists sway him as they scroll past,
and when he taps something in an app, his landing is the tap. The screen never waits for him:
it answers your finger at once, and he catches up.

What he does when nothing is going on has reasons. He is pleased for a while after finishing a
job, and livelier for it. He looks up just before a notification arrives, because he saw it
first, and when you pick up the phone. Towards your quiet hours his lids get heavy; inside them
he yawns and is soon asleep. Mostly he is still. Turn animations off in Settings and he stays
exactly where he belongs.

![Tapped, he says how things stand; listening; watching you type; at work](docs/shots/talking.png)

Tap him and he says how things stand. Hold him, or the microphone, and he listens, and his
whole body moves with your voice. Type and he watches the words. What he says comes up under
him and goes again once it has been read.

### He uses the apps, and you can watch

![Working in the background; watching him in the app; asking before he commits you](docs/shots/using.png)

Left: he works on a second display with no glass, so nothing you are doing is interrupted, and
there is a button to watch. Middle: watching. The app fills the phone, live, and he is the
cursor in it. His light runs round the edge of the glass for as long as he has hold of it, flares
when he touches something, and deepens at the foot, where the controls are: say "Friday, not
Thursday" and he changes course; take over and the app comes to your own screen exactly as it
is, and he carries on when you hand it back; or leave him to it. Right: before anything that commits you (sending,
paying, booking, deleting) he stops and asks. The button he shows you says what the app's own
button says, not his account of it.

What he may not do is code, not a prompt (`core/automation`, `Pilot` and `Guard`): no
committing tap without a yes to that one tap, no yes carried over to a screen that has changed,
and nothing secret typed, ever. Passwords, codes and cards are yours to enter; he hands you the
app at the right place and waits.

### The phone is still there

![Every app; calls; texts; a conversation](docs/shots/phone.png)

The mark at the lower left is the phone underneath: every app, calls, texts, the camera and
settings, by hand. Go into an app and he jumps out over it, small, at the edge of the screen.
Tap him to go back, hold him to talk from where you are, drag him out of the way.

![A call ringing, and a call in progress](docs/shots/call.png)

buddy holds the dialer role, so this is the only call screen on the device. People who matter
arrive by name, from the entity graph; everyone else arrives honestly as a number.

### Two eyes and a soft body

<table>
<tr>
<td width="50%" align="center"><img src="docs/shots/moods.gif" width="240" alt="buddy moving through every expression, each one easing into the next"></td>
<td width="50%" align="center"><img src="docs/shots/toss.gif" width="240" alt="buddy is picked up and thrown: he bounces off the walls, lands with a squash, is dizzy for a moment and goes back to the middle"></td>
</tr>
<tr>
<td align="center"><b>Every face.</b> Each one eases into the next.</td>
<td align="center"><b>Touch.</b> Poke him and he gives; pick him up and he dangles; throw him and he bounces, is dizzy, and comes home.</td>
</tr>
</table>

![All sixteen of buddy's faces: eight moods and eight reactions](docs/shots/expressions.png)

He has no mouth and no brows. Everything he says without words, he says with his eyes, his
shape and how he moves. The eyes travel as if they were on a ball, the far one narrowing; his
outline is never quite still; tip the phone and he leans to keep his balance. Eight faces say
what he is doing (resting, listening, working, done, needs you, holding, unsure, asleep); the
other eight are reactions that pass in a second or two. Nothing pops.

### He has company

![The eight companions: a blue square for the calendar, a pink flower for messages, a violet hexagon for email, a green triangle for money, an orange circle for deliveries, a violet pebble for calls, a red star for emergencies and a blue diamond for things heard](docs/shots/companions.png)

Each kind of thing he handles has a companion with its own shape and colour, the same
everywhere it appears. Red is kept for emergencies. They blink and glance about too.

![What is coming and everything buddy did, each with the companion it belongs to; and the screen where you meet them](docs/shots/timeline.png)

Left: what is coming, and everything he did, with an undo on each line that has one. Right:
where you meet him properly, and choose light or dark.

### In the dark he is black and white

![The quiet home, something needing you, watching him in an app, and the phone, in the dark look](docs/shots/dark.png)

The look follows the phone's dark mode. In the light he is orange on warm paper; in the dark,
white on black with his eyes cut out of him. Either way the interface is only ink and paper,
and the colour belongs to the creatures.

### A locked phone says one thing

![The lock screen: resting, something waiting, and quiet hours](docs/shots/lock.png)

Whether anything needs you, and that is all: no clock, no notification list, no shortcuts.
At rest he breathes and blinks; when something is waiting his eyes go wide and there is a
mark beside him; during quiet hours they are shut. No count, no preview, no sender.

### Waking up and moving in

<table>
<tr>
<td width="50%" align="center"><img src="docs/shots/wake.gif" width="240" alt="The first run: a black rounded square melts into a scalloped blob, fills with orange dot by dot, opens two eyes, looks about, meets the other creatures, and turns to you"></td>
<td width="50%" align="center"><img src="docs/shots/boot.gif" width="280" alt="Power-on: a white square on black melts into buddy and his eyes open"></td>
</tr>
<tr>
<td align="center"><b>The first run.</b> A black square melts into him, fills with colour, and opens its eyes.</td>
<td align="center"><b>Power-on.</b> Drawn by the same code, ending on the frame the lock screen starts with.</td>
</tr>
</table>

![Four steps of the walk-through: Hi, getting online, your apps, and how much rope](docs/shots/onboarding.png)

![Four more steps: choosing a PIN, your people, learning your voice, and quiet hours](docs/shots/onboarding-more.png)

There is no setup wizard: buddy is it. He gets the phone online, takes the first PIN that
the ledger's key is bound to, and hands you the two things no app can do for anyone:
carrying your number over and signing in. Everything else about you he works out by
reading what is already on the phone.

### What has and hasn't been tried

He runs on stock Android 16 in the emulator ([try him](#try-him-on-a-virtual-phone)). There he
has opened real apps, tapped and typed in them on his hidden screen with the real one
left alone, stopped to ask before a tap that counts, and handed an app over with what he had
typed still in it. Those moves were scripted: the loop has not been run against the real model.

Nothing has run on a real phone. Check there first: frame rate with him filling the screen,
battery, how long he takes between moves, and whether text from other apps reaches him, which
the emulator can't show. Apps that mark their windows secure, as many banks do, will be black
to him, and he will hand those to you.

<details>
<summary>Rendering these yourself</summary>

```
./gradlew -Pshots :core:android-shots:run --args="shots"
```

Writes every screen as a PNG into `core/android-shots/shots/`, in both looks, then assembles
the images on this page into `shots/docs/`; copy those into `docs/shots/`. The creature runs
on a fixed seed and everything on a clock of the tool's own, with scripted touches, so a run
draws the same frames however fast the machine is. `--stills` skips the animations. `boot.gif`
is cut from the frames `:platform:bootanimation` packs.

</details>

The plan lives in `docs/`; Phase 0 code is under way. Read the plan in order:

| Doc | What it covers |
|---|---|
| [docs/00-vision.md](docs/00-vision.md) | What "agent-first" means, the principles, and what success looks like |
| [docs/01-architecture.md](docs/01-architecture.md) | System layers, the Android integration strategy, model strategy, tech stack |
| [docs/02-context-and-memory.md](docs/02-context-and-memory.md) | The life ledger: how the agent gets context from every app and remembers it |
| [docs/03-autonomy-and-trust.md](docs/03-autonomy-and-trust.md) | Autonomy tiers, action gating, undo, prompt injection, security and privacy |
| [docs/04-domain-playbooks.md](docs/04-domain-playbooks.md) | Per-domain behaviour: email, messaging, calendar, money, travel, calls, and more |
| [docs/05-roadmap.md](docs/05-roadmap.md) | Phased build plan with milestones, metrics, and repo layout |
| [docs/06-open-questions.md](docs/06-open-questions.md) | Decisions made, what is still open, and known risks |
| [docs/07-holistic-agent.md](docs/07-holistic-agent.md) | The continuous agent: tasks, mandates, wakes, compiled memory, reach; what Instinct got right and wrong |
| [docs/phase-0.md](docs/phase-0.md) | Phase 0 status: what exists, what is verified, what needs the build host or the phone |
| [docs/phase-1.md](docs/phase-1.md) | Phase 1 status: triage, entities, the brief, the audio gate, the eval harness |
| [docs/phase-2.md](docs/phase-2.md) | Phase 2 status: policy engine, actuation, connectors, the act loop, style, memory |
| [docs/phase-3.md](docs/phase-3.md) | Phase 3 status: app automation, money, logistics, voice, the vision fallback |
| [docs/phase-4.md](docs/phase-4.md) | Phase 4 status: hardening, the watch, bystander controls, onboarding |
| [docs/phase-5.md](docs/phase-5.md) | Phase 5 status: the gate report and the second user |
| [docs/security-review.md](docs/security-review.md) | The review checklist a second person works through before Phase 4 ships |
| [docs/second-user.md](docs/second-user.md) | The procedure for adding a second user |

## Repository layout

| Path | What |
|---|---|
| `core/ledger` | The life ledger: schema, append-only rules, ids, search. JVM, tested. |
| `core/perception` | Normalisers from platform snapshots to ledger events. JVM, tested. |
| `core/triage` | The five-way triage decision and structured field extraction. JVM, tested. |
| `core/entities` | People across apps, threads, recurring charges. JVM, tested. |
| `core/cognition` | Context slices, untrusted envelopes, the Claude client, the agent's wake loop and tool surface, the brief planner, memory. JVM, tested. |
| `core/audio` | When transcription may run: off-limits rules, daily budget, participant rule. JVM, tested. |
| `core/tasks` | The unit of work that survives a wake and a restart: tasks as ledger events, mandates, signals, the waker. JVM, tested. |
| `core/policy` | The security boundary: action classification, autonomy levels, hard limits in code, the trust ladder, onboarding. JVM, tested. |
| `core/actuation` | Actions, connectors, the executor with holds and undo, the email connector. JVM, tested. |
| `core/style` | How the user writes to each relationship class; a gate on drafts. JVM, tested. |
| `core/automation` | App recipes over captured screens with drift detection. JVM, tested. |
| `core/money`, `core/logistics`, `core/voice`, `core/profile` | Domain logic: money, deliveries and travel, voice commands, profile bootstrap. JVM, tested. |
| `eval/replay` | Replay a ledger through triage and score it against labels. |
| `eval/injection` | The injection corpus and the proof that policy stops every case. |
| `eval/mandate` | The mandate corpus: jobs that try to exceed the authority they were given, and the proof that none of them runs. |
| `eval/metrics` | The success metrics and the gate report from a ledger. |
| `wear/` | The Pixel Watch app. Built with the Android SDK on the host. |
| `core/android` | The buddy system app, including the surface (the chat, the creature, onboarding). Built by Soong inside the GrapheneOS tree. |
| `core/android-verify` | Compiles the system app on the host against the full framework jar and the Compose API, and runs its JVM-testable parts, so CI catches errors in it without the platform tree. |
| `core/android-shots` | Draws the app's screens on the host from the same sources, which is where the images above come from. Opt-in with `-Pshots`. |
| `core/android-app` | The same app as an installable APK, for the Android emulator. Opt-in with `-Papp`; `platform/emulator/run.sh` drives it. |
| `platform/` | Product config, overlays, permissions, SELinux, patch specs, build scripts. |
| `Android.bp` | Soong modules for the app and its config, read when this repo is `vendor/buddy`. |

An earlier design of the surface, from before the look above, is on a canvas: https://claude.ai/code/artifact/83f7ec6f-8991-48c1-916f-22a7bd5f91ed

Run the JVM tests, and the compile check for the system app, anywhere with a JDK 17 or newer:

```
./gradlew build
```

### Try him on a virtual phone

With Android Studio installed, on a Mac or Linux:

```
platform/emulator/run.sh
```

It makes a virtual Android 16 phone, builds buddy, installs him and makes him the phone.
[platform/emulator/README.md](platform/emulator/README.md) says what that does and doesn't show.

## The one-paragraph version

buddy is an Android build, not an app. Two requirements decide that: always-on audio
and content capture across every app, both of which are framework capabilities that no
app can be granted. So Phase 0 is a fork of the GrapheneOS source tree for the Pixel 10 Pro XL, with our own keys,
with buddy's subsystems running as system services in separate SELinux domains. The
perception layer reads every app through content capture, notifications, and APIs. A
tiered audio pipeline listens on the DSP for free, transcribes on the NPU only when the
user is in a conversation that matters, and never stores raw audio. Everything lands in
an encrypted on-device ledger. A small on-device model triages the firehose; a frontier
model in the cloud plans and acts only on the slice of context each task needs, and
every action it proposes passes a policy engine it cannot bypass. The phone's default
state is screen-off in a pocket, with Pixel Buds as the primary surface.
