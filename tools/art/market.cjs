// The shop item, which only has a look of its own while it is empty: a paper price tag in a brass foot. The old market stall: a walnut counter with a straw tray and a slate, a striped awning in 16 colours and a brass lamp under it. Also the app's icon and its compass.
module.exports = k => {
	const { tone, hex, pick, rnd, WALNUT, BRASS, CREAM } = k, B = 'season:block/';
	const clamp = (v, a, b) => Math.max(a, Math.min(b, v)), mix = (a, b, t) => { a = Array.isArray(a) ? a : hex(a); b = Array.isArray(b) ? b : hex(b); return [0, 1, 2].map(i => a[i] + (b[i] - a[i]) * t).concat(255); };
	const OAK = '#a9764a', PINE = '#c79a62', STRAW = '#d9b45c', BURLAP = '#b79a6b', SLATE = '#2c3634';

	// ---- wood ----
	// Posts and beams: grain running up, light on the left edge, a dark knot here and there.
	k.texture('block', 'market_beam', 16, 16, g => {
		for (let x = 0; x < 16; x++) { let s = pick([0, 0, 1, -1, -1]); for (let y = 0; y < 16; y++) { if (rnd() < .16) s = clamp(s + pick([-1, 1]), -2, 2); g.set(x, y, tone(WALNUT, s + (x % 4 == 0 ? 2 : x % 4 == 3 ? -3 : 0))); } }
		[[2, 4], [9, 11], [13, 2]].forEach(([x, y]) => { g.set(x, y, tone(WALNUT, -5)); g.set(x, y + 1, tone(WALNUT, -4)); g.set(x, y - 1, tone(WALNUT, -2)); });
	});
	// The front: lying boards of slightly different wood, gaps between them, nails at the ends.
	k.texture('block', 'market_boards', 32, 32, g => {
		const h = [7, 9, 8, 8], base = [0, -1, 1, -2]; let y0 = 0;
		h.forEach((n, b) => {
			for (let y = 0; y < n; y++) for (let x = 0, s = 0; x < 32;) { s = clamp(s + pick([-1, 0, 0, 1]), -1, 1); const run = 3 + (rnd() * 6 | 0); for (let i = 0; i < run && x < 32; i++, x++) g.set(x, y0 + y, tone(OAK, base[b] + s + (y == 0 ? 3 : y == n - 1 ? -7 : y == n - 2 ? -2 : 0))); }
			const kx = 6 + (rnd() * 20 | 0), ky = y0 + 3; g.rect(kx, ky, 3, 2, tone(OAK, -4)); g.set(kx + 1, ky, tone(OAK, -7)); g.set(kx - 1, ky, tone(OAK, -2)); g.set(kx + 3, ky + 1, tone(OAK, -2));
			[[2, y0 + 3], [29, y0 + 3]].forEach(([x, y]) => { g.set(x, y, tone('#5b5650', 2)); g.set(x, y + 1, tone('#3a332c', 0)); });
			y0 += n;
		});
	});
	// The counter: polished by many hands, a brass line set into it.
	k.texture('block', 'market_top', 32, 32, g => {
		for (let y = 0; y < 32; y++) { const b = y >> 3, r = y % 8; for (let x = 0; x < 32;) { const s = pick([0, 0, 1, -1]), run = 4 + (rnd() * 8 | 0); for (let i = 0; i < run && x < 32; i++, x++) g.set(x, y, tone('#8d5733', s + (b % 2 ? 1 : 0) + (r == 7 ? -5 : r == 0 ? 2 : 0) + Math.round(1.4 * Math.cos((x - 16) / 7) * Math.cos((y - 14) / 9)))); } }
		g.rect(0, 2, 32, 1, x => tone(BRASS, 3 - (x % 9 > 5 ? 2 : 0))); g.rect(0, 3, 32, 1, () => tone(BRASS, -4));
	});
	// Rims and dividers of the tray, and the crate below the counter.
	k.texture('block', 'market_crate', 16, 16, g => {
		for (let y = 0; y < 16; y++) for (let x = 0; x < 16;) { const s = pick([0, 0, -1, 1]), run = 2 + (rnd() * 5 | 0), r = y % 5; for (let i = 0; i < run && x < 16; i++, x++) g.set(x, y, tone(PINE, s + (r == 0 ? 2 : r == 4 ? -7 : 0))); }
		for (const x of [0, 14]) g.rect(x, 0, 2, 16, i => tone(PINE, i ? -4 : -1));
		[2, 7, 12].forEach(y => { g.set(0, y, tone('#5b5650', 1)); g.set(15, y, tone('#5b5650', -1)); });
	});

	// ---- brass, slate, straw, sack ----
	k.texture('block', 'market_brass', 16, 16, g => { k.metal(g); for (let i = 0; i < 16; i++) { g.set(i, 5, tone(BRASS, 4)); g.set(i, 6, tone(BRASS, -2)); } });
	// Slate, 22 x 15 pixels in the corner: wiped many times, chalk dust below.
	k.texture('block', 'market_slate', 32, 32, g => {
		g.rect(0, 0, 32, 32, () => tone(SLATE, pick([0, 0, 0, 1, -1])));
		for (let n = 0; n < 9; n++) { const x = rnd() * 20 | 0, y = 1 + rnd() * 12 | 0, l = 4 + rnd() * 9 | 0; for (let i = 0; i < l; i++) { const X = x + i, Y = y - (i / 4 | 0); if (X < 22 && Y > 0) g.set(X, Y, mix(g.get(X, Y), '#8d978f', .13 + rnd() * .1)); } }
		g.rect(0, 13, 22, 2, (x, y) => mix(SLATE, '#c9cbbd', (y ? .3 : .12) + rnd() * .14));
		g.rect(0, 0, 22, 1, () => tone(SLATE, -4)); g.rect(0, 0, 1, 15, () => tone(SLATE, -4));
		// A flower somebody drew in the corner.
		const c = '#d8c8b8'; [[19, 8], [18, 9], [20, 9], [19, 10]].forEach(([x, y]) => g.set(x, y, mix(SLATE, c, .55))); g.set(19, 9, mix(SLATE, '#f0c060', .8)); g.set(19, 11, mix(SLATE, '#8fc46a', .5)); g.set(18, 12, mix(SLATE, '#8fc46a', .4));
	});
	k.texture('block', 'market_straw', 32, 32, g => {
		g.rect(0, 0, 32, 32, () => tone(STRAW, -7 + pick([0, 0, -1, 1])));
		for (let n = 0; n < 150; n++) { const x = rnd() * 34 - 1, y = rnd() * 34 - 1, a = pick([0, 0, .4, -.4, .9, -.9]) + rnd() * .3, l = 5 + rnd() * 9, s = -5 + n / 20 + pick([-1, 0, 1]); g.line(x, y, x + Math.cos(a) * l, y + Math.sin(a) * l, tone(STRAW, s)); }
	});
	k.texture('block', 'market_sack', 16, 16, g => {
		g.rect(0, 0, 16, 16, (x, y) => tone(BURLAP, ((x + y) % 2 ? 0 : -1) + (y % 4 == 3 && x % 3 == 0 ? -2 : 0) + Math.round(2 * Math.sin(x * .8)) + pick([0, 0, 0, 1])));
		g.rect(0, 0, 16, 1, () => tone(BURLAP, 4)); g.rect(0, 15, 16, 1, () => tone(BURLAP, -6));
		// Printed wheat, a bit washed out.
		const ink = '#7c4a2c'; g.line(8, 5, 8, 12, mix(BURLAP, ink, .7)); [[6, 6], [10, 6], [6, 8], [10, 8], [7, 7], [9, 7], [7, 9], [9, 9], [8, 4]].forEach(([x, y]) => g.set(x, y, mix(BURLAP, ink, .75)));
	});
	k.texture('block', 'market_lamp', 16, 16, g => {
		// Glass with the flame, 5 x 6 at the top left; brass on the rest.
		g.rect(0, 0, 16, 16, (x, y) => tone(BRASS, Math.round(2 * Math.sin((x + y) * .6)) + (y % 4 == 0 ? 2 : 0)));
		g.rect(0, 0, 5, 7, (x, y) => mix('#ffb648', '#fff3c4', clamp(1.25 - Math.hypot(x - 2, (y - 3.6) * .7) / 2.2, 0, 1)));
		g.set(2, 3, hex('#ffffff')); g.set(2, 4, hex('#fffbe0'));
		g.rect(0, 0, 1, 7, (x, y) => tone(BRASS, y % 3 ? 0 : 3)); g.rect(4, 0, 1, 7, (x, y) => tone(BRASS, y % 3 ? -2 : 0));
	});

	// ---- awnings ----
	const CLOTH = { white: '#cfc8b6', orange: '#d9772b', magenta: '#a84a96', light_blue: '#5aa3cc', yellow: '#dcaa35', lime: '#7fae3c', pink: '#d98a9e', gray: '#5d6063', light_gray: '#99988f', cyan: '#2f8088', purple: '#71429a', blue: '#3b539c', brown: '#7d5232', green: '#567a35', red: '#b23a2e', black: '#33302f' };
	const NAMES = Object.keys(CLOTH);
	const cloth = (c, x) => (x >> 3) % 2 ? CREAM : c;
	for (const name of NAMES) k.texture('block', 'market_awning_' + name, 32, 32, g => {
		const c = CLOTH[name];
		// The cloth from the ridge (top) to the front, sagging between its seams.
		g.rect(0, 0, 32, 20, (x, y) => { const f = x % 8; return tone(cloth(c, x), (f == 0 ? 2 : f == 7 ? -3 : f == 6 ? -1 : f < 3 ? 1 : 0) + ((x + y) % 2 ? 0 : -.6) + (y == 19 ? 2 : y == 9 ? -1 : 0) + (rnd() < .1 ? -1 : 0)); });
		// The hanging edge: one round flap for every stripe, with a braid along it.
		const deep = f => [6, 8, 9, 9, 9, 9, 8, 6][f];
		for (let x = 0; x < 32; x++) { const f = x % 8, d = deep(f); for (let y = 0; y <= d; y++) { const edge = y == d || y >= deep((f + 7) % 8) && f > 0 && y > d - 1 || y > 6 && (f == 1 || f == 6) && y == d - 0; g.set(x, 20 + y, y == d ? tone(BRASS, f < 4 ? 1 : -2) : tone(cloth(c, x), (y == 0 ? 3 : y == 1 ? -4 : y > d - 2 ? -3 : f == 0 ? 1 : f == 7 ? -3 : f == 6 ? -1 : 0) + ((x + y) % 2 ? 0 : -.6))); } }
	});

	// ---- the model; north is the front ----
	const T = { beam: B + 'market_beam', boards: B + 'market_boards', top: B + 'market_top', crate: B + 'market_crate', brass: B + 'market_brass', slate: B + 'market_slate', straw: B + 'market_straw', sack: B + 'market_sack', lamp: B + 'market_lamp' };
	// box(from, to, texture, { faces: { up: {...} or texture name or false }, tilt })
	const box = (from, to, t, { faces = {}, tilt, glow } = {}) => ({ from, to, ...(tilt ? { rotation: { origin: tilt.at, axis: 'x', angle: tilt.angle } } : {}), ...(glow ? { light_emission: glow, shade: false } : {}),
		faces: Object.fromEntries(['north', 'south', 'east', 'west', 'up', 'down'].filter(f => faces[f] !== false).map(f => {
			const w = f == 'east' || f == 'west' ? to[2] - from[2] : to[0] - from[0], h = f == 'up' || f == 'down' ? to[2] - from[2] : to[1] - from[1], own = faces[f] || {};
			// Pixels of wood stay as large as those of other blocks, wherever the box is.
			const u = Math.min(((from[0] + 16) % 16 + 16) % 16, 16 - Math.min(16, w)), v = Math.min(((16 - to[1]) % 16 + 16) % 16, 16 - Math.min(16, h));
			return [f, { uv: [u, v, u + Math.min(16, w), v + Math.min(16, h)].map(n => Math.round(n * 1000) / 1000), texture: '#' + t, ...own }];
		})) });
	const tray = { at: [8, 14, 3], angle: -22.5 }, roof = { at: [8, 11.2, -2.4], angle: -14 }, up = uv => ({ uv, texture: '#awning' });
	const lower = [
		// A hair inside the counter, or the two would flicker where they meet.
		...[.05, 14.35].flatMap(x => [box([x, 0, .5], [x + 1.6, 16, 2.1], 'beam', { faces: { up: false } }), box([x, 0, 14.35], [x + 1.6, 16, 15.95], 'beam', { faces: { up: false } })]),
		box([1.6, 1, 1.6], [14.4, 12, 2.6], 'boards', { faces: { up: false, down: false } }),
		...[.4, 14.8].map(x => box([x, 1, 2.1], [x + .8, 12, 14.4], 'boards', { faces: { up: false, down: false, north: false, south: false } })),
		box([.4, .2, 2], [15.6, 1, 15.6], 'beam'),
		box([1.2, 6, 5], [14.8, 6.7, 14.8], 'beam'),
		box([0, 12, .2], [16, 13.5, 16], 'top', { faces: { north: { uv: [0, 4.2, 16, 5.7] }, south: { uv: [0, 4.2, 16, 5.7] }, east: { uv: [0, 4.2, 15.8, 5.7] }, west: { uv: [0, 4.2, 15.8, 5.7] }, up: { uv: [0, 0, 16, 15.8] } } }),
		box([0, 12.3, -.15], [16, 13.1, .2], 'brass', { faces: { south: false, north: { uv: [0, 2, 16, 3] } } }),
		// The slate in its frame.
		box([2, 3, 1], [14, 11.3, 1.7], 'beam', { faces: { south: false } }),
		box([2.5, 3.5, .72], [13.5, 10.7, 1.1], 'slate', { faces: { north: { uv: [0, 0, 11, 7.4] }, south: false, up: { uv: [0, 0, 11, .5] }, down: { uv: [0, 6.5, 11, 7] }, east: { uv: [0, 0, .5, 7] }, west: { uv: [0, 0, .5, 7] } } }),
		...[[1.8, 2.8], [13, 2.8], [1.8, 10.3], [13, 10.3]].map(([x, y]) => box([x, y, .55], [x + 1.2, y + 1.2, 1.2], 'brass', { faces: { south: false } })),
		box([3.4, 2.5, .3], [12.6, 3, 1.4], 'beam'), box([4.4, 3, .45], [6, 3.3, .75], 'slate', { faces: { north: { uv: [0, 6.6, 1.6, 6.9], texture: '#sack' }, up: { uv: [0, 6.6, 1.6, 6.9], texture: '#sack' } } }),
		// The tray, tipped towards the customer, with straw in six compartments.
		box([1, 13.4, 13.2], [15, 17.8, 13.9], 'crate'),
		box([1.2, 13.4, 2.6], [14.8, 14.5, 14.8], 'crate', { tilt: tray, faces: { up: { uv: [1, 1, 14.6, 13.2], texture: '#straw' } } }),
		box([1, 13.5, 2.2], [15, 15.3, 2.9], 'crate', { tilt: tray }), box([1, 13.5, 14.3], [15, 15.9, 15], 'crate', { tilt: tray }),
		...[1, 14.3].map(x => box([x, 13.5, 2.9], [x + .7, 15.3, 14.3], 'crate', { tilt: tray, faces: { north: false, south: false } })),
		...[5.6, 9.9].map(x => box([x, 14.5, 2.9], [x + .5, 15, 14.3], 'crate', { tilt: tray, faces: { north: false, south: false, down: false } })),
		box([1.7, 14.5, 8.3], [14.3, 15, 8.8], 'crate', { tilt: tray, faces: { down: false, east: false, west: false } }),
		// What the seller keeps below the counter.
		box([2.4, 1, 8.6], [7, 4.6, 13], 'sack'), box([2.8, 4.6, 9], [6.6, 5.4, 12.6], 'sack', { faces: { down: false } }),
		box([8.6, 1, 8.2], [13.8, 5, 13.4], 'crate'),
		box([3, 6.7, 9], [6, 8.8, 12], 'crate'), box([8, 6.7, 9.4], [12.6, 7.6, 12.6], 'sack', { faces: { up: { uv: [2, 0, 6.6, 3.2] } } }), box([8.4, 7.6, 9.8], [12.2, 8.4, 12.4], 'sack'),
	];
	const upper = [
		...[.05, 14.35].flatMap(x => [box([x, 0, .5], [x + 1.6, 12.1, 2.1], 'beam', { faces: { down: false } }), box([x, 0, 14.35], [x + 1.6, 15.3, 15.95], 'beam', { faces: { down: false } })]),
		box([1.6, 10.7, .7], [14.4, 11.9, 1.9], 'beam'), box([1.6, 13.8, 14.6], [14.4, 15.1, 15.8], 'beam'),
		...[.3, 14.7].map(x => box([x, 10.1, 3], [x + 1, 11.2, 17], 'beam', { tilt: roof })),
		box([0, 11.2, -2.4], [16, 11.8, 7.2], 'awning', { tilt: roof, faces: { up: up([0, 10, 16, 5]), down: up([0, 5, 16, 10]), north: up([0, 9, 16, 9.6]), south: false, east: up([13, 0, 14, 5]), west: up([0, 0, 1, 5]) } }),
		box([0, 11.2, 7.2], [16, 11.8, 16.8], 'awning', { tilt: roof, faces: { up: up([0, 5, 16, 0]), down: up([0, 0, 16, 5]), south: up([0, 0, 16, .6]), north: false, east: up([13, 0, 14, 5]), west: up([0, 0, 1, 5]) } }),
		box([0, 7, -2.4], [16, 11.8, -2.4], 'awning', { faces: { up: false, down: false, east: false, west: false, north: up([16, 10, 0, 14.8]), south: up([0, 10, 16, 14.8]) } }),
		// The lamp.
		// Low enough to be seen under the edge of the awning.
		box([7.8, 9.4, 7.8], [8.2, 13.7, 8.2], 'lamp', { faces: { up: false, down: false } }),
		box([6.5, 8.8, 6.5], [9.5, 9.4, 9.5], 'lamp', { faces: { up: { uv: [8, 8, 11, 11] }, down: { uv: [8, 8, 11, 11] } } }), box([7.2, 9.4, 7.2], [8.8, 10, 8.8], 'lamp', { faces: { up: { uv: [8, 8, 10, 10] } } }),
		box([6.8, 6, 6.8], [9.2, 8.8, 9.2], 'lamp', { glow: 13, faces: { ...Object.fromEntries(['north', 'south', 'east', 'west'].map(f => [f, { uv: [0, 0, 5, 7] }])), up: false, down: false } }),
		box([6.5, 5.4, 6.5], [9.5, 6, 9.5], 'lamp', { faces: { up: { uv: [8, 8, 11, 11] }, down: { uv: [8, 8, 11, 11] } } }),
	];
	k.put(k.A + 'models/block/market_stall.json', { textures: { particle: T.boards, ...T }, elements: lower });
	k.put(k.A + 'models/block/market_stall_upper.json', { textures: { particle: B + 'market_awning_red', awning: B + 'market_awning_red', beam: T.beam, lamp: T.lamp }, elements: upper });
	for (const n of NAMES) k.put(k.A + `models/block/market_stall_upper_${n}.json`, { parent: B + 'market_stall_upper', textures: { particle: B + 'market_awning_' + n, awning: B + 'market_awning_' + n } });
	// In the hand it is the whole stall; 8 lower, or it would be too high for a model.
	const down = e => ({ ...e, from: [e.from[0], e.from[1], e.from[2]], to: [...e.to], ...(e.rotation ? { rotation: { ...e.rotation, origin: [...e.rotation.origin] } } : {}) });
	const moved = (list, by) => list.map(down).map(e => { e.from[1] += by; e.to[1] += by; if (e.rotation) e.rotation.origin[1] += by; return e; });
	const flat = s => ({ rotation: [0, s, 0] });
	k.put(k.A + 'models/item/market_stall.json', { textures: { particle: T.boards, ...T, awning: B + 'market_awning_red' }, elements: [...moved(lower, -8), ...moved(upper, 8)], gui_light: 'side',
		display: { gui: { rotation: [24, 215, 0], translation: [0, 0, 0], scale: [.42, .42, .42] }, ground: { translation: [0, 3, 0], scale: [.22, .22, .22] }, fixed: { ...flat(0), scale: [.45, .45, .45] }, on_shelf: { ...flat(180), scale: [.5, .5, .5] },
			thirdperson_righthand: { rotation: [70, 225, 0], translation: [0, 3, 1], scale: [.28, .28, .28] }, firstperson_righthand: { rotation: [0, 235, 0], translation: [0, 2, 0], scale: [.28, .28, .28] }, firstperson_lefthand: { rotation: [0, 55, 0], translation: [0, 2, 0], scale: [.28, .28, .28] } } });

	const turned = { north: 0, east: 90, south: 180, west: 270 }, variants = {};
	for (const [f, y] of Object.entries(turned)) {
		variants[`facing=${f},half=lower`] = { model: B + 'market_stall', ...(y ? { y } : {}) };
		for (const n of NAMES) variants[`color=${n},facing=${f},half=upper`] = { model: B + 'market_stall_upper_' + n, ...(y ? { y } : {}) };
	}
	// No recipe any more: shops are made of shop items now. Those that stand somewhere stay.
	k.block('market_stall', 'Market Stall', { states: { variants }, item: k.itemModel('item/market_stall'), drops: false });
	// Both halves are one block; only the counter gives it back.
	k.put(k.D + 'loot_table/blocks/market_stall.json', { type: 'minecraft:block', pools: [{ rolls: 1, entries: [{ type: 'minecraft:item', name: 'season:market_stall', conditions: [{ condition: 'minecraft:block_state_property', block: 'season:market_stall', properties: { half: 'lower' } }] }], conditions: [{ condition: 'minecraft:survives_explosion' }] }] });
	for (const t of ['wither_immune', 'dragon_immune']) for (const b of ['stall', 'display']) k.tag('minecraft', 'block/' + t, 'season:market_' + b);

	// ---- the shop item: a price tag until something is in it ----
	// Front of the card, 24 x 16 at the top left; its edges below.
	k.texture('block', 'market_tag', 32, 32, g => {
		g.rect(0, 0, 32, 32, (x, y) => tone(CREAM, pick([0, 0, 0, 0, -1, 1]) - (y > 15 ? 2 : 0)));
		const ink = '#5b3a22', frame = (x, y, w, h, c) => { for (let i = 1; i < w - 1; i++) { g.set(x + i, y, c); g.set(x + i, y + h - 1, c); } for (let i = 1; i < h - 1; i++) { g.set(x, y + i, c); g.set(x + w - 1, y + i, c); } };
		g.rect(0, 15, 24, 1, () => tone(CREAM, -5)); g.rect(23, 0, 1, 16, () => tone(CREAM, -4)); g.rect(0, 0, 24, 1, () => tone(CREAM, 2)); g.rect(0, 0, 1, 16, () => tone(CREAM, 2));
		frame(2, 2, 20, 12, mix(CREAM, BRASS, .9));
		// The sign, drawn with a broad pen, and the line where the price will be.
		['..#..', '.####', '#.#..', '#.#..', '.###.', '..#.#', '..#.#', '####.', '..#..'].forEach((row, y) => [...row].forEach((c, x) => { if (c == '#') g.set(5 + x, 3 + y + 1, x == 2 && (y == 0 || y == 8) ? mix(CREAM, k.RED, .85) : hex(k.RED)); }));
		for (let x = 12; x < 20; x++) if (x % 3) { g.set(x, 7, mix(CREAM, ink, .75)); g.set(x, 10, mix(CREAM, ink, .5)); }
	});
	const lean = { at: [8, 1.3, 8], angle: 10 };
	k.put(k.A + 'models/item/market_display.json', { textures: { particle: B + 'market_tag', tag: B + 'market_tag', brass: B + 'market_brass' }, gui_light: 'front', elements: [
		box([3.6, 0, 5.6], [12.4, .9, 10.4], 'brass'), box([4.6, .9, 6.9], [11.4, 1.9, 9.1], 'brass', { faces: { down: false } }),
		box([2, 1.3, 7.65], [14, 9.3, 8.35], 'tag', { tilt: lean, faces: { north: { uv: [0, 0, 12, 8] }, south: { uv: [0, 0, 12, 8] }, up: { uv: [0, 9, 12, 9.7] }, down: { uv: [0, 12, 12, 12.7] }, east: { uv: [13, 0, 13.7, 8] }, west: { uv: [14, 0, 14.7, 8] } } }),
		// Four corners of brass hold the card.
		...[[1.75, 1.05], [12.65, 1.05], [1.75, 7.95], [12.65, 7.95]].map(([x, y]) => box([x, y, 7.45], [x + 1.6, y + 1.6, 8.55], 'brass', { tilt: lean })),
	], display: { gui: { rotation: [12, 205, 0], translation: [0, 2.6, 0], scale: [1.18, 1.18, 1.18] }, ground: { translation: [0, 3, 0], scale: [.5, .5, .5] }, fixed: { scale: [.55, .55, .55] }, on_shelf: { rotation: [0, 180, 0], scale: [.8, .8, .8] },
		thirdperson_righthand: { rotation: [70, 225, 0], translation: [0, 3, 1], scale: [.5, .5, .5] }, firstperson_righthand: { rotation: [0, 200, 0], translation: [0, 5, 0], scale: [.55, .55, .55] }, firstperson_lefthand: { rotation: [0, 160, 0], translation: [0, 5, 0], scale: [.55, .55, .55] } } });
	// The block itself is not drawn, only the crumbs when it breaks.
	k.block('market_display', 'Shop Item', { model: { textures: { particle: B + 'market_tag' } }, item: k.itemModel('item/market_display'), drops: false, recipe: { ingredients: ['minecraft:item_frame', 'minecraft:gold_nugget'], count: 2 } });

	// ---- the app ----
	k.appIcon('market', '#2f6b5a', g => {
		const c = '#c8412f', stripe = x => (x - 4 >> 2) % 2 ? CREAM : c;
		// Awning
		for (let y = 0; y < 8; y++) for (let x = 4 - (y >> 2) + 1; x < 28 + (y >> 2) - 1; x++) g.set(x, 5 + y, tone(stripe(clamp(x, 4, 27)), (y < 2 ? 3 : 0) + ((x - 4) % 4 == 3 ? -2 : (x - 4) % 4 == 0 ? 1 : 0)));
		for (let x = 4; x < 28; x++) { const f = (x - 4) % 4, d = f == 0 || f == 3 ? 2 : 3; for (let y = 0; y < d; y++) g.set(x, 13 + y, tone(stripe(x), y == d - 1 ? -5 : -2)); }
		g.rect(4, 4, 24, 1, () => tone(BRASS, 2));
		// Posts, goods and counter
		for (const x of [5, 25]) g.rect(x, 15, 2, 12, i => tone(WALNUT, i ? -3 : 1));
		[[9, '#d8a23c'], [13, '#b9403a'], [17, '#8fb04a'], [21, '#d8a23c']].forEach(([x, h]) => { g.disc(x + .5, 18.5, 1.7, (a, b) => tone(h, a + b < -1 ? 4 : a + b > 1.4 ? -4 : 0)); });
		g.rect(4, 20, 24, 2, (x, y) => tone('#a06a3f', y ? -3 : 4)); g.rect(6, 22, 20, 5, (x, y) => tone(WALNUT, (y == 2 ? -4 : 0) + pick([0, 0, -1, 1])));
		g.rect(12, 22, 8, 4, (x, y) => tone(SLATE, y == 0 ? 2 : 0)); g.rect(13, 24, 4, 1, () => hex('#e8dfc8')); g.set(18, 23, hex('#ffd98a'));
		g.rect(4, 27, 24, 1, () => [16, 40, 33, 150]);
	});
	// A compass for the way to a stall: the dial stays, the needle turns.
	k.texture('gui/market', 'dial', 48, 48, g => {
		const m = 23.5;
		g.rect(0, 0, 48, 48, (x, y) => { const r = Math.hypot(x - m, y - m), a = Math.atan2(y - m, x - m), light = -Math.cos(a - Math.PI / 4);
			if (r > 23.4) return 0;
			if (r > 19) return tone(BRASS, Math.round(light * 4) + (r > 22.4 ? -4 : r < 19.9 ? -5 : r > 21 ? 1 : 2) + (rnd() < .08 ? -1 : 0));
			const paper = tone(CREAM, -r / 7 + pick([0, 0, 0, -.5]) + (r > 17.6 ? -3 : 0) + (light > 0 ? -(r > 15.5) * 2 : 0));
			const deg = a * 180 / Math.PI + 360, major = Math.abs((deg + 22.5) % 45 - 22.5), minor = Math.abs((deg + 7.5) % 15 - 7.5);
			if (r > 13.6 && r < 16.6 && major * r < 45) return hex('#5b3a22');
			if (r > 15 && r < 16.6 && minor * r < 32) return hex('#9b7f58');
			return paper; });
		// A fine star in the middle.
		for (let i = 0; i < 8; i++) { const a = i * Math.PI / 4, l = i % 2 ? 6 : 11; for (let t = 3; t < l; t += .5) g.set(Math.round(m + Math.cos(a) * t), Math.round(m + Math.sin(a) * t), mix(CREAM, '#a5835a', i % 2 ? .5 : .75)); }
	});
	k.texture('gui/market', 'needle', 48, 48, g => {
		const m = 23.5, red = '#c8412f', steel = '#6f7780';
		for (let y = 0; y < 48; y++) for (let x = 0; x < 48; x++) { const dx = Math.abs(x - m), dy = y - m; if (dy < 0 && dy > -17 && dx <= 3.6 * (1 + dy / 17)) g.set(x, y, tone(red, x < m ? 3 : -3)); if (dy >= 0 && dy < 14 && dx <= 3.6 * (1 - dy / 14)) g.set(x, y, tone(steel, x < m ? 3 : -3)); }
		g.disc(m, m, 2.7, (x, y) => tone(BRASS, x + y < 0 ? 4 : -3)); g.set(23, 23, tone(BRASS, 9));
	});
};
