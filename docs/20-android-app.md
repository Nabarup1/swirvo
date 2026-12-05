# 20 · Swirvo for Android

A minimal, free scanner and PDF toolkit for phones, built on the same Rust engine as the
desktop app. This file is the plan; `android/` and `crates/android/` hold the code.

## 1. Decisions

| Topic | Decision | Why |
|---|---|---|
| Business model | Free, with Google AdMob ads. No sign-in, no account, no in-app purchases in v1. | People rarely pay for phone utilities; ads need no account. Selling anything in a Play app makes Google show the developer's address publicly. |
| Privacy promise | Desktop keeps "nothing leaves your PC". Android says: "Your files stay on this phone. Ads use the internet." | Ads need the network; files are never uploaded (no cloud, no sync). |
| Scanner | Google's on-device document scanner (ML Kit, in Google Play services) | Edge detection, auto capture, clean-up filters; no camera permission; adds almost nothing to the app size; its screens are already translated by Google. |
| Text recognition | ML Kit text recognition v2 (on-device): Latin, Devanagari, Chinese, Japanese, Korean | Free and on-device. Other scripts (Bengali, Tamil, Arabic, …) come later. |
| Engine | The Rust core (`swirvo-jobs`) through a small JNI library, `crates/android` → `libswirvo.so` | Same conversions and PDF tools as Windows and Linux, one code base. |
| UI | Kotlin + Jetpack Compose, Material 3 with Swirvo's colours, light and dark | Native, small, accessible. The system font, so every script renders. |
| App id | `app.swirvo` | Permanent once uploaded to Play. |
| Versions | minSdk 24 (Android 7), targetSdk 36 (Android 16), compiled against 37.2 | Play requires target 36 for new apps; Compose 1.13 needs the 37.2 APIs to compile. |
| CPU types | arm64-v8a, armeabi-v7a (cheap phones), x86_64 (emulators); `abiFilters` keeps out the x86 copy one AndroidX library brings | Play delivers only the one a phone needs. The 64-bit engines are 16 KB-page aligned (NDK 29), which Play requires. |

## 2. Screens

Kept to four, each with one obvious main action.

1. **Files** (home). Your documents, newest first, with a big **Scan** button. Tap to open;
   press and hold to select several (merge, share, delete). Empty state invites the first scan.
   Import from Photos or Files sits next to Scan.
2. **Tools.** One list, grouped: *Make a PDF*, *Change a PDF*, *Protect*, *Get content out*.
   Each tool picks its files, asks only what it needs, runs, and shows the result.
3. **Document.** Pages, with four actions at the bottom: Share, Save to phone, Text, Tools.
4. **Settings.** Language, theme, default quality (Best · Balanced · Smallest), text
   recognition script, ad privacy choices, privacy policy, licences, version.

The banner ad sits on the Files and Tools screens only, never over a document or during a
scan. A full-screen ad may show when the person goes back after finishing a task, at most
once every four minutes, and never before their third finished task.

## 3. Tools in v1

| Tool | Rust tool or route |
|---|---|
| Scan to PDF | ML Kit scanner (PDF straight back) |
| Photos to PDF | `images-to-pdf` |
| Merge PDFs | `pdf-merge` |
| Compress PDF | `pdf-compress` + preset |
| Split PDF | `pdf-split` |
| Rotate pages | `pdf-rotate` |
| Page numbers | `pdf-numbers` |
| Watermark | `pdf-watermark` (text) |
| Sign | `pdf-watermark` with the drawn signature as a solid picture, placed by dragging |
| Add a password / Remove a password | `pdf-protect` / `pdf-unlock` |
| PDF to Word, PDF to pictures | convert to `docx`, `pdf-to-jpg` / `pdf-to-png` |
| Word, Excel, PowerPoint, ebooks to PDF | convert to `pdf` |
| Copy text (OCR) | `copy-text`, ML Kit as the OCR engine |
| Make searchable | `pdf-searchable`, ML Kit as the OCR engine |

## 4. Engine changes this needs

- **OCR provider hook** in `swirvo_engines::ocr`: a host can register a recognizer; Android
  registers one that calls ML Kit through JNI. Windows and Linux are unchanged.
- **Fonts**: `fontdb` loads nothing on Android, so the engine also reads `/system/fonts`.
- **Watermark strength**: a "Solid" choice (opacity 1) for logos and signatures.
- **Paths**: the app sets `SWIRVO_DATA_DIR` and `TMPDIR` to its own folders before loading
  the library.

## 5. Languages

English plus Hindi, Bengali, Marathi, Telugu, Tamil, Gujarati, Kannada, Malayalam, Urdu,
Spanish, Portuguese (Brazil), Indonesian, French, German, Arabic, Russian, Turkish,
Vietnamese, Japanese, Korean and Chinese (Simplified). Per-app language works on every
Android version (AppCompat). Arabic and Urdu lay out right to left. The first translations
are drafts; a native speaker should check each before launch.

## 6. Ads and the rules that come with them

- AdMob app id and ad unit ids live in `android/gradle.properties`; until they are set, the
  build uses Google's test ids. Never tap live ads on your own phone: AdMob can close the
  account for invalid clicks. Add your phone as a test device instead.
- Google's consent message (UMP) runs before any ad request; Settings has "Ad privacy
  choices" when the region needs it.
- Play listing: "Contains ads"; Data safety lists what the ads SDK and ML Kit collect
  (device and app identifiers, diagnostics) and that files are not collected.
- `app-ads.txt` goes on the developer website listed in Play.

## 7. Build

```bash
scripts/build-android.sh            # Rust libraries for the three CPU types, then the APK
scripts/build-android.sh --bundle   # also the .aab that Google Play takes
```

Release signing reads `private/android-signing.properties` and `private/android-upload.jks`
(git-ignored). Back both up somewhere safe: Play links the app to this upload key. If it is
lost, Play support can reset it, but that takes days.

Without the `swirvo.admob.*` ids in `android/gradle.properties`, even a release build shows
Google's test ads. That's right for testing on your own phone and wrong for Play.

`./gradlew lintDebug` checks the app code only (`ignoreTestSources`): lint's BidiSpoofing
check never finished on the unit tests with AGP 9.5.

## 8. Tests

No emulator is needed:

- `EngineTest` runs every tool through the real Rust engine and the same JNI bridge the
  phone uses, with the PC build of the library (`cargo build -p swirvo-android`). It
  catches wrong option names and renamed tools.
- `ScreensTest` renders the main screens to PNGs (Robolectric and Roborazzi), in light,
  dark, right-to-left and several scripts: `./gradlew recordRoborazziDebug`, then look in
  `app/build/outputs/roborazzi/`.

What still needs a real phone: the scanner and text recognition (Google Play services),
ads, sharing to and from other apps, and how it feels.

## 9. Privacy policy

[PRIVACY-ANDROID.md](../PRIVACY-ANDROID.md), shown on the website at `/privacy/android`.
It must match the Data safety form in Play Console. Update it before adding any feature
that collects or sends something new.

## 10. Launch checklist (owner)

1. Google Play Console account ($25 once, ID check).
2. AdMob account → add the app → a banner and an interstitial ad unit → put the ids in
   `android/gradle.properties`.
3. Closed test with at least 12 testers for 14 days in a row (new personal accounts).
4. Store listing (translated), privacy policy URL, Data safety, content rating, target
   audience, ads declaration, `app-ads.txt`.

## 11. Later

Own camera screen, ID card (both sides on one page), book mode, more OCR scripts, tablet
layout, home-screen widget, Quick Settings tile, a "Remove ads" purchase if people ask.
