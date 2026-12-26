// Makes every texture, model, name, recipe, loot table and tag from tools/art/<part>.cjs. Never edit its output by hand.
// usage: node tools/make-assets.cjs [part]     with a part: only that one is drawn, for a quick look; names, recipes and tags are only complete without one
const fs = require('fs'), path = require('path'), kit = require('./art/kit.cjs'), only = process.argv[2], dir = path.join(__dirname, 'art');
kit.text('itemGroup.season', '9LB PaCK'); kit.text('key.category.season.main', '9LB PaCK');
const parts = fs.readdirSync(dir).filter(f => f.endsWith('.cjs') && !['kit.cjs', 'preview.cjs'].includes(f)).map(f => f.slice(0, -4));
let failed = 0;
for (const p of parts) if (!only || p === only) try { require(path.join(dir, p + '.cjs'))(kit); } catch (e) { failed++; console.error(p + ': ' + (e.stack || e)); }
if (!only) kit.finish();
console.log(`${kit.written.length} files, ${kit.recipes.length} recipes` + (only ? ` for ${only}` : ` from ${parts.length} parts`));
process.exit(failed ? 1 : 0);
