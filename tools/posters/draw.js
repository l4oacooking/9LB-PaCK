// Draws one poster on a canvas, in the walnut and brass of the mod. Runs inside a browser page made by make.cjs; everything drawn by hand lies on a grid of 4 pixels.
const U = 4, W = 1920, H = 1080;
const OUT = '#0d0704', BRASS = '#c9a24b', LIGHT = '#f0d48a', DARK = '#86662a', CREAM = '#f6ead0', WALL = '#17110d', LINE = '#3d2e21', DIM = '#b9a98a';
const cv = document.getElementById('c'), g = cv.getContext('2d');
let seed = 11; const rnd = () => (seed = seed * 16807 % 2147483647) / 2147483647;
const rgb = h => [1, 3, 5].map(i => parseInt(h.slice(i, i + 2), 16)), tone = (h, s) => 'rgb(' + rgb(h).map(v => Math.max(0, Math.min(255, Math.round(v * (1 + s * .06) + s * 2)))) + ')';
const px = (x, y, w, h, c) => { g.fillStyle = c; g.fillRect(x, y, w, h); };
const load = src => new Promise((ok, no) => { const i = new Image(); i.onload = () => ok(i); i.onerror = () => no(new Error('no picture ' + src)); i.src = src; });

// ---- letters of the logo: 5 x 7 blocks, with sides like in Minecraft's own logo
const L = {
	A: '.###.#...##...#######...##...##...#', B: '####.#...##...#####.#...##...#####.', C: '.#####....#....#....#....#.....####', D: '####.#...##...##...##...##...#####.', E: '######....#....####.#....#....#####', F: '######....#....####.#....#....#....',
	G: '.#####....#....#..###...##...#.####', H: '#...##...##...#######...##...##...#', I: '###.#..#..#..#.###', J: '....#....#....#....#....##...#.###.', K: '#...##..#.#.#..##...#.#..#..#.#...#', L: '#....#....#....#....#....#....#####',
	M: '#...###.###.#.##...##...##...##...#', N: '#...###..##.#.##.#.##..###...##...#', O: '.###.#...##...##...##...##...#.###.', P: '####.#...##...#####.#....#....#....', Q: '.###.#...##...##...##.#.##..#..##.#', R: '####.#...##...#####.#.#..#..#.#...#',
	S: '.#####....#.....###.....#....#####.', T: '#####..#....#....#....#....#....#..', U: '#...##...##...##...##...##...#.###.', V: '#...##...##...##...#.#.#..#.#...#..', W: '#...##...##...##...##.#.###.###...#', X: '#...##...#.#.#...#...#.#.#...##...#', Y: '#...##...#.#.#...#....#....#....#..', Z: '#####....#...#...#...#...#....#####',
	0: '.###.#...##..###.#.###..##...#.###.', 1: '..#...##....#....#....#....#...###.', 2: '.###.#...#....#...#...#...#...#####', 3: '.###.#...#....#..##.....##...#.###.', 4: '...#...##..#.#.#..#.#####...#....#.', 5: '######....####.....#....##...#.###.', 6: '.###.#....#....####.#...##...#.###.', 7: '#####....#...#...#...#....#....#...', 8: '.###.#...##...#.###.#...##...#.###.', 9: '.###.#...##...#.####....#....#.###.',
	a: '...........###.....#.#####...#.####', b: '#....#....####.#...##...##...#####.', y: '..........#...##...#.####....#.###.', o: '...........###.#...##...##...#.###.', '&': '.##..#..#.#.#...#...#.#.##..#..##.#', '!': '#####.#', ' ': '..............', '-': '..............###....'+'.......',
};
L.I = '####' && '###.#..#..#..#..#.###'; L['!'] = '#####.#'; L['-'] = '.........###.........';
const wide = c => L[c].length / 7;
/** Block letters. size = pixels of one block, gold: how many letters are brass, the others are cream. */
function letters(s, x, y, size, gold = 99) {
	const cells = []; let cx = 0;
	[...s].forEach((c, n) => { if (!L[c]) throw new Error('no letter ' + c); const w = wide(c); for (let i = 0; i < L[c].length; i++) if (L[c][i] === '#') cells.push([cx + i % w, Math.floor(i / w), n]); cx += w + 1; });
	const deep = Math.max(U, Math.round(size * .55 / U) * U), o = Math.max(U, Math.round(size / 4 / 2) * 2), on = new Set(cells.map(c => c[0] + ',' + c[1]));
	for (const [a, b] of cells) px(x + a * size - o, y + b * size - o, size + 2 * o, size + deep + 2 * o, OUT);
	for (let d = deep; d > 0; d -= U) for (const [a, b] of cells) px(x + a * size, y + b * size + d, size, size, d > deep - U ? '#2a190d' : '#5a3a20');
	for (const [a, b, n] of cells) {
		const X = x + a * size, Y = y + b * size, isGold = n < gold, t = [-.6, 0, 0, .6][rnd() * 4 | 0], e = Math.max(2, Math.round(size / 5 / 2) * 2), has = (i, j) => on.has((a + i) + ',' + (b + j));
		px(X, Y, size, size, isGold ? tone(BRASS, 2.8 - b / 7 * 5 + t) : tone('#efe2c2', 1 - b / 7 * 4 + t));
		if (!has(-1, 0)) px(X, Y, e, size, isGold ? tone(BRASS, 4.2 - b / 7 * 4) : '#fff8ea');
		if (!has(1, 0)) px(X + size - e, Y, e, size, isGold ? tone(BRASS, -2.5) : '#b5a27e');
		if (!has(0, 1)) px(X, Y + size - e, size, e, isGold ? '#8a6526' : '#a08c66');
		if (!has(0, -1)) px(X, Y, size, e, isGold ? '#ffedb0' : '#fffdf6');
	}
	return cx * size - size;
}
const lettersWide = (s, size) => ([...s].reduce((n, c) => n + wide(c) + 1, 0) - 1) * size;

