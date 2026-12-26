// The six workers with four faces each, their marking stick, the glow on ores they leave behind, and the pictures of their menu.
// Skins are 128x64: a normal player skin on the left half, the extra parts of WorkerModel.java on the right. Keep the numbers the same there.
module.exports = k => {
	const { texture, item, text, tone, hex, pick, rnd } = k;

	// ---- people ----
	const LOOKS = {
		miner: { skin: '#cf9871', hair: '#3b2a1f', eye: '#5a4030', shirt: '#77838f', legs: '#3f5674', boots: '#3f2c1d', hat: '#d2a035', glove: '#8a6a42' },
		lumberjack: { skin: '#e3b08a', hair: '#8f4d25', eye: '#4c7a55', shirt: '#b03c2d', legs: '#4c4338', boots: '#5a3c22', hat: '#41603f', glove: '#7a5230' },
		gardener: { skin: '#dba57d', hair: '#a9572b', eye: '#5b8a4a', shirt: '#eadfc4', legs: '#6b5138', boots: '#466a49', hat: '#dfbf6c', glove: '#c9b184' },
		navvy: { skin: '#b97a53', hair: '#2f221a', eye: '#3f3226', shirt: '#d9d0bb', legs: '#655a47', boots: '#4a3522', hat: '#736a59', glove: '#6e4b2c' },
		shepherd: { skin: '#e8c09f', hair: '#d9d3c7', eye: '#5a86a8', shirt: '#55738f', legs: '#6d6355', boots: '#4d3a28', hat: '#6a5139', glove: '#a58a63' },
		mason: { skin: '#835437', hair: '#1f1814', eye: '#33241a', shirt: '#95918a', legs: '#6f6c67', boots: '#443a31', hat: '#e2dbca', glove: '#a08e78' },
	};
	/** The six sides of a box in the picture, the way the game unfolds it. */
	const sides = (u, v, w, h, d) => ({ right: [u, v + d, d, h], front: [u + d, v + d, w, h], left: [u + d + w, v + d, d, h], back: [u + 2 * d + w, v + d, w, h], top: [u + d, v, w, d], bottom: [u + d + w, v, w, d] });
	/** Paints a box: paint(x, y, side, w, h) gives a colour or nothing. */
	const box = (g, b, paint) => { for (const [n, [x, y, w, h]] of Object.entries(sides(...b))) for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) { const c = paint(i, j, n, w, h); if (c) g.set(x + i, y + j, c); } };
	/** Cloth: lighter on top, darker towards the hem and at the sides, with soft folds. */
	const cloth = (h, s = 0) => { const fold = [...Array(12)].map(() => pick([0, 0, -1, 1, 0])); return (i, j, n, w, hh) => tone(h, s + (n == 'top' ? 2 : n == 'bottom' ? -4 : 1 - j * 3 / hh) + (n == 'back' ? -.5 : 0) + (n == 'right' || n == 'left' ? -.8 : 0) + fold[(i * 3 + (n == 'back' ? 5 : 0)) % 12] * .7 + (rnd() < .16 ? pick([-1, 1]) : 0)); };
	const HEAD = [0, 0, 8, 8, 8], HAIR = [32, 0, 8, 8, 8], BODY = [16, 16, 8, 12, 4], JACKET = [16, 32, 8, 12, 4], ARMS = [[40, 16, 4, 12, 4], [32, 48, 4, 12, 4]], SLEEVES = [[40, 32, 4, 12, 4], [48, 48, 4, 12, 4]], LEGS = [[0, 16, 4, 12, 4], [16, 48, 4, 12, 4]], PANTS = [[0, 32, 4, 12, 4], [0, 48, 4, 12, 4]];
	const BRIM = [64, 0, 12, 1, 12], CROWN = [64, 13, 8, 3, 8], PEAK = [96, 18, 8, 1, 4], LAMP = [96, 13, 3, 3, 2], NOSE = [112, 0, 2, 2, 1], BEARD = [64, 25, 8, 5, 1], BRAID = [110, 32, 2, 6, 2], SCARF = [64, 48, 9, 2, 5], POUCH = [96, 38, 2, 4, 3], SACK = [64, 32, 9, 10, 6], KNOT = [96, 32, 3, 2, 3];

	const face = (g, look, mood, L) => {
		const skin = mood == 'angry' ? tone(L.skin, 0).map((c, i) => i == 0 ? Math.min(255, c * 1.07) : i < 3 ? c * .86 : c) : hex(L.skin), at = (x, y, c) => g.set(8 + x, 8 + y, c), brow = tone(L.hair, look == 'shepherd' ? -3 : -1), dark = tone(skin, -6), bearded = look == 'lumberjack' || look == 'shepherd';
		box(g, HEAD, (i, j, n) => tone(skin, n == 'bottom' ? -5 : (n == 'front' ? (i == 0 || i == 7 ? -1 : 0) : -1.2) + (j > 5 ? -1 : j < 2 ? 1 : 0) + (rnd() < .12 ? -.6 : 0)));
		// Hair at the sides and the back, short in front of the ears.
		box(g, HEAD, (i, j, n) => { const low = n == 'back' ? 6 : n == 'right' ? (i < 3 ? 6 : i < 6 ? 4 : 3) : n == 'left' ? (i > 4 ? 6 : i > 1 ? 4 : 3) : n == 'front' ? 2 : n == 'top' ? 9 : 0; return j < low ? tone(L.hair, pick([0, -1, 1, -2, 0]) - (j > 4 ? 1 : 0)) : 0; });
		g.set(2, 12, tone(skin, -3)); g.set(20, 12, tone(skin, -3));
		// Eyes, brows, mouth and cheeks are what a mood changes.
		const white = '#f4efe4', lid = tone(skin, -3);
		at(1, 4, mood == 'annoyed' ? lid : white); at(2, 4, tone(L.eye, mood == 'annoyed' ? -4 : 0)); at(5, 4, tone(L.eye, mood == 'annoyed' ? -4 : 0)); at(6, 4, mood == 'annoyed' ? lid : white);
		if (mood == 'happy') { [1, 2, 5, 6].forEach(x => at(x, 2, tone(L.hair, 0))); at(1, 3, brow); at(2, 2, brow); at(5, 2, brow); at(6, 3, brow); at(1, 5, '#e08f78'); at(6, 5, '#e08f78'); }
		if (mood == 'calm') [1, 2, 5, 6].forEach(x => at(x, 3, brow));
		if (mood == 'annoyed') { at(1, 3, brow); at(2, 3, brow); at(5, 2, brow); at(6, 2, brow); at(5, 3, tone(skin, -1)); at(6, 3, tone(skin, -1)); at(2, 5, dark); }
		if (mood == 'angry') { at(1, 2, brow); at(2, 3, brow); at(5, 3, brow); at(6, 2, brow); at(3, 3, dark); at(4, 3, dark); at(1, 5, '#d4614a'); at(6, 5, '#d4614a'); }
		box(g, NOSE, (i, j, n) => tone(skin, n == 'top' ? 2 : n == 'bottom' ? -5 : n == 'front' ? (j ? 0 : 2) : -3));
		const lips = '#8a3b2c', teeth = '#f0e8d8', open = '#4a1a14';
		const mouth = (x, y) => { if (mood == 'happy') { g.set(x + 2, y, lips); g.set(x + 3, y, teeth); g.set(x + 4, y, teeth); g.set(x + 5, y, lips); g.set(x + 3, y + 1, lips); g.set(x + 4, y + 1, lips); } if (mood == 'calm') { g.set(x + 3, y, lips); g.set(x + 4, y, lips); } if (mood == 'annoyed') { g.set(x + 2, y + 1, lips); g.set(x + 3, y, lips); g.set(x + 4, y, lips); g.set(x + 5, y, lips); } if (mood == 'angry') { g.set(x + 2, y + 1, open); g.set(x + 3, y, open); g.set(x + 4, y, open); g.set(x + 5, y + 1, open); g.set(x + 3, y + 1, teeth); g.set(x + 4, y + 1, teeth); } };
		if (look == 'navvy' || look == 'miner') for (let i = 0; i < 8; i++) for (let j = 6; j < 8; j++) if ((i + j) % 2 == 0 || j == 7) at(i, j, tone(skin, -3));
		mouth(8, 14);
		if (look == 'miner') { [1, 2, 3, 4, 5, 6].forEach(x => at(x, 6, tone(L.hair, pick([0, 1])))); at(1, 7, tone(L.hair, 0)); at(6, 7, tone(L.hair, 0)); if (mood == 'happy') { at(3, 7, teeth); at(4, 7, teeth); } else { at(3, 7, mood == 'calm' ? lips : open); at(4, 7, mood == 'calm' ? lips : open); } at(6, 5, tone(skin, -6)); at(0, 4, tone(skin, -7)); at(1, 1, tone(skin, -6)); }
		if (look == 'gardener') { [[1, 5], [6, 5], [2, 5]].forEach(([x, y]) => at(x, y, mood == 'angry' ? '#d4614a' : '#e39a7c')); at(5, 5, tone(skin, -2)); at(0, 4, tone(L.hair, 0)); at(7, 4, tone(L.hair, 0)); }
		if (bearded) { box(g, BEARD, (i, j, n, w) => n == 'front' && ((j == 4 && (i < 2 || i > 5)) || (j == 3 && (i < 1 || i > 6))) ? 0 : tone(L.hair, (n == 'front' ? 1 - j * .8 : -3) + ((i * 7 + j * 3) % 4 == 0 ? -2 : 0) + pick([0, 0, 1, -1]))); [1, 2, 5, 6].forEach(x => at(x, 5, tone(L.hair, x == 1 || x == 6 ? -1 : 1))); [0, 7].forEach(x => { at(x, 4, tone(L.hair, -1)); at(x, 5, tone(L.hair, -2)); }); box(g, HEAD, (i, j, n) => (n == 'right' && i > 4 || n == 'left' && i < 3) && j > 3 ? tone(L.hair, pick([0, -1, -2])) : 0); mouth(65, 27); }
	};

	const clothes = (g, look, L) => {
		const shirt = look == 'lumberjack' ? (() => { const c = cloth(L.shirt); return (i, j, n, w, h) => { const a = i % 4 == 1, b = j % 4 == 2; return a && b ? tone('#3a1712', 0) : a || b ? tone(L.shirt, -5) : i % 4 == 3 || j % 4 == 0 ? tone(L.shirt, 2) : c(i, j, n, w, h); }; })() : cloth(L.shirt);
		box(g, BODY, shirt);
		ARMS.forEach((a, m) => { const rolled = ['navvy', 'miner', 'mason'].includes(look) ? 6 : 9, skin = cloth(L.skin); box(g, a, (i, j, n, w, h) => n == 'bottom' ? tone(L.glove, -2) : n == 'top' || j < rolled ? shirt(i, j, n, w, h) : j > 9 && ['miner', 'lumberjack', 'gardener', 'mason'].includes(look) ? tone(L.glove, j == 10 ? 1 : -1) : tone(L.skin, (n == 'back' ? -2 : 0) + (rnd() < .2 ? -1 : 0) - (j - rolled) * .2)); box(g, SLEEVES[m], (i, j, n) => n != 'top' && n != 'bottom' && (j == rolled - 1 || j == rolled - 2) ? tone(L.shirt, j == rolled - 1 ? -3 : 2) : 0); });
		const legs = cloth(L.legs), boots = cloth(L.boots);
		LEGS.forEach((b, m) => { box(g, b, (i, j, n, w, h) => n == 'bottom' ? tone(L.boots, -5) : n == 'top' || j < 8 ? legs(i, j, n, w, h) : j == 11 ? tone(L.boots, -6) : boots(i, j - 8, n, w, 4)); box(g, PANTS[m], (i, j, n) => n == 'top' || n == 'bottom' ? 0 : j == 8 ? tone(L.boots, 3) : j == 11 ? tone(L.boots, -4) : n == 'front' && j == 10 ? tone(L.boots, i % 2 ? 4 : 1) : 0); });
		// A patch on one knee: these trousers have seen work.
		if (look != 'gardener') for (let i = 0; i < 3; i++) for (let j = 0; j < 3; j++) g.set(4 + i, 24 + j, tone(L.legs, i == 0 || j == 0 ? 4 : 2));
		const jacket = paint => box(g, JACKET, paint), front = (x, y, c) => g.set(20 + x, 36 + y, c), leather = '#7a4c2b';
		const belt = (y, c = leather, buckle = '#d6b15c') => { box(g, JACKET, (i, j, n) => n != 'top' && n != 'bottom' && j == y ? tone(c, n == 'front' ? 0 : -2) : 0); front(3, y, tone(buckle, 1)); front(4, y, tone(buckle, -2)); };
		if (look == 'miner') { const c = cloth(L.legs, 1); jacket((i, j, n, w, h) => n == 'front' ? (j >= 4 && i > 0 && i < 7 || j > 8 || j < 4 && (i == 1 || i == 6) ? c(i, j, n, w, h) : 0) : n == 'back' ? (j > 6 || (i == 1 + (j >> 1) || i == 6 - (j >> 1)) ? c(i, j, n, w, h) : 0) : n == 'top' ? (i == 1 || i == 6 ? tone(L.legs, 2) : 0) : n == 'bottom' ? 0 : j > 7 ? c(i, j, n, w, h) : 0); front(1, 4, '#e2c069'); front(6, 4, '#e2c069'); for (let i = 2; i < 6; i++) { front(i, 6, tone(L.legs, 4)); front(i, 8, tone(L.legs, -4)); } belt(10); }
		if (look == 'lumberjack') { jacket((i, j, n) => (n == 'front' || n == 'back') && (i == 1 || i == 6) || n == 'top' && (i == 1 || i == 6) ? tone(leather, n == 'back' ? -1 : (j % 3 == 0 ? 2 : 0)) : 0); belt(10); front(1, 9, '#d6b15c'); front(6, 9, '#d6b15c'); }
		if (look == 'gardener') { const a = cloth('#668f4e'); jacket((i, j, n, w, h) => n == 'front' ? (j >= 3 && i > 0 && i < 7 || j > 6 || j < 3 && (i == 1 || i == 6) ? a(i, j, n, w, h) : 0) : n == 'top' ? (i == 1 || i == 6 ? tone('#668f4e', 2) : 0) : n == 'back' ? (j == 7 || j == 8 && (i == 3 || i == 4) || j == 9 && (i == 2 || i == 5) || j < 7 && (i == 1 || i == 6) ? tone('#668f4e', -1) : 0) : n == 'bottom' ? 0 : j > 6 ? a(i, j, n, w, h) : 0); for (let i = 2; i < 6; i++) { front(i, 8, tone('#668f4e', 4)); front(i, 11, tone('#668f4e', -4)); } front(3, 7, '#e8c14c'); front(4, 6, '#d8604f'); front(3, 6, '#5a9a4a'); front(5, 7, '#f1ead6'); LEGS.forEach(b => box(g, b, (i, j, n, w, h) => n != 'top' && n != 'bottom' && j < 4 && n != 'back' ? a(i, j + 8, n, w, 12) : 0)); }
		if (look == 'navvy') { const c = cloth('#74502f'); jacket((i, j, n, w, h) => n == 'bottom' ? 0 : n == 'front' ? (i < 3 || i > 4 || j > 4 ? (j < 2 && i > 1 && i < 6 ? 0 : c(i, j, n, w, h)) : 0) : c(i, j, n, w, h)); [5, 7, 9].forEach(j => front(3, j, '#d6b15c')); for (let j = 0; j < 12; j++) front(4, Math.max(5, j), tone('#74502f', -5)); front(1, 7, tone('#74502f', -5)); front(2, 7, tone('#74502f', -5)); [[3, 0], [4, 0], [2, 0], [5, 0], [3, 1], [4, 1], [3, 2]].forEach(([x, y], n) => front(x, y, tone('#b23a30', n % 3 - 1))); belt(11); }
		if (look == 'shepherd') { const wool = (i, j, n) => tone('#e6ddc8', (n == 'top' ? 1 : -j * .25) + ((i * 5 + j * 3) % 4 == 0 ? -3 : (i + j * 2) % 5 == 0 ? 2 : 0) + pick([0, 0, -1])); jacket((i, j, n) => n == 'bottom' ? 0 : n == 'front' && (i == 3 || i == 4) ? (j > 8 ? wool(i, j, n) : 0) : j == 11 && (i + 1) % 3 == 0 && n != 'top' ? 0 : wool(i, j, n)); belt(9, '#5d4630'); }
		if (look == 'mason') { const c = cloth('#94623a'); jacket((i, j, n, w, h) => n == 'front' ? (j > 1 && (i > 0 && i < 7 || j > 5) ? c(i, j, n, w, h) : 0) : n == 'back' ? (j == 6 || j < 6 && (i == j || i == 7 - j) ? tone('#94623a', -2) : 0) : n == 'top' ? (i == 1 || i == 6 ? tone('#94623a', 0) : 0) : n == 'bottom' ? 0 : j > 5 ? c(i, j, n, w, h) : 0); LEGS.forEach(b => box(g, b, (i, j, n, w, h) => n == 'front' && j < 6 ? c(i, j + 4, n, w, 12) : 0)); belt(7); [[2, 4], [5, 10], [1, 9], [4, 3], [6, 6]].forEach(([x, y]) => front(x, y, '#cfc8ba')); for (let n = 0; n < 26; n++) g.set(rnd() * 16 | 0, 20 + rnd() * 12 | 0, tone('#b8b2a6', pick([0, -2]))); }
	};

	const things = (g, look, L) => {
		// The hair sticks out below the hat.
		if (look != 'mason') box(g, HAIR, (i, j, n) => { const low = n == 'back' ? (look == 'gardener' ? 7 : 6) : n == 'right' ? (i < 4 ? 5 : 0) : n == 'left' ? (i > 3 ? 5 : 0) : 0; return j > 2 && j < low && (i * 3 + j) % 5 ? tone(L.hair, pick([1, 0, 2, -1])) : 0; });
		const straw = (i, j) => tone(L.hat, ((i + j) % 2 ? 1 : -1) + ((i * 3 + j) % 7 == 0 ? -2 : 0) + pick([0, 0, 1]));
		if (look == 'gardener') {
			box(g, BRIM, (i, j, n, w, h) => n == 'top' || n == 'bottom' ? tone(L.hat, (Math.max(Math.abs(i - 5.5), Math.abs(j - 5.5)) | 0) % 2 * 2 - 1 + ((i + j) % 3 == 0 ? -1 : 0) - (n == 'bottom' ? 5 : 0) + (i == 0 || j == 0 || i == 11 || j == 11 ? 2 : 0)) : tone(L.hat, -3));
			box(g, CROWN, (i, j, n) => n != 'top' && n != 'bottom' && j == 2 ? tone('#4f7a43', n == 'front' ? 1 : -1) : straw(i, j));
			[[0, 1, '#d8604f'], [1, 0, '#d8604f'], [1, 2, '#d8604f'], [2, 1, '#d8604f'], [3, 2, '#5a9a4a'], [1, 1, '#e8c14c']].forEach(([x, y, c]) => g.set(72 + x, 21 + y, c));
		} else if (look == 'shepherd') {
			box(g, BRIM, (i, j, n) => tone(L.hat, n == 'top' ? (i == 0 || j == 0 || i == 11 || j == 11 ? 3 : pick([0, 0, 1, -1])) : n == 'bottom' ? -5 : -2));
			box(g, CROWN, (i, j, n) => n != 'top' && n != 'bottom' && j == 2 ? tone('#2f2318', pick([0, 1])) : tone(L.hat, n == 'top' ? (Math.abs(i - 3.5) < 1 ? -3 : 1) : 1 - j + pick([0, 0, -1, 1])));
			g.set(87, 23, '#e8e2d2'); g.set(87, 22, '#e8e2d2'); g.set(87, 21, '#c9beab');
		} else if (look == 'miner') {
			box(g, CROWN, (i, j, n) => n == 'top' ? tone(L.hat, (i == 3 || i == 4 ? 4 : 1) - Math.abs(i - 3.5) * .4) : n == 'bottom' ? tone(L.hat, -8) : tone(L.hat, j == 2 ? -5 : 2 - j * 1.4 + ((n == 'front' || n == 'back') && (i == 3 || i == 4) ? 2 : 0) + (rnd() < .1 ? -3 : 0)));
			box(g, PEAK, (i, j, n) => tone(L.hat, n == 'top' ? (j == 0 ? 3 : 0) : n == 'bottom' ? -7 : -3));
			box(g, LAMP, (i, j, n) => n == 'front' ? (i == 1 && j == 1 ? '#fffbe0' : i == 1 || j == 1 ? '#ffe28a' : tone('#8d8f92', 2)) : tone('#8d8f92', n == 'top' ? 3 : -3));
			// Scratches from low ceilings.
			g.set(74, 14, tone(L.hat, -6)); g.set(75, 15, tone(L.hat, -6)); g.set(82, 21, tone(L.hat, -6));
		} else if (look == 'navvy') {
			const tweed = (i, j, n) => tone(L.hat, ((i + j) % 2 ? 1 : -1) + ((i * 2 + j) % 5 == 0 ? 2 : 0) + (n == 'bottom' ? -6 : 0));
			box(g, CROWN, (i, j, n) => n == 'top' && (i == 3 && j == 3 || i == 4 && j == 4 || i == 3 && j == 4 || i == 4 && j == 3) ? tone(L.hat, -5) : n != 'top' && n != 'bottom' && j == 2 ? tone(L.hat, -6) : tweed(i, j, n));
			box(g, PEAK, (i, j, n) => n == 'top' ? tone(L.hat, j == 3 ? -3 : (i + j) % 2 ? 0 : -2) : tone(L.hat, -6));
		} else if (look == 'lumberjack') box(g, CROWN, (i, j, n) => n == 'top' ? tone(L.hat, (i % 2 ? 1 : -2) + (Math.hypot(i - 3.5, j - 3.5) < 1.2 ? 4 : 0)) : n == 'bottom' ? tone(L.hat, -7) : j > 0 ? tone('#5c8058', (i % 2 ? 1 : -2) + (j == 2 ? -1 : 1)) : tone(L.hat, i % 2 ? 1 : -2));
		else box(g, CROWN, (i, j, n) => n == 'top' ? tone(L.hat, ((i + j) % 4 == 0 ? -2 : 0) + pick([0, 0, 1])) : n == 'bottom' ? tone(L.hat, -7) : j == 2 ? tone(L.hat, -4) : tone(L.hat, (i % 3 == 0 ? -2 : 0) + 1 - j * .5));
		box(g, BRAID, (i, j, n) => j == 4 && n != 'top' && n != 'bottom' ? tone('#d8604f', 0) : tone(L.hair, (n == 'top' ? 1 : j % 2 ? 1 : -2) + (i ? -1 : 0)));
		const wrap = look == 'mason' ? '#bd5f40' : '#46759c';
		box(g, SCARF, (i, j, n) => tone(wrap, n == 'bottom' ? -5 : (j ? -2 : 1) + ((i + j) % 3 == 0 ? 2 : 0) + pick([0, 0, -1])));
		box(g, POUCH, (i, j, n) => look == 'gardener' && n == 'top' ? pick(['#5a9a4a', '#e8c14c', '#d8604f']) : tone('#7a4c2b', n == 'top' ? 2 : n == 'bottom' ? -5 : j == 0 ? 3 : j == 1 ? -3 : pick([0, -1, 1])));
		if (look != 'gardener') g.set(100, 43, '#d6b15c');
		box(g, SACK, (i, j, n, w) => tone('#a88a5c', (n == 'top' ? 2 : n == 'bottom' ? -5 : 1 - j * .35) + ((i + j) % 2 ? .6 : -.6) + ((i * 3 + j * 2) % 7 == 0 ? -2 : 0) + (n != 'top' && n != 'bottom' && (i == 0 || i == w - 1) ? -2 : 0)));
		for (let i = 0; i < 3; i++) for (let j = 0; j < 3; j++) g.set(88 + i, 41 + j, tone('#8b5a35', i == 0 || j == 0 ? 2 : 0));
		box(g, KNOT, (i, j, n) => n == 'top' ? tone('#a88a5c', (i + j) % 2 ? 3 : -3) : j ? tone('#6e4f2c', 0) : tone('#a88a5c', 1));
	};

	for (const [look, L] of Object.entries(LOOKS)) for (const mood of ['happy', 'calm', 'annoyed', 'angry']) texture('entity/workers', `${look}_${mood}`, 128, 64, g => {
		// Clothes first and always in the same order, so the grain is the same with every face.
		clothes(g, look, L); things(g, look, L); face(g, look, mood, L);
	});
	// The miner's lamp alone, for the layer that shines in the dark.
	texture('entity/workers', 'lamp', 128, 64, g => box(g, LAMP, (i, j, n) => n == 'front' ? (i == 1 && j == 1 ? '#fffbe0' : i == 1 || j == 1 ? '#ffe28a' : '#7a5a20') : 0));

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
