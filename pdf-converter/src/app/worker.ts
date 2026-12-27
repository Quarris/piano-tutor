import { ReadError } from 'homr-web/errors.js';
import { loadCv, setCvLoader } from 'homr-web/homr/cv.js';
import { lastTimeSignatures } from 'homr-web/homr/musicXmlGenerator.js';
import { processConcat } from 'homr-web/homr/relieur.js';
import { NoStaffDetectedError } from 'homr-web/homr/singleStaffs.js';
import { type Element, serialize } from 'homr-web/homr/xml.js';
import opencv from 'homr-web/opencv.js?url';
import { countPages, drawPages } from 'homr-web/pages.js';
import { tell } from './app';
import { readPage } from './page';

async function convert(): Promise<string> {
  const assets = new URL('./', location.origin).href;
  const song = await (await fetch(`${assets}song.pdf`)).blob();
  const total = await countPages([song], { assets });
  await loadCv();
  const pages: Element[] = [];
  let number = 0;
  for await (const { image } of drawPages([song], { assets })) {
    const music = await readPage(image, ++number, total, pages.length ? lastTimeSignatures(pages.at(-1)!) : null);
    if (music) pages.push(music);
  }
  if (!pages.length) throw new NoStaffDetectedError();
  return serialize(pages.length === 1 ? pages[0] : processConcat(pages)!, { declaration: true });
}

setCvLoader(async () => (await import(/* @vite-ignore */ opencv)).load());
convert().then(
  (musicXml) => tell('save', musicXml),
  (error) => {
    console.error(error);
    tell('fail', error instanceof NoStaffDetectedError ? 'no-music' : error instanceof ReadError ? error.kind : '');
  },
);
