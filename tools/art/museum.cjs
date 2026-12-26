// The museum: a marble pedestal, a glass case, a gilded frame, the desk with the guest book, the treasure chest and its map. Also the pictures in its menus and the app's icon.
module.exports = k => {
	const { tone, hex, pick, rnd, WALNUT, WALNUT_DARK, BRASS, CREAM } = k, B = 'season:block/';
	const clamp = (v, a, b) => Math.max(a, Math.min(b, v)), mix = (a, b, t) => { a = Array.isArray(a) ? a : hex(a); b = Array.isArray(b) ? b : hex(b); return [0, 1, 2].map(i => a[i] + (b[i] - a[i]) * t).concat(255); };
	const MARBLE = '#d9d2c4', VELVET = '#8c2530', GILT = '#c9973a', LEATHER = '#2f5a45', PAPER = '#e4d3a8', IRON = '#565860', OLD = '#7a5230', OXBLOOD = '#6e2a22';

	// ---- stone ----
	// Clouds first, then thin veins that wander, each with a soft shadow beside it.
	const marble = (g, veins, base = 0) => {
		g.rect(0, 0, g.w, g.h, (x, y) => tone(MARBLE, base + Math.round(1.3 * Math.sin(x * .21 + 1.4 * Math.sin(y * .17)) + .8 * Math.sin(y * .33 + x * .11)) + (rnd() < .08 ? -1 : 0)));
		for (let n = 0; n < veins; n++) {
			let x = rnd() * g.w, y = -1, a = .7 + rnd() * .8, deep = pick([3, 4, 5]);
			for (let i = 0; i < 70 && y < g.h && x < g.w + 2; i++) {
				const X = Math.round(x), Y = Math.round(y), was = g.get(X, Y);
				if (was) g.set(X, Y, mix(was, '#8f8b8a', deep / 7));
				const beside = g.get(X + 1, Y); if (beside) g.set(X + 1, Y, mix(beside, '#aca69e', .3));
				a = clamp(a + (rnd() - .5) * .9, .1, 2.6); x += Math.cos(a); y += Math.sin(a) * .9 + .1;
				if (rnd() < .06) deep = clamp(deep + pick([-2, 1]), 1, 5);
			}
		}
	};
	k.texture('block', 'museum_marble', 32, 32, g => { marble(g, 5); g.rect(0, 0, 32, 1, () => tone(MARBLE, 3)); g.rect(0, 31, 32, 1, () => tone(MARBLE, -4)); });
	// The column: seven grooves, light from the left, a little darker at the foot.
	k.texture('block', 'museum_column', 32, 32, g => {
		marble(g, 3, -1);
		const groove = [3, 1, -4, -6, -3, 0];
		g.rect(0, 0, 32, 32, (x, y) => { const f = groove[(x + 4) % 6], end = y < 2 || y > 29; return tone(g.get(x, y), end ? (y == 0 || y == 30 ? 2 : -3) : f + (y == 2 && f < -1 ? -3 : 0) + (y > 24 ? -1 : 0)); });
	});

	// ---- cloth ----
	k.texture('block', 'museum_velvet', 32, 32, g => {
		// Quilted: soft squares standing on a corner, a brass button where the seams meet.
		g.rect(0, 0, 32, 32, (x, y) => { const u = (x + y) % 8, v = (x - y + 32) % 8, seam = u == 0 || v == 0; return tone(VELVET, seam ? -5 : Math.round(2.4 - Math.hypot(u - 2.6, v - 4.6) * .95) + pick([0, 0, 0, -1])); });
		for (let y = 0; y < 32; y += 4) for (let x = y % 8 ? 4 : 0; x < 32; x += 8) { g.set(x, y, tone(BRASS, 3)); g.set(x, y + 1, tone(BRASS, -3)); }
	});
	// The side of a cushion: a cord along both edges.
	k.texture('block', 'museum_cushion', 32, 32, g => {
		g.rect(0, 0, 32, 32, (x, y) => tone(VELVET, Math.round(1.5 * Math.sin(x * .7)) + pick([0, 0, -1])));
		for (let x = 0; x < 32; x++) { g.set(x, 0, tone(BRASS, x % 3 == 0 ? 4 : x % 3 == 1 ? 0 : -4)); g.set(x, 1, tone(VELVET, -5)); }
	});

	// ---- brass, wood, glass ----
	k.texture('block', 'museum_brass', 16, 16, g => { k.metal(g); g.rect(0, 0, 16, 16, (x, y) => tone(g.get(x, y), x % 5 == 1 ? 1 : 0)); });
	// A polished plate with a double edge and four screws; the text comes from the game. 22 x 12 pixels.
	k.texture('block', 'museum_plate', 32, 32, g => {
		k.metal(g);
		g.rect(0, 0, 22, 12, (x, y) => { const edge = x == 0 || y == 0 || x == 21 || y == 11, inner = !edge && (x == 1 || y == 1 || x == 20 || y == 10); return edge ? tone(BRASS, y == 0 || x == 0 ? 6 : -5) : inner ? tone(BRASS, y == 1 || x == 1 ? -3 : 3) : tone('#d8b468', Math.round(1.6 * Math.sin((x + y * 1.6) * .42)) + 1 + (rnd() < .06 ? 1 : 0)); });
		[[2, 2], [19, 2], [2, 9], [19, 9]].forEach(([x, y]) => g.set(x, y, tone('#5a4218', 0)));
	});
	k.texture('block', 'museum_walnut', 32, 32, g => { k.veneer(g); g.rect(0, 0, 32, 1, (x) => tone(WALNUT, 3 + (x % 7 == 0 ? -1 : 0))); });
	// The front of the case's base: a raised panel in a moulding.
	k.texture('block', 'museum_base', 32, 32, g => {
		k.veneer(g);
		g.rect(0, 0, 32, 10, (x, y) => { const c = g.get(x, y + 8), e = x < 2 || x > 29 || y < 1 || y > 8, l = !e && (x == 2 || y == 1), d = !e && (x == 29 || y == 8); return tone(c, l ? -5 : d ? 3 : e ? 0 : x == 3 || y == 2 ? 3 : 1); });
	});
	k.texture('block', 'museum_case_floor', 32, 32, g => {
		g.rect(0, 0, 32, 32, (x, y) => { const e = Math.min(x, y, 31 - x, 31 - y); return e < 2 ? tone(BRASS, (x == 0 || y == 0 ? 4 : x == 31 || y == 31 ? -4 : e ? -2 : 1)) : tone(VELVET, (e == 2 ? -7 : e == 3 ? -5 : -3) + ((x + y) % 2 ? 0 : -1) + pick([0, 0, 1])); });
	});
	// Glass that is only there where light falls on it.
	k.texture('block', 'museum_glass', 32, 32, g => {
		const shine = (x, y, n, c) => { for (let i = 0; i < n; i++) g.set(x + i, y - i, c); };
		const W = hex('#f2fbff'), S = hex('#cfe6ee');
		shine(4, 11, 6, W); shine(5, 11, 4, S); shine(4, 15, 3, S); shine(25, 20, 3, S);
		[[27, 5], [26, 6]].forEach(([x, y]) => g.set(x, y, S));
	});
	// Gilded moulding. Rows 0 to 5: a lying bar. Columns 0 to 5 from row 8: a standing bar. At 10, 10: a corner with a leaf.
	k.texture('block', 'museum_gilt', 32, 32, g => {
		const prof = [2, 5, 0, -3, 3, -6];
		k.metal(g, GILT);
		const bar = (along, across) => { const leaf = along % 8, body = prof[across]; if (across == 2 || across == 3) return tone(GILT, leaf < 4 ? (across == 2 ? [3, 5, 4, 1][leaf] : [-1, 2, 0, -4][leaf]) : leaf == 5 ? (across == 2 ? 2 : 0) : leaf == 7 ? -4 : -2); return tone(GILT, body + (rnd() < .12 ? pick([-1, 1]) : 0)); };
		for (let i = 0; i < 32; i++) for (let j = 0; j < 6; j++) g.set(i, j, bar(i, j));
		for (let i = 0; i < 24; i++) for (let j = 0; j < 6; j++) g.set(j, 8 + i, bar(i, j));
		const C = ['LLlllD', 'LhLLmd', 'lLWhLd', 'lLhLmd', 'lmLmmd', 'Dddddd'], T = { L: 4, l: 2, h: 6, W: 8, m: -1, d: -5, D: -3 };
		C.forEach((r, y) => [...r].forEach((c, x) => g.set(10 + x, 10 + y, tone(GILT, T[c]))));
	});

	// ---- the desk ----
	k.texture('block', 'museum_desk_top', 32, 32, g => {
		k.veneer(g);
		// Green leather let into the wood, with a tooled gold line, worn where people lean.
		g.rect(3, 3, 26, 26, (x, y) => { const e = Math.min(x, y, 25 - x, 25 - y), worn = Math.max(0, 1 - Math.hypot(x - 13, y - 5) / 11); return e == 0 ? tone(WALNUT_DARK, -1) : e == 2 && (x + y) % 6 != 0 ? tone(BRASS, (x + y) % 3 ? 0 : 2) : tone(LEATHER, (e == 1 ? -2 : 0) + Math.round(worn * 3) + pick([0, 0, 0, 1, -1])); });
		[[3, 3], [28, 3], [3, 28], [28, 28]].forEach(([x, y]) => g.set(x, y, tone(BRASS, 2)));
	});
	// Left 8 x 20: the front with three drawers. Right of it: the sides with a frame.
	k.texture('block', 'museum_desk_side', 32, 32, g => {
		k.veneer(g);
		[[0, 6], [6, 7], [13, 7]].forEach(([y0, h]) => g.rect(0, y0, 8, h, (x, y) => { const c = g.get(x, y0 + y), e = x == 0 || x == 7 || y == 0 || y == h - 1; return tone(c, e ? -4 : x == 1 || y == 1 ? 4 : x == 6 || y == h - 2 ? -2 : 1); }));
		g.rect(8, 0, 24, 20, (x, y) => { const c = g.get(8 + x, y), e = Math.min(x, y, 23 - x, 19 - y); return tone(c, e < 3 ? 1 : e == 3 ? (x == 3 || y == 3 ? -6 : 2) : e == 4 ? -2 : -1); });
	});
	// Two pages (12 x 12 each), the red leather of the cover below.
	k.texture('block', 'museum_book', 32, 32, g => {
		g.rect(0, 0, 32, 32, (x, y) => tone(OXBLOOD, pick([0, 0, 1, -1]) + (x == 0 || y == 16 ? 2 : 0)));
		g.rect(0, 0, 24, 12, (x, y) => tone(PAPER, (x == 11 || x == 12 ? -5 : x == 10 || x == 13 ? -2 : x == 0 || x == 23 ? -1 : 1) + pick([0, 0, 0, -1])));
		const ink = c => (x, y) => mix(g.get(x, y), c, .72);
		const write = (x, y, w, c = '#4a3524') => { for (let i = 0; i < w; i++) if (rnd() > .16) g.set(x + i, y, ink(c)(x + i, y)); };
		[2, 4, 6, 8, 10].forEach((y, i) => { write(2, y, 5 + (rnd() * 3 | 0)); if (i < 3) write(15, y, 4 + (rnd() * 4 | 0)); });
		g.set(9, 4, hex('#9c2b1e')); g.set(9, 8, hex('#9c2b1e'));
		// A pressed flower on the right page.
		[[19, 8], [20, 9], [18, 9], [19, 10]].forEach(([x, y]) => g.set(x, y, mix(PAPER, '#8a4a7a', .7))); g.set(19, 9, hex('#c9a24b')); g.set(18, 11, mix(PAPER, '#5f7a3a', .7));
		g.rect(0, 12, 24, 2, (x, y) => tone(PAPER, y ? -5 : -2 - (x % 3 == 0 ? 2 : 0)));
	});
	// Shade of green glass, its glowing underside, brass and black for the rest.
	k.texture('block', 'museum_lamp', 16, 16, g => {
		k.metal(g);
		g.rect(0, 0, 9, 4, (x, y) => mix('#1f7a4d', '#a8f0b8', clamp(1 - Math.hypot((x - 3) / 5, (y - 1.4) / 2.6), 0, 1) * .75 + (y == 3 ? .15 : 0)));
		g.rect(0, 4, 9, 7, (x, y) => mix('#ffdf9a', '#fffbe6', clamp(1.1 - Math.hypot(x - 4, y - 3) / 5, 0, 1)));
		g.rect(10, 0, 6, 6, (x, y) => tone('#26221f', x + y < 3 ? 4 : y > 4 ? -2 : 1));
		g.rect(10, 7, 2, 9, (x, y) => tone('#efe6d2', x ? (y % 2 ? -4 : -1) : (y % 3 ? 1 : -2)));
	});

	// ---- the treasure chest ----
	// Rough boards, washed out by salt, with gaps, nails and worm holes.
	const boards = (g, x0, y0, w, h, rows) => { for (let y = 0; y < h; y++) { const b = y / rows | 0, r = y % rows, base = [0, -2, 1, -1, 0, -2][b % 6]; for (let x = 0; x < w;) { const s = pick([0, 0, 1, -1, -2]), run = 2 + (rnd() * 6 | 0); for (let i = 0; i < run && x < w; i++, x++) g.set(x0 + x, y0 + y, tone(OLD, base + s + (r == 0 ? 3 : r == rows - 1 ? -8 : r == rows - 2 ? -2 : 0))); } } };
	k.texture('block', 'museum_chest', 32, 32, g => {
		boards(g, 0, 0, 32, 32, 6);
		for (let n = 0; n < 16; n++) { const x = rnd() * 32 | 0, y = rnd() * 32 | 0; if (y % 6 > 0 && y % 6 < 5) g.set(x, y, tone(OLD, -9)); }
		// Grey where the sea has been at it.
		for (let n = 0; n < 26; n++) { const x = rnd() * 30 | 0, y = rnd() * 32 | 0; for (let i = 0; i < 3; i++) if (y % 6 < 4 && g.get(x + i, y)) g.set(x + i, y, mix(g.get(x + i, y), '#a59a86', .28)); }
	});
	k.texture('block', 'museum_iron', 16, 16, g => {
		g.rect(0, 0, 16, 16, (x, y) => tone(IRON, Math.round(1.2 * Math.sin(x * .9 + y * .3)) + (y == 0 || x == 0 ? 4 : y == 15 || x == 15 ? -4 : 0) + pick([0, 0, 0, -1, 1])));
		for (let n = 0; n < 14; n++) { const x = rnd() * 16 | 0, y = rnd() * 16 | 0; g.set(x, y, mix(g.get(x, y), '#8a4b27', .55)); if (rnd() < .5) g.set(x + 1, y, mix(IRON, '#8a4b27', .3)); }
		for (const y of [2, 7, 12]) for (const x of [1, 6, 11]) { g.set(x, y, tone(IRON, 9)); g.set(x + 1, y, tone(IRON, 3)); g.set(x, y + 1, tone(IRON, 2)); g.set(x + 1, y + 1, tone(IRON, -7)); }
	});
	// The padlock, 6 x 6 at the top left, and plain brass for its other sides.
	k.texture('block', 'museum_lock', 16, 16, g => {
		k.metal(g);
		const L = ['blbbbd', 'lBbbBd', 'bbkkbd', 'bbkkbd', 'bBbkBd', 'dddddd'], T = { b: 1, l: 5, B: 7, d: -5, k: 0 };
		L.forEach((r, y) => [...r].forEach((c, x) => g.set(x, y, c == 'k' ? hex('#1a120a') : tone(BRASS, T[c]))));
	});
	// Faded red cloth with folds, for the inside.
	k.texture('block', 'museum_lining', 32, 32, g => g.rect(0, 0, 32, 32, (x, y) => tone('#7c2a26', Math.round(2.4 * Math.sin(x * .55 + 1.2 * Math.sin(y * .21))) + ((x * 3 + y) % 7 == 0 ? -1 : 0) + pick([0, 0, 0, 1, -1]) - (y > 20 ? 2 : 0))));

	// ---- models; north is the front ----
	// box(from, to, texture, { faces: { up: {...} or false }, tilt: { at, axis, angle }, glow })
	const box = (from, to, t, { faces = {}, tilt, glow, only } = {}) => ({ from, to, ...(tilt ? { rotation: { origin: tilt.at, axis: tilt.axis || 'x', angle: tilt.angle } } : {}), ...(glow ? { light_emission: glow, shade: false } : {}),
		faces: Object.fromEntries((only || ['north', 'south', 'east', 'west', 'up', 'down']).filter(f => faces[f] !== false).map(f => {
			const w = f == 'east' || f == 'west' ? to[2] - from[2] : to[0] - from[0], h = f == 'up' || f == 'down' ? to[2] - from[2] : to[1] - from[1];
			// Pixels stay as large as those of other blocks, wherever the box is.
			const u = Math.min(((from[0] + 16) % 16 + 16) % 16, 16 - Math.min(16, w)), v = Math.min(((16 - to[1]) % 16 + 16) % 16, 16 - Math.min(16, h));
			return [f, { uv: [u, v, u + Math.min(16, w), v + Math.min(16, h)].map(n => Math.round(n * 1000) / 1000), texture: '#' + t, ...(faces[f] || {}) }];
		})) });
	const model = (textures, particle, elements, display) => ({ parent: 'minecraft:block/block', textures: { particle: B + 'museum_' + particle, ...Object.fromEntries(textures.map(t => [t, B + 'museum_' + t])) }, elements, ...(display ? { display } : {}) });
	const all = (f, names = ['north', 'south', 'east', 'west']) => Object.fromEntries(names.map(n => [n, f]));
	const same = (t, uv, r) => ({ uv, texture: '#' + t, ...(r ? { rotation: r } : {}) });

	k.block('museum_pedestal', 'Museum Pedestal', { tool: 'pickaxe', states: 'facing', recipe: { pattern: ['SWS', ' S ', 'SCS'], key: { S: ['minecraft:diorite', 'minecraft:quartz_block', 'minecraft:calcite', 'minecraft:stone'], W: '#minecraft:wool', C: 'minecraft:copper_ingot' }, count: 2 },
		model: model(['marble', 'column', 'velvet', 'cushion', 'brass', 'plate'], 'marble', [
			box([1, 0, 1], [15, 1.8, 15], 'marble'), box([2, 1.8, 2], [14, 3, 14], 'marble', { faces: { down: false } }),
			box([3, 3, 3], [13, 12, 13], 'column', { faces: { ...all({ uv: [2, 0, 12, 16] }), up: false, down: false } }),
			box([2.2, 12, 2.2], [13.8, 13, 13.8], 'marble', { faces: { up: false } }), box([1, 13, 1], [15, 14.8, 15], 'marble'),
			box([2, 14.8, 2], [14, 16, 14], 'cushion', { faces: { ...all({ uv: [2, 0, 14, 1.2] }), up: same('velvet', [2, 2, 14, 14]), down: false } }),
			...[[1.5, 1.5], [13.5, 1.5], [1.5, 13.5], [13.5, 13.5]].map(([x, z]) => box([x, 14.8, z], [x + 1, 15.7, z + 1], 'brass', { faces: { down: false } })),
			box([3.6, 5.2, 2.5], [12.4, 10.8, 3], 'plate', { faces: { north: { uv: [0, 0, 11, 6] }, south: false } }),
		]) });

	const pane = (from, to, faces) => box(from, to, 'glass', { only: faces, faces: all({ uv: [1, 1, 15, 11.5] }, faces) });
	k.block('museum_case', 'Museum Glass Case', { states: 'facing', recipe: { pattern: ['GGG', 'GWG', 'PCP'], key: { G: 'minecraft:glass', W: '#minecraft:wool', P: '#minecraft:planks', C: 'minecraft:copper_ingot' } },
		model: model(['walnut', 'base', 'case_floor', 'velvet', 'cushion', 'brass', 'plate', 'glass'], 'walnut', [
			box([0, 0, 0], [16, 1, 16], 'walnut'),
			box([.5, 1, .5], [15.5, 4.3, 15.5], 'base', { faces: { ...all({ uv: [0, 0, 16, 5] }), up: false, down: false } }),
			box([.2, 4.3, .2], [15.8, 5, 15.8], 'brass', { faces: { up: same('case_floor', [0, 0, 16, 16]) } }),
			box([4, 5, 4], [12, 6, 12], 'cushion', { faces: { ...all({ uv: [4, 0, 12, 1] }), up: same('velvet', [4, 4, 12, 12]), down: false } }),
			...[[.5, .5], [14.7, .5], [.5, 14.7], [14.7, 14.7]].map(([x, z]) => box([x, 5, z], [x + .8, 15.2, z + .8], 'brass', { faces: { up: false, down: false } })),
			box([.4, 15.2, .4], [15.6, 16, 1.4], 'brass'), box([.4, 15.2, 14.6], [15.6, 16, 15.6], 'brass'), box([.4, 15.2, 1.4], [1.4, 16, 14.6], 'brass', { faces: { north: false, south: false } }), box([14.6, 15.2, 1.4], [15.6, 16, 14.6], 'brass', { faces: { north: false, south: false } }),
			pane([1.3, 5, .9], [14.7, 15.2, .9], ['north', 'south']), pane([1.3, 5, 15.1], [14.7, 15.2, 15.1], ['north', 'south']), pane([.9, 5, 1.3], [.9, 15.2, 14.7], ['east', 'west']), pane([15.1, 5, 1.3], [15.1, 15.2, 14.7], ['east', 'west']),
			pane([1.4, 15.6, 1.4], [14.6, 15.6, 14.6], ['up', 'down']),
			box([2.6, 1.1, .1], [13.4, 3.9, .5], 'plate', { faces: { north: { uv: [0, 0, 11, 6] }, south: false } }),
		]) });

	const lying = same('gilt', [0, 0, 16, 3]), standing = same('gilt', [0, 5, 3, 15]), corner = same('gilt', [5, 5, 8, 8]);
	const bars = z => [
		box([3, 13, z], [13, 16, 16], 'gilt', { faces: { north: same('gilt', [1, 0, 11, 3]), up: same('gilt', [0, 0, 10, 1]), down: same('gilt', [0, 2, 10, 3]), east: false, west: false } }), box([3, 0, z], [13, 3, 16], 'gilt', { faces: { north: same('gilt', [1, 0, 11, 3], 180), up: same('gilt', [0, 2, 10, 3]), down: same('gilt', [0, 0, 10, 1]), east: false, west: false } }),
		box([13, 3, z], [16, 13, 16], 'gilt', { faces: { north: standing, up: false, down: false } }), box([0, 3, z], [3, 13, 16], 'gilt', { faces: { north: same('gilt', [0, 5, 3, 15], 180), up: false, down: false } }),
	];
	const display = { gui: { rotation: [10, 158, 0], translation: [1.2, 0, 0], scale: [.86, .86, .86] }, fixed: { rotation: [0, 0, 0], translation: [0, 0, -5], scale: [.8, .8, .8] }, on_shelf: { rotation: [0, 180, 0], translation: [0, 0, 5], scale: [.9, .9, .9] }, ground: { translation: [0, 3, 0], scale: [.3, .3, .3] },
		thirdperson_righthand: { rotation: [75, 225, 0], translation: [0, 2.5, 1], scale: [.36, .36, .36] }, firstperson_righthand: { rotation: [0, 200, 0], translation: [0, 2, -2], scale: [.42, .42, .42] }, firstperson_lefthand: { rotation: [0, 160, 0], translation: [0, 2, -2], scale: [.42, .42, .42] } };
	k.block('museum_frame', 'Museum Frame', { states: 'facing', recipe: { pattern: ['SSS', 'SWS', 'SCS'], key: { S: 'minecraft:stick', W: '#minecraft:wool', C: 'minecraft:copper_ingot' }, count: 2 },
		model: model(['gilt', 'velvet', 'plate', 'brass'], 'gilt', [
			box([2.4, 2.4, 15.1], [13.6, 13.6, 16], 'velvet', { faces: { south: same('gilt', [8, 8, 9, 9]), east: false, west: false, up: false, down: false } }),
			...bars(13.8),
			...[[0, 0, 180], [13, 0, 90], [0, 13, 270], [13, 13, 0]].map(([x, y, r]) => box([x, y, 13.4], [x + 3, y + 3, 16], 'gilt', { faces: { north: same('gilt', [5, 5, 8, 8], r) } })),
			box([3.6, .3, 13.1], [12.4, 2.7, 13.8], 'plate', { faces: { north: { uv: [0, 0, 11, 6] }, south: false } }),
		], display) });

	const drawers = x => [
		box([x, 1, 1.2], [x + 4, 11, 14.8], 'desk_side', { faces: { north: { uv: [0, 0, 4, 10] }, south: { uv: [0, 0, 4, 10] }, east: { uv: [4, 0, 16, 10] }, west: { uv: [4, 0, 16, 10] }, up: false } }),
		box([x - .2, 0, 1], [x + 4.2, 1, 15], 'walnut'),
		...[9.2, 6, 2.6].map(y => box([x + 1.3, y, .7], [x + 2.7, y + .6, 1.2], 'brass', { faces: { south: false } })),
	];
	const turnBook = { at: [8, 14, 5.6], axis: 'y', angle: -8 };
	k.block('museum_desk', 'Museum Desk', { states: 'facing', recipe: { pattern: ['CBC', 'PPP', 'P P'], key: { C: 'minecraft:copper_ingot', B: 'minecraft:book', P: '#minecraft:planks' } },
		model: model(['walnut', 'desk_top', 'desk_side', 'brass', 'book', 'lamp', 'gilt'], 'walnut', [
			box([0, 12.4, 0], [16, 14, 16], 'walnut', { faces: { up: same('desk_top', [0, 0, 16, 16]) } }), box([.5, 11, .5], [15.5, 12.4, 15.5], 'walnut', { faces: { up: false } }), box([.4, 11.9, .4], [15.6, 12.2, 15.6], 'brass', { faces: { up: false, down: false } }),
			...drawers(1), ...drawers(11),
			box([5, 2, 12], [11, 11, 13], 'desk_side', { faces: { north: { uv: [4, 0, 10, 9] }, south: { uv: [4, 0, 10, 9] } } }),
			// The guest book, open, a little askew.
			box([3.6, 14, 2.4], [12.4, 14.3, 8.8], 'book', { tilt: turnBook, faces: all({ uv: [0, 8, 9, 8.6] }, ['north', 'south', 'east', 'west', 'up']) }),
			box([4, 14.3, 2.8], [8, 14.9, 8.4], 'book', { tilt: turnBook, faces: { ...all({ uv: [0, 6, 6, 7] }), up: { uv: [12, 6, 6, 0] }, down: false } }), box([8, 14.3, 2.8], [12, 14.8, 8.4], 'book', { tilt: turnBook, faces: { ...all({ uv: [0, 6, 6, 7] }), up: { uv: [6, 6, 0, 0] }, down: false } }),
			// The ribbon between the pages.
			box([7.7, 14.92, 1.6], [8.2, 14.94, 8.6], 'book', { tilt: turnBook, only: ['up'], faces: { up: { uv: [13, 9, 14, 15] } } }),
			// Bell, ink and quill, a rolled map.
			box([12.3, 14, 10], [14.9, 14.5, 12.6], 'lamp', { faces: all({ uv: [10, 0, 13, 1] }, ['north', 'south', 'east', 'west']) , }), box([12.6, 14.5, 10.3], [14.6, 15.3, 12.3], 'brass'), box([12.9, 15.3, 10.6], [14.3, 15.8, 12], 'brass'), box([13.4, 15.8, 11.1], [13.8, 16.2, 11.5], 'lamp', { faces: all({ uv: [10, 0, 11, 1] }, ['north', 'south', 'east', 'west', 'up']) }),
			box([13.3, 14, 6.6], [14.7, 15.1, 8], 'lamp', { faces: all({ uv: [10, 0, 13, 3] }, ['north', 'south', 'east', 'west', 'up']) }),
			box([13.6, 14.8, 7.3], [14.6, 19.2, 7.3], 'lamp', { only: ['north', 'south'], tilt: { at: [14, 14.8, 7.3], axis: 'z', angle: -22.5 }, faces: all({ uv: [10, 7, 12, 16] }, ['north', 'south']) }),
			box([5.8, 14, 11.4], [10.8, 15.1, 12.5], 'book', { faces: all({ uv: [0, 6, 8, 7] }, ['north', 'south', 'east', 'west', 'up', 'down']) }), box([8, 13.95, 11.3], [8.6, 15.2, 12.6], 'book', { faces: all({ uv: [13, 9, 14, 10] }, ['north', 'south', 'up']) }),
			// The banker's lamp.
			box([1.4, 14, 11], [4.2, 14.6, 13.6], 'brass'), box([2.5, 14.6, 12.6], [3.1, 18, 13.2], 'brass', { faces: { down: false } }),
			box([.5, 17.4, 10.4], [5.1, 18.7, 13.4], 'lamp', { glow: 12, faces: { ...all({ uv: [0, 0, 9, 4] }), up: { uv: [0, 0, 9, 3] }, down: { uv: [0, 4, 9, 11] } } }), box([1.1, 18.7, 11], [4.5, 19.3, 12.8], 'lamp', { glow: 12, faces: { ...all({ uv: [0, 0, 9, 2] }), up: { uv: [1, 0, 7, 2] }, down: false } }),
			box([2.5, 19.3, 11.6], [3.1, 19.8, 12.2], 'brass', { faces: { down: false } }),
		]) });

	// The chest. Shut: a lid of three steps, iron bands and a padlock. Open: the lid leans against its back.
	const band = x => [box([x, 0, 1.7], [x + 1.6, 8.6, 14.3], 'iron', { faces: { up: false } }), box([x, 8.6, 1.7], [x + 1.6, 11, 14.3], 'iron', { faces: { down: false } }), box([x, 11, 2.7], [x + 1.6, 12.5, 13.3], 'iron', { faces: { down: false } }), box([x, 12.5, 4.3], [x + 1.6, 13.2, 11.7], 'iron', { faces: { down: false } })];
	const shut = [
		box([1, 0, 2], [15, 8.4, 14], 'chest', { faces: { up: false } }), box([1, 8.4, 2], [15, 10.8, 14], 'chest'), box([1, 10.8, 3], [15, 12.3, 13], 'chest', { faces: { down: false } }), box([1, 12.3, 4.6], [15, 13, 11.4], 'chest', { faces: { down: false } }),
		box([.8, 8, 1.8], [15.2, 8.7, 14.2], 'iron', { faces: { up: { uv: [0, 0, 16, 13] } } }), ...band(2.8), ...band(11.6),
		box([.8, 0, 1.8], [2, 2.2, 14.2], 'iron'), box([14, 0, 1.8], [15.2, 2.2, 14.2], 'iron'),
		box([6.8, 8.2, 1.5], [9.2, 10.4, 2], 'iron', { faces: { south: false } }), box([7, 7.4, .9], [7.5, 9.2, 1.3], 'iron'), box([8.5, 7.4, .9], [9, 9.2, 1.3], 'iron'), box([7, 9, .9], [9, 9.5, 1.3], 'iron'),
		box([6.4, 4.6, .5], [9.6, 7.8, 1.7], 'lock', { faces: { north: { uv: [0, 0, 6, 6] }, ...all({ uv: [8, 8, 10, 12] }, ['east', 'west']), ...all({ uv: [8, 8, 12, 10] }, ['up', 'down']), south: false } }),
	];
	const open = [
		box([1, 0, 2], [15, 8.4, 3.2], 'chest', { faces: { south: same('lining', [1, 0, 15, 8]) } }), box([1, 0, 12.8], [15, 8.4, 14], 'chest', { faces: { north: same('lining', [1, 0, 15, 8]) } }),
		box([1, 0, 3.2], [2.2, 8.4, 12.8], 'chest', { faces: { north: false, south: false, east: same('lining', [1, 0, 11, 8]) } }), box([13.8, 0, 3.2], [15, 8.4, 12.8], 'chest', { faces: { north: false, south: false, west: same('lining', [1, 0, 11, 8]) } }),
		box([2.2, 0, 3.2], [13.8, 3, 12.8], 'chest', { only: ['up', 'down'], faces: { up: same('lining', [2, 6, 14, 16]) } }),
		// The cloth hangs over the edge.
		box([1.6, 8.4, 1.8], [14.4, 8.8, 3.4], 'lining', { faces: { up: { uv: [1, 0, 14, 2] } } }), box([5, 6.4, 1.75], [11, 8.4, 2], 'lining', { faces: { north: { uv: [5, 2, 11, 4] }, south: false, up: false } }), box([6.4, 5.4, 1.76], [9.6, 6.4, 2], 'lining', { faces: { north: { uv: [6, 4, 9, 5] }, south: false, up: false } }),
		...[2.8, 11.6].flatMap(x => [box([x, 0, 1.7], [x + 1.6, 8.6, 2.2], 'iron'), box([x, 0, 13.8], [x + 1.6, 8.6, 14.3], 'iron')]),
		box([.8, 0, 1.8], [2, 2.2, 14.2], 'iron'), box([14, 0, 1.8], [15.2, 2.2, 14.2], 'iron'),
		// The lid, seen from inside: a frame of wood around the cloth.
		box([1, 8.6, 12.6], [15, 19.4, 14.2], 'chest', { faces: { north: same('chest', [1, 0, 15, 11]) } }), box([2, 9.4, 12.5], [14, 18.6, 12.6], 'lining', { faces: { north: { uv: [2, 0, 14, 9] } }, only: ['north'] }), box([1, 9.4, 14.2], [15, 18.6, 15.2], 'chest'), box([1, 10.8, 15.2], [15, 17.2, 15.8], 'chest'),
		...[2.8, 11.6].flatMap(x => [box([x, 8.8, 12.35], [x + 1.6, 19.6, 12.6], 'iron'), box([x, 19.2, 12.4], [x + 1.6, 19.6, 14.4], 'iron'), box([x, 8.8, 15.7], [x + 1.6, 18.8, 16], 'iron')]),
		box([6.8, 18.4, 12.2], [9.2, 20, 12.6], 'iron'),
	];
	const T = ['chest', 'iron', 'lock', 'lining'];
	k.put(k.A + 'models/block/museum_treasure_chest_locked.json', model(T, 'chest', shut));
	const turned = { north: 0, east: 90, south: 180, west: 270 }, variants = {};
	for (const [f, y] of Object.entries(turned)) for (const l of [true, false]) variants[`facing=${f},locked=${l}`] = { model: B + 'museum_treasure_chest' + (l ? '_locked' : ''), ...(y ? { y } : {}) };
	k.block('museum_treasure_chest', 'Treasure Chest', { model: model(T, 'chest', open), states: { variants }, item: k.itemModel('block/museum_treasure_chest_locked'), recipe: { pattern: ['IPI', 'ICI'], key: { I: 'minecraft:iron_ingot', P: 'minecraft:paper', C: 'minecraft:chest' } } });

	// No boss breaks into the museum or digs up a treasure.
	for (const b of ['museum_pedestal', 'museum_case', 'museum_frame', 'museum_desk', 'museum_treasure_chest']) for (const t of ['wither_immune', 'dragon_immune']) k.tag('minecraft', 'block/' + t, 'season:' + b);

	// ---- the map as a thing in the hand ----
	k.texture('item', 'museum_treasure_map', 16, 16, g => {
		const P = PAPER, rows = ['................', '..lLLLLLLLLl....', '.dsSSSSSSSSSd...', '.dLLLLLLLLLLd...', '..pwwPPPPPPq....', '..pwwwPPtPPq....', '..PPwwPtTtPq....', '..pPPPrPTPPq....', '..pPPPPrPPPq....', '..PPPPPPxrXq....', '..pTPPPPPXPq....', '..ptPPPPxPXq....', '..dLLLLLLLLLLd..', '..dSSSSSSSSSsd..', '...lLLLLLLLLl...', '................'];
		const C = { p: tone(P, -2), P: tone(P, 0), q: tone(P, -5), l: tone(P, -3), L: tone(P, 3), s: tone(P, -4), S: tone(P, -2), d: tone('#8a6a3c', -2), w: mix(P, '#4f8a96', .75), t: mix(P, '#5f7a3a', .8), T: mix(P, '#3f5a2a', .9), r: hex('#9c4a2a'), x: hex('#b02a1c'), X: hex('#d23a26') };
		rows.forEach((r, y) => [...r].forEach((c, x) => { if (C[c]) g.set(x, y, c == 'P' && (x * 7 + y * 5) % 11 == 0 ? tone(P, -1) : C[c]); }));
		g.outline(hex('#4a3318'));
	});
	k.item('museum_treasure_map', 'Treasure Map');

	// ---- pictures in the menus ----
	const cell = (g, c, light) => g.rect(0, 0, 20, 20, (x, y) => { const e = Math.min(x, y, 19 - x, 19 - y); return e == 0 ? hex('#0d0906') : e == 1 ? tone(BRASS, light ? (y == 1 || x == 1 ? 2 : -5) : -9) : tone(c, (light ? Math.round(3 - Math.hypot(x - 9.5, y - 7) * .55) : e == 2 ? -3 : 0) + ((x + y) % 2 ? 0 : -1)); });
	k.texture('gui/museum', 'velvet', 20, 20, g => cell(g, '#6b2028', true));
	k.texture('gui/museum', 'niche', 20, 20, g => { cell(g, '#2a2019', false); g.rect(2, 2, 16, 16, (x, y) => tone('#2a2019', y == 0 ? -4 : x == 0 ? -2 : y == 15 ? 2 : 0)); });
	// A lit showcase for one large thing.
	k.texture('gui/museum', 'showcase', 74, 74, g => {
		g.rect(0, 0, 74, 74, (x, y) => { const e = Math.min(x, y, 73 - x, 73 - y); if (e < 4) return tone(WALNUT, (y < 4 && y <= x && y <= 73 - x ? 3 : x < 4 ? 1 : x > 69 ? -3 : -5) + (e == 0 ? -5 : 0) + ((x * 3 + y * 7) % 13 == 0 ? -1 : 0)); if (e == 4) return tone(BRASS, y == 4 || x == 4 ? 4 : -4);
			const cone = Math.abs(x - 36.5) < 10 + (y - 5) * .36, l = clamp(1 - (y - 5) / 80, 0, 1) * (cone ? 1 : .35), floor = y > 58;
			const c = floor ? tone('#4a2a20', (y == 59 ? 5 : 0) - (y - 59) * .5 + (cone ? 3 : 0)) : mix('#24100f', '#7d2a30', l * .8 + .1);
			return tone(c, (floor ? 0 : ((x + y) % 8 == 0 || (x - y + 80) % 8 == 0) ? -2 : 0) + (cone && Math.abs(Math.abs(x - 36.5) - (10 + (y - 5) * .36)) < 1 ? -1 : 0)); });
		// The little lamp that lights it.
		g.rect(32, 5, 10, 2, (x, y) => tone(BRASS, y ? -2 : 3)); g.rect(34, 7, 6, 1, () => hex('#fff2c0'));
		// The shadow of what stands there.
		g.rect(14, 58, 46, 6, (x, y) => { const d = Math.hypot((x - 22.5) / 23, (y - 2.5) / 3.2); return d < 1 ? mix(g.get(14 + x, 58 + y), '#120806', .55 * (1.15 - d)) : g.get(14 + x, 58 + y); });
	});
	const medal = (c, n) => k.texture('gui/museum', 'medal_' + n, 16, 16, g => {
		for (let y = 0; y < 7; y++) for (let x = 0; x < 3; x++) { g.set(3 + x + (y >> 1), y, x == 1 ? hex('#e8dcc0') : tone('#a8342a', y > 4 ? -2 : 1)); g.set(12 - x - (y >> 1), y, x == 1 ? hex('#cfc3a6') : tone('#a8342a', -3)); }
		g.disc(7.5, 10, 5.3, (x, y) => tone(c, Math.round(-(x + y) * .75) + (Math.hypot(x, y) > 4.3 ? (x + y < 0 ? 3 : -4) : 0)));
		const D = { 1: ['.#.', '##.', '.#.', '.#.', '###'], 2: ['##.', '..#', '.#.', '#..', '###'], 3: ['##.', '..#', '##.', '..#', '##.'] }[n];
		D.forEach((r, y) => [...r].forEach((p, x) => { if (p == '#') { g.set(6 + x, 8 + y, tone(c, -10)); } }));
		g.outline(hex('#1a100a'));
	});
	medal('#e0b040', 1); medal('#b8bcc2', 2); medal('#b87840', 3);
	k.texture('gui/museum', 'seal', 16, 16, g => {
		// Dark wax with an uneven rim that the stamp has pushed up, and a pressed star that catches the light at its lower right.
		const R = a => 6.9 + .5 * Math.sin(a * 5 + 1) + .35 * Math.sin(a * 3), STAR = ['...#...', '...#...', '#######', '.#####.', '..###..', '.##.##.', '.#...#.'];
		const star = (x, y) => STAR[y - 4]?.[x - 4] == '#';
		g.rect(0, 0, 16, 16, (x, y) => {
			const dx = x - 7.5, dy = y - 7.5, d = Math.hypot(dx, dy), r = R(Math.atan2(dy, dx)), lit = dx + dy < 0;
			if (d > r) return 0;
			if (star(x, y)) return hex('#5a0e0a');
			if (star(x, y - 1)) return hex('#d2493a');
			return d > r - 1.1 ? hex(lit ? '#e0604c' : '#8a1a12') : d > r - 2 ? hex(lit ? '#c4342a' : '#a02018') : hex('#b3281e');
		});
		g.outline(hex('#3a0c08'));
	});
	k.texture('gui/museum', 'seal_empty', 16, 16, g => { for (let i = 0; i < 40; i++) if (i % 5 < 3) { const a = i * Math.PI / 20; g.set(Math.round(7.5 + 6 * Math.cos(a)), Math.round(7.5 + 6 * Math.sin(a)), hex('#5c4a38')); } ['...#...', '..##...', '#######', '.#####.', '..###..', '.##.##.', '.#...#.'].forEach((r, y) => [...r].forEach((p, x) => { if (p == '#') g.set(4 + x, 4 + y, hex('#33271c')); })); });
	// The treasure chest for lists, 24 x 24.
	const chest = (name, isOpen) => k.texture('gui/museum', name, 24, 24, g => {
		const wood = (x, y, w, h, s = 0) => g.rect(x, y, w, h, (i, j) => tone(OLD, s + (j % 4 == 0 ? 2 : j % 4 == 3 ? -6 : (i * 5 + j * 3) % 7 == 0 ? -2 : 0)));
		const iron = (x, y, w, h) => g.rect(x, y, w, h, (i, j) => tone(IRON, i == 0 ? 6 : i == w - 1 ? -4 : 1));
		if (isOpen) {
			wood(3, 1, 18, 9, -2); g.rect(4, 2, 16, 8, (x, y) => tone('#7c2a26', Math.round(2 * Math.sin(x * .9)) - (y > 5 ? 3 : 0))); iron(5, 1, 2, 9); iron(17, 1, 2, 9);
			g.rect(3, 10, 18, 3, () => tone('#3a120e', -2));
			// Gold up to the edge.
			for (let x = 4; x < 20; x++) { const h = 2 + Math.round(1.6 * Math.sin((x - 4) / 15 * Math.PI) + rnd()); for (let y = 0; y < h; y++) g.set(x, 12 - y, tone('#e0b040', y == h - 1 ? 4 : pick([0, -2, 2, -4]))); }
			g.set(8, 9, hex('#e8fbff')); g.set(8, 10, hex('#7fd6d0')); g.set(14, 9, hex('#d8453a')); g.set(15, 9, hex('#ff9a86'));
			wood(3, 13, 18, 9); iron(5, 13, 2, 9); iron(17, 13, 2, 9); g.rect(3, 13, 18, 1, () => tone(IRON, 2));
		} else {
			g.rect(4, 5, 16, 1, i => tone(OLD, 3)); wood(3, 6, 18, 6, 1); wood(3, 13, 18, 9); g.rect(3, 12, 18, 2, (x, y) => tone(IRON, y ? -4 : 3)); iron(5, 5, 2, 17); iron(17, 5, 2, 17);
			g.rect(10, 11, 4, 5, (x, y) => tone(BRASS, y == 0 || x == 0 ? 4 : x == 3 || y == 4 ? -5 : 1)); g.set(11, 13, hex('#1a120a')); g.set(12, 13, hex('#1a120a')); g.set(11, 14, hex('#1a120a'));
		}
		g.outline(hex('#1a100a'));
	});
	chest('chest_shut', false); chest('chest_open', true);

	// The museum everybody imagines, in the evening.
	const temple = (g, x0, y0, w, cols, stone, steep = .17) => {
		const mid = x0 + w / 2 - .5, roof = Math.round(w * steep), colH = Math.round(w * .3), y1 = y0 + roof, y2 = y1 + 4;
		for (let y = 0; y < roof; y++) { const half = (y + 1) * (w / 2) / roof; for (let x = Math.ceil(mid - half); x <= mid + half; x++) { const edge = Math.abs(x - mid) > half - 2.6 || y == roof - 1; g.set(x, y0 + y, tone(stone, edge ? (x < mid ? 4 : 1) : -5 + (x + y) % 2)); } }
		g.rect(x0, y1, w, 4, (x, y) => tone(stone, y == 0 ? 4 : y == 3 ? -7 : x % 4 == 1 && y == 2 ? -4 : 0));
		g.rect(x0 + 2, y2, w - 4, colH, (x, y) => tone('#3a2a2c', y < 3 ? -3 : 0));
		const gap = (w - 4) / cols;
		for (let c = 0; c < cols; c++) { const cw = Math.max(3, Math.round(gap * .5)), x = Math.round(x0 + 2 + gap * c + (gap - cw) / 2); g.rect(x, y2, cw, colH, (i, j) => tone(stone, i == 0 ? 4 : i == cw - 1 ? -6 : i % 2 ? -1 : 1)); g.rect(x - 1, y2, cw + 2, 1, () => tone(stone, 3)); g.rect(x - 1, y2 + colH - 1, cw + 2, 1, () => tone(stone, 1)); }
		return { mid, y2, colH, bottom: y2 + colH, gap };
	};
	k.texture('gui/museum', 'house', 128, 72, g => {
		const STONE = '#d8cbb0';
		// Evening sky in bands, the first stars, a hill with the town's lights.
		g.rect(0, 0, 128, 72, (x, y) => { const t = clamp((y + ((x + y) % 2 ? .8 : -.8)) / 52, 0, 1); return t < .5 ? mix('#232a4a', '#6a4a6a', t * 2) : mix('#6a4a6a', '#e0935a', t * 2 - 1); });
		for (let n = 0; n < 26; n++) g.set(rnd() * 128 | 0, rnd() * 22 | 0, mix('#232a4a', '#fff6d8', .4 + rnd() * .5));
		g.disc(110, 12, 5, (x, y) => Math.hypot(x + 2.4, y + 1) < 4.4 ? g.get(110 + x, 12 + y) : hex('#fbeecb'));
		for (let x = 0; x < 128; x++) { const h = 45 + Math.round(4 * Math.sin(x * .05 + 1) + 2 * Math.sin(x * .17)); for (let y = h; y < 72; y++) g.set(x, y, tone('#3c3a4a', y == h ? 2 : -1)); if (x % 9 == 4 && (x < 22 || x > 106)) g.set(x, h + 3, hex('#ffcf7a')); }
		const t = temple(g, 24, 6, 80, 6, STONE);
		// Light behind the columns, the door, two banners.
		for (let y = t.y2; y < t.bottom; y++) for (let x = 27; x < 101; x++) { const c = g.get(x, y); if (c && c[0] < 90) g.set(x, y, mix(c, '#ffb648', clamp(.62 - Math.abs(x - t.mid) / 62 - (t.bottom - y) / 90, 0, 1))); }
		const door = Math.round(t.mid) - 4; g.rect(door, t.bottom - 15, 9, 15, (x, y) => x == 0 || x == 8 || y == 0 ? tone(BRASS, y == 0 ? 3 : x ? -3 : 2) : hex('#fff0b8')); g.rect(door + 4, t.bottom - 14, 1, 14, () => tone(BRASS, -2));
		// A banner in the gap on each side of the middle ones.
		for (const c of [1, 4]) { const x = Math.round(26 + t.gap * c + t.gap) - (c == 1 ? 3 : 4) - (c == 4 ? Math.round(t.gap) : 0); g.rect(x, t.y2 + 2, 5, 14, (i, j) => j == 13 && i % 2 ? 0 : tone('#b3352a', i == 0 ? 3 : i == 4 ? -4 : 0)); for (let j = 13; j < 14; j++) for (const i of [1, 3]) g.set(x + i, t.y2 + 2 + j, mix('#3a2a2c', '#ffb648', .25)); g.set(x + 2, t.y2 + 6, tone(BRASS, 5)); g.set(x + 1, t.y2 + 7, tone(BRASS, 2)); g.set(x + 2, t.y2 + 7, tone(BRASS, 5)); g.set(x + 3, t.y2 + 7, tone(BRASS, 2)); g.set(x + 2, t.y2 + 8, tone(BRASS, 1)); }
		// A round picture in the gable, a flag on top.
		g.disc(t.mid, 14, 2.9, (x, y) => tone(BRASS, x + y < 0 ? 4 : -3)); g.set(63, 13, hex('#fff6d8'));
		g.line(63, 0, 63, 6, tone('#8a7a60', 0)); g.rect(64, 0, 7, 4, (x, y) => tone('#b3352a', (x % 4 < 2 ? 2 : -2) - (y == 3 ? 2 : 0)));
		// Steps, each a bit wider, with a red carpet.
		for (let s = 0; s < 5; s++) { const y = t.bottom + s * 2, w = 84 + s * 5, x = Math.round(t.mid - w / 2); g.rect(x, y, w, 2, (i, j) => tone(STONE, j ? -7 - s * .5 : 2 - s * .5)); const c = 11 + s * 2; g.rect(Math.round(t.mid) - (c >> 1), y, c, 2, (i, j) => tone('#9c2b2a', j ? -5 : i == 0 || i == c - 1 ? 6 : 1)); }
		g.rect(0, t.bottom + 10, 128, 72 - t.bottom - 10, (x, y) => tone('#4a4a38', Math.round(1.5 * Math.sin(x * .3 + y)) - y * .4 + pick([0, 0, 1, -1])));
		// Round trees and lanterns on both sides.
		for (const x of [9, 119]) { g.rect(x - 1, 50, 2, 12, i => tone('#4a3020', i ? -2 : 1)); g.disc(x - .5, 43, 8.4, (i, j) => tone('#3f5a35', Math.round(-(i + j) * .45) + ((i * 7 + j * 3 & 3) == 0 ? -3 : (i * 3 + j * 5 & 3) == 0 ? 2 : 0))); }
		for (const x of [21, 106]) { g.rect(x, 47, 1, 15, () => hex('#2a2420')); g.rect(x - 1, 43, 3, 4, (i, j) => hex(j == 0 ? '#2a2420' : i == 1 ? '#fff6c8' : '#ffc860')); for (let y = 40; y < 52; y++) for (let i = -5; i < 7; i++) { const d = Math.hypot(i, y - 45); if (d > 1.8 && d < 6) { const c = g.get(x + i, y); if (c) g.set(x + i, y, mix(c, '#ffc860', .26 * (1 - d / 6))); } } }
	});
	k.appIcon('museum', '#8a3a3a', g => {
		const S = '#efe4cc', t = temple(g, 5, 4, 22, 4, S, .3);
		g.rect(14, t.bottom - 5, 4, 5, (x, y) => hex(x == 0 || x == 3 || y == 0 ? '#c39a48' : '#fff0b8'));
		g.rect(4, t.bottom, 24, 2, (x, y) => tone(S, y ? -6 : 2)); g.rect(3, t.bottom + 2, 26, 2, (x, y) => tone(S, y ? -8 : 0));
		g.rect(5, t.bottom + 4, 24, 1, () => tone('#8a3a3a', -7));
		g.rect(15, 7, 2, 2, (x, y) => tone(BRASS, x + y ? -1 : 4));
	});
};
