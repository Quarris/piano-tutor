import type { Calls } from './main';

type Rest<T> = T extends (id: number, ...args: infer Args) => void ? Args : never;

export function tell<K extends 'page' | 'staves' | 'save' | 'fail'>(name: K, ...args: Parameters<Calls[K]>): void {
  postMessage({ name, args });
}

export function ask<K extends 'tile' | 'stave' | 'run'>(name: K, ...args: Rest<Calls[K]>): Promise<string> {
  return new Promise((resolve) => {
    const { port1, port2 } = new MessageChannel();
    port1.onmessage = ({ data }) => resolve(data);
    postMessage({ name, args }, { transfer: [port2] });
  });
}

// Building the text in JavaScript instead takes about six times as long.
declare const FileReaderSync: new () => { readAsDataURL(blob: Blob): string };
export const toBase64 = (...data: ArrayBufferView[]) => new FileReaderSync().readAsDataURL(new Blob(data as BlobPart[])).split(',')[1];

export function fromBase64(base64: string): Uint8Array<ArrayBuffer> {
  const text = atob(base64);
  const bytes = new Uint8Array(text.length);
  for (let i = 0; i < text.length; i++) bytes[i] = text.charCodeAt(i);
  return bytes;
}
