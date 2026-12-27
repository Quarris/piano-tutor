import { ReadError } from 'homr-web/errors.js';
import { loadCv, setCvLoader } from 'homr-web/homr/cv.js';
import { MODEL_NAMES, modelsFromSessions, type ModelName } from 'homr-web/homr/models.js';
import type { Session, Tensor } from 'homr-web/homr/onnx.js';
import { NoStaffDetectedError, runHomr } from 'homr-web/homr/processImage.js';
import { serialize } from 'homr-web/homr/xml.js';
import opencv from 'homr-web/opencv.js?url';
import { countPages, drawPages } from 'homr-web/pages.js';
import type { Calls } from './main';
import { pack, unpack } from './tensors';

function call<K extends keyof Calls>(name: K, ...args: Parameters<Calls[K]>): Promise<ReturnType<Calls[K]>> {
  return new Promise((resolve) => {
    const { port1, port2 } = new MessageChannel();
    port1.onmessage = ({ data }) => resolve(data);
    postMessage({ name, args }, { transfer: [port2] });
  });
}

const session = (model: ModelName): Session => ({
  inputNames: [],
  outputNames: model === 'numbers' ? ['numerator', 'denominator', 'count'] : [],
  run: async (feeds) => unpack(await ask(model, feeds), feeds),
  release: async () => {},
});

// Much of a page is plain white, and the answer for that is always the same.
let white: Promise<string> | undefined;

function ask(model: ModelName, feeds: Record<string, Tensor>): Promise<string> {
  const run = () => call('run', model, ...pack(feeds));
  const isWhite = model === 'segmentation' && (feeds.input.data as Float32Array).every((value) => value === 255);
  return isWhite ? (white ??= run()) : run();
}

async function convert(): Promise<string> {
  const assets = new URL('./', location.origin).href;
  const song = await (await fetch(`${assets}song.pdf`)).blob();
  const total = await countPages([song], { assets });
  const models = modelsFromSessions(Object.fromEntries(MODEL_NAMES.map((name) => [name, session(name)])) as Record<ModelName, Session>);
  async function* images() {
    let page = 0;
    for await (const { image } of drawPages([song], { assets })) {
      await call('progress', ++page, total);
      yield image;
    }
  }
  await loadCv();
  return serialize(await runHomr(images(), models), { declaration: true });
}

setCvLoader(async () => (await import(/* @vite-ignore */ opencv)).load());
convert().then(
  (musicXml) => call('save', musicXml),
  (error) => {
    console.error(error);
    return call('fail', error instanceof NoStaffDetectedError ? 'no-music' : error instanceof ReadError ? error.kind : '');
  },
);
