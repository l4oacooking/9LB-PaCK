// "9LB PaCK by L4oa": the start screen and the buttons of Minecraft itself, in the walnut and brass of the phone.
// These lie under assets/minecraft and take the place of the game's own pictures, so no code is needed and other mods get them, too.
module.exports = k => {
	const NAME = '9LB PaCK', BY = 'by L4oa', G = 'assets/minecraft/textures/gui/', W = G + 'sprites/widget/';
	const OUT = '#0d0906', FACE = '#3a2b1f', HOT = '#4d3a29', OFF = '#2b211a', SCREEN = '#17110d', LINE = '#3d2e21', BRASS = '#c9a24b', LIGHT = '#f0d48a', DARK = '#86662a', CREAM = '#f6ead0';
	const put = (f, w, h, draw) => k.put(f + '.png', k.png(w, h, k.canvas(w, h, draw))), slice = (f, w, h, border) => k.put(f + '.png.mcmeta', { gui: { scaling: { type: 'nine_slice', width: w, height: h, border } } });

	// ---- the logo ----
	const LETTERS = {
		9: ['.###.', '#...#', '#...#', '.####', '....#', '....#', '.###.'], L: ['#....', '#....', '#....', '#....', '#....', '#....', '#####'], B: ['####.', '#...#', '#...#', '####.', '#...#', '#...#', '####.'],
		P: ['####.', '#...#', '#...#', '####.', '#....', '#....', '#....'], a: ['.....', '.....', '.###.', '....#', '.####', '#...#', '.####'], C: ['.####', '#....', '#....', '#....', '#....', '#....', '.####'],
		K: ['#...#', '#..#.', '#.#..', '##...', '#.#..', '#..#.', '#...#'], b: ['#....', '#....', '####.', '#...#', '#...#', '#...#', '####.'], y: ['.....', '.....', '#...#', '#...#', '.####', '....#', '.###.'],
		4: ['...#.', '..##.', '.#.#.', '#..#.', '#####', '...#.', '...#.'], o: ['.....', '.....', '.###.', '#...#', '#...#', '#...#', '.###.'], ' ': Array(7).fill('..'),
	};
	/** Which letter covers which cell, side by side with one cell between them. */
	const cells = s => { const all = []; let x = 0; [...s].forEach((c, n) => { LETTERS[c].forEach((row, y) => [...row].forEach((v, i) => { if (v === '#') all.push([x + i, y, n]); })); x += LETTERS[c][0].length + 1; }); return { all, w: x - 1 }; };
	const logo = g => {
		const CW = 11, CH = 10, DEEP = 6, { all, w } = cells(NAME), x0 = Math.round((g.w - w * CW) / 2), y0 = 3, face = new Map(), tone = {};
		for (const [cx, cy, n] of all) { const t = tone[cx + ',' + cy] = k.pick([-1, 0, 0, 0, 1]); for (let y = 0; y < CH; y++) for (let x = 0; x < CW; x++) face.set((x0 + cx * CW + x) + ',' + (y0 + cy * CH + y), [n, cy * CH + y, t, x === 0 || y === 0]); }
		const on = (x, y) => face.has(x + ',' + y), first = NAME.indexOf(' ');
		// The side of the letters, going down and getting darker.
		for (let d = DEEP; d > 0; d--) for (const key of face.keys()) { const [x, y] = key.split(',').map(Number); g.set(x, y + d, k.tone(d > DEEP - 2 ? '#1f120a' : '#4a2f1b', d > DEEP - 2 ? 0 : -Math.floor(d / 2) + (x % CW === 3 ? -1 : 0))); }
		for (const [key, [n, y0in, t, seam]] of face) {
			const [x, y] = key.split(',').map(Number), gold = n < first, down = y0in / (7 * CH);
			let c = gold ? k.tone(BRASS, 3.2 - down * 6 + t * .7) : k.tone('#efe2c2', 1 - down * 4.5 + t * .7);
			if (seam) c = k.tone(c, -.9);
			if (!on(x, y - 1) || !on(x, y - 2)) c = gold ? k.hex('#ffedb0') : k.hex('#fffaf0');
			else if (!on(x - 1, y)) c = k.tone(c, 2);
			else if (!on(x, y + 1) || !on(x, y + 2)) c = gold ? k.hex('#8a6526') : k.hex('#a08c66');
			else if (!on(x + 1, y)) c = k.tone(c, -3);
			g.set(x, y, c);
		}
		g.outline(k.hex('#0d0704')); g.outline(k.hex('#0d0704'));
	};
	// One start in ten thousand shows another picture for fun. It would still say the old name.
	for (const f of ['minecraft', 'minceraft']) put(G + 'title/' + f, 512, 128, logo);

	// The sign below it.
	put(G + 'title/edition', 256, 32, g => {
		const { all, w } = cells(BY), CELL = 2, bw = w * CELL + 24, x0 = (g.w - bw) / 2, h = 24, y0 = 4;
		g.rect(x0, y0, bw, h, (x, y) => (x < 2 || x >= bw - 2) && (y < 2 || y >= h - 2) ? 0 : k.hex('#0d0704'));
		g.rect(x0 + 2, y0 + 2, bw - 4, h - 4, (x, y) => k.tone(BRASS, y < 1 ? 3 : y > h - 6 ? -4 : 0));
		g.rect(x0 + 4, y0 + 4, bw - 8, h - 8, (x, y) => k.tone('#3a2415', y < 1 ? -2 : (x * 7 + y * 13) % 11 === 0 ? -1 : y % 5 === 4 ? -1 : 0));
		for (const [dx, dy, c] of [[0, 1, '#120a05'], [0, 0, CREAM]]) for (const [cx, cy] of all) g.rect(x0 + 12 + cx * CELL, y0 + 5 + cy * CELL + dy * 2, CELL, CELL, k.hex(c));
	});

	// The logo on the panel of the start screen, one pixel of it is one pixel of the menu.
	k.texture('gui/look', 'logo', 178, 33, g => {
		const C = 4, { all } = cells(NAME), first = NAME.indexOf(' '), on = new Set();
		for (const [cx, cy] of all) for (let y = 0; y < C; y++) for (let x = 0; x < C; x++) on.add((1 + cx * C + x) + ',' + (1 + cy * C + y));
		for (let d = 3; d > 0; d--) for (const key of on) { const [x, y] = key.split(',').map(Number); g.set(x, y + d, k.hex(d === 3 ? '#1f120a' : '#5a3a20')); }
		for (const [cx, cy, n] of all) { const gold = n < first, t = k.pick([-.6, 0, 0, .6]); for (let y = 0; y < C; y++) for (let x = 0; x < C; x++) {
			const px = 1 + cx * C + x, py = 1 + cy * C + y, has = (a, b) => on.has((px + a) + ',' + (py + b));
			g.set(px, py, !has(0, -1) ? k.hex(gold ? '#ffedb0' : '#fffaf0') : !has(0, 1) ? k.hex(gold ? '#9a712c' : '#b09b7c') : k.tone(gold ? BRASS : '#efe2c2', (gold ? 2.6 : .8) - (cy * C + y) / 28 * 4.5 + t + (!has(-1, 0) ? 1.4 : !has(1, 0) ? -1.6 : 0)));
		} }
		g.outline(k.hex('#0d0704'));
	});
	// Its four pictures.
	const INKS = { o: '#1a0f07', y: '#f0d48a', b: '#c9a24b', d: '#86662a', c: '#f6ead0', s: '#c99a74', t: '#a87650', g: '#8fc46a', e: '#5f9a45', w: '#8a5c36', n: '#6b4427', u: '#86b6d9', v: '#4f82ad', r: '#c8503c', q: '#8f3426', h: '#51351f' };
	const icon = (name, rows) => k.texture('gui/look', name, 16, 16, g => rows.forEach((row, y) => [...row].forEach((c, x) => { if (c !== '.') g.set(x, y, k.hex(INKS[c])); })));
	icon('friends', ['................', '.ooooo...ooooo..', 'ohhhhho.oyyyyyo.', 'ohhhhho.oyyyyyo.', 'ohsssstoosssssto', 'osssssto.ossssto', 'osossoto.osossoto', 'osssssto.ossssto', 'osstttto.osttto.', '.ooooooo.oooooo.', 'ouuuuvvoorrrrqqo', 'ouuuuvvoorrrrqqo', 'osuuuvtoosrrrqto', 'osuuuvtoosrrrqto', '.oooooo..oooooo.', '................']);
	icon('world', ['................', '.......oo.......', '.....ooggoo.....', '...ooggggggoo...', '.ooggggeggggggo.', 'ogggegggggggggeo', 'oeegggggggggeeeo', 'owweeggggggeehho', 'owwwweeggeehhhho', 'onwwwwweehhhnhho', 'owwwnwwwnhhhhhho', 'owwwwwwwhhhnhhho', '.oowwnwwhhhhhoo.', '...oowwwhhhoo...', '.....oowhoo.....', '.......oo.......']);
	icon('mods', ['................', '......oooo......', '.....oyyybo.....', '.....oybbdo.....', '.ooooobbbdooooo.', '.oyyyybbbbbbbdo.', '.oybbbbbbbbbbdo.', '.oybbbbbbbbbbooo', '.oybbbbbbbbbbbdo', '.oybbbbbbbbbbbdo', '.oybbbbbbbbbbooo', '.oybbbboobbbbdo.', '.oybbbo..obbbdo.', '.oddddo..oddddo.', '.oooooo..oooooo.', '................']);
	icon('options', ['................', '......oooo......', '.oo...oyyo...oo.', 'oyyo.oobboo.oydo', 'oybbooybbbooobdo', '.obbyyybbbbbbdo.', '..oybbooooobbdo.', '.ooybo....obbdoo', 'oyybbo....obbbdo', 'obbbbo....obbddo', '.oobbo....obbdoo', '..obbboooobbbdo.', '.obbbbbbbbbbbbo.', 'obddoobbbdooobdo', '.oo...obbo...oo.', '......oooo......']);

	// ---- buttons ----
	const plank = (g, w, h, face, frame) => {
		g.rect(0, 0, w, h, (x, y) => (x === 0 || x === w - 1) && (y === 0 || y === h - 1) ? 0 : k.hex(OUT));
		g.rect(1, 1, w - 2, h - 2, (x, y) => frame ? k.tone(frame, y === 0 ? 1.5 : y === h - 3 ? -2 : 0) : k.tone(face, y === 0 ? 1 : 0));
		g.rect(2, 2, w - 4, h - 4, (x, y) => k.tone(face, y === 0 ? 2.5 : y === h - 5 ? -2.5 : 0));
		// A quiet grain that runs along.
		for (let y = 3; y < h - 3; y++) for (let x = 3; x < w - 3;) { const n = 6 + (k.rnd() * 26 | 0), s = k.pick([0, 0, 0, -.8, .7]); for (let i = 0; i < n && x < w - 3; i++, x++) if (s) g.set(x, y, k.tone(face, s)); }
	};
	const button = (name, face, frame) => { put(W + name, 200, 20, g => plank(g, 200, 20, face, frame)); slice(W + name, 200, 20, 3); };
	button('button', FACE, DARK); button('button_highlighted', HOT, LIGHT); button('button_disabled', OFF, null);

	const well = (name, frame) => { put(W + name, 200, 20, g => { g.rect(0, 0, 200, 20, k.hex(frame)); g.rect(1, 1, 198, 18, (x, y) => k.tone(SCREEN, y === 0 ? -3 : 0)); }); slice(W + name, 200, 20, 1); };
	well('text_field', '#6b5236'); well('text_field_highlighted', LIGHT); well('slider', '#4d3a29'); well('slider_highlighted', BRASS);
	for (const [name, c, frame] of [['slider_handle', BRASS, OUT], ['slider_handle_highlighted', LIGHT, '#fff6dc']]) {
		put(W + name, 8, 20, g => { g.rect(0, 0, 8, 20, k.hex(frame)); g.rect(1, 1, 6, 18, (x, y) => k.tone(c, y === 0 || x === 0 ? 2.5 : y >= 16 ? -4 : x === 5 ? -2 : 0)); g.rect(3, 6, 2, 8, (x) => k.tone(c, x ? 2 : -4)); });
		slice(W + name, 8, 20, { left: 2, top: 2, right: 2, bottom: 3 });
	}
	for (const chosen of [false, true]) for (const hot of [false, true]) put(W + 'checkbox' + (chosen ? '_selected' : '') + (hot ? '_highlighted' : ''), 20, 20, g => {
		g.rect(0, 0, 20, 20, k.hex(OUT)); g.rect(1, 1, 18, 18, k.hex(hot ? LIGHT : DARK)); g.rect(2, 2, 16, 16, (x, y) => k.tone(SCREEN, y === 0 ? -3 : 0));
		if (chosen) for (const [w, c] of [[2, '#5a4218'], [0, LIGHT]]) { for (let i = 0; i < 4; i++) g.rect(4 + i, 9 + i + (w ? 1 : 0), 2, 3, k.hex(c)); for (let i = 0; i < 8; i++) g.rect(7 + i, 12 - i + (w ? 1 : 0), 2, 3, k.hex(c)); }
	});
	for (const shut of [true, false]) for (const [end, face, frame, metal] of [['', FACE, DARK, BRASS], ['_highlighted', HOT, LIGHT, LIGHT], ['_disabled', OFF, null, '#7a6850']]) put(W + (shut ? 'locked_button' : 'unlocked_button') + end, 20, 20, g => {
		plank(g, 20, 20, face, frame);
		const m = s => k.tone(metal, s), up = shut ? 0 : -2;
		g.rect(7, 5 + up, 6, 1, m(1)); g.rect(6, 6 + up, 2, 4 - up - (shut ? 0 : 2), m(0)); g.rect(12, 6 + up, 2, shut ? 4 : 3, m(-1));
		g.rect(5, 9, 10, 7, (x, y) => m(y === 0 ? 2 : y === 6 ? -4 : 0)); g.rect(9, 11, 2, 3, k.hex(OUT));
	});
	for (const chosen of [false, true]) for (const hot of [false, true]) {
		const name = W + 'tab' + (chosen ? '_selected' : '') + (hot ? '_highlighted' : ''), top = chosen ? 0 : 4, frame = hot ? LIGHT : chosen ? BRASS : '#6b5236';
		put(name, 130, 24, g => {
			g.rect(0, top, 130, 24 - top, k.hex(OUT, 220)); g.rect(1, top + 1, 128, 23 - top, k.hex(frame));
			g.rect(2, top + 2, 126, 22 - top, (x, y) => chosen ? 0 : k.hex(FACE, 225));
			if (!chosen) { g.rect(0, 22, 130, 1, k.hex('#6b5236')); g.rect(0, 23, 130, 1, k.hex(OUT, 191)); }
		});
		slice(name, 130, 24, { left: 2, top: 2, right: 2, bottom: 0 });
	}
	put(W + 'scroller', 6, 32, g => g.rect(0, 0, 6, 32, (x, y) => k.tone(BRASS, x === 0 || y === 0 ? 2 : x === 5 || y === 31 ? -5 : 0))); slice(W + 'scroller', 6, 32, 1);
	put(W + 'scroller_background', 6, 32, g => g.rect(0, 0, 6, 32, k.hex(OUT))); slice(W + 'scroller_background', 6, 32, 1);

	// ---- behind the menus: as see-through as Minecraft's own, only warm ----
	for (const [f, a] of [['menu_background', 110], ['menu_list_background', 120], ['inworld_menu_background', 90], ['inworld_menu_list_background', 120]]) put(G + f, 16, 16, g => g.rect(0, 0, 16, 16, k.hex(SCREEN, a)));
	for (const f of ['header_separator', 'inworld_header_separator']) put(G + f, 32, 2, g => { g.rect(0, 0, 32, 1, k.hex(DARK)); g.rect(0, 1, 32, 1, k.hex(OUT, 191)); });
	for (const f of ['footer_separator', 'inworld_footer_separator']) put(G + f, 32, 2, g => { g.rect(0, 0, 32, 1, k.hex(OUT, 191)); g.rect(0, 1, 32, 1, k.hex(DARK)); });

	// ---- the "9" as the picture of the mod and of the server ----
	const nine = size => g => { const c = size / 64, u = n => Math.round(n * c);
		g.rect(0, 0, size, size, (x, y) => k.tone('#3a2415', (Math.floor(y / u(8)) % 2 ? -1 : 0) + (y % u(8) < u(1) ? -3 : 0)));
		g.rect(0, 0, size, size, (x, y) => { const e = Math.min(x, y, size - 1 - x, size - 1 - y); return e < u(2) ? k.hex(OUT) : e < u(5) ? k.tone(BRASS, y < u(5) || x < u(5) ? 2 : -2) : g.get(x, y); });
		const n = LETTERS[9], CELL = u(6), x0 = Math.round((size - 5 * CELL) / 2), y0 = u(9);
		for (let d = u(4); d >= 0; d -= 1) n.forEach((row, cy) => [...row].forEach((v, cx) => { if (v === '#') g.rect(x0 + cx * CELL, y0 + cy * CELL + d, CELL, CELL, (x, y) => d ? k.hex('#140b05') : k.tone(BRASS, 4 - cy * 1.1 + (y < u(1) ? 1.5 : 0))); })); };
	put('assets/season/icon', 128, 128, nine(128)); require('fs').writeFileSync(require('path').join(__dirname, '../pack/server/server-icon.png'), k.png(64, 64, k.canvas(64, 64, nine(64))));

	// ---- the market behind the start screen, photographed by src/gametest/.../look/Panorama.java ----
	for (let i = 0; i < 6; i++) k.put(`${G}title/background/panorama_${i}.png`, require('fs').readFileSync(require('path').join(__dirname, 'panorama', `panorama_${i}.png`)));

	// ---- words ----
	for (const l of ['en_us', 'en_gb', 'en_au', 'en_ca', 'en_nz', 'ar_sa']) k.put(`assets/minecraft/lang/${l}.json`, { 'menu.game': `${NAME} ${BY}` });
	// AxolotlClient in the pack adds its own yellow lines to those of the game. Empty: only ours are shown.
	k.put('assets/axolotlclient/texts/splashes.txt', Buffer.from(''));
	k.put('assets/minecraft/texts/splashes.txt', Buffer.from(require('fs').readFileSync(require('path').join(__dirname, 'splashes.txt'), 'utf8').replace(/\r/g, '')));
};
