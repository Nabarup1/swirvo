#!/bin/sh
# Package the Mac `swirvo` command-line tool: one universal binary (Apple silicon and Intel)
# in a tarball, with a .sha256.
#
#   scripts/package-macos.sh <arm64-binary> <x86_64-binary> <version> <notices.txt> [out-dir]
#
# Used by .github/workflows/release.yml on GitHub's Mac runners; needs lipo and codesign,
# which come with macOS.
set -eu

arm="$1"
x64="$2"
version="$3"
notices="$4"
out="${5:-.}"

root="$(cd "$(dirname "$0")/.." && pwd)"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
mkdir -p "$out"

# Tarball: swirvo-cli-<version>-macos-universal/{swirvo, EULA.md, PRIVACY.md, THIRD-PARTY-NOTICES.txt}
name="swirvo-cli-$version-macos-universal"
bin="$work/$name/swirvo"
mkdir -p "$work/$name"
lipo -create -output "$bin" "$arm" "$x64"
lipo "$bin" -verify_arch arm64 x86_64
chmod 755 "$bin"
# Apple silicon runs only signed code. Without an Apple Developer ID this is an ad-hoc
# signature: enough to run, not enough for Gatekeeper to pass a file a browser downloaded
# (the install script downloads with curl, which doesn't mark files that way).
codesign --force --sign - "$bin"
codesign --verify --strict "$bin"
cp "$root/EULA.md" "$root/PRIVACY.md" "$work/$name/"
cp "$notices" "$work/$name/THIRD-PARTY-NOTICES.txt"
# No AppleDouble (._*) files or extended attributes in the archive.
COPYFILE_DISABLE=1 tar -C "$work" --uid 0 --gid 0 --no-xattrs -czf "$out/$name.tar.gz" "$name"

cd "$out"
shasum -a 256 "$name.tar.gz" > "$name.tar.gz.sha256"
