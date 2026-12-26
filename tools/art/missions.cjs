// Secret missions, the home sign, the town stone and the rubber duck.
module.exports = k => {
	const { tone, hex, pick, rnd } = k, ID = 'season:block/';
	const box = (from, to, faces, extra) => ({ from, to, faces, ...extra });
	/** All six sides (or the ones named) with one texture, laid out by the place in the block. */
	const all = (t, sides = 'north south east west up down') => Object.fromEntries(sides.split(' ').map(s => [s, { texture: '#' + t }]));
	const shift = (els, dz, dy = 0) => els.map(e => ({ ...e, from: [e.from[0], e.from[1] + dy, e.from[2] + dz], to: [e.to[0], e.to[1] + dy, e.to[2] + dz], ...(e.rotation ? { rotation: { ...e.rotation, origin: [e.rotation.origin[0], e.rotation.origin[1] + dy, e.rotation.origin[2] + dz] } } : {}) }));

	/** Writes down where every side takes its picture from, as the game would do it, but never outside of the texture: parts that stick out of the block would show something else. */
	const laid = els => els.map(e => { const [a, b] = [e.from, e.to], d = { up: [a[0], a[2], b[0], b[2]], down: [a[0], 16 - b[2], b[0], 16 - a[2]], north: [16 - b[0], 16 - b[1], 16 - a[0], 16 - a[1]], south: [a[0], 16 - b[1], b[0], 16 - a[1]], west: [a[2], 16 - b[1], b[2], 16 - a[1]], east: [16 - b[2], 16 - b[1], 16 - a[2], 16 - a[1]] };
		const slide = (lo, hi) => { const by = lo < 0 ? -lo : hi > 16 ? 16 - hi : 0; return [Math.max(0, lo + by), Math.min(16, hi + by)].map(v => Math.round(v * 100) / 100); };
		return { ...e, faces: Object.fromEntries(Object.entries(e.faces).map(([n, f]) => { if (f.uv) return [n, f]; const [u0, v0, u1, v1] = d[n], [x0, x1] = slide(u0, u1), [y0, y1] = slide(v0, v1); return [n, { ...f, uv: [x0, y0, x1, y1] }]; })) }; });

	// ---- home sign: a small walnut board under a shingle roof, with a brass nameplate ----
	const TILE = '#a2513a';
	k.texture('block', 'home_sign_wood', 16, 16, g => k.veneer(g, k.WALNUT));
	k.texture('block', 'home_sign_frame', 16, 16, g => { k.veneer(g, '#5f3820'); for (let x = 0; x < 16; x++) for (const y of [3, 12]) if (rnd() < .5) g.set(x, y, tone('#5f3820', 2)); });
	k.texture('block', 'home_sign_front', 16, 16, g => {
		// Upright boards, darker where the roof and the frame throw their shadow, with an engraved line around the plate.
		g.rect(0, 0, 16, 16, (x, y) => tone('#8a5530', (x % 5 == 0 ? -4 : x % 5 == 1 ? 1 : 0) + (y < 5 ? -3 : y == 5 ? -1 : 0) + (x < 2 || x > 14 ? -2 : 0) + (rnd() < .2 ? pick([-1, 1]) : 0)));
		[[4, 9], [12, 7], [7, 12]].forEach(([x, y]) => { g.set(x, y, tone('#5a3219', 0)); g.set(x + 1, y, tone('#5a3219', 1)); });
	});
	k.texture('block', 'home_sign_brass', 16, 16, g => {
		k.metal(g, k.BRASS);
		// The plate is 12 wide and 5 high: bright above, dark below, a fine engraved frame and a screw in each corner.
		g.rect(0, 0, 12, 5, (x, y) => tone(k.BRASS, (y == 0 ? 5 : y == 4 ? -4 : 2 - y) + (x == 0 ? 2 : x == 11 ? -3 : 0) + ((x + y * 2) % 7 == 0 ? 1 : 0)));
		[[0, 0], [11, 0], [0, 4], [11, 4]].forEach(([x, y]) => g.set(x, y, tone('#7a5a22', y ? -1 : 1)));
	});
	k.texture('block', 'home_sign_roof', 16, 16, g => {
		// Rows of overlapping shingles, every one a little different.
		for (let row = 0; row < 6; row++) for (let i = -1; i < 6; i++) { const s = pick([-2, -1, 0, 0, 1, 2]), x0 = i * 3 + (row & 1) * 2; g.rect(x0, row * 3, 3, 3, (x, y) => tone(TILE, s + (y == 0 ? 2 : y == 2 ? -4 : 0) + (x == 2 ? -2 : 0))); }
	});
	const sign = laid([
		box([1.5, 3.5, 14.7], [14.5, 12.6, 15.7], { ...all('wood', 'south east west up down'), north: { texture: '#front' } }),
		box([.8, 2.4, 14.1], [15.2, 3.8, 16], all('frame')),
		box([.8, 3.8, 14.1], [2.1, 12, 16], all('frame')), box([13.9, 3.8, 14.1], [15.2, 12, 16], all('frame')),
		// The gable below the roof.
		box([2.1, 12, 14.5], [13.9, 13.2, 15.8], all('frame')), box([4.6, 13.2, 14.5], [11.4, 14.3, 15.8], all('frame')), box([6.6, 14.3, 14.5], [9.4, 15.2, 15.8], all('frame')),
		box([-.5, 14.9, 13.1], [8.1, 16, 16], { ...all('roof', 'north south up down'), west: { texture: '#frame' }, up: { texture: '#roof', uv: [0, 0, 9, 3], rotation: 0 } }, { rotation: { origin: [8, 15.8, 14.5], axis: 'z', angle: 22.5 } }),
		box([7.9, 14.9, 13.1], [16.5, 16, 16], { ...all('roof', 'north south up down'), east: { texture: '#frame' }, up: { texture: '#roof', uv: [7, 0, 16, 3], rotation: 0 } }, { rotation: { origin: [8, 15.8, 14.5], axis: 'z', angle: -22.5 } }),
		box([7.3, 15.3, 12.9], [8.7, 16.5, 16], all('brass')),
		box([2.6, 4.6, 14.2], [13.4, 9.4, 14.8], { north: { texture: '#brass', uv: [0, 0, 12, 5] }, ...all('brass', 'east west up down') }),
	]);
	const signTex = { particle: ID + 'home_sign_wood', wood: ID + 'home_sign_wood', frame: ID + 'home_sign_frame', front: ID + 'home_sign_front', brass: ID + 'home_sign_brass', roof: ID + 'home_sign_roof' };
	const post = laid([
		box([7, 0, 9], [9, 13.6, 11], all('frame')), box([6.4, 0, 8.4], [9.6, 1.2, 11.6], all('wood')),
		box([6.6, 10.4, 8.7], [9.4, 11.4, 11.3], all('brass')), box([6.6, 4.4, 8.7], [9.4, 5.4, 11.3], all('brass')),
	]);
	k.put(k.A + 'models/block/home_sign_post.json', { parent: 'minecraft:block/block', textures: signTex, elements: [...shift(sign, -7), ...post] });
	k.put(k.A + 'models/item/home_sign.json', { parent: 'minecraft:block/block', gui_light: 'front', textures: signTex, elements: shift(sign, -7, -1.4), display: {
		gui: { rotation: [12, 205, 0], scale: [.92, .92, .92] }, ground: { translation: [0, 2, 0], scale: [.4, .4, .4] }, fixed: { rotation: [0, 0, 0], scale: [.9, .9, .9] },
		thirdperson_righthand: { rotation: [10, 200, 0], translation: [0, 2.5, 1], scale: [.45, .45, .45] }, firstperson_righthand: { rotation: [0, 200, 0], translation: [0, 2, 0], scale: [.55, .55, .55] }, firstperson_lefthand: { rotation: [0, 160, 0], translation: [0, 2, 0], scale: [.55, .55, .55] } } });
	const turned = { north: 0, east: 90, south: 180, west: 270 }, turn = (y, m) => ({ model: ID + m, ...(y ? { y } : {}) });
	k.block('home_sign', 'Home Sign', {
		model: { parent: 'minecraft:block/block', textures: signTex, elements: sign }, item: k.itemModel('item/home_sign'),
		states: { variants: Object.fromEntries(Object.entries(turned).flatMap(([f, y]) => [[`facing=${f},wall=true`, turn(y, 'home_sign')], [`facing=${f},wall=false`, turn(y, 'home_sign_post')]])) },
		recipe: { pattern: ['PPP', 'PCP', ' S '], key: { P: '#minecraft:planks', C: 'minecraft:copper_ingot', S: 'minecraft:stick' } },
	});

	// ---- town stone: a small monument with a brass plate and a compass rose on top ----
	const STONE = '#a7a39a', DARK = '#7f7d78', MOSS = '#6f8a45';
	k.texture('block', 'town_stone', 16, 16, g => {
		// Dressed stone in courses, each block with a light upper and a dark lower edge.
		g.rect(0, 0, 16, 16, (x, y) => { const row = y >> 2, cut = (x + (row & 1) * 4) % 8; return tone(STONE, (y % 4 == 0 ? 2 : y % 4 == 3 ? -4 : 0) + (cut == 0 ? -3 : cut == 1 ? 1 : 0) + (rnd() < .35 ? pick([-1, 1, -2]) : 0)); });
	});
	k.texture('block', 'town_stone_smooth', 16, 16, g => g.rect(0, 0, 16, 16, (x, y) => tone('#b8b4aa', Math.round(1.4 * Math.sin(x * .7 + y * .3)) + (rnd() < .3 ? pick([-1, 1]) : 0))));
	k.texture('block', 'town_stone_base', 16, 16, g => {
		g.rect(0, 0, 16, 16, () => tone(DARK, rnd() < .4 ? pick([-2, -1, 1]) : 0));
		// A crack, and moss where the rain runs down.
		let y = 6; for (let x = 2; x < 9; x++) { g.set(x, y, tone(DARK, -5)); y += pick([-1, 0, 1]); }
		for (let i = 0; i < 46; i++) { const x = rnd() * 16 | 0, v = 15 - (rnd() * rnd() * 5 | 0); g.set(x, v, tone(MOSS, pick([-3, -1, 0, 1, 2]))); }
	});
	k.texture('block', 'town_stone_moss', 16, 16, g => g.rect(0, 0, 16, 16, () => tone(MOSS, pick([-4, -2, -1, 0, 1, 2, 3]))));
	k.texture('block', 'town_stone_plate', 16, 16, g => {
		g.rect(0, 0, 16, 16, (x, y) => tone(k.BRASS, x == 0 || y == 0 ? 5 : x == 15 || y == 15 ? -5 : x == 1 || y == 1 ? -3 : x == 14 || y == 14 ? 2 : Math.round(1.4 * Math.sin((x + y) * .5)) + (rnd() < .12 ? 1 : 0)));
		[[2, 2], [13, 2], [2, 13], [13, 13]].forEach(([x, y]) => { g.set(x, y, tone('#6b4d1b', 0)); g.set(x, y - 1, tone(k.BRASS, 5)); });
	});
	k.texture('block', 'town_stone_top', 16, 16, g => {
		g.rect(0, 0, 16, 16, (x, y) => tone('#b8b4aa', (x < 1 || y < 1 ? 2 : x > 14 || y > 14 ? -3 : 0) + (rnd() < .3 ? pick([-1, 1]) : 0)));
		// A compass rose let into the stone: north, on the side of the plate, is red.
		const c = 7.5; g.rect(0, 0, 16, 16, (x, y) => { const d = Math.hypot(x - c, y - c); return d < 6.4 && d > 5.4 ? tone(k.BRASS, x + y < 13 ? 3 : -2) : d <= 5.4 ? tone('#8d897f', rnd() < .3 ? -1 : 0) : g.get(x, y); });
		for (let i = 0; i < 6; i++) { const wide = i < 2 ? 1 : i < 4 ? .6 : 0; for (let s = -1; s <= 1; s++) if (Math.abs(s) <= wide) { const t = 2 - s * 2 - i / 3; g.set(7 + (s > 0 ? 1 : s < 0 ? 0 : 0), 7 - i, tone(k.RED, t)); g.set(8, 7 - i, tone(k.RED, t - 4)); g.set(7, 8 + i, tone(k.BRASS, t + 1)); g.set(8, 8 + i, tone(k.BRASS, t - 3)); } if (i < 5) { g.set(7 - i, 7, tone(k.BRASS, 3)); g.set(7 - i, 8, tone(k.BRASS, -3)); g.set(8 + i, 7, tone(k.BRASS, 2)); g.set(8 + i, 8, tone(k.BRASS, -4)); } }
		g.rect(7, 7, 2, 2, (x, y) => tone('#f0d48a', x + y ? -2 : 2));
	});
	const corner = (x, z) => box([x, 3.2, z], [x + 2.2, 12.8, z + 2.2], all('smooth', 'north south east west'));
	k.block('town_stone', 'Town Stone', {
		tool: 'pickaxe', states: 'facing',
		model: { parent: 'minecraft:block/block', textures: { particle: ID + 'town_stone', stone: ID + 'town_stone', smooth: ID + 'town_stone_smooth', base: ID + 'town_stone_base', moss: ID + 'town_stone_moss', plate: ID + 'town_stone_plate', top: ID + 'town_stone_top' }, elements: laid([
			box([0, 0, 1], [16, 2, 15], { ...all('base', 'north south east west down'), up: { texture: '#smooth' } }), box([.9, 2, 1.9], [15.1, 3.2, 14.1], all('smooth', 'north south east west up')),
			box([2.2, 3.2, 3.6], [13.8, 12.8, 12.4], all('stone', 'north south east west')),
			corner(1.4, 2.8), corner(12.4, 2.8), corner(1.4, 11), corner(12.4, 11),
			box([1, 12.8, 2.4], [15, 14.2, 13.6], all('smooth')), box([2, 14.2, 3.4], [14, 15.6, 12.6], { ...all('smooth', 'north south east west'), up: { texture: '#top', uv: [0, 0, 16, 16] } }),
			box([3.7, 4.2, 3.1], [12.3, 11.8, 3.7], { north: { texture: '#plate', uv: [0, 0, 16, 16] }, ...all('plate', 'east west up down') }),
			// Moss that has grown over the steps.
			box([10.8, 1.6, .8], [14.9, 2.3, 2.1], all('moss')), box([13.7, 3, 1.7], [15.3, 3.6, 4.6], all('moss')), box([-.1, .9, 9.6], [.6, 2.2, 13.8], all('moss')), box([1.2, 3, 12.9], [4.6, 3.5, 14.3], all('moss')),
		]) },
		recipe: { pattern: [' C ', 'SRS', 'SSS'], key: { S: 'minecraft:stone_bricks', C: 'minecraft:compass', R: 'minecraft:copper_ingot' } },
	});

	// ---- rubber duck ----
	const YELLOW = ['#b86a18', '#d58a1e', '#e9a526', '#f4b930', '#fac83c', '#ffd64f', '#ffe270', '#fff0a4'].map(c => hex(c)), BEAK = '#e8752a', duckTone = s => YELLOW[Math.max(0, Math.min(7, Math.round(s)))];
	k.texture('block', 'rubber_duck', 16, 16, g => g.rect(0, 0, 16, 16, (x, y) => {
		// By height: warm shadow below, light above, and a soft shine on the round parts.
		const h = 15 - y, s = h < 5 ? h * .95 + .4 : h < 6 ? 3.4 : Math.min(5.6, 3.4 + (h - 5) * .7);
		return duckTone(s + (x == 6 || x == 7 && h > 6 ? 1 : 0) - (x > 10 ? .6 : 0));
	}));
	k.texture('block', 'rubber_duck_top', 16, 16, g => g.rect(0, 0, 16, 16, (x, y) => duckTone(6.6 - Math.hypot(x - 6.5, y - 6.5) / 2.6)));
	k.texture('block', 'rubber_duck_wing', 16, 16, g => g.rect(0, 0, 16, 16, (x, y) => duckTone([2, 4, 3.4][(y + (x >> 1)) % 3] + (x < 9 ? .6 : 0))));
	k.texture('block', 'rubber_duck_face', 16, 16, g => {
		// Two pictures of 5x5: the side of the head with one eye, and the front with both.
		const skin = (x0, w) => g.rect(x0, 0, w, 5, (x, y) => duckTone(6 - y * .7 - (x == 0 ? .8 : 0)));
		skin(0, 5); skin(5, 5); skin(10, 5);
		const eye = (x, y) => { g.set(x, y, hex('#1b1410')); g.set(x, y + 1, hex('#3a2a18')); };
		eye(3, 1); g.set(2, 1, hex('#fff6d8')); g.set(1, 3, hex('#f59a3c')); g.set(2, 3, hex('#f59a3c'));
		eye(6, 1); eye(8, 1); eye(11, 1); g.set(12, 1, hex('#fff6d8')); g.set(13, 3, hex('#f59a3c')); g.set(12, 3, hex('#f59a3c'));
	});
	k.texture('block', 'rubber_duck_beak', 16, 16, g => g.rect(0, 0, 16, 16, (x, y) => tone(BEAK, y % 4 == 0 ? 3 : y % 4 == 3 ? -4 : (x % 5 == 0 ? 1 : 0) - (y % 4 == 2 ? 1 : 0))));
	const round = { ...all('side', 'north south east west'), up: { texture: '#top' }, down: { texture: '#side', uv: [4, 15, 12, 16] } };
	const duck = laid([
		box([5, 0, 5.8], [11, 1, 12], round), box([4.5, 1, 5.2], [11.5, 4.4, 12.4], round), box([5.1, 1.2, 4.5], [10.9, 4, 5.2], round), box([5.2, 4.4, 6.6], [10.8, 5.2, 11.8], round),
		box([6.2, 3.2, 12.4], [9.8, 5, 13.3], round), box([6.8, 4.6, 12.8], [9.2, 6, 14], round, { rotation: { origin: [8, 4.8, 13], axis: 'x', angle: 22.5 } }),
		box([3.9, 1.9, 7], [4.5, 4, 11.4], { ...all('wing') }), box([11.5, 1.9, 7], [12.1, 4, 11.4], { ...all('wing') }), box([3.9, 2.9, 11.4], [4.5, 4.4, 12.6], all('wing')), box([11.5, 2.9, 11.4], [12.1, 4.4, 12.6], all('wing')),
		box([6, 4, 4], [10, 5, 7.4], round),
		box([5.4, 4.8, 3.2], [10.6, 9, 8.2], { ...round, west: { texture: '#face', uv: [10, 0, 15, 5] }, east: { texture: '#face', uv: [0, 0, 5, 5] }, north: { texture: '#face', uv: [5, 0, 10, 5] } }),
		box([6, 9, 3.8], [10, 9.6, 7.6], round), box([5.9, 5.2, 8.2], [10.1, 8.5, 8.8], round),
		box([6.3, 6.1, 1.4], [9.7, 6.8, 3.3], all('beak')), box([6.7, 5.4, 1.9], [9.3, 6.1, 3.3], all('beak')),
	]);
	const duckTex = { particle: ID + 'rubber_duck', side: ID + 'rubber_duck', top: ID + 'rubber_duck_top', wing: ID + 'rubber_duck_wing', face: ID + 'rubber_duck_face', beak: ID + 'rubber_duck_beak' };
	k.put(k.A + 'models/block/rubber_duck_floating.json', { parent: 'minecraft:block/block', textures: duckTex, elements: shift(duck, 0, 11.4) });
	k.block('rubber_duck', 'Rubber Duck', {
		tool: null, model: { parent: 'minecraft:block/block', textures: duckTex, elements: duck, display: {
			gui: { rotation: [22, 215, 0], translation: [0, 3.2, 0], scale: [1.15, 1.15, 1.15] }, ground: { translation: [0, 3, 0], scale: [.6, .6, .6] }, head: { translation: [0, 14.2, 0] }, fixed: { translation: [0, 3, 0], scale: [.9, .9, .9] },
			thirdperson_righthand: { rotation: [60, 200, 0], translation: [0, 3.5, 1.5], scale: [.6, .6, .6] }, firstperson_righthand: { rotation: [0, 205, 0], translation: [0, 5, 0], scale: [.7, .7, .7] }, firstperson_lefthand: { rotation: [0, 155, 0], translation: [0, 5, 0], scale: [.7, .7, .7] } } },
		states: { variants: Object.fromEntries(Object.entries(turned).flatMap(([f, y]) => [[`facing=${f},waterlogged=false`, turn(y, 'rubber_duck')], [`facing=${f},waterlogged=true`, turn(y, 'rubber_duck_floating')]])) },
		recipe: { ingredients: ['minecraft:slime_ball', 'minecraft:yellow_dye', 'minecraft:orange_dye'], count: 2 },
	});
	// The home and the town must not be lost to a monster.
	for (const b of ['home_sign', 'town_stone']) for (const t of ['wither_immune', 'dragon_immune']) k.tag('minecraft', 'block/' + t, 'season:' + b);

	// ---- the phone ----
	k.appIcon('missions', '#6d2a2c', g => {
		// A hat pulled down, dark glasses, a high collar.
		const SKIN = '#e0a878', COAT = '#c8a468', HAT = '#3b3434';
		g.disc(15.5, 15.5, 7, (x, y) => tone(SKIN, x < -3 ? 1 : x > 4 ? -3 : 0));
		g.rect(9, 10, 14, 3, tone(SKIN, -4));
		g.rect(10, 13, 5, 4, (x, y) => tone('#16181d', x == 1 && y < 2 ? 14 : y == 0 ? 4 : 0)); g.rect(17, 13, 5, 4, (x, y) => tone('#16181d', x == 1 && y < 2 ? 14 : y == 0 ? 4 : 0)); g.rect(15, 14, 2, 1, tone('#16181d', 2)); g.set(9, 13, tone('#16181d', 1)); g.set(22, 13, tone('#16181d', 1));
		g.rect(14, 19, 4, 1, tone('#a8623f', 0));
		g.rect(10, 3, 12, 7, (x, y) => tone(HAT, (y == 0 ? 4 : 1) - (x > 8 ? 3 : x < 2 ? 1 : 0) - (x == 5 && y < 2 ? 4 : 0))); g.rect(11, 2, 4, 1, tone(HAT, 3)); g.rect(17, 2, 4, 1, tone(HAT, 1));
		g.rect(10, 8, 12, 2, (x, y) => tone(k.RED, y ? -4 : 0)); g.rect(6, 10, 20, 2, (x, y) => tone(HAT, y ? -4 : x < 12 ? 4 : 1)); g.set(5, 11, tone(HAT, -3)); g.set(26, 11, tone(HAT, -4));
		for (let y = 0; y < 9; y++) for (let x = 5 - Math.min(3, y); x < 27 + Math.min(3, y); x++) if (y > 2 || Math.abs(x - 15.5) > 5 - y) g.set(x, 21 + y, tone(COAT, (x < 12 ? 1 : x > 20 ? -3 : 0) - (y > 6 ? 2 : 0) - (Math.abs(Math.abs(x - 15.5) - (6 - y * .7)) < .8 ? 4 : 0)));
		g.rect(8, 18, 3, 5, (x, y) => tone(COAT, 2 - x)); g.rect(21, 18, 3, 5, (x, y) => tone(COAT, -1 - x));
		g.rect(14, 24, 4, 6, (x, y) => tone(k.RED, x == 0 ? 1 : x == 3 ? -4 : -1));
	});
	k.appIcon('home', '#3f6a4b', g => {
		// A cottage with a red roof, a lit window and smoke.
		for (let y = 0; y < 9; y++) for (let x = 15 - y - 2; x <= 16 + y + 2; x++) g.set(x, 6 + y, tone(TILE, (y % 3 == 0 ? 2 : y % 3 == 2 ? -4 : 0) + (x > 16 ? -3 : 1) + ((x + (y / 3 | 0) * 2) % 4 == 0 ? -2 : 0)));
		g.rect(21, 5, 3, 6, (x, y) => tone('#8a7a6c', (y % 2 ? -2 : 1) - x)); g.rect(20, 4, 5, 1, tone('#8a7a6c', 3));
		[[22, 2, 1.3], [24, 1, 1]].forEach(([x, y, r]) => g.disc(x, y, r, tone('#e9e4da', 0)));
		g.rect(8, 15, 16, 12, (x, y) => tone(k.CREAM, (y == 0 ? -6 : 0) - (x > 13 ? 2 : 0) + (rnd() < .15 ? -1 : 0))); g.rect(8, 15, 1, 12, tone(k.WALNUT, 0)); g.rect(23, 15, 1, 12, tone(k.WALNUT, -3)); g.rect(8, 20, 16, 1, tone(k.WALNUT, -1));
		g.rect(11, 18, 5, 9, (x, y) => tone(k.WALNUT, (x == 0 || y == 0 ? 3 : x % 2 ? -1 : 0) - (x == 4 ? 3 : 0))); g.set(14, 23, tone(k.BRASS, 4));
		g.rect(18, 17, 4, 5, (x, y) => tone(k.WALNUT_DARK, 0)); g.rect(18, 18, 4, 3, (x, y) => tone('#ffcf62', y == 0 ? 2 : -y)); g.rect(20, 18, 1, 3, tone(k.WALNUT_DARK, 1));
		g.rect(5, 27, 22, 2, (x, y) => tone('#5f8f45', y ? -4 : pick([0, 2, 1]))); g.disc(6.5, 25, 1.8, () => tone('#4f7d3b', pick([-1, 1, 2]))); g.disc(25.5, 25.5, 1.6, () => tone('#4f7d3b', pick([-1, 0, 2])));
	});
	k.texture('gui/missions', 'envelope', 72, 52, g => {
		// A closed envelope with a wax seal, lying a little askew on nothing.
		const P = '#e2d3ab';
		g.rect(4, 6, 64, 42, (x, y) => tone(P, (x < 1 || y < 1 ? 3 : x > 62 || y > 40 ? -5 : 0) + (rnd() < .1 ? -1 : 0)));
		for (let x = 0; x < 64; x++) { const d = Math.abs(x - 31.5), y = 28 - d * .82; for (let s = 0; s < 3; s++) g.set(4 + x, Math.round(6 + y + s), tone(P, [-2, -7, -4][s])); const low = 24 + d * .55; if (d > 7) g.set(4 + x, Math.round(6 + 41 - (41 - low) * .92), tone(P, -3)); }
		for (let y = 0; y < 26; y++) for (let x = Math.ceil(y * 1.22) + 1; x < 63 - y * 1.22; x++) if (g.get(4 + x, 7 + y)) g.set(4 + x, 7 + y, tone(P, 2 - y / 9 + (rnd() < .08 ? -1 : 0)));
		g.disc(36, 32, 8.4, tone('#7d1f1a', -3)); g.disc(35.5, 31, 8, (x, y) => tone('#b5352a', x + y < -5 ? 3 : x + y > 6 ? -4 : 0)); [[28, 34], [43, 27], [40, 39]].forEach(([x, y]) => g.disc(x, y, 2.2, tone('#a22e24', 0)));
		g.disc(35.5, 31, 5.6, (x, y) => tone('#9c2b22', Math.hypot(x, y) > 4.6 ? (x + y > 0 ? 3 : -4) : 0));
		// The seal shows an eye.
		for (let x = -4; x <= 4; x++) { const h = Math.round(2.4 * Math.sqrt(1 - x * x / 18)); g.set(35 + x, 31 - h, tone('#d9685a', 0)); g.set(35 + x, 31 + h, tone('#6e1a15', 0)); } g.disc(35, 31, 1.2, tone('#e98a78', 0));
	});
	k.texture('gui/missions', 'clip', 9, 22, g => {
		// A paper clip of brass wire.
		const wire = (x, y, s) => g.set(x, y, tone(k.BRASS, s));
		for (let y = 3; y < 19; y++) { wire(1, y, 3); if (y > 1) wire(7, y > 17 ? 17 : y, -2); } for (let y = 6; y < 16; y++) wire(5, y, 1); for (let y = 5; y < 15; y++) wire(3, y, y > 13 ? 0 : -1);
		[[2, 1], [3, 0], [4, 0], [5, 0], [6, 1]].forEach(([x, y], i) => wire(x, y + 1, 4 - i)); [[2, 19], [3, 20], [4, 20], [5, 19]].forEach(([x, y], i) => wire(x, y - 1, -i)); wire(4, 16, 0); wire(4, 4, 3); wire(1, 2, 2); wire(7, 2, 0);
	});
	k.texture('gui/missions', 'map', 160, 160, g => {
		// Old paper: spots, folds, and an edge that has seen better days.
		const spots = [...Array(6)].map(() => [rnd() * 160, rnd() * 160, 10 + rnd() * 26, rnd() < .5 ? -1 : 1]);
		const edge = [...Array(4)].map(() => { let v = 2; return [...Array(160)].map(() => v = Math.max(0, Math.min(4, v + pick([-1, 0, 0, 0, 1])))); });
		g.rect(0, 0, 160, 160, (x, y) => {
			const d = Math.min(x - edge[0][y], y - edge[1][x], 159 - x - edge[2][y], 159 - y - edge[3][x]);
			if (d < 0) return 0;
			let s = d == 0 ? -9 : d < 3 ? -5 + d : d < 8 ? -1 : 0;
			for (const [a, b, r, w] of spots) { const q = Math.hypot(x - a, y - b) / r; if (q < 1) s += w * (q > .86 ? -.9 : .5); }
			if (x == 53 || x == 107 || y == 53 || y == 107) s -= 2.4; if (x == 54 || x == 108 || y == 54 || y == 108) s += 1.6;
			return tone('#dcc997', s + (rnd() < .16 ? pick([-1, 1]) : 0));
		});
	});
	k.texture('gui/missions', 'rose', 25, 25, g => {
		const I = '#6a4524', c = 12;
		for (let a = 0; a < 200; a++) { const r = 8.6; g.set(Math.round(c + r * Math.cos(a / 31.8)), Math.round(c + r * Math.sin(a / 31.8)), tone(I, 3)); }
		for (let i = 0; i <= 11; i++) { const w = i < 8 ? (8 - i) / 3 : 0; for (let s = -Math.round(w); s <= Math.round(w); s++) { g.set(c + s, c - i, tone(k.RED, s < 0 ? 2 : -3)); if (i < 11) { g.set(c + s, c + i, tone(I, s < 0 ? 5 : -1)); g.set(c - i, c + s, tone(I, s < 0 ? 5 : -1)); g.set(c + i, c + s, tone(I, s < 0 ? 5 : -1)); } } }
		for (let i = 3; i < 6; i++) for (const [x, y] of [[1, 1], [1, -1], [-1, 1], [-1, -1]]) g.set(c + x * i, c + y * i, tone(I, 2));
		g.disc(c, c, 1.5, tone(k.BRASS, 3));
	});
	const house = (name, roof, wall) => k.texture('gui/missions', name, 13, 13, g => {
		for (let y = 0; y < 5; y++) for (let x = 6 - y - 1; x <= 6 + y + 1; x++) g.set(x, 1 + y, tone(roof, (y == 4 ? -4 : y ? 0 : 3) + (x > 6 ? -2 : 1)));
		g.rect(3, 6, 7, 5, (x, y) => tone(wall, (x > 4 ? -2 : 0) - (y == 0 ? 4 : 0))); g.rect(5, 8, 2, 3, tone(k.WALNUT, -1)); g.set(8, 8, hex('#ffcf62')); g.rect(9, 1, 1, 2, tone('#7b6a5c', 0));
		g.outline(hex('#2a1a0c'));
	});
	house('pin_friend', '#8c6a4a', '#d8c7a0'); house('pin_mine', '#c8412f', '#f3e6c4');
	k.texture('gui/missions', 'pin_town', 13, 13, g => {
		// A stone on two steps, with a red flag on top so that it is seen from afar.
		g.rect(1, 10, 10, 2, (x, y) => tone(DARK, (y ? -3 : 1) - (x > 7 ? 2 : 0))); g.rect(2, 9, 8, 1, tone(DARK, 3)); g.rect(3, 5, 6, 4, (x, y) => tone(STONE, (x == 0 ? 3 : x == 5 ? -4 : 1) - (y == 0 ? -2 : 0))); g.rect(4, 6, 4, 2, (x, y) => tone(k.BRASS, y ? -1 : 4));
		g.rect(5, 0, 1, 5, (x, y) => tone(k.WALNUT, 2 - y)); g.rect(6, 0, 5, 3, (x, y) => x == 4 && y == 1 ? 0 : tone(k.RED, (y == 0 ? 3 : y == 2 ? -3 : 0) - (x == 2 ? 2 : 0)));
		g.outline(hex('#2a1a0c'));
	});
	k.texture('gui/missions', 'arrow', 11, 11, g => { for (let y = 0; y < 10; y++) for (let x = -Math.floor(y / 2); x <= Math.floor(y / 2); x++) if (y < 7 || Math.abs(x) > (y - 6) * 1.5) g.set(5 + x, y, tone('#4d86c4', x < 0 ? 4 : x > 0 ? -3 : 1)); g.outline(hex('#14263c')); });
	k.texture('gui/missions', 'eye', 11, 11, g => {
		// A watching eye, for everything only this player sees.
		for (let x = 0; x < 11; x++) { const h = Math.round(3.4 * Math.sqrt(Math.max(0, 1 - (x - 5) ** 2 / 30))); for (let y = -h; y <= h; y++) g.set(x, 5 + y, Math.abs(y) == h ? tone(k.BRASS, y < 0 ? 4 : -2) : hex('#fff4d6')); }
		g.disc(5, 5, 2.2, (x, y) => tone('#4d86c4', y < 0 ? 2 : -2)); g.disc(5, 5, 1, hex('#101418')); g.set(4, 4, hex('#ffffff'));
	});

	k.text('key.season.missions_catch', 'Mission key: catch somebody');
};
