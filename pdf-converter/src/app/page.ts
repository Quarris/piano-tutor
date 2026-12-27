import { autocropWithOffset } from 'homr-web/homr/autocrop.js';
import { applyClahe } from 'homr-web/homr/colorAdjust.js';
import type { Image } from 'homr-web/homr/image.js';
import { InputPredictions, type MultiStaff } from 'homr-web/homr/model.js';
import { generateXml, type TimeSignature } from 'homr-web/homr/musicXmlGenerator.js';
import { filterPredictions } from 'homr-web/homr/noiseFiltering.js';
import { resizeImage } from 'homr-web/homr/resize.js';
import { detectSingleStaffs, NoStaffDetectedError } from 'homr-web/homr/singleStaffs.js';
import { makeLinesStronger } from 'homr-web/homr/staffDetection.js';
import { assembleVoices, parseStaffImage, readingOrder } from 'homr-web/homr/staffParsing.js';
import { StaffRegions } from 'homr-web/homr/staffRegions.js';
import { groupStaffs, joinPiecesWithModel, pageInputs } from 'homr-web/homr/staffRelations.js';
import { layoutOf, repairSystems } from 'homr-web/homr/systemRepair.js';
import type { EncodedSymbol } from 'homr-web/homr/transformer/vocabulary.js';
import type { Element } from 'homr-web/homr/xml.js';
import { ask, fromBase64, tell, toBase64 } from './app';
import { models } from './models';

const TILE = 320;

// These are the steps of homr's own readPage, but with the slow ones side by side, and with progress.
export async function readPage(drawn: Image, number: number, total: number, times: (TimeSignature | null)[] | null): Promise<Element | null> {
  const image = resizeImage(autocropWithOffset(drawn).image);
  const page = applyClahe(image);
  const predictions = filterPredictions(await classify(image, page, (tiles) => tell('page', number, total, tiles)));
  predictions.staff = makeLinesStronger(predictions.staff, [1, 2]);
  try {
    const staffs = await joinPiecesWithModel(predictions, detectSingleStaffs(predictions).staffs, models.staffPieces);
    const [pairs, crops] = pageInputs(predictions, staffs);
    const systems = repairSystems(groupStaffs(staffs, pairs, await models.staffRelations.predict(crops)));
    return generateXml({}, await readStaves(systems, predictions.preprocessed), '', times);
  } catch (error) {
    if (error instanceof NoStaffDetectedError) return null;
    throw error;
  }
}

async function classify(image: Image, page: Image, onTiles: (count: number) => void): Promise<InputPredictions> {
  const { width, height } = page;
  const starts = (length: number) => Array.from({ length: Math.ceil(length / TILE) }, (_, i) => Math.min(i * TILE, length - TILE));
  const tiles = starts(height).flatMap((top) => starts(width).map((left) => cut(page, left, top)));
  const isWhite = ({ pixels }: Tile) => pixels.every((pixel) => pixel === 255);
  onTiles(tiles.filter((tile) => !isWhite(tile)).length + 1);

  // Much of a page is plain white, and the answer for that is always the same.
  const white = kindsIn(new Uint8Array(TILE * TILE).fill(255));
  const sums = new Uint8Array(width * height);
  const counts = new Uint8Array(width * height);
  await Promise.all(
    tiles.map(async (tile) => {
      const kinds = await (isWhite(tile) ? white : kindsIn(tile.pixels));
      for (const { at, from } of tile.rows)
        for (let x = 0; x < TILE; x++) {
          sums[from + x] += kinds[at + x];
          counts[from + x]++;
        }
    }),
  );

  const masks = Array.from({ length: 6 }, (): Image => ({ width, height, channels: 1, data: new Uint8Array(width * height) }));
  for (let i = 0; i < sums.length; i++) masks[Math.trunc(sums[i] / counts[i])].data[i] = 1;
  const [, stemsRests, notehead, clefsKeys, staff, symbols] = masks;
  return new InputPredictions(image, page, notehead, symbols, staff, clefsKeys, stemsRests);
}

interface Tile {
  pixels: Uint8Array;
  /** Where each row starts in the tile and on the page. */
  rows: { at: number; from: number }[];
}

function cut({ width, height, data }: Image, left: number, top: number): Tile {
  const pixels = new Uint8Array(TILE * TILE).fill(255);
  const first = Math.max(top, 0);
  const rows = Array.from({ length: Math.min(top + TILE, height) - first }, (_, row) => ({ at: row * TILE, from: (first + row) * width + left }));
  for (const { at, from } of rows) pixels.set(data.subarray(from, from + TILE), at);
  return { pixels, rows };
}

const kindsIn = async (pixels: Uint8Array) => fromBase64(await ask('tile', toBase64(pixels)));

async function readStaves(systems: MultiStaff[], page: Image): Promise<EncodedSymbol[][]> {
  const { staffs, parts, order } = readingOrder(systems);
  tell('staves', order.length);
  const voices = Math.max(...staffs.map((system) => system.staffs.length));
  const layout = layoutOf(staffs.find((system) => system.staffs.length === voices)!);
  const regions = new StaffRegions(staffs);
  const read = await Promise.all(
    order.map(async ({ staffIndex, voice, staff }): Promise<[string, EncodedSymbol[]]> => [
      `${staffIndex},${voice}`,
      await parseStaffImage(staff, page, regions, models),
    ]),
  );
  return assembleVoices(new Map(read.filter(([, symbols]) => symbols.length)), parts, layout, voices);
}
