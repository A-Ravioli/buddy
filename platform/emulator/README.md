# buddy on a virtual phone

For a Mac (or Linux) with [Android Studio](https://developer.android.com/studio). Open Android
Studio once so it finishes setting itself up, then:

```
platform/emulator/run.sh
```

The first run downloads Android 16 from Google (about 800 MB, and it asks you to accept
Google's licences), makes a virtual phone called `buddy`, builds him, installs him and makes him
the phone. After that it is a build and an install. Run it again whenever the code changes.

| | |
|---|---|
| `run.sh --key` | Gives him an Anthropic API key, which he needs to use apps for you. He talks, moves and shows you the phone without one. |
| `run.sh --app some.apk` | Installs an app for him to use. |
| `run.sh --logs` | What he is doing, as he does it. |
| `run.sh --reset` | Wipes the virtual phone and sets it up from new. |

The key is stored only on the virtual phone. Using apps sends Anthropic pictures of the app he
is using, and is billed to that key.

To talk to him, turn on the Mac's microphone for the phone: the emulator's `...` button, then
Microphone, then "Virtual microphone uses host audio input". To tip the phone: `...`, then
Virtual sensors.

## What this is, and isn't

Stock Android 16 with buddy installed as one of the platform's own apps. The emulator's plain
images are signed with a test key that Android publishes, so an app signed with the same key gets
the permissions he has in the real build: the hidden screen he uses apps on, touching it, the
roles. `core/android-app` builds that app from the same sources as the OS build, and `run.sh`
does with `adb` what `platform/overlay` and `platform/config` do there.

Missing, because they are changes to Android itself: reading the text in other apps (so here he
goes by the picture alone), the lock screen, the boot animation, and the setup steps of the
first run. The image has no Google apps and no Play Store, so bring apps
as APKs. A Mac says nothing about battery, or about how smooth he is on a phone.

Never sign anything for a real phone with that key. Everyone has it.
