<h1 align="center">darkseek</h1>
<p align="center"><b>DeepSeek V4.1 Flash for Android</b> · Your API key · Local chat history</p>
<p align="center"><b>English</b> · <a href="README.ru.md">Русский</a>　 /　 <a href="https://github.com/Krablante/darkseek/releases/latest">Download APK</a> · <a href="docs/guide.md">User guide</a> · <a href="docs/development.md">Build &amp; release</a></p>

Ask about a document, check the sources behind an answer or dictate a follow-up offline. Edit an earlier question and keep both versions, or take the conversation in a different direction in a separate chat.

<p align="center">
  <img src="docs/chat.png" width="31%" alt="Answer with numbered sources">
  <img src="docs/history.png" width="31%" alt="Searchable chat history">
  <img src="docs/pause.png" width="31%" alt="Editing a draft with dictation paused">
</p>

## Start a chat

1. Install the APK from the [latest release](https://github.com/Krablante/darkseek/releases/latest) on **Android 10 or later**. The interface is in Russian. Enter a sidebar name or tap **Пропустить** to skip it.
2. Open **⋯ → Настройки**. Choose Command Code, DeepSeek, OpenCode Go or OpenCode Zen. Paste that provider’s API key and tap **Сохранить ключ**. Your plan needs API access to Flash.
3. Type a question, add files with **＋** or tap the microphone. Tap the arrow to send. The square stops the reply.

> **Updating?** From 1.10.0, open **Настройки → Обновления → Проверить** to check GitHub. On older versions, install the latest APK over the existing app. Uninstalling or clearing app data erases chats, attachments, settings and keys. A Markdown export cannot restore the database.

## What leaves the phone

darkseek has no account system, backend or cloud sync. Android Keystore protects your API keys. Dictation runs on the device in Russian, English or Ukrainian.

Each send or retry goes directly to the selected provider with the system prompt, active conversation, photos and extracted document text. **Search** sends queries and page addresses to Parallel and uses Exa as a fallback. Search starts off. Both **Search** and **Think** keep your last choice across chats and restarts.

Read the [user guide](docs/guide.md) for branches, file limits, prompts, display settings, export and troubleshooting. For local builds, storage, API behavior and signed updates, see [development](docs/development.md).

---

The whale icon comes from [LobeHub Icons](https://github.com/lobehub/lobe-icons). Its [MIT license](docs/LICENSE-LobeHub) covers the artwork only.
