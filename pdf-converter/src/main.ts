import './style.css';
import { createReader, MODELS, ReadError, type ReadErrorKind, type ReadResult, type Warning } from '@claudiamatosa/homr-web';
import { forgetModels, hasModels, loadModel } from './models';

declare global {
  interface Window {
    pianoTutor?: { save(musicXml: string): void };
  }
}

const FAILURES: Record<ReadErrorKind, string> = {
  'no-music': 'No printed sheet music was found in that file.',
  unreadable: "That file can't be opened. It may be damaged, password protected, or not a PDF or picture.",
  'too-large': 'That file is too large. The limit is 200 MB and 200 pages.',
  model: "The music reader couldn't be downloaded. Check your connection and try again.",
  memory: 'The browser ran out of memory. Close other tabs, or convert fewer pages at a time.',
};
const WARNINGS: Record<Warning['kind'], string> = {
  'empty-page': 'no music was found, so it was skipped',
  'low-resolution': 'the picture is small, so expect mistakes',
  'scaled-down': 'the page is very large, so it was read at a smaller size',
};
const DOWNLOAD_SIZE = MODELS.reduce((total, model) => total + model.bytes, 0);

const app = window.pianoTutor;
const find = <T extends HTMLElement>(id: string) => document.getElementById(id) as T;
const picker = find('picker');
const files = find<HTMLInputElement>('files');
const working = find('working');
const bar = find<HTMLProgressElement>('bar');
const failure = find('error');
const result = find('result');
const title = find<HTMLInputElement>('title');
const start = find('start');

let stopping = new AbortController();
let musicXml = '';

function showProgress(text: string, share?: number) {
  find('step').textContent = text;
  if (share === undefined) bar.removeAttribute('value');
  else bar.value = share;
}

async function read(chosen: File[], signal: AbortSignal): Promise<ReadResult> {
  let downloaded = 0;
  const reader = await createReader({
    assets: new URL('./', location.href),
    providers: app ? 'wasm' : 'auto',
    loadModel: (model) =>
      loadModel(
        model,
        (count) => {
          downloaded += count;
          showProgress(`Getting ready: ${Math.round(downloaded / 1e6)} of ${Math.round(DOWNLOAD_SIZE / 1e6)} MB`, downloaded / DOWNLOAD_SIZE);
        },
        signal,
      ),
    onProgress: ({ step, done, total }) => {
      if (step === 'pages' && done < total) showProgress(`Reading page ${done + 1} of ${total}`, done / total);
    },
  });
  try {
    showProgress('Reading the music');
    return await reader.read(chosen, { signal });
  } finally {
    reader.close();
  }
}

function showResult({ musicXml: xml, pages, warnings }: ReadResult, name: string) {
  musicXml = xml;
  const score = new DOMParser().parseFromString(xml, 'text/xml');
  const bars = score.querySelectorAll('part:first-of-type > measure').length;
  find('summary').textContent = `Done: ${bars} bars from ${pages.length} ${pages.length === 1 ? 'page' : 'pages'}.`;
  find('warnings').replaceChildren(
    ...warnings.map(({ kind, page }) => {
      const item = document.createElement('li');
      item.textContent = `Page ${page}: ${WARNINGS[kind]}.`;
      return item;
    }),
  );
  title.value = name.replace(/\.[^.]+$/, '');
  result.hidden = false;
}

async function convert(chosen: File[]) {
  if (!chosen.length || files.disabled) return;
  stopping = new AbortController();
  const { signal } = stopping;
  files.disabled = true;
  result.hidden = true;
  working.hidden = false;
  failure.textContent = '';
  try {
    const song = await read(chosen, signal);
    if (app) app.save(song.musicXml);
    else showResult(song, chosen[0].name);
  } catch (error) {
    if (signal.aborted) return;
    console.error(error);
    const kind = error instanceof ReadError ? error.kind : undefined;
    if (kind === 'model') await forgetModels();
    failure.textContent = kind ? FAILURES[kind] : 'Something went wrong. Please try again.';
    start.textContent = 'Try again';
    start.hidden = !app;
  } finally {
    working.hidden = true;
    files.disabled = false;
    files.value = '';
  }
}

files.addEventListener('change', () => convert([...(files.files ?? [])]));
picker.addEventListener('dragover', (event) => {
  event.preventDefault();
  picker.classList.add('dragging');
});
picker.addEventListener('dragleave', () => picker.classList.remove('dragging'));
picker.addEventListener('drop', (event) => {
  event.preventDefault();
  picker.classList.remove('dragging');
  convert([...(event.dataTransfer?.files ?? [])]);
});
find('stop').addEventListener('click', () => stopping.abort());
find('download').addEventListener('click', () => {
  const link = document.createElement('a');
  link.href = URL.createObjectURL(new Blob([musicXml], { type: 'application/vnd.recordare.musicxml+xml' }));
  link.download = `${title.value.trim() || 'song'}.musicxml`;
  link.click();
  setTimeout(() => URL.revokeObjectURL(link.href), 60_000);
});

async function convertAppSong() {
  start.hidden = true;
  const response = await fetch('./song.pdf');
  await convert([new File([await response.blob()], 'song.pdf')]);
}

if (app) {
  document.body.classList.add('in-app');
  start.addEventListener('click', convertAppSong);
  if (await hasModels()) convertAppSong();
  else start.hidden = false;
}
