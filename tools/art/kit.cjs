// The drawing and writing tools every part uses. A part has one file, tools/art/<part>.cjs:  module.exports = kit => { kit.texture(...); kit.block(...); }
const fs = require('fs'), path = require('path'), zlib = require('zlib');
const ID = 'season', RES = path.join(__dirname, '../../src/main/resources'), A = `assets/${ID}/`, D = `data/${ID}/`;
const table = [...Array(256)].map((_, n) => { for (let k = 0; k < 8; k++) n = n & 1 ? 0xedb88320 ^ (n >>> 1) : n >>> 1; return n >>> 0; });
const crc = b => { let c = ~0 >>> 0; for (const x of b) c = table[(c ^ x) & 255] ^ (c >>> 8); return (~c) >>> 0; };
const chunk = (t, d) => { const b = Buffer.concat([Buffer.from(t), d]), o = Buffer.alloc(b.length + 8); o.writeUInt32BE(d.length); b.copy(o, 4); o.writeUInt32BE(crc(b), b.length + 4); return o; };
/** px(x, y) gives [r, g, b, a] or nothing for see-through. */
const png = (w, h, px) => { const raw = Buffer.alloc(h * (w * 4 + 1)); for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) { const c = px(x, y); if (c) c.forEach((v, i) => raw[y * (w * 4 + 1) + 1 + x * 4 + i] = Math.max(0, Math.min(255, Math.round(v)))); }
	const head = Buffer.alloc(13); head.writeUInt32BE(w); head.writeUInt32BE(h, 4); head.set([8, 6], 8);
	return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', head), chunk('IDAT', zlib.deflateSync(raw)), chunk('IEND', Buffer.alloc(0))]); };
const written = [], lang = {}, recipes = [], tags = {};
// Stops on empty numbers: that would give a purple and black block.
const put = (f, d) => { const to = path.join(RES, f); fs.mkdirSync(path.dirname(to), { recursive: true }); written.push(f); fs.writeFileSync(to, Buffer.isBuffer(d) ? d : JSON.stringify(d, (k, v) => { if (v === null || v === undefined || typeof v == 'number' && !Number.isFinite(v)) throw Error('Empty value ' + k + ' in ' + f); return v; }, 2) + '\n'); };

let seed = 7;
const rnd = () => (seed = seed * 16807 % 2147483647) / 2147483647, pick = a => a[rnd() * a.length | 0];
/** '#rrggbb' to [r, g, b, 255]. */
const hex = (h, a = 255) => { const n = parseInt(h.slice(1), 16); return [n >> 16, n >> 8 & 255, n & 255, a]; };
/** A colour some steps lighter (+) or darker (-). Use 4 to 6 tones per material. */
const tone = (h, s) => { const c = Array.isArray(h) ? h : hex(h); return c.slice(0, 3).map(v => v * (1 + s * .06) + s * 2).concat(c[3] ?? 255); };
/** A small canvas: draw(g) with g.set(x,y,color), g.get(x,y), g.rect(x,y,w,h,color or (x,y)=>color), g.disc(cx,cy,r,color), g.line(x0,y0,x1,y1,color), g.outline(color) around everything drawn. */
const canvas = (w, h, draw) => { const p = Array(w * h).fill(0), val = (c, x, y) => typeof c == 'function' ? c(x, y) : typeof c == 'string' ? hex(c) : c;
	const g = { w, h, set: (x, y, c) => { if (x >= 0 && y >= 0 && x < w && y < h) p[y * w + x] = val(c, x, y); }, get: (x, y) => x >= 0 && y >= 0 && x < w && y < h ? p[y * w + x] : 0,
		rect: (x, y, rw, rh, c) => { for (let j = 0; j < rh; j++) for (let i = 0; i < rw; i++) g.set(x + i, y + j, typeof c == 'function' ? c(i, j) : c); },
		disc: (cx, cy, r, c) => { for (let y = Math.floor(cy - r); y <= cy + r; y++) for (let x = Math.floor(cx - r); x <= cx + r; x++) if (Math.hypot(x - cx, y - cy) <= r) g.set(x, y, typeof c == 'function' ? c(x - cx, y - cy) : c); },
		line: (x0, y0, x1, y1, c) => { const n = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0), 1); for (let i = 0; i <= n; i++) g.set(Math.round(x0 + (x1 - x0) * i / n), Math.round(y0 + (y1 - y0) * i / n), c); },
		outline: c => { const add = []; for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) if (!g.get(x, y) && (g.get(x - 1, y) || g.get(x + 1, y) || g.get(x, y - 1) || g.get(x, y + 1))) add.push([x, y]); add.forEach(([x, y]) => g.set(x, y, c)); } };
	draw(g); return (x, y) => p[y * w + x]; };
const start = n => { seed = [...n].reduce((s, c) => (s * 31 + c.charCodeAt(0)) % 2147483647, 7); };
/** Every texture has its own seed, so a new one does not change the others. kind = block, item, entity/<part>, gui/<part>. */
const texture = (kind, name, w, h, draw) => { start(kind + name); put(A + `textures/${kind}/${name}.png`, png(w, h, canvas(w, h, draw))); };

