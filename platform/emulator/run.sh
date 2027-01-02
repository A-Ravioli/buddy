#!/usr/bin/env bash
# buddy on a virtual phone, from a Mac (or Linux) with Android Studio installed.
#
#   platform/emulator/run.sh                 start the phone, build buddy, install him, set him up
#   platform/emulator/run.sh --key           ask for an Anthropic API key and give it to him
#   platform/emulator/run.sh --app foo.apk   install an app for him to use
#   platform/emulator/run.sh --reset         wipe the virtual phone and set it up from new
#   platform/emulator/run.sh --logs          follow what he is doing
#
# It is stock Android 16 with buddy installed as one of the platform's own apps, which works
# because the plain emulator images are signed with AOSP's public test key (see
# core/android-app/build.gradle.kts). What the buddy OS build would do in its overlay, this does
# with adb. Not here: the lock screen, the boot animation, and the setup wizard's half of the
# first run. Safe to run again; it picks up where it is.
#
# Written for the bash 3.2 that macOS ships.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
WORK="$ROOT/platform/emulator/build"
NAME=buddy
PKG=app.buddy
mkdir -p "$WORK"

say() { printf '\033[1m%s\033[0m\n' "$*"; }
die() { printf '\033[31m%s\033[0m\n' "$*" >&2; exit 1; }

# ---- what it needs

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [[ -z "$SDK" ]]; then
    for d in "$HOME/Library/Android/sdk" "$HOME/Android/Sdk"; do
        if [[ -d "$d" ]]; then SDK="$d"; fi
    done
fi
[[ -n "$SDK" && -d "$SDK" ]] || die "No Android SDK found. Install Android Studio (https://developer.android.com/studio), open it once, then run this again."
export ANDROID_HOME="$SDK" ANDROID_SDK_ROOT="$SDK"

