import {MARVEL_HEROES} from '../src/characters/catalog';

const fs = require('fs');
const path = require('path');
declare const __dirname: string;

const root = path.join(__dirname, '../android/app/src/main/assets/pocketpal/characters');

// The manifest decides what a hero can do natively, so it has to agree with what the app's picker promises.
test.each(MARVEL_HEROES.map(h => [h.id, h] as const))('%s: manifest abilities match the catalog and every frame exists', (id, hero) => {
  const m = JSON.parse(fs.readFileSync(path.join(root, id, 'manifest.json'), 'utf8'));
  const caps = m.capabilities.map((c: string) => (c.startsWith('CAN_') ? c : `CAN_${c}`));
  expect([...caps].sort()).toEqual([...hero.capabilities].sort());
  for (const a of Object.values<any>(m.animations)) for (const f of a.frames) expect(fs.existsSync(path.join(root, id, f))).toBe(true);
});
