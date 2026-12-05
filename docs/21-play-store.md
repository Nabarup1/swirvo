# 21 · Google Play listing and forms

Drafts for the Play Console, in the order the console asks for them. The English listing is
below; translate it with the app's strings as a guide and have a native speaker check each.

## 1. Store listing

**App name** (30 characters at most): `Swirvo: PDF Scanner & Tools`

**Short description** (80 at most):

> Scan, sign, merge and convert PDFs. Your files stay on your phone.

**Full description:**

> Swirvo turns your phone into a simple document scanner and PDF toolkit.
>
> SCAN
> • Scan papers, receipts and ID cards with the camera. Edges and shadows are fixed for you.
> • Add more pages to a scan at any time.
>
> MAKE A PDF
> • Photos to PDF
> • Word, Excel, PowerPoint, text and ebooks to PDF
>
> CHANGE A PDF
> • Merge PDFs in the order you choose
> • Compress a PDF to send it
> • Split a PDF, or keep only the pages you need
> • Rotate pages, add page numbers or a watermark
>
> SIGN AND PROTECT
> • Draw your signature and place it on a page
> • Add a password, or remove one you know
>
> GET CONTENT OUT
> • PDF to Word, PDF to pictures
> • Copy the text from a scan or a photo
> • Make a scan searchable
>
> PRIVATE BY DESIGN
> Your files stay on your phone. Swirvo has no account and no sign-in, and it never uploads
> your documents. The app is free and shows ads; ads use the internet.
>
> IN YOUR LANGUAGE
> English, हिन्दी, বাংলা, मराठी, తెలుగు, தமிழ், ગુજરાતી, ಕನ್ನಡ, മലയാളം, اردو, Español,
> Português, Bahasa Indonesia, Français, Deutsch, العربية, Русский, Türkçe, Tiếng Việt,
> 日本語, 한국어, 简体中文.

**Category:** Productivity. **Tags:** document scanner, PDF.

**Contact:** an email address (Play shows it publicly) and the website
`https://swirvo.vercel.app`.

**Graphics:** icon 512 × 512 (`website/public/icons/swirvo-512.png`), feature graphic
1024 × 500, and at least two phone screenshots. The screenshot tests
(`app/build/outputs/roborazzi/`) are a starting point; real phone captures with sample
documents look better.

## 2. App content

| Form | Answer |
|---|---|
| Privacy policy | `https://swirvo.vercel.app/privacy/android` |
| Ads | Yes, the app contains ads. |
| App access | All functionality is available without special access. |
| Target audience | 13 and older (not designed for children), so the Families policy does not apply. |
| Content rating (IARC) | Utility. No violence, no user-to-user communication, no purchases. Expected: Everyone / 3+. |
| Government app, financial features, health | No. |
| News app | No. |

## 3. Data safety

Files are processed on the phone and never sent anywhere, so they are not "collected".
What is collected comes from Google's SDKs (ads, and ML Kit's usage metrics):

| Data type | Collected | Shared | Purpose | Optional |
|---|---|---|---|---|
| Approximate location (from the IP address) | Yes | Yes | Advertising, fraud prevention | No |
| Device or other IDs (advertising ID, app set ID) | Yes | Yes | Advertising, analytics, fraud prevention | No |
| App interactions (ads seen and tapped) | Yes | Yes | Advertising, analytics | No |
| Crash logs and diagnostics | Yes | Yes | Analytics, fraud prevention | No |
| Files and docs, photos | No | No | — | — |
| Personal info, financial info, contacts, messages | No | No | — | — |

- Data is encrypted in transit: **Yes**.
- Users can request that data be deleted: the app keeps no data of its own and has no
  accounts; Google's data is managed through Google's own tools.

Check these answers against Google's current guidance for the Google Mobile Ads SDK and ML
Kit before submitting; their disclosures change.

## 4. Ads setup

1. In AdMob, add the app (after it is on Play, link it to the listing).
2. Create two ad units: **Banner** (anchored adaptive) and **Interstitial**.
3. Put the ids in `android/gradle.properties`:

   ```properties
   swirvo.admob.appId=ca-app-pub-XXXXXXXXXXXXXXXX~YYYYYYYYYY
   swirvo.admob.banner=ca-app-pub-XXXXXXXXXXXXXXXX/ZZZZZZZZZZ
   swirvo.admob.interstitial=ca-app-pub-XXXXXXXXXXXXXXXX/WWWWWWWWWW
   ```

4. In AdMob's Privacy & messaging, create the GDPR message (and the US states message) so
   the consent form appears where the law requires it.
5. Publish `app-ads.txt` at the root of the website listed on Play:

   ```text
   google.com, pub-XXXXXXXXXXXXXXXX, DIRECT, f08c47fec0942fa0
   ```

6. Never tap live ads on your own phone. Add it as a test device in AdMob instead.

## 5. Release

1. `scripts/build-android.sh --bundle` makes `dist/Swirvo-<version>-android.aab`.
2. Play App Signing: let Google create the app signing key; upload with the key in
   `private/`.
3. New personal developer accounts must run a closed test with at least 12 testers for
   14 days in a row before production.
4. Raise `versionCode` in `android/app/build.gradle.kts` for every upload.