# Android Studio brings a JDK, so usually nobody has to install one. This project's Gradle
# runs on 17 to 24, so a newer one than that is passed over.
java_fits() {
    local v
    v="$("$1/bin/java" -version 2>&1 | sed -n 's/.*version "\([0-9]*\).*/\1/p' | head -1)"
    [[ -n "$v" ]] && ((v >= 17 && v <= 24))
}
find_java() {
    local d
    for d in "${JAVA_HOME:-}" \
        "/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
        "$HOME/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
        /opt/homebrew/opt/openjdk@21 /opt/homebrew/opt/openjdk@17 \
        "$(/usr/libexec/java_home -v 21 2>/dev/null || true)" \
        /opt/android-studio/jbr /usr/lib/jvm/*; do
        if [[ -x "$d/bin/java" ]] && java_fits "$d"; then
            export JAVA_HOME="$d"
            return 0
        fi
    done
    return 1
}
find_java || die "No Java between 17 and 24 found. Android Studio usually brings one (is it in /Applications?). Otherwise: brew install openjdk@21"

case "$(uname -m)" in
    arm64 | aarch64) ABI=arm64-v8a; CPU=arm64 ;;
    *) ABI=x86_64; CPU=x86_64 ;;
esac
IMAGE="system-images;android-36;default;$ABI"
IMAGE_DIR="system-images/android-36/default/$ABI"

ADB="$SDK/platform-tools/adb"
SERIAL=""
adb() { "$ADB" ${SERIAL:+-s "$SERIAL"} "$@"; }
# Runs on the phone.
phone() { adb shell "$@"; }

missing() {
    [[ -x "$ADB" ]] || echo "platform-tools"
    [[ -x "$SDK/emulator/emulator" ]] || echo "emulator"
    [[ -f "$SDK/platforms/android-36/android.jar" ]] || echo "platforms;android-36"
    [[ -d "$SDK/build-tools/35.0.0" ]] || echo "build-tools;35.0.0"
    [[ -f "$SDK/$IMAGE_DIR/system.img" ]] || echo "$IMAGE"
}

get_sdk_parts() {
    local wanted=() line
    while IFS= read -r line; do
        if [[ -n "$line" ]]; then wanted+=("$line"); fi
    done < <(missing)
    if [[ ${#wanted[@]} -eq 0 ]]; then return; fi
    say "Getting from Google: ${wanted[*]}"
    local manager="$SDK/cmdline-tools/latest/bin/sdkmanager"
    if [[ ! -x "$manager" ]]; then
        local os=linux
        if [[ "$(uname)" == Darwin ]]; then os=mac; fi
        local tmp
        tmp="$(mktemp -d)"
        curl -fL --progress-bar -o "$tmp/tools.zip" "https://dl.google.com/android/repository/commandlinetools-$os-9862592_latest.zip"
        unzip -q "$tmp/tools.zip" -d "$tmp"
        mkdir -p "$SDK/cmdline-tools"
        mv "$tmp/cmdline-tools" "$SDK/cmdline-tools/latest"
    fi
    # Google's licences are for the person to accept, so it is left to ask.
    "$manager" --sdk_root="$SDK" "${wanted[@]}"
    [[ -z "$(missing)" ]] || die "Some of that did not install: $(missing | tr '\n' ' ')"
}

# ---- the phone

AVDS="${ANDROID_AVD_HOME:-$HOME/.android/avd}"

make_phone() {
    if [[ -f "$AVDS/$NAME.avd/config.ini" ]]; then return; fi
    say "Making a virtual phone called $NAME"
    mkdir -p "$AVDS/$NAME.avd"
    printf 'avd.ini.encoding=UTF-8\npath=%s\ntarget=android-36\n' "$AVDS/$NAME.avd" > "$AVDS/$NAME.ini"
    cat > "$AVDS/$NAME.avd/config.ini" <<INI
AvdId=$NAME
avd.ini.displayname=$NAME
abi.type=$ABI
hw.cpu.arch=$CPU
hw.cpu.ncore=4
hw.ramSize=4096
vm.heapSize=512
hw.lcd.width=1080
hw.lcd.height=2400
hw.lcd.density=420
hw.keyboard=yes
hw.mainKeys=no
hw.accelerometer=yes
hw.audioInput=yes
hw.gpu.enabled=yes
hw.gpu.mode=auto
disk.dataPartition.size=8G
image.sysdir.1=$IMAGE_DIR/
tag.id=default
tag.display=Default
PlayStore.enabled=false
showDeviceFrame=no
INI
}

find_phone() {
    local s
    for s in $("$ADB" devices | awk '/^emulator-/ {print $1}'); do
        if [[ "$("$ADB" -s "$s" emu avd name 2>/dev/null | head -1 | tr -d '\r')" == "$NAME" ]]; then
            SERIAL="$s"
            return 0
        fi
    done
    return 1
}

booted() { find_phone && [[ "$(phone getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]]; }

wait_for_phone() {
    local waited=0
    until booted; do
        sleep 2
        waited=$((waited + 2))
        if ((waited > ${BOOT_TIMEOUT:-300})); then die "The virtual phone did not start. Its own account of it is in $WORK/emulator.log"; fi
    done
}

as_root() {
    adb root >/dev/null || true
    sleep 2
    adb wait-for-device
}

start_phone() {
    "$ADB" start-server >/dev/null 2>&1
    if ! find_phone; then
        say "Starting the phone (the first time takes a minute or two)"
        # Detached, so closing this terminal doesn't close the phone.
        nohup "$SDK/emulator/emulator" -avd "$NAME" -no-boot-anim ${EMULATOR_ARGS:-} > "$WORK/emulator.log" 2>&1 &
    fi
    wait_for_phone
    as_root
}

restart_android() {
    phone stop
    phone setprop sys.boot_completed 0
    phone start
    wait_for_phone
    as_root
}

# ---- buddy

get_key() {
    if [[ -f "$WORK/platform.p12" ]]; then return; fi
    local from=https://android.googlesource.com/platform/build/+/refs/heads/main/target/product/security tmp f
    tmp="$(mktemp -d)"
    for f in platform.pk8 platform.x509.pem; do
        # It comes as one long line of base64, which the Mac's openssl won't take as it is.
        curl -fsSL -o "$tmp/text" "$from/$f?format=TEXT"
        { cat "$tmp/text"; echo; } | fold -w 64 | openssl base64 -d > "$tmp/$f"
    done
    openssl pkcs8 -inform DER -nocrypt -in "$tmp/platform.pk8" -out "$tmp/key.pem"
    openssl pkcs12 -export -in "$tmp/platform.x509.pem" -inkey "$tmp/key.pem" -out "$WORK/platform.p12" -name platform -password pass:android
}

build() {
    say "Building buddy"
    (cd "$ROOT" && ./gradlew -q -Dorg.gradle.jvmargs=-Xmx3g -Papp :core:android-app:assembleDebug)
}

install() {
    say "Installing him"
    adb install -r -d -g "$ROOT/core/android-app/build/outputs/apk/debug/android-app-debug.apk" >/dev/null
}

# What platform/overlay and platform/config do in the OS build.
set_up() {
    say "Making him the phone"
    local role
    for role in HOME ASSISTANT SMS DIALER CALL_SCREENING; do
        phone cmd role add-role-holder --user 0 "android.app.role.$role" "$PKG" >/dev/null 2>&1 || echo "  (could not give him the $role role)"
    done
    phone cmd notification allow_listener "$PKG/buddy.android.perception.BuddyNotificationListener" || true
    phone cmd notification allow_assistant "$PKG/buddy.android.perception.BuddyNotificationAssistant" || true
    phone appops set "$PKG" SYSTEM_ALERT_WINDOW allow || true
    phone appops set "$PKG" GET_USAGE_STATS allow || true
    phone cmd deviceidle whitelist "+$PKG" >/dev/null || true
    # Swipes, not three buttons under him.
    phone cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.gestural || true
    # Reading the text on the screen. Android decides whether to have that service at all as it
    # starts, so the first time it has to start again. Which app it is comes from the framework's
    # own resources: an overlay, which doesn't outlive a restart, so it is put back every time.
    if [[ "$(phone device_config get content_capture service_explicitly_enabled | tr -d '\r')" != true ]]; then
        phone device_config put content_capture service_explicitly_enabled true
        restart_android
    fi
    phone cmd overlay fabricate --target android --name buddy_capture android:string/config_defaultContentCaptureService 0x03 "$PKG/buddy.android.capture.BuddyContentCaptureService" || true
    phone cmd overlay enable --user current com.android.shell:buddy_capture || true
    # Off and on, so it looks again.
    phone cmd content_capture set default-service-enabled 0 false >/dev/null || true
    phone cmd content_capture set default-service-enabled 0 true >/dev/null || true
}

# Typed here, and kept only on the virtual phone, in the app's own storage.
give_key() {
    local key="${ANTHROPIC_API_KEY:-}"
    if [[ -z "$key" ]]; then
        printf 'Anthropic API key (from https://platform.claude.com; it will not show as you type): '
        read -rs key
        echo
    fi
    [[ -n "$key" ]] || die "No key given. He works without one, but can't use apps for you."
    # As root and then made his: one of the platform's own apps can't read what run-as writes.
    as_root
    printf '%s' "$key" | adb shell "
        set -e
        cd /data/data/$PKG/files
        mkdir -p cloud
        cat > cloud/api_key
        chown -R \$(stat -c %u:%g .) cloud
        chcon -R \$(stat -c %C .) cloud
        chmod 700 cloud
        chmod 600 cloud/api_key" || die "Could not give him the key."
    phone am force-stop "$PKG"
    open_him
    say "He has it."
}

has_key() { phone "test -s /data/data/$PKG/files/cloud/api_key" >/dev/null 2>&1; }

open_him() { phone am start -n "$PKG/buddy.android.surface.SurfaceActivity" >/dev/null; }

needs_phone() { find_phone || die "The virtual phone isn't running. Run platform/emulator/run.sh first."; }

everything() {
    get_sdk_parts
    get_key
    build
    make_phone
    start_phone
    install
    set_up
    open_him
    say "He's up."
    has_key || echo "To let him use apps for you, he needs an Anthropic API key: platform/emulator/run.sh --key"
}

case "${1:-}" in
    "") everything ;;
    --key) needs_phone; give_key ;;
    --app)
        needs_phone
        [[ -f "${2:-}" ]] || die "Which app? platform/emulator/run.sh --app path/to/app.apk"
        adb install -r -g "$2" ;;
    --logs) needs_phone; adb logcat -v time -s buddy:V AndroidRuntime:E ;;
    --reset)
        if [[ -x "$ADB" ]] && find_phone; then
            adb emu kill >/dev/null 2>&1 || true
            while find_phone; do sleep 1; done
            SERIAL=""
            sleep 3
        fi
        # The emulator empties its own phone; nothing here deletes anything.
        EMULATOR_ARGS="${EMULATOR_ARGS:-} -wipe-data"
        everything ;;
    *) sed -n '2,10p' "${BASH_SOURCE[0]}"; exit 1 ;;
esac
