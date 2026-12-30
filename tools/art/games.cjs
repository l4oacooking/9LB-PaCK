// The six tournaments: tiles of the falling floor, the role cards, the blindfold, the clipboards of the item race and bingo, and the badges for the phone.
module.exports = k => {
	const { tone, hex, WALNUT, WALNUT_DARK, BRASS, CREAM } = k, B = 'season:block/';
	const clamp = (v, a, b) => Math.max(a, Math.min(b, v)), mix = (a, b, t) => { a = Array.isArray(a) ? a : hex(a); b = Array.isArray(b) ? b : hex(b); return [0, 1, 2].map(i => a[i] + (b[i] - a[i]) * t).concat(255); };
	// Dice of its own, so that several pictures can show the same stone: they get the same seed.
	let seed = 7;
	const rnd = () => (seed = seed * 16807 % 2147483647) / 2147483647, pick = a => a[rnd() * a.length | 0];
	const texture = (kind, name, w, h, draw, from = name) => { seed = [...from].reduce((n, c) => (n * 31 + c.charCodeAt(0)) % 2147483647, 7); k.texture(kind, name, w, h, draw); };
	const RED = '#b0392b', BLUE = '#3f7fb0', SKIN = '#c98f6b', HAIR = '#4b2f1c', NIGHT = '#1b2540', LEAF = '#4c7a34';

	// ==== falling floor ====
	// Every tile is a slab with a bevelled rim and a small inlay in the middle: brass in marble, brass in walnut, copper in slate.
	const FLOORS = [['marble', '#e9e2d2', '#b9a88c'], ['walnut', '#93603a', '#5b3721'], ['slate', '#6f7a80', '#434b52']];
	const vein = (g, c, n) => { for (let i = 0; i < n; i++) { let x = rnd() * 32, y = rnd() * 32, a = rnd() * 6.3; const l = 14 + rnd() * 16; for (let j = 0; j < l; j++) { const X = Math.round(x), Y = Math.round(y), old = g.get(X, Y); if (old) { g.set(X, Y, mix(old, c, .42)); if (rnd() < .5) { const o = g.get(X + 1, Y); if (o) g.set(X + 1, Y, mix(o, c, .18)); } } a += (rnd() - .5) * .9; x += Math.cos(a); y += Math.sin(a); } } };
	const slab = (g, kind, c) => {
		if (kind == 'walnut') {
			// Four pieces of veneer whose grain meets in the middle.
			g.rect(0, 0, 32, 32, (x, y) => { const X = Math.min(x, 31 - x), Y = Math.min(y, 31 - y), v = X + Y * .35 + 1.6 * Math.sin(Y * .5 + X * .15); return tone(c, [1, 0, -1, 0, 1, -2, 0, -1][((Math.floor(v * 1.1) % 8) + 8) % 8] + (rnd() < .1 ? -1 : 0) + (x == 15 || x == 16 || y == 15 || y == 16 ? -1 : 0)); });
		} else {
			g.rect(0, 0, 32, 32, (x, y) => tone(c, Math.round(1.6 * Math.sin(x * .21 + y * .13 + 1.5 * Math.sin(y * .17))) + (rnd() < .22 ? pick([-1, 1]) : 0)));
			if (kind == 'marble') { vein(g, '#8d7f6c', 4); vein(g, '#fffdf4', 3); } else { for (let i = 0; i < 9; i++) { const y = 3 + rnd() * 26 | 0, x = rnd() * 22 | 0, l = 6 + rnd() * 12 | 0; for (let j = 0; j < l; j++) { const X = x + j, Y = y + (j / 6 | 0), o = g.get(X, Y); if (o) g.set(X, Y, tone(o, -2)); const p = g.get(X, Y - 1); if (p) g.set(X, Y - 1, tone(p, 1)); } } }
		}
		// Light from the north west: bright rim there, dark one opposite, a joint around everything.
		for (let i = 0; i < 32; i++) { g.set(i, 1, tone(g.get(i, 1), 4)); g.set(1, i, tone(g.get(1, i), 3)); g.set(i, 30, tone(g.get(i, 30), -4)); g.set(30, i, tone(g.get(30, i), -3)); }
		for (let i = 0; i < 32; i++) for (const [x, y] of [[i, 0], [0, i], [i, 31], [31, i]]) g.set(x, y, tone(mix(c, '#1a1410', .62), 0));
	};
	const inlay = (g, kind, dark) => {
		const m = kind == 'slate' ? '#b06a42' : BRASS, at = (x, y, s) => g.set(x, y, tone(m, s));
		if (dark) { // a small star
			for (let i = -4; i <= 4; i++) { at(15 + i, 15, i < 0 ? 2 : -1); at(16 + i, 16, i < 0 ? 0 : -3); at(15, 15 + i, i < 0 ? 3 : 0); at(16, 16 + i, i < 0 ? 1 : -3); }
			[[13, 13], [18, 13], [13, 18], [18, 18]].forEach(([x, y]) => at(x, y, -1)); g.rect(15, 15, 2, 2, (x, y) => tone(m, 5 - x - y * 2));
		} else { // a thin square on its corner
			for (let i = 0; i <= 6; i++) { at(15 - i, 9 + i, 3); at(16 + i, 9 + i, 0); at(15 - i, 22 - i, -1); at(16 + i, 22 - i, -3); }
			g.rect(15, 15, 2, 2, (x, y) => tone(m, 3 - x - y * 2));
		}
		// Little corner pins hold the slab.
		[[4, 4], [27, 4], [4, 27], [27, 27]].forEach(([x, y]) => { at(x, y, 4); g.set(x + 1, y + 1, tone(g.get(x + 1, y + 1), -5)); });
	};
	// The same crack every time, so that the second picture is the first one gone further.
	const CRACK = [[[14, 14], [9, 11], [6, 13], [2, 9]], [[17, 14], [21, 9], [20, 5], [24, 1]], [[17, 18], [23, 20], [26, 25], [30, 26]], [[14, 18], [12, 23], [14, 27], [11, 30]]], MORE = [[[9, 11], [9, 6], [5, 2]], [[21, 9], [27, 11], [30, 8]], [[23, 20], [27, 16], [30, 17]], [[12, 23], [6, 24], [2, 28]], [[14, 14], [17, 18]], [[17, 14], [14, 18]], [[26, 25], [22, 29]], [[20, 5], [15, 4], [13, 1]]];
	const cracks = (g, c, n) => {
		const deep = mix(c, '#0c0806', .82), draw = (path, wide) => { for (let i = 1; i < path.length; i++) { const [a, b] = [path[i - 1], path[i]], l = Math.max(Math.abs(b[0] - a[0]), Math.abs(b[1] - a[1])); for (let j = 0; j <= l; j++) { const x = Math.round(a[0] + (b[0] - a[0]) * j / l), y = Math.round(a[1] + (b[1] - a[1]) * j / l); g.set(x, y, deep); if (wide && j % 3) g.set(x + 1, y, mix(c, '#0c0806', .6)); const o = g.get(x, y + 1); if (o && o[0] > deep[0] + 30) g.set(x, y + 1, tone(o, 3)); } } };
		if (n) CRACK.forEach(p => draw(n == 1 ? p.slice(0, 3) : p, n == 2));
		if (n == 2) { MORE.forEach(p => draw(p, false)); g.rect(14, 14, 4, 4, (x, y) => mix(c, '#0c0806', .55 + ((x + y) % 2) * .3)); [[7, 17], [22, 13], [18, 25], [10, 8]].forEach(([x, y]) => { g.rect(x, y, 2, 2, deep); g.set(x, y + 2, tone(c, 3)); }); }
	};
	const states = {};
	FLOORS.forEach(([kind, light, dark], f) => {
		texture('block', `games_floor_${kind}_side`, 32, 32, g => {
			// The edge: the slab on top, a brass strip, then a shadowed body with ribs.
			g.rect(0, 0, 32, 32, (x, y) => tone(mix(dark, '#17110d', clamp((y - 8) / 34, 0, .7)), (x % 8 == 0 ? 2 : x % 8 == 7 ? -4 : 0) + (rnd() < .2 ? pick([-1, 1]) : 0)));
			g.rect(0, 0, 32, 7, (x, y) => tone(light, (y == 0 ? 3 : y == 6 ? -5 : 0) + (kind == 'walnut' ? pick([0, 0, -1]) : rnd() < .2 ? -1 : 0)));
			g.rect(0, 7, 32, 2, (x, y) => tone(kind == 'slate' ? '#b06a42' : BRASS, (y ? -4 : 2) + (x % 11 == 3 ? 2 : 0)));
			g.rect(0, 9, 32, 1, (x, y) => tone(mix(dark, '#17110d', .5), -4));
		});
		texture('block', `games_floor_${kind}_below`, 32, 32, g => { g.rect(0, 0, 32, 32, (x, y) => tone(mix(dark, '#17110d', .35), (x % 16 < 2 || y % 16 < 2 ? 3 : x % 16 == 2 || y % 16 == 2 ? -4 : 0) + (rnd() < .25 ? pick([-1, 1]) : 0))); [[0, 0], [16, 0], [0, 16], [16, 16]].forEach(([x, y]) => g.rect(x, y, 2, 2, (i, j) => tone(BRASS, 2 - i * 2 - j * 2))); });
		// All three pictures of a tile have to be the same stone.
		for (const d of [false, true]) for (let n = 0; n < 3; n++) {
			const name = `games_floor_${kind}_${d ? 'dark' : 'light'}_${n}`;
			texture('block', name, 32, 32, g => { const c = d ? dark : light; slab(g, kind, c); inlay(g, kind, d); cracks(g, c, n); }, kind + d);
			k.put(k.A + `models/block/${name}.json`, { parent: 'minecraft:block/cube', textures: { particle: B + name, up: B + name, down: B + `games_floor_${kind}_below`, north: B + `games_floor_${kind}_side`, south: B + `games_floor_${kind}_side`, east: B + `games_floor_${kind}_side`, west: B + `games_floor_${kind}_side` } });
			states[`cracks=${n},dark=${d},floor=${f}`] = { model: B + name };
		}
	});
	k.put(k.A + 'blockstates/games_floor.json', { variants: states });
	k.text('block.season.games_floor', 'Falling Tile');

	// ==== role cards ====
	// 72 x 104: walnut with a brass line, inside a scene of 58 x 90.
	const CW = 72, CH = 104, IN = 7;
	const frame = g => {
		g.rect(0, 0, CW, CH, (x, y) => { const e = Math.min(x, CW - 1 - x), f = Math.min(y, CH - 1 - y), d = Math.min(e, f); if (e + f < 3) return 0; if (d == 0) return hex('#1c0f07'); return tone(WALNUT, (d == 1 ? (x < y ? 2 : y < 3 ? 3 : -2) : 0) + Math.round(1.3 * Math.sin((e > f ? y * 1.1 + Math.sin(x * .2) * 2 : x * 1.1 + Math.sin(y * .2) * 2))) - (rnd() < .12 ? 1 : 0)); });
		const line = (d, s) => { for (let x = d; x < CW - d; x++) { g.set(x, d, tone(BRASS, s + 2)); g.set(x, CH - 1 - d, tone(BRASS, s - 3)); } for (let y = d; y < CH - d; y++) { g.set(d, y, tone(BRASS, s + 1)); g.set(CW - 1 - d, y, tone(BRASS, s - 2)); } };
		line(4, 1); for (const d of [3, 6]) { for (let x = d; x < CW - d; x++) { g.set(x, d, tone(WALNUT_DARK, d == 6 ? -4 : 0)); g.set(x, CH - 1 - d, tone(WALNUT_DARK, -2)); } for (let y = d; y < CH - d; y++) { g.set(d, y, tone(WALNUT_DARK, d == 6 ? -4 : 0)); g.set(CW - 1 - d, y, tone(WALNUT_DARK, -2)); } }
		// Brass corners.
		for (const [x, y] of [[2, 2], [CW - 8, 2], [2, CH - 8], [CW - 8, CH - 8]]) g.rect(x, y, 6, 6, (i, j) => i + j == 0 || i + j == 10 ? 0 : tone(BRASS, 4 - i - j + ((i == 2 || i == 3) && (j == 2 || j == 3) ? -4 : 0)));
	};
	// Colours from top to bottom, with a mixed row between two bands, the way it is done in small pictures.
	const sky = (g, stops, y0, y1) => { for (let y = y0; y < y1; y++) { const p = (y - y0) / (y1 - y0) * (stops.length - 1); for (let x = IN; x < CW - IN; x++) { const q = p * 4 + ((x * 2 + y * 3) % 4) / 4 - .4, t = clamp(Math.round(q) / 4, 0, stops.length - 1), i = Math.min(stops.length - 2, Math.floor(t)); g.set(x, y, mix(stops[i], stops[i + 1], t - i)); } } };
	const ground = (g, h, c, sway, at = 0, light = 0) => { for (let x = IN; x < CW - IN; x++) { const top = Math.round(h + sway * Math.sin((x + at) * .11) + sway * .4 * Math.sin((x + at) * .29)); for (let y = top; y < CH - IN; y++) g.set(x, y, tone(c, (y == top ? 3 + light : y == top + 1 ? 1 : -Math.min(4, (y - top) / 7 | 0)) + (rnd() < .16 ? pick([-1, 1]) : 0))); } };
	// Draws only inside the frame, and leaves a pixel alone where the colour is undefined.
	const inside = g => { const set = (x, y, c) => { x = Math.round(x); y = Math.round(y); if (typeof c == 'function') c = c(x, y); if (c && x >= IN && y >= IN && x < CW - IN && y < CH - IN) g.set(x, y, c); };
		return { set, get: g.get, rect: (x, y, w, h, c) => { for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) set(x + i, y + j, c(i, j)); }, disc: (cx, cy, r, c) => { for (let y = Math.floor(cy - r); y <= cy + r; y++) for (let x = Math.floor(cx - r); x <= cx + r; x++) if (Math.hypot(x - cx, y - cy) <= r) set(x, y, c(x - cx, y - cy)); } }; };
	const pine = (g, x, y, h, c, w = h * .32) => { for (let j = 0; j < h; j++) { const r = Math.round((j % 6 + 2) / 7 * w * (.35 + .65 * j / h)); for (let i = -r; i <= r; i++) g.set(x + i, y - h + j, tone(c, i < 0 ? 1 : i == r ? -3 : -1)); } g.rect(x - 1, y, 2, 3, () => tone('#2a1c12', 0)); };
	// A thick line with light on its upper left, for arms, legs and sticks.
	const limb = (g, x0, y0, x1, y1, w, c) => { const l = Math.hypot(x1 - x0, y1 - y0) || 1, dx = (x1 - x0) / l, dy = (y1 - y0) / l; for (let y = Math.floor(Math.min(y0, y1) - w); y <= Math.max(y0, y1) + w; y++) for (let x = Math.floor(Math.min(x0, x1) - w); x <= Math.max(x0, x1) + w; x++) { const a = (x - x0) * dx + (y - y0) * dy, b = (x - x0) * -dy + (y - y0) * dx; if (a >= -.6 && a <= l + .6 && Math.abs(b) <= w / 2) { const s = -b * (dy > 0 ? 1 : -1) * Math.sign(dx || 1); g.set(x, y, tone(c, Math.abs(b) > w / 2 - 1 ? (b * (Math.abs(dx) > Math.abs(dy) ? Math.sign(dx) : -Math.sign(dy)) < 0 ? 3 : -4) : 0)); } } };
	// A box seen from the front: light on top and left.
	const box = (g, x, y, w, h, c, base = 0) => g.rect(x, y, w, h, (i, j) => tone(c, base + (j == 0 ? 3 : i == 0 ? 2 : i == w - 1 ? -4 : j == h - 1 ? -4 : i == w - 2 ? -2 : 0)));
	const shadow = (g, cx, y, r) => { for (let x = -r; x <= r; x++) for (let j = -2; j <= 2; j++) if (x * x / r / r + j * j / 5 <= 1) { const o = g.get(cx + x, y + j); if (o) g.set(cx + x, y + j, tone(mix(o, '#120c10', .5), 0)); } };

	texture('gui/games', 'card_back', CW, CH, g => {
		frame(g);
		g.rect(IN, IN, CW - IN * 2, CH - IN * 2, (x, y) => { const X = x - 28.5, Y = y - 44.5, d = ((x + y) % 10 + 10) % 10, e = ((x - y) % 10 + 10) % 10; return tone('#7c2a22', (d == 0 || e == 0 ? 4 : d == 1 || e == 1 ? -3 : (d == 5 && e == 5) ? 7 : 0) + Math.round(1.5 - Math.hypot(X, Y) / 18)); });
		for (let d = 8; d < 10; d++) { for (let x = d; x < CW - d; x++) { g.set(x, d, tone(BRASS, 3 - (d - 8) * 5)); g.set(x, CH - 1 - d, tone(BRASS, (d - 8) * 4 - 3)); } for (let y = d; y < CH - d; y++) { g.set(d, y, tone(BRASS, 2 - (d - 8) * 5)); g.set(CW - 1 - d, y, tone(BRASS, (d - 8) * 4 - 2)); } }
		// A brass compass rose on a dark shield, the sign of the tournaments.
		g.disc(35.5, 51.5, 20, (x, y) => { const r = Math.hypot(x, y); return r > 18.6 ? tone(BRASS, x + y < 0 ? 3 : -4) : r > 17 ? tone(BRASS, x + y < 0 ? -2 : 1) : tone('#2a1512', r > 15.5 ? -2 : (rnd() < .2 ? 1 : 0)); });
		for (let i = 0; i < 8; i++) { const a = i * Math.PI / 4, l = i % 2 ? 10 : 16; for (let t = 0; t <= l; t += .25) { const w = (1 - t / l) * (i % 2 ? 2.4 : 3.6); for (let s = -w; s <= w; s += .4) g.set(Math.round(35.5 + Math.cos(a) * t - Math.sin(a) * s), Math.round(51.5 + Math.sin(a) * t + Math.cos(a) * s), tone(i % 2 ? '#a07432' : BRASS, s < 0 ? 3 : -3)); } }
		g.disc(35.5, 51.5, 3.2, (x, y) => tone(RED, 3 - (x + y))); g.set(34, 50, hex('#ffd9c0'));
	});

	texture('gui/games', 'card_runner', CW, CH, f0 => {
		frame(f0); const g = inside(f0);
		sky(g, ['#5b3b6b', '#a8506a', '#e58358', '#ffc36b', '#ffe7a8'], IN, 72);
		g.disc(48, 58, 10, (x, y) => mix('#fff6cf', '#ffd980', clamp(Math.hypot(x, y) / 10, 0, 1)));
		[[12, 18, 14], [30, 26, 18], [47, 15, 13], [18, 36, 12]].forEach(([x, y, l]) => { for (let i = 0; i < l; i++) { g.set(x + i, y, tone('#f3a978', 2)); if (i > 2 && i < l - 3) g.set(x + i, y - 1, tone('#f7c295', 2)); if (i > 1) g.set(x + i, y + 1, tone('#b85f63', 1)); } });
		ground(g, 64, '#7d4f5c', 4, 20); for (const [x, h] of [[11, 13], [17, 17], [23, 11], [57, 14], [62, 18]]) pine(g, x, 66 + (x % 3), h, '#54384c');
		ground(g, 73, '#6d6a34', 2.4, 4); ground(g, 83, '#a07a45', 1.2, 0, 1);
		for (let i = 0; i < 26; i++) { const x = 8 + rnd() * 56, y = 76 + rnd() * 20; g.set(x | 0, y | 0, tone('#c79a5c', 3)); if (i % 3 == 0) { g.set(x | 0, 77, tone('#8d9440', 4)); g.set(x | 0, 76, tone('#8d9440', 2)); } }
		shadow(g, 34, 90, 17);
		// Dust behind the feet.
		[[10, 80, 2.3], [14, 86, 4.3], [21, 88, 3.2], [24, 83, 1.6]].forEach(([x, y, r]) => g.disc(x, y, r, (i, j) => tone('#d9b67e', clamp(2 - i - j * 1.6, -4, 4))));
		// Runs to the right: far arm and leg first.
		limb(g, 37, 52, 28, 60, 6, tone('#3b6f99', -4)); limb(g, 28, 60, 23, 55, 5, tone(SKIN, -3));
		limb(g, 34, 66, 26, 73, 7, tone('#3a3f63', -3)); limb(g, 26, 73, 17, 74, 6, tone('#3a3f63', -4)); limb(g, 16, 71, 15, 77, 5, tone('#2c211b', 0));
		limb(g, 37, 48, 33, 66, 13, BLUE);
		limb(g, 34, 66, 45, 73, 7, '#474d78'); limb(g, 45, 73, 45, 84, 6, '#474d78'); limb(g, 44, 86, 51, 86, 5, '#4a3626');
		limb(g, 36, 50, 45, 59, 6, '#4a8bc0'); limb(g, 45, 59, 53, 53, 5, SKIN);
		// The scarf flies.
		for (let i = 0; i < 20; i++) { const y = 44 + Math.round(2.4 * Math.sin(i * .5)) - (i / 7 | 0); for (let j = 0; j < 5 - (i > 15 ? i - 15 : 0); j++) g.set(33 - i, y + j, tone(RED, j == 0 ? 4 : j == 4 ? -4 : i % 5 == 0 ? -2 : 1)); }
		g.rect(32, 43, 14, 5, (x, y) => tone(RED, 3 - y * 2 + (x % 4 == 0 ? -1 : 0)));
		// Head, looking back over the shoulder a little: big eyes.
		box(g, 32, 27, 17, 16, SKIN); g.rect(32, 26, 17, 5, (x, y) => tone(HAIR, (y == 0 ? 3 : 0) + (x * 7 % 5 == 0 ? 2 : 0))); g.rect(32, 31, 4, 7, (x, y) => tone(HAIR, x == 0 ? 1 : -1)); g.rect(30, 27, 2, 6, () => tone(HAIR, 0)); g.rect(27, 28, 3, 3, () => tone(HAIR, 1));
		g.rect(38, 34, 3, 3, (x, y) => x == 2 ? hex('#33508a') : hex('#ffffff')); g.rect(44, 34, 3, 3, (x, y) => x == 2 ? hex('#33508a') : hex('#ffffff')); g.rect(38, 32, 3, 1, () => tone(HAIR, 0)); g.rect(44, 32, 3, 1, () => tone(HAIR, 0));
		g.rect(41, 39, 5, 2, (x, y) => y ? tone('#7c3a30', 0) : hex('#fff4e6')); g.set(36, 33, hex('#bfe6ff')); g.set(35, 35, hex('#bfe6ff'));
	});

	texture('gui/games', 'card_hunter', CW, CH, f0 => {
		frame(f0); const g = inside(f0);
		sky(g, ['#101a33', '#1c2f4d', '#31506a', '#6f7f7d'], IN, 74);
		for (let i = 0; i < 26; i++) g.set(IN + rnd() * 58 | 0, IN + rnd() * 34 | 0, mix(NIGHT, '#e8ecff', .4 + rnd() * .6));
		for (const [x, h] of [[9, 40], [16, 32], [23, 38], [30, 28], [40, 30], [47, 40], [55, 33], [63, 42]]) pine(g, x, 72, h, '#22394a');
		ground(g, 70, '#25393a', 1.5, 3); for (const [x, h] of [[8, 52], [64, 55]]) pine(g, x, 84, h, '#152a2c', 13);
		ground(g, 82, '#2f4a33', 1.6, 9, 1);
		// Firelight around the torch, drawn first so that it falls on everything behind.
		for (let y = IN; y < CH - IN; y++) for (let x = IN; x < CW - IN; x++) { const d = Math.hypot(x - 54, (y - 33) * .9); if (d < 32 && (x + y) % 2 == 0 || d < 21) g.set(x, y, mix(g.get(x, y), '#ff9c3a', clamp((32 - d) / 32, 0, 1) * .5)); }
		shadow(g, 35, 92, 16);
		box(g, 28, 76, 7, 16, '#4b3b2e'); box(g, 36, 76, 7, 16, '#4b3b2e', -1); g.rect(27, 90, 8, 3, (x, y) => tone('#241a14', 2 - y)); g.rect(36, 90, 8, 3, (x, y) => tone('#241a14', 1 - y));
		box(g, 26, 53, 19, 24, RED); g.rect(26, 70, 19, 3, (x, y) => tone('#3a271a', 2 - y)); g.rect(34, 69, 4, 5, (x, y) => tone(BRASS, 3 - x - y)); g.rect(35, 54, 1, 16, () => tone(RED, -5)); g.rect(28, 55, 5, 4, (x, y) => tone(RED, y == 0 ? -4 : 1));
		// The arm with the torch.
		limb(g, 47, 57, 54, 47, 6, tone(RED, 2)); g.rect(52, 42, 5, 5, (x, y) => tone(SKIN, 2 - y));
		limb(g, 54, 46, 54, 33, 3, '#8a5c34'); for (let y = 0; y < 14; y++) { const r = [0, 1, 1, 2, 2, 3, 3, 4, 4, 4, 3, 3, 2, 1][y]; for (let x = -r; x <= r; x++) g.set(54 + x + (y < 5 ? 1 : 0), 20 + y, Math.abs(x) >= r - (y < 4 ? 0 : 1) ? hex('#f0762a') : Math.abs(x) >= r - 2 ? hex('#ffbe45') : hex('#fff3b8')); }
		[[49, 17], [59, 13], [57, 18], [51, 11]].forEach(([x, y]) => g.set(x, y, hex('#ffb347')));
		// Head with a hood in the shade, eyes catching the light.
		box(g, 26, 34, 19, 18, '#7d2a20'); g.rect(26, 33, 19, 3, (x, y) => tone('#7d2a20', 4 - y * 2)); g.rect(29, 38, 13, 13, (x, y) => tone(SKIN, (y < 3 ? -7 : -2) + (x > 8 ? 3 : 0) - (y == 12 ? 2 : 0)));
		g.rect(31, 42, 3, 2, x => x == 1 ? hex('#1d120c') : hex('#f6ead0')); g.rect(38, 42, 3, 2, x => x == 1 ? hex('#1d120c') : hex('#fff6da')); g.rect(30, 40, 4, 1, () => tone(HAIR, -2)); g.rect(38, 40, 4, 1, () => tone(HAIR, -2)); g.rect(32, 47, 7, 1, () => tone('#6d3a2c', 0)); g.rect(30, 48, 11, 3, (x, y) => tone(HAIR, (x * 3 + y) % 4 == 0 ? 2 : 0));
		// The compass in the other hand, big, needle to the left.
		limb(g, 25, 57, 20, 66, 6, tone(RED, -1));
		g.disc(20, 72, 12, (x, y) => { const r = Math.hypot(x, y); return r > 10.8 ? tone('#7a5a24', x + y < 0 ? 1 : -4) : r > 8.6 ? tone(BRASS, x + y < -4 ? 5 : x + y > 4 ? -4 : 0) : r > 7.6 ? tone('#5b4420', -2) : tone(CREAM, Math.round(1 - r / 5)); });
		[[20, 66], [20, 78], [14, 72], [26, 72]].forEach(([x, y]) => g.set(x, y, tone('#5b4420', 0)));
		for (let t = 0; t <= 6; t += .25) for (let s = -1.4 * (1 - t / 6); s <= 1.4 * (1 - t / 6) + .1; s += .5) { g.set(Math.round(20 - t * .8 - s * .6), Math.round(72 - t * .6 + s * .8), tone('#d83c2a', s < 0 ? 3 : -1)); g.set(Math.round(20 + t * .8 - s * .6), Math.round(72 + t * .6 + s * .8), tone('#4c5a66', s < 0 ? 3 : -1)); }
		g.set(20, 72, tone(BRASS, 5)); g.rect(18, 81, 6, 4, (x, y) => tone(SKIN, 1 - y)); g.rect(18, 58, 4, 3, (x, y) => tone(BRASS, 3 - x - y));
		[[14, 66], [15, 65], [13, 68]].forEach(([x, y]) => g.set(x, y, hex('#fffdf0')));
	});

	texture('gui/games', 'card_hider', CW, CH, f0 => {
		frame(f0); const g = inside(f0);
		sky(g, ['#141c3a', '#22305a', '#3c4c7c', '#6a6f92'], IN, 66);
		for (let i = 0; i < 34; i++) g.set(IN + rnd() * 58 | 0, IN + rnd() * 40 | 0, mix('#22305a', '#f4f0ff', .4 + rnd() * .6));
		g.disc(51, 21, 8, (x, y) => Math.hypot(x + 4, y + 2) < 7 ? 0 : tone('#f3e6b8', 2 - (x + y) / 5)); 
		for (let y = 8; y < 34; y++) for (let x = 36; x < 65; x++) { const d = Math.hypot(x - 52, y - 21); if (d > 8.5 && d < 12 && (x + y) % 2) g.set(x, y, mix(g.get(x, y), '#f3e6b8', .16)); }
		// A house with one lit window, far away.
		box(g, 11, 47, 17, 18, '#4b3a3c'); for (let j = 0; j < 8; j++) g.rect(9 + j, 47 - j, 21 - j * 2, 1, x => tone('#5b2f2c', x < 2 ? 3 : -j / 3)); g.rect(16, 53, 6, 6, (x, y) => x == 2 || y == 3 ? hex('#5a3a1c') : hex('#ffcf6a')); g.rect(23, 38, 3, 5, () => tone('#3a2c30', 1));
		ground(g, 64, '#2f4a3c', 1.4, 6); for (let i = 0; i < 40; i++) { const x = IN + rnd() * 58 | 0, y = 66 + rnd() * 30 | 0; g.set(x, y, tone('#4d7350', 1)); g.set(x, y - 1, tone('#5f8a5c', 2)); }
		shadow(g, 38, 93, 23);
		// The barrel, its lid on somebody's head.
		const by = 59, bh = 34, half = y => 16 + Math.round(3 * Math.sin((y - by) / bh * Math.PI));
		g.rect(22, 46, 31, 13, () => tone('#0f0a0a', 0));
		for (let y = 48; y < by + 2; y++) for (let x = -15; x <= 15; x++) g.set(37 + x, y, tone('#1a0f0a', 0));
		// Hair and eyes in the dark gap.
		g.rect(28, 46, 19, 14, (x, y) => tone(SKIN, (y < 5 ? -8 : -4) + (x == 0 ? 1 : x == 18 ? -4 : 0))); g.rect(28, 45, 19, 5, (x, y) => tone(HAIR, (x * 5 % 7 == 0 ? 2 : 0) - (y == 4 && x % 3 == 0 ? 9 : 0)));
		for (const x of [31, 40]) { g.rect(x, 52, 5, 4, () => hex('#fffdf2')); g.rect(x + 1 + (x > 35 ? 1 : 0), 52, 3, 4, (i, j) => hex(i == 1 && j < 3 ? '#122010' : '#4f8a3e')); g.set(x + 2, 52, hex('#ffffff')); g.rect(x - 1, 50, 6, 1, () => tone(HAIR, -2)); }
		for (let y = by; y < by + bh; y++) { const w = half(y); for (let x = -w; x <= w; x++) { const u = x / w, st = Math.floor((Math.asin(clamp(u, -1, 1)) + 1.6) * 3.4), joint = Math.floor((Math.asin(clamp((x + 1) / w, -1, 1)) + 1.6) * 3.4) != st; const hoop = [by + 4, by + 5, by + 6, by + bh - 8, by + bh - 7, by + bh - 6].includes(y); g.set(37 + x, y, hoop ? tone('#7f868c', Math.round(3 - Math.abs(u + .35) * 7) + (y == by + 4 || y == by + bh - 8 ? 2 : y == by + 6 || y == by + bh - 6 ? -3 : 0)) : tone('#94653a', Math.round(2 - Math.abs(u + .35) * 6) + (joint ? -5 : (st * 7 + y * 3) % 11 == 0 ? -2 : (st * 5) % 3 - 1) + (y == by ? 4 : 0))); } }
		for (const x of [-9, 5]) { g.set(37 + x, by + 5, tone('#c8ced2', 3)); g.set(37 + x, by + bh - 7, tone('#c8ced2', 3)); }
		// The lid, tilted.
		for (let x = -18; x <= 18; x++) { const y = 42 + Math.round(x * -.12); for (let j = 0; j < 5; j++) g.set(37 + x, y + j, j == 0 ? tone('#b07c48', 3) : j == 4 ? tone('#5b3b20', -2) : tone('#94653a', (x % 7 == 0 ? -4 : 0) - (x > 10 ? 2 : 0))); }
		g.rect(34, 39, 6, 3, (x, y) => tone('#7f868c', 3 - y * 2 - (x == 5 ? 3 : 0)));
		// Fingers over the edge.
		for (const x of [24, 27, 45, 48]) g.rect(x, 57, 2, 4, (i, j) => tone(SKIN, 1 - j));
		// Leaves in front.
		for (let i = 0; i < 58; i++) { const l = rnd() < .5, x = l ? IN + rnd() * 13 : 53 + rnd() * 12, y = 78 + rnd() * 18, s = pick([-3, -1, 1, 3]); g.rect(x | 0, y | 0, 3, 2, (a, b) => tone('#456b3c', s + (b ? -2 : 1))); }
	});

	texture('gui/games', 'card_seeker', CW, CH, f0 => {
		frame(f0); const g = inside(f0);
		// A wall of the town in the evening, a lantern at the side.
		g.rect(IN, IN, 58, 74, (x, y) => { const row = y / 7 | 0, X = (x + row % 2 * 7) % 14, joint = X == 0 || y % 7 == 0; return joint ? tone('#2c2430', -1) : tone('#4d4048', (y % 7 == 1 ? 2 : y % 7 == 6 ? -2 : 0) + (X == 1 ? 1 : 0) + ((row * 5 + ((x + row % 2 * 7) / 14 | 0) * 3) % 4 - 1.5) + (rnd() < .12 ? -1 : 0)); });
		ground(g, 81, '#6e5a48', 0, 0, 1); for (let x = IN; x < CW - IN; x += 9) for (let y = 83; y < 97; y++) g.set(x + (y - 83) / 2 | 0, y, tone('#4b3b30', 0));
		for (let y = IN; y < CH - IN; y++) for (let x = IN; x < CW - IN; x++) { const d = Math.hypot(x - 14, y - 24); if (d < 44 && ((x + y) % 2 == 0 || d < 30)) g.set(x, y, mix(g.get(x, y), '#ffb04a', clamp((44 - d) / 44, 0, 1) * .55)); }
		g.rect(14, 8, 1, 9, () => tone('#3a3a40', 1)); g.rect(11, 17, 7, 2, (x, y) => tone('#54565e', 2 - y * 3)); g.rect(11, 19, 7, 9, (x, y) => x == 0 || x == 6 ? tone('#54565e', x ? -3 : 1) : mix('#ffb648', '#fff6d0', clamp(1.3 - Math.hypot(x - 3, y - 4.5) / 4, 0, 1))); g.rect(11, 28, 7, 2, (x, y) => tone('#54565e', 1 - y * 3));
		shadow(g, 38, 93, 17);
		box(g, 30, 78, 8, 14, '#3f465e'); box(g, 39, 78, 8, 14, '#3f465e', -1); g.rect(29, 90, 9, 3, (x, y) => tone('#241a14', 2 - y)); g.rect(39, 90, 9, 3, (x, y) => tone('#241a14', 1 - y));
		box(g, 27, 55, 23, 24, RED); for (const x of [33, 43]) g.rect(x, 55, 2, 24, i => tone('#e8c14e', i ? -3 : 1)); g.rect(27, 66, 23, 2, (x, y) => tone('#e8c14e', 1 - y * 3));
		// Arms stretched out, feeling the way.
		limb(g, 28, 59, 17, 64, 7, tone(RED, 1)); limb(g, 50, 59, 59, 66, 7, tone(RED, -1));
		for (const [x, y, d] of [[11, 61, -1], [59, 64, 1]]) { g.rect(x, y, 6, 6, (i, j) => tone(SKIN, 2 - j)); for (let i = 0; i < 3; i++) g.rect(d < 0 ? x - 2 : x + 5, y - 1 + i * 3, 3, 2, (a, b) => tone(SKIN, 2 - b * 3)); }
		// Head: red cap, and a cloth over the eyes that has slipped a little.
		box(g, 27, 32, 22, 22, SKIN); g.rect(27, 28, 22, 9, (x, y) => tone(RED, (y == 0 ? 4 : y == 8 ? -4 : 0) + (x == 0 ? 2 : x > 18 ? -3 : 0) + (x == 11 ? -2 : 0))); g.rect(29, 26, 18, 2, (x, y) => tone(RED, 4 - y)); g.rect(25, 36, 20, 3, (x, y) => tone('#7d231a', 3 - y * 2)); g.rect(35, 30, 6, 5, (x, y) => tone('#e8c14e', 2 - y)); g.rect(37, 31, 2, 3, () => tone('#7d231a', 0));
		for (let x = 0; x < 24; x++) { const y = 40 + Math.round(x * .09); for (let j = 0; j < 8; j++) g.set(26 + x, y + j, tone('#efe3c6', (j == 0 ? 2 : j == 7 ? -5 : (j == 3 && x % 5 > 1) ? -2 : 0) + (x > 19 ? -3 : 0))); }
		// The knot at the side, two ends hanging down.
		g.rect(49, 41, 5, 5, (x, y) => tone('#efe3c6', 1 - x - y)); limb(g, 53, 46, 57, 54, 3, '#e2d5b6'); limb(g, 51, 46, 52, 56, 3, '#cfc1a0');
		// One eye peeks out below it. Nobody saw that.
		g.rect(31, 47, 5, 3, (x, y) => y == 0 ? tone('#8a5a44', 0) : x == 2 || x == 3 ? hex('#2c4a24') : hex('#fffdf2'));
		g.rect(35, 51, 8, 1, () => tone('#7c3a30', 0)); g.set(43, 50, tone('#7c3a30', 0)); g.rect(37, 48, 3, 2, (x, y) => tone(SKIN, y ? -4 : 2));
	});


	// ==== the blindfold ====
	// Coarse dark linen that repeats in both directions, with soft folds running down.
	const linen = (x, y) => { const p = Math.PI * 2 / 128, fold = 2.6 * Math.sin(x * p * 3 + .9 * Math.sin(y * p)) + 1.4 * Math.sin(x * p * 7 + 1.7 * Math.sin(y * p * 2 + 1)), up = (x >> 1) + (y >> 1) & 1; return tone('#2b2430', fold * .8 + (up ? (y & 1 ? -1.6 : 1) : (x & 1 ? -1.6 : .4)) + (rnd() < .06 ? pick([-2, 2]) : 0)); };
	texture('gui/games', 'cloth', 128, 128, g => { g.rect(0, 0, 128, 128, linen); for (let i = 0; i < 26; i++) { const x = rnd() * 128 | 0, y = rnd() * 128 | 0, l = 3 + rnd() * 6 | 0; for (let j = 0; j < l; j++) { const X = (x + j) % 128; g.set(X, y, tone(g.get(X, y), 3)); } } });
	texture('gui/games', 'cloth_hem', 128, 24, g => {
		g.rect(0, 0, 128, 16, linen);
		// Turned over and sewn twice, then short threads.
		g.rect(0, 5, 128, 1, x => tone(g.get(x, 5), 5)); g.rect(0, 4, 128, 1, x => tone(g.get(x, 4), -6)); g.rect(0, 15, 128, 1, x => tone(g.get(x, 15), -8));
		for (const y of [7, 12]) for (let x = 0; x < 128; x++) if (x % 5 < 3) { g.set(x, y, tone('#c9b48c', x % 5 == 0 ? 2 : -2)); g.set(x, y + 1, tone(g.get(x, y + 1), -5)); }
		for (let x = 0; x < 128; x += 2) { const l = 3 + rnd() * 5 | 0; for (let j = 0; j < l; j++) g.set(x + (j > 3 && rnd() < .3 ? 1 : 0), 16 + j, tone('#2b2430', 2 - j)); }
	});

	// ==== the clipboard ====
	texture('gui/games', 'clip', 72, 28, g => {
		const steel = '#a9adb0';
		// The plate that holds the paper, rounded, light from above, with a row of rivets.
		g.rect(4, 12, 64, 13, (x, y) => (x < 1 || x > 62) && (y < 1 || y > 11) ? 0 : tone(steel, 5 - y * .75 + (x == 0 ? 2 : x == 63 ? -4 : 0) + (y == 12 ? -4 : 0)));
		g.rect(6, 22, 60, 1, () => tone(steel, -5)); g.rect(6, 23, 60, 1, () => tone(steel, 2));
		// The arch with the hole to hang it up.
		for (let y = 0; y < 14; y++) for (let x = 0; x < 34; x++) { const X = x - 16.5, Y = y - 13, r = Math.hypot(X * .82, Y); if (r > 13.6) continue; const hole = Math.hypot(X, y - 6); if (hole < 3) continue; g.set(19 + x, y, tone(BRASS, hole < 4.2 ? (X + y - 6 < 0 ? -4 : 3) : r > 12.4 ? (X < 4 ? 4 : -2) : 2 - y * .4 + Math.sin(x * .5))); }
		g.rect(15, 13, 42, 3, (x, y) => tone(BRASS, [3, 0, -4][y] + (x % 6 == 0 ? -2 : 0)));
		for (const x of [9, 60]) g.rect(x, 16, 3, 3, (i, j) => tone(BRASS, 4 - (i + j) * 2)); for (const x of [22, 47]) g.rect(x, 18, 3, 3, (i, j) => tone(BRASS, 4 - (i + j) * 2));
		g.outline(hex('#2a1c10'));
	});
	texture('gui/games', 'stamp', 28, 28, g => {
		// Pressed on by hand: some of the ink is missing.
		const ink = (x, y, s = 0) => { if (rnd() > .1) g.set(x, y, tone('#4f7a35', s).slice(0, 3).concat(rnd() < .2 ? 150 : 225)); };
		for (let y = 0; y < 28; y++) for (let x = 0; x < 28; x++) { const r = Math.hypot(x - 13.5, y - 13.5); if (r < 13.4 && r > 11.6 || r < 10.4 && r > 9.5) ink(x, y); else if (r <= 11.6 && r >= 10.4) { const a = Math.atan2(y - 13.5, x - 13.5) * 12 / Math.PI; if (Math.floor(a * 1.5) % 3 == 0) ink(x, y, -1); } }
		const thick = (x, y) => { for (let j = -2; j <= 1; j++) for (let i = 0; i < 2; i++) if (rnd() > .04) g.set(x + i, y + j, tone('#4f7a35', j == -2 ? 2 : j == 1 ? -3 : 0).slice(0, 3).concat(235)); };
		for (let i = 0; i < 5; i++) thick(7 + i, 14 + i); for (let i = 0; i < 9; i++) thick(11 + i, 18 - i);
	});
	texture('item', 'games_list', 16, 16, g => {
		g.rect(2, 2, 12, 14, (x, y) => tone('#8a5c34', (x == 0 ? 2 : x == 11 ? -4 : 0) + (y == 13 ? -4 : y == 0 ? 2 : 0) + (y % 3 == 0 ? -1 : 0)));
		g.rect(3, 4, 10, 11, (x, y) => tone(CREAM, (y == 0 ? 2 : y == 10 ? -3 : 0) + (x == 9 ? -2 : 0)));
		g.rect(5, 1, 6, 3, (x, y) => tone('#a9adb0', 3 - y * 3 + (x == 5 ? -2 : 0))); g.rect(7, 0, 2, 2, (x, y) => tone(BRASS, 3 - x * 3 - y)); g.set(7, 1, 0);
		[6, 9, 12].forEach((y, i) => { g.rect(8, y, 4 - i % 2, 1, () => tone('#6e5334', 0)); if (i < 2) { g.set(4, y, tone('#4f7a35', 0)); g.set(5, y + 1, tone('#4f7a35', -1)); g.set(6, y, tone('#4f7a35', 1)); g.set(7, y - 1, tone('#4f7a35', 2)); } else { g.rect(4, y - 1, 3, 3, (x, y) => x == 1 && y == 1 ? tone(CREAM, 2) : tone('#6e5334', 1)); } });
	});
	k.item('games_list', 'Race List');
	texture('item', 'games_bingo_card', 16, 16, g => {
		// The same clipboard with squares on it, one line of them ticked in green.
		g.rect(1, 2, 15, 14, (x, y) => tone('#8a5c34', (x == 0 ? 2 : x == 14 ? -4 : 0) + (y == 13 ? -4 : y == 0 ? 2 : 0) + (y % 3 == 0 ? -1 : 0)));
		g.rect(2, 4, 13, 11, (x, y) => tone(CREAM, (y == 0 ? 2 : y == 10 ? -3 : 0) + (x == 12 ? -2 : 0)));
		for (let r = 0; r < 3; r++) for (let c = 0; c < 4; c++) { const won = c == r || r == 2 && c == 3; g.rect(3 + c * 3, 5 + r * 3, 2, 2, (x, y) => tone(won ? '#4f9a35' : r == 0 && c == 2 ? RED : r == 1 && c == 3 ? BLUE : r == 2 && c == 0 ? RED : '#b9a47c', 1 - x - y)); }
		g.rect(5, 1, 6, 3, (x, y) => tone('#a9adb0', 3 - y * 3 + (x == 5 ? -2 : 0))); g.rect(7, 0, 2, 2, (x, y) => tone(BRASS, 3 - x * 3 - y)); g.set(7, 1, 0);
	});
	k.item('games_bingo_card', 'Bingo Card');

	// ==== badges for the phone, 32 x 32: real things, light from the upper left ====
	const badge = (name, title, draw) => { texture('item', name, 32, 32, g => { draw(g); g.outline(hex('#1d120b')); }); k.item(name, title); };
	badge('games_manhunt', 'Manhunt', g => {
		// A compass with its lid open.
		g.disc(17, 9, 8.4, (x, y) => { const r = Math.hypot(x, y); return r > 7.2 ? tone(BRASS, x + y < 0 ? 3 : -5) : tone(BRASS, -3 - Math.round((x + y) / 4) + (r > 6 ? -2 : 0)); });
		for (let i = 0; i < 4; i++) for (let t = 1; t < 6; t++) { const [a, b] = [[1, 0], [0, 1], [-1, 0], [0, -1]][i]; g.set(17 + a * t, 9 + b * t, tone(BRASS, t < 3 ? 4 : 1)); if (t < 3) g.set(17 + a * t + b, 9 + b * t + a, tone(BRASS, -5)); }
		g.rect(13, 16, 8, 3, (x, y) => tone('#86662a', 2 - y * 2 + (x % 2 ? -2 : 0)));
		g.disc(15.5, 20.5, 10.4, (x, y) => { const r = Math.hypot(x, y); return r > 9.2 ? tone(BRASS, x + y < -3 ? 5 : x + y > 4 ? -6 : -1) : r > 7.6 ? tone(BRASS, x + y < 0 ? -3 : 3) : r > 6.8 ? tone('#5b4420', -2) : tone(CREAM, Math.round(2 - r / 4 - (x + y) / 9)); });
		[[15, 14], [16, 14], [15, 27], [16, 27], [9, 20], [9, 21], [22, 20], [22, 21]].forEach(([x, y]) => g.set(x, y, tone('#5b4420', 0)));
		for (let t = 0; t <= 6; t += .2) for (let w = -1.6 * (1 - t / 6.2); w <= 1.6 * (1 - t / 6.2); w += .4) { g.set(Math.round(15.5 + t * .72 - w * .7), Math.round(20.5 - t * .7 - w * .7), tone('#d83c2a', w < 0 ? 3 : -2)); g.set(Math.round(15.5 - t * .72 - w * .7), Math.round(20.5 + t * .7 - w * .7), tone('#4c5a66', w < 0 ? 3 : -2)); }
		g.rect(15, 20, 2, 2, (x, y) => tone(BRASS, 5 - (x + y) * 4)); [[10, 16], [11, 15], [10, 17]].forEach(([x, y]) => g.set(x, y, hex('#fffef4')));
	});
	badge('games_race', 'Item race', g => {
		// The clipboard, and a brass stopwatch in front of it.
		g.rect(3, 4, 20, 26, (x, y) => tone('#8a5c34', (x == 0 ? 3 : x == 19 ? -5 : 0) + (y == 0 ? 3 : y == 25 ? -5 : 0) + ((y * 7 + (x >> 2)) % 5 == 0 ? -2 : 0)));
		g.rect(5, 7, 16, 21, (x, y) => tone(CREAM, (y == 0 ? 3 : y == 20 ? -4 : 0) + (x == 15 ? -3 : 0)));
		g.rect(8, 3, 10, 5, (x, y) => tone('#a9adb0', 4 - y * 2 - (x == 9 ? 3 : 0))); g.rect(11, 1, 4, 3, (x, y) => (x == 1 || x == 2) && y == 1 ? 0 : tone(BRASS, 3 - x - y));
		[[11, 0], [15, 1], [19, 0], [23, 2]].forEach(([y, n]) => { g.rect(11, y, 8 - n, 1, () => tone('#6e5334', 0)); g.rect(11, y + 1, 5 - n, 1, () => tone('#6e5334', 3)); if (y < 20) { [[6, 0], [7, 1], [8, 0], [9, -1]].forEach(([x, d]) => { g.set(x, y + d, tone('#4f7a35', 2)); g.set(x, y + d + 1, tone('#4f7a35', -1)); }); } else g.rect(6, y - 1, 3, 3, (x, y) => x == 1 && y == 1 ? 0 : tone('#6e5334', 0)); });
		g.rect(21, 13, 4, 3, (x, y) => tone(BRASS, 3 - x * 2)); g.rect(20, 12, 6, 2, (x, y) => tone(BRASS, 4 - x - y * 2)); g.set(28, 16, tone(BRASS, 1)); g.set(29, 17, tone(BRASS, -2)); g.set(29, 16, tone(BRASS, 3));
		g.disc(22.5, 22.5, 8, (x, y) => { const r = Math.hypot(x, y); return r > 6.8 ? tone(BRASS, x + y < -2 ? 5 : x + y > 3 ? -5 : 0) : r > 6 ? tone('#5b4420', -1) : tone('#fbf4e0', Math.round(1 - r / 4)); });
		[[22, 17], [28, 22], [22, 28], [17, 22]].forEach(([x, y]) => g.set(x, y, tone('#5b4420', 0))); for (let t = 0; t < 5; t++) g.set(23 + Math.round(t * .8), 22 - t, tone('#d83c2a', t < 3 ? 0 : 3)); g.rect(22, 22, 2, 2, (x, y) => tone(BRASS, 2 - x * 3 - y * 3));
	});
	badge('games_bingo', 'Bingo', g => {
		// A card with five by five squares; the line from corner to corner is full, and a brass star lies on its end.
		g.rect(3, 3, 26, 27, (x, y) => tone('#8a5c34', (x == 0 ? 3 : x == 25 ? -5 : 0) + (y == 0 ? 3 : y == 26 ? -5 : 0) + ((y * 7 + (x >> 2)) % 5 == 0 ? -2 : 0)));
		g.rect(4, 5, 24, 24, (x, y) => tone(CREAM, (y == 0 ? 3 : y == 23 ? -4 : 0) + (x == 23 ? -3 : 0)));
		const others = { '0,2': RED, '1,3': BLUE, '2,0': BLUE, '3,1': RED, '4,2': BLUE, '0,4': RED, '3,4': '#dba31f', '4,0': '#dba31f' };
		for (let r = 0; r < 5; r++) for (let c = 0; c < 5; c++) { const won = r == c, col = won ? '#4f9a35' : others[r + ',' + c]; g.rect(5 + c * 4 + (c > 1 ? 1 : 0) + (c > 3 ? 1 : 0), 6 + r * 4 + (r > 1 ? 1 : 0) + (r > 3 ? 1 : 0), 4 - (c == 1 || c == 3 ? 0 : 1), 4 - (r == 1 || r == 3 ? 0 : 1), (x, y) => tone(col || '#cdb98f', 3 - x - y + (won ? 1 : 0))); }
		g.rect(11, 2, 10, 4, (x, y) => tone('#a9adb0', 4 - y * 2 - (x == 9 ? 3 : 0))); g.rect(14, 0, 4, 3, (x, y) => (x == 1 || x == 2) && y == 1 ? 0 : tone(BRASS, 3 - x - y));
		const star = Array.from({ length: 10 }, (_, i) => { const r = i % 2 ? 3.4 : 8, a = i * Math.PI / 5; return [23.5 + r * Math.sin(a), 23.5 - r * Math.cos(a)]; });
		for (let y = 14; y < 32; y++) for (let x = 14; x < 32; x++) { let inside = false; for (let i = 0, j = 9; i < 10; j = i++) { const [a, b] = star[i], [c, d] = star[j]; if (b > y != d > y && x < (c - a) * (y - b) / (d - b) + a) inside = !inside; } if (inside) g.set(x, y, tone(BRASS, x + y < 43 ? 5 : x + y > 50 ? -5 : x < 24 ? 2 : -1)); }
	});
	badge('games_hide', 'Hide and seek', g => {
		// Eyes in a barrel.
		const w = y => 10 + 1.45 * Math.sin((y - 13) / 17 * Math.PI);
		g.rect(8, 7, 16, 8, () => hex('#150c09')); g.rect(10, 8, 12, 7, (x, y) => tone(SKIN, (y < 2 ? -7 : -3) - (x == 11 ? 3 : 0))); g.rect(10, 7, 12, 2, x => tone(HAIR, x % 3 ? 0 : 3));
		for (const x of [11, 17]) { g.rect(x, 10, 4, 3, () => hex('#fffdf2')); g.rect(x + 2, 10, 2, 3, () => hex('#2f5a26')); g.set(x + 2, 10, hex('#e9ffe0')); }
		for (let y = 13; y < 31; y++) for (let x = -12; x <= 12; x++) { const W = w(y); if (Math.abs(x + .5) > W) continue; const u = (x + .5) / W, st = Math.floor((Math.asin(clamp(u, -1, 1)) + 1.6) * 2.6), jt = Math.floor((Math.asin(clamp((x + 1.5) / W, -1, 1)) + 1.6) * 2.6) != st, hoop = [15, 16, 26, 27].includes(y); g.set(16 + x, y, hoop ? tone('#7f868c', Math.round(3 - Math.abs(u + .4) * 7) - (y % 2 ? 0 : 3) + (y == 15 || y == 26 ? 2 : 0)) : tone('#94653a', Math.round(3 - Math.abs(u + .4) * 7) + (jt ? -5 : (st * 5) % 3 - 1) + (y == 13 ? 4 : y == 30 ? -4 : 0))); }
		for (let x = -13; x <= 12; x++) { const y = 4 + Math.round(-x * .14); for (let j = 0; j < 3; j++) g.set(16 + x, y + j, tone('#a87444', [4, 0, -5][j] - (x % 6 == 0 ? 3 : 0))); }
		g.rect(14, 2, 4, 2, (x, y) => tone('#7f868c', 3 - y * 3 - x));
	});
	badge('games_waves', 'Monster waves', g => {
		// A zombie looks over a shield with a sword behind it.
		for (let t = 0; t < 26; t++) { const x = 30 - t, y = 1 + t; for (const [d, s] of [[-1, 4], [0, 1], [1, -4]]) g.set(x + d, y, t > 19 ? tone('#6b4427', s / 2) : t > 17 ? tone(BRASS, s) : tone('#b9c3ca', s)); } for (let i = -3; i <= 3; i++) { g.set(12 + i, 19 + i, tone(BRASS, 2 - i)); g.set(13 + i, 19 + i, tone(BRASS, -i)); }
		g.rect(4, 3, 16, 16, (x, y) => tone('#5e8f45', (x == 0 ? 3 : x == 15 ? -5 : 0) + (y == 0 ? 3 : y == 15 ? -4 : 0) + ((x * 5 + y * 3) % 7 == 0 ? -2 : (x * 3 + y * 7) % 11 == 0 ? 2 : 0)));
		for (const x of [6, 14]) { g.rect(x, 9, 4, 3, (i, j) => hex(j ? '#16210f' : '#0d140a')); g.set(x + 1, 10, hex('#ff5a3c')); g.set(x + 2, 10, hex('#ffb08a')); } g.rect(10, 11, 4, 3, (x, y) => tone('#4a7336', y == 2 ? -4 : 0)); 
		// The shield: walnut boards, iron rim, brass boss.
		for (let y = 0; y < 17; y++) { const r = y < 9 ? 9 : 9 - Math.pow((y - 8) / 8.5, 1.7) * 9; for (let x = -9; x <= 9; x++) if (Math.abs(x) <= r) { const rim = Math.abs(x) > r - 1.4 || y == 0; g.set(12 + x, 15 + y, rim ? tone('#8b9298', x < 0 || y == 0 ? 3 : -4) : tone(x > -1 && x < 1 || y == 6 ? '#e8d9b0' : RED, (x < 0 ? 1 : -2) + (y == 1 ? 2 : 0) + ((x + 9) % 4 == 0 ? -2 : 0))); } }
		g.disc(12, 21, 3, (x, y) => tone(BRASS, x + y < -1 ? 5 : x + y > 1 ? -5 : 0)); 
	});
	badge('games_floors', 'Falling floor', g => {
		// Three floors above each other, seen from the corner; one tile of the highest falls.
		const tile = (cx, cy, r, c, side, deep) => {
			for (let x = -r; x <= r; x++) { const low = cy + Math.round((r - Math.abs(x)) / 2); for (let j = 1; j <= deep; j++) g.set(cx + x, low + j, tone(side, (x < 0 ? 0 : -5) - (j == deep ? 3 : 0))); }
			for (let x = -r; x <= r; x++) { const h = Math.round((r - Math.abs(x)) / 2); for (let y = -h; y <= h; y++) g.set(cx + x, cy + y, tone(c, y == -h ? 3 : y == h ? -3 : ((x * 5 + y * 11) % 7 == 0 ? -1 : 0) - (x + y * 2 > r * .4 ? 1 : 0))); }
		};
		const joints = (cx, cy, r, c) => { for (let i = -r / 2 + 1; i < r / 2; i++) { g.set(cx + Math.round(i), cy + Math.round(i / 2), tone(c, -5)); g.set(cx + Math.round(i), cy - Math.round(i / 2), tone(c, -5)); } };
		tile(16, 23, 14, '#76828a', '#3d454c', 2); joints(16, 23, 14, '#76828a');
		tile(16, 15, 13, '#93603a', '#4f2f1c', 2); joints(16, 15, 13, '#93603a');
		// The highest one without its right tile: through the gap one sees the floor below.
		const behind = []; for (let x = 16; x < 32; x++) for (let y = 0; y < 16; y++) behind.push([x, y, g.get(x, y)]);
		tile(14, 7, 13, '#ddd2ba', '#9c8a6c', 2); joints(14, 7, 13, '#ddd2ba');
		const gap = (x, y) => Math.abs(x - 21) + Math.abs(y - 7) * 2 <= 7 || x > 21 && y > 6; behind.forEach(([x, y, c]) => { if (gap(x, y)) g.set(x, y, c || 0); });
		for (let i = 0; i <= 3; i++) { g.set(14 + i * 2, 7 + i, tone('#9c8a6c', -2)); g.set(15 + i * 2, 7 + i, tone('#9c8a6c', -2)); }
		[[14, 3], [8, 7], [14, 11]].forEach(([x, y]) => { g.set(x, y, tone(BRASS, 1)); g.set(x + 1, y, tone(BRASS, -3)); });
		tile(25, 12, 5, '#ddd2ba', '#9c8a6c', 2); [[22, 12], [23, 12], [24, 11], [25, 11], [26, 12], [27, 13], [25, 13], [26, 10]].forEach(([x, y]) => g.set(x, y, hex('#2c2018'))); [[22, 7], [26, 6], [29, 8]].forEach(([x, y]) => g.set(x, y, tone('#ddd2ba', -1)));
	});
};
