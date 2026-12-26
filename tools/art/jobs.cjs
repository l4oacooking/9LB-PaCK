// Jobs, orders and bounties: the wanted poster, the trophy with its brass plate, and the two apps.
module.exports = k => {
	const { tone, hex, rnd, pick, WALNUT, WALNUT_DARK, BRASS, INK, IRON } = k, PAPER = '#dcc391', VELVET = '#6b2323';
	const A = k.A, id = n => `${k.ID}:block/${n}`, faces = (t, uv, skip = []) => Object.fromEntries(['north', 'south', 'east', 'west', 'up', 'down'].filter(f => !skip.includes(f)).map(f => [f, { texture: t, ...(uv && uv[f] ? { uv: uv[f] } : {}) }]));

	// ---- the wanted poster ----
	const LETTERS = {
		W: ['X.XX.X', 'X.XX.X', 'X.XX.X', 'X.XX.X', 'X.XX.X', 'XXXXXX', 'XXXXXX', '.XX.XX', '.X..X.'],
		A: ['.XXXX.', 'XX..XX', 'XX..XX', 'XX..XX', 'XXXXXX', 'XXXXXX', 'XX..XX', 'XX..XX', 'XX..XX'],
		N: ['XX..XX', 'XXX.XX', 'XXX.XX', 'XXXXXX', 'XXXXXX', 'XX.XXX', 'XX.XXX', 'XX..XX', 'XX..XX'],
		T: ['XXXXXX', 'XXXXXX', 'X.XX.X', '..XX..', '..XX..', '..XX..', '..XX..', '..XX..', '.XXXX.'],
		E: ['XXXXXX', 'XXXXXX', 'XX...X', 'XX.X..', 'XXXX..', 'XX.X..', 'XX...X', 'XXXXXX', 'XXXXXX'],
		D: ['XXXXX.', 'XXXXXX', 'XX..XX', 'XX..XX', 'XX..XX', 'XX..XX', 'XX..XX', 'XXXXXX', 'XXXXX.'],
	};
	// The paper is 48x60 and starts at 8, 2. Where face and text go is in Posters.java.
	const L = 8, T = 2, W = 48, H = 60, FACE = [15, 21, 18];
	/** Old printing: some spots took less ink. */
	const print = (x, y, c = '#3a2413', faint = 0) => tone(c, faint + (rnd() < .16 ? pick([2, 3, 5]) : rnd() < .2 ? 1 : 0));
	k.texture('block', 'jobs_poster', 64, 64, g => {
		const stains = [[9, 50, 8], [41, 14, 7], [36, 55, 5]];
		const torn = { left: [], right: [], top: [], bottom: [] };
		for (const side of Object.keys(torn)) for (let i = 0, d = 0; i < 64; i++) { if (rnd() < .3) d = pick([0, 0, 0, 1, 1, 2]); torn[side].push(d); }
		g.rect(0, 0, W, H, () => 0);
		for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) {
			if (x < torn.left[y] || x >= W - torn.right[y] || y < torn.top[x] || y >= H - torn.bottom[x]) continue;
			// A corner is missing, another one is bent.
			if (x + (H - 1 - y) < 6 + (y % 3 == 0 ? 1 : 0) || W - 1 - x + y < 3) continue;
			const edge = Math.min(x - torn.left[y], W - 1 - torn.right[y] - x, y - torn.top[x], H - 1 - torn.bottom[x] - y);
			let s = Math.sin(x * .21 + y * .05) * .8 + Math.sin(y * .33) * .5 + (rnd() < .16 ? pick([-1, 1]) : 0);
			s -= edge == 0 ? 5 : edge == 1 ? 2.6 : edge < 4 ? 1.2 : 0;
			for (const [cx, cy, r] of stains) { const d = Math.hypot(x - cx, y - cy); s -= d < r - 1 ? 1 : d < r ? 2.4 : 0; }
			// It was folded once in each direction.
			s += y == 30 ? -2.2 : y == 31 ? 1.4 : 0; s += x == 24 ? -1.3 : x == 25 ? .9 : 0;
			const bent = (W - 1 - x) + (H - 1 - y);
			if (bent < 7) { if (bent < 1) continue; g.set(L + x, T + y, tone('#c2a56f', bent == 6 ? -5 : bent / 2 - 1)); continue; }
			g.set(L + x, T + y, tone(PAPER, s));
		}
		const ink = (x, y, faint, c) => { if (g.get(L + x, T + y)) g.set(L + x, T + y, print(x, y, c, faint)); };
		const row = (x, y, n, faint, c) => { for (let i = 0; i < n; i++) if (rnd() > .05) ink(x + i, y, faint, c); };
		// The headline and the lines below it.
		[...'WANTED'].forEach((c, i) => LETTERS[c].forEach((r, y) => [...r].forEach((p, x) => { if (p == 'X') ink(4 + i * 7 + x, 5 + y, 0); })));
		row(4, 16, 41, 1); row(9, 18, 31, 4);
		// The frame for the face, with a shadow inside, and a star on both sides.
		const [fx, fy, fs] = FACE;
		for (let i = -2; i < fs + 2; i++) { for (const o of [-2, fs + 1]) { ink(fx + i, fy + o, 0); ink(fx + o, fy + i, 0); } for (const o of [-1, fs]) { ink(fx + i, fy + o, 5, '#6e5334'); ink(fx + o, fy + i, 5, '#6e5334'); } }
		for (let y = 0; y < fs; y++) for (let x = 0; x < fs; x++) g.set(L + fx + x, T + fy + y, tone('#b89a66', (x == 0 || y == 0 ? -3 : x == 1 || y == 1 ? -1.5 : 0) + (rnd() < .2 ? -1 : 0)));
		for (const cx of [8, 39]) { ink(cx, 26, 0, '#7c2317'); for (const [y, w] of [[27, 1], [28, 3], [29, 2], [30, 1]]) for (let x = -w; x <= w; x++) ink(cx + x, y, 1, '#7c2317'); ink(cx - 2, 31, 1, '#7c2317'); ink(cx + 2, 31, 1, '#7c2317'); ink(cx - 1, 31, 2, '#7c2317'); ink(cx + 1, 31, 2, '#7c2317'); for (const x of [-1, 0, 1]) ink(cx + x, 35, 5); ink(cx, 37, 5); }
		// Where the nail goes through.
		g.rect(L + 22, T + 1, 4, 1, tone(PAPER, -5));
	});
	k.texture('block', 'jobs_nail', 16, 16, g => k.metal(g, '#8b9096'));
	k.texture('item', 'jobs_poster', 16, 16, g => {
		g.rect(2, 1, 12, 14, (x, y) => (x == 0 && y == 13) || (x == 11 && y == 0) || (x == 11 && y > 11) ? 0 : tone(PAPER, (x == 0 || x == 11 || y == 13 ? -3 : y == 0 ? 2 : 0) + (y == 7 ? -1 : 0) + (rnd() < .2 ? -1 : 0)));
		g.rect(12, 13, 1, 1, tone('#b0935f', -1));
		for (const x of [3, 5, 6, 8, 10, 12]) { g.set(x, 3, tone('#3a2413', 0)); g.set(x, 4, tone('#3a2413', 1)); }
		for (const x of [4, 9, 11]) g.set(x, 3, tone('#3a2413', 4));
		g.rect(5, 6, 6, 5, (x, y) => tone('#b08d58', x == 0 || y == 0 ? -4 : -1));
		g.rect(6, 7, 4, 3, (x, y) => y == 0 ? tone('#4a2f1a', x) : tone('#c98f68', 1 - x * .6)); g.set(7, 8, hex('#2a1a0c')); g.set(9, 8, hex('#2a1a0c')); g.rect(6, 10, 4, 1, tone('#7c3a2a', 0));
		g.rect(4, 12, 8, 1, (x) => x % 3 == 2 ? 0 : tone('#a52a1c', x < 3 ? 1 : 0));
		for (const x of [6, 9]) g.set(x, 12, tone('#a52a1c', -1));
		g.outline(hex('#4a3216'));
		g.set(7, 1, tone(IRON, 3)); g.set(8, 1, tone(IRON, 0)); g.set(7, 2, tone(IRON, -2)); g.set(8, 2, tone(IRON, -5));
	});
	const paper = { from: [2, .5, 15.5], to: [14, 15.5, 16], faces: { ...faces('#paper', { north: [2, .5, 14, 15.5], south: [2, .5, 14, 15.5], up: [2, 1.5, 14, 2], down: [2, 14, 14, 14.5], east: [2.5, .5, 3, 15.5], west: [13, .5, 13.5, 15.5] }) } };
	const nail = { from: [7.5, 14.2, 15], to: [8.5, 15.2, 15.5], faces: faces('#nail', { north: [2, 2, 3, 3], up: [2, 2, 3, 2.5], down: [2, 9, 3, 9.5], east: [6, 2, 6.5, 3], west: [6, 2, 6.5, 3] }, ['south']) };
	k.put(A + 'models/item/jobs_poster.json', { parent: 'minecraft:item/generated', textures: { layer0: `${k.ID}:item/jobs_poster` } });
	k.block('jobs_poster', 'Wanted poster', {
		model: { parent: 'minecraft:block/block', ambientocclusion: false, textures: { paper: id('jobs_poster'), nail: id('jobs_nail'), particle: id('jobs_poster') }, elements: [paper, nail] },
		states: 'facing', tool: null, item: k.itemModel('item/jobs_poster'),
		recipe: { ingredients: ['minecraft:paper', 'minecraft:paper', ['minecraft:ink_sac', 'minecraft:coal', 'minecraft:charcoal'], 'minecraft:iron_nugget'], count: 2 },
	});

	// ---- the trophy ----
	k.texture('block', 'jobs_trophy_board', 32, 32, g => {
		// One piece of dark walnut with standing grain and a knot.
		for (let x = 0; x < 32; x++) { const base = Math.round(1.6 * Math.sin(x * .9) + 1.1 * Math.sin(x * .37 + 1)); for (let y = 0; y < 32;) { const s = base + pick([0, 0, 0, -1, 1]), n = 4 + (rnd() * 9 | 0); for (let i = 0; i < n && y < 32; i++, y++) g.set(x, y, tone('#5f3820', s)); } }
		for (const [cx, cy] of [[23, 9], [7, 25]]) for (let y = -5; y <= 5; y++) for (let x = -3; x <= 3; x++) { const d = Math.hypot(x * 1.5, y * .85); if (d < 4.4) g.set(cx + x, cy + y, tone('#5f3820', d < 1.3 ? -6 : d < 2.2 ? -3 : d < 3.2 ? 1 : -1.5)); }
	});
	k.texture('block', 'jobs_trophy_rim', 32, 32, g => {
		for (let y = 0; y < 32; y++) k.grain(g, '#8a5330', y, 32, [2, 0, -1, 1, 0, -2, 0, 1][y % 8]);
		for (let i = 0; i < 32; i++) { g.set(i, 0, tone('#8a5330', 4)); g.set(0, i, tone('#8a5330', 2)); g.set(i, 31, tone('#8a5330', -4)); g.set(31, i, tone('#8a5330', -3)); }
	});
	k.texture('block', 'jobs_trophy_velvet', 32, 32, g => g.rect(0, 0, 32, 32, (x, y) => tone(VELVET, 1.6 * Math.sin((x + y) * .4) * Math.sin((x - y) * .31) + (rnd() < .3 ? pick([-1, 1]) : 0) - (Math.hypot(x - 16, y - 16) > 13 ? 2 : 0))));
	// The plate is 36x15 in the upper left corner; the rest is plain brass for edges and nails.
	k.texture('block', 'jobs_trophy_plate', 64, 64, g => {
		g.rect(0, 0, 64, 64, (x, y) => tone(BRASS, Math.sin((x + y) * .35) + (rnd() < .12 ? -1 : 0)));
		g.rect(0, 0, 36, 15, (x, y) => {
			const e = Math.min(x, 35 - x, y, 14 - y), lit = x == 0 || y == 0, dark = x == 35 || y == 14;
			if (e == 0) return tone(BRASS, lit ? 6 : dark ? -5 : 0);
			if (e == 1) return tone(BRASS, y == 1 || x == 1 ? 2 : -2);
			if (e == 2) return tone(BRASS, y == 2 || x == 2 ? -5 : 3);
			// Brushed from left to right, with light falling across it.
			return tone('#d8b765', 1.6 * Math.sin((x - y * 1.4) * .22) + (rnd() < .3 ? pick([-1, 1]) * .8 : 0) + (y % 3 == 0 ? -.6 : 0));
		});
		for (const [x, y] of [[4, 7], [31, 7]]) { g.disc(x, y, 1.5, (a, b) => tone('#a8802f', a + b < 0 ? 4 : a + b > 0 ? -3 : 0)); g.set(x, y, tone(BRASS, -7)); }
	});
	const t = { rim: '#rim', board: '#board', velvet: '#velvet', plate: '#plate' }, tex = { rim: id('jobs_trophy_rim'), board: id('jobs_trophy_board'), velvet: id('jobs_trophy_velvet'), plate: id('jobs_trophy_plate'), particle: id('jobs_trophy_board') };
	const box = (texture, from, to, uv, skip) => ({ from, to, faces: faces(texture, uv, skip) }), brass = { up: [10, 6, 12, 7], down: [10, 12, 12, 13], east: [10, 8, 10.5, 11], west: [11, 8, 11.5, 11], north: [12, 8, 13, 9], south: [12, 8, 13, 9] };
	// The board looks north. The head hangs in front of it, 8 pixels wide, its chin at y = 6 (TrophyRenderer).
	const shield = [
		box(t.rim, [1.5, 2.2, 15], [14.5, 15, 16]), box(t.rim, [2.5, 1, 15], [13.5, 2.2, 16], null, ['up']), box(t.rim, [4, .2, 15], [12, 1, 16], null, ['up']), box(t.rim, [3, 15, 15], [13, 15.8, 16], null, ['down']),
		box(t.board, [2.3, 2.6, 14], [13.7, 14.4, 15], null, ['south']), box(t.board, [3.3, 1.5, 14], [12.7, 2.6, 15], null, ['south', 'up']), box(t.board, [5, .8, 14], [11, 1.5, 15], null, ['south', 'up']), box(t.board, [3.8, 14.4, 14], [12.2, 15.1, 15], null, ['south', 'down']),
		box(t.velvet, [3.4, 5.4, 13.7], [12.6, 14.1, 14], null, ['south']),
		box(t.plate, [3.5, 1.2, 13.6], [12.5, 4.95, 14], { ...brass, north: [0, 0, 9, 3.75] }, ['south']),
		...[[2.7, 13.2], [12.5, 13.2]].map(([x, y]) => box(t.plate, [x, y, 13.7], [x + .8, y + .8, 14], brass, ['south'])),
	];
	const plinth = [
		box(t.rim, [3, 0, 3], [13, 1, 13]), box(t.board, [3.6, 1, 3.6], [12.4, 4.4, 12.4], null, ['up', 'down']), box(t.rim, [3.1, 4.4, 3.1], [12.9, 5, 12.9]),
		box(t.velvet, [3.7, 5, 3.7], [12.3, 5.1, 12.3], null, ['down']),
		box(t.plate, [3.9, 1.15, 3.3], [12.1, 4.25, 3.6], { ...brass, north: [0, 0, 9, 3.75] }, ['south']),
	];
	k.put(A + 'models/block/jobs_trophy_wall.json', { parent: 'minecraft:block/block', textures: tex, elements: shield });
	k.put(A + 'models/block/jobs_trophy_floor.json', { parent: 'minecraft:block/block', textures: tex, elements: plinth });
	// In the hand the game itself draws the head (minecraft:player_head), in the middle, chin at 0 and looking south. So the board is turned round and moved behind it.
	const other = { north: 'south', south: 'north', east: 'west', west: 'east', up: 'up', down: 'down' }, r = n => Math.round(n * 100) / 100;
	const defaults = (a, b, f) => ({ up: [a[0], a[2], b[0], b[2]], down: [a[0], 16 - b[2], b[0], 16 - a[2]], north: [16 - b[0], 16 - b[1], 16 - a[0], 16 - a[1]], south: [a[0], 16 - b[1], b[0], 16 - a[1]], west: [a[2], 16 - b[1], b[2], 16 - a[1]], east: [16 - b[2], 16 - b[1], 16 - a[2], 16 - a[1]] }[f].map(r));
	const turned = shield.map(({ from: a, to: b, faces: f }) => ({ from: [r(16 - b[0]), r(a[1] - 6), r(18 - b[2])], to: [r(16 - a[0]), r(b[1] - 6), r(18 - a[2])], faces: Object.fromEntries(Object.entries(f).map(([n, x]) => [other[n], { texture: x.texture, uv: x.uv || defaults(a, b, n) }])) }));
	const show = (rotation, translation, s) => ({ rotation, translation, scale: [s, s, s] });
	k.put(A + 'models/item/jobs_trophy.json', { textures: tex, gui_light: 'side', elements: turned, display: { gui: show([14, -32, 0], [-1.5, 4.6, 0], .84), fixed: show([0, 180, 0], [0, 4.5, -3], .9), ground: show([0, 0, 0], [0, 4, 0], .5), head: show([0, 180, 0], [0, 14, 0], 1),
		thirdperson_righthand: show([60, 180, 0], [0, 4, 2], .5), thirdperson_lefthand: show([60, 180, 0], [0, 4, 2], .5), firstperson_righthand: show([0, 200, 0], [1, 5, -1], .55), firstperson_lefthand: show([0, 160, 0], [1, 5, -1], .55), on_shelf: show([0, 0, 0], [0, 6, 0], .9) } });
	const turn = { north: 0, east: 90, south: 180, west: 270 };
	k.block('jobs_trophy', 'Trophy', {
		states: { variants: Object.fromEntries(Object.entries(turn).flatMap(([f, y]) => [true, false].map(w => [`facing=${f},wall=${w}`, { model: id(w ? 'jobs_trophy_wall' : 'jobs_trophy_floor'), ...(y ? { y } : {}) }]))) }, drops: false,
		item: { model: { type: 'minecraft:composite', models: [k.itemModel('item/jobs_trophy').model, { type: 'minecraft:special', base: `${k.ID}:item/jobs_trophy`, model: { type: 'minecraft:player_head' } }] } },
	});
	k.text('block.season.jobs_trophy.of', 'Trophy of %s');

	// ---- apps ----
	k.appIcon('jobs', '#3b6a55', g => {
		// A clipboard with a list, and a coin for the work.
		g.rect(7, 5, 17, 23, (x, y) => (x + y == 0 || x == 16 && y == 0 || x == 0 && y == 22 || x == 16 && y == 22) ? g.get(7 + x, 5 + y) : tone(WALNUT, (x == 0 ? 3 : x == 16 ? -4 : 0) + (y == 0 ? 3 : y == 22 ? -5 : 0) + (rnd() < .2 ? -1 : 0)));
		g.rect(24, 7, 1, 21, (x, y) => tone('#1d3a2e', 0)); g.rect(8, 28, 16, 1, () => tone('#1d3a2e', 0));
		g.rect(9, 8, 13, 18, (x, y) => tone('#efe3c4', (x == 12 || y == 17 ? -3 : y == 0 ? -5 : x == 0 ? 1 : 0)));
		g.rect(12, 3, 7, 5, (x, y) => (y == 0 && (x < 2 || x > 4)) ? g.get(12 + x, 3 + y) : tone(BRASS, y == 0 ? 5 : y == 1 ? 3 : y == 4 ? -4 : x == 6 ? -3 : 0)); g.set(15, 4, hex('#3b2a10')); g.set(15, 5, tone(BRASS, -5));
		[11, 15, 19].forEach((y, i) => { const c = i < 2 ? '#4f8a3a' : '#b7a57e'; if (i < 2) { g.set(10, y + 1, tone(c, 0)); g.set(11, y + 2, tone(c, -1)); g.set(12, y + 1, tone(c, 1)); g.set(13, y, tone(c, 2)); } else { g.rect(10, y, 3, 3, (x, y2) => x == 1 && y2 == 1 ? hex('#efe3c4') : tone(c, -2)); } g.rect(15, y + 1, 6 - (i == 1 ? 2 : 0), 1, tone('#8a7450', 0)); });
		g.disc(23, 23, 6.4, tone('#4d3210', 0));
		g.disc(23, 23, 5.4, (x, y) => tone('#e2b34c', (Math.hypot(x, y) > 4.4 ? x + y < 0 ? 4 : -4 : 0) + (x + y < -3 ? 1 : 0)));
		g.disc(23, 23, 3.6, (x, y) => tone('#d29f3a', x + y > 2 ? -1 : 0));
		[[22, 20], [23, 20], [24, 20], [21, 21], [21, 22], [22, 22], [23, 23], [24, 23], [25, 24], [25, 25], [24, 26], [23, 26], [22, 26], [23, 19], [23, 27], [25, 21], [21, 25]].forEach(([x, y]) => g.set(x, y, tone('#7a4f12', 0)));
	});
	k.appIcon('bounties', '#8c3226', g => {
		// A wanted poster on a nail, and a brass star.
		const cut = (x, y) => x == 0 && y == 23 || x == 0 && y == 22 || x == 1 && y == 23 || x == 17 && y == 0 || y == 23 && (x == 7 || x == 12) || x == 17 && y == 9;
		g.rect(7, 6, 18, 24, (x, y) => tone('#4d160e', 0));
		g.rect(6, 4, 18, 24, (x, y) => cut(x, y) ? g.get(6 + x, 4 + y) : tone(PAPER, (x == 0 || x == 17 || y == 23 ? -4 : x == 1 || y == 22 ? -1 : y == 0 ? 2 : 1) + (rnd() < .2 ? -1 : 0) + (y == 12 ? -1 : 0)));
		// Too small for letters: a heavy headline with gaps between six of them.
		g.rect(8, 6, 14, 4, (x, y) => x % 3 == 2 || y == 3 && x % 6 == 1 ? tone(PAPER, 1) : tone('#3a2413', y == 0 ? 2 : y == 3 ? -1 : (x * 7 + y * 3) % 5 == 0 ? 3 : 0));
		g.rect(8, 11, 14, 1, tone('#6e5334', 0));
		g.rect(9, 13, 12, 9, (x, y) => tone('#b4935a', x == 0 || y == 0 ? -4 : x == 11 || y == 8 ? 1 : -1));
		// Somebody with a hat.
		g.rect(12, 14, 6, 2, (x, y) => tone('#2f1f14', y ? 0 : 2)); g.rect(10, 16, 10, 1, tone('#2f1f14', -1)); g.rect(12, 17, 6, 3, (x, y) => tone('#c98f68', x < 2 ? 1 : x > 4 ? -3 : 0)); g.set(13, 18, hex('#24150b')); g.set(16, 18, hex('#24150b')); g.rect(12, 19, 6, 1, tone('#7c2317', 1)); g.rect(11, 20, 8, 2, (x, y) => tone('#4a5a6a', x < 2 ? 1 : -1));
		g.rect(9, 24, 6, 2, (x, y) => tone('#a52a1c', y ? -1 : 1)); g.rect(16, 24, 2, 2, tone('#a52a1c', 0));
		g.disc(14.5, 4.5, 1.4, (x, y) => tone(IRON, x + y < 0 ? 3 : -4));
		// The star: ten points around the middle.
		const cx = 23, cy = 23, pts = [...Array(10)].map((_, i) => { const a = -Math.PI / 2 + i * Math.PI / 5, q = i % 2 ? 3.1 : 7.4; return [cx + Math.cos(a) * q, cy + Math.sin(a) * q]; });
		const inside = (x, y) => { let c = false; for (let i = 0, j = 9; i < 10; j = i++) { const [xi, yi] = pts[i], [xj, yj] = pts[j]; if (yi > y != yj > y && x < (xj - xi) * (y - yi) / (yj - yi) + xi) c = !c; } return c; };
		for (let y = 14; y < 32; y++) for (let x = 14; x < 32; x++) if (inside(x, y) || inside(x + .5, y) || inside(x, y + .5)) { const a = Math.atan2(y - cy, x - cx) + Math.PI / 2, side = Math.floor(((a % (2 * Math.PI)) + 2 * Math.PI) / (Math.PI / 5)) % 2; g.set(x, y, tone('#dcae4c', side ? -3 : 3)); }
		const edge = []; for (let y = 13; y < 32; y++) for (let x = 13; x < 32; x++) if (!(inside(x, y) || inside(x + .5, y) || inside(x, y + .5)) && [[1, 0], [-1, 0], [0, 1], [0, -1]].some(([a, b]) => inside(x + a, y + b) || inside(x + a + .5, y + b) || inside(x + a, y + b + .5))) edge.push([x, y]);
		edge.forEach(([x, y]) => { if (x < 31 && y < 31) g.set(x, y, tone('#4a300c', 0)); });
		g.disc(cx, cy, 1.7, (x, y) => tone('#f0d48a', x + y < 0 ? 2 : -2));
	});
};
