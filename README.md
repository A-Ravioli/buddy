# buddy

<p align="center"><img src="docs/shots/wordmark.png" width="640" alt="Buddy, with the orange creature standing in for the u, over the line Someone's on it"></p>

**The phone you never have to look at.**

buddy is an agent-first version of Android. Instead of a grid of apps that each demand
attention, the phone runs a single always-on agent that reads everything the apps
produce, holds the full context of your life, and acts on your behalf. Email, messages,
calendar, deliveries, bills, bookings, social: handled in the background. You hear from
the phone only when it needs a decision from you, and it tries to make that rare.

## What it looks like

Nothing below is a mockup. `core/android-shots` draws the real screens from the app's own
source on a host, so these are the screens the phone draws, rendered by the same code.

<table>
<tr>
<td width="50%" align="center"><img src="docs/shots/wake.gif" width="260" alt="The first run: a black rounded square melts into a scalloped blob, fills with orange dot by dot, opens two eyes, meets the other creatures, and becomes the vowel in the name Buddy, over the line Someone's on it"></td>
<td width="50%" align="center"><img src="docs/shots/work.gif" width="260" alt="buddy at home: he looks about, listens with ripples spreading off him, turns while he works, and smiles over a tick when it is done"></td>
</tr>
<tr>
<td align="center"><b>The first run.</b> A black square melts into him, fills with colour, and opens its eyes. Someone's on it.</td>
<td align="center"><b>At home.</b> He looks about, listens, turns while he works, and smiles when it is done.</td>
</tr>
</table>

### An empty screen is his

![Nothing needs you; the morning brief with two decisions; a chat](docs/shots/home.png)

Left: the usual state, which is nothing needing you, so there is only him and a line saying
how things stand. Middle: the morning brief, with a calendar decision and a reply to a
close contact, each one tap to resolve; he shrinks and goes to sit on the card that is
waiting. Right: talking to him.

![Watching you type, listening, working, done](docs/shots/talking.png)

He watches the words as you type them. Hold him or the microphone and he listens until you
let go; tap the microphone and he listens until you stop. He turns while he works, eyes down
on the job, and a tick means it is done. If he heard nothing, there is no tick.

### Two eyes and a soft body

<table>
<tr>
<td width="50%" align="center"><img src="docs/shots/perch.gif" width="240" alt="The morning brief arrives needing you: buddy walks to the calendar card and perches on its corner, looking at it"></td>
<td width="50%" align="center"><img src="docs/shots/toss.gif" width="240" alt="buddy is picked up and thrown: he bounces off the walls, lands with a squash, is dizzy for a moment and goes back to the middle"></td>
</tr>
<tr>
<td align="center"><b>Something needs you.</b> He walks to the card and perches on its corner, looking at it.</td>
<td align="center"><b>Touch.</b> Tap him and he reacts; pick him up and he dangles; throw him and he bounces, is dizzy, and comes home.</td>
</tr>
</table>

![All sixteen of buddy's faces: eight moods and eight reactions](docs/shots/expressions.png)

<p align="center"><img src="docs/shots/moods.gif" width="240" alt="buddy moving through every expression, each one easing into the next"></p>

He has no mouth and no brows. Everything he says, he says with his eyes, his shape and how
he moves: the eyes travel as if they were on a ball, the far one narrowing, and his edges
soften when he listens or sleeps. Eight faces say what he is doing (resting, listening,
working, done, needs you, holding, unsure, asleep); the other eight are reactions that pass
in a second or two. Every change between them is eased, so nothing pops.

### He has company

![The eight companions: a blue square for the calendar, a pink flower for messages, a violet hexagon for email, a green triangle for money, an orange circle for deliveries, a violet pebble for calls, a red star for emergencies and a blue diamond for things heard](docs/shots/companions.png)

Each kind of thing he handles has a companion with its own shape and colour, the same
everywhere it appears. Red is kept for emergencies. They blink and glance about too.

![Everything buddy did, each with the companion it belongs to; and the screen where you meet them](docs/shots/timeline.png)

Left, everything he did, with an undo on each line. Right, the
playground (long-press the name), where you can also choose light or dark.

### In the dark he is black and white

![The quiet home, the brief and the timeline in the dark look](docs/shots/dark.png)

The look follows the phone's dark mode. In the light he is orange on warm paper; in the
dark, white on black with his eyes cut out of him. Either way the interface is only ink and
paper, and the colour belongs to the creatures: the companions keep theirs in the dark.

![A chat, buddy working, a call ringing and a setup step, in the dark look](docs/shots/dark-more.png)

### A locked phone says one thing

![The lock screen: resting, something waiting, and quiet hours](docs/shots/lock.png)

Whether anything needs you, and that is all: no clock, no notification list, no shortcuts.
At rest he breathes and blinks; when something is waiting his eyes go wide and there is a
mark beside him; during quiet hours they are shut. No count, no preview, no sender.

<p align="center"><img src="docs/shots/boot.gif" width="300" alt="Power-on: a white square on black melts into buddy and his eyes open"></p>

The boot animation is drawn by the same rig, and ends on the frame the lock screen starts
with.

### The phone is still a phone

![A call ringing, and a call in progress](docs/shots/call.png)

buddy holds the dialer role and there is no phone app in the image, so this is the only
call screen on the device. People who matter arrive by name, from the entity graph;
everyone else arrives honestly as a number.

### Moving in

![Four steps of the walk-through: Hi, getting online, your apps, and how much rope](docs/shots/onboarding.png)

There is no setup wizard: buddy is it. He gets the phone online, takes the first PIN that
the ledger's key is bound to, and hands you the two things no app can do for anyone —
carrying your number over and signing in. Everything else about you he works out by
reading what is already on the phone.

![Four more steps: choosing a PIN, your people, learning your voice, and quiet hours](docs/shots/onboarding-more.png)

### What it is made of

- **One creature, drawn once.** The app, the lock screen and the boot animation share the
  same drawing code (`surface/creature/rig`), so he is the same everywhere.
- **Shapes that melt.** There are twelve silhouettes, and any one can turn into any other. That is how
  a black square becomes him in the first run.
- **A halftone skin.** Five flat colours dithered into each other, never blended.
- **One set of parts.** Floating pills, buttons that give under the finger, and one family of
  round line icons (`surface/kit`).
- **One typeface.** [Geist](https://github.com/vercel/geist-font), bundled under the SIL Open
  Font License.

He has been drawn and tested on a host but not yet run on a phone: frame rate, battery and
the microphone gesture still need checking there.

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
| `platform/` | Product config, overlays, permissions, SELinux, patch specs, build scripts. |
| `Android.bp` | Soong modules for the app and its config, read when this repo is `vendor/buddy`. |

An earlier design of the surface, from before the look above, is on a canvas: https://claude.ai/code/artifact/83f7ec6f-8991-48c1-916f-22a7bd5f91ed

Run the JVM tests, and the compile check for the system app, anywhere with a JDK 17 or newer:

```
./gradlew build
```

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
