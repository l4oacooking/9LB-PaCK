// The bank: a walnut counter with a brass wicket, a green banker's lamp, coins, a bell and a ledger, and the pictures of its menus.
module.exports = k => {
	const { tone, hex, rnd, pick, WALNUT, WALNUT_DARK, BRASS, CREAM } = k, W = '#8a5230', D = '#5c3520', GOLD = '#e0b04a', GREEN = '#2c6b4a', T = n => `${k.ID}:block/${n}`;
	/** Walnut with the grain running up (or across), fine enough for 32x32. */
	const wood = (g, x0, y0, w, h, c, up, base = 0) => { for (let a = 0; a < (up ? w : h); a++) { let s = pick([0, 0, 1, -1]); for (let b = 0; b < (up ? h : w); b++) { if (rnd() < .16) s = pick([0, 0, 1, -1, -2]); up ? g.set(x0 + a, y0 + b, tone(c, base + s)) : g.set(x0 + b, y0 + a, tone(c, base + s)); } } };
	/** A frame with light from the upper left: raised (up = 1) or sunk (-1). */
	const bevel = (g, x, y, w, h, up, c, s = 3) => { for (let i = 0; i < w; i++) { g.set(x + i, y, tone(c, up * s)); g.set(x + i, y + h - 1, tone(c, -up * s - 1)); } for (let j = 1; j < h - 1; j++) { g.set(x, y + j, tone(c, up * (s - 1))); g.set(x + w - 1, y + j, tone(c, -up * s)); } };
	const field = (g, x, y, w, h) => { bevel(g, x, y, w, h, -1, D, 4); wood(g, x + 1, y + 1, w - 2, h - 2, W, true, -2); bevel(g, x + 2, y + 2, w - 4, h - 4, 1, W, 4); wood(g, x + 3, y + 3, w - 6, h - 6, W, true, 1); };
	const DOLLAR = ['..#..', '.####', '#.#..', '.###.', '..#.#', '####.', '..#..'];
	const sign = (g, x, y, c, s = DOLLAR) => s.forEach((r, j) => [...r].forEach((p, i) => p === '#' && g.set(x + i, y + j, c)));

	// ---- the counter ----
	k.texture('block', 'bank_front', 32, 32, g => {
		wood(g, 0, 0, 32, 32, W, false, -1);
		g.rect(0, 5, 32, 1, () => tone(D, -3)); g.rect(0, 6, 32, 1, () => tone(W, 3)); g.rect(0, 26, 32, 1, () => tone(D, -2)); g.rect(0, 27, 32, 1, () => tone(D, 0));
		field(g, 2, 8, 11, 17); field(g, 19, 8, 11, 17);
		// The post in the middle with a brass coin on it.
		wood(g, 14, 7, 4, 19, D, true, 1); g.rect(14, 7, 1, 19, () => tone(D, 4)); g.rect(17, 7, 1, 19, () => tone(D, -3));
		g.disc(15.5, 16, 5.3, () => tone(D, -5)); g.disc(15.5, 15.5, 5, (x, y) => { const d = Math.hypot(x, y), lit = Math.round(-(x + y) * .5); return tone(BRASS, d > 4.2 ? lit * 1.6 + 1 : d > 3.4 ? lit - 4 : lit + 2); });
		sign(g, 14, 12, tone(BRASS, -9), ['.##.', '####', '#...', '####', '...#', '####', '.##.']);
	});
	k.texture('block', 'bank_side', 32, 32, g => { wood(g, 0, 0, 32, 32, W, false, -2); g.rect(0, 5, 32, 1, () => tone(D, -3)); g.rect(0, 6, 32, 1, () => tone(W, 2)); g.rect(0, 26, 32, 2, (x, y) => tone(D, y ? 0 : -2)); field(g, 8, 8, 19, 17); });
	k.texture('block', 'bank_back', 32, 32, g => {
		wood(g, 0, 0, 32, 32, D, false, 0);
		for (const [x, y, w, h] of [[2, 7, 13, 6], [17, 7, 13, 6], [2, 14, 13, 12]]) { bevel(g, x, y, w, h, 1, W, 4); wood(g, x + 1, y + 1, w - 2, h - 2, W, false, 0); g.rect(x, y + h, w, 1, () => tone(D, -5)); }
		// An open shelf with ledgers and rolls of coins.
		g.rect(17, 14, 13, 12, (x, y) => tone('#24150c', y < 2 ? -3 : x < 1 ? -2 : 0)); g.rect(17, 25, 13, 1, () => tone(W, 1));
		[['#8a3a2c', 2, 8], ['#2f5d7a', 2, 9], ['#3f6b3a', 3, 7], ['#a8863c', 2, 9]].reduce((x, [c, w, h]) => { g.rect(x, 25 - h, w, h, (i, j) => tone(c, i ? -1 : 2)); g.set(x, 25 - h + 2, tone(GOLD, 1)); if (w > 1) g.set(x + 1, 25 - h + 2, tone(GOLD, -1)); return x + w; }, 18);
	});
	k.texture('block', 'bank_top', 32, 32, g => {
		wood(g, 0, 0, 32, 32, W, false, 1);
		g.rect(0, 0, 32, 1, () => tone(W, 5)); g.rect(0, 31, 32, 1, () => tone(W, -3));
		// Green leather with a gold line, closed by brass strips at the front and the back only, so counters side by side are one long desk.
		g.rect(0, 5, 32, 22, (x, y) => tone(GREEN, (rnd() < .2 ? pick([1, -1, 1]) : 0) + (y < 2 ? -2 : 0) + (y > 19 ? 1 : 0)));
		for (const y of [4, 27]) g.rect(0, y, 32, 1, x => tone(BRASS, 1 + Math.round(1.6 * Math.sin(x * .7 + y))));
		for (const y of [7, 24]) g.rect(0, y, 32, 1, x => tone(GOLD, x % 4 === 3 ? -7 : -3));
		for (let x = 2; x < 32; x += 4) for (const y of [4, 27]) g.set(x, y, tone(BRASS, 6));
	});
	k.texture('block', 'bank_wood', 32, 32, g => { wood(g, 0, 0, 32, 32, W, false, 0); for (let y = 7; y < 32; y += 8) g.rect(0, y, 32, 1, () => tone(D, -1)); });
	k.texture('block', 'bank_wood_dark', 32, 32, g => { wood(g, 0, 0, 32, 32, D, false, -1); for (let y = 7; y < 32; y += 8) g.rect(0, y, 32, 1, () => tone(D, -5)); });
	k.texture('block', 'bank_post', 32, 32, g => { wood(g, 0, 0, 32, 32, D, true, 1); for (let x = 0; x < 32; x += 4) { g.rect(x, 0, 1, 32, () => tone(W, 3)); g.rect(x + 3, 0, 1, 32, () => tone(D, -4)); } });
	k.texture('block', 'bank_brass', 16, 16, g => { g.rect(0, 0, 16, 16, (x, y) => tone(BRASS, Math.round(2.4 * Math.sin(x * 1.57 + .4)) + (rnd() < .12 ? 1 : 0) - (rnd() < .06 ? 2 : 0) + (y < 1 ? 2 : 0))); });
	k.texture('block', 'bank_plate', 32, 32, g => {
		g.rect(0, 0, 32, 32, (x, y) => tone(BRASS, Math.round(2 * Math.sin((x + y) * .5))));
		// "BANK" as it is cut into the plate, in the strip the model shows.
		g.rect(0, 12, 32, 8, (x, y) => tone(BRASS, y === 0 ? 5 : y === 7 ? -5 : x === 0 ? 3 : x === 31 ? -4 : 1 + Math.round(1.2 * Math.sin(x * .4 + y))));
		[['###.', '#..#', '###.', '#..#', '###.'], ['.##.', '#..#', '####', '#..#', '#..#'], ['#..#', '##.#', '#.##', '#..#', '#..#'], ['#..#', '#.#.', '##..', '#.#.', '#..#']].forEach((s, i) => sign(g, 6 + i * 5 + (i > 0 ? 1 : 0) - 1, 13, tone('#4a3512', 0), s));
		for (const x of [2, 29]) { g.set(x, 15, tone(BRASS, 7)); g.set(x, 16, tone(BRASS, -6)); }
	});
	k.texture('block', 'bank_glass', 16, 16, g => { g.rect(0, 0, 16, 16, (x, y) => tone('#2f9a63', Math.round(4 - y * .9) + (x % 5 === 1 ? 3 : 0) + (y > 12 ? 7 : 0))); });
	k.texture('block', 'bank_glow', 16, 16, g => g.rect(0, 0, 16, 16, (x, y) => tone('#ffe9a8', Math.round(2 - Math.hypot(x - 7.5, y - 7.5) * .7))));
	k.texture('block', 'bank_coins', 16, 16, g => { g.rect(0, 0, 16, 16, (x, y) => tone(GOLD, (y % 2 ? -4 : 2) + (x % 4 === 0 ? 2 : x % 4 === 3 ? -2 : 0))); });
	k.texture('block', 'bank_coin_top', 16, 16, g => { g.rect(0, 0, 16, 16, () => tone(GOLD, 1)); g.disc(7.5, 7.5, 7.6, (x, y) => tone(GOLD, Math.hypot(x, y) > 6 ? 4 : Math.hypot(x, y) > 5 ? -4 : 1)); sign(g, 5, 4, tone(GOLD, -6)); });
	k.texture('block', 'bank_ledger', 16, 16, g => { g.rect(0, 0, 16, 16, (x, y) => tone('#7a2f28', (rnd() < .2 ? -1 : 0) + (x === 0 || y === 0 ? 2 : x === 15 || y === 15 ? -3 : 0))); g.rect(2, 2, 12, 12, (x, y) => (x === 0 || y === 0 || x === 11 || y === 11) ? tone(GOLD, -2) : tone('#7a2f28', 0)); g.rect(5, 6, 6, 3, () => tone(CREAM, 0)); g.rect(6, 7, 4, 1, () => tone('#5a4632', 0)); });
	k.texture('block', 'bank_pages', 16, 16, g => g.rect(0, 0, 16, 16, (x, y) => tone(CREAM, y % 2 ? -3 : 1 - (rnd() < .2 ? 1 : 0))));

	const DIRS = ['north', 'south', 'east', 'west', 'up', 'down'];
	/** A box; tex = one texture for all sides or { north, side, up... }. */
	const box = (from, to, tex, extra = {}) => { const { uv = {}, skip = [], ...more } = extra; return { from, to, faces: Object.fromEntries(DIRS.filter(d => !skip.includes(d)).map(d => { const t = typeof tex === 'string' ? tex : tex[d] || tex.side; return [d, { texture: '#' + t, ...(uv[d] ? { uv: uv[d] } : {}) }]; })), ...more }; };
	const lower = [
		box([0, 0, 3.5], [16, 2, 14], 'wood_dark'),
		box([0, 2, 3], [16, 13, 15], { north: 'front', south: 'back', side: 'side', up: 'wood', down: 'wood_dark' }),
		box([0, 13, 1.5], [16, 14, 15.5], 'wood_dark'),
		box([0, 14, 0], [16, 16, 16], { up: 'top', side: 'wood', down: 'wood_dark' }),
		box([0, 14.6, -.15], [16, 15.4, 0], 'brass', { skip: ['south'] }),
		// The foot rail and what holds it.
		box([0, 3, .7], [16, 3.9, 1.6], 'brass'), box([2.5, 3.1, 1.6], [3.3, 3.8, 3], 'brass'), box([12.7, 3.1, 1.6], [13.5, 3.8, 3], 'brass'),
		// Knobs of the drawers.
		...[[4, 11], [11.5, 11], [4, 6.2]].map(([x, y]) => box([16 - x - .5 - .2, y, 15], [16 - x + .3, y + .8, 15.6], 'brass'))
	];
	const bar = (x, y0 = 1.5, y1 = 12.5) => box([x - .3, y0, 7.7], [x + .3, y1, 8.3], 'brass');
	const upper = [
		box([0, 0, 6.5], [4.4, 1.5, 9.5], 'wood'), box([11.6, 0, 6.5], [16, 1.5, 9.5], 'wood'),
		box([0, 1.5, 6.7], [1.6, 12.5, 9.3], 'post'), box([14.4, 1.5, 6.7], [16, 12.5, 9.3], 'post'),
		box([-.01, 1.5, 6.4], [1.9, 2.4, 9.6], 'brass'), box([14.1, 1.5, 6.4], [16.01, 2.4, 9.6], 'brass'), box([-.01, 11.5, 6.4], [1.9, 12.5, 9.6], 'brass'), box([14.1, 11.5, 6.4], [16.01, 12.5, 9.6], 'brass'),
		// The opening for hands and money, with an arch of brass above it.
		box([4, 0, 7.5], [4.7, 5.2, 8.5], 'brass'), box([11.3, 0, 7.5], [12, 5.2, 8.5], 'brass'), box([4.4, 5.2, 7.5], [11.6, 5.9, 8.5], 'brass'), box([5.2, 5.9, 7.6], [10.8, 6.4, 8.4], 'brass'),
		bar(2.9), bar(4.35, 5.2), bar(5.8, 6.4), bar(7.27, 6.4), bar(8.73, 6.4), bar(10.2, 6.4), bar(11.65, 5.2), bar(13.1),
		box([1.6, 9.2, 7.55], [14.4, 9.8, 8.45], 'brass'),
		box([0, 12.5, 6], [16, 13.3, 10], 'wood_dark'), box([0, 13.3, 5.4], [16, 15.2, 10.6], 'wood'), box([0, 15.2, 5], [16, 16, 11], 'wood_dark'), box([0, 15.4, 4.85], [16, 15.8, 5], 'brass', { skip: ['south'] }), box([0, 15.4, 11], [16, 15.8, 11.15], 'brass', { skip: ['north'] }),
		box([4, 13.1, 5], [12, 15.1, 5.4], { side: 'brass', north: 'plate' }, { uv: { north: [0, 6, 16, 10] } }),
		// The lamp on the banker's side: its light shines through the bars.
		box([10.6, 0, 11.4], [14, .6, 14], 'brass'), box([12, .6, 12.4], [12.6, 5.2, 13], 'brass'), box([9.6, 5, 11.4], [15, 7, 14], { side: 'glass', down: 'glow' }, { light_emission: 13 }), box([10.6, 7, 12], [14, 7.6, 13.4], 'glass', { light_emission: 10 }), box([12, 7.6, 12.4], [12.6, 8.1, 13], 'brass'),
		box([10.2, 4.7, 11.8], [14.4, 5, 13.6], 'glow', { light_emission: 15 }),
		// Two stacks of coins and a bell for the customer, the ledger for the banker.
		box([1, 0, 2.2], [2.7, 2, 3.9], { side: 'coins', up: 'coin_top' }, { uv: { up: [0, 0, 16, 16], down: [0, 0, 16, 16] } }), box([2.9, 0, 3.4], [4.6, 1.1, 5.1], { side: 'coins', up: 'coin_top' }, { uv: { up: [0, 0, 16, 16], down: [0, 0, 16, 16] } }), box([3, 0, 1.3], [4.7, .3, 3], { side: 'coins', up: 'coin_top' }, { uv: { up: [0, 0, 16, 16], down: [0, 0, 16, 16] } }),
		box([11.6, 0, 2], [14.4, .4, 4.8], 'wood_dark'), box([12, .4, 2.4], [14, 1.3, 4.4], 'brass'), box([12.4, 1.3, 2.8], [13.6, 1.8, 4], 'brass'), box([12.8, 1.8, 3.2], [13.2, 2.2, 3.6], 'brass'),
		box([2, 0, 11], [7.5, .25, 15], 'ledger', { uv: { down: [0, 0, 16, 16] } }), box([2.1, .25, 11.1], [7.3, .85, 14.9], 'pages'), box([2, .85, 11], [7.5, 1.1, 15], 'ledger', { uv: { up: [0, 0, 16, 16] } })
	];
	const KEYS = { front: 'front', side: 'side', back: 'back', top: 'top', wood: 'wood', wood_dark: 'wood_dark', post: 'post', brass: 'brass', plate: 'plate', glass: 'glass', glow: 'glow', coins: 'coins', coin_top: 'coin_top', ledger: 'ledger', pages: 'pages' };
	const model = els => { const used = new Set(els.flatMap(e => Object.values(e.faces).map(f => f.texture.slice(1)))); return { parent: 'minecraft:block/block', textures: { particle: T('bank_wood'), ...Object.fromEntries([...used].map(u => [u, T('bank_' + KEYS[u])])) }, elements: els }; };
	k.put(k.A + 'models/block/bank_counter_upper.json', model(upper));
	const turn = { north: 0, east: 90, south: 180, west: 270 };
	k.block('bank_counter', 'Bank Counter', {
		model: model(lower), drops: false, item: k.itemModel('item/bank_counter'),
		states: { variants: Object.fromEntries(Object.entries(turn).flatMap(([f, y]) => [['lower', 'bank_counter'], ['upper', 'bank_counter_upper']].map(([h, m]) => [`facing=${f},half=${h}`, { model: T(m), ...(y ? { y } : {}) }]))) },
		recipe: { pattern: ['CCC', 'PPP', 'PPP'], key: { P: '#minecraft:planks', C: ['minecraft:copper_ingot', 'minecraft:cobblestone', 'minecraft:cobbled_deepslate', 'minecraft:blackstone', 'minecraft:stone'] } }
	});
	// Only the lower half drops it, like a door.
	k.put(k.D + 'loot_table/blocks/bank_counter.json', { type: 'minecraft:block', pools: [{ rolls: 1, conditions: [{ condition: 'minecraft:survives_explosion' }], entries: [{ type: 'minecraft:item', name: `${k.ID}:bank_counter`, conditions: [{ condition: 'minecraft:block_state_property', block: `${k.ID}:bank_counter`, properties: { half: 'lower' } }] }] }] });
	// In the hand and in menus: both halves in one, in the middle.
	const move = (els, by) => els.map(e => ({ ...e, from: [e.from[0], e.from[1] + by, e.from[2]], to: [e.to[0], e.to[1] + by, e.to[2]], faces: Object.fromEntries(Object.entries(e.faces).map(([d, f]) => [d, f.uv ? f : { ...f, uv: autoUv(d, e.from, e.to) }])) }));
	const autoUv = (d, a, b) => ({ up: [a[0], a[2], b[0], b[2]], down: [a[0], 16 - b[2], b[0], 16 - a[2]], north: [16 - b[0], 16 - b[1], 16 - a[0], 16 - a[1]], south: [a[0], 16 - b[1], b[0], 16 - a[1]], west: [a[2], 16 - b[1], b[2], 16 - a[1]], east: [16 - b[2], 16 - b[1], 16 - a[2], 16 - a[1]] })[d].map(v => Math.max(0, Math.min(16, v)));
	k.put(k.A + 'models/item/bank_counter.json', { ...model([...move(lower, -8), ...move(upper, 8)]), display: {
		gui: { rotation: [24, 215, 0], translation: [0, .1, 0], scale: [.44, .44, .44] }, ground: { translation: [0, 2, 0], scale: [.22, .22, .22] }, fixed: { rotation: [0, 180, 0], scale: [.5, .5, .5] },
		thirdperson_righthand: { rotation: [75, 45, 0], translation: [0, 2, 0], scale: [.3, .3, .3] }, firstperson_righthand: { rotation: [0, 225, 0], translation: [0, 2, 0], scale: [.32, .32, .32] }, firstperson_lefthand: { rotation: [0, 45, 0], translation: [0, 2, 0], scale: [.32, .32, .32] } } });

	// ---- the menus ----
	/** A gold coin with a milled rim, in any size. */
	const coin = (g, cx, cy, r, sy = 1) => { for (let y = -r; y <= r; y++) for (let x = -r; x <= r; x++) { const d = Math.hypot(x, y / sy) / r; if (d > 1.02) continue; const lit = Math.round((-x - y) / r * 2.4); g.set(cx + x, cy + y, tone(GOLD, d > .86 ? lit * 1.5 - 1 : d > .7 ? -4 + lit : 1 + lit)); } };
	k.texture('gui/bank', 'coin', 16, 16, g => { g.disc(7.5, 7.5, 7.4, (x, y) => { const d = Math.hypot(x, y), lit = Math.round((-x - y) / 3.2); return tone(GOLD, d > 6.3 ? lit * 2 + 1 : d > 5.2 ? -5 + lit : 1 + lit); }); sign(g, 6, 4, tone(GOLD, -8)); sign(g, 5, 4, tone('#fff0b8', 0), ['.....', '.#...', '#....', '.....', '.....', '.....', '.....']); g.outline(hex('#5a3c10')); });
	k.texture('gui/bank', 'tray', 40, 40, g => {
		g.rect(0, 0, 40, 40, (x, y) => { const e = Math.min(x, y, 39 - x, 39 - y); if ((x === 0 || x === 39) && (y === 0 || y === 39)) return 0; if (e === 0) return tone(BRASS, y === 0 || x === 0 ? 3 : -5); if (e === 1) return tone(BRASS, y === 1 || x === 1 ? 0 : -3); if (e === 2) return tone('#16271c', 0);
			return tone(GREEN, -2 + (rnd() < .22 ? pick([1, -1]) : 0) - Math.round(Math.hypot(x - 19.5, y - 17) / 8) + (y < 6 ? -2 : 0)); });
		for (const [x, y] of [[4, 4], [35, 4], [4, 35], [35, 35]]) g.set(x, y, tone(BRASS, 2));
	});
	// The balance is written on a banknote.
	k.texture('gui/bank', 'note', 188, 52, g => {
		const P = '#c9d4b4', L = '#7f9a78', K = '#3f5f45';
		g.rect(0, 0, 188, 52, (x, y) => { const e = Math.min(x, y, 187 - x, 51 - y); if ((x === 0 || x === 187) && (y === 0 || y === 51)) return 0; if (e === 0) return tone(K, -2); if (e === 1) return tone(P, 3); if (e === 2) return tone(L, 0); if (e === 3) return tone(K, 0);
			// Fine waves like on real money, weaker where the text stands.
			const a = Math.sin(x * .16 + Math.sin(y * .22) * 2.4) + Math.sin(y * .55 + x * .05), b = Math.sin(x * .09 - y * .3), calm = x > 44 && x < 172 && y > 12 && y < 46;
			return tone(P, (Math.abs(a) < .16 ? calm ? -1 : -4 : 0) + (Math.abs(b) < .08 ? calm ? -1 : -3 : 0) + (rnd() < .06 ? -1 : 0) + (y < 14 ? 1 : 0)); });
		// Rosette around the emblem.
		for (let i = 0; i < 1500; i++) { const t = i / 1500 * Math.PI * 2, r = 17.5 + 2.2 * Math.sin(t * 16); g.set(Math.round(24 + r * Math.cos(t)), Math.round(26 + r * Math.sin(t)), tone(K, 0)); const q = 15 + 2 * Math.sin(t * 12 + 1); g.set(Math.round(24 + q * Math.cos(t)), Math.round(26 + q * Math.sin(t)), tone(L, 0)); }
		g.disc(24, 26, 12.4, (x, y) => tone(K, (Math.hypot(x, y) > 11.4 ? -3 : 0) + (Math.abs(Math.sin(x * 1.1 + y * .6)) < .2 ? 2 : 0)));
		// The bank itself: a gable, four columns, steps.
		for (let i = 0; i < 5; i++) g.rect(24 - 1 - i * 2, 17 + i, 3 + i * 4, 1, () => tone(P, i === 4 ? 0 : 3 - i));
		g.set(24, 20, tone(K, 0)); g.rect(15, 23, 19, 1, () => tone(P, -3)); for (const x of [16, 21, 26, 31]) g.rect(x, 24, 2, 8, a => tone(P, a ? -4 : 2)); g.rect(15, 32, 19, 1, () => tone(P, 1)); g.rect(14, 33, 21, 1, () => tone(P, -2)); g.rect(13, 34, 23, 1, () => tone(P, -5));
		// Corners, a line of small print and a seal.
		for (const [x, y] of [[176, 7], [176, 38]]) { g.rect(x, y, 7, 7, (i, j) => (i === 0 || j === 0 || i === 6 || j === 6) ? tone(K, 0) : tone(P, 2)); sign(g, x + 2, y + 1, tone(K, -1), ['.#.', '###', '#..', '.#.', '###']); }
		[...'BANK OF THE SEASON'].reduce((x, c) => { const F = { B: ['##.', '#.#', '##.', '#.#', '##.'], A: ['.#.', '#.#', '###', '#.#', '#.#'], N: ['#.#', '###', '###', '#.#', '#.#'], K: ['#.#', '##.', '#..', '##.', '#.#'], O: ['###', '#.#', '#.#', '#.#', '###'], F: ['###', '#..', '##.', '#..', '#..'], T: ['###', '.#.', '.#.', '.#.', '.#.'], H: ['#.#', '#.#', '###', '#.#', '#.#'], E: ['###', '#..', '##.', '#..', '###'], S: ['.##', '#..', '.#.', '..#', '##.'] }[c]; if (F) sign(g, x, 7, tone(K, 1), F); return x + (F ? 4 : 3); }, 49);
		g.disc(179, 26, 5.2, (x, y) => { const d = Math.hypot(x, y); return d > 4.3 || d > 2.4 && d < 3.2 ? tone('#a8483a', 0) : d < 1.5 ? tone('#a8483a', 2) : g.get(179 + x, 26 + y); });
	});
	k.texture('gui/bank', 'grille', 16, 9, g => { for (let x = 0; x < 16; x += 4) g.rect(x + 1, 0, 1, 9, (_, y) => tone(BRASS, y < 1 ? 1 : -7 + (y % 3 ? 0 : 1))); g.rect(0, 0, 16, 1, () => tone(BRASS, -5)); g.rect(0, 8, 16, 1, () => tone(BRASS, -9)); g.rect(0, 4, 16, 1, x => tone(BRASS, x % 4 === 1 ? -1 : -7)); for (let x = 3; x < 16; x += 8) { g.set(x, 2, tone(BRASS, -5)); g.set(x, 6, tone(BRASS, -5)); g.set(x - 1, 3, 0); } });

	const INK = '#1c0f07', icon = (n, draw) => k.texture('gui/bank', 'tab_' + n, 16, 16, g => { draw(g); g.outline(hex(INK)); });
	icon('account', g => { // a wallet with a note looking out
		g.rect(3, 2, 10, 4, (x, y) => tone('#9ab88a', y ? 0 : 3)); g.rect(6, 3, 4, 2, () => tone('#4f7a55', 0)); g.rect(1, 5, 13, 9, (x, y) => tone('#9a5b34', (y === 0 ? 4 : y === 8 ? -4 : 0) + (x === 0 ? 2 : x === 12 ? -3 : 0) - (rnd() < .15 ? 1 : 0))); g.rect(2, 7, 11, 1, x => tone('#e0c08a', x % 2 ? -8 : 0)); g.rect(10, 8, 5, 4, (x, y) => tone('#7a4526', y === 0 ? 3 : y === 3 ? -3 : 0)); g.rect(11, 9, 2, 2, (x, y) => tone(GOLD, 2 - x * 3 - y * 2)); });
	icon('send', g => { // a coin on its way
		g.disc(10, 7, 4.4, (x, y) => tone(GOLD, Math.hypot(x, y) > 3.4 ? Math.round(-(x + y) * .8) - 1 : 2)); sign(g, 9, 5, tone(GOLD, -7), ['.#.', '##.', '.#.', '.##', '.#.']); for (const [y, x, w] of [[4, 1, 3], [7, 0, 4], [10, 2, 3]]) g.rect(x + 1, y, w, 1, i => tone(CREAM, i - 3)); g.rect(3, 13, 9, 1, i => tone(CREAM, -5 + i % 2)); });
	icon('prices', g => { // three bars and a line that goes up
		[[2, 9, 5, '#c8412f'], [6, 6, 8, '#e0a03a'], [10, 3, 11, '#6fa850']].forEach(([x, y, h, c]) => g.rect(x, y, 3, h, (i, j) => tone(c, (j === 0 ? 4 : 0) - i * 2))); g.rect(1, 14, 13, 1, () => tone(CREAM, -2)); });
	icon('loan', g => { // a paper with a red seal
		g.rect(3, 1, 10, 13, (x, y) => tone(CREAM, (y === 0 ? 2 : 0) - (x === 9 ? 3 : 0) - (y === 12 ? 4 : 0))); for (const [y, w] of [[3, 6], [5, 7], [7, 5]]) g.rect(5, y, w, 1, () => tone('#7a6244', 0)); g.disc(10, 11, 2.4, (x, y) => tone('#c8412f', Math.round(-(x + y)))); g.set(9, 14, tone('#a8302a', 0)); g.set(11, 14, tone('#a8302a', -2)); g.rect(5, 10, 3, 1, () => tone('#3f5f8a', 0)); });
	icon('rich', g => { // a crown
		const L = ['.......##', '#.....###', '##...####', '###.#####', '#########', '#########', '#########', '#########', '#########', '#########'];
		L.forEach((r, j) => [...r].forEach((p, i) => { if (p !== '#' || i > 7) return; const c = x => tone(GOLD, j > 6 ? (j === 7 ? 4 : j === 9 ? -5 : -1) : 3 - Math.round(x / 4) - (j > 4 ? 1 : 0)); g.set(1 + i, 3 + j, c(i)); g.set(14 - i, 3 + j, c(13 - i)); }));
		g.rect(7, 2, 2, 2, () => tone(GOLD, 7)); g.set(1, 3, tone(GOLD, 7)); g.set(14, 3, tone(GOLD, 5)); g.rect(7, 11, 2, 1, () => tone('#4f8ac0', 2)); g.set(3, 11, tone('#d8493a', 2)); g.set(12, 11, tone('#6fa850', 2)); });

	k.appIcon('bank', '#2f6a4c', g => {
		const S = '#efe3c4';
		// A little bank with columns, and a pile of coins in front.
		for (let i = 0; i < 6; i++) g.rect(15 - i * 2, 4 + i, 2 + i * 4, 1, (x) => tone(S, i === 5 ? -3 : 2 - (x > 1 + i * 2 ? 2 : 0)));
		g.rect(15, 7, 2, 2, () => tone('#2f6a4c', -2)); g.rect(5, 10, 22, 2, (x, y) => tone(S, y ? -4 : 0));
		g.rect(6, 12, 20, 10, () => tone('#1d4631', -1)); for (const x of [6, 11, 18, 23]) { g.rect(x, 12, 3, 10, i => tone(S, [2, 0, -5][i])); g.rect(x, 12, 3, 1, () => tone(S, -2)); }
		g.rect(14, 15, 4, 7, (x, y) => tone('#7a4526', y === 0 ? 3 : x ? 0 : 2)); g.set(17, 18, tone(GOLD, 4)); g.rect(5, 22, 22, 2, (x, y) => tone(S, y ? -4 : 1)); g.rect(4, 24, 24, 2, (x, y) => tone(S, y ? -7 : -1));
		const pile = (x, y, n) => { for (let i = 0; i < n; i++) { g.rect(x, y - i * 2, 7, 2, (a, b) => tone(GOLD, (b ? -5 : 1) + (a === 0 ? 1 : a === 6 ? -3 : 0))); } g.rect(x + 1, y - n * 2 + 1, 5, 1, () => tone(GOLD, 5)); };
		pile(20, 27, 3); pile(15, 28, 1);
	});
};
