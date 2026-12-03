#!/usr/bin/env node
/* Usage: node scripts/set-app-icon.js [cat|panda|spiderman|bunny|dragon|penguin]
 * Copies the pre-rendered launcher icon set from branding/icons/<name>/ into the Android resources and writes the adaptive-icon XML.
 * Preview images: branding/icons/<name>/preview.png. Rebuild the app afterwards. */
const fs = require('fs');
const path = require('path');

const BACKGROUND = {cat: '#6DB6F0', panda: '#6FCB9A', spiderman: '#EE7C77', bunny: '#FF9EC4', dragon: '#7BD8A8', penguin: '#8FA8F0'};
const name = process.argv[2] || 'cat';
if (!BACKGROUND[name]) { console.error(`Unknown icon '${name}'. Choose: ${Object.keys(BACKGROUND).join(', ')}`); process.exit(1); }

const root = path.resolve(__dirname, '..');
const src = path.join(root, 'branding/icons', name);
const res = path.join(root, 'android/app/src/main/res');
for (const d of fs.readdirSync(src).filter(f => f.startsWith('mipmap-'))) {
  fs.mkdirSync(path.join(res, d), {recursive: true});
  for (const f of fs.readdirSync(path.join(src, d))) fs.copyFileSync(path.join(src, d, f), path.join(res, d, f));
}
fs.writeFileSync(path.join(res, 'values/ic_launcher_background.xml'), `<?xml version="1.0" encoding="utf-8"?>\n<resources>\n    <color name="ic_launcher_background">${BACKGROUND[name]}</color>\n</resources>\n`);
fs.mkdirSync(path.join(res, 'mipmap-anydpi-v26'), {recursive: true});
const adaptive = `<?xml version="1.0" encoding="utf-8"?>\n<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n    <background android:drawable="@color/ic_launcher_background" />\n    <foreground android:drawable="@mipmap/ic_launcher_foreground" />\n</adaptive-icon>\n`;
fs.writeFileSync(path.join(res, 'mipmap-anydpi-v26/ic_launcher.xml'), adaptive);
fs.writeFileSync(path.join(res, 'mipmap-anydpi-v26/ic_launcher_round.xml'), adaptive);
console.log(`App icon set to '${name}'. Rebuild the app to see it.`);
