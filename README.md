# WA Bot Engine 3.1

Android 8+ • Kotlin • Compose. Local rules, catalog commands and assisted sharing for WhatsApp and WhatsApp Business. Independent project. No QR pairing, root or modified client.

## Install

Sign in to GitHub, open [Android APK](https://github.com/zlyvo/whatsapp-response/actions/workflows/android.yml) and download **WA-Bot-Engine-v3.1-debug** from a successful run on main. Extract the ZIP. The APK is for testing. Debug signatures may differ across builds. Record your rules first because uninstalling an older build deletes its local data.

## Setup

1. Choose **Settings → Language → Bahasa Indonesia** for Indonesian. English is the default. The interface uses Space Grotesk and Stack Sans Notch (OFL notices in the assets), following [Notify](https://github.com/zlyvo/notify).
2. Get your own API key from the provider's website. Open **Settings → Add API key**, paste the key and save. The shared credential is encrypted with Android Keystore. Do not enter it in the query, command, or captions.
3. Choose **API → Browse endpoints**. Search for a service, or filter by category. The app ships with a snapshot of the public collection. Refresh retrieves the current catalog without sending your key. An active listing does not guarantee account access. Some require premium access.
4. For example, choose **Deepseek Reasoning**. The query is prefilled as `q={{args}}`. Change the command and example in **Test** to `.ai` and `.ai Hello`. Tap **Fetch API** to send a real request that can consume quota. Choose the response field and save. Use **Link command** on the saved profile and set the prefix to `.ai` as well. The sample command alone does not create a rule.
5. Configure private chats, groups, filters, priority and cooldown. Confirm consent. Enable notification access, notification previews in WhatsApp and auto reply on Home. Test from another phone. Text uses the notification reply action. DISPATCHED means the Android action ran, without proof of delivery.
6. Older custom API profiles must be re-linked by selecting a valid endpoint and reviewing parameters. Existing local replies remain usable with the same installation signature.

## Media

Select an endpoint, run Fetch, select a JSON field containing an HTTPS file URL and choose **Replies → Type**. Use IMAGE, VIDEO, AUDIO, DOCUMENT or AUTO_DETECT. For a Base64 JSON field choose BASE64 with its JSON path. For a binary endpoint use RAW_BINARY. For an API that returns a URL as plain text use PLAIN_TEXT. Captions and filenames accept template variables such as `{{response.data.title}}`. The extension is derived from file content. Multiple reply actions execute in order.

With assisted sharing, the file is downloaded into the app cache. Open **Home → Ready to share → Open WhatsApp**. Check the recipient in WhatsApp and confirm sending. Media is never silently sent via Accessibility. Voice notes and stickers fall back to ordinary audio and images. Sharing opens the appropriate WhatsApp package, and the app cannot confirm delivery. Text remains automatic.

## Privacy and limits

- The only REST provider is Neoxr. Only configured GET paths from the catalog are allowed. The provider address is absent from the configuration UI but discoverable in a compiled client. Only matching rules forward configured data. Filtering by display name is not identity verification. Phone numbers may be unavailable.
- Direct HTTPS media URLs may point at public CDNs. They use an independent client with no API authentication or redirects. Unsupported signatures, non-public destinations, oversized files and expired links may fail. Limits are 1 MiB for text/JSON including Base64, 1–64 MiB per file, and 20 pending items. Cache cleanup removes files over an hour old on startup or subsequent downloads. Pending items are in memory and do not survive process death.
- A notification may be suppressed or lack a reply action. Missing notifications cannot trigger a rule. Turning off auto reply cancels automatic work. Manual Fetch has its own cancel button. No automatic retries of ambiguous sends. Logs contain metadata, not raw chats or credentials. Delete app data permanently from Settings.
- Use only authorized content and obtain participants' consent. Test group routing, captions, locked screen, dual WhatsApp packages, long forms and media sharing on a physical device.

## Build

Use JDK 17 and Android SDK 35. Run `bash gradlew testDebugUnitTest lintDebug assembleDebug` and `bash gradlew connectedDebugAndroidTest` with an emulator. GitHub Actions runs both jobs. See [architecture](ARCHITECTURE.md) and [development plan](DEVELOPMENT_PLAN.md).

## Changes in 3.1

- In Settings, **Try direct file reply** opts in to automatically attaching files to the original WhatsApp reply action. It only works when the notification explicitly supports that MIME type. Many WhatsApp versions expose text only. An accepted Android action is not proof of delivery. No screen automation is used.
- **Send link if unsupported** is a separate opt-in. It sends the original HTTPS media URL for URL-based files if the attachment action is unavailable. Signed URLs can grant access to the file. Binary responses without a link remain on Home. Failed or expired actions are never automatically retried.
- Edit a linked rule directly on the API page. Consent persists per saved rule and profile. Changing profiles requires fresh consent. Revoking consent disables the rule.
- **Export configuration** writes a private JSON file using the Android document picker. It includes profiles, rules and contact filters. Keep it safe. The shared API key, approvals, history and downloaded files are excluded. **Import as inactive copies** restores new profiles and linked rules. Configure your key separately, review the imported settings and enable the copies. Files up to 4 MiB are supported.
- The app uses rounded monochrome branding. Adaptive launcher masks and themed icons depend on Android and your launcher.
