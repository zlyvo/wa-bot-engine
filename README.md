<p align="center">
  <img src="docs/logo.svg" width="96" height="96" alt="WA Bot Engine logo">
</p>

<h1 align="center">WA Bot Engine</h1>

<p align="center">Automatic text replies for WhatsApp and WhatsApp Business on Android 8.0 and later.</p>

Create rules for fixed replies or connect AI models. The app reads WhatsApp notifications and uses Android’s inline reply action. It runs on your phone without a WhatsApp Web session, QR pairing, root access, or a separate bot server.

## Getting started

1. Install the signed APK from [Releases](https://github.com/zlyvo/wa-bot-engine/releases/latest). The signed 4.8 release can update 4.7 in place. Skip artifacts labeled **unsigned**.
2. Open **Home** and grant notification access. Allow WhatsApp to show message previews and reply actions.
3. Open **Rules → Add rule**. Choose a trigger, such as **Exact** with the word `hours`. Choose **Local** and enter your reply, or configure an AI connection first.
4. Choose private chats, groups, or both. Select a **Reply to** option and save.
5. Turn on **Service** on the home screen. Send a matching message from another phone and check **Logs**.

English is the default. To switch to Indonesian, open **Settings → Language**. If your phone stops the listener in the background, check **Settings → Disable battery optimization**.

## Reply to

Each rule has one audience. In groups, filters apply to the sender. Replies are visible to the whole group.

| Option | Who qualifies |
| --- | --- |
| Everyone | Any sender matching the trigger and chat type |
| Contact list | A sender matched against the phone’s contacts |
| Except contact | Identified senders outside the exclusion list |
| Only contact | Senders matching the specified list |

For **Only contact** or **Except contact**, grant Contacts permission and select one or more entries from your phone. Search by name or number and tap **Done**, then save the rule. The selection stores names and numbers with the rule. Existing manual lists still work. WhatsApp may omit phone numbers. **Contact list** requests Android contacts access and checks the sender locally. Without permission, that rule is skipped. When a number is unavailable, a unique matching contact name can qualify. Display names can be impersonated. Avoid using these filters to share confidential information.

## AI connections

Open **API → Add API** and select a provider.

| Provider | Required information |
| --- | --- |
| OpenAI-compatible | HTTPS endpoint ending in `/v1/chat/completions` or `/v1/responses`, API key, model ID |
| Google Gemini | Google AI Studio API key and model ID such as `gemini-2.5-flash` |
| Cloudflare Workers AI | 32-character account ID, Workers AI token and model ID such as `@cf/meta/llama-3.1-8b-instruct` |

Use **Test connection** to send a short test prompt. Provider charges may apply. Save each connection, then drag **≡** to set priority. Tap a model to edit it. Turn a connection off to skip it without losing its credentials or position. When all connections are off, local replies still work.

Set one optional **System instruction** for all providers and tests. Under **Rules**, choose **AI**. For example, use **Starts with** and `.ai` to answer messages like `.ai What is Kotlin?`.

The first enabled connection that returns usable text wins. On failure, the next enabled provider can receive the same prompt, system instruction and conversation context. With multiple active connections, each attempt has a 30-second timeout. Messages expire after two minutes. The app attempts WhatsApp dispatch only once. **DISPATCHED** means Android accepted the action. Delivery is unconfirmed.

## Privacy and backups

- API credentials and conversation memory are encrypted on the device. Local replies do not call an AI provider.
- Optional memory retains up to six exchanges per chat for 24 hours. Group members share context. Turn memory off to clear it.
- **Settings → Configuration** exports API keys, priorities, switches, the shared instruction, rules and contact filters in a password-encrypted file. Keep the password separately. Chats, logs and the phone address book are excluded.
- In **Settings → Configuration → Import configuration**, select your original `.json` file. On Android 8 the picker shows all openable files because storage providers can label JSON as binary. The app validates the contents before changing settings.
- Restoring an encrypted backup replaces API connections and the shared instruction, disables existing AI rules and imports inactive rule copies. Review them before enabling. For legacy backups, leave the password blank and re-enter credentials.
- Screenshots and recent-app previews are enabled. Check your screen before sharing it. **Clear logs** removes events, reply history and statistics while keeping rules and AI memory.

## Build and release

Use JDK 17 and Android SDK 35. The second command requires a device or emulator.

```sh
bash gradlew testDebugUnitTest lintDebug assembleRelease
bash gradlew connectedDebugAndroidTest
```

GitHub Actions tests pushes to main and pull requests. Increment both versionCode and versionName for a new release. Store WA_BOT_SIGNING only as a private Actions secret. Automatic publishing requires both test jobs to pass and the APK signature to match the expected certificate. Never commit signing material.

Created by [Neoxr Creative](https://neoxr.eu) with assistance from Codex. This independent project is unaffiliated with WhatsApp or Meta.
