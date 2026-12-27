// The six workers in shalwar kameez, three people per trade with four moods each, and the clothes in six colours; their marking stick, the glow on ores they leave behind, and the pictures of their menu.
// Skins are 128x64: a normal player skin on the left half, the extra parts of WorkerModel.java on the right. Keep the numbers the same there.
module.exports = k => {
	const { texture, item, text, tone, hex, pick, rnd } = k;

	// ---- people ----
	// Built like the players of the game and drawn in the same manner: few tones, calm patches instead of grain, one row of eyes. One picture is the person (skin, hair, mood), a second one with the clothes lies over it.
	// Everybody wears a shalwar kameez, as the user wished: a long plain shirt with slits at the sides, loose trousers of the same cloth, black sandals.
	/** Darker tones get cooler, lighter ones warmer, as if there were a sky. */
	const sh = (c, s) => { const [r, g, b] = Array.isArray(c) ? c : hex(c), m = 1 + s * (s < 0 ? .085 : .06); return [r * m * (1 + s * .008), g * m, b * m * (1 - s * .012), 255]; };
	const mix = (a, b, t) => { const x = Array.isArray(a) ? a : hex(a), y = Array.isArray(b) ? b : hex(b); return x.map((v, i) => v + (y[i] - v) * t); };
	/** The six sides of a box in the picture, the way the game unfolds it. The right side begins at the back, the left one at the front. */
	const sides = (u, v, w, h, d) => ({ right: [u, v + d, d, h], front: [u + d, v + d, w, h], left: [u + d + w, v + d, d, h], back: [u + 2 * d + w, v + d, w, h], top: [u + d, v, w, d], bottom: [u + d + w, v, w, d] });
	/** Paints a box: paint(x, y, side, w, h) gives a colour or nothing. */
	const box = (g, b, paint) => { for (const [n, [x, y, w, h]] of Object.entries(sides(...b))) for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) { const c = paint(i, j, n, w, h); if (c) g.set(x + i, y + j, c); } };
	/** Paints one side from rows of letters. pal[letter] is a colour or (x, y, side, w, h) => colour; a dot leaves what is there. */
	const rows = (g, b, side, list, pal, y0 = 0) => { const [x, y, w, h] = sides(...b)[side]; list.forEach((r, j) => [...r].slice(0, w).forEach((c, i) => { if (c != '.') g.set(x + i, y + y0 + j, typeof pal[c] == 'function' ? pal[c](i, y0 + j, side, w, h) : pal[c]); })); };
	const flip = list => list.map(r => [...r].reverse().join('')), both = (g, b, list, pal, y0) => { rows(g, b, 'right', list, pal, y0); rows(g, b, 'left', flip(list), pal, y0); };
	// Keep these numbers the same as in WorkerModel.java. The left half is a normal player skin.
	const HEAD = [0, 0, 8, 8, 8], HAIR = [32, 0, 8, 8, 8], BODY = [16, 16, 8, 12, 4], SHIRT = [16, 32, 8, 12, 4], ARMS = [[40, 16, 4, 12, 4], [32, 48, 4, 12, 4]], SLEEVES = [[40, 32, 4, 12, 4], [48, 48, 4, 12, 4]], LEGS = [[0, 16, 4, 12, 4], [16, 48, 4, 12, 4]], PANTS = [[0, 32, 4, 12, 4], [0, 48, 4, 12, 4]];
	const FRONT = [64, 0, 8, 7, 2], BACK = [84, 0, 8, 7, 2], COLLAR = [104, 0, 6, 1, 6], BUN = [64, 10, 4, 4, 3], BRAID = [78, 10, 2, 9, 2], MANE = [86, 10, 8, 4, 1], POUCH = [104, 7, 3, 3, 2], SACK = [64, 32, 9, 10, 6], KNOT = [96, 32, 3, 2, 3];
	/** Its own dice for every picture that belongs together: the hair must not change with the mood. */
	const dice = name => { let s = [...name].reduce((a, c) => (a * 31 + c.charCodeAt(0)) % 2147483647, 7); return k => (s = s * 16807 % 2147483647) % k; };

	// Three of each trade, in the order of Face.java: a man with a beard, a woman, a younger man.
	const PEOPLE = {
		miner: [{ skin: '#ba8461', hair: '#57504a', eye: '#4a3423', cut: 'part', beard: 'moustache' }, { skin: '#c08a66', hair: '#2f2421', eye: '#5b3d25', cut: 'bun' }, { skin: '#a87350', hair: '#2a211e', eye: '#3b291d', cut: 'crop' }],
		lumberjack: [{ skin: '#c9946f', hair: '#523a2c', eye: '#59703f', cut: 'wavy', beard: 'full' }, { skin: '#d9a67f', hair: '#5a3e2f', eye: '#6b4a2a', cut: 'braid' }, { skin: '#8f5f42', hair: '#282020', eye: '#33241a', cut: 'curls' }],
		gardener: [{ skin: '#a5714e', hair: '#bab4aa', eye: '#463221', cut: 'bald', beard: 'short' }, { skin: '#8c5c40', hair: '#2f2320', eye: '#392718', cut: 'long' }, { skin: '#d3a07a', hair: '#45301f', eye: '#5d7a55', cut: 'wavy' }],
		navvy: [{ skin: '#8c5d41', hair: '#2d2523', eye: '#33241a', cut: 'crop', beard: 'short' }, { skin: '#e0b08a', hair: '#684939', eye: '#55748a', cut: 'bun' }, { skin: '#be8862', hair: '#352824', eye: '#4a3322', cut: 'part', beard: 'thin' }],
		shepherd: [{ skin: '#c58f6a', hair: '#e0dbd1', eye: '#54707f', cut: 'part', beard: 'full' }, { skin: '#b47d5a', hair: '#3d2b22', eye: '#4a3220', cut: 'braid' }, { skin: '#e0ae88', hair: '#775541', eye: '#5c7f6a', cut: 'curls' }],
		mason: [{ skin: '#d0a07c', hair: '#7b746d', eye: '#5a4630', cut: 'bald', beard: 'stubble' }, { skin: '#a26e4c', hair: '#544b46', eye: '#3f2c1e', cut: 'long' }, { skin: '#7a4e36', hair: '#231c1b', eye: '#2c1f17', cut: 'crop', beard: 'thin' }],
	};
	const F8 = 'hhhhhhhh', all = n => Array(n).fill(F8);
	// f, s, b, t: front, right side, back and top on the head itself; capitals: the layer that stands off a little.
	const CUTS = {
		crop: { f: [F8, F8, 'h......h', 'h......h'], s: [F8, F8, F8, 'hhhhh..h', 'hhhh...h', 'hhh.....'], b: [...all(6), '.hhhhhh.'], F: [F8], S: [F8, 'hhhhhhh.'], B: [F8, F8, F8], T: all(8) },
		part: { f: [F8, F8, 'hhhhh..h', 'hh.....h'], s: [F8, F8, F8, 'hhhhh.hh', 'hhhh...h', 'hhh.....'], b: [...all(6), '.hhhhhh.'], F: [F8, 'hhhhhh.h', 'hhhh....'], S: [F8, F8, 'hhhhhhhh', 'hhhh....'], B: [...all(4), '.hhhhhh.'], T: ['hhhhhdhh', 'hhhhhdhh', 'hhhhhdhh', 'hhhhhdhh', 'hhhhhdhh', 'hhhhhhhh', F8, F8] },
		wavy: { f: [F8, F8, 'hhh.hhhh', 'h.....hh'], s: [F8, F8, F8, 'hhhhhhhh', 'hhhh...h', 'hhhh....', 'hh......'], b: [...all(7), '.hh.hh..'], F: [F8, F8, 'hh.h.hhh', 'h......h'], S: [F8, F8, F8, 'hhhhhh.h', 'hhhh....', 'hh.h....'], B: [...all(6), 'h.hh.hh.'], T: all(8) },
		curls: { f: [F8, F8, 'hhhhhhhh', 'h......h'], s: [F8, F8, F8, 'hhhhhhhh', 'hhhh...h', 'hhhh....', 'hh......'], b: all(7), F: [F8, F8, 'h.hh.h.h'], S: [F8, F8, F8, 'hhhhh.h.', 'h.hh....'], B: [...all(5), '.hh.hh.h'], T: all(8) },
		bald: { f: ['........', '........', 'h......h', 'h......h'], s: ['hhh.....', 'hhhhh...', 'hhhhhhhh', 'hhhhh..h', 'hhhh...h', 'hhh.....'], b: [...all(6), '.hhhhhh.'], F: [], S: ['........', 'hhh.....', 'hhhhhh..', 'hhhh....', 'hhhh....'], B: ['........', '.hhhhhh.', F8, F8, F8], t: ['hhhhhhhh', 'hhhhhhhh', '.hhhhhh.', '........', '........', '........', '........', '........'], T: [] },
		long: { f: [F8, F8, 'hhh..hhh', 'hh....hh', 'h......h', 'h......h', 'h......h', 'h......h'], s: all(8), b: all(8), F: [F8, F8, 'hh....hh', 'h......h', 'h......h', 'h......h', 'h......h', 'h......h'], S: [...all(6), 'hhhhhhh.', 'hhhhhhh.'], B: all(8), T: ['hhhddhhh', 'hhhddhhh', 'hhhddhhh', 'hhhddhhh', 'hhhddhhh', F8, F8, F8].reverse() },
		bun: { f: [F8, F8, 'hhh..hhh', 'h......h'], s: [F8, F8, F8, F8, 'hhhh...h', 'hhhh....', 'hh......'], b: all(7), F: [F8, 'hhh..hhh', 'h......h'], S: [F8, F8, F8, 'hhhhh...', 'hhh.....'], B: [...all(5), '.hhhhhh.'], T: ['hhhddhhh', 'hhhddhhh', 'hhhddhhh', 'hhhddhhh', F8, F8, F8, F8].reverse() },
		braid: { f: [F8, F8, 'hhhh..hh', 'hh.....h', 'h......h'], s: [F8, F8, F8, F8, 'hhhhh..h', 'hhhh...h', 'hhhh....', '.hh.....'], b: all(8), F: [F8, 'hhhhh.hh', 'hhh....h', 'h......h'], S: [F8, F8, F8, 'hhhhhh.h', 'hhhh....', 'hhh.....'], B: [...all(7), '.hhhhhh.'], T: ['hhhhhdhh', 'hhhhhdhh', 'hhhhhdhh', 'hhhhhdhh', F8, F8, F8, F8].reverse() },
	};
	const ENDINGS = ['', '_b', '_c'], MOODS = ['happy', 'calm', 'annoyed', 'angry'];

	const person = (g, trade, n, mood) => {
		const L = PEOPLE[trade][n], C = CUTS[L.cut], die = dice(trade + n), woman = n == 1, grid = {};
		// Skin: warm on the forehead, a little deeper at the jaw and at the edges.
		const skin = (i, j, n, w, h) => sh(L.skin, (n == 'top' ? .8 : n == 'bottom' ? -3 : .7 - j / (h - 1) * 1.5) + (n == 'front' ? (i == 0 || i == w - 1 ? -.7 : 0) : -.7) + ((grid[n + i + j] ??= die(9)) == 0 ? -.45 : 0));
		// Hair: strands from the crown down, with a band of light where it bends.
		const strand = [...Array(16)].map(() => [-1, 0, .7, -.5, .4][die(5)]), hair = up => (i, j, n) => L.cut == 'curls' ? sh(L.hair, up + ((i + (j >> 1 & 1)) >> 1 & 1 ^ j >> 1 & 1 ? -1.5 : .9) + ((i + j) % 2 ? .4 : 0) + (n == 'top' ? .8 : -j * .16)) : sh(L.hair, up + strand[(i + (n == 'back' ? 5 : n == 'left' ? 9 : n == 'top' ? 2 : 0)) % 16] * (n == 'top' ? .7 : 1.1) + (n == 'top' ? 1.2 : j == 1 ? 1.5 : .5 - j * .32));
		const low = { h: hair(0), d: sh(L.hair, -2.6) }, high = { h: hair(.6), d: sh(L.hair, -2.4) };
		box(g, HEAD, skin);
		// Ears.
		[[4, 0], [5, -1.4]].forEach(([j, s]) => { g.set(4, 8 + j, sh(L.skin, .4 + s)); g.set(5, 8 + j, sh(L.skin, -2)); g.set(19, 8 + j, sh(L.skin, .4 + s)); g.set(18, 8 + j, sh(L.skin, -2)); });
		rows(g, HEAD, 'top', C.t || all(8), low); rows(g, HEAD, 'front', C.f, low); both(g, HEAD, C.s, low); rows(g, HEAD, 'back', C.b, low);
		rows(g, HAIR, 'top', C.T, high); rows(g, HAIR, 'front', C.F, high); both(g, HAIR, C.S, high); rows(g, HAIR, 'back', C.B, high);

		const at = (x, y, c) => g.set(8 + x, 8 + y, c), brow = mix(L.hair, L.skin, woman ? .3 : .1), dark = sh(L.skin, -4.5), lip = mix(sh(L.skin, -3.2), '#9a3f38', woman ? .55 : .3), lid = sh(L.skin, -1.8);
		at(1, 4, '#f3eee6'); at(2, 4, L.eye); at(5, 4, L.eye); at(6, 4, '#f3eee6'); at(3, 4, sh(L.skin, .9)); at(4, 4, sh(L.skin, .5)); at(3, 5, sh(L.skin, -1.3)); at(4, 5, sh(L.skin, -1.6));
		if (mood == 'calm') [1, 2, 5, 6].forEach(x => at(x, 3, brow));
		if (mood == 'happy') { [1, 2, 5, 6].forEach(x => at(x, 3, mix(brow, L.skin, .25))); at(1, 5, mix(L.skin, '#d9735c', .33)); at(6, 5, mix(L.skin, '#d9735c', .33)); }
		if (mood == 'annoyed') { [1, 2, 5, 6].forEach(x => at(x, 3, sh(brow, -.6))); at(1, 4, lid); at(6, 4, lid); at(3, 3, lid); }
		if (mood == 'angry') { [1, 2, 5, 6].forEach(x => at(x, 3, sh(brow, -1.6))); at(3, 3, dark); at(4, 3, dark); at(1, 5, mix(L.skin, '#c9432f', .32)); at(6, 5, mix(L.skin, '#c9432f', .32)); }
		// Beards: grey ones are as light as the hair, short ones let the skin through.
		const thick = { full: 0, short: .16, stubble: .56, moustache: 0, thin: .2 }[L.beard], beard = { b: (i, j, n, w, h) => mix(sh(L.hair, .5 - (j - 4) * .35 + strand[i % 16] * .6), skin(i, j, n, w, h), thick) };
		if (L.beard == 'full' || L.beard == 'short' || L.beard == 'stubble') { rows(g, HEAD, 'front', ['b......b', 'bbbbbbbb', 'bbbbbbbb'], beard, 5); both(g, HEAD, ['.......b', '.....bbb', '....bbbb'], beard, 5); rows(g, HEAD, 'bottom', ['........', '........', '........', '........', '........', '.bbbbbb.', 'bbbbbbbb', 'bbbbbbbb'], beard); }
		if (L.beard == 'full') { const b = { b: (i, j) => sh(L.hair, 1 - (j - 5) * .7 + strand[i + 3] * .7) }; rows(g, HAIR, 'front', ['b......b', 'bb....bb', 'bbbbbbbb'], b, 5); both(g, HAIR, ['......bb', '.....bbb', '....bbbb'], b, 5); rows(g, HAIR, 'bottom', ['........', '........', '........', '........', '.bbbbbb.', 'bbbbbbbb', 'bbbbbbbb', 'bbbbbbbb'], b); }
		if (L.beard == 'moustache') { rows(g, HEAD, 'front', ['.bbbbbb.'], beard, 6); rows(g, HAIR, 'front', ['.bbbbbb.'], { b: i => sh(L.hair, i == 1 || i == 6 ? -.6 : .8) }, 6); }
		if (L.beard == 'thin') rows(g, HEAD, 'front', ['..bbbb..'], beard, 6);
		const y = L.beard == 'moustache' || L.beard == 'thin' ? 7 : 6, m = (x, d, c) => at(x, y + d, c);
		if (mood == 'happy') [2, 3, 4, 5].forEach(x => m(x, 0, x == 2 || x == 5 ? lip : mix(sh(lip, 2.5), '#efe3d6', .3))); else if (mood == 'annoyed') [2, 3, 4].forEach(x => m(x, 0, sh(lip, -.6))); else if (mood == 'angry') { m(3, 0, '#5b221f'); m(4, 0, '#5b221f'); m(2, 0, lip); m(5, 0, lip); } else { m(3, 0, lip); m(4, 0, lip); }

		// Hands and feet; the clothes lie over the rest.
		ARMS.forEach(a => box(g, a, (i, j, n, w, h) => sh(L.skin, (n == 'bottom' ? -2 : .4 - Math.max(0, j - 6) * .22) - (n == 'back' || n == 'right' && a == ARMS[1] || n == 'left' && a == ARMS[0] ? .8 : 0) - (j == 11 && i % 2 && n != 'top' ? .9 : 0))));
		LEGS.forEach(b => box(g, b, (i, j) => sh(L.skin, -.6 - (j > 9 ? .5 : 0))));
		box(g, BUN, (i, j, n, w, h) => (i == 0 || i == w - 1) && (j == 0 || j == h - 1) && n == 'back' ? sh(L.hair, -1.8) : sh(L.hair, (n == 'top' ? 1.6 : n == 'bottom' ? -1.6 : 1 - j * .6) + ((i + j * 2) % 4 == 0 ? -1.2 : 0)));
		box(g, BRAID, (i, j, n) => n == 'top' || n == 'bottom' ? sh(L.hair, 0) : j == 7 ? sh('#4b3a33', 0) : sh(L.hair, ((i + j) % 2 ? 1.3 : -1) - j * .12));
		box(g, MANE, (i, j, n, w) => j == 3 && (i == 0 || i == 3 || i == w - 1) && w == 8 ? 0 : hair(.2)(i, j + 4, n == 'front' ? 'back' : n));
	};
	for (const trade of Object.keys(PEOPLE)) ENDINGS.forEach((ending, n) => MOODS.forEach(mood => texture('entity/workers', `${trade}_${mood}${ending}`, 128, 64, g => person(g, trade, n, mood))));

	// ---- clothes ----
	// The same order as in Cloth.java. shirt: a small folded collar and a hem that is round at the sides, else a collar that stands up and a straight hem.
	const CLOTH = { grey_blue: { c: '#7f949e' }, sand: { c: '#cbc0ac', shirt: true }, olive: { c: '#8f9676' }, brown: { c: '#94785f', shirt: true }, dark_blue: { c: '#3f506c' }, white: { c: '#e2e0d9', shirt: true } };
	const dress = (g, { c, shirt }, rolled) => {
		// Soft folds, counted from the shoulder (0) to the hem (18): column, from, to, tone. Each one has its own length, so that nothing looks pleated.
		const FOLDS = { front: [[1, 9, 17, -.9], [2, 11, 18, .5], [5, 12, 18, -1], [6, 10, 16, .55], [3, 15, 18, -.6], [7, 13, 18, -.5]], back: [[2, 8, 18, -.95], [3, 10, 17, .5], [6, 11, 18, -.9], [5, 13, 18, .5], [0, 12, 18, -.5]], right: [[1, 9, 16, -.6]], left: [[2, 9, 16, -.6]] };
		const fold = (i, y, n) => (FOLDS[n] || []).reduce((a, [x, from, to, t]) => x == i && y >= from && y <= to ? a + t * Math.min(1, (y - from + 1) / 3) : a, 0), black = '#26221f', button = '#443c37';
		// The shirt from the shoulders to the waist, and on from there in the two panels.
		const chest = (i, j, n) => sh(c, n == 'top' ? 1.6 : n == 'bottom' ? -4 : 1.5 - j * .17 - (n == 'right' || n == 'left' ? 1.5 : n == 'back' ? .4 : 0) + fold(i, j, n) + (n == 'front' && j > 0 && j < 4 && (i == 1 || i == 6) ? .4 : 0));
		box(g, BODY, (i, j, n) => sh(c, -1.5)); box(g, SHIRT, (i, j, n) => n == 'bottom' ? 0 : chest(i, j, n));
		// The seam over the shoulders, and creases under the arms and at the waist.
		rows(g, SHIRT, 'back', ['ssssssss'], { s: (i, j) => sh(chest(i, j, 'back'), -1.1) }, 2); [[1, 8], [2, 9], [6, 7], [5, 8]].forEach(([i, j]) => rows(g, SHIRT, 'front', ['.'.repeat(i) + 'x'], { x: sh(chest(i, j, 'front'), -.9) }, j)); [[2, 7], [3, 8], [6, 9]].forEach(([i, j]) => rows(g, SHIRT, 'back', ['.'.repeat(i) + 'x'], { x: sh(chest(i, j, 'back'), -.8) }, j));
		both(g, SHIRT, ['xxxx', '.xx.'], { x: (i, j, n) => sh(chest(i, j, n), -1) }, 1);
		// The strip with the buttons ends halfway down the chest; the pocket is on the wearer's left.
		const P = { l: (i, j) => sh(chest(i, j, 'front'), 1.3), k: (i, j) => sh(chest(i, j, 'front'), -1.5), b: sh(button, 0), e: (i, j) => sh(chest(i, j, 'front'), -2), t: (i, j) => sh(chest(i, j, 'front'), 1.7), q: (i, j) => sh(chest(i, j, 'front'), -1.7), p: (i, j) => sh(chest(i, j, 'front'), .5) };
		rows(g, SHIRT, 'front', ['...lk...', '...bk...', '...lk...', '...bkttt', '...lkppq', '...bkppq', '...lkqqq', '...ee...'], P);
		// Under the collar the shirt is in the shade.
		const collar = (i, j, n, w) => n == 'top' ? sh(c, -2.4) : n == 'front' ? (i == 2 ? sh(c, shirt ? -3 : -1.8) : sh(c, 3 - (i == 0 || i == w - 1 ? .8 : 0))) : sh(c, n == 'back' ? 2 : 1.2);
		box(g, COLLAR, (i, j, n, w) => n == 'bottom' ? sh(c, -3) : collar(i, j, n, w));
		rows(g, SHIRT, 'front', [shirt ? '.tt.ttt.' : '..qq.q..'], P); if (shirt) rows(g, SHIRT, 'front', ['.qt.tq..'], P, 1); rows(g, SHIRT, 'back', ['..qqqq..'], { q: sh(c, -.4) });
		// Two panels, open at the bottom and on the inside, with the slits between them.
		// The slit is a real gap: one looks through it at the trousers.
		const panel = (outer, inner) => (i, j, n, w) => { if (n == 'top' || n == 'bottom' || n == inner) return 0;
			const side = n == 'right' || n == 'left', near = side && (n == 'right') == (outer == 'front') ? i == 0 : i == 1;
			if (side ? j > 0 && near && (outer == 'front' || shirt && j > 4) || shirt && j == 6 : shirt && j == 6 && (i == 0 || i == w - 1)) return 0;
			const edge = side ? near || outer == 'front' && j > 0 : false, hem = shirt ? j == 6 || j == 5 && (side || i == 0 || i == w - 1) : j == 6;
			return sh(c, -.55 - j * .13 - (side ? 1.5 : outer == 'back' ? .4 : 0) + (side ? 0 : fold(i, 12 + j, outer)) + (hem ? 1.5 : j == 5 || shirt && j == 4 && (i == 0 || i == w - 1) && !side ? -.5 : 0) + (edge && !hem ? .9 : 0)); };
		box(g, FRONT, panel('front', 'back')); box(g, BACK, panel('back', 'front'));
		// Sleeves: straight, with a crease at the elbow and a plain cuff; for dirty work they are rolled up.
		const end = rolled ? 6 : 10, sleeve = (m, up) => (i, j, n) => n == 'top' ? sh(c, 1.7 + up) : n == 'bottom' ? 0 : j >= end ? 0 : sh(c, up + 1.2 - j * .2 - (n == 'back' ? .8 : (n == 'left') == (m == 0) && n != 'front' ? 1.6 : 0) + (rolled ? (j == end - 1 ? -.9 : j == end - 2 ? 1.3 : 0) : j == end - 1 ? .8 : j == end - 2 ? -.9 : 0) + ((i + (n == 'front' ? 0 : 2)) % 4 == 1 && j > 1 && j < end - 2 ? .6 : 0) + (!rolled && (j == 4 && i > 1 || j == 5 && i < 2) ? -.9 : 0));
		ARMS.forEach((a, m) => { box(g, a, sleeve(m, -.8)); box(g, SLEEVES[m], sleeve(m, 0)); });
		// Trousers: wide below the hem, where the shirt throws its shadow, and narrow at the ankle. Sandals with a strap around the heel.
		const leg = (i, j, n) => sh(c, (n == 'top' ? -1 : j < 7 ? -3.6 : [-3.4, -1.3, -1.1][Math.min(2, j - 7)]) - (n == 'back' ? .3 : n == 'front' ? 0 : .5) + [.3, -.6, .4, -.2][(i + (n == 'back' ? 1 : 0)) % 4]);
		LEGS.forEach((b, m) => { box(g, b, (i, j, n) => n == 'bottom' ? sh(black, -2) : n == 'top' || j < 9 || j == 9 && n != 'back' ? leg(i, j, n) : 0);
			rows(g, b, 'front', ['kKkk', 'oooo'], { k: sh(black, .6), K: '#5a524b', o: sh(black, -1) }, 10); rows(g, b, 'back', ['kKkk', 'oooo'], { k: sh(black, .8), K: '#4c4540', o: sh(black, -1) }, 10); both(g, b, ['k.kK', 'oooo'], { k: sh(black, .6), K: '#5a524b', o: sh(black, -1) }, 10);
			box(g, PANTS[m], (i, j, n) => n == 'top' || n == 'bottom' || j < 6 || j > 8 ? 0 : sh(leg(i, j, n), j == 8 ? .9 : .4)); });
		const leather = '#7a5034', jute = '#b39a72';
		box(g, POUCH, (i, j, n) => sh(leather, n == 'top' ? 1.6 : n == 'bottom' ? -3 : j == 0 ? 1.8 : j == 1 ? (n == 'front' && i == 1 ? 5 : .6) : -1.2));
		// The sack for what they dig.
		box(g, SACK, (i, j, n, w) => sh(jute, (n == 'top' ? 1.6 : n == 'bottom' ? -3 : 1 - j * .25) + ((i + j) % 2 ? .25 : -.35) + (n != 'top' && n != 'bottom' && (i == 0 || i == w - 1) ? -.8 : 0) + ((i * 5 + j * 3) % 11 < 2 ? -.8 : 0)));
		box(g, KNOT, (i, j, n) => n == 'top' ? sh(jute, (i + j) % 2 ? 1.5 : -1.5) : j ? sh('#6e4f2c', 0) : sh(jute, 1));
	};
	for (const [name, look] of Object.entries(CLOTH)) [false, true].forEach(rolled => texture('entity/workers', `clothes_${name}${rolled ? '_rolled' : ''}`, 128, 64, g => dress(g, look, rolled)));

	// A warm light around an ore: bright at the rim of the block, open in the middle so the ore stays visible.
	texture('entity/workers', 'glow', 32, 32, g => g.rect(0, 0, 32, 32, (x, y) => {
		const e = Math.min(x, y, 31 - x, 31 - y), r = Math.hypot(x - 15.5, y - 15.5) / 15.5, corner = Math.min(x, 31 - x) + Math.min(y, 31 - y), a = e == 0 ? 235 : e == 1 ? 190 : e == 2 ? 130 : Math.max(34, 34 + 70 * (r - .45)), hot = corner < 7 ? 45 : 0;
		return [255, e < 2 ? 214 - hot * .4 : 176, e < 2 ? 120 : 62, Math.min(255, a + hot)];
	}));

	// ---- the stick ----
	// A surveyor's rod: peeled wood with red and white bands, a brass foot and a bit of cloth at the top.
	texture('item', 'workers_stick', 32, 32, g => {
		const along = (t, o, c) => { const x = 5 + t, y = 27 - t; g.set(x + (o > 0 ? o : 0), y + (o < 0 ? -o : 0), c); };
		for (let t = 0; t < 22; t++) { const band = t < 2 ? '#c39a48' : (t - 2) % 7 < 3 ? '#c8412f' : '#ece2ca'; for (const [o, s] of [[0, 1], [1, 3], [-1, -4]]) along(t, o, tone(band, s + ((t * 5) % 4 == 0 ? -1 : 0))); }
		g.set(4, 28, tone('#c39a48', -3)); g.set(3, 29, tone('#9aa0a6', 0)); g.set(4, 27, tone('#c39a48', 2));
		// The cloth, tied on below the knob and blown to the left, with a notch at its end.
		[8, 9, 8, 7, 8, 7].forEach((w, r) => { for (let i = 1; i <= w; i++) g.set(26 - r - i, 6 + r + (i > 5 ? 1 : 0), tone('#e0a63a', (i % 4 == 2 ? 2 : i % 4 == 0 ? -2 : 0) - r * .9)); });
		g.disc(27, 5, 1.6, (x, y) => tone('#c39a48', 2 - x - y)); g.set(26, 4, '#fff0b8');
		g.outline(tone('#3a2413', -2));
	});
	item('workers_stick', 'Marking Stick', { handheld: true });

	// ---- the menu ----
	// Behind the portrait: the edge of a village in the late afternoon.
	texture('gui/workers', 'backdrop', 96, 146, g => {
		const sky = ['#f0c98a', '#f3d6a0', '#e9b97a', '#c98f6e', '#8d7a8c'];
		g.rect(0, 0, 96, 146, (x, y) => { const t = y / 96, a = t < .35 ? ['#7f93a8', '#b5b0a4', t / .35] : t < .75 ? ['#b5b0a4', '#f0cf98', (t - .35) / .4] : ['#f0cf98', '#f6dca8', Math.min(1, (t - .75) / .25)], m = hex(a[0]).map((c, i) => c + (hex(a[1])[i] - c) * a[2]); return tone(m, ((x + y * 2) % 4 == 0 ? .5 : 0) - .2).slice(0, 3).concat(255); });
		// The sun and thin clouds.
		g.disc(70, 72, 7, '#fff3cf'); g.disc(70, 72, 9, (x, y) => Math.hypot(x, y) > 7 ? '#f9e3b0' : '#fff3cf');
		[[8, 22, 26], [48, 34, 34], [2, 48, 18], [62, 14, 20]].forEach(([x, y, w]) => { for (let i = 0; i < w; i++) { const h = Math.round(1.6 + 1.4 * Math.sin(i / w * Math.PI) + rnd()); for (let j = 0; j < h; j++) g.set(x + i, y - j, tone('#efe2cb', j == 0 ? -3 : 1)); } });
		// Three rows of hills.
		const hills = (base, high, c, s) => { for (let x = 0; x < 96; x++) { const top = Math.round(base - high * (.5 + .5 * Math.sin(x * .07 + s)) - 2 * Math.sin(x * .23 + s * 2)); for (let y = top; y < 146; y++) g.set(x, y, tone(c, (y - top < 1 ? 2 : 0) + (rnd() < .12 ? -1 : 0) - (y - top) * .02)); } };
		hills(92, 10, '#93a08c', 1); hills(100, 9, '#7a9168', 3); 
		// A house with a lit window, and one half behind the frame.
		g.rect(23, 66, 5, 14, (i, j) => j == 0 ? tone('#8c8279', 3) : tone('#8c8279', (i + (j >> 1)) % 2 ? 0 : -3 - (i == 4 ? 2 : 0)));
		const house = (x, y, w, h) => { g.rect(x, y, w, h, (i, j) => i % 7 == 0 || i == w - 1 || j == 0 || j == h - 1 ? tone('#5b3a22', pick([0, -1, 1])) : tone('#d8c7a0', (i + j) % 5 == 0 ? -2 : pick([0, 0, -1]))); for (let r = 0; r < 13; r++) for (let i = -3 + r; i < w + 3 - r; i++) g.set(x + i, y - 1 - r, tone('#8a4a30', (r % 3 == 0 ? -3 : 0) + ((i + r) % 4 == 0 ? -2 : 1) - (i > w / 2 ? 2 : 0))); };
		house(6, 84, 24, 22); house(78, 88, 22, 20);
		g.rect(12, 91, 6, 6, (i, j) => i == 0 || j == 0 || i == 5 || j == 5 ? '#4a2f1b' : i == 3 || j == 3 ? '#8a6233' : '#ffdf8a'); g.rect(21, 95, 6, 11, (i, j) => tone('#6b4427', i % 2 ? 1 : -2)); g.set(25, 101, '#e8c56a');
		[[27, 62], [28, 59], [30, 57], [29, 54], [32, 51]].forEach(([x, y], n) => g.disc(x, y, 1.5 + n * .3, tone('#d9d2c4', -n * .4)));
		// Grass, the road, a fence, a lantern.
		hills(110, 4, '#6b8f4c', 5);
		for (let y = 106; y < 146; y++) { const m = 58 - (y - 106) * .35, w = 7 + (y - 106) * .75; for (let x = Math.round(m - w); x < m + w; x++) { const rim = x < m - w + 2 || x > m + w - 3; if (!rim || rnd() < .7) g.set(x, y, tone('#b39766', (rim ? -3 : 0) + pick([0, 0, 0, -1, 1, -2]) - (y - 106) * .03)); } }
		for (let x = 0; x < 40; x += 9) g.rect(x, 104, 3, 17, (i, j) => tone('#7d5533', (i == 0 ? 2 : i == 2 ? -3 : 0) + (j == 0 ? 3 : 0)));
		[108, 114].forEach(y => g.rect(0, y, 38, 2, (i, j) => tone('#8a6039', j ? -3 : 1)));
		g.rect(84, 92, 2, 36, (i, j) => tone('#5b3a22', i ? -2 : 1)); g.rect(82, 84, 6, 8, (i, j) => i == 0 || i == 5 || j == 0 || j == 7 ? tone('#3b342e', 1) : i == 2 || i == 3 ? '#fff0b0' : '#ffc65c'); g.rect(84, 82, 2, 2, () => tone('#3b342e', 2));
		for (let n = 0; n < 90; n++) { const x = rnd() * 96 | 0, y = 112 + rnd() * 34 | 0, c = g.get(x, y); if (Array.isArray(c) && c[1] > c[0]) { g.set(x, y, tone('#83a95c', pick([0, 2]))); g.set(x, y - 1, tone('#83a95c', 2)); if (rnd() < .22) g.set(x, y - 2, pick(['#e8c14c', '#d8604f', '#f1ead6'])); } }
		// Darker towards the bottom, where the person stands in front of it.
		for (let y = 0; y < 146; y++) for (let x = 0; x < 96; x++) { const c = g.get(x, y), e = Math.min(x, 95 - x, y, 145 - y), d = (e < 4 ? .8 + e * .05 : 1) * (y > 118 ? 1 - (y - 118) * .008 : 1); if (Array.isArray(c)) g.set(x, y, [c[0] * d, c[1] * d, c[2] * d, 255]); else if (c) { const n = hex(c); g.set(x, y, [n[0] * d, n[1] * d, n[2] * d, 255]); } }
	});

	/** A tool with its handle from the lower left to the upper right. */
	const handle = (g, x, y, n, c = '#8a5c34') => { for (let i = 0; i < n; i++) { g.set(x + i, y - i, tone(c, 1)); g.set(x + i + 1, y - i, tone(c, -3)); g.set(x + i, y - i - 1, tone(c, 3)); } };
	texture('gui/workers', 'dig', 32, 32, g => {
		// A pit in the ground with steps of earth and stone, and a pickaxe leaning over it.
		for (let y = 15; y < 31; y++) for (let x = 1; x < 31; x++) { const edge = y < 18 ? 0 : 1; g.set(x, y, tone(y < 18 ? '#6f9a4c' : y < 23 ? '#7d5a3a' : '#85817b', pick([0, 0, 1, -1]) + (y == 15 ? 3 : y == 17 ? -3 : 0) - edge * (y == 23 ? -2 : 0) + (x == 1 ? 2 : x == 30 ? -3 : 0) + (y == 30 ? -4 : 0))); }
		for (let y = 15; y < 28; y++) { const in0 = 8 + (y > 19 ? 2 : 0) + (y > 23 ? 2 : 0), in1 = 27 - (y > 19 ? 2 : 0) - (y > 23 ? 2 : 0); for (let x = in0; x < in1; x++) g.set(x, y, tone('#2a1d14', 3 - (y - 15) * .35 + (x == in0 ? 3 : 0) + (y == 19 || y == 23 ? 2 : 0))); }
		g.rect(4, 26, 2, 2, (i, j) => i + j ? '#ffb347' : '#ffe2a0'); g.set(6, 27, '#d98a2b');
		handle(g, 11, 24, 14);
		[[15, 6], [16, 5], [17, 4], [18, 4], [19, 4], [20, 4], [21, 5], [22, 6], [23, 7], [24, 7], [25, 8], [26, 9], [26, 10], [27, 11], [27, 12], [27, 13], [27, 14], [26, 15]].forEach(([x, y], n) => { g.set(x, y, tone('#b3b9bf', 3 - Math.abs(n - 8) * .2)); g.set(x, y + 1, tone('#8f959c', -1)); if (n > 2 && n < 15) g.set(x - 1, y + 2, tone('#6d737a', -2)); });
		g.outline('#1d130b');
	});
	texture('gui/workers', 'fetch', 32, 32, g => {
		// An open sack with a log, wheat and flowers looking out.
		for (let y = 3; y < 15; y++) for (let x = 7; x < 13; x++) g.set(x, y, y < 5 ? (x > 7 && x < 12 ? tone('#c9a067', (x + y) % 2 ? 0 : -3) : tone('#6b4a2c', 1)) : tone('#7a5532', x == 7 ? 2 : x == 12 ? -4 : (x * 3 + y) % 4 == 0 ? -3 : 0));
		[[15, 3], [17, 1], [19, 4]].forEach(([x, y]) => { for (let j = y; j < 14; j++) g.set(x, j, tone('#b99a3f', j % 2 ? 0 : -2)); for (let j = 0; j < 5; j++) { g.set(x + (j % 2 ? 1 : -1), y + j, tone('#e6c65a', 1)); g.set(x, y + j, tone('#d8b04a', 0)); } });
		[[23, 5, '#d8604f'], [26, 8, '#6f9ed0'], [22, 9, '#f1ead6']].forEach(([x, y, c]) => { for (let j = y; j < 15; j++) g.set(x, j, '#5a8a43'); g.set(x - 1, y, tone(c, 0)); g.set(x + 1, y, tone(c, -2)); g.set(x, y - 1, tone(c, 2)); g.set(x, y + 1, tone(c, -3)); g.set(x, y, '#f2cf5a'); });
		for (let y = 13; y < 31; y++) { const t = (y - 13) / 17, half = 10 + 4 * Math.sin(Math.min(1, t * 1.15) * Math.PI * .8) - (y > 28 ? (y - 28) * 1.5 : 0); for (let x = Math.ceil(16 - half); x <= 16 + half; x++) { const s = (x - 16) / half; g.set(x, y, tone('#b09060', 2.5 - s * s * 5 - s * 2.2 - t * 1.5 + ((x + y) % 2 ? .7 : -.7) + ((x * 3 + y * 5) % 11 == 0 ? -2 : 0))); } }
		// The rolled rim and a rope.
		for (let x = 5; x < 28; x++) { g.set(x, 13, tone('#c9aa78', 2)); g.set(x, 14, tone('#b09060', -1)); g.set(x, 15, tone('#8c6f45', -2)); }
		for (let x = 6; x < 27; x++) g.set(x, 17, tone('#6e4f2c', x % 2 ? 2 : -1)); [[20, 18], [20, 19], [20, 20], [22, 18], [22, 19]].forEach(([x, y]) => g.set(x, y, tone('#6e4f2c', 1)));
		for (let i = 0; i < 5; i++) for (let j = 0; j < 5; j++) g.set(10 + i, 22 + j, i == 0 || j == 0 || i == 4 || j == 4 ? ((i + j) % 2 ? tone('#5a3a1f', 0) : tone('#8b5a35', 2)) : tone('#8b5a35', 0));
		g.outline('#1d130b');
	});
	// Little faces beside the mood.
	const FACE = { happy: ['#8fc46a', [[3, 4], [8, 4], [3, 5], [8, 5]], [[3, 7], [4, 8], [5, 8], [6, 8], [7, 8], [8, 7]]], calm: ['#d9b867', [[3, 4], [8, 4], [3, 5], [8, 5]], [[4, 8], [5, 8], [6, 8], [7, 8]]], annoyed: ['#f0a347', [[2, 4], [3, 4], [8, 4], [9, 4], [3, 5], [8, 5]], [[4, 8], [5, 8], [6, 7], [7, 7]]], angry: ['#dd6650', [[2, 3], [3, 4], [9, 3], [8, 4], [3, 5], [8, 5]], [[3, 9], [4, 8], [5, 8], [6, 8], [7, 8], [8, 9]]] };
	for (const [m, [c, eyes, mouth]] of Object.entries(FACE)) texture('gui/workers', 'mood_' + m, 12, 12, g => { g.disc(5.5, 5.5, 5.75, (x, y) => tone(c, 1.5 - (x + y) * .55 + (Math.hypot(x, y) > 4.9 ? -5 : 0))); g.set(3, 2, tone(c, 5)); g.set(4, 2, tone(c, 4)); eyes.concat(mouth).forEach(([x, y]) => g.set(x, y, '#2a1a0c')); });

	text('entity.season.workers_worker', 'Worker');
};
