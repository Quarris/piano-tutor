export interface Calls {
  run(model: string, shapes: string, data: string): string;
  progress(page: number, total: number): void;
  save(musicXml: string): void;
  fail(kind: string): void;
}

declare const pianoTutor: Calls;

// The version before kept the music reader's models here, 175 MB that the app now stores itself.
caches.delete('sheet-music-models');

const worker = new Worker(new URL('./worker.ts', import.meta.url), { type: 'module' });
// PDF.js sends messages of its own from the worker, without a port.
worker.onmessage = ({ data: { name, args }, ports: [reply] }) =>
  reply?.postMessage((pianoTutor[name as keyof Calls] as (...args: unknown[]) => unknown)(...args));
window.onerror = worker.onerror = () => pianoTutor.fail('');