// ---- the game's writing
let font, glyph = [];
async function fonts(src) {
	font = await load(src);
	const c = document.createElement('canvas'); c.width = c.height = 128; const x = c.getContext('2d', { willReadFrequently: true }); x.drawImage(font, 0, 0);
	const d = x.getImageData(0, 0, 128, 128).data;
	for (let i = 0; i < 256; i++) { let w = 0; for (let a = 0; a < 8; a++) for (let b = 0; b < 8; b++) if (d[(((i >> 4) * 8 + b) * 128 + (i & 15) * 8 + a) * 4 + 3]) w = a + 1; glyph[i] = i === 32 ? 3 : w; }
}
const textWide = (s, k) => [...s].reduce((n, c) => n + (glyph[c.charCodeAt(0)] + 1) * k, 0) - k;
const tint = {};
function inked(color) { if (tint[color]) return tint[color]; const c = document.createElement('canvas'); c.width = c.height = 128; const x = c.getContext('2d'); x.drawImage(font, 0, 0); x.globalCompositeOperation = 'source-in'; x.fillStyle = color; x.fillRect(0, 0, 128, 128); return tint[color] = c; }
/** k = size of one pixel of the font. */
function text(s, x, y, k, color = CREAM, shadow = true) {
	g.imageSmoothingEnabled = false;
	for (const pass of shadow ? [1, 0] : [0]) { let at = x; for (const c of s) { const i = c.charCodeAt(0); if (i > 126) throw new Error('no such letter: ' + c + ' in ' + s); g.drawImage(inked(pass ? '#0d0906' : color), (i & 15) * 8, (i >> 4) * 8, 8, 8, at + pass * k, y + pass * k, 8 * k, 8 * k); at += (glyph[i] + 1) * k; } }
}
const centered = (s, x, w, y, k, color) => text(s, x + Math.round((w - textWide(s, k)) / 2 / k) * k, y, k, color);
function wrap(s, k, w) { const out = ['']; for (const word of s.split(' ')) { const last = out[out.length - 1], next = last ? last + ' ' + word : word; if (textWide(next, k) <= w) out[out.length - 1] = next; else out.push(word); } return out; }

