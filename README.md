# Piano Tutor

Android app that shows falling notes over a piano, listens through the microphone or a USB cable, and waits for you to play each note.

## Using the app

- **Play:** opens the piano on its own. **Library** and **Settings** are at the top.
- **Library:** pick a song to practise, or import one: `.pdf`, `.mid`, `.musicxml` or `.mxl`.
- **Settings:** Easy chords accepts a chord once more than half of its notes are heard. Off means every note is needed. Screen orientation is Default (follows the phone's setting), Auto-rotate (always turns), Portrait or Landscape.
- **About:** shows the version and checks for updates.
- **Piano by USB:** connect the phone to the piano's USB TO HOST or MIDI port, and songs listen to that instead of the microphone. Settings shows whether the port sends MIDI.
- **Hands:** practise left, right or both. The other hand is shown dimmed.
- **Colours:** blue is right hand, orange is left hand, green is heard, red is a wrong note.
- **Touch:** the piano on the phone works too, with sound and several fingers at once.
- **PDF sheet music:** printed music only. The first one downloads a 175 MB music reader, then PDFs are converted on the phone itself.

## Test piano

`test-piano.exe` in each release is a piano for your PC. Click keys or type on the keyboard, and put the phone near the speakers.

## PDF converter

`pdf-converter` is a static web page that turns printed sheet music (PDF or pictures) into `.musicxml`. Everything runs in the browser, and files are never uploaded. The app has its own version of it built in, so build it before building the app.

```bash
cd pdf-converter && npm ci && npm run build
```

To use it on a website too, copy the contents of `dist/web` into any folder of a GitHub Pages site. The music reader's models (175 MB) come from Hugging Face on first use, then stay in the browser's cache. Needs Node 24.18.1 or newer to build.

## Releasing

1. One time only: add the repository secrets `KEYSTORE_BASE64` and `KEYSTORE_PASSWORD`.
2. Put the new version in `version.txt`, such as `1.0.3`, and push it to `main`. The body of the commit message becomes the release description.
3. The workflow tests and builds `piano-tutor.apk` and `test-piano.exe`, then publishes them as a release.

The app downloads and installs the newest release by itself when it opens. It waits until you leave the piano and the library. The first time, Android asks you to allow installs from the app. Always sign with the same keystore, because Android rejects updates signed with a different one.

## Credits

- Note detection model: [Basic Pitch](https://github.com/spotify/basic-pitch) by Spotify, Apache License 2.0
- Piano samples: [Salamander Grand Piano](https://archive.org/details/SalamanderGrandPianoV3) by Alexander Holm, CC BY 3.0, trimmed and converted
- Sheet music reader: [homr](https://github.com/liebharc/homr), AGPL-3.0, through [homr-web](https://github.com/claudiamatosa/homr-web); model weights CC BY-SA 4.0
