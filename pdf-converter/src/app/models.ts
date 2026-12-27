import type { Image } from 'homr-web/homr/image.js';
import { modelsFromSessions, type ModelName } from 'homr-web/homr/models.js';
import type { Session, Tensor } from 'homr-web/homr/onnx.js';
import type { Staff2Score } from 'homr-web/homr/transformer/staff2score.js';
import { type Branch, EncodedSymbol, INVERSE } from 'homr-web/homr/transformer/vocabulary.js';
import { ask, fromBase64, toBase64 } from './app';

const BRANCHES: Branch[] = ['rhythm', 'pitch', 'lift', 'articulation', 'slur', 'position'];

const session = (model: ModelName): Session => ({
  inputNames: [],
  outputNames: model === 'numbers' ? ['numerator', 'denominator', 'count'] : [],
  async run(feeds) {
    const given = Object.entries(feeds);
    const sizes = given.map(([name, { dims }]) => `${name}:${dims.join('x')}`).join(' ');
    const [shapes, reply] = (await ask('run', model, sizes, toBase64(...given.map(([, { data }]) => data)))).split('|');
    const { buffer } = fromBase64(reply);
    let at = 0;
    return Object.fromEntries(
      shapes.split(' ').map((shape): [string, Tensor] => {
        const [output, size] = shape.split(':');
        const dims = size.split('x').map(Number);
        const data = new Float32Array(buffer, at, dims.reduce((product, dim) => product * dim, 1));
        at += data.byteLength;
        return [output, { data, dims, type: 'float32' }];
      }),
    );
  },
  release: async () => {},
});

async function readStave({ data }: Image): Promise<EncodedSymbol[]> {
  const read = new Float64Array(fromBase64(await ask('stave', toBase64(data))).buffer);
  return Array.from({ length: read.length / (BRANCHES.length + 2) }, (_, symbol) => {
    const numbers = read.subarray(symbol * (BRANCHES.length + 2));
    const [rhythm, ...rest] = BRANCHES.map((branch, i) => INVERSE[branch].get(numbers[i])!);
    const [x, y] = numbers.slice(BRANCHES.length);
    return new EncodedSymbol(rhythm, ...(rest as [string, string, string, string, string]), [x, y]);
  });
}

export const models = {
  ...modelsFromSessions({
    segmentation: session('segmentation'),
    encoder: session('encoder'),
    decoder: session('decoder'),
    staffRelations: session('staffRelations'),
    staffPieces: session('staffPieces'),
    numbers: session('numbers'),
  }),
  staff2score: { predict: readStave } as unknown as Staff2Score,
};
