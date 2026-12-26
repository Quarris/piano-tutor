# Piano Tutor

Android app that shows falling notes over a piano, listens through the microphone, and waits for you to play each note.

## Using the app

- **Hands:** practise left, right or both. The other hand is shown dimmed.
- **Easy chords:** accept a chord once more than half of its notes are heard. Off means every note is needed.
- **Colours:** blue is right hand, orange is left hand, green is heard, red is a wrong note.
- **Play on screen:** the piano on the phone works too, with sound and several fingers at once.
- **Import song:** `.pdf`, `.mid`, `.musicxml` or `.mxl`.
- **PDF sheet music:** printed music only. The first one downloads a 175 MB music reader, then PDFs are converted on the phone itself.

## Test piano

`test-piano.exe` in each release is a piano for your PC. Click keys or type on the keyboard, and put the phone near the speakers.

## PDF converter

`pdf-converter` is a static web page that turns printed sheet music (PDF or pictures) into `.musicxml`. Everything runs in the browser, and files are never uploaded. The app has it built in, so build it before building the app.

```bash
cd pdf-converter && npm ci && npm run build
```

To use it on a website too, copy the contents of `dist` into any folder of a GitHub Pages site. The music reader's models (175 MB) come from Hugging Face on first use, then stay in the browser's cache. Needs Node 24.18.1 or newer to build.

## Releasing

1. One time only: add the repository secrets `KEYSTORE_BASE64` and `KEYSTORE_PASSWORD`.
2. Push a version tag, or publish a GitHub release with one, such as `v1.0.0`.
3. The workflow builds `piano-tutor.apk` and `test-piano.exe` and attaches them to the release.

The app offers the newest release when it opens. Always sign with the same keystore, because Android rejects updates signed with a different one.

## Credits

- Note detection model: [Basic Pitch](https://github.com/spotify/basic-pitch) by Spotify, Apache License 2.0
- Piano samples: [Salamander Grand Piano](https://archive.org/details/SalamanderGrandPianoV3) by Alexander Holm, CC BY 3.0, trimmed and converted
- Sheet music reader: [homr](https://github.com/liebharc/homr), AGPL-3.0, through [homr-web](https://github.com/claudiamatosa/homr-web); model weights CC BY-SA 4.0
