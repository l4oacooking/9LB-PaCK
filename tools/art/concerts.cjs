// Part "concerts": posters, tickets, the ticket gate, the tour truck and the app icon.
module.exports = k => {
	const { hex, tone, rnd, pick, WALNUT, WALNUT_DARK, BRASS, CREAM, RED, INK, IRON } = k;
	const C = c => Array.isArray(c) ? c : hex(c), mix = (a, b, t) => { a = C(a); b = C(b); t = Math.max(0, Math.min(1, t)); return [0, 1, 2].map(i => a[i] + (b[i] - a[i]) * t).concat(255); };
	const add = (a, b, t) => { a = C(a); b = C(b); return [0, 1, 2].map(i => Math.min(255, a[i] + b[i] * t)).concat(255); };
	/** A step between two tones that is broken up like on old prints. */
	const dither = (x, y, t) => t + ((x + y) % 2 ? .06 : -.06) + ((x % 2) - .5) * .04;
	const each = (g, x0, y0, w, h, f) => { for (let y = y0; y < y0 + h; y++) for (let x = x0; x < x0 + w; x++) { const c = f(x, y); if (c) g.set(x, y, c); } };

	// ---- posters: 32 x 64, the upper 41 rows are the picture, below is a calm place for the date ----
	const steps = (t, n) => Math.round(t * n) / n;
	const star = (g, rows, x0, y0, h) => rows.forEach((r, y) => [...r].forEach((c, x) => { if (c == '#') g.set(x0 + x, y0 + y, tone(h, y < 3 ? 4 - (x > r.length / 2 ? 1 : 0) : y > 4 ? -2 : 1)); }));
	/** People seen from behind, some with their arms up. */
	const crowd = (g, base, colour, rim, seeds) => seeds.forEach(([x, y, r, arms]) => {
		g.disc(x, y, r, (dx, dy) => dy < -r + 1 ? C(rim) : C(colour)); each(g, x - r - 1, y + Math.ceil(r), r * 2 + 3, base - y, () => C(colour));
		if (arms & 1) { g.line(x - r - 1, y + 2, x - r - 1, y - 4, colour); g.set(x - r - 1, y - 5, rim); } if (arms & 2) { g.line(x + r + 1, y + 2, x + r + 1, y - 3, colour); g.set(x + r + 1, y - 4, rim); }
	});
	const edge = (g, light, dark) => { for (let i = 0; i < g.w; i++) { g.set(i, 0, mix(g.get(i, 0), light, .35)); g.set(i, g.h - 1, mix(g.get(i, g.h - 1), dark, .5)); } for (let i = 1; i < g.h - 1; i++) { g.set(0, i, mix(g.get(0, i), light, .18)); g.set(g.w - 1, i, mix(g.get(g.w - 1, i), dark, .35)); } };

	// 0: a band in crossing spotlights.
	k.texture('entity/concerts', 'poster_0', 32, 64, g => {
		each(g, 0, 0, 32, 64, (x, y) => y < 41 ? mix('#150b2c', '#5b2a7e', steps(dither(x, y, y / 40), 7)) : mix('#1d1032', '#120920', steps(dither(x, y, (y - 41) / 23), 4)));
		const beams = [[4, 21, '#ffd56a'], [12, 5, '#ff6fb0'], [20, 27, '#6fe0ff'], [28, 11, '#ffd56a']];
		each(g, 0, 6, 32, 30, (x, y) => { let c = g.get(x, y), hit = 0; for (const [ox, tx, col] of beams) { const t = (y - 5) / 30, mid = ox + (tx - ox) * t, far = Math.abs(x - mid) / (.7 + t * 3.6); if (far < 1) { c = add(c, col, (far < .5 ? .5 : .28) * (1 - t * .55)); hit++; } } return hit ? c : 0; });
		each(g, 0, 1, 32, 4, (x, y) => y == 1 || y == 4 ? tone(IRON, y == 1 ? 1 : -4) : (x + y * 2) % 4 == 0 || (x - y * 2 + 8) % 4 == 0 ? tone(IRON, -3) : 0);
		beams.forEach(([x, , col]) => { g.rect(x - 1, 5, 3, 2, tone('#3a3542', 0)); g.set(x - 1, 5, tone('#3a3542', 4)); g.set(x, 7, mix(col, '#ffffff', .6)); });
		const dark = '#0d0618', rim = '#ffd9a0';
		// Singer with microphone, guitarist, drummer.
		g.rect(15, 19, 3, 3, dark); g.set(15, 18, rim); g.set(16, 18, rim); g.rect(14, 22, 5, 6, dark); g.line(19, 23, 20, 20, dark); g.set(20, 19, rim); g.rect(14, 28, 2, 5, dark); g.rect(17, 28, 2, 5, dark); g.set(14, 22, rim);
		g.line(12, 21, 12, 32, '#8d8598'); g.set(13, 21, '#e8e0f0'); g.set(12, 20, '#e8e0f0');
		g.rect(6, 21, 3, 3, dark); g.set(6, 20, rim); g.set(7, 20, rim); g.rect(5, 24, 5, 5, dark); g.rect(5, 29, 2, 4, dark); g.rect(8, 29, 2, 4, dark); g.line(3, 28, 11, 24, '#d9862f'); g.rect(3, 27, 3, 3, '#b0561f'); g.set(4, 28, '#ffd9a0');
		g.disc(26, 30, 3, (x, y) => Math.hypot(x, y) > 2.2 ? C('#e0b040') : C('#7a2430')); g.rect(24, 25, 5, 2, '#c8412f'); g.rect(22, 23, 3, 1, '#ffe08a'); g.rect(28, 22, 3, 1, '#ffe08a'); g.rect(25, 20, 3, 4, dark); g.set(25, 19, rim); g.set(26, 19, rim);
		each(g, 0, 33, 32, 3, (x, y) => y == 33 ? tone('#b07a4a', x % 5 == 0 ? -2 : 1) : tone('#4a2a3a', y == 34 ? 0 : -3));
		crowd(g, 46, '#090412', '#7a4aa8', [[3, 38, 2, 2], [10, 39, 2, 3], [16, 38, 2, 0], [22, 39, 2, 1], [29, 38, 2, 1]]);
		each(g, 0, 41, 32, 23, (x, y) => y == 41 ? tone('#e0b040', x % 7 == 0 ? 3 : 0) : y == 42 ? hex('#7a5a1c') : mix('#1d1032', '#120920', steps(dither(x, y, (y - 43) / 20), 4)));
		edge(g, '#ffffff', '#000000');
	});
	// 1: an old print with a record like a rising sun.
	k.texture('entity/concerts', 'poster_1', 32, 64, g => {
		each(g, 0, 0, 32, 64, (x, y) => { const a = Math.atan2(y - 21, x - 15.5), ray = Math.floor((a / Math.PI + 1) * 11) % 2; return y > 40 ? tone('#ecdcb4', rnd() < .12 ? -1 : 0) : ray ? tone('#e9a23b', rnd() < .15 ? -1 : 0) : tone('#d8562f', rnd() < .15 ? -1 : 0); });
		g.disc(15.5, 21, 14.2, () => hex('#ecdcb4'));
		g.disc(15.5, 21, 13.2, (x, y) => { const r = Math.hypot(x, y), a = Math.atan2(y, x), shine = Math.max(0, Math.cos(2 * (a + .8))) ** 6; return add(tone('#1c1613', Math.floor(r) % 2 ? 1 : -1), '#c9b48a', shine * (.18 + (Math.floor(r) % 2) * .14)); });
		g.disc(15.5, 21, 5.2, (x, y) => tone('#c8412f', y < -2 ? 2 : y > 2 ? -2 : 0)); g.disc(15.5, 21, 3.6, (x, y) => tone('#e9c25a', y < -1 ? 2 : y > 1 ? -1 : 0)); g.disc(15.5, 21, 1, () => hex('#2a1a0c'));
		// The arm of the player, from the corner to the record.
		g.disc(27, 6, 2.6, (x, y) => tone(BRASS, y < 0 ? 4 : x > 1 ? -4 : -1)); g.set(27, 6, INK); for (let i = 0; i <= 11; i++) { const x = 27 - Math.max(0, i - 6), y = 7 + i; g.set(x, y, '#fff0c0'); g.set(x + 1, y, '#a08040'); } g.rect(20, 18, 3, 3, (x, y) => tone('#d8d0c0', y == 0 ? 2 : -3)); g.set(20, 21, '#ffffff');
		// Notes that fly out of it.
		[[4, 5], [6, 33]].forEach(([x, y]) => { g.rect(x, y, 1, 5, '#2a1a0c'); g.rect(x + 3, y - 1, 1, 5, '#2a1a0c'); g.rect(x, y - 1, 4, 1, '#2a1a0c'); g.set(x - 1, y + 4, '#2a1a0c'); g.set(x + 2, y + 3, '#2a1a0c'); g.set(x - 1, y + 5, '#2a1a0c'); g.set(x, y + 5, '#2a1a0c'); g.set(x + 2, y + 4, '#2a1a0c'); g.set(x + 3, y + 4, '#2a1a0c'); });
		each(g, 0, 39, 32, 3, (x, y) => y == 39 ? hex('#d8562f') : y == 40 ? hex('#ecdcb4') : hex('#e9a23b'));
		edge(g, '#ffffff', '#6b4a2a');
	});
	// 2: a neon city at night with a sound wave.
	k.texture('entity/concerts', 'poster_2', 32, 64, g => {
		each(g, 0, 0, 32, 64, (x, y) => y < 41 ? mix('#070b22', '#3b1a5e', steps(dither(x, y, y / 34), 6)) : mix('#0b1030', '#070918', steps(dither(x, y, (y - 41) / 22), 4)));
		[[3, 3], [9, 7], [14, 2], [21, 5], [27, 3], [30, 9], [6, 12], [24, 11]].forEach(([x, y]) => g.set(x, y, '#cfe6ff'));
		// A striped sun behind the houses.
		g.disc(16, 19, 9, (x, y) => y > 0 && y % 3 == 1 ? 0 : mix('#ffe36a', '#ff3f9a', (y + 9) / 16));
		each(g, 7, 10, 19, 19, (x, y) => g.get(x, y) || mix('#070b22', '#3b1a5e', y / 34));
		[[0, 14], [4, 20], [8, 12], [12, 17], [16, 23], [20, 13], [24, 18], [28, 10]].forEach(([x, top], i) => each(g, x, top, 4, 32 - top, (px, y) => { if (px == x + 3) return hex('#0b0f2c'); const up = (31 - y) % 3; if (up == 2) return hex('#0b0f2c'); const h = (31 - y) / 21; return tone(h < .4 ? mix('#1f7fd0', '#27d8ff', h / .4) : h < .7 ? mix('#27d8ff', '#b46aff', (h - .4) / .3) : mix('#b46aff', '#ff4fb4', (h - .7) / .3), (px == x ? 2 : px == x + 2 ? -3 : 0) + (up ? 0 : -2)); }));
		// Their peaks float above them.
		[[0, 11], [4, 17], [8, 9], [12, 13], [16, 20], [20, 10], [24, 15], [28, 7]].forEach(([x, y]) => g.rect(x, y, 3, 1, '#ffb0e0'));
		// The street of light, running away from the viewer.
		each(g, 0, 32, 32, 9, (x, y) => { const d = y - 31, vx = (x - 15.5) / d; return y == 32 || y == 34 || y == 37 ? hex('#ff4fb4') : Math.abs(((vx + 20) % 1.9) - .95) > .95 - .5 / d ? hex('#b43a9a') : hex('#170c34'); });
		each(g, 0, 41, 32, 2, (x, y) => y == 41 ? hex('#7df0ff') : hex('#1f6f92'));
		edge(g, '#7df0ff', '#000000');
	});
	// 3: an evening at the sea.
	k.texture('entity/concerts', 'poster_3', 32, 64, g => {
		each(g, 0, 0, 32, 64, (x, y) => y < 27 ? mix(y < 12 ? '#6a2a6a' : '#e0603a', y < 12 ? '#e0603a' : '#ffd070', steps(dither(x, y, y < 12 ? y / 12 : (y - 12) / 14), 5)) : y < 41 ? mix('#d8704a', '#4a1f4a', steps(dither(x, y, (y - 27) / 13), 5)) : mix('#46183a', '#2c0f28', steps(dither(x, y, (y - 41) / 22), 4)));
		g.disc(19, 21, 7, (x, y) => tone('#fff0b0', y > 2 ? -1 : 1)); each(g, 0, 27, 32, 14, (x, y) => { const w = 7 - Math.abs(y - 29) * .4; return y >= 27 && Math.abs(x - 19 + Math.sin(y * 1.7) * 1.6) < w && (y % 2 == 1 || rnd() < .25) ? mix('#ffe9a0', '#ff9a5a', (y - 27) / 13) : 0; });
		each(g, 0, 27, 32, 1, (x) => Math.abs(x - 19) < 8 ? hex('#fff6cc') : hex('#ffa060'));
		// Clouds with light from below.
		[[2, 7, 9], [20, 5, 8], [9, 14, 6]].forEach(([x, y, w]) => { each(g, x, y, w, 2, (px, py) => py == y ? (px > x && px < x + w - 1 ? hex('#a8436a') : 0) : hex('#ffb27a')); });
		// The stage on its pier, with lights.
		each(g, 0, 31, 13, 2, (x, y) => y == 31 ? hex('#8a4a3a') : hex('#3a1730')); [1, 5, 9, 12].forEach(x => g.rect(x, 33, 1, 6, '#2a1026'));
		g.line(1, 30, 1, 21, '#2a1026'); g.line(11, 30, 11, 21, '#2a1026'); each(g, 0, 19, 13, 2, (x, y) => y == 19 ? hex('#5a2a3a') : hex('#2a1026')); [2, 5, 8, 10].forEach(x => { g.set(x, 21, '#fff3b0'); g.set(x, 22, '#ffb85a'); });
		g.rect(5, 24, 2, 2, '#2a1026'); g.rect(4, 26, 4, 3, '#2a1026'); g.set(4, 29, '#2a1026'); g.set(4, 30, '#2a1026'); g.set(7, 29, '#2a1026'); g.set(7, 30, '#2a1026'); g.line(3, 28, 8, 25, '#ffb85a'); g.rect(9, 26, 2, 5, '#1f0a1c'); g.set(9, 27, '#8a4a5a'); g.set(9, 29, '#8a4a5a');
		// A palm at the edge.
		for (let y = 14; y < 41; y++) g.rect(28 + Math.round(Math.sin((y - 14) / 9) * 1.4), y, 2, 1, y % 3 ? '#2a1026' : '#4a2038');
		[[-7, 2], [-6, -3], [-2, -5], [3, -4], [3, 2], [-4, 5]].forEach(([dx, dy]) => { for (let i = 0; i <= 8; i++) { const t = i / 8, x = 28 + dx * t, y = 13 + dy * t + 3 * t * t; g.set(Math.round(x), Math.round(y), '#2a1026'); if (i > 2 && i % 2) g.set(Math.round(x), Math.round(y) + 1, '#2a1026'); } });
		// Birds.
		[[14, 9], [18, 11]].forEach(([x, y]) => { g.set(x, y, '#4a1f4a'); g.set(x + 1, y + 1, '#4a1f4a'); g.set(x + 2, y, '#4a1f4a'); });
		each(g, 0, 41, 32, 2, (x, y) => y == 41 ? hex('#ffd070') : hex('#8a4030'));
		edge(g, '#ffe0a0', '#1a0a18');
	});

	// ---- the poster block: paper between two brass rails, the picture is drawn by the game ----
	k.texture('block', 'concert_poster', 16, 16, g => {
		k.plain(g, CREAM, .25); each(g, 0, 0, 16, 16, (x, y) => x == 0 || x == 15 ? tone(CREAM, -3) : 0);
	});
	k.texture('block', 'concert_poster_rail', 16, 16, g => each(g, 0, 0, 16, 16, (x, y) => tone(BRASS, [3, 5, 2, 0, -2, -4][y % 6] + (rnd() < .1 ? -1 : 0))));
	const all = (t, uv, but = []) => Object.fromEntries(['north', 'south', 'east', 'west', 'up', 'down'].filter(d => !but.includes(d)).map(d => [d, { texture: t, ...(uv && uv[d] ? { uv: uv[d] } : {}) }]));
	const box = (from, to, faces, more = {}) => ({ from, to, faces, ...more });
	const rail = y => [box([.5, y, 14.7], [15.5, y + 1.2, 15.9], all('#rail', { north: [0, 0, 15, 3], south: [0, 0, 15, 3], up: [0, 0, 15, 1], down: [0, 4, 15, 5], east: [0, 0, 1, 5], west: [0, 0, 1, 5] })),
		box([.1, y - .2, 14.5], [.9, y + 1.4, 16], all('#rail', { north: [0, 0, 1, 6], east: [0, 0, 2, 6], west: [0, 0, 2, 6], up: [0, 1, 1, 2], down: [0, 5, 1, 6], south: [0, 0, 1, 6] })), box([15.1, y - .2, 14.5], [15.9, y + 1.4, 16], all('#rail', { north: [0, 0, 1, 6], east: [0, 0, 2, 6], west: [0, 0, 2, 6], up: [0, 1, 1, 2], down: [0, 5, 1, 6], south: [0, 0, 1, 6] }))];
	const posterTextures = { paper: 'season:block/concert_poster', rail: 'season:block/concert_poster_rail', particle: 'season:block/concert_poster' };
	k.put(k.A + 'models/block/concert_poster_upper.json', { textures: posterTextures, elements: [box([.8, 0, 15.45], [15.2, 14.2, 15.9], all('#paper', null, ['down'])), ...rail(14)] });
	k.texture('item', 'concert_poster', 16, 16, g => {
		const p = (x, y) => mix('#2b1450', '#8a3f9a', steps((y - 2) / 9, 5));
		g.rect(3, 2, 10, 12, CREAM); each(g, 4, 2, 8, 9, p); each(g, 4, 11, 8, 3, () => hex('#1d1032'));
		for (let i = 0; i < 5; i++) { g.set(5 + (i >> 1), 3 + i, '#ffd56a'); g.set(10 - (i >> 1), 3 + i, '#6fe0ff'); } g.rect(7, 6, 2, 1, '#ffd9a0'); g.rect(7, 7, 2, 3, '#0d0618'); g.rect(4, 10, 8, 1, '#0d0618'); g.set(5, 9, '#0d0618'); g.set(10, 9, '#0d0618');
		g.rect(5, 12, 6, 1, '#ffe08a'); each(g, 2, 1, 12, 1, x => tone(BRASS, 5 - (x >> 2))); each(g, 2, 2, 12, 1, x => tone(BRASS, -3)); each(g, 2, 14, 12, 1, x => tone(BRASS, 4 - (x >> 2))); each(g, 2, 15, 12, 1, () => tone(BRASS, -5)); g.set(7, 0, '#8d8598'); g.set(8, 0, '#8d8598');
	});
	k.put(k.A + 'models/item/concert_poster.json', { parent: 'minecraft:item/generated', textures: { layer0: 'season:item/concert_poster' } });
	const turned = { north: 0, east: 90, south: 180, west: 270 }, halves = name => ({ variants: Object.fromEntries(Object.entries(turned).flatMap(([f, y]) => ['lower', 'upper'].map(h => [`facing=${f},half=${h}`, { model: `season:block/${name}${h == 'upper' ? '_upper' : ''}`, ...(y ? { y } : {}) }]))) });
	const lowerDrops = name => k.put(k.D + `loot_table/blocks/${name}.json`, { type: 'minecraft:block', pools: [{ rolls: 1, entries: [{ type: 'minecraft:item', name: `season:${name}` }], conditions: [{ condition: 'minecraft:block_state_property', block: `season:${name}`, properties: { half: 'lower' } }, { condition: 'minecraft:survives_explosion' }] }] });
	k.block('concert_poster', 'Concert Poster', { model: { textures: posterTextures, elements: [box([.8, 1.8, 15.45], [15.2, 16, 15.9], all('#paper', null, ['up'])), ...rail(.8)] }, states: halves('concert_poster'), drops: false, item: k.itemModel('item/concert_poster'),
		recipe: { pattern: ['PPP', 'DND', 'PPP'], key: { P: 'minecraft:paper', D: '#c:dyes', N: 'minecraft:gold_nugget' }, count: 2 } });
	lowerDrops('concert_poster');

	// ---- the ticket gate ----
	k.texture('block', 'ticket_gate_case', 16, 16, g => {
		k.veneer(g, WALNUT_DARK); each(g, 0, 0, 16, 16, (x, y) => x == 0 || y == 0 ? tone(BRASS, y == 0 ? 3 : 1) : x == 15 || y == 15 ? tone(BRASS, -4) : 0);
		// A sunk panel with a brass star.
		each(g, 3, 3, 10, 10, (x, y) => x == 3 || y == 3 ? tone(WALNUT_DARK, -4) : x == 12 || y == 12 ? tone(WALNUT, 3) : tone(WALNUT, [0, 1, -1, 0, -2, 1][(y + (x >> 2)) % 6]));
		star(g, ['...#...', '...#...', '#######', '.#####.', '..###..', '.##.##.', '.#...#.'], 4, 5, BRASS);
		[[1, 1], [14, 1], [1, 14], [14, 14]].forEach(([x, y]) => g.set(x, y, tone(BRASS, 6)));
	});
	k.texture('block', 'ticket_gate_front', 16, 16, g => {
		// Two pixels wide on the model: the slot for coins and a small light.
		k.veneer(g, WALNUT_DARK); each(g, 0, 0, 16, 16, (x, y) => x % 2 ? tone(BRASS, (y % 5 == 0 ? -4 : -1)) : tone(BRASS, y % 5 == 0 ? 0 : 3)); each(g, 0, 3, 16, 3, (x, y) => tone('#2a2320', y == 3 ? -3 : 0)); each(g, 0, 8, 16, 1, x => hex(x % 2 ? '#7fe07a' : '#c8ffb0'));
	});
	k.texture('block', 'ticket_gate_brass', 16, 16, g => each(g, 0, 0, 16, 16, (x, y) => tone(BRASS, [4, 5, 3, 1, 0, -1, -2, -4][y % 8] + (x == 0 ? 1 : x == 15 ? -2 : 0) + (rnd() < .08 ? -1 : 0))));
	k.texture('block', 'ticket_gate_sign', 16, 16, g => {
		// The board for the price in the first three rows, the bulbs above it in the next ones.
		each(g, 0, 0, 16, 16, (x, y) => y < 3 ? x == 0 || x == 15 || y == 0 || y == 2 ? tone(BRASS, y == 0 ? 4 : y == 2 ? -3 : x ? -2 : 2) : tone('#1d1310', rnd() < .3 ? 1 : 0) : y < 7 ? x % 2 ? tone('#fff0b0', y == 3 ? 3 : -2) : tone(BRASS, -2 + (y == 3 ? 2 : 0)) : tone('#241510', rnd() < .3 ? 1 : 0));
	});
	k.texture('block', 'ticket_gate_mat', 16, 16, g => each(g, 0, 0, 16, 16, (x, y) => x == 0 || y == 0 || x == 15 || y == 15 ? tone(BRASS, y == 0 || x == 0 ? 2 : -3) : tone('#7a2430', (x + y) % 4 == 0 ? 2 : (x - y + 16) % 4 == 0 ? -2 : 0)));
	k.texture('entity/concerts', 'gate_arm', 16, 16, g => each(g, 0, 0, 16, 16, (x, y) => { const s = [1, 4, 6, 3, 0, -2, -4, -2][y >> 1]; return x < 2 || x > 12 ? tone('#5a2430', s - 1) : tone('#d9dde2', s - 2 + (x == 2 || x == 12 ? -4 : 0)); }));
	const gateTextures = { case: 'season:block/ticket_gate_case', front: 'season:block/ticket_gate_front', brass: 'season:block/ticket_gate_brass', sign: 'season:block/ticket_gate_sign', mat: 'season:block/ticket_gate_mat', particle: 'season:block/ticket_gate_case' };
	const caseSide = x => [
		box([x, 0, .4], [x + 2, 1, 15.6], all('#brass', { north: [0, 2, 2, 3], south: [0, 2, 2, 3], east: [0, 1, 15, 3], west: [0, 1, 15, 3], up: [0, 0, 2, 15] }, ['down'])),
		box([x + .2, 1, 1], [x + 1.8, 14, 15], all('#case', { north: [0, 1, 2, 15], south: [0, 1, 2, 15], east: [0, 0, 16, 16], west: [0, 0, 16, 16] }, ['up', 'down'])),
		box([x, 14, .4], [x + 2, 16, 15.6], all('#brass', { north: [0, 0, 2, 4], south: [0, 0, 2, 4], east: [0, 0, 15, 4], west: [0, 0, 15, 4], up: [0, 1, 2, 3], down: [0, 6, 2, 8] })),
		box([x + .1, 3, .7], [x + 1.9, 13, 1.1], all('#front', { north: [x ? 2 : 4, 0, x ? 4 : 6, 11], east: [0, 0, 1, 11], west: [0, 0, 1, 11], up: [0, 0, 2, 1], down: [0, 0, 2, 1] }, ['south']))];
	const post = x => [box([x + .4, 0, 7.2], [x + 1.6, 13, 8.8], all('#brass', { north: [0, 0, 2, 13], south: [0, 0, 2, 13], east: [0, 0, 2, 13], west: [0, 0, 2, 13] }, ['up', 'down'])), box([x + .1, 0, 6.7], [x + 1.9, .8, 9.3], all('#brass', { up: [0, 0, 2, 3] }, ['down'])), box([x + .2, 5.8, 6.9], [x + 1.8, 6.6, 9.1], all('#brass', { up: [0, 0, 2, 2], down: [0, 5, 2, 7] }))];
	const lower = [...caseSide(0), ...caseSide(14), box([2, 0, 4], [14, .3, 12], all('#mat', { up: [0, 0, 16, 11], north: [0, 0, 12, 1], south: [0, 0, 12, 1] }, ['down', 'east', 'west'])),
		box([2, 11.6, 6], [2.7, 15.4, 10], all('#brass', { east: [0, 0, 4, 4], up: [0, 0, 1, 4], down: [0, 6, 1, 8], north: [0, 0, 1, 4], south: [0, 0, 1, 4] }, ['west'])), box([2.7, 12.4, 6.9], [3.6, 14.6, 9.1], all('#brass', { east: [0, 1, 2, 3] }, ['west']))];
	const upper = [...post(0), ...post(14), box([0, 13, 6], [16, 16, 10], all('#sign', { north: [0, 0, 16, 3], south: [0, 0, 16, 3], east: [0, 0, 1, 3], west: [0, 0, 1, 3], up: [0, 7, 16, 11], down: [0, 7, 16, 11] })), box([.5, 15.2, 5.6], [15.5, 15.9, 6], all('#sign', { north: [0, 3, 15, 5], up: [0, 3, 15, 4], down: [0, 5, 15, 6] }, ['south'])), box([.5, 15.2, 10], [15.5, 15.9, 10.4], all('#sign', { south: [0, 3, 15, 5], up: [0, 3, 15, 4], down: [0, 5, 15, 6] }, ['north']))];
	k.put(k.A + 'models/block/ticket_gate_upper.json', { textures: gateTextures, elements: upper });
	const moved = (es, dy) => es.map(e => ({ ...e, from: [e.from[0], e.from[1] + dy, e.from[2]], to: [e.to[0], e.to[1] + dy, e.to[2]] }));
	k.put(k.A + 'models/item/ticket_gate.json', { parent: 'minecraft:block/block', textures: gateTextures, elements: [...moved(lower, -8), ...moved(upper, 8), box([3.4, 4.8, 7.3], [13.8, 6.2, 8.7], all('#brass', { north: [0, 0, 10, 4], south: [0, 0, 10, 4], up: [0, 0, 10, 2], down: [0, 5, 10, 7] })), box([2.8, -1.5, 5], [4, 5, 6.2], all('#brass', { north: [0, 0, 7, 8], south: [0, 0, 7, 8], east: [0, 0, 7, 8], west: [0, 0, 7, 8], up: [0, 0, 1, 1], down: [0, 0, 1, 1] }), { rotation: { origin: [3, 5.5, 8], axis: 'x', angle: 22.5 } })],
		display: { gui: { rotation: [24, 215, 0], translation: [0, 0, 0], scale: [.47, .47, .47] }, ground: { translation: [0, 2, 0], scale: [.22, .22, .22] }, fixed: { scale: [.45, .45, .45] }, thirdperson_righthand: { rotation: [75, 45, 0], translation: [0, 2.5, 0], scale: [.3, .3, .3] }, firstperson_righthand: { rotation: [0, 45, 0], translation: [0, 1, 0], scale: [.32, .32, .32] }, firstperson_lefthand: { rotation: [0, 225, 0], translation: [0, 1, 0], scale: [.32, .32, .32] } } });
	k.block('ticket_gate', 'Ticket Gate', { model: { textures: gateTextures, elements: lower }, states: halves('ticket_gate'), drops: false, item: k.itemModel('item/ticket_gate'), recipe: { pattern: ['GRG', 'IPI', 'GPG'], key: { G: 'minecraft:gold_ingot', R: 'minecraft:redstone', I: 'minecraft:iron_ingot', P: '#minecraft:planks' } } });
	lowerDrops('ticket_gate');
	k.tag('minecraft', 'block/wither_immune', 'season:ticket_gate');
	k.tag('minecraft', 'block/dragon_immune', 'season:ticket_gate');

	// ---- tickets ----
	// Notches at both ends and at the tear-off line, a star, print, and a golden stub that is gone when it is torn.
	const TICKET = [' RRRRRRRR RRR ', 'RwwwwwwwwwGGGR', 'RCCsCCCII-GIGr', ' sssssCCC-GIG ', ' CsssCCII-GIG ', 'rCsCsCCCC-GGGr', 'rcccccccccgggr', ' rrrrrrrr ddd '];
	const INKS = { R: '#e0604a', r: '#b83a2a', d: '#8f2c1f', w: tone(CREAM, 2), C: CREAM, c: tone(CREAM, -2), '-': tone(CREAM, -6), s: '#c8412f', I: INK, G: '#f0cb66', g: '#c99f42' };
	const ticket = (g, torn) => {
		TICKET.forEach((row, v) => [...row].forEach((c, u) => { if (c == ' ' || torn && u > 8 + v % 2) return; g.set(u + 1, v + 4, INKS[torn && u == 9 ? 'c' : c]); }));
		g.outline(hex('#3a2413'));
	};
	k.texture('item', 'concert_ticket', 16, 16, g => ticket(g, false));
	k.texture('item', 'concert_ticket_torn', 16, 16, g => ticket(g, true));
	k.item('concert_ticket', 'Concert Ticket');
	k.put(k.A + 'models/item/concert_ticket_torn.json', { parent: 'minecraft:item/generated', textures: { layer0: 'season:item/concert_ticket_torn' } });
	const has = (component, yes, no) => ({ model: { type: 'minecraft:condition', property: 'minecraft:has_component', component, on_true: k.itemModel(yes).model, on_false: k.itemModel(no).model } });
	k.put(k.A + 'items/concert_ticket.json', has('season:concert_ticket_torn', 'item/concert_ticket_torn', 'item/concert_ticket'));

	// The big ticket in the menus: 184 x 64, the stub begins at 136. One for each poster.
	const LOOK = [['#5b2a7e', '#e0b040', '#ff6fb0'], ['#d8562f', '#e9a23b', '#2a1a0c'], ['#1d2360', '#27d8ff', '#ff4fb4'], ['#a8436a', '#ffd070', '#46183a']];
	LOOK.forEach(([main, second, accent], d) => k.texture('gui/concerts', 'ticket_' + d, 184, 64, g => {
		const W = 184, H = 64, S = 136;
		const inside = (x, y) => { const notch = (cx, cy, r) => Math.hypot(x + .5 - cx, y + .5 - cy) < r; if (notch(S, 0, 5) || notch(S, H, 5)) return false; if (x < 2 || x > W - 3) return Math.floor(y / 4) % 2 == 1 ? true : x >= 1 && x <= W - 2 && false; return true; };
		each(g, 0, 0, W, H, (x, y) => {
			if (!inside(x, y)) return 0;
			// The perforation: little holes from top to bottom.
			if (x == S - 1 || x == S) return y % 4 < 2 ? 0 : tone(CREAM, -4);
			const stub = x > S, fx = stub ? x - S : x, fw = stub ? W - S : S;
			if (y < 4 || y > H - 5) return tone(main, y == 0 ? 4 : y < 4 ? 1 : y == H - 1 ? -5 : -2);
			if (y == 4 || y == H - 5) return tone(second, y == 4 ? 1 : -2);
			if (fx < 3 || fx > fw - 4) return tone(CREAM, fx < 3 ? 1 : -2);
			return tone(stub ? mix(CREAM, second, .28) : CREAM, (y < 7 ? 2 : y > H - 8 ? -2 : 0) + (rnd() < .1 ? -1 : 0) + ((x * 3 + y * 5) % 23 == 0 ? -1 : 0));
		});
		// The picture at the left: each tour has its own.
		g.rect(6, 8, 30, 48, (x, y) => x == 0 || y == 0 || x == 29 || y == 47 ? tone(second, y == 0 || x == 0 ? 2 : -3) : mix(main, INK, steps(dither(x, y, y / 60), 6)));
		const cx = 21, cy = 30;
		if (d == 0) { for (const [ox, tx, c] of [[10, 28, '#ffd56a'], [31, 13, '#6fe0ff'], [21, 21, '#ff6fb0']]) each(g, 7, 10, 28, 34, (x, y) => { const t = (y - 9) / 34, far = Math.abs(x - ox - (tx - ox) * t) / (.8 + t * 5); return far < 1 ? add(g.get(x, y), c, (far < .5 ? .45 : .25) * (1 - t * .5)) : 0; });
			g.rect(cx - 2, 27, 4, 4, '#0d0618'); g.rect(cx - 3, 31, 6, 8, '#0d0618'); g.rect(cx - 3, 39, 2, 5, '#0d0618'); g.rect(cx + 1, 39, 2, 5, '#0d0618'); g.line(cx - 6, 29, cx - 6, 44, '#c9c0d8'); g.set(cx - 5, 28, '#ffffff'); g.rect(cx - 2, 26, 4, 1, '#ffd9a0'); each(g, 7, 44, 28, 2, (x, y) => tone('#b07a4a', y == 44 ? 1 : -4)); [9, 14, 19, 24, 29, 33].forEach((x, i) => { g.disc(x, 50 + i % 2, 2, '#090412'); g.rect(x - 2, 52, 5, 3, '#090412'); if (i % 2 && i < 5) g.line(x + 3, 50, x + 3, 45, '#090412'); }); }
		if (d == 1) { g.disc(cx - .5, cy, 13, (x, y) => { const r = Math.hypot(x, y), s = Math.max(0, Math.cos(2 * (Math.atan2(y, x) + .8))) ** 6; return add(tone('#1c1613', Math.floor(r) % 2 ? 1 : -1), '#c9b48a', s * .3); }); g.disc(cx - .5, cy, 5, (x, y) => tone('#c8412f', y < 0 ? 2 : -1)); g.disc(cx - .5, cy, 3, (x, y) => tone('#e9c25a', y < 0 ? 2 : -1)); g.disc(cx - .5, cy, .8, INK); g.line(32, 12, 30, 27, '#e8d08a'); g.line(33, 12, 31, 27, '#8a7040'); g.disc(32, 12, 2, (x, y) => tone(BRASS, y < 0 ? 4 : -1)); g.rect(28, 27, 3, 4, '#3a2a20'); }
		if (d == 2) { g.disc(cx, 28, 10, (x, y) => y > 0 && y % 3 == 1 ? 0 : mix('#ffe36a', '#ff3f9a', (y + 10) / 18)); each(g, 7, 9, 28, 46, (x, y) => g.get(x, y) || mix(main, INK, y / 90)); [[8, 5, 27], [13, 4, 33], [17, 6, 24], [23, 4, 35], [27, 7, 29]].forEach(([x, w, top]) => each(g, x, top, w, 44 - top, (px, y) => px == x || y == top ? hex('#4a52a0') : (px - x) % 2 && (y - top) % 3 == 2 ? rnd() < .6 ? pick(['#ffd96a', '#6ff0ff', '#ff8ad0']) : hex('#1b1f48') : hex('#12153a'))); each(g, 7, 44, 28, 11, (x, y) => [44, 46, 49, 53].includes(y) ? hex('#ff4fb4') : Math.abs((((x - 20.5) / (y - 43) + 20) % 1.8) - .9) > .9 - .45 / (y - 43) ? hex('#b43a9a') : hex('#170c34')); }
		if (d == 3) { each(g, 7, 9, 28, 28, (x, y) => mix(y < 22 ? '#6a2a6a' : '#e0603a', y < 22 ? '#e0603a' : '#ffd070', steps(dither(x, y, y < 22 ? (y - 9) / 13 : (y - 22) / 15), 5))); g.disc(23, 31, 7, (x, y) => tone('#fff0b0', y > 2 ? -1 : 1)); each(g, 7, 37, 28, 18, (x, y) => Math.abs(x - 23 + Math.sin(y * 1.7) * 2) < 7 - (y - 37) * .25 && y % 2 ? mix('#ffe9a0', '#ff9a5a', (y - 37) / 17) : mix('#d8704a', '#4a1f4a', steps((y - 37) / 17, 5))); each(g, 7, 42, 13, 2, (x, y) => hex(y == 42 ? '#8a4a3a' : '#3a1730')); [8, 13, 18].forEach(x => g.rect(x, 44, 1, 8, '#2a1026')); g.line(8, 41, 8, 30, '#2a1026'); g.line(18, 41, 18, 30, '#2a1026'); g.rect(7, 28, 13, 2, '#2a1026'); [10, 13, 16].forEach(x => { g.set(x, 30, '#fff3b0'); g.set(x, 31, '#ffb85a'); }); g.rect(12, 34, 2, 2, '#2a1026'); g.rect(11, 36, 4, 6, '#2a1026'); }
		// A little star in the corners of the stub.
		[[S + 7, 55], [W - 8, 55]].forEach(([x, y]) => { g.set(x, y - 1, accent); g.rect(x - 1, y, 3, 1, accent); g.set(x, y + 1, accent); });
	}));

	// ---- the tour truck: an item with a model of its own, all pictures on the item sheet ----
	const TRUCK = '#8a2432', paint = (g, h) => each(g, 0, 0, g.w, g.h, (x, y) => tone(h, (y < 1 ? 4 : y < 3 ? 2 : y > g.h - 2 ? -4 : y > g.h - 4 ? -2 : 0) + (rnd() < .06 ? -1 : 0)));
	// Sides of the cab: left half the door side, right half the front.
	k.texture('item', 'tour_truck_cab', 32, 32, g => {
		paint(g, CREAM); each(g, 0, 0, 32, 32, (x, y) => tone(CREAM, (y % 16 < 1 ? 3 : y % 16 > 13 ? -3 : 0) + (rnd() < .06 ? -1 : 0)));
		// Door side, 16 x 16 at 0,0: red below, a brass line, window above.
		each(g, 0, 8, 16, 8, (x, y) => tone(TRUCK, y == 9 ? 3 : y > 13 ? -3 : 0)); each(g, 0, 8, 16, 1, () => tone(BRASS, 3)); g.rect(2, 1, 11, 6, (x, y) => x == 0 || y == 0 || x == 10 || y == 5 ? tone('#5a5048', -2) : mix('#9fd0e0', '#3f6f8a', (y + x * .4) / 9)); g.line(4, 5, 7, 2, '#dff4fa'); g.line(5, 5, 8, 2, '#cfeaf4'); each(g, 8, 1, 1, 15, (x, y) => tone(y < 8 ? '#5a5048' : TRUCK, -5)); g.rect(10, 10, 3, 1, tone(BRASS, 5)); each(g, 0, 15, 16, 1, () => tone('#2a2320', 0));
		// Windscreen, 16 x 8 at 16,0.
		g.rect(17, 1, 14, 6, (x, y) => x == 0 || y == 0 || x == 13 || y == 5 ? tone('#5a5048', -2) : x == 6 || x == 7 ? tone('#5a5048', -1) : mix('#a9dcea', '#3f6f8a', (y + (x % 7) * .3) / 7)); g.line(19, 5, 22, 2, '#e4f7fc'); g.line(26, 5, 29, 2, '#e4f7fc');
		// Nose with grille and lamps, 16 x 8 at 16,8.
		each(g, 16, 8, 16, 8, (x, y) => tone(TRUCK, y == 8 ? 4 : y > 13 ? -3 : 0)); g.rect(20, 9, 8, 5, (x, y) => x == 0 || y == 0 || x == 7 || y == 4 ? tone(BRASS, y == 0 ? 4 : -1) : y % 2 ? tone('#2a2320', 0) : tone(IRON, 1)); [[17, 10], [29, 10]].forEach(([x, y]) => { g.rect(x - 0, y, 2, 3, '#fff3b0'); g.set(x, y, '#ffffff'); g.set(x + 1, y + 2, '#e0a840'); }); each(g, 16, 14, 16, 2, (x, y) => tone(IRON, y == 14 ? 3 : -3));
		// Roof and bonnet from above, 16 x 16 at 0,16; the rest is plain red.
		each(g, 0, 16, 16, 16, (x, y) => tone(CREAM, (x == 0 || y == 16 ? 2 : x == 15 || y == 31 ? -3 : (x % 5 == 2 ? -1 : 0)))); each(g, 16, 16, 16, 16, (x, y) => tone(TRUCK, x == 16 || y == 16 ? 3 : x == 31 || y == 31 ? -3 : 0));
	});
	k.texture('item', 'tour_truck_box', 32, 16, g => {
		// The side of the box with its star and stage lights.
		each(g, 0, 0, 32, 16, (x, y) => tone(TRUCK, (y == 1 ? 3 : y > 12 ? -2 : 0) + (x % 8 == 7 ? -2 : x % 8 == 0 ? 1 : 0) + (rnd() < .05 ? -1 : 0))); each(g, 0, 0, 32, 16, (x, y) => y == 0 || y == 15 || x == 0 || x == 31 ? tone(BRASS, y == 0 ? 4 : y == 15 ? -4 : x == 0 ? 2 : -2) : 0);
		each(g, 1, 11, 30, 1, () => tone(CREAM, 0)); each(g, 1, 12, 30, 1, () => tone(BRASS, 0));
		star(g, ['....#....', '....#....', '...###...', '#########', '.#######.', '..#####..', '..##.##..', '.##...##.'], 12, 2, '#e8bc50');
		// "TOUR" in small letters left and right of it would be unreadable, so there are notes instead.
		[[4, 3], [25, 3]].forEach(([x, y]) => { g.rect(x, y, 1, 5, CREAM); g.rect(x + 3, y, 1, 4, CREAM); g.rect(x, y, 4, 1, CREAM); g.rect(x - 1, y + 5, 2, 1, CREAM); g.rect(x + 2, y + 4, 2, 1, CREAM); });
	});
	k.texture('item', 'tour_truck_back', 16, 16, g => { each(g, 0, 0, 16, 16, (x, y) => tone(TRUCK, x == 8 ? 2 : x == 7 ? -5 : y % 4 == 3 ? -2 : 0)); each(g, 0, 0, 16, 16, (x, y) => x == 0 || y == 0 || x == 15 || y == 15 ? tone(BRASS, x == 0 || y == 0 ? 3 : -3) : 0); [5, 10].forEach(x => { g.rect(x, 2, 1, 12, tone(IRON, 2)); g.rect(x, 7, 1, 2, tone('#2a2320', 0)); }); g.rect(2, 13, 2, 2, '#ff5a3a'); g.rect(12, 13, 2, 2, '#ff5a3a'); });
	k.texture('item', 'tour_truck_bed', 16, 16, g => k.boards(g, k.OAK));
	k.texture('item', 'tour_truck_steel', 16, 16, g => k.metal(g, '#3c3a40'));
	k.texture('item', 'tour_truck_wheel', 16, 16, g => { each(g, 0, 0, 16, 16, () => hex('#1c1a1c')); g.disc(7.5, 7.5, 7.9, (x, y) => { const r = Math.hypot(x, y); return r > 5 ? tone('#242124', (Math.round(Math.atan2(y, x) * 5) % 2 ? 2 : 0) + (y < 0 ? 2 : -1)) : r > 4 ? tone('#120f12', 0) : r > 1.6 ? tone(IRON, (y < 0 ? 3 : -2) + (Math.round(Math.atan2(y, x) * 5 / Math.PI) % 2 ? -4 : 1)) : tone(BRASS, y < 0 ? 5 : 0); }); });
	const truckTextures = { cab: 'season:item/tour_truck_cab', box: 'season:item/tour_truck_box', back: 'season:item/tour_truck_back', bed: 'season:item/tour_truck_bed', steel: 'season:item/tour_truck_steel', wheel: 'season:item/tour_truck_wheel', particle: 'season:item/tour_truck_box' };
	const wheel = (x, z) => box([x, .2, z], [x + 1.3, 3.8, z + 3.6], { ...all('#wheel', { up: [3, 0, 5, 16], down: [3, 0, 5, 16], north: [3, 0, 5, 16], south: [3, 0, 5, 16], east: [0, 0, 16, 16], west: [0, 0, 16, 16] }) });
	const truck = [
		box([5, 2, 1], [11, 3.2, 15.6], all('#steel')),
		// Nose, cab, roof with a sleeper on top and a sun shade.
		box([4.6, 2.6, .6], [11.4, 6, 2.4], all('#cab', { north: [8, 4, 16, 8], east: [8.5, 8.5, 10, 11], west: [8.5, 8.5, 10, 11], up: [8, 8, 16, 10], down: [8, 14, 16, 16] }, ['south'])),
		box([4.4, 2.6, 2.4], [11.6, 9.4, 5.6], all('#cab', { north: [8, 0, 16, 4], south: [9, 9, 15, 15], east: [0, 0, 8, 8], west: [8, 0, 0, 8], up: [0, 8, 8, 12], down: [8, 14, 16, 16] })),
		box([4.9, 9.4, 3], [11.1, 10.3, 5.6], all('#cab', { north: [1, 8, 7, 9], south: [1, 8, 7, 9], east: [1, 8, 4, 9], west: [1, 8, 4, 9], up: [0, 8, 8, 12] }, ['down'])),
		box([4.6, 8.7, 1.9], [11.4, 9.2, 2.4], all('#steel')), box([4.2, 2, .2], [11.8, 3, .8], all('#steel', { north: [0, 0, 8, 1] })),
		...[5, 7.5, 10].map(x => box([x, 10.3, 3.2], [x + 1, 10.9, 3.9], all('#cab', { north: [8.5, 5, 9.5, 6], south: [8.5, 5, 9.5, 6], east: [8.5, 5, 9.5, 6], west: [8.5, 5, 9.5, 6], up: [8.5, 5, 9.5, 6] }, ['down']))),
		box([11.7, 3, 5], [12.3, 10.8, 5.6], all('#steel')), box([3.7, 6.4, 2.6], [4.4, 8, 3], all('#steel')), box([11.6, 6.4, 2.6], [12.3, 8, 3], all('#steel')),
		box([4.4, 3.2, 6], [11.6, 4, 16], all('#bed', { up: [0, 0, 16, 16], north: [0, 0, 7, 1], south: [0, 0, 7, 1], east: [0, 0, 10, 1], west: [0, 0, 10, 1], down: [0, 0, 7, 10] })),
		wheel(3.8, 1.9), wheel(10.9, 1.9), wheel(3.8, 8.2), wheel(10.9, 8.2), wheel(3.8, 12), wheel(10.9, 12)];
	const stakes = [6.1, 9.2, 12.3, 15.3].flatMap(z => [box([4.4, 4, z], [4.9, 6.4, z + .6], all('#steel')), box([11.1, 4, z], [11.6, 6.4, z + .6], all('#steel'))]).concat([5, 5.9].flatMap(y => [box([4.5, y, 6.1], [4.8, y + .4, 15.9], all('#bed', { east: [0, 1, 10, 2], west: [0, 1, 10, 2], up: [0, 0, 1, 10] })), box([11.2, y, 6.1], [11.5, y + .4, 15.9], all('#bed', { east: [0, 1, 10, 2], west: [0, 1, 10, 2], up: [0, 0, 1, 10] }))]), [box([4.5, 4, 6.1], [11.5, 6.4, 6.5], all('#bed', { north: [0, 0, 7, 3], south: [0, 0, 7, 3] }))]);
	const cargo = [box([4.2, 4, 6], [11.8, 11.6, 16], all('#box', { east: [0, 0, 16, 16], west: [0, 0, 16, 16], up: [8, 8, 16, 16], south: [0, 0, 16, 16], north: [0, 0, 7, 7] }, ['down'])), box([5, 11.6, 6.8], [11, 11.9, 15.2], all('#steel', null, ['down']))];
	cargo[0].faces.south.texture = '#back'; cargo[0].faces.up.texture = '#cab';
	const display = { gui: { rotation: [24, 228, 0], translation: [.4, .9, 0], scale: [.92, .92, .92] }, ground: { translation: [0, 2, 0], scale: [.5, .5, .5] }, fixed: { rotation: [0, 90, 0], translation: [0, 2, 0], scale: [.9, .9, .9] }, head: { translation: [0, 13, 0] },
		thirdperson_righthand: { rotation: [10, 200, 0], translation: [0, 3, 1], scale: [.55, .55, .55] }, thirdperson_lefthand: { rotation: [10, 160, 0], translation: [0, 3, 1], scale: [.55, .55, .55] }, firstperson_righthand: { rotation: [8, 215, 0], translation: [1, 3.5, 0], scale: [.6, .6, .6] }, firstperson_lefthand: { rotation: [8, 145, 0], translation: [1, 3.5, 0], scale: [.6, .6, .6] } };
	k.item('tour_truck', 'Tour Truck', { model: { textures: truckTextures, elements: [...truck, ...stakes], display }, recipe: { pattern: ['CIC', 'III', 'MBM'], key: { C: 'minecraft:chest', I: 'minecraft:iron_ingot', M: 'minecraft:minecart', B: 'minecraft:gold_ingot' } } });
	k.put(k.A + 'models/item/tour_truck_loaded.json', { textures: truckTextures, elements: [...truck, ...cargo], display });
	k.put(k.A + 'items/tour_truck.json', has('season:tour_truck_cargo', 'item/tour_truck_loaded', 'item/tour_truck'));

	// ---- menus ----
	k.texture('gui/concerts', 'crate', 24, 24, g => {
		// A flight case: black panels, steel edges, ball corners, a cream label.
		g.rect(2, 4, 20, 16, (x, y) => tone('#2b2730', (y < 2 ? 2 : y > 13 ? -2 : 0) + ((x + y) % 4 == 0 ? 1 : 0))); each(g, 2, 4, 20, 16, (x, y) => x == 2 || x == 21 || y == 4 || y == 19 || y == 10 ? tone(IRON, y == 4 ? 3 : y == 19 ? -5 : y == 10 ? 1 : x == 2 ? 1 : -3) : 0); each(g, 3, 11, 18, 1, () => tone(IRON, -5));
		[[2, 4], [20, 4], [2, 18], [20, 18]].forEach(([x, y]) => g.rect(x, y, 2, 2, (i, j) => tone(BRASS, i + j == 0 ? 6 : i + j == 1 ? 1 : -4))); [6, 15].forEach(x => g.rect(x, 9, 3, 4, (i, j) => tone(BRASS, j == 0 ? 4 : i == 1 && j == 2 ? -7 : 0))); g.rect(9, 14, 6, 4, (x, y) => tone(CREAM, y == 0 ? 2 : 0)); g.rect(10, 15, 4, 1, RED); g.rect(10, 16, 3, 1, INK); g.rect(4, 20, 3, 2, (x, y) => tone('#1c1a1c', y ? -2 : 2)); g.rect(17, 20, 3, 2, (x, y) => tone('#1c1a1c', y ? -2 : 2)); g.rect(9, 3, 6, 1, tone(IRON, 2));
	});
	k.appIcon('concerts', '#3b1f66', g => {
		const keep = (x, y, c) => { if (g.get(x, y)) g.set(x, y, c); };
		for (const [ox, tx, c] of [[7, 22, '#ffd56a'], [24, 9, '#6fe0ff'], [16, 16, '#ff7fc0']]) for (let y = 7; y < 23; y++) for (let x = 2; x < 30; x++) { const t = (y - 6) / 17, far = Math.abs(x + .5 - ox - (tx - ox) * t) / (.8 + t * 4.6); if (far < 1) keep(x, y, add(g.get(x, y), c, (far < .5 ? .5 : .27) * (1 - t * .5))); }
		each(g, 3, 4, 26, 1, x => tone(IRON, 2)); each(g, 3, 5, 26, 1, x => x % 3 ? 0 : tone(IRON, -2)); [7, 16, 24].forEach(x => { g.rect(x - 1, 5, 3, 2, tone('#2b2338', 1)); g.set(x, 7, '#ffffff'); });
		const oval = (x, y) => Math.hypot(x / 5.6, y / 7.2);
		for (let y = -8; y <= 8; y++) for (let x = -7; x <= 7; x++) { const o = oval(x, y); if (o <= 1.16 && o > 1) g.set(16 + x, 14 + y, hex('#160c26')); if (o > 1) continue; g.set(16 + x, 14 + y, o > .84 ? tone(IRON, x + y < -2 ? 5 : x + y > 3 ? -5 : 0) : Math.abs(y) < 1 ? tone(BRASS, y < 0 ? 4 : x < -2 ? 3 : 0) : x % 2 == 0 ? tone(IRON, 4 - Math.abs(x + 1) - (y > 2 ? 2 : 0)) : hex('#3a3548')); }
		g.rect(15, 21, 3, 3, (x, y) => tone(IRON, x == 0 ? 3 : x == 2 ? -5 : 0)); g.set(13, 10, '#ffffff'); g.set(13, 11, '#ffffff'); g.set(14, 9, '#ffffff');
		for (let y = 23; y < 26; y++) for (let x = 1; x < 31; x++) keep(x, y, tone(y == 23 ? '#e0b040' : '#6b4427', y == 25 ? -4 : 0));
		for (const [x, y, a] of [[4, 27, 1], [10, 28, 0], [16, 27, 1], [22, 28, 0], [28, 27, -1]]) { for (let j = -2; j < 6; j++) for (let i = -3; i < 4; i++) if (j < 2 ? Math.hypot(i, j) <= 2 : true) keep(x + i, y + j, hex('#140a28')); keep(x, y - 2, hex('#6a4a9a')); if (a) for (let j = 0; j < 5; j++) keep(x + 3 * a, y - 4 + j, hex('#140a28')); }
	});
};
