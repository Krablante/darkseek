# Using darkseek

[darkseek](../README.md) · **English** · [Русский](guide.ru.md)

## Messages and alternate answers

On narrow screens, look for the light bulb for **Think** and the globe for **Search**. If the keyboard leaves little room, only Send appears beside the text. Hide the keyboard to see all tools and attachments.

Choose **Think → Без рассуждений** to turn reasoning off, or select Low, High or Max to turn it back on. You can also choose **Выкл.** under **Настройки → Ответы → Рассуждения**. Your choice applies to new messages and retries across chats. Search works in either mode. Tap the reasoning time on an earlier reply to expand it.

- Headings, lists, code and citations appear as the answer streams. Scroll up to read at your own pace. Scroll back to the bottom or tap **↓** to follow new text again.
- The sidebar highlights the current chat. Search for words in titles, drafts and messages across branches regardless of capitalization. Hold a chat to rename or delete it, or use the list button beside the first date heading to show actions for each chat. Tap your name or **Настройки** at the bottom to open settings.
- Hold a question to edit it. The circular arrow under an answer creates another version. Use the arrows beside the counter to switch. **Удалить всё после** permanently removes *all* continuations of that message.

If you leave the editor after changing a question or its attachments, darkseek asks for confirmation. Choose **Остаться** to keep editing or **Отменить правки** to return to your regular draft. Sending the edit creates a new variant. Until then the edit lives only in memory.

### Fork a chat

- Hold a question or tap **…** under an answer and choose [**Продолжить в новом чате**](fork.png) to fork the chat. The new chat includes the active path through that message, attachments, sources and the chat’s prompt setting. The draft, other variants and later messages stay in the original.
- If the fork ends with a question, tap **Получить ответ** or write a follow-up. Nothing is sent automatically. Tap the original chat’s name on the divider to return to it. Deleting the original leaves the fork intact.

## Files in chat

Tap **＋ → Файлы**. To pick multiple documents, hold the first and select the rest. Add pictures with **＋ → Фото**. Tap a card to preview its contents or the cross to remove it. Type a question and tap Send. Send documents alone for a short summary.

Attach Markdown, TXT, CSV, JSON, source code and other text files in UTF-8 or UTF-16 with a byte order mark. Common notes and CSV files also support Windows-1251. The phone extracts text from PDF, DOCX and ODT files. Images and layout are omitted. Attach scans without a text layer as photos.

Each document can be up to 16 MiB. Together, documents in a single message can contain up to 500,000 characters. The app flags files that exceed these limits. The provider also limits the entire conversation branch. Start a fresh chat for large documents.

## Search the web

Tap **Search** beside **Think** before sending a question or retrying an answer. Paste a public URL to ask about that page. Flash can search several phrases at once, read pages and search again. Tap a citation to open it or **Источники** for the full list. **Фрагмент** means the model saw search excerpts. **Страница** means it also received page text, which can be truncated. Citations stay clickable in Markdown exports.

