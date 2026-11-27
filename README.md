# Thinking Space

An open, offline take on Nothing's **Essential Space** for any Android 11+ phone.

Essential Space turns a button press into a memory: a screenshot, a voice note, a task or a reminder, all searchable later. It only works on Nothing phones, and its smarter parts run in the cloud. Thinking Space does the capture-and-recall part on any phone, keeps everything on the device, and has no internet permission.

## How it works

Make it your default assistant, then hold the power button (or whatever gesture your phone uses for the assistant). The screen is captured and shown in a frame with crop handles already on it, like Essential Space, so you can drag them to trim it before saving (you can turn this off in Settings under "Crop outline"). Small chips let you pin it, set a reminder, add a text note, share it or copy its text. Below them are three actions:

- **Edit**: built on [ReFra](https://github.com/IacobIonut01/ReFra)'s editor. Adjust sliders (brightness, contrast, warmth, highlights and more), 21 filters with an intensity slider, markup (pen, highlighter, blur, mosaic, text) and crop. The Smart tab runs AI models on your phone: tap a subject to cut it out or blur the background, or blur every face in one go.
- **Record**: attach a voice note. Stop, or reset to try again, with a live level meter.
- **Save**: store it. Nothing is written until you save, and the trash icon discards the capture.

When you finish editing, you land back on the capture screen with the edited screenshot, so you can still add a voice note or a text note before you leave.

Besides the assistant, you can share text, links, images or audio to Thinking Space from any app, write a note with the New note button on the home screen, or record a voice memo (mic button, launcher long-press shortcut, or the Voice memo Quick Settings tile). These land in the same album as small cards.

Everything lands in the shared `Pictures/OpenThinking Space Screenshots` album (the folder keeps its old name so earlier screenshots stay visible), named `Screenshot1`, `Screenshot2` and so on. Voice notes go to `Recordings/OTSVoiceNotes` as `Screenshot1_Note`, so any other gallery or recorder app can see them too.

## What carries over from Essential Space

| Essential Space | Thinking Space |
| --- | --- |
| Essential Key capture | Default-assistant gesture (power button hold) |
| Screenshot with a voice note | Yes, pinned to the screenshot |
| Notes on a memory | Text note on every screenshot, searchable |
| Text in screenshots | Offline OCR (PaddleOCR on ONNX, English). Search finds words inside screenshots, and "Text in image" lets you copy them |
| Collections | Pinned and Voice notes filters |
| Add to calendar | Finds dates, times and places in the text and opens your calendar app with the event filled in. A schedule gives one event per time. Plain rules, no model |
| Reminders | "Remind me" on any screenshot. It rings like an alarm, survives a reboot, and the notification has Done and Snooze 1 hour. Deadlines default to a day before, renewals to 30 days before |
| Cloud backup and sync | Encrypted backup to a file you pick (password protected, AES-256), and restore that merges without overwriting newer notes |
| Locations, links, contacts in a capture | Smart chips: tap a link, email, phone number, UPI ID, address, tracking number or one-time code found in the text to open, call, pay, map or copy it |
| Tasks and action points | To-dos from checklists, "buy…", "remember to…" and lists under a "To do" heading in screenshots, notes and voice notes. Tick them in the viewer or in the To-dos dock |
| Voice transcription | On-device Whisper (base.en). Voice notes are written out as text, searchable, with Copy in the viewer |
| Share to Essential Space | "Share to Thinking Space" saves text, links, images and audio (chat voice messages too) |
| Quick note, voice memo | "New note" and mic buttons on the home screen, plus launcher shortcuts and a Quick Settings tile (Voice memo) |
| Share, multi-select | Share, long-press to pin or delete several |

Not here yet: AI summaries, transcription in languages other than English, OCR in languages other than English, and widgets. The models ones need to run on the phone or not at all.

## Build

```
./gradlew :app:installDebug
```

The first build downloads the speech model (Whisper base.en, about 160 MB) and the sherpa-onnx library into `app/asr-model/` and `app/libs/`. Both are git-ignored, so the repo stays small, and the app itself never goes online. They are bundled in the APK (about 350 MB debug), which reads them in place. The model is loaded only while voice notes are being written out.

Needs JDK 21 and the Android SDK (compileSdk 37). After installing, open the app, accept the "set as default assistant" prompt and allow the microphone. In the assistant settings, also switch on "Use screenshot". Settings has a setup check that shows anything still off, plus a "Try a capture" button.

The internal package is still `com.openthinking.blankassistant`. It was kept on purpose so existing installs keep their saved screenshots (scoped storage ties files to the package).

## Credits

Recording engine from [Dimowner/AudioRecorder](https://github.com/Dimowner/AudioRecorder) and the editor and cropper from [ReFra](https://github.com/IacobIonut01/ReFra), both Apache-2.0. See `THIRD_PARTY_NOTICES.md`.

## How it's made

I write long, detailed prompts describing what to build, Claude writes most of the code from them, and I review, test and ship it.
