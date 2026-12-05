# 22 · macOS

What Swirvo ships on the Mac, how it is built and tested without owning a Mac, and what the desktop app would need.

## 1. What ships

The `swirvo` command-line tool and MCP server, the same program as on Linux:

- **One universal file** for Apple silicon and Intel Macs (`lipo` joins the two builds), macOS 11 Big Sur or later.
- **Download:** `swirvo-cli-<version>-macos-universal.tar.gz` (and `.sha256`) on each GitHub release, or the one-line installer, which also works on Linux:

  ```bash
  curl -fsSL https://raw.githubusercontent.com/Nabarup1/swirvo/main/install.sh | sh
  ```

  It installs into `~/.local/bin`, checks the SHA-256, and prints the full path to put in Claude Desktop's config. Apps opened from the Dock get only `/usr/bin:/bin:/usr/sbin:/sbin` as their PATH, so `"command": "swirvo"` alone isn't found there.
- **Engines:** everything built in (PDF tools, documents, images, data, fonts, subtitles, archives through `/usr/bin/bsdtar`). OCR uses Tesseract and audio/video uses FFmpeg when installed, and LibreOffice adds Office formats. Swirvo looks in Homebrew's and MacPorts' folders (`/opt/homebrew/bin`, `/usr/local/bin`, `/opt/local/bin`) and in `/Applications/LibreOffice.app` even when PATH doesn't name them (`crates/engines/src/external.rs`).
- **Not yet:** the wheel and the Board (section 5), and the Claude Desktop extension (`.mcpb`), which is still Windows-only. Its Mac version needs a check on a real Mac: that Claude Desktop keeps the binary's executable bit when it unpacks the extension, and doesn't mark it as downloaded.

## 2. How it is built

On GitHub's Mac runners (`macos-15`, Apple silicon), by `.github/workflows/macos.yml`. `release.yml` calls it for each release, alongside the Windows and Linux builds. A pull request that changes the Mac packaging runs it too, as does `gh workflow run macos.yml --ref <branch>`, and those runs release nothing. Apple licenses Xcode and the macOS SDK for use on Apple hardware only, so the Mac build is never cross-compiled from Linux or Windows. Standard runners are free for public repositories.

1. `cargo build --release --locked -p swirvo-cli` for `aarch64-apple-darwin` and `x86_64-apple-darwin`, with `MACOSX_DEPLOYMENT_TARGET=11.0`.
2. `scripts/package-macos.sh`: `lipo` into one file, ad-hoc `codesign`, notices, tarball, checksum.
3. `scripts/smoke-test-macos.sh` (below), then the files join the release.

## 3. How it is tested without a Mac

- **Every push to main:** `ci.yml` runs clippy and the whole test suite on `macos-15`.
- **Every release:** `scripts/smoke-test-macos.sh` unpacks the tarball the way a user does and checks the checksum, both CPU types, the signature, macOS 11 as the minimum, and that only system libraries are linked. Then it converts CSV → JSON and Markdown → Word → PDF → text (through the Mac's own fonts), watermarks the PDF, asks the MCP server for its tools, and runs the Intel half under Rosetta when the runner has it.

## 4. Signing and notarization

The binary has an **ad-hoc signature**: Apple silicon runs only signed code, and this signature costs nothing. macOS only checks the developer of files that a browser or another app marked as downloaded (the quarantine flag). `curl` doesn't set it, so the installer's copy runs at once. A tarball downloaded in Safari or Chrome is refused until the user runs `xattr -d com.apple.quarantine swirvo` or allows it in System Settings → Privacy & Security.

To remove that step: join the **Apple Developer Program (99 USD a year)**, then sign with a Developer ID Application certificate and the hardened runtime, and notarize each release with `xcrun notarytool submit --wait`. In CI the certificate and an App Store Connect API key would be repository secrets. A bare binary can't have its notarization ticket stapled, so Gatekeeper checks it online the first time. A `.pkg` installer or a Homebrew cask could have it stapled.

## 5. The desktop app (wheel and Board)

The drawing code is already shared (`crates/ui`, `crates/render`, `crates/board`: tiny-skia, no OS calls). What's Windows-only is the layer around it, `crates/platform/win`, about 4,900 lines: the overlay window, the drag and modifier-key gesture, the tray icon, Explorer integration and the installer. A Mac layer of about the same size would need:

- an AppKit overlay window that shows the rendered frames, on every Space and over full-screen apps;
- the gesture: global mouse-drag and modifier-key monitoring, which needs the user to grant Accessibility (or Input Monitoring) permission;
- a menu-bar item in place of the tray icon, a login item (`SMAppService`) and Finder Quick Actions in place of Explorer's menu;
- Apple's own engines to match Windows' "use what the OS has": Vision for OCR, ImageIO for HEIC, AVIF and RAW, AVFoundation for audio and video;
- Developer ID signing and notarization, since a downloaded `.app` without them is hard for most people to open.

GitHub's runners can build and unit-test all of it, but not feel the gesture. Someone has to drag files around on a real Mac before it ships. Plan it for when a Mac (or a regular tester with one) and the developer account are both available.