Search starts off. Tap **Search** again to turn it off. Both Search and Think apply to all chats, including forks, and survive restarts. [Parallel](https://docs.parallel.ai/integrations/mcp/quickstart) receives model-generated queries and requested URLs. If Parallel fails, reaches its limit or returns no results, darkseek automatically tries [Exa](https://exa.ai/mcp). For a partially successful page request, only missing URLs go to Exa.

Avoid private links and sensitive details. Both services limit free requests. No extra key is needed. The selected model provider receives the results and may charge for several calls per answer.

If the model tries to search again after the last round, darkseek asks it to answer from the evidence already collected. To retry a failed search, make sure **Search** is on and tap the circular arrow below the reply.

## Update darkseek

Open **Настройки → Обновления → Проверить** to check the latest stable GitHub release. No background checks run. GitHub receives no chats or provider keys. Tap **Скачать**, then **Установить**. Allow installation from darkseek if Android asks and confirm the update. If you return to settings, tap **Установить** again. Keep the existing app installed to preserve your data.

## Offline dictation

Tap the microphone beside Send and allow microphone access. Speak hands-free. Words appear at the end of your draft.

Tap **Ⅱ** to stop the microphone and edit the transcript with the keyboard. Tap **▶** beside the frozen timer to continue from the end of your edited draft, or tap the arrow to send. While recording, **✓** finishes dictation and **×** or Back discards only the part since the last pause. Earlier edits stay in the draft.

Russian is the default. Choose English or Ukrainian under **Настройки → Язык диктовки**. The APK includes the model. Audio is processed on the phone, never saved to a file or sent to the provider.

## Chat prompts

Tap the pencil beside the sidebar search field to start a new chat. Before the first message, tap [**Промпт чата**](prompt.png) below the greeting. In an existing chat, use **⋯ → Промпт чата**.

Choose **Свой** to write instructions or import a UTF-8 `.md` file (up to 262,144 characters). Use **Взять за основу** to start from a copy of the shared prompt. Tap the checkmark to save. The prompt applies to future requests and retries on every branch of this chat. A chat with a prompt but no messages stays in history as a draft. A document icon marks chats with their own prompt.

To follow the shared prompt again, choose **Общий** and tap the checkmark. Edit the shared text under **Настройки → Системный промпт** or tap **Сбросить** to restore the default. Changes to the shared prompt apply only to chats without their own prompt.

## Reading and appearance

Change or clear your name under **Настройки → Боковое меню → Имя**. Your name and avatar stay on the phone.

- Hold a word in an answer and drag the selection handles. If the answer is still streaming, new text appears when you clear the selection. To copy part of a question or a passage with its Markdown syntax, choose **Выделить текст** in the message menu. The copy button above a code block copies just the code.
- Under [**Настройки → Внешний вид**](appearance.png), choose **Чёрная** (default black), **Белая** (white), [**Иней**](frost.png) (Frost), [**Цех**](works.png) (Works), [**Терра**](terra.png) (Terra) or [**Чары**](charms.png) (Charms). The theme applies immediately to all chats and stays selected after a restart.
- In a new chat, [both scenes of each illustrated theme come to life](covers.gif). Pictures stay still in conversations and settings. Turn off animations in Android settings to stop movement in new chats too.
- In **Цех**, tap the scene to switch between **Комбинат** (Steelworks) and **Судоверфь** (Shipyard). Watch the rolling mill to the left of the walkway or the crane lifting a beam beside the ship. With animations on, drag sideways from the middle to look past the columns. Release to return to the starting view. Swipe right from just inside the left edge to open history. **Промпт чата** opens the prompt editor.
- In **Терра**, choose [**Лес** (Forest) or **Грот** (Grotto)](terra-motion.gif) above the greeting in a new chat. Watch for campfire sparks and shooting stars in the forest, or waterfall ripples and a gem rising from a chest in the grotto. In a conversation, the icon beside the title shows which scene you picked.
- You can also switch pictures in **Чары** (Hogwarts and Diagon Alley) and **Иней** (Winter Window and Moonlit Garden). Tap the scene in a new chat or below the theme picker. The app remembers your choice separately for each theme and uses it in the chat header and sidebar footer.
- In **Цех**, the number beside your draft shows its character count.
- The first slider sets chat text size from 6 to 23 (default 16). The second scales buttons, menus and labels from 70% to 110% in steps of 5%. The preview updates as you drag. Release the slider and return to the chat to see the result.
- **Авто** matches the controls to the text size. For example, size 12 gives 80% and size 16 gives 90%. Moving the second slider keeps the chosen scale even when you change text size. Tap **Авто** to link them again.

To add a sidebar photo, open **Настройки → Боковое меню → Аватар**. Choose a photo, drag it into position and zoom with two fingers or the slider. Tap **Сохранить**. The cropped copy stays on your phone. Replace it here or tap the trash icon to return to a text-only row. The original stays in your gallery.

## Where the data goes

Each send or retry sends the system prompt and the selected history up to that question, including photos, document names and text, directly to the chosen provider. Switching providers in an existing chat shares that context with the new service on the next request. Longer branches cost more to send. Start a new chat to leave that context behind.

There is no cloud sync. Android Keystore protects the provider keys. History, photos and text snapshots live in app-private storage. Editing the original file leaves the attachment unchanged. **… → Экспорт в Markdown** writes a readable file with the active branch, document text and embedded JPEGs. It omits keys, system prompts, drafts and reasoning. Anyone with the file can read it. It cannot restore the app database.

## Troubleshooting

| Symptom | What to do |
| --- | --- |
| Access denied | Check the selected service, its key and access to Flash. For billing errors, check the balance or plan. |
| Connection lost or answer interrupted | Reconnect and tap the circular arrow under the answer. The saved fragment stays as a separate variant. |
| Both search services reached their limits | Try later or turn **Search** off to answer without web results. |
| Request too large | Forking carries the earlier context forward. Start an empty chat and attach only the files you need. |
| Android refuses an update | Check the APK version, source and free space. Uninstalling to get around an update error erases your history. |
