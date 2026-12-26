// Contests: the stage plate, the showcase screen with everything a show paints on it, the golden cup, the golden microphone, and the app.
module.exports = k => {
	const { tone, hex, rnd, pick, WALNUT, WALNUT_DARK, BRASS, INK } = k, A = k.A, id = n => `${k.ID}:block/${n}`;
	const GOLD = '#d6a03a', WINE = '#8f1f2c', NIGHT = '#2a1524', PAPER = '#eadbb6', DARK = '#1a0e18';
	const DIRS = ['north', 'south', 'east', 'west', 'up', 'down'], TAU = Math.PI * 2;
	const faces = (t, uv, skip = []) => Object.fromEntries(DIRS.filter(f => !skip.includes(f)).map(f => [f, { texture: t, ...(uv && uv[f] ? { uv: uv[f] } : {}) }]));
	const box = (t, from, to, uv, skip) => ({ from, to, faces: faces(t, uv, skip) });
	const on = (n, w, h, draw) => k.texture('entity/contests', n, w, h, draw);
	/** Between two tones a pattern of dots instead of a hard edge, like in old games. */
	const BAYER = [0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5], dither = (s, x, y) => Math.floor(s + (BAYER[(y & 3) * 4 + (x & 3)] + .5) / 16);
	/** Points of a star with five tips; returns which half of a tip is hit, 0 = outside. */
	const star = (x, y, r, inner = .42) => {
		const a = Math.atan2(x, -y), part = TAU / 5, b = ((a % part) + part) % part, m = Math.min(b, part - b), d = Math.hypot(x, y);
		// The edge between a tip (0, r) and the notch beside it.
		const [nx, ny] = [Math.sin(part / 2) * r * inner, Math.cos(part / 2) * r * inner], [px, py] = [Math.sin(m) * d, Math.cos(m) * d];
		return px * (r - ny) + (py - r) * nx <= 0 ? (b < part / 2 ? 1 : 2) : 0;
	};
	/** How light a polished round thing is from left (0) to right (1). */
	const round = u => 1.2 + 5.5 * Math.exp(-(((u - .3) / .11) ** 2)) - 9 * Math.max(0, u - .52) - (u < .1 ? 4 * (1 - u / .1) : 0) + (u > .88 ? 26 * (u - .88) : 0);

	// ================ what a show paints ================
	on('white', 4, 4, g => g.rect(0, 0, 4, 4, '#ffffff'));

	// Behind everything: a wall covered with damask, darker towards the corners.
	const ORNAMENT = ['.....X', '....XX', '....XX', '.X..XX', 'XX...X', 'XXX..X', '.XXX.X', '..XXXX', 'XX.XXX', 'XXX.XX', '.XXXXX', '..XXXX', '....XX', '...XXX', '..XX.X', '.....X'];
	const damask = (x, y) => {
		const col = Math.floor(x / 24), v = y + (col & 1 ? 16 : 0), dx = Math.abs(x % 24 - 11.5), py = ((v % 32) + 32) % 32, line = 12 - 5.4 * Math.sin((py + .5) * Math.PI / 32) ** 2 * 2.05;
		const ox = Math.floor(5.5 - dx), oy = py - 8;
		return Math.abs(dx - line) < .7 ? .9 : oy >= 0 && oy < 16 && ox >= 0 && ORNAMENT[oy][ox] == 'X' ? 1.5 : 0;
	};
	on('backdrop', 144, 96, g => g.rect(0, 0, 144, 96, (x, y) => {
		const far = Math.hypot((x - 71.5) / 72, (y - 44) / 50);
		return tone(NIGHT, dither(3.6 - far * 3.6, x, y) + damask(x, y) + (rnd() < .05 ? -1 : 0));
	}));

	// The same hall with two spotlights that meet on the boards of the stage.
	on('spot', 144, 96, g => {
		const FLOOR = 57;
		g.rect(0, 0, 144, 96, (x, y) => {
			if (y < FLOOR) {
				let s = -.8 - y / 60 + damask(x, y) * .5;
				for (const [sx, tx] of [[18, 78], [125, 65]]) {
					const t = (y + 14) / (FLOOR + 14), mid = sx + (tx - sx) * t, half = 5 + 21 * t, d = Math.abs(x - mid) / half;
					if (d < 1) s += 3.1 * (1 - d * d * .75) * (1.1 - t * .35);
				}
				return tone(NIGHT, dither(s, x, y));
			}
			// Boards run away from the hall, so they get narrower towards the back.
			const depth = (y - FLOOR) / 39, u = (x - 71.5) / (.62 + depth * .8), board = Math.floor((u + 400) / 13), edge = ((u + 400) % 13) < 1.1 / (.62 + depth * .8), pool = Math.hypot((x - 71.5) / 50, (y - 70) / 16);
			return tone('#57301d', (y == FLOOR ? -5 : y == FLOOR + 1 ? 2 : 0) + (edge ? -4 : [0, 1, -1, 0, 1, 0, -1][board % 7]) + dither(pool < 1 ? 4.6 * (1 - pool * pool * .7) : -1 - Math.min(3, (pool - 1) * 2.4), x, y) + (rnd() < .08 ? -1 : 0));
		});
	});

	// Velvet with eight folds in 48 pixels; left and right fit together.
	const fold = x => { const a = x / 48 * TAU, v = Math.cos(a * 5 + .7 * Math.sin(a)) + .45 * Math.cos(a * 3 + 2) + .25 * Math.cos(a * 10 + 1); return v; };
	on('curtain', 48, 96, g => {
		g.rect(0, 0, 48, 96, (x, y) => {
			const bend = Math.sin(y / 96 * Math.PI) * 1.2, f = fold(x + bend), s = f * 2.6 + (f > 1.15 ? 1.6 : f < -1 ? -2.2 : 0) - (y < 26 ? (26 - y) * .1 : 0) - (y > 70 ? (y - 70) * .04 : 0);
			return tone(WINE, dither(s, x, y) + (rnd() < .06 ? -1 : 0));
		});
		// A golden hem with a fringe. It waves with the folds.
		for (let x = 0; x < 48; x++) {
			const f = fold(x), top = 86 + (f > .6 ? 1 : f < -.6 ? -1 : 0);
			for (let y = top; y < 96; y++) {
				const r = y - top, s = f * 1.8;
				g.set(x, y, r < 1 ? tone(GOLD, s + 3) : r < 3 ? tone(GOLD, s + ((x + r) % 4 < 2 ? 1 : -2)) : r < 4 ? tone(GOLD, s - 5) : tone('#b07f2a', s + (x % 2 ? 1 : -4) - (r - 4) * .5));
			}
		}
	});
	// One swag of the drapery above it, with a tassel where two meet.
	on('valance', 24, 16, g => {
		for (let x = 0; x < 24; x++) {
			const a = Math.PI * (x + .5) / 24, low = 5.5 + 7 * Math.sin(a) ** .8;
			for (let y = 0; y < 16; y++) {
				if (y > low + 1.6) continue;
				if (y > low - .4) { g.set(x, y, tone(y > low + .6 ? '#b07f2a' : GOLD, (y > low + .6 ? (x % 2 ? 1 : -4) : 3 - Math.abs(x - 8) * .25))); continue; }
				const t = y / low, s = 2.4 * Math.sin(t * 13 + .6) - 1 + 1.6 * Math.sin(a);
				g.set(x, y, tone('#a32433', dither(s, x, y)));
			}
		}
		g.rect(0, 0, 24, 3, (x, y) => tone(GOLD, y == 0 ? 4 : y == 1 ? (x % 4 < 2 ? 2 : -1) : -5));
		for (const x0 of [-2, 22]) for (let y = 2; y < 15; y++) for (let x = 0; x < 4; x++) {
			const px = x0 + x; if (px < 0 || px > 23) continue;
			const w = y < 4 ? 1 : y < 7 ? 2 : y == 7 ? 1 : 2; if (Math.abs(x - 1.5) > w) continue;
			g.set(px, y, tone(GOLD, (y == 7 ? -5 : y > 7 ? (x % 2 ? 2 : -3) - (y - 8) * .4 : [4, 2, -1, -4][x]) + (y == 4 ? 2 : 0)));
		}
	});

	// Things with a rim that keeps its size: draw(e, x, y, lit) with e = distance to the edge, lit = on the side of the light.
	const rimmed = (n, s, draw) => on(n, s, s, g => g.rect(0, 0, s, s, (x, y) => { const e = Math.min(x, y, s - 1 - x, s - 1 - y); return draw(e, x, y, Math.min(x, y) < Math.min(s - 1 - x, s - 1 - y), Math.min(x, s - 1 - x) + Math.min(y, s - 1 - y)); }));
	rimmed('plaque', 32, (e, x, y, lit, cut) => {
		if (cut < 3) return 0;
		if (cut == 3 || e == 0) return tone(GOLD, lit ? 5 : -5);
		if (cut == 4 || e == 1) return tone(GOLD, (lit ? 2 : -2) + ((x + y) % 7 == 0 ? 2 : 0));
		if (e == 2) return tone(GOLD, lit ? -4 : 3);
		if (e == 3) return tone('#120a0c', 0);
		// A nail in every corner of the wood.
		const nx = Math.min(x, 31 - x) - 5.5, ny = Math.min(y, 31 - y) - 5.5;
		if (Math.hypot(nx, ny) < 1.2) return tone(GOLD, (x < 16 ? nx : -nx) + (y < 16 ? ny : -ny) < 0 ? 5 : -3);
		return tone('#3a1c20', (y < 16 ? 1.5 : 0) - (e == 4 ? 2.5 : 0) - (y > 24 ? 1 : 0));
	});
	rimmed('ribbon', 32, (e, x, y) => {
		const d = Math.min(y, 31 - y), up = y < 16;
		if (d == 0) return tone(GOLD, up ? 5 : -4);
		if (d == 1) return tone(GOLD, up ? 1 : -1);
		if (d == 2) return tone(GOLD, up ? -5 : 2);
		if (d == 4) return tone('#a9782b', -3);
		return tone('#3d1220', d == 3 ? -3 : 2 - y / 14);
	});
	rimmed('card', 40, (e, x, y, lit, cut) => {
		if (cut < 3) return 0;
		if (e == 0 || cut == 3) return tone(GOLD, lit ? 3 : -5);
		if (e == 1 || cut == 4) return tone(GOLD, lit ? -1 : -7);
		if (e == 2) return tone(DARK, -1);
		return tone('#3b2233', (e == 3 ? lit ? 2.5 : -1.5 : 0) + 1.4 - y / 26);
	});
	rimmed('row_gold', 40, (e, x, y, lit, cut) => {
		if (cut < 3) return 0;
		if (e == 0 || cut == 3) return tone('#7a4f14', lit ? 1 : -2);
		if (e == 1 || cut == 4) return tone('#f3cf72', lit ? 4 : -6);
		if (e == 2) return tone('#e2b34c', lit ? 2 : -4);
		return tone('#e6b750', 2.4 - y / 9 + (e == 3 ? lit ? 1.5 : -1 : 0));
	});
	rimmed('paper', 40, (e, x, y, lit, cut) => {
		if (cut < 2) return 0;
		if (e == 0 || cut == 2) return tone('#a58a58', lit ? 1 : -3);
		if (e == 1) return tone(PAPER, lit ? 3 : -4);
		// The red line of a jury card.
		if (e == 4) return tone('#b4473a', lit ? 1 : -1);
		return tone(PAPER, 1.2 - y / 32);
	});
	on('disc', 32, 32, g => g.disc(15.5, 15.5, 15.6, (x, y) => {
		const d = Math.hypot(x, y), a = Math.atan2(y, x), side = -(x + y) / 22;
		if (d > 14.6) return tone('#6b430f', side * 2);
		if (d > 12.6) return tone('#e2ae45', side * 5 + (Math.floor((a + Math.PI) / TAU * 40) % 2 ? 1 : -2));
		if (d > 11.6) return tone('#b57f28', -side * 5 - 1);
		return tone('#eec266', dither(side * 3.4 + (Math.abs(x + y + 5) < 2.5 ? 1.6 : 0), x + 16, y + 16));
	}));
	on('rays', 256, 256, g => g.rect(0, 0, 256, 256, (x, y) => {
		const dx = x - 127.5, dy = y - 127.5, d = Math.hypot(dx, dy) / 128, a = ((Math.atan2(dy, dx) / TAU + 1) * 14) % 1, edge = Math.min(Math.abs(a), Math.abs(a - .5), Math.abs(a - 1)) * d * 128 * TAU / 14;
		const glow = Math.max(0, 1 - d * 1.25);
		// Bright and dark rays take turns; a thin line of light runs along the bright ones.
		const c = a < .5 ? tone('#b5732a', dither(7 * glow - 2.6 - d * 3 + (edge < 1.4 ? 2 : 0), x, y)) : tone('#5e2a24', dither(9 * glow - 1.4 - d * 3.4, x, y));
		return c;
	}));
	// The envelope, closed in one piece, and in parts for the moment it opens. The flap is 37 of 64 pixels deep.
	const FLAP = 37, vee = (x, deep) => deep * (1 - Math.abs(x - 47.5) / 48.5), sheet = (x, y) => Math.min(x, 95 - x) + Math.min(y, 63 - y) - 3, fibre = () => rnd() < .1 ? pick([-.8, .8]) : 0;
	const flapOut = (x, y) => { const d = vee(x, FLAP) - y; return d <= 0 ? 0 : d < 1.4 ? tone('#8a6a34', 0) : d < 3 ? tone(GOLD, 2) : d < 4.2 ? tone('#a8854a', 0) : tone(PAPER, 2.2 - y / 20 + fibre()); };
	const rimOf = (x, y) => Math.min(x, 95 - x, y, 63 - y) == 0 || sheet(x, y) == 0 ? tone('#6b4a1c', y < 32 ? 1 : -2) : 0;
	/** The two side folds and the lower one that meets them. */
	const folds = (x, y, shade) => { const seam = 64 - Math.min(x, 95 - x) * .69 - y, e = Math.min(x, 95 - x, y, 63 - y); return Math.abs(seam) < .75 ? tone(PAPER, -5) : seam < 0 && seam > -2 ? tone(PAPER, 2.5) : tone(PAPER, (seam > 0 ? -2.2 : -.4) + shade + fibre() - (e < 3 ? 1 : 0)); };
	/** Red silk with small golden stars: what the envelope is lined with. */
	const lining = (x, y, s) => { const a = ((x + (Math.floor(y / 8) & 1 ? 6 : 0)) % 12) - 5.5, c = (y % 8) - 3.5; return Math.abs(a) + Math.abs(c) < 1.6 ? tone(GOLD, s) : tone('#8a2230', s + (rnd() < .1 ? -1 : 0)); };
	/** Red wax with a star pressed into it. The wax has run a little. draw gets the place from the middle and the colour, or 'shadow'. */
	const wax = draw => { for (let y = -15; y <= 16; y++) for (let x = -15; x <= 15; x++) {
		const a = Math.atan2(y, x), r = 11.4 + 1.3 * Math.sin(a * 3 + 1) + .9 * Math.sin(a * 7), d = Math.hypot(x, y);
		if (d > r + 1.6 && Math.hypot(x - 1.5, y - 2.5) < r + .4) draw(x, y, 'shadow');
		if (d > r) continue;
		const s = star(x, y + .5, 7.4), light = -(x + y) / d || 0;
		draw(x, y, d > r - 1 ? tone('#6e1118', light) : d > 9 ? tone('#b3202a', light * 3) : d > 8 ? tone('#8f1720', -light * 3) : s ? tone('#cf3a3c', s == 1 ? 3 : -1) : tone('#a81c26', dither(-light * .8, x + 16, y + 16)));
	} };
	on('envelope', 96, 64, g => {
		g.rect(0, 0, 96, 64, (x, y) => {
			if (sheet(x, y) < 0) return 0;
			// The flap throws a shadow on the folds.
			const d = y - vee(x, FLAP); return rimOf(x, y) || flapOut(x, y) || folds(x, y, d < 5 ? -(5 - d) * .9 : 0);
		});
		wax((x, y, c) => { const px = Math.round(47.5 + x), py = 36 + y; g.set(px, py, c == 'shadow' ? tone(g.get(px, py), -4) : c); });
	});
	// Its back with the lining, and the folds in front of it: the card comes out between the two.
	on('pocket', 96, 64, g => g.rect(0, 0, 96, 64, (x, y) => sheet(x, y) < 0 ? 0 : rimOf(x, y) || lining(x, y, -2.5 - y * .08)));
	on('front', 96, 64, g => g.rect(0, 0, 96, 64, (x, y) => { const d = y - vee(x, 33); return sheet(x, y) < 0 || d < 0 ? 0 : rimOf(x, y) || (d < 1.2 ? tone(PAPER, 5) : d < 2.2 ? tone(PAPER, -3) : folds(x, y, 0)); }));
	on('flap_out', 96, 40, g => g.rect(0, 0, 96, 40, (x, y) => sheet(x, y) < 0 ? 0 : flapOut(x, y) && rimOf(x, y) || flapOut(x, y)));
	on('flap_in', 96, 40, g => g.rect(0, 0, 96, 40, (x, y) => { const d = vee(x, FLAP) - (39 - y); return d <= 0 ? 0 : d < 1.4 ? tone('#6b4a1c', 0) : d < 4 ? tone(PAPER, -1) : lining(x, y + 24, 1 - (39 - y) * .05); }));
	// Broken in two along a crooked line.
	on('seal', 24, 28, g => { wax((x, y, c) => { if (c == 'shadow') return; const crack = [0, 1, 0, -1, 0, 1, 1, 0][(y + 16) >> 2 & 7]; g.set(12 + x, 14 + y, Math.abs(x - crack) < 1 ? tone('#5a0d14', 0) : c); }); });
	// The card, with a star at the top and writing nobody can read yet.
	on('letter', 74, 78, g => {
		g.rect(0, 0, 74, 78, (x, y) => { const e = Math.min(x, y, 73 - x, 77 - y); return e == 0 ? tone('#8a6426', 0) : e == 1 ? tone('#fdf4da', x == 1 || y == 1 ? 1 : -4) : e == 4 ? tone(GOLD, x < 37 ? 2 : -2) : tone('#f7ecce', 1 - y / 40 + fibre()); });
		for (let y = -13; y <= 13; y++) for (let x = -13; x <= 13; x++) { const s = star(x, y, 12), o = star(x - 1, y - 1, 12); if (s || o) g.set(37 + x, 19 + y, s ? tone('#e2a632', (s == 1 ? -2 : 4) + (Math.hypot(x, y) < 3 ? 1 : 0)) : tone('#b9a06c', 0)); }
		for (const [y, w] of [[38, 48], [46, 34]]) for (let x = 0; x < w; x++) { const up = Math.round(1.6 * Math.sin(x * 1.25 + y) * (.5 + .5 * Math.sin(x * .7 + y)) + .6 * Math.sin(x * .3)); if ((x * 7 + y) % 90 > 9 && x % 13 != 6) { g.set(37 - (w >> 1) + x, y + up, tone('#4a2f1c', 1)); if (x % 3 == 0) g.set(37 - (w >> 1) + x, y + up - 1, tone('#6e4f34', 1)); } }
	});
	// Warm light, brightest in the middle. Its see-through pixels are drawn as such, so it needs a colour that is not quite full.
	on('glow', 64, 64, g => g.rect(0, 0, 64, 64, (x, y) => { const d = Math.hypot(x - 31.5, y - 31.5) / 32, s = dither(Math.max(0, 1 - d) * 8, x, y); return s <= 0 ? 0 : [...hex(s > 5 ? '#fff6da' : '#ffe09a').slice(0, 3), Math.min(240, s * 38)]; }));
	on('notes', 64, 16, g => {
		const note = (x0, c, draw) => { const at = k.canvas(16, 16, n => { draw(n, (x, y, s = 0) => n.set(x, y, tone(c, s))); n.outline(tone(DARK, -2)); }); for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) if (at(x, y)) g.set(x0 + x, y, at(x, y)); };
		const head = (p, x, y) => { for (const [a, b] of [[1, 0], [2, 0], [3, 0], [0, 1], [1, 1], [2, 1], [3, 1], [0, 2], [1, 2], [2, 2]]) p(x + a, y + b, b == 0 ? 3 : b == 2 ? -3 : a == 0 ? 2 : 0); };
		const stem = (p, x, y0, y1) => { for (let y = y0; y <= y1; y++) p(x, y, y == y0 ? 3 : 0); };
		note(0, '#f0b93a', (n, p) => { head(p, 4, 11); stem(p, 7, 2, 11); [[8, 3], [9, 4], [10, 5], [11, 6], [11, 7], [10, 8], [8, 4], [9, 5], [10, 6]].forEach(([x, y]) => p(x, y, y < 5 ? 2 : -1)); });
		note(16, '#e0705a', (n, p) => { head(p, 1, 11); head(p, 9, 10); stem(p, 4, 3, 11); stem(p, 12, 2, 10); for (let x = 4; x <= 12; x++) for (let y = 0; y < 2; y++) p(x, (x < 8 ? 3 : 2) + y, y ? -2 : 3); });
		note(32, '#86b6d9', (n, p) => { head(p, 5, 11); stem(p, 8, 1, 11); });
		note(48, '#9fd47a', (n, p) => { head(p, 1, 11); head(p, 9, 10); stem(p, 4, 2, 11); stem(p, 12, 1, 10); for (const r of [0, 4]) for (let x = 4; x <= 12; x++) for (let y = 0; y < 2; y++) p(x, (x < 8 ? 2 : 1) + r + y, y ? -2 : 3); });
	});
	// One block of the frame, 4 pixels for each pixel of a block: rows 0 to 9 the front from inside to outside, 10 to 12 the side of the picture, 13 to 15 the outer side.
	on('frame', 64, 16, g => g.rect(0, 0, 64, 16, (x, y) => {
		const wave = Math.sin(x / 64 * TAU * 2) * .6, dirt = rnd() < .06 ? -1 : 0, m = x % 16 - 7.5;
		if (y > 12) return tone(GOLD, [1, -2, -5][y - 13] + wave + dirt);
		if (y > 9) return tone(GOLD, [-6, -3, -1][y - 10] + wave);
		if (y < 2) { const bead = x % 4; return tone(GOLD, (y ? [-1, 2, -1, -6] : [2, 5, 2, -4])[bead] + wave); }
		if (y == 2) return tone(GOLD, -7);
		if (y == 9) return tone(GOLD, -5 + wave);
		if (y == 8) return tone(GOLD, 1 + wave);
		// Red lacquer in the middle with a brass ring where a lamp sits.
		const d = Math.hypot(m, y - 4.9);
		if (d < 3.7) return tone(d > 2.8 ? GOLD : '#2a0d10', d > 2.8 ? (m + y - 5 < 0 ? 4 : -4) : 0);
		if (y == 3) return tone('#5e1420', -3);
		return Math.abs(Math.abs(m) - 7.5) < 1 && y > 4 && y < 7 ? tone(GOLD, y == 5 ? 3 : -1) : tone('#7e1b29', (y == 7 ? 1 : 0) + dirt);
	}));
	on('rose', 16, 16, g => g.rect(0, 0, 16, 16, (x, y) => {
		const cx = x - 7.5, cy = y - 7.5, d = Math.hypot(cx, cy), e = Math.min(x, y, 15 - x, 15 - y), light = -(cx + cy) / Math.max(1, d);
		if (e == 0) return tone(GOLD, x == 0 || y == 0 ? 4 : -5);
		if (e == 1) return tone(GOLD, x == 1 || y == 1 ? -4 : 1);
		if (d < 1.9) return tone('#f2cf74', light * 2);
		const a = Math.atan2(cy, cx), leaf = Math.cos(a * 8 / 2) ** 2;
		if (d < 2.7 + 3.4 * leaf) return tone(GOLD, light * 2.4 + (leaf > .8 ? 2 : -2) + (d > 5 ? -1 : 0));
		return tone('#7a4a14', -1 + light);
	}));
	on('lamps', 16, 8, g => {
		const bulb = (x0, c, s) => g.disc(x0 + 3.5, 3.5, 3.9, (x, y) => { const d = Math.hypot(x, y), l = Math.hypot(x + 1.1, y + 1.1); return tone(c, l < 1.2 ? s : d > 3 ? -s * .6 : 1.5 - l * .6); });
		bulb(0, '#ffdf8c', 6); bulb(8, '#7d5a34', 5);
	});

	// ================ the stage plate ================
	// Like a star on the pavement in front of a theatre: dark stone chips, a brass star, a brass plate for the name.
	k.texture('block', 'contests_stage_top', 32, 32, g => {
		g.rect(0, 0, 32, 32, () => { const r = rnd(); return r < .09 ? tone('#8a6f63', pick([0, 2, -1])) : r < .16 ? tone('#5b3f45', 1) : tone('#38262e', pick([-1, 0, 0, 1])); });
		const cx = 15.5, cy = 11.7;
		for (let y = 0; y < 32; y++) for (let x = 0; x < 32; x++) {
			const outer = star(x - cx, y - cy, 11.6), inner = star(x - cx, y - cy, 8.4);
			// Every tip has a light and a dark half, as if it were raised.
			if (inner) g.set(x, y, tone('#b63a3f', (inner == 1 ? -3 : 2) + (rnd() < .15 ? -1 : 0)));
			else if (outer) g.set(x, y, tone(GOLD, (outer == 1 ? -2 : 4) + (rnd() < .1 ? -1 : 0)));
			else if (star(x - cx - 1, y - cy - 1, 11.6)) g.set(x, y, tone('#1d1218', 0));
		}
		// A small microphone and a mask would be too small here; a round brass medal in the middle is not.
		g.disc(cx, cy + .3, 2.6, (x, y) => tone(GOLD, Math.hypot(x, y) > 1.7 ? x + y < 0 ? 5 : -5 : x + y < 0 ? 1 : 3));
	});
	k.texture('block', 'contests_stage_wood', 32, 32, g => { k.veneer(g, WALNUT); for (let i = 0; i < 32; i++) { g.set(i, 0, tone(WALNUT, 4)); g.set(i, 31, tone(WALNUT, -4)); } });
	// 27 by 6 pixels of brushed brass for the name in the upper left corner, plain brass below.
	k.texture('block', 'contests_brass', 32, 32, g => {
		k.metal(g, '#cfa04a');
		g.rect(0, 0, 32, 12, (x, y) => { const e = Math.min(x, 31 - x, y, 11 - y); return e == 0 ? tone('#d8ac52', x == 0 || y == 0 ? 5 : -5) : e == 1 ? tone('#d8ac52', x == 1 || y == 1 ? -4 : 3) : tone('#dcb35c', 1.5 * Math.sin((x - y * 1.3) * .3) + (rnd() < .25 ? pick([-1, 1]) * .8 : 0)); });
	});
	const wood = { up: [0, 0, 16, 1], down: [0, 0, 16, 16], north: [0, 3, 16, 4], south: [0, 3, 16, 4], east: [0, 3, 16, 4], west: [0, 3, 16, 4] }, brass = { up: [2, 9, 3, 10], down: [2, 9, 3, 10], north: [2, 9, 3, 10], south: [2, 9, 3, 10], east: [2, 9, 3, 10], west: [2, 9, 3, 10] };
	const show = (rotation, translation, s) => ({ rotation, translation, scale: [s, s, s] });
	// It looks north, so the reader stands in the north and the picture is upside down for us.
	const stage = {
		parent: 'minecraft:block/block', ambientocclusion: false, textures: { top: id('contests_stage_top'), wood: id('contests_stage_wood'), brass: id('contests_brass'), particle: id('contests_stage_wood') },
		elements: [
			{ from: [0, 0, 0], to: [16, .6, 16], faces: { ...faces('#wood', { down: [0, 0, 16, 16], north: [0, 3, 16, 3.6], south: [0, 3, 16, 3.6], east: [0, 3, 16, 3.6], west: [0, 3, 16, 3.6] }, ['up']), up: { texture: '#top', rotation: 180 } } },
			{ from: [0, .6, 0], to: [16, 1, .8], faces: { ...faces('#wood', wood, ['down']), up: { texture: '#wood', uv: [0, 0, 16, .8] } } }, { from: [0, .6, 15.2], to: [16, 1, 16], faces: { ...faces('#wood', wood, ['down']), up: { texture: '#wood', uv: [0, 4, 16, 4.8] } } },
			{ from: [0, .6, .8], to: [.8, 1, 15.2], faces: { ...faces('#wood', wood, ['down', 'north', 'south']), up: { texture: '#wood', uv: [0, 0, 14.4, .8], rotation: 90 } } }, { from: [15.2, .6, .8], to: [16, 1, 15.2], faces: { ...faces('#wood', wood, ['down', 'north', 'south']), up: { texture: '#wood', uv: [0, 4, 14.4, 4.8], rotation: 90 } } },
			// The plate with the name (PlateRenderer writes on it), and a nail in each corner of the floor.
			{ from: [2, .6, 1], to: [14, .95, 3], faces: { ...faces('#brass', brass, ['down']), up: { texture: '#brass', uv: [0, 0, 16, 6], rotation: 180 } } },
			...[[1.1, 14.1], [14.1, 14.1]].map(([x, z]) => ({ from: [x, .6, z], to: [x + .8, .85, z + .8], faces: faces('#brass', brass, ['down']) })),
		],
		display: { gui: show([52, 180, 0], [0, 1, 0], .86), ground: show([0, 0, 0], [0, 3, 0], .35), fixed: show([-90, 0, 0], [0, 0, -7], .9), firstperson_righthand: show([20, 200, 0], [0, 4, 0], .5), firstperson_lefthand: show([20, 160, 0], [0, 4, 0], .5), thirdperson_righthand: show([75, 180, 0], [0, 3, 3], .45), thirdperson_lefthand: show([75, 180, 0], [0, 3, 3], .45), on_shelf: show([90, 180, 0], [0, 0, 0], .9) },
	};
	k.block('contests_stage', 'Stage Plate', { model: stage, states: 'facing', recipe: { pattern: ['CGC', 'SSS'], key: { C: 'minecraft:copper_ingot', G: 'minecraft:gold_ingot', S: '#minecraft:wooden_slabs' } } });

	// ================ the screen ================
	k.texture('block', 'contests_screen', 32, 32, g => g.rect(0, 0, 32, 32, (x, y) => {
		// Dark glass; a very faint seam where two panels meet, and light that falls across every panel.
		const e = Math.min(x, y, 31 - x, 31 - y), d = x + y;
		return tone('#17131a', (e == 0 ? -1.4 : 0) + (d > 20 && d < 27 ? 1.6 : d > 29 && d < 32 ? 1 : 0) + (31 - y) / 26 + (rnd() < .08 ? .7 : 0));
	}));
	k.texture('block', 'contests_screen_back', 32, 32, g => {
		k.boards(g, WALNUT_DARK);
		const bar = (x, y, w, h) => g.rect(x, y, w, h, (i, j) => tone(WALNUT, (i == 0 || j == 0 ? 3 : i == w - 1 || j == h - 1 ? -4 : 0) + (rnd() < .2 ? -1 : 0)));
		bar(0, 0, 32, 4); bar(0, 28, 32, 4); bar(0, 4, 4, 24); bar(28, 4, 4, 24);
		// Slots where the warmth of the lamps gets out, and a cable to the next panel.
		for (let i = 0; i < 4; i++) g.rect(9, 9 + i * 3, 14, 2, (x, y) => tone('#1b0f0a', y ? 2 : -1));
		for (let x = 0; x < 32; x++) { const y = 23 + Math.round(1.4 * Math.sin(x / 32 * TAU)); g.set(x, y, tone('#2b2b30', 3)); g.set(x, y + 1, tone('#2b2b30', -2)); }
		for (const [x, y] of [[1, 1], [29, 1], [1, 29], [29, 29]]) g.rect(x, y, 2, 2, (i, j) => tone(BRASS, i + j == 0 ? 4 : i + j == 2 ? -4 : 0));
	});
	k.texture('block', 'contests_screen_side', 32, 32, g => { k.veneer(g, WALNUT); });
	const panel = [
		{ from: [0, 0, 12.6], to: [16, 16, 16], faces: { south: { texture: '#back' }, ...faces('#side', null, ['south', 'north']) } },
		{ from: [0, 0, 12], to: [16, 16, 12.6], faces: { north: { texture: '#glass' }, ...faces('#side', null, ['south', 'north']) } },
	], tex = { glass: id('contests_screen'), back: id('contests_screen_back'), side: id('contests_screen_side'), particle: id('contests_screen_back') };
	// In the pocket the golden frame belongs to it, that is how it looks on the wall.
	k.texture('block', 'contests_screen_frame', 64, 64, g => {
		g.rect(0, 0, 64, 64, (x, y) => tone(GOLD, 1.5 * Math.sin((x + y) * .2) - 1));
		g.rect(0, 0, 64, 64, (x, y) => {
			const e = Math.min(x, y, 63 - x, 63 - y); if (e > 9) return g.get(x, y);
			const lit = Math.min(x, y) < Math.min(63 - x, 63 - y), along = x == e || x == 63 - e ? y : x;
			return tone(e > 2 && e < 7 ? '#7e1b29' : GOLD, [lit ? 5 : -3, lit ? 2 : -5, -6, -3, 0, 1, 1, lit ? 3 : -1, along % 4 == 1 ? 5 : along % 4 == 3 ? -4 : 1, -6][e]);
		});
		// The lamps, all on.
		for (let i = 5; i < 60; i += 9) for (const [x, y] of [[i, 4.5], [i, 58.5], [4.5, i], [58.5, i]]) { g.disc(x, y, 3, tone('#4a1018', 0)); g.disc(x, y, 2.3, (a, b) => tone('#ffe08e', a + b < 0 ? 5 : -2)); }
	});
	const rim = [[[0, 0], [16, 2.5]], [[0, 13.5], [16, 16]], [[0, 2.5], [2.5, 13.5]], [[13.5, 2.5], [16, 13.5]]].map(([[a, b], [c, d]]) => ({ from: [a, b, 10], to: [c, d, 12], faces: { ...faces('#frame', { up: [4, 4, 12, 4.5], down: [4, 5, 12, 5.5], east: [4, 6, 4.5, 12], west: [4, 6, 4.5, 12] }, ['south', 'north']), north: { texture: '#frame' } } }));
	k.put(A + 'models/item/contests_screen.json', { parent: 'minecraft:block/block', textures: { ...tex, frame: id('contests_screen_frame') }, elements: [...panel, ...rim],
		display: { gui: show([26, 152, 0], [1.2, .6, 0], .72), ground: show([0, 0, 0], [0, 3, 0], .3), fixed: show([0, 0, 0], [0, 0, 0], .7), firstperson_righthand: show([0, 200, 0], [0, 2, 0], .42), firstperson_lefthand: show([0, 160, 0], [0, 2, 0], .42), thirdperson_righthand: show([75, 200, 0], [0, 2.5, 0], .4), thirdperson_lefthand: show([75, 160, 0], [0, 2.5, 0], .4) } });
	k.block('contests_screen', 'Showcase Screen', { model: { parent: 'minecraft:block/block', ambientocclusion: false, textures: tex, elements: panel }, states: 'facing', item: k.itemModel('item/contests_screen'),
		recipe: { pattern: ['GGG', 'DRD', 'SSS'], key: { G: 'minecraft:glass_pane', D: 'minecraft:glowstone_dust', R: 'minecraft:redstone', S: '#minecraft:wooden_slabs' }, count: 6 } });

	// ================ the trophies ================
	// One picture for all golden parts, 64 x 64.
	k.texture('block', 'contests_gold', 64, 64, g => {
		const G = (s, x, y) => tone(GOLD, dither(s, x, y));
		g.rect(0, 0, 64, 64, (x, y) => tone(GOLD, -2));
		// 0,0 the bowl with a star, 24,0 the bowl without it.
		for (const [x0, stars] of [[0, true], [24, false]]) g.rect(x0, 0, 24, 24, (x, y) => {
			const s = round((x + .5) / 24) - (y > 17 ? (y - 17) * .5 : 0), st = stars && star(x - 11.5, y - 11.8, 6.6);
			if (y == 3 || y == 20) return tone(GOLD, s - 4); if (y == 4 || y == 21) return tone(GOLD, s + 2);
			if (st) return tone('#f6d98a', (st == 1 ? -5 : 1) + s * .2);
			if (stars && star(x - 12.5, y - 12.8, 6.6)) return tone(GOLD, s - 5);
			return G(s, x, y);
		});
		// 48,0 the inside of the bowl.
		g.rect(48, 0, 16, 16, (x, y) => tone('#8a5a16', Math.hypot(x - 7.5, y - 7.5) > 5 ? 1 : -3 - (x + y < 13 ? 2 : 0)));
		// 0,24 stems and rings, 16,24 what one sees from above.
		g.rect(0, 24, 16, 16, (x, y) => tone(GOLD, dither(round((x + .5) / 16) + (y == 0 ? 2 : y == 15 ? -3 : 0), x, y)));
		g.rect(16, 24, 16, 16, (x, y) => { const cx = x - 7.5, cy = y - 7.5, d = Math.hypot(cx, cy); return tone(GOLD, dither(3 - (cx + cy) * .28 + (d > 6 ? 1.5 : 0), x, y)); });
		// 32,24 a band with pearls.
		g.rect(32, 24, 32, 8, (x, y) => tone(GOLD, round((x + .5) / 32) + (y == 0 ? 3 : y == 7 ? -4 : y == 1 || y == 6 ? -3 : [0, 3, 0, -5][x % 4] + (y < 4 ? 1 : -1))));
		// 0,40 the ribs of the microphone, 24,40 the wire behind them, 40,40 its badge, 40,52 its sides.
		g.rect(0, 40, 24, 24, (x, y) => tone(GOLD, dither(round((x + .5) / 24) * .8 + 1, x, y) + (y == 0 ? 2 : 0)));
		g.rect(24, 40, 16, 24, (x, y) => tone('#3b2a14', (x + y) % 2 ? 2 : -3));
		g.rect(40, 52, 24, 12, (x, y) => { const c = x % 6; return x > 2 && x < 21 && y > 0 && y < 11 && (c == 2 || c == 3) ? tone('#3b2a14', c == 2 ? -3 : 0) : tone(GOLD, dither(round((x + .5) / 24) * .7 + (c == 4 ? 2 : c == 1 ? -2 : 0), x, y)); });
		g.rect(40, 40, 24, 12, (x, y) => { const e = Math.min(x, 23 - x, y, 11 - y); return e == 0 ? tone(GOLD, x == 0 || y == 0 ? 5 : -5) : e == 1 ? tone(GOLD, x == 1 || y == 1 ? -4 : 2) : '....XX....|....XX....|XXXXXXXXXX|..XXXXXX..|..XXXXXX..|..XX..XX..|.XX....XX.'.split('|')[y - 2]?.[x - 7] == 'X' ? tone('#f8e2a0', x < 12 ? 3 : -2) : tone('#a8303a', 1.5 - y / 4 + (x < 8 ? 1 : 0)); });
	});
	k.texture('block', 'contests_plinth', 32, 32, g => {
		const W = '#5f3820';
		for (let y = 0; y < 32; y++) k.grain(g, W, y, 32, [1, 0, -1, 0, 1, -1, 0, 0][y % 8]);
		// Polished: light lies on the upper part of every board.
		for (let x = 0; x < 32; x++) { for (const y of [0, 8, 16, 24]) g.set(x, y, tone(W, 5)); for (const y of [7, 15, 23, 31]) g.set(x, y, tone(W, -5)); }
	});
	const O = 8, r2 = n => Math.round(n * 100) / 100;
	/** A round part out of three boxes, each side with its piece of one bent surface. at = [x, y, w, h] in the picture, in pixels. */
	const turned = (y0, y1, r, at, { front = at, top = [16, 24, 16, 16], z = O, flat = 1 } = {}) => {
		const uv = ([x, y, w, h], a, b) => [r2((x + a * w) / 4), r2(y / 4), r2((x + b * w) / 4), r2((y + h) / 4)];
		return [[r, r * .42], [r * .42, r], [r * .76, r * .76]].map(([rx, rz]) => {
			const x0 = O - rx, x1 = O + rx, z0 = z - rz * flat, z1 = z + rz * flat, side = (t, half, full) => uv(t, .5 - half / full / 2, .5 + half / full / 2), plan = [r2((top[0] + top[2] * (.5 - rx / r / 2)) / 4), r2((top[1] + top[3] * (.5 - rz / r / 2)) / 4), r2((top[0] + top[2] * (.5 + rx / r / 2)) / 4), r2((top[1] + top[3] * (.5 + rz / r / 2)) / 4)];
			return { from: [x0, y0, z0].map(r2), to: [x1, y1, z1].map(r2), faces: Object.fromEntries(Object.entries({ north: side(front, rx, r), south: side(at, rx, r), east: side(at, rz, r), west: side(at, rz, r), up: plan, down: plan }).map(([f, u]) => [f, { texture: '#gold', uv: u }])) };
		});
	};
	const STEM = [0, 24, 16, 16], BAND = [32, 24, 32, 8], BOWL = [24, 0, 24, 24];
	const gold = (from, to, at = STEM, skip) => box('#gold', from, to, Object.fromEntries(DIRS.map(f => { const [x, y, w, h] = f == 'up' || f == 'down' ? [16, 24, 16, 16] : at; return [f, [x / 4, y / 4, (x + w) / 4, (y + h) / 4]]; })), skip);
	const slab = (y0, y1, r, v) => ({ from: [O - r, y0, O - r], to: [O + r, y1, O + r], faces: { ...faces('#wood', { ...Object.fromEntries(['north', 'south', 'east', 'west'].map(f => [f, [0, v, r2(r * 2), v + 4 * Math.min(1, y1 - y0)]])), up: [0, 1, r2(r * 2), 3], down: [0, 1, r2(r * 2), 3] }) } });
	const plinth = [
		slab(0, .5, 4.5, 0), slab(.5, 1, 4.25, 4), slab(1, 3.95, 4.1, 8), slab(3.95, 4.5, 4.45, 0),
		// The plate for the names; PlateRenderer writes on it.
		{ from: [4.45, 1.12, 3.7], to: [11.55, 3.85, 3.9], faces: faces('#brass', { ...brass, north: [0, 0, 16, 6] }, ['south']) },
	];
	const cup = [
		...turned(4.5, 5, 2.3, BAND), ...turned(5, 5.5, 1.6, STEM), ...turned(5.5, 7.5, .65, STEM), ...turned(6.2, 6.85, 1.15, STEM),
		...turned(7.5, 8.1, 1.35, STEM), ...turned(8.1, 8.9, 2.1, STEM), ...turned(8.9, 13.7, 2.75, BOWL, { front: [0, 0, 24, 24] }), ...turned(13.7, 14.3, 3.05, BAND, { top: [16, 24, 16, 16] }),
		...turned(14.3, 14.31, 2.45, STEM, { top: [48, 0, 16, 16] }).map(e => ({ ...e, faces: { up: e.faces.up } })),
		// Two handles, each like an ear.
		...[1, -1].flatMap(s => [[[2.6, 12.6], [4.2, 13.2]], [[3.9, 12.1], [4.6, 12.8]], [[4.35, 10.6], [4.95, 12.3]], [[3.7, 9.9], [4.6, 10.7]], [[2.6, 9.4], [3.9, 10.1]]].map(([[a, b], [c, d]]) => gold(...(s > 0 ? [[O + a, b, 7.6], [O + c, d, 8.4]] : [[O - c, b, 7.6], [O - a, d, 8.4]])))),
	];
	// The kind of microphone singers had seventy years ago.
	const mic = [
		...turned(4.5, 5, 2.2, BAND), ...turned(5, 5.45, 1.4, STEM), ...turned(5.45, 7.3, .6, STEM), ...turned(7.1, 7.6, .95, STEM),
		// The joint it swings in.
		gold([6.6, 7.4, 7.3], [9.4, 8, 8.7]), gold([5.35, 7.6, 7.45], [5.8, 10.2, 8.55]), gold([10.2, 7.6, 7.45], [10.65, 10.2, 8.55]), gold([5.35, 7.4, 7.45], [10.65, 7.85, 8.55]),
		// Dark wire inside, golden ribs around it.
		box('#gold', [6, 8.3, 6.6], [10, 14.9, 9.4], { up: [16 / 4, 24 / 4, 8, 10], down: [6, 10, 10, 13], north: [6, 10, 10, 16], south: [6, 10, 10, 16], east: [6, 10, 9, 16], west: [6, 10, 9, 16] }),
		...[6, 6.95, 7.73, 8.51, 9.46].flatMap((x, i) => { const w = i == 0 || i == 4 ? .54 : .54, u = (10 - x - w) / 4 * 6, side = { ...Object.fromEntries(['north', 'south'].map(f => [f, [r2(u), 10, r2(u + .8), 16]])), east: [4, 10, 5, 16], west: [1, 10, 2, 16], up: [5, 7, 6, 8], down: [5, 7, 6, 8] }; const lift = i == 2 ? .22 : i == 1 || i == 3 ? .12 : 0; return [box('#gold', [x, 8.1, 6.35 - lift], [r2(x + w), 15 + lift, 6.75], side), box('#gold', [x, 8.1, 9.25], [r2(x + w), 15 + lift, 9.65 + lift], side)]; }),
		// Its shoulders, the crown, and the belt with the badge.
		...[[5.72, 6.1], [9.9, 10.28]].map(([a, b]) => box('#gold', [a, 8.1, 6.5], [b, 14.7, 9.5], { north: [1, 10, 1.5, 16], south: [1, 10, 1.5, 16], east: [10, 13, 16, 16], west: [10, 13, 16, 16], up: [4, 6, 5, 9], down: [4, 6, 5, 9] })),
		gold([6.05, 14.7, 6.55], [9.95, 15.25, 9.45], BAND), gold([6.9, 15.25, 6.9], [9.1, 15.6, 9.1], STEM),
		gold([5.6, 8, 6.2], [10.4, 8.6, 9.8], BAND), gold([5.55, 11.1, 6.05], [10.45, 11.8, 9.95], BAND),
		box('#gold', [6.75, 10.65, 5.75], [9.25, 12.25, 6.15], { north: [10, 10, 16, 13], up: [5, 7, 6, 7.5], down: [5, 7, 6, 7.5], east: [1, 7, 1.5, 9], west: [1, 7, 1.5, 9] }, ['south']),
	];
	const trophy = (name, title, top) => k.block(name, title, { states: 'facing', drops: false, tool: null, model: { parent: 'minecraft:block/block', ambientocclusion: false, textures: { gold: id('contests_gold'), wood: id('contests_plinth'), brass: id('contests_brass'), particle: id('contests_gold') }, elements: [...plinth, ...top],
		display: { gui: show([18, 160, 0], [0, 0, 0], 1), ground: show([0, 0, 0], [0, 4, 0], .5), fixed: show([0, 0, 0], [0, 0, 0], 1), head: show([0, 180, 0], [0, 14.5, 0], .9), firstperson_righthand: show([0, 205, 0], [0, 4, 0], .7), firstperson_lefthand: show([0, 155, 0], [0, 4, 0], .7), thirdperson_righthand: show([15, 180, 0], [0, 4.5, 1], .6), thirdperson_lefthand: show([15, 180, 0], [0, 4.5, 1], .6), on_shelf: show([0, 180, 0], [0, 0, 0], 1) } } });
	trophy('contests_cup', 'Golden Cup', cup);
	trophy('contests_microphone', 'Golden Microphone', mic);

	// ================ the app ================
	k.appIcon('contests', '#2f4f86', g => {
		// A star on a card that comes out of an open envelope, in the light of two lamps.
		for (let y = 2; y < 30; y++) for (let x = 2; x < 30; x++) for (const [sx, d] of [[3, 1], [28, -1]]) { const m = sx + d * (y - 1) * .62, w = 1.5 + y * .2; if (Math.abs(x - m) < w && g.get(x, y)) g.set(x, y, tone(g.get(x, y), 1.6)); }
		const P = '#eadbb6';
		g.rect(5, 15, 23, 15, () => tone('#182c50', 0));
		// The open flap behind the card.
		for (let y = 0; y < 8; y++) for (let x = y + 4; x < 28 - y; x++) g.set(x, 15 - y, tone(P, x == y + 4 || x == 27 - y ? -6 : -4 - y * .2));
		g.rect(8, 4, 16, 18, (x, y) => tone('#fbf1d6', x == 0 || y == 0 ? 0 : x == 15 ? -4 : y > 12 ? -3 : -1));
		for (let y = -8; y <= 8; y++) for (let x = -8; x <= 8; x++) { const s = star(x + .5, y + .3, 7.4, .45); if (s) g.set(16 + x, 12 + y, tone('#e2a632', s == 1 ? -3 : 3)); }
		for (let y = 3; y < 21; y++) for (let x = 7; x < 25; x++) { const c = g.get(x, y); if (!star(x - 15.5, y - 11.7, 7.4, .45) && [[1, 0], [-1, 0], [0, 1], [0, -1]].some(([a, b]) => star(x + a - 15.5, y + b - 11.7, 7.4, .45))) g.set(x, y, tone('#7a4f12', c ? 0 : 0)); }
		// The front of the envelope with its folds and a red seal.
		g.rect(4, 15, 24, 14, (x, y) => {
			const m = Math.min(x, 23 - x), dip = m * .62; if (y < dip * .9 && y < 7) return g.get(4 + x, 15 + y);
			if (m == 0 || y == 13) return tone(P, -6);
			const seam = 13 - m * .72 - y; return tone(P, Math.abs(y - dip * .9) < 1 && y < 8 ? 3 : Math.abs(seam) < .6 ? -5 : seam > 0 ? -2.5 : 0);
		});
		g.disc(15.5, 23, 3.3, (x, y) => tone('#b3202a', Math.hypot(x, y) > 2.5 ? (x + y < 0 ? 2 : -4) : x + y < 0 ? 4 : 1));
		// Confetti.
		for (const [x, y, c] of [[4, 6, '#e0705a'], [6, 11, '#f6d27a'], [26, 5, '#8fc46a'], [27, 10, '#f6d27a'], [5, 3, '#8fc46a'], [25, 2, '#e0705a'], [3, 12, '#f6ead0'], [28, 14, '#e0705a']]) { g.set(x, y, tone(c, 1)); g.set(x + 1, y, tone(c, -2)); }
	});
};