// ---- wood and brass
/** A frame like the one of the menus around x, y, w, h (the inside). */
function frame(x, y, w, h, b = 20, shadow = 12) {
	if (shadow) px(x - b + shadow, y - b + shadow, w + 2 * b, h + 2 * b, 'rgba(8,4,2,.55)');
	px(x - b - U, y - b, w + 2 * b + 2 * U, h + 2 * b, OUT); px(x - b, y - b - U, w + 2 * b, h + 2 * b + 2 * U, OUT);
	for (let yy = 0; yy < h + 2 * b; yy += U) for (let xx = 0; xx < w + 2 * b;) {
		const n = (2 + rnd() * 9 | 0) * U, edge = yy < U ? 3 : yy >= h + 2 * b - U ? -4 : 0, s = [0, 0, 0, -1, 1, -1.6][rnd() * 6 | 0];
		px(x - b + xx, y - b + yy, Math.min(n, w + 2 * b - xx), U, tone('#5b3620', edge + s)); xx += n;
	}
	px(x - b, y - b, U, h + 2 * b, tone('#5b3620', 2)); px(x + w + b - U, y - b, U, h + 2 * b, tone('#5b3620', -4));
	px(x - 2 * U, y - 2 * U, w + 4 * U, h + 4 * U, OUT); px(x - U, y - U, w + 2 * U, h + 2 * U, BRASS); px(x - U, y - U, w + 2 * U, U, LIGHT); px(x - U, y + h, w + 2 * U, U, DARK);
}
/** Dark plate with a brass line, for writing. */
function plate(x, y, w, h) { px(x + 8, y + 8, w, h, 'rgba(8,4,2,.5)'); px(x - U, y, w + 2 * U, h, OUT); px(x, y - U, w, h + 2 * U, OUT); px(x, y, w, h, DARK); px(x, y, w, U, LIGHT); px(x, y, U, h, BRASS); px(x + U, y + U, w - 2 * U, h - 2 * U, WALL); px(x + U, y + U, w - 2 * U, U, '#0f0a07'); }
/** Cuts the middle (or fx, fy) out of a photo so that it fills the place. */
function cover(img, x, y, w, h, fx = .5, fy = .5, zoom = 1, from) {
	const a = from || { x: 0, y: 0, w: img.width, h: img.height }, s = Math.min(a.w / w, a.h / h) / zoom, sw = w * s, sh = h * s;
	g.imageSmoothingEnabled = true; g.imageSmoothingQuality = 'high';
	g.drawImage(img, a.x + (a.w - sw) * fx, a.y + (a.h - sh) * fy, sw, sh, x, y, w, h);
}
const BAYER = [0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5];
/** Shade made of small squares, darker towards one side. from, to: 0 to 1, how dark. */
function shade(x, y, w, h, dir, dark = .78, S = 8) {
	for (let b = 0; b < h; b += S) for (let a = 0; a < w; a += S) {
		const p = dir === 'left' ? 1 - a / w : dir === 'right' ? a / w : dir === 'top' ? 1 - b / h : b / h, v = Math.pow(p, 1.25) * dark, step = 1 / 7, low = Math.floor(v / step), up = (v / step - low) * 16 > BAYER[(b / S % 4) * 4 + a / S % 4] ? 1 : 0;
		const alpha = (low + up) * step; if (alpha > 0) px(x + a, y + b, S, S, `rgba(16,9,5,${Math.min(.95, alpha)})`);
	}
}
async function sprite(src, x, y, k) { const i = await load(src), s = Math.min(i.width, i.height); g.imageSmoothingEnabled = false; g.drawImage(i, 0, 0, i.width, s === i.width ? s : i.height, x, y, 16 * k * (i.width > s ? i.width / i.height : 1), 16 * k); }
async function badge(src, x, y, k) { const n = 16 * k + 2 * U * 3; frame(x + 12, y + 12, n - 24 + 8, n - 24 + 8, 12, 8); px(x + 12, y + 12, n - 16, n - 16, WALL); await sprite(src, x + 12 + (n - 16 - 16 * k) / 2, y + 12 + (n - 16 - 16 * k) / 2, k); }

