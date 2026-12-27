import type { Tensor } from 'homr-web/homr/onnx.js';

// The app keeps the decoder's memory on its own side, so only its empty start is ever sent.
const isKept = (name: string, { dims }: Tensor) => name.startsWith('cache_in') && dims[2] > 0;

// Building the text in JavaScript instead takes about six times as long.
declare const FileReaderSync: new () => { readAsDataURL(blob: Blob): string };
const toBase64 = (bytes: Uint8Array<ArrayBuffer>) => new FileReaderSync().readAsDataURL(new Blob([bytes])).split(',')[1];

function fromBase64(base64: string): ArrayBuffer {
  const text = atob(base64);
  const bytes = new Uint8Array(text.length);
  for (let i = 0; i < text.length; i++) bytes[i] = text.charCodeAt(i);
  return bytes.buffer;
}

export function pack(feeds: Record<string, Tensor>): [shapes: string, data: string] {
  const sent = Object.entries(feeds).filter(([name, tensor]) => !isKept(name, tensor));
  const bytes = new Uint8Array(sent.reduce((size, [, { data }]) => size + data.byteLength, 0));
  let at = 0;
  for (const [, { data }] of sent) {
    bytes.set(new Uint8Array(data.buffer, data.byteOffset, data.byteLength), at);
    at += data.byteLength;
  }
  return [sent.map(([name, { dims }]) => `${name}:${dims.join('x')}`).join(' '), toBase64(bytes)];
}

export function unpack(reply: string, feeds: Record<string, Tensor>): Record<string, Tensor> {
  const [shapes, base64] = reply.split('|');
  const buffer = fromBase64(base64);
  const outputs: Record<string, Tensor> = {};
  let at = 0;
  for (const shape of shapes.split(' ')) {
    const [name, size] = shape.split(':');
    const dims = size.split('x').map(Number);
    const length = dims.reduce((product, dim) => product * dim, 1);
    outputs[name] = { data: new Float32Array(buffer, at, length), dims, type: 'float32' };
    at += length * 4;
  }
  for (const name of Object.keys(feeds).filter((feed) => feed.startsWith('cache_in')))
    outputs[name.replace('in', 'out')] = { data: new Float32Array(0), dims: [1, 1, 1], type: 'float32' };
  return outputs;
}