// ---- materials: use these, so everything looks as if it came from one workshop ----
const WALNUT = '#7d4a29', WALNUT_DARK = '#4a2a18', BRASS = '#c39a48', CREAM = '#e6d9b8', RED = '#c8412f', INK = '#2a1a0c', IRON = '#9aa0a6', FELT = '#2f5d46', OAK = '#b88a52', SPRUCE = '#51351f';
const grain = (g, h, y, w, base) => { for (let x = 0; x < w;) { const s = base + pick([0, 0, 0, -1, -1, 1]), n = 2 + (rnd() * 5 | 0); for (let i = 0; i < n && x < w; i++, x++) g.set(x, y, tone(h, s)); } };
/** Fills the canvas with planks, walnut veneer, brass, or a plain material with a little grain. */
const boards = (g, h) => { for (let b = 0; b < g.h / 4; b++) { for (let r = 0; r < 3; r++) grain(g, h, b * 4 + r, g.w, r ? 0 : 1); grain(g, h, b * 4 + 3, g.w, -4); const x = (b * 5 + 3) % g.w; for (let r = 0; r < 3; r++) g.set(x, b * 4 + r, tone(h, -4)); } };
const veneer = (g, h = WALNUT) => { const F = [1, 0, -1, 0, 1, -2, 0, -1, 1, 0, -2, 0]; g.rect(0, 0, g.w, g.h, (x, y) => { const b = y >> 3, a = x * Math.PI / 8, v = y + 1.3 * Math.sin(a + b * 2) + .7 * Math.sin(2 * a + b); return tone(h, y % 8 == 7 ? -4 : F[((Math.floor(v * 1.2) % 12) + 12) % 12] + (y % 8 == 0 ? 1 : 0) - (rnd() < .12 ? 1 : 0)); }); };
const plain = (g, h, rough = .3) => g.rect(0, 0, g.w, g.h, () => tone(h, rnd() < rough ? pick([-1, 1]) : 0));
const metal = (g, h = BRASS) => g.rect(0, 0, g.w, g.h, (x, y) => tone(h, Math.round(2 * Math.sin((x + y) * .45)) + (y == 0 || x == 0 ? 2 : y == g.h - 1 || x == g.w - 1 ? -3 : 0) + (rnd() < .1 ? -1 : 0)));
/** An app icon for the phone, 32x32: a rounded tile in this colour with light from above; draw the picture on it. */
const appIcon = (name, colour, draw) => texture('gui/app', name, 32, 32, g => { g.rect(0, 0, 32, 32, (x, y) => { const e = Math.min(x, 31 - x), f = Math.min(y, 31 - y); if (e + f < 4 || (e == 0 || f == 0) && e + f < 6) return 0; return tone(colour, (y < 2 ? 4 : 3 - y / 6) + (y > 29 ? -4 : 0) - (e == 0 ? 2 : 0)); }); draw(g); });

// ---- files ----
const text = (key, s) => { if (lang[key] && lang[key] !== s) throw Error('Two texts for ' + key); lang[key] = s; };
const itemModel = m => ({ model: { type: 'minecraft:model', model: m.includes(':') ? m : `${ID}:${m}` } });
/** recipe = { pattern: ['PP','PP'], key: { P: '#minecraft:planks' }, count: 1 } or { ingredients: [...], count }. Everything a player can make needs one; it is in the recipe book from the start. */
const recipe = (name, r) => { const { count = 1, ...rest } = r; put(D + `recipe/${name}.json`, { type: rest.pattern ? 'minecraft:crafting_shaped' : 'minecraft:crafting_shapeless', category: 'misc', ...rest, result: { id: `${ID}:${name}`, count } }); recipes.push(`${ID}:${name}`); };
/**
 * A block with everything it needs.
 * model: a block model ({ parent, textures, elements }) or null if models are written with put(). states: blockstate file, default one model; 'facing' = four turned variants of one that looks north.
 * drops: false for blocks that keep their contents in code. tool: 'axe' or 'pickaxe'. item: another item model than the block.
 */
const block = (name, title, { model, states, recipe: r, drops = true, tool = 'axe', item }) => {
	if (model) put(A + `models/block/${name}.json`, model);
	const turned = { north: 0, east: 90, south: 180, west: 270 };
	put(A + `blockstates/${name}.json`, states === 'facing' ? { variants: Object.fromEntries(Object.entries(turned).map(([f, y]) => [`facing=${f}`, { model: `${ID}:block/${name}`, ...(y ? { y } : {}) }])) } : states || { variants: { '': { model: `${ID}:block/${name}` } } });
	put(A + `items/${name}.json`, item || itemModel(`block/${name}`));
	if (drops) put(D + `loot_table/blocks/${name}.json`, { type: 'minecraft:block', pools: [{ rolls: 1, entries: [{ type: 'minecraft:item', name: `${ID}:${name}` }], conditions: [{ condition: 'minecraft:survives_explosion' }] }] });
	if (tool) tag(`minecraft`, `block/mineable/${tool}`, `${ID}:${name}`);
	text(`block.${ID}.${name}`, title);
	if (r) recipe(name, r);
};
/** An item with a flat picture (textures/item/<name>.png, draw it first), or with a model of its own. */
const item = (name, title, { model, recipe: r, handheld = false } = {}) => {
	put(A + `models/item/${name}.json`, model || { parent: handheld ? 'minecraft:item/handheld' : 'minecraft:item/generated', textures: { layer0: `${ID}:item/${name}` } });
	put(A + `items/${name}.json`, itemModel(`item/${name}`));
	text(`item.${ID}.${name}`, title);
	if (r) recipe(name, r);
};
const tag = (space, name, id) => (tags[`data/${space}/tags/${name}.json`] ??= new Set()).add(id);
const finish = () => { put(A + 'lang/en_us.json', lang); for (const [f, ids] of Object.entries(tags)) put(f, { replace: false, values: [...ids] }); put(D + 'advancement/recipes/all.json', { criteria: { joined: { trigger: 'minecraft:tick' } }, rewards: { recipes } }); };
module.exports = { ID, RES, A, D, put, png, rnd, pick, hex, tone, canvas, texture, WALNUT, WALNUT_DARK, BRASS, CREAM, RED, INK, IRON, FELT, OAK, SPRUCE, grain, boards, veneer, plain, metal, appIcon, text, itemModel, recipe, block, item, tag, finish, written, recipes };
