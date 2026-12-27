export interface Calls {
  tile(id: number, data: string): void;
  stave(id: number, data: string): void;
  run(id: number, model: string, shapes: string, data: string): void;
  page(number: number, total: number, tiles: number): void;
  staves(total: number): void;
  save(musicXml: string): void;
  fail(kind: string): void;
}

declare const pianoTutor: Calls;

const waiting = new Map<number, MessagePort>();
let calls = 0;

const worker = new Worker(new URL('./worker.ts', import.meta.url), { type: 'module' });
worker.onmessage = ({ data: { name, args }, ports: [reply] }) => {
  // PDF.js sends messages of its own from the worker, without a name.
  if (!name) return;
  if (reply) waiting.set(++calls, reply);
  (pianoTutor[name as keyof Calls] as (...args: unknown[]) => void)(...(reply ? [calls] : []), ...args);
};
window.onerror = worker.onerror = () => pianoTutor.fail('');

Object.assign(window, {
  answer(id: number, reply: string) {
    waiting.get(id)!.postMessage(reply);
    waiting.delete(id);
  },
});
