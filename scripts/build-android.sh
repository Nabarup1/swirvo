#!/usr/bin/env bash
# Build the Android app: the Rust engine for each CPU type, the licence notices, then the
# APK in dist/ (and the Google Play bundle with --bundle).
#
# Usage: scripts/build-android.sh [--debug] [--bundle] [--abi ABI]...
#   --debug    a debug build (always Google's test ads)
#   --bundle   also make the .aab that Google Play takes
#   --abi ABI  only these CPU types (default: arm64-v8a armeabi-v7a x86_64)
#
# Needs: the Android SDK (ANDROID_HOME, default ~/Android/Sdk) with NDK 29, cargo-ndk
# (cargo install cargo-ndk), the Rust targets (rustup target add aarch64-linux-android
# armv7-linux-androideabi x86_64-linux-android) and Java 17. Gradle comes from the wrapper,
# or set GRADLE to a local install.
# Release signing: private/android-signing.properties (see android/app/build.gradle.kts);
# without it the release is signed with the debug key and Google Play won't take it.
set -euo pipefail
command -v cargo >/dev/null || export PATH="$HOME/.cargo/bin:$PATH"
root="$(cd "$(dirname "$0")/.." && pwd)"

variant=release
bundle=0
abis=()
while (( $# )); do
    case "$1" in
        --debug) variant=debug ;;
        --bundle) bundle=1 ;;
        --abi) abis+=("$2"); shift ;;
        *) echo "unknown option: $1" >&2; exit 2 ;;
    esac
    shift
done
(( ${#abis[@]} )) || abis=(arm64-v8a armeabi-v7a x86_64)

sdk="${ANDROID_HOME:-$HOME/Android/Sdk}"
export ANDROID_NDK_HOME="${ANDROID_NDK_HOME:-$(ls -d "$sdk"/ndk/29.* 2>/dev/null | sort -V | tail -1)}"
[[ -d "$ANDROID_NDK_HOME" ]] || { echo "NDK 29 not found under $sdk/ndk" >&2; exit 1; }

# 1. The engine, one library per CPU type. Gradle packs whatever is in jniLibs, so stale
# CPU types are removed first.
jni="$root/android/app/src/main/jniLibs"
rm -rf "$jni"
targets=()
for a in "${abis[@]}"; do targets+=(-t "$a"); done
(cd "$root" && cargo ndk "${targets[@]}" -P 24 -o "$jni" build -p swirvo-android --release)

# 2. Licence notices for the Licences screen.
assets="$root/android/app/src/main/assets"
mkdir -p "$assets"
notices="$(mktemp)"
trap 'rm -f "$notices"' EXIT
python3 "$root/scripts/third-party-notices.py" "$notices" --target aarch64-linux-android --root swirvo-android
{
    cat <<'EOF'
OPEN-SOURCE SOFTWARE IN SWIRVO FOR ANDROID

The app is built with AndroidX (Core, AppCompat, Activity, Lifecycle) and Jetpack Compose,
from Google, under the Apache License 2.0.

The document scanner, text recognition, ads and the consent message come from Google Play
services and are provided by Google under the Google APIs Terms of Service.

The document engine is written in Rust and includes the components below.

EOF
    cat "$notices"
} > "$assets/licences.txt"

# 3. The app.
gradle="${GRADLE:-./gradlew}"
cap="${variant^}"
tasks=("assemble$cap")
(( bundle )) && tasks+=("bundle$cap")
(cd "$root/android" && $gradle "${tasks[@]}" --console=plain)

ver="$(grep -m1 'versionName' "$root/android/app/build.gradle.kts" | sed -E 's/.*"(.*)".*/\1/')"
mkdir -p "$root/dist"
cp "$root/android/app/build/outputs/apk/$variant/app-$variant.apk" "$root/dist/Swirvo-$ver-android-$variant.apk"
echo "dist/Swirvo-$ver-android-$variant.apk"
if (( bundle )); then
    cp "$root/android/app/build/outputs/bundle/$variant/app-$variant.aab" "$root/dist/Swirvo-$ver-android.aab"
    echo "dist/Swirvo-$ver-android.aab"
fi
