import { MODELS, type Model } from '@claudiamatosa/homr-web';

const CACHE = 'sheet-music-models';

export async function loadModel(model: Model, onBytes: (count: number) => void, signal: AbortSignal): Promise<ArrayBuffer> {
  const cache = await caches.open(CACHE).catch(() => undefined);
  const kept = await cache?.match(model.url);
  if (kept) {
    onBytes(model.bytes);
    return kept.arrayBuffer();
  }

  const response = await fetch(model.url, { signal });
  if (!response.ok || !response.body) throw new Error(`Download failed: ${response.status}`);
  const counter = new TransformStream<Uint8Array<ArrayBuffer>, Uint8Array<ArrayBuffer>>({
    transform(chunk, controller) {
      onBytes(chunk.byteLength);
      controller.enqueue(chunk);
    },
  });
  const bytes = await new Response(response.body.pipeThrough(counter)).arrayBuffer();
  await cache?.put(model.url, new Response(bytes)).catch(() => undefined);
  return bytes;
}

export async function hasModels(): Promise<boolean> {
  const cache = await caches.open(CACHE).catch(() => undefined);
  const kept = await Promise.all(MODELS.map((model) => cache?.match(model.url)));
  return kept.every(Boolean);
}

export const forgetModels = () => caches.delete(CACHE).catch(() => false);
