// Plates and board for race tracks, the track book, and the pictures of spleef, build battle and pig race.
module.exports = k => {
	const { tone, hex, pick, rnd } = k, ID = 'season:block/', round = v => Math.round(v * 1000) / 1000;
	const turned = { north: 0, east: 90, south: 180, west: 270 }, turn = (y, m) => ({ model: ID + m, ...(y ? { y } : {}) });
	const GREEN = '#3f7d3a', BLUE = '#2f5f92', CHALK = '#efe6cd', SLATE = '#2c3b36', NIGHT = '#231f1c';

	// ---- plates ----

	/** The brass rim of a plate with its light from the north-west, screws in the corners, and what is inside: 12 by 12. */
	const enamel = (name, colour, draw) => k.texture('block', name, 16, 16, g => {
		k.metal(g, k.BRASS);
		g.rect(1, 1, 14, 14, (x, y) => tone(k.BRASS, x == 0 || y == 0 ? 4 : x == 13 || y == 13 ? -5 : (x + y) % 5 == 0 ? 2 : rnd() < .2 ? -1 : 0));
		// The enamel lies a little deeper: a shadow above and at the left, a bright line where the light catches the lower edge.
		g.rect(2, 2, 12, 12, (x, y) => tone(colour, (y == 0 ? -5 : x == 0 ? -4 : y == 11 || x == 11 ? 2 : 1.6 - y * .28) + (rnd() < .16 ? pick([-1, 1]) : 0)));
		draw(g);
		for (const [x, y] of [[1, 1], [14, 1], [1, 14], [14, 14]]) { g.set(x, y, tone('#6b4d1b', 0)); }
	});
	const over = (g, x, y, c) => { const b = g.get(x, y); if (b) g.set(x, y, tone(b, c)); };
	/** An arrow head that points north, with its shadow below it. */
	const arrow = (g, y, wide, colour) => { for (let i = 0; i < wide; i++) for (const x of [7 - i, 8 + i]) { g.set(x, y + i, tone(colour, 1 - i * .7)); g.set(x, y + i + 1, tone(colour, -2 - i * .7)); over(g, x, y + i + 2, -4); } };
	enamel('races_start', GREEN, g => { arrow(g, 3, 5, CHALK); arrow(g, 7, 5, CHALK); });
	enamel('races_checkpoint', BLUE, g => { arrow(g, 3, 4, '#f0cf7a'); });
	enamel('races_finish', NIGHT, g => g.rect(2, 2, 12, 12, (x, y) => { const light = (x / 3 | 0) + (y / 3 | 0) & 1, in3 = [x % 3, y % 3]; return tone(light ? CHALK : NIGHT, (light ? 0 : 2) + (in3[1] == 0 ? 1.5 : in3[1] == 2 ? -1.5 : 0) + (y == 0 || x == 0 ? -4 : 0) + (rnd() < .2 ? -1 : 0)); }));
	k.texture('block', 'races_plate_side', 16, 16, g => k.metal(g, k.BRASS));
	k.texture('block', 'races_float', 16, 16, g => { k.boards(g, k.OAK); for (const x of [3, 12]) g.rect(x, 0, 1, 16, (i, y) => tone('#cfc3a0', y % 2 ? -3 : 1)); });

	// Ten digits, 4 by 6 pixels with a shadow, on the enamel they stand on. Two rows of five, 6 by 8 each.
	const DIGITS = ['.##.#..##..##..##..#.##.', '..#..##...#...#...#..###', '###....#..#..#..#...####', '###....#.##....#...####.', '#..##..##..#####...#...#', '#####...###....#...####.', '.##.#...###.#..##..#.##.', '####...#..#..#...#...#..', '.##.#..#.##.#..##..#.##.', '.##.#..#.###...#...#.##.'];
	k.texture('block', 'races_digits', 32, 32, g => {
		g.rect(0, 0, 32, 32, () => tone(BLUE, rnd() < .16 ? pick([-1, 1]) : 0));
		DIGITS.forEach((d, n) => { const X = n % 5 * 6, Y = (n / 5 | 0) * 8;
			[...d].forEach((c, i) => { if (c == '#') g.set(X + 1 + i % 4, Y + 1 + (i / 4 | 0) + 1, tone(BLUE, -5)); });
			[...d].forEach((c, i) => { if (c == '#') g.set(X + 1 + i % 4, Y + 1 + (i / 4 | 0), tone('#f8efd6', (i / 4 | 0) < 1 ? 1 : 0)); }); });
	});

	/** A plate, on the ground or swimming on two beams. */
	const plate = (name, wet) => {
		const y = wet ? 13.5 : 0, top = { texture: '#top' }, side = { texture: '#side' };
		const bar = (from, to, out) => ({ from: [from[0], y, from[1]], to: [to[0], y + 1.5, to[1]], faces: { up: { ...top, uv: [from[0], from[1], to[0], to[1]] }, down: side, ...Object.fromEntries('north south east west'.split(' ').map(s => [s, { ...side, uv: [s == 'north' || s == 'south' ? from[0] : from[1], 14, s == 'north' || s == 'south' ? to[0] : to[1], 15.5] }])) } });
		const els = [
			{ from: [2, y, 2], to: [14, y + 1, 14], faces: { up: { ...top, uv: [2, 2, 14, 14] }, down: { ...side, uv: [2, 2, 14, 14] } } },
			bar([1, 1], [15, 2]), bar([1, 14], [15, 15]), bar([1, 2], [2, 14]), bar([14, 2], [15, 14]),
		];
		if (wet) for (const x of [2.5, 10.5]) els.push({ from: [x, 11, .5], to: [x + 3, 13.5, 15.5], faces: { north: { texture: '#float', uv: [2, 2, 5, 4.5] }, south: { texture: '#float', uv: [2, 2, 5, 4.5] }, east: { texture: '#float', uv: [.5, 4, 15.5, 6.5] }, west: { texture: '#float', uv: [.5, 4, 15.5, 6.5] }, up: { texture: '#float', uv: [4, .5, 7, 15.5] }, down: { texture: '#float', uv: [4, .5, 7, 15.5] } } });
		return { parent: 'minecraft:block/block', ambientocclusion: false, textures: { particle: ID + 'races_plate_side', top: ID + name, side: ID + 'races_plate_side', float: ID + 'races_float' }, elements: els };
	};
	/** In the hand and in the inventory one looks at it from above, like at a sign. */
	const shown = { gui: { rotation: [58, 0, 0], translation: [0, 4, 0], scale: [1.05, 1.05, 1.05] }, ground: { translation: [0, 3, 0], scale: [.4, .4, .4] }, fixed: { rotation: [-90, 180, 0], translation: [0, 0, -7], scale: [1, 1, 1] },
		thirdperson_righthand: { rotation: [75, 45, 0], translation: [0, 2.5, 0], scale: [.4, .4, .4] }, firstperson_righthand: { rotation: [35, 10, 0], translation: [0, 5, 0], scale: [.5, .5, .5] }, firstperson_lefthand: { rotation: [35, 10, 0], translation: [0, 5, 0], scale: [.5, .5, .5] } };
	const plates = (name, title, recipe, states) => {
		k.put(k.A + `models/block/${name}_afloat.json`, plate(name, true));
		k.put(k.A + `models/item/${name}.json`, { parent: `season:block/${name}`, gui_light: 'front', display: shown });
		k.block(name, title, { model: plate(name, false), tool: 'pickaxe', item: k.itemModel(`item/${name}`), recipe,
			states: states || { variants: Object.fromEntries(Object.entries(turned).flatMap(([f, y]) => [[`facing=${f},waterlogged=false`, turn(y, name)], [`facing=${f},waterlogged=true`, turn(y, name + '_afloat')]])) } });
	};

	// Each digit is a thin tile on the plate; where it lies depends on whether there are two.
	const PLACE = { one: 6, ten: 3, unit: 8 };
	for (const [where, x] of Object.entries(PLACE)) for (let n = 0; n < 10; n++) for (const wet of [false, true]) {
		if (n == 0 && where != 'unit') continue;
		const y = (wet ? 13.5 : 0) + 1.02, u = n % 5 * 3, v = (n / 5 | 0) * 4, wide = 5;
		k.put(k.A + `models/block/races_digit_${where}_${n}${wet ? '_afloat' : ''}.json`, { textures: { digits: ID + 'races_digits', particle: ID + 'races_plate_side' }, ambientocclusion: false,
			elements: [{ from: [x - .5, y - .01, 6.6], to: [x - .5 + wide, y, 13.6], faces: { up: { texture: '#digits', uv: [u + .25, v + .25, u + .25 + wide / 2, v + 3.75] } } }] });
	}
	const parts = [];
	for (const [f, y] of Object.entries(turned)) for (const wet of ['false', 'true']) {
		const end = wet == 'true' ? '_afloat' : '', when = { facing: f, waterlogged: wet };
		parts.push({ when, apply: turn(y, 'races_checkpoint' + end) });
		for (let n = 1; n < 10; n++) {
			parts.push({ when: { ...when, number: '' + n }, apply: turn(y, `races_digit_one_${n}${end}`) });
			parts.push({ when: { ...when, number: [...Array(10)].map((_, i) => n * 10 + i).join('|') }, apply: turn(y, `races_digit_ten_${n}${end}`) });
		}
		for (let n = 0; n < 10; n++) parts.push({ when: { ...when, number: [...Array(9)].map((_, i) => (i + 1) * 10 + n).join('|') }, apply: turn(y, `races_digit_unit_${n}${end}`) });
	}
	plates('races_start', 'Race Start', { pattern: ['GCG', 'CSC'], key: { G: 'minecraft:green_dye', C: 'minecraft:copper_ingot', S: 'minecraft:smooth_stone' } });
	plates('races_checkpoint', 'Checkpoint', { pattern: ['BCB', 'CSC'], key: { B: 'minecraft:blue_dye', C: 'minecraft:copper_ingot', S: 'minecraft:smooth_stone' }, count: 4 }, { multipart: parts });
	plates('races_finish', 'Race Finish', { pattern: ['WCB', 'CSC'], key: { W: 'minecraft:white_dye', B: 'minecraft:black_dye', C: 'minecraft:copper_ingot', S: 'minecraft:smooth_stone' } });
	const about = (key, ...lines) => lines.forEach((s, i) => k.text(`${key}.about${i + 1}`, s));
	about('block.season.races_start', 'Everybody standing here can race together.', 'Right-click it, or link it with a track book.');
	about('block.season.races_checkpoint', 'Racers must come over these in order.', 'Fall down, and you are back at the last one.');
	about('block.season.races_finish', 'The end of the track. Without one', 'the start is the finish, too.');

	// ---- the board: 32 by 32 pixels, cut into four blocks ----

	k.texture('block', 'races_board_slate', 32, 32, g => {
		g.rect(0, 0, 32, 32, (x, y) => tone(SLATE, 1.5 * Math.sin(x * .21 + y * .13) + (rnd() < .25 ? pick([-1, 1]) : 0)));
		// Old chalk that somebody has wiped away with a sleeve.
		for (const [cx, cy, l] of [[9, 14, 8], [22, 20, 9], [13, 25, 7]]) for (let i = 0; i < l * 3; i++) { const x = cx + (rnd() - .5) * 2 * l | 0, y = cy + (rnd() - .5) * 4 + (x - cx) * .25 | 0; g.set(x, y, tone(SLATE, pick([2, 3, 3, 4]))); }
		// The shadow of the frame, and a chequered band below the name.
		g.rect(0, 0, 32, 32, (x, y) => { const c = g.get(x, y); return y == 9 || x == 3 ? tone(c, -5) : x == 4 || y == 10 ? tone(c, -2) : c; });
		for (let x = 3; x < 29; x++) for (let y = 7; y < 9; y++) g.set(x, y, tone((x + y) & 1 ? CHALK : NIGHT, y == 7 ? -3 : 0));
	});
	k.texture('block', 'races_board_wood', 32, 32, g => {
		k.veneer(g, k.WALNUT);
		g.rect(0, 0, 32, 32, (x, y) => tone(g.get(x, y), x == 1 || y == 0 ? 3 : x == 30 || y == 31 ? -4 : x == 2 || x == 29 || y == 7 || y == 28 ? -3 : 0));
	});
	k.texture('block', 'races_board_brass', 32, 32, g => {
		g.rect(0, 0, 32, 32, (x, y) => tone(k.BRASS, Math.round(1.6 * Math.sin((x + y) * .4)) + (y == 2 ? 5 : y == 6 ? -4 : y == 3 ? 2 : 0) + (x == 4 ? 3 : x == 27 ? -4 : 0) + (rnd() < .1 ? -1 : 0)));
		for (const x of [5, 26]) { g.set(x, 4, tone('#6b4d1b', -1)); g.set(x, 3, tone(k.BRASS, 6)); }
	});
	k.texture('block', 'races_board_chalk', 16, 16, g => { g.rect(0, 0, 16, 16, (x, y) => tone(x < 8 ? '#f4efe2' : '#d98a6a', (y & 3) == 0 ? 1 : (y & 3) == 3 ? -4 : rnd() < .3 ? -1 : 0)); });

	/** A box as one sees it who reads the board: x from the left, y from below, z from the front. Pictures lie on it by the place on the whole board. */
	const piece = (x0, y0, z0, x1, y1, z1, tex, front = tex) => ({ x0, y0, z0, x1, y1, z1, tex, front });
	const board = dz => [
		piece(3, 3.5, 14, 29, 25, 15.5, 'wood', 'slate'),
		piece(1, 2, 13, 3, 24.5, 16, 'wood'), piece(29, 2, 13, 31, 24.5, 16, 'wood'), piece(3, 2, 13, 29, 3.5, 16, 'wood'), piece(1, 24.5, 13, 31, 31, 16, 'wood'),
		piece(.5, 31, 12.6, 31.5, 32, 16, 'wood'),
		piece(4, 25.5, 12.75, 28, 29.8, 13, 'brass'),
		piece(.7, 1.7, 12.7, 3.3, 4, 13.6, 'brass'), piece(28.7, 1.7, 12.7, 31.3, 4, 13.6, 'brass'), piece(.7, 23.2, 12.7, 3.3, 25.2, 13.6, 'brass'), piece(28.7, 23.2, 12.7, 31.3, 25.2, 13.6, 'brass'),
		piece(9, 1.6, 11.4, 23, 2.4, 13, 'wood'), piece(10, 2.4, 11.9, 12.4, 3, 12.5, 'chalk'), piece(13, 2.4, 12.1, 14.5, 3, 12.7, 'chalk'), piece(18, 2.4, 11.7, 21.4, 3.5, 12.9, 'chalk'),
	].map(p => ({ ...p, z0: p.z0 + dz, z1: p.z1 + dz }));
	const legs = [piece(4, 0, 9, 6.5, 30, 10.5, 'wood'), piece(25.5, 0, 9, 28, 30, 10.5, 'wood'), piece(3.5, 0, 4.5, 7, 1.3, 13, 'wood'), piece(25, 0, 4.5, 28.5, 1.3, 13, 'wood')];
	const uv = v => round(Math.min(16, Math.max(0, v))), chalk = (p, faces) => Object.fromEntries(Object.entries(faces).map(([s, f]) => { const o = p.x0 > 15 ? 8 : 0; return [s, { ...f, uv: [o, 0, o + 4, 4] }]; }));
	/** The part of a piece inside one of the four blocks, or nothing. sx and sy are 0 or 16. */
	const cut = (p, sx, sy) => {
		// What sticks out at the sides belongs to the block next to it.
		const lo = (v, s) => s == 0 ? v : Math.max(v, 16), hi = (v, s) => s == 0 ? Math.min(v, 16) : v, x0 = lo(p.x0, sx), x1 = hi(p.x1, sx), y0 = lo(p.y0, sy), y1 = hi(p.y1, sy);
		if (x1 - x0 < .01 || y1 - y0 < .01) return [];
		const t = '#' + p.tex, faces = {
			north: { texture: '#' + p.front, uv: [uv(x0 / 2), uv(16 - y1 / 2), uv(x1 / 2), uv(16 - y0 / 2)] }, south: { texture: t, uv: [uv(16 - x1 / 2), uv(16 - y1 / 2), uv(16 - x0 / 2), uv(16 - y0 / 2)] },
			up: { texture: t, uv: [uv(x0 / 2), uv(p.z0 / 2), uv(x1 / 2), uv(p.z1 / 2)] }, down: { texture: t, uv: [uv(x0 / 2), uv(p.z0 / 2), uv(x1 / 2), uv(p.z1 / 2)] },
			west: { texture: t, uv: [uv(p.z0 / 2), uv(16 - y1 / 2), uv(p.z1 / 2), uv(16 - y0 / 2)] }, east: { texture: t, uv: [uv(p.z0 / 2), uv(16 - y1 / 2), uv(p.z1 / 2), uv(16 - y0 / 2)] } };
		// Nobody sees where the four parts meet.
		if (x0 == 16) delete faces.east; if (x1 == 16) delete faces.west; if (y0 == 16) delete faces.down; if (y1 == 16) delete faces.up;
		return [{ from: [16 - (x1 - sx), y0 - sy, p.z0].map(round), to: [16 - (x0 - sx), y1 - sy, p.z1].map(round), faces: p.tex == 'chalk' ? chalk(p, faces) : faces }];
	};
	const boardTex = { particle: ID + 'races_board_wood', wood: ID + 'races_board_wood', slate: ID + 'races_board_slate', brass: ID + 'races_board_brass', chalk: ID + 'races_board_chalk' }, onWall = board(0), onLegs = [...board(-7), ...legs], variants = {};
	for (const [half, sy] of [['lower', 0], ['upper', 16]]) for (const [right, sx] of [[false, 0], [true, 16]]) for (const wall of [true, false]) {
		const name = `races_board_${wall ? 'wall' : 'post'}_${half}_${right ? 'right' : 'left'}`;
		k.put(k.A + `models/block/${name}.json`, { parent: 'minecraft:block/block', ambientocclusion: false, textures: boardTex, elements: (wall ? onWall : onLegs).flatMap(p => cut(p, sx, sy)) });
		for (const [f, y] of Object.entries(turned)) variants[`facing=${f},half=${half},right=${right},wall=${wall}`] = turn(y, name);
	}
	// In the inventory: the whole thing at half its size.
	const half = v => round(v / 2);
	k.put(k.A + 'models/item/races_board.json', { parent: 'minecraft:block/block', gui_light: 'front', textures: boardTex, elements: onLegs.map(p => {
		const t = '#' + p.tex, faces = { north: { texture: '#' + p.front, uv: [uv(p.x0 / 2), uv(16 - p.y1 / 2), uv(p.x1 / 2), uv(16 - p.y0 / 2)] }, south: { texture: t, uv: [uv(16 - p.x1 / 2), uv(16 - p.y1 / 2), uv(16 - p.x0 / 2), uv(16 - p.y0 / 2)] }, up: { texture: t, uv: [uv(p.x0 / 2), 1, uv(p.x1 / 2), 3] }, down: { texture: t, uv: [uv(p.x0 / 2), 1, uv(p.x1 / 2), 3] }, west: { texture: t, uv: [1, uv(16 - p.y1 / 2), 3, uv(16 - p.y0 / 2)] }, east: { texture: t, uv: [1, uv(16 - p.y1 / 2), 3, uv(16 - p.y0 / 2)] } };
		return { from: [16 - half(p.x1), half(p.y0), half(p.z0) + 4].map(round), to: [16 - half(p.x0), half(p.y1), half(p.z1) + 4].map(round), faces: p.tex == 'chalk' ? chalk(p, faces) : faces };
	}), display: { gui: { rotation: [10, 208, 0], scale: [.92, .92, .92] }, ground: { translation: [0, 2, 0], scale: [.45, .45, .45] }, fixed: { rotation: [0, 0, 0], scale: [.95, .95, .95] }, thirdperson_righthand: { rotation: [10, 200, 0], translation: [0, 2.5, 1], scale: [.45, .45, .45] },
		firstperson_righthand: { rotation: [0, 200, 0], translation: [0, 2, 0], scale: [.55, .55, .55] }, firstperson_lefthand: { rotation: [0, 160, 0], translation: [0, 2, 0], scale: [.55, .55, .55] } } });
	k.block('races_board', 'Race Board', { states: { variants }, item: k.itemModel('item/races_board'), drops: false, recipe: { pattern: ['PCP', 'PBP', 'S S'], key: { P: '#minecraft:planks', C: 'minecraft:copper_ingot', B: 'minecraft:black_dye', S: 'minecraft:stick' } } });
	// Four blocks, one board: only the part that knows the times drops it.
	k.put(k.D + 'loot_table/blocks/races_board.json', { type: 'minecraft:block', pools: [{ rolls: 1, entries: [{ type: 'minecraft:item', name: 'season:races_board' }], conditions: [{ condition: 'minecraft:survives_explosion' }, { condition: 'minecraft:block_state_property', block: 'season:races_board', properties: { half: 'lower', right: 'false' } }] }] });
	about('block.season.races_board', 'Shows the best times of your nearest track.', 'Needs two by two blocks, on a wall or the ground.');
	for (const b of ['races_start', 'races_checkpoint', 'races_finish', 'races_board']) for (const t of ['wither_immune', 'dragon_immune']) k.tag('minecraft', 'block/' + t, 'season:' + b);

	// ---- items ----

	/** Letters of a picture to colours; a space or a dot stays empty. */
	const paint = (g, rows, colours, X = 0, Y = 0) => rows.forEach((r, y) => [...r].forEach((c, x) => { if (colours[c]) g.set(X + x, Y + y, colours[c]); }));
	const W = k.WALNUT, B = k.BRASS;
	k.texture('item', 'races_track_book', 16, 16, g => {
		const C = { o: hex('#23140a'), d: tone('#8c3a26', -5), r: tone('#8c3a26', 0), R: tone('#8c3a26', 3), s: tone('#8c3a26', -9), p: hex('#efe4c6'), q: hex('#c9b88e'), b: tone(B, 0), L: tone(B, 6), k: tone(B, -6), w: hex('#f6efdc'), n: hex('#2a2420'), g: hex('#5da84e'), G: hex('#7fce69') };
		paint(g, [
			'................',
			'...oooooooooo...',
			'..osLRRRRRRRLo..',
			'..osRRrrrrrrrdo.',
			'..osRrwnwnrrrdpo',
			'..osRrnwnwrrrdqo',
			'..osRrwnwnrrrdpo',
			'..osRrkrrrrrrdqo',
			'..osRrkrrrrggdpo',
			'..osRrkrrrgGrdbo',
			'..osRrrrggrrrdLo',
			'..osRrggrrrrrdko',
			'..osrgrrrrrrrdqo',
			'..osLdddddddLdpo',
			'...oqpqpqpqpqpo.',
			'....oooooooooo..'], C);
	});
	k.item('races_track_book', 'Track Book', { recipe: { ingredients: ['minecraft:book', 'minecraft:copper_ingot', 'minecraft:feather'] } });
	k.text('item.season.races_track_book.of', 'Track Book: %s');
	about('item.season.races_track_book', 'Right-click the start, then the checkpoints', 'in order and the finish. In the other hand it', 'does that by itself. In the air: settings.');

	// Five signs on a stick with a number and a star, like the jury holds up.
	const STAR = ['...#...', '...#...', '#######', '.#####.', '..###..', '.##.##.', '.#...#.'], FIGURES = [['.#.', '##.', '.#.', '.#.', '###'], ['##.', '..#', '.#.', '#..', '###'], ['##.', '..#', '.#.', '..#', '##.'], ['#.#', '#.#', '###', '..#', '..#'], ['###', '#..', '##.', '..#', '##.']];
	const stamp = (g, rows, x, y, how) => rows.forEach((r, b) => [...r].forEach((c, a) => { if (c == '#') g.set(x + a, y + b, how(a, b)); }));
	for (let n = 1; n <= 5; n++) {
		const edge = ['#a8402e', '#c06a34', '#c39a48', '#7f9c4a', '#3f8a45'][n - 1];
		k.texture('item', 'races_vote_' + n, 16, 16, g => {
			g.rect(7, 11, 2, 5, (x, y) => tone(k.OAK, x ? -3 : 1 - (y & 1)));
			g.rect(0, 0, 15, 11, (x, y) => (x == 0 || x == 14) && (y == 0 || y == 10) ? 0 : tone(edge, y == 0 || x == 0 ? 3 : y == 10 || x == 14 ? -5 : 0));
			g.rect(1, 1, 13, 9, (x, y) => tone('#f3e8cc', y == 0 || x == 0 ? -4 : y == 8 ? 0 : -y * .3));
			stamp(g, STAR, 6, 3, () => tone('#c9b88e', -3));
			stamp(g, STAR, 6, 2, (x, y) => tone('#e2a32a', (x < 3 ? 2 : x > 3 ? -2 : 1) - (y - 2) * .7));
			stamp(g, FIGURES[n - 1], 2, 3, () => tone(edge, -7));
			g.outline(hex('#23140a'));
		});
		k.item('races_vote_' + n, n == 1 ? '1 star' : n + ' stars', { handheld: true });
	}
	k.texture('item', 'races_done', 16, 16, g => {
		g.rect(2, 1, 2, 15, (x, y) => tone(k.OAK, x ? -4 : 1 - (y & 1)));
		g.set(2, 0, tone(B, 5)); g.set(3, 0, tone(B, -2));
		g.rect(4, 1, 11, 9, (x, y) => { const wave = Math.round(1.2 * Math.sin(x * .75)); return y + wave < 0 || y + wave > 7 ? 0 : tone('#4a9a48', 2.4 * Math.cos(x * .75) - (y + wave) * .35); });
		for (const [x, y] of [[6, 5], [7, 6], [8, 7], [9, 6], [10, 5], [11, 4], [12, 3]]) { g.set(x, y, hex('#f8f2de')); g.set(x, y - 1, hex('#f8f2de')); }
		g.outline(hex('#1d2b16'));
	});
	k.item('races_done', 'I am finished', { handheld: true });

	// Pictures for the list of tournaments.
	k.texture('item', 'races_spleef', 16, 16, g => {
		// A slab of snow with a hole in it, and the shovel that has made it.
		const S = '#e9f3f8';
		for (let y = 0; y < 5; y++) for (let x = 0; x < 16; x++) { const sk = Math.abs(x - 7.5) / 2; if (y >= sk - 1 && y < 5) g.set(x, 7 + y, tone(S, rnd() < .25 ? -2 : -y * .4)); }
		g.rect(0, 9, 16, 3, (x, y) => tone(S, rnd() < .25 ? -3 : -1 - y * .6)); g.rect(0, 12, 16, 4, (x, y) => tone('#a9c6d8', (x + y) % 5 == 0 ? 2 : -y * 1.4));
		g.rect(8, 9, 5, 3, (x, y) => tone('#54788f', y == 0 ? -5 : -2 + y)); g.rect(9, 12, 3, 4, (x, y) => tone('#41607a', -y));
		paint(g, [
			'..........ooo.',
			'.........oDDdo',
			'.........oDdco',
			'........oodcco',
			'........ohocco',
			'.......oHo.oo.',
			'......oHo.....',
			'.....oHo......',
			'....oHo.......'], { o: hex('#14333a'), D: hex('#c9fff4'), d: hex('#5fdccb'), c: hex('#2f9c94'), h: hex('#6b4a28'), H: hex('#a8783f') }, 1, 0);
	});
	k.item('races_spleef', 'Spleef');
	k.texture('item', 'races_build', 16, 16, g => {
		// A little house, and the star it hopes for.
		const C = { r: '#a5402c', R: '#c8563c', d: '#7c2c1f', w: '#efe0bd', W: '#fbf1d6', s: '#c9b78f', b: '#6b3f22', B: '#8a5530', k: '#e0b84f', g: '#8ccbe6', G: '#d4f0fa', m: '#8f877c', M: '#aaa298', o: '#2a1712', y: '#f2b630', Y: '#ffe28a', z: '#a86f14' };
		paint(g, [
			'............o...',
			'...........oYo..',
			'....oo...ooYyoo.',
			'...oRro.oYYyyyzo',
			'..oRrrdo.oyyyzo.',
			'.oRrrrrdooyzyzo.',
			'oRrrrrrrdozoozo.',
			'oodddddddoo..o..',
			'.osWwwwwwsso....',
			'.osWoooowsso....',
			'.osWoGgowBBo....',
			'.osWoggowBbo....',
			'.osWoooowBko....',
			'.osWwwwwwBbo....',
			'.oMMmMmmMmmo....',
			'..oooooooooo....'].map(r => r.replace('oodddddddoo', 'oddddddddoo')), Object.fromEntries(Object.entries(C).map(([c, h]) => [c, hex(h)])));
	});
	k.item('races_build', 'Build battle');
	k.texture('item', 'races_pigs', 16, 16, g => {
		const P = '#f0a3a0';
		g.rect(2, 3, 12, 11, (x, y) => (x == 0 || x == 11) && (y == 0 || y == 10) ? 0 : tone(P, (y == 0 ? 3 : y == 10 ? -5 : 1 - y * .25) + (x == 11 ? -4 : 0) + (rnd() < .15 ? -1 : 0)));
		for (const x of [1, 12]) { g.rect(x, 2, 3, 3, (i, y) => tone(P, y == 0 ? 1 : -4)); }
		for (const x of [3, 11]) { g.set(x, 7, hex('#f8f4ee')); g.set(x + 1, 7, hex('#2a1a1a')); g.set(x, 6, tone(P, -4)); g.set(x + 1, 6, tone(P, -4)); }
		g.rect(5, 9, 6, 4, (x, y) => tone('#dd7f80', y == 0 ? 3 : y == 3 ? -4 : 0)); g.rect(6, 10, 1, 2, hex('#7c3338')); g.rect(9, 10, 1, 2, hex('#7c3338'));
		// The straps, and a brass ring at each side.
		g.rect(2, 5, 12, 1, x => tone('#6b3a20', x & 1 ? 0 : 2)); g.set(2, 5, tone(B, 4)); g.set(13, 5, tone(B, 1)); g.rect(7, 3, 2, 2, x => tone('#6b3a20', x ? -2 : 2));
		g.outline(hex('#5c2226'));
	});
	k.item('races_pigs', 'Pig race');

	// ---- pictures for the menus ----

	k.texture('gui/races', 'arrow', 16, 16, g => {
		for (let y = 1; y < 8; y++) for (let x = 8 - y; x < 8 + y; x++) g.set(x, y, tone('#f0c050', x < 8 ? 3 - y * .3 : -2 - y * .3));
		g.rect(5, 8, 6, 6, (x, y) => tone('#f0c050', (x < 3 ? 1 : -4) - y * .6));
		g.outline(hex('#2a1a0c'));
	});
	k.texture('gui/races', 'here', 16, 16, g => { for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) { const d = Math.hypot(x - 7.5, y - 7.5); if (d < 7.4 && d > 5 || d < 2.6) g.set(x, y, tone('#f0c050', d > 6.6 || d > 2 && d < 3 ? -6 : (7 - y) * .5)); } });
	k.texture('gui/races', 'feet', 16, 16, g => {
		// A running boot with dust behind it.
		const L = '#a8643a';
		g.rect(6, 2, 5, 7, (x, y) => tone(L, (x == 0 ? 3 : x == 4 ? -4 : 0) - y * .3)); g.rect(6, 8, 8, 4, (x, y) => y == 0 && x > 5 ? 0 : tone(L, (y == 0 ? 2 : y == 3 ? -3 : 0) - (x > 6 ? 2 : 0)));
		g.rect(6, 2, 5, 2, (x, y) => tone('#e8dcbc', y ? -4 : 0)); g.rect(5, 12, 10, 2, (x, y) => tone('#4a2e1c', y ? -3 : 2)); [[8, 6], [9, 7], [8, 8]].forEach(([x, y]) => g.set(x, y, hex('#efe4c6')));
		g.outline(hex('#1d1109')); [[1, 13, 1], [2, 11, 0], [3, 14, 2], [0, 9, 0], [2, 7, 1]].forEach(([x, y, s]) => { g.set(x, y, tone('#d8cba6', -s * 2)); if (s) g.set(x + 1, y, tone('#d8cba6', -s * 3)); });
	});
	k.texture('gui/races', 'boat', 16, 16, g => {
		g.rect(1, 7, 14, 5, (x, y) => x < y || x > 13 - y ? 0 : tone(k.OAK, (y == 0 ? 3 : y == 2 ? -3 : y == 4 ? -6 : 0) + (x & 3 ? 0 : -1)));
		g.rect(3, 6, 10, 1, () => tone('#6a4424', 0));
		for (let i = 0; i < 9; i++) g.set(4 + i, 3 + i, tone(k.SPRUCE, i & 1 ? 4 : 7)); g.rect(12, 11, 2, 2, () => tone(k.SPRUCE, 6));
		g.outline(hex('#23140a'));
		for (let x = 0; x < 16; x++) { g.set(x, 13 + (x >> 1 & 1), hex('#6fb0dc')); g.set(x, 14 + (x >> 1 & 1), hex('#3f79ad')); }
	});
	k.texture('gui/races', 'cup', 26, 26, g => {
		const G = '#e0ac3e', shade = (x, w) => 6 * Math.cos((x / w - .3) * 2.6) - 2;
		g.rect(6, 3, 14, 11, (x, y) => { const cut = Math.max(0, (y - 5) * .8 | 0); return x < cut || x > 13 - cut ? 0 : tone(G, shade(x, 14) - (y == 0 ? -2 : y * .25)); });
		for (const [s, x] of [[-1, 5], [1, 20]]) { g.rect(Math.min(x, x + s * 2), 4, 3, 1, () => tone(G, 2)); g.rect(x + s * 2, 5, 1, 4, () => tone(G, s < 0 ? 3 : -3)); g.set(x + s, 9, tone(G, -3)); g.set(x, 10, tone(G, -4)); }
		g.rect(11, 14, 4, 4, (x, y) => tone(G, shade(x, 4) - 3)); g.rect(9, 17, 8, 2, (x, y) => tone(G, shade(x, 8) - y * 4));
		g.rect(7, 19, 12, 4, (x, y) => tone(W, (y == 0 ? 3 : y == 3 ? -5 : 0) - x * .2)); g.rect(10, 20, 6, 2, (x, y) => tone(B, y ? -3 : 3));
		STAR.forEach(([a, b]) => g.set(12 + a, 8 + b, tone('#fff3c4', b > 0 ? -3 : 0))); g.set(13, 8, tone('#fff3c4', -2));
		g.outline(hex('#3a2208'));
	});

	k.appIcon('races', '#3c7d54', g => {
		// A sand track winding through grass up to a chequered flag.
		const edge = 'c9a86a';
		for (let y = 29; y > 12; y--) { const t = (29 - y) / 17, w = 5.2 - t * 3.2, m = 13 + 6.5 * Math.sin(t * 5.2) * (1 - t * .5); for (let x = Math.floor(m - w - 1); x <= m + w + 1; x++) { const d = Math.abs(x - m); if (d <= w + .9) g.set(x, y, d > w ? tone('#f3ead0', -2) : tone('#' + edge, (d < .6 && (y & 3) > 1 ? 5 : 0) - (x > m ? 1.5 : 0) + (rnd() < .2 ? -1 : 0))); } }
		for (let i = 0; i < 12; i++) { const x = 3 + rnd() * 26 | 0, y = 15 + rnd() * 13 | 0, c = g.get(x, y); if (c && c[1] > c[0]) { g.set(x, y, tone('#5fae6c', 0)); g.set(x, y - 1, tone('#5fae6c', 3)); } }
		g.rect(16, 4, 1, 12, (x, y) => tone(B, 4 - y * .5)); g.rect(17, 5, 1, 11, () => tone('#23140a', 2)); g.set(16, 3, tone(B, 7));
		g.rect(17, 4, 11, 8, (x, y) => { const wave = Math.round(Math.sin(x * .7)); return y + wave < 0 || y + wave > 6 ? 0 : tone((x / 2 | 0) + ((y + wave) / 2 | 0) & 1 ? '#2a2420' : '#f8f1dd', 1.6 * Math.cos(x * .7) - (y + wave > 5 ? 2 : 0)); });
	});
};
