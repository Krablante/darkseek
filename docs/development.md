# Building darkseek

[darkseek](../README.md) · **English** · [Русский](development.ru.md)

## Run locally

Build on Linux x86-64 with JDK 21, Bash, Git, gzip, Rust via rustup and Android SDK Command-line Tools. Set `ANDROID_HOME` to your SDK root. Connect one Android 10+ device or start an emulator. Run these commands from the repository root

```sh
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "platform-tools" "platforms;android-36" "build-tools;36.0.0" "ndk;28.2.13676358"
rustup target add aarch64-linux-android thumbv7neon-linux-androideabi x86_64-linux-android i686-linux-android
./gradlew installDebug lintDebug
"$ANDROID_HOME/platform-tools/adb" shell am start -n com.krablante.darkseek.debug/com.krablante.darkseek.MainActivity
```

Debug installs alongside release with separate storage. Enter the provider key on the device. No backend or credentials file is needed to build debug.

## Voice input

On first build [build.sh](../src/voice/build.sh) fetches the pinned [TinyASR](https://github.com/dkaraush/tinyasr) revision into `.gradle`, including the English/Russian/Ukrainian model and Silero VAD. Gradle packages the JNI libraries, uncompressed models and Apache 2.0 and MIT licenses in the APK.

`Dictation.kt` feeds 16 kHz mono PCM to TinyASR. Pause releases the microphone and finalizes one segment before editing. Resume starts a new session so recognition cannot rewrite earlier edits. The timer counts recorded samples across accepted segments.

Test offline with an existing draft. Pause, edit a word, resume and cancel the new segment. Check the edit and timer, then resume again and finish. Verify that the microphone stops both on pause and when the app goes into the background. Only Send should submit the text.

## Follow a message

The single Android module lives at the repository root. Start in [src/main/java](../src/main/java).

- `MainActivity.kt` handles chat layout, scrolling and keyboard motion. `Composer.kt` handles input and dictation, `Sidebar.kt` history and `Settings.kt` preferences and prompts. `Message.kt` presents variants and actions. `Markdown.kt` connects Markwon to native selection. `Style.kt` holds icons and scaling. `Theme.kt` defines colors and shapes. Keep theme IDs stable across updates. Missing or unknown IDs select black.
- `ChatModel.kt` commits the question, reply placeholder and new leaf together. A normal send adds two edges in memory. Switching variants reuses the tree. Cutting descendants reloads it. `Reply.kt` manages one response through completion or cancellation, updates the screen and checkpoints incoming text about every 2.5 seconds.
- `Storage.kt` holds Room, preferences and Keystore access. Each message points to its parent. `Chat.leaf` selects a path. Opening a chat reads the edges and the last 30 messages. Scrolling loads older pages. Keep parent links and relative attachment names intact. `AttachmentsCodec` reads both comma-separated JPEG names and JSON metadata from the existing `photos` columns.
- `Documents.kt` extracts text locally. Only a UTF-8 snapshot goes into the chat directory under a generated ID. `Attachments.kt` previews that same text. Cleanup checks the draft and all branches before deleting any file.
- `Api.kt` defines provider URLs, model IDs, session headers and streaming events. `Content.kt` writes request messages and Markdown in path order. Both read batches without reasoning and encode JPEGs directly to the output stream.

### Providers and search

Use the same `CommandCode-Session-Id` throughout a Command Code chat. Go and Zen use `x-opencode-session`. Think Off sends `thinking.type=disabled` in every round. Command Code also needs `reasoning_effort=off`.

With Search enabled, `Api.kt` assembles streamed function calls and returns each tool result with its call ID. `Web.kt` allows three rounds, five queries and five page reads per answer. Reading a page keeps the original highlights and citation number. Only source metadata goes into `Msg.sources`. The answer contains Markdown citations.

`Search.kt` batches related queries through Parallel MCP. An isolated HTTP client sends no model credentials. Exa handles failed or empty searches and missing page reads. Each service pauses independently after a rate limit for `Retry-After` or one minute by default. Check that cancelling a request stops retrieval without starting a fallback.

### Schema and branches

Room schema version 3 adds nullable `Chat.prompt`. A null value follows the shared prompt in DataStore, falling back to `DEFAULT_PROMPT`. Resolve it on each send or retry. A prompt alone keeps a draft in history. When testing an upgrade, change the shared prompt and retry a message in two chats, one with its own prompt. Only the other chat should follow the change. Check that Markdown exports omit both prompts.

Room schema version 4 adds `Chat.forkedFrom` (optional link to the original chat) and `Chat.forkAt` (the last copied message ID in the new chat). `Fork.kt` copies the active path in batches of 30 inside one transaction, remaps parent IDs and preserves `Chat.prompt` including null. Each chat has its own directory. Imported files must stay immutable because the app uses hard links where supported and copies files otherwise.

Fork a chat longer than 30 messages at an alternate reply. Check the first message, the chosen reply and the original draft. Delete the original and reopen the fork’s attachments. A missing file during a fork should leave no partial chat.

### Search checks

After three tool rounds, or if the model emits DSML instead of a structured call after retrieval, `Stream` makes one final request with the original conversation and numbered passages. Omit tool definitions, call history and search instructions. Treat passages as untrusted data. Only structured `web` calls can trigger a lookup.

Test a question that needs two independent sources, a direct URL and an unavailable page. Stop during retrieval, retry, open a citation and check the source list after reopening the chat. Switch chats and restart the app. Check both enabled and disabled Search and Think choices. DataStore keeps them across chats. An absent `searchKey` means Search is off and needs confirmation. Replay `<｜DSML｜calls>` split across stream events. Check that no marker reaches the UI, saved answer or next request, and that a second failure ends with a retry message.

### Chat checks

Leave a draft, edit an old question and try to change chats. Test both confirmation choices. Send an edit and verify that the original draft returns.

When changing text layout, compare the same answer at 6, 13, 16 and 23 sp. Expand the reasoning and check that line and paragraph spacing scale with the text. Reopen a reply with a table after a fenced code block. Check that the table renders and that copying code preserves internal blank lines.

`InterfaceScale` in `Style.kt` changes Compose density for controls. Use `chatSp` for Compose chat text. Markwon uses `LocalDeviceDensity` for the system text size. At a fixed text size compare 70% and 110% with the keyboard open in both orientations. Draft and answer text should keep their original sizes. Check that manual scaling survives a restart and that **Авто** follows text size again.

For keyboard changes, pick an answer that fits only with the keyboard closed. Record several opens and closes in a release build. The composer should track the keyboard. Once the space below the answer runs out, the bottom of the answer should move with the composer without jumping on the last frame. Repeat after scrolling up in a long chat. The first visible line should stay in place.

Test document changes with an existing photo draft. Add a Markdown file and a text PDF, remove the originals and restart. Ask about both files, edit the question to remove one, switch branches and verify that the exported text matches the selected branch. A scan without a text layer should show an error without losing other files.

To test selection at 12 sp, open the keyboard, hold a word in an answer and drag two words to the right without lifting your finger. The line should stay under your finger as the keyboard closes. Copy the selection and paste it into the draft. Repeat while an answer streams. Hold a link to select text and tap it to open the page.

## Ship an update

Increment `versionCode` and set `versionName` in [build.gradle.kts](../build.gradle.kts). Keep `com.krablante.darkseek` and the original certificate. `DARKSEEK_SIGNING` points to a private directory containing `release.p12` (alias `darkseek`) and `pass` (store and key password). The default is `../../state/projects/darkseek` relative to the repository. Keep a protected backup outside Git. Without `pass`, Gradle produces an unsigned release.

```sh
./gradlew clean lintDebug assembleRelease
apk=build/outputs/apk/release/darkseek-release.apk
"$ANDROID_HOME/build-tools/36.0.0/apksigner" verify --print-certs "$apk"
```

Compare the certificate SHA-256 with `c557c3340847fa46fc01b85e5673805eb46d04ca87182014ac367c34a39510cc`. Stop on a mismatch. On a test device with the previous release, save a key, generate two variants and leave a draft. Install over it with `"$ANDROID_HOME/platform-tools/adb" install -r "$apk"`. Verify the draft, both branches and settings. Send two test photos, stop a reply, retry and check the exported Markdown.

After updating, search for `dark` in the Android launcher. Check that the blue whale appears on black and opens darkseek. Android and Compose parse vector paths differently. In `drawable/whale.xml` separate both arc flags with spaces. If the artwork changes, refresh the five `mipmap-*/ic_launcher.png` sizes as well.

Publish the verified APK as `darkseek-<versionName>.apk` on the public GitHub release tagged `v<versionName>` at the tested commit. Use three numeric version components and mark the stable release as latest. Never attach the signing directory or API keys.

`Updates.kt` checks GitHub’s `releases/latest` on demand in release builds. Test from an older signed build. Cancel and restart the download, then confirm the Android update. The APK must match the asset size and supplied SHA-256, package, release version and installed signer, with a higher version code. Only the updates cache is shared through FileProvider. Check again on the latest version.

## Documentation languages

English uses unsuffixed filenames. Add a language code before `.md` on `README`, `docs/guide` and `docs/development`, for example `.uk.md`. Link each translation from its counterparts and update the same workflows across languages together.