// ---- one poster
async function poster(p) {
	seed = 11 + p.id.length * 97 + p.id.charCodeAt(0);
	await fonts(p.font);
	const hero = await load(p.hero.src);
	const HH = p.hero.h || H; // with h the photo only fills the upper part, and a dark wall with a wooden beam lies below
	cover(hero, 0, 0, W, HH, p.hero.fx, p.hero.fy, p.hero.zoom);
	for (const s of p.shade || [['top', .8, 420]]) { const [dir, dark, size] = s; if (dir === 'left') shade(0, 0, size, H, dir, dark); else if (dir === 'right') shade(W - size, 0, size, H, dir, dark); else if (dir === 'top') shade(0, 0, W, size, dir, dark); else shade(0, H - size, W, size, dir, dark); }
	if (HH < H) {
		for (let y = HH; y < H; y += 32) for (let x = 0, n = y / 32 % 2 * 64; x < W; n = 0) { const w = 128 - n; px(x, y, w, 32, tone('#241810', [0, 0, .5, -.5][rnd() * 4 | 0])); px(x, y, w, U, tone('#241810', 1.4)); px(x, y + 28, w, U, tone('#241810', -3)); px(x + w - U, y, U, 32, tone('#241810', -3)); x += w; }
		for (let i = 0; i < 5; i++) px(0, HH + 24 + i * 8, W, 8, 'rgba(8,4,2,' + (.5 - i * .1) + ')');
		px(0, HH - 8, W, 32, OUT); for (let y = 0; y < 24; y += U) for (let x = 0; x < W;) { const n = (4 + rnd() * 14 | 0) * U; px(x, HH - 4 + y, n, U, tone('#5b3620', (y === 0 ? 3 : y === 20 ? -4 : 0) + [0, 0, -1, 1][rnd() * 4 | 0])); x += n; } px(0, HH + 4, W, U, BRASS);
	}
	// pictures in frames
	for (const c of p.pics || []) {
		const img = await load(c.src);
		if (c.menu) { const m = c.menu, k = c.h ? c.h / m.h : c.w ? c.w / m.w : c.scale || 1, w = Math.round(m.w * k), h = Math.round(m.h * k); px(c.x + 12, c.y + 12, w, h, 'rgba(8,4,2,.55)'); g.imageSmoothingEnabled = k !== 1; g.imageSmoothingQuality = 'high'; g.drawImage(img, m.x, m.y, m.w, m.h, c.x, c.y, w, h); c.w = w; c.h = h; }
		else { frame(c.x, c.y, c.w, c.h, c.b || 16); cover(img, c.x, c.y, c.w, c.h, c.fx, c.fy, c.zoom, c.from); }
		if (c.cap) { const k = c.k || 3, w = textWide(c.cap, k) + 40, x = c.x + Math.round((c.w - w) / 2 / U) * U, y = c.y + c.h - (c.menu ? 4 : 12); plate(x, y, w, 8 * k + 24); centered(c.cap, x, w, y + 14, k, LIGHT); }
	}
	// facts
	if (p.facts) {
		const f = p.facts, k = f.k || 4, icon = f.icon || 3, row = f.row || 68, w = f.w, x = f.x, y = f.y, inner = w - 16 * icon - 76;
		const lines = f.list.map(([i, s]) => wrap(s, k, inner)), hs = lines.map(l => Math.max(row, l.length * 9 * k + 5 * k)), h = hs.reduce((a, b) => a + b, 0) + 24;
		frame(x, y, w, h, 16); px(x, y, w, h, WALL);
		let at = y + 12;
		for (let i = 0; i < f.list.length; i++) {
			if (i) px(x + 24, at - 2, w - 48, U, LINE);
			await sprite(f.list[i][0], x + 28, at + Math.round((hs[i] - 16 * icon) / 2), icon);
			const top = at + Math.round((hs[i] - lines[i].length * 9 * k + k) / 2);
			lines[i].forEach((l, n) => text(l, x + 16 * icon + 52, top + n * 9 * k, k, n ? CREAM : CREAM));
			at += hs[i];
		}
	}
	for (const s of p.texts || []) (s.center ? (x, y) => centered(s.s, x, s.center, y, s.k || 4, s.color) : (x, y) => text(s.s, x, y, s.k || 4, s.color))(s.x, s.y);
	for (const s of p.sprites || []) await sprite(s.src, s.x, s.y, s.k);
	// title
	const T = p.title; if (T) {
		let x = T.x ?? 88, y = T.y ?? 84; const size = T.size || 16;
		if (T.icon) { const k = Math.round(size * 7 / 16) ; await badge(T.icon, x - 8, y - 12, k); x += 16 * k + 48; }
		if (T.center) x = Math.round((W - lettersWide(T.s, size)) / 2 / U) * U;
		letters(T.s, x, y, size, T.gold);
		if (T.sub) { const k = T.subK || 5, sy = y + 7 * size + Math.round(size * .55 / U) * U + 24; if (T.center) centered(T.sub, 0, W, sy, k, CREAM); else text(T.sub, x, sy, k, CREAM); }
	}
	// the frame around everything, with brass corners
	const B = 28; g.save(); g.beginPath(); g.rect(0, 0, W, H); g.rect(B, B, W - 2 * B, H - 2 * B); g.clip('evenodd'); frame(B, B, W - 2 * B, H - 2 * B, B, 0); g.restore();
	for (const [a, b] of [[8, 8], [W - 24, 8], [8, H - 24], [W - 24, H - 24]]) { px(a - U, b - U, 24, 24, OUT); px(a, b, 16, 16, BRASS); px(a, b, 16, U, LIGHT); px(a, b, U, 16, LIGHT); px(a, b + 12, 16, U, DARK); px(a + 4, b + 4, 8, 8, DARK); px(a + 4, b + 4, 4, 4, '#5f4519'); }
	// small name below
	if (p.foot) { const s = p.foot, w = lettersWide('9LB PaCK', 4) + textWide(s, 3) + 76, at = p.footAt || (HH < H ? 'beam' : 'right'), x = at === 'left' ? B + 28 : W - B - w - 28, y = at === 'beam' ? HH - 20 : at === 'top' ? B + 24 : H - B - 64; plate(x, y, w, 48); letters('9LB PaCK', x + 20, y + 8, 4, 3); text(s, x + 52 + lettersWide('9LB PaCK', 4), y + 13, 3, DIM); }
	document.title = 'done';
}
poster(SPEC).catch(e => { document.title = 'error'; document.body.innerHTML = '<pre style="font-size:30px;color:red">' + e.stack + '</pre>'; });
