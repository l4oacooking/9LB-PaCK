// Tournaments: the two worlds they are played in, the icon of the app, and the pictures of the menus and of the screen while playing.
module.exports = k => {
	const { tone, hex, rnd, pick, BRASS, CREAM, RED, IRON, OAK, SPRUCE } = k, GOLD = '#e8b440';
	const mix = (a, b, t) => { a = hex(a); b = hex(b); return a.map((v, i) => v + (b[i] - v) * t); };

	// ---- the worlds ----
	// A sunny afternoon that never ends: everybody sees the same, nobody has to wait for the morning, and monsters stay in their caves.
	const sky = {
		'minecraft:gameplay/bed_rule': { can_set_spawn: 'never', can_sleep: 'never', error_message: { text: 'Nobody sleeps during a tournament' } },
		'minecraft:gameplay/can_pillager_patrol_spawn': false, 'minecraft:gameplay/can_start_raid': false, 'minecraft:gameplay/monsters_burn': true, 'minecraft:gameplay/respawn_anchor_works': false,
		'minecraft:visual/cloud_color': '#ccffffff', 'minecraft:visual/cloud_height': 192.33, 'minecraft:visual/sun_angle': 40.0, 'minecraft:visual/moon_angle': 220.0
	};
	const world = (name, more, effects, generator) => {
		k.put(k.D + `dimension_type/${name}.json`, { ambient_light: 0.0, coordinate_scale: 1.0, has_ceiling: false, has_fixed_time: true, has_skylight: true, height: 384, logical_height: 384, min_y: -64, infiniburn: '#minecraft:infiniburn_overworld', monster_spawn_block_light_limit: 0, monster_spawn_light_level: 0, ...more, attributes: { ...sky, ...effects } });
		k.put(k.D + `dimension/${name}.json`, { type: `${k.ID}:${name}`, generator });
	};
	world('arena_wild', {}, { 'minecraft:audio/ambient_sounds': { mood: { block_search_extent: 8, offset: 2.0, sound: 'minecraft:ambient.cave', tick_delay: 6000 } }, 'minecraft:visual/fog_color': '#c0d8ff', 'minecraft:visual/sky_color': '#78a7ff' },
		{ type: 'minecraft:noise', settings: 'minecraft:overworld', biome_source: { type: 'minecraft:multi_noise', preset: 'minecraft:overworld' } });
	world('arena_void', {}, { 'minecraft:visual/fog_color': '#d6e4f5', 'minecraft:visual/sky_color': '#86b4ff' }, { type: `${k.ID}:arena_copy`, biome: 'minecraft:plains' });

	// ---- the app: a gold cup in front of two crossed swords ----
	k.appIcon('tournaments', '#8c3a34', g => {
		const blade = (x0, dx) => { for (let i = 0; i < 17; i++) { const x = x0 + dx * i, y = 5 + i; g.set(x, y, tone(IRON, 4)); g.set(x + dx, y, tone(IRON, 0)); g.set(x, y + 1, tone(IRON, -4)); }
			const x = x0 + dx * 17; for (const [a, b] of [[-2, 2], [-1, 1], [0, 0], [1, -1], [2, -2]]) g.set(x + dx * a, 22 + b, tone(BRASS, a < 0 ? 2 : -3)); for (let i = 1; i < 5; i++) { g.set(x + dx * i, 22 + i, tone(SPRUCE, 3)); g.set(x + dx * i, 23 + i, tone(SPRUCE, -2)); } g.set(x + dx * 5, 27, tone(BRASS, 3)); };
		blade(4, 1); blade(27, -1);
		const cup = (x, y, s) => g.set(x, y, tone(GOLD, s));
		// Shadow of the cup on the swords.
		for (let y = 7; y < 27; y++) for (let x = 7; x < 27; x++) if (Math.hypot(x - 17, (y - 15) * .85) < 8.6 && g.get(x, y)) { const c = g.get(x, y); g.set(x, y, tone(c, -5)); }
		for (let y = 6; y <= 17; y++) { const w = y < 9 ? 7 : y < 12 ? 6.5 : y < 14 ? 5.5 : y < 16 ? 4 : 2.4; for (let x = 8; x < 24; x++) { const d = x - 15.5; if (Math.abs(d) <= w) cup(x, y, Math.round(4 - Math.abs(d + 2.6) * 1.25) - (y > 14 ? 2 : 0) - (y === 8 ? 3 : 0)); } }
		for (let x = 8; x < 24; x++) { cup(x, 6, 5); cup(x, 7, x < 10 || x > 21 ? 1 : -7); }
		for (const s of [-1, 1]) for (const [a, b] of [[8, 9], [9, 9], [10, 10], [10, 11], [10, 12], [9, 13], [8, 14], [7, 14]]) { const x = s < 0 ? 16 - a - 1 : 15 + a + 1; cup(x, b, s < 0 ? 2 : -2); if (b < 14 && a > 8) cup(x + -s, b, s < 0 ? -2 : -5); }
		for (let y = 18; y <= 21; y++) for (let x = 14; x <= 17; x++) cup(x, y, x < 15 ? 3 : x < 16 ? 1 : -4);
		g.rect(12, 20, 8, 1, (x, y) => tone(GOLD, 3 - x));
		g.rect(11, 22, 10, 2, (x, y) => tone('#5a3a22', y ? -1 : 4 - x * .4)); g.rect(10, 24, 12, 3, (x, y) => tone('#5a3a22', (y ? -y * 2 : 5) - x * .35)); g.rect(13, 24, 6, 2, (x, y) => tone(GOLD, y ? -2 : 3));
		// A star on the cup and a glint.
		for (const [x, y] of [[15, 9], [16, 9], [14, 11], [15, 10], [16, 10], [17, 11], [13, 11], [18, 11], [15, 11], [16, 11], [15, 12], [16, 12], [14, 13], [17, 13]]) g.set(x, y, tone('#fff0b8', y < 11 ? 0 : -2));
		g.set(10, 8, hex('#ffffff')); g.set(10, 9, hex('#fff6d8')); g.set(11, 10, hex('#fff6d8'));
	});

	// ---- the places, 240 x 44 ----
	const W = 240, H = 44;
	const backdrop = (g, top, low) => g.rect(0, 0, W, H, (x, y) => tone(mix(top, low, Math.min(1, y / 34)), (x + y * 3) % 7 === 0 && y % 5 === 2 ? .4 : 0));
	const cloud = (g, x, y, w) => { for (let r = 0; r < 4; r++) { const in0 = [5, 2, 0, 1][r] + (rnd() * 2 | 0), in1 = [w * .35, 3, 0, 2][r] + (rnd() * 3 | 0); for (let i = in0; i < w - in1; i++) g.set(x + i, y + r, hex(r === 3 ? '#d9e4ee' : r === 0 ? '#ffffff' : '#f3f7fb')); } };
	const sun = (g, x, y) => { g.disc(x, y, 9, (a, b) => { const c = g.get(x + a, y + b); return c ? mix2(c, [255, 236, 170, 255], .35 - Math.hypot(a, b) * .035) : 0; }); g.rect(x - 4, y - 4, 8, 8, (a, b) => tone('#ffe9a0', (a === 0 || b === 0 || a === 7 || b === 7) ? -1 : 2)); };
	const mix2 = (a, b, t) => a.map((v, i) => v + (b[i] - v) * Math.max(0, t));
	/** A row of hills: a height for every column, wide waves and small steps like blocks. */
	const hills = (base, size, a, b, c) => Array.from({ length: W }, (_, x) => Math.round(base - size * (.55 * Math.sin(x / a + b) + .3 * Math.sin(x / (a * .43) + c) + .15 * Math.sin(x / (a * .19) + b * c))));
	const land = (g, h, colour) => { for (let x = 0; x < W; x++) for (let y = Math.max(0, h[x]); y < H; y++) g.set(x, y, colour(x, y, y - h[x])); };
	/** A tree of blocks: a trunk and leaves with light from the left. */
	const oak = (g, x, y, s, leaf = '#4f8a35') => { g.rect(x, y - s, 2, s, (i, j) => tone('#6b4a2a', i ? -2 : 1)); const r = s * .75 + 1; for (let b = -r; b <= r * .7; b++) for (let a = -r - 1; a <= r + 1; a++) { const d = Math.hypot(a * .92, b * 1.15); if (d < r + (rnd() - .4)) g.set(Math.round(x + .5 + a), Math.round(y - s - r * .35 + b), tone(leaf, Math.round(1.5 - (a + b * 1.4) * 4 / r) + pick([0, 0, -1, 1, -2]))); } };
	const spruce = (g, x, y, s) => { g.rect(x, y - 2, 1, 2, tone('#4a321c', 0)); for (let r = 0; r < s; r++) { const w = Math.floor((r % 3 + r / 2.4) * .72); for (let a = -w; a <= w; a++) g.set(x + a, y - s - 1 + r, tone('#2f5d3a', (a < 0 ? 2 : -2) + (r % 3 === 2 ? -2 : 1) + pick([0, 0, 1, -1]))); } };
	const grass = (g, h, x, y, d) => d === 0 ? tone('#79b14c', pick([0, 1, 2])) : d === 1 ? tone('#5f9640', pick([0, -1, 1])) : d < 4 && rnd() < .5 - d * .1 ? tone('#5f9640', -2) : tone('#80593a', pick([0, 0, -1, 1]) - d * .4);
	const flowers = (g, h, n) => { for (let i = 0; i < n; i++) { const x = rnd() * W | 0; if (g.get(x, h[x] - 1) && rnd() < .5) { g.set(x, h[x] - 1, tone('#6aa544', pick([1, 2]))); g.set(x, h[x] - 2, hex(pick(['#e84f3d', '#f5d23c', '#f3f3f3', '#b06ad0', '#6aa544']))); } else g.set(x, h[x] - 1, tone('#6aa544', pick([0, 2]))); } };
	/** The world border: blue stripes that get stronger towards the edge. */
	const border = g => { for (let y = 0; y < H; y++) for (let x = 0; x < 26; x++) for (const X of [x, W - 1 - x]) { const c = g.get(X, y), on = ((x + y) >> 2) % 2 === 0; g.set(X, y, mix2(c, on ? [120, 226, 255, 255] : [44, 150, 214, 255], (.62 - x * .024) * (on ? 1 : .7))); } };

	k.texture('gui/arena', 'view_wild', W, H, g => {
		backdrop(g, '#5f9fdc', '#dcecf2'); sun(g, 186, 9); cloud(g, 34, 5, 27); cloud(g, 118, 9, 21); cloud(g, 208, 3, 19);
		const far = hills(21, 9, 17, 1, 4), near = hills(27, 6, 23, 3, 1), front = hills(35, 3, 31, 2, 5);
		land(g, far, (x, y, d) => d < 3 + (x * 7 % 3) && far[x] < 19 ? tone('#eef4f8', x && far[x] < far[x - 1] ? 0 : -1.5) : tone(mix('#7f9cb8', '#a9c3cf', Math.min(1, (y - 12) / 18)), x && far[x] < far[x - 1] ? 1.5 : (x + y) % 5 === 0 ? -1 : 0));
		land(g, near, (x, y, d) => tone(mix('#5f8f63', '#7fae74', Math.min(1, d / 8)), pick([0, 0, 1, -1]) + (d === 0 ? 2 : 0)));
		for (let x = 3; x < W; x += 3 + (rnd() * 5 | 0)) if (Math.sin(x / 19) > -.3) { const s = 3 + (rnd() * 3 | 0); for (let r = 0; r < s; r++) for (let a = -(r >> 1); a <= r >> 1; a++) g.set(x + a, near[x] - s + r + 1, tone('#47764f', (a < 0 ? 1 : -1) + pick([0, 0, 1]))); }
		land(g, front, (x, y, d) => grass(g, front, x, y, d));
		for (const [x, s] of [[36, 11], [47, 8], [150, 12], [163, 9], [205, 10], [215, 13]]) spruce(g, x, front[x] + 1, s);
		for (const [x, s] of [[62, 8], [84, 6], [186, 8]]) oak(g, x, front[x] + 1, s);
		flowers(g, front, 34);
		// What everybody runs for: a chest with a lantern next to it.
		const cx = 113, cy = front[cx] - 9;
		g.rect(cx - 1, cy + 9, 15, 2, () => tone('#8a8f94', pick([0, -1, 1, -2])));
		g.rect(cx, cy, 13, 9, (x, y) => x === 0 || y === 0 || x === 12 || y === 8 ? tone('#4a2f16', y === 0 ? 2 : 0) : y === 3 ? tone('#4a2f16', -1) : tone(OAK, (y < 3 ? 3 : 0) - x * .25 + pick([0, 0, -1]))); g.rect(cx + 5, cy + 2, 3, 4, (x, y) => tone(IRON, 3 - x * 2 - y));
		g.rect(cx + 17, cy + 3, 4, 5, (x, y) => tone('#ffc65a', x === 0 || x === 3 ? -6 : y === 0 ? 1 : 4)); g.rect(cx + 17, cy + 2, 4, 1, tone('#4b4f57', 1)); g.rect(cx + 17, cy + 8, 4, 1, tone('#4b4f57', -2)); g.set(cx + 18, cy + 1, tone('#4b4f57', 2)); g.set(cx + 19, cy + 1, tone('#4b4f57', 0));
		border(g);
	});

	k.texture('gui/arena', 'view_town', W, H, g => {
		backdrop(g, '#6aa4da', '#f0e6cf'); sun(g, 40, 10); cloud(g, 70, 4, 24); cloud(g, 150, 7, 28); cloud(g, 214, 4, 17);
		const far = hills(24, 5, 25, 2, 1), h = hills(37, .8, 40, 1, 2);
		land(g, far, (x, y, d) => tone(mix('#7ba382', '#9dbd93', Math.min(1, d / 9)), pick([0, 0, 1, -1]) + (d === 0 ? 1.5 : 0)));
		for (let x = 2; x < W; x += 4 + (rnd() * 6 | 0)) oak(g, x, far[x] + 1, 2 + (rnd() * 2 | 0), '#6a9a62');
		land(g, h, (x, y, d) => d < 3 && x > 24 && x < 216 ? tone(d ? '#9a7b52' : '#b4935f', pick([0, 0, 1, -1])) : grass(g, h, x, y, d));
		/** One house: walls of planks between posts, a stepped roof, windows with light in them. */
		const house = (x, w, tall, wall, roof, door) => { const y0 = 37 - tall, stone = '#8d8f91';
			g.rect(x, y0, w, tall, (i, j) => j >= tall - 3 ? tone(stone, (j + (i >> 1)) % 2 ? -2 : 1) : i === 0 || i === w - 1 ? tone(SPRUCE, i ? -2 : 3) : tone(wall, (j % 3 === 2 ? -3 : 0) + (i > w * .7 ? -1.5 : 0) + pick([0, 0, 1])));
			const top = Math.ceil(w / 4) + 2; for (let r = 0; r < top; r++) for (let i = -2 + r * 2; i < w + 2 - r * 2; i++) g.set(x + i, y0 - 1 - r, tone(roof, (i < w / 2 ? 2 : -2) + (i % 3 === 0 ? -2 : 0) + (i === -2 + r * 2 ? 3 : 0)));
			for (let i = -2; i < w + 2; i++) g.set(x + i, y0, tone(roof, -6));
			const wins = w > 22 ? [4, w - 9] : [w - 9]; for (const i of wins) { g.rect(x + i, y0 + 4, 5, 5, (a, b) => a === 0 || b === 0 || a === 4 || b === 4 ? tone(SPRUCE, b === 0 ? 2 : -1) : a === 2 ? tone(SPRUCE, 0) : tone('#ffd987', b === 1 ? 2 : -1)); g.rect(x + i - 1, y0 + 9, 7, 1, tone(roof, 1)); for (const f of [0, 2, 5]) g.set(x + i + f, y0 + 8, hex(pick(['#e84f3d', '#f3f3f3', '#5f9640']))); }
			const dx = x + (w > 22 ? (w >> 1) - 2 : 4); g.rect(dx, 37 - 8, 5, 8, (a, b) => a === 0 || a === 4 || b === 0 ? tone(SPRUCE, -2) : tone(door, b === 3 || b === 6 ? -3 : a === 1 ? 2 : 0)); g.set(dx + 3, 33, hex('#e8c35a')); };
		const smoke = (x, y) => { g.rect(x, y, 4, 6, (a, b) => tone('#8a4a3a', (a + b) % 2 ? -2 : 1)); g.rect(x - 1, y, 6, 1, tone('#6f7276', 1)); for (const [a, b, r] of [[2, -3, 1.4], [4, -6, 1.9], [7, -9, 2.3]]) g.disc(x + a, y + b, r, () => mix2(g.get(x, 2) || hex('#dfe8ee'), [255, 255, 255, 255], .55)); };
		smoke(58, 11); house(38, 27, 17, OAK, '#8c4a34', '#6b4427'); house(74, 19, 13, '#d8ccb0', '#4d3a2c', '#7d4a29');
		smoke(163, 7); house(142, 31, 20, '#d9cdb2', '#5b6b7c', '#8a3a2c'); house(182, 21, 14, '#a9743f', '#6b4a2e', '#3f6b3a');
		// The well in the middle of the square, a lamp and a fence.
		g.rect(108, 30, 16, 7, (x, y) => tone('#8d9194', ((x >> 2) + y) % 2 ? -2 : 1 - (x > 11 ? 2 : 0))); g.rect(107, 29, 18, 1, () => tone('#a7abad', pick([1, 2]))); g.rect(109, 21, 1, 8, tone(SPRUCE, 3)); g.rect(122, 21, 1, 8, tone(SPRUCE, -1));
		for (let r = 0; r < 4; r++) g.rect(106 + r * 2, 20 - r, 20 - r * 4, 1, (x) => tone('#8c4a34', x < 8 ? 2 : -2)); g.rect(115, 21, 1, 5, tone('#c9b48a', 0)); g.rect(114, 25, 3, 3, (x, y) => tone(OAK, y ? -2 : 1));
		g.rect(132, 24, 1, 13, tone(SPRUCE, 1)); g.rect(130, 20, 5, 5, (x, y) => x === 0 || y === 0 || x === 4 || y === 4 ? tone('#4b4f57', y ? -1 : 2) : tone('#ffdf90', 2));
		for (let x = 2; x < 34; x++) { if (x % 4 === 0) g.rect(x, 31, 1, 6, tone(OAK, 2)); g.set(x, 33, tone(OAK, 0)); g.set(x, 35, tone(OAK, -2)); } for (let x = 207; x < 238; x++) { if (x % 4 === 0) g.rect(x, 31, 1, 6, tone(OAK, 2)); g.set(x, 33, tone(OAK, 0)); g.set(x, 35, tone(OAK, -2)); }
		oak(g, 99, 37, 9); oak(g, 226, 37, 10); oak(g, 12, 37, 9);
		for (let i = 0; i < 26; i++) { const x = rnd() * W | 0; if (x < 24 || x > 216) g.set(x, 36, hex(pick(['#e84f3d', '#f5d23c', '#6aa544', '#6aa544']))); }
		border(g);
	});

	k.texture('gui/arena', 'view_void', W, H, g => {
		backdrop(g, '#3f7cc4', '#cfe2f4'); sun(g, 28, 9); cloud(g, 52, 10, 22); cloud(g, 176, 5, 26);
		/** A floating plate: a coloured top seen a little from above and a rough underside. */
		const plate = (cx, cy, w, d, top, rim, deep) => { for (let y = -d; y <= d; y++) { const half = Math.sqrt(1 - (y / (d + .4)) ** 2) * w / 2; for (let x = Math.ceil(-half); x <= half; x++) g.set(Math.round(cx + x), cy + y, top(x, y, half)); }
			for (let x = Math.ceil(-w / 2); x <= w / 2; x++) { const y0 = Math.round(Math.sqrt(Math.max(0, 1 - (x / (w / 2 + .4)) ** 2)) * d) + 1, drop = Math.round(deep * (1 - (Math.abs(x) / (w / 2)) ** 1.7) * (.75 + .25 * Math.sin(x * 1.3) + .15 * Math.sin(x * .47))); for (let y = 0; y < 2; y++) g.set(Math.round(cx + x), cy + y0 + y, tone(rim, (x < 0 ? 1 : -1) - y * 2)); for (let y = 2; y < 2 + drop; y++) g.set(Math.round(cx + x), cy + y0 + y, tone('#7d7f86', pick([0, -1, 1]) - (y > drop * .6 ? 3 : 0) + (x < -w * .2 ? 1 : x > w * .2 ? -2 : 0))); } };
		const RING = ['#c8412f', '#e8b440', '#4f8fd0', '#5fa84a'];
		plate(120, 19, 118, 9, (x, y, half) => { const r = Math.hypot(x / 59, y / 9.4), a = Math.atan2(y * 6, x); return r > .93 ? tone('#e9ecef', 0) : r > .8 ? tone(RING[Math.floor((a + Math.PI) / (Math.PI / 6)) % 4], y < 0 ? -1 : 1) : r < .2 ? tone(GOLD, x < 0 ? 2 : -1) : r < .25 ? tone('#5a4a3a', 0) : tone('#d9dde2', ((x + 60 >> 2) + (y + 10 >> 1)) % 2 ? -2 : 1); }, '#a9adb5', 15);
		plate(31, 27, 34, 3, (x, y) => tone('#f4f8fb', (x + y) % 3 ? 0 : -1), '#cfd9e2', 7); plate(209, 24, 38, 3, (x, y) => tone('#79b14c', pick([0, 1, -1])), '#80593a', 8);
		oak(g, 216, 24, 7); g.rect(200, 15, 1, 9, tone(SPRUCE, 2)); g.rect(201, 15, 7, 4, (x, y) => tone(RED, 2 - x * .5 - y)); g.rect(27, 17, 1, 9, tone(SPRUCE, 2)); g.rect(28, 17, 7, 4, (x, y) => tone('#4f8fd0', 2 - x * .5 - y));
		// Players on the ring, ready to start.
		for (const [x, y, c] of [[74, 14, '#c8412f'], [95, 9, '#5fa84a'], [146, 9, '#e8b440'], [165, 14, '#4f8fd0']]) { g.rect(x, y, 4, 3, (a, b) => tone('#d8a27c', b === 0 ? -9 : a < 2 ? 1 : -2)); g.rect(x, y + 3, 4, 4, (a, b) => tone(c, a < 2 ? 2 : -2)); g.rect(x, y + 7, 4, 3, (a, b) => tone('#3c4a78', a < 2 ? 1 : -2)); }
		for (const [x, y, w] of [[8, 39, 34], [86, 41, 30], [150, 38, 44], [214, 41, 22]]) for (let r = 0; r < 4; r++) for (let i = r === 0 ? 5 : 0; i < w - (r === 0 ? 9 : r); i++) g.set(x + i, y + r, mix2(g.get(x + i, y + r) || [220, 232, 245, 255], [255, 255, 255, 255], .7));
		border(g);
	});

	// ---- on the screen while playing ----
	k.texture('gui/arena', 'compass', 182, 20, g => {
		// A ribbon that curves away at both ends, in a brass frame with a small mark in the middle.
		for (let y = 0; y < 20; y++) for (let x = 0; x < 182; x++) { const e = Math.min(x, 181 - x), f = Math.min(y, 19 - y); if (e + f < 3) continue;
			const s = x < 91 ? 0 : -1; if (e < 1 || f < 1 || e + f < 4) g.set(x, y, tone('#5c4419', y < 10 ? 1 : -3)); else if (e < 5) g.set(x, y, tone(BRASS, [4, 1, 0, -4][e - 1] + (y < 10 ? 1 : -2) + s)); else if (f < 3) g.set(x, y, tone(BRASS, y < 10 ? [4, 0][f - 1] : [-5, -2][f - 1]));
			else { const edge = Math.min(1, (e - 5) / 30); g.set(x, y, tone(mix('#0b0806', '#2b1f15', edge), (y === 3 ? -3 : 0) + (y > 14 ? 1 : 0))); } }
		for (const x of [2, 179]) for (const y of [4, 15]) { g.set(x, y, tone(BRASS, 7)); g.set(x + 1, y + 1, tone(BRASS, -7)); }
		g.rect(90, 1, 2, 2, (x, y) => tone(CREAM, x ? -2 : 1)); g.rect(90, 17, 2, 2, (x, y) => tone(CREAM, x ? -4 : -1));
	});
	/** A red gem in a gold setting; at the sides it becomes an arrow. */
	k.texture('gui/arena', 'needle', 11, 12, g => { for (let y = 0; y < 11; y++) { const w = y < 6 ? y * .9 : (10 - y) * 1.15; for (let x = Math.ceil(5 - w); x <= 5 + w; x++) { const rim = Math.abs(x - 5) > w - 1.2; g.set(x, y, rim ? tone(GOLD, x < 5 ? 3 : -3) : tone('#e0402e', (x < 5 ? 3 : -2) + (y < 5 ? 1 : -1))); } } g.set(4, 4, hex('#ffd0c4')); });
	const arrow = flip => g => { for (let x = 0; x < 9; x++) { const w = x * .62; for (let y = Math.ceil(5.5 - w); y <= 5.5 + w; y++) { const rim = Math.abs(y - 5.5) > w - 1.1 || x === 8; g.set(flip ? 10 - x - 1 : x + 1, y, rim ? tone(GOLD, y < 6 ? 3 : -3) : tone('#e0402e', y < 6 ? 2 : -2)); } } };
	k.texture('gui/arena', 'needle_left', 11, 12, arrow(false));
	k.texture('gui/arena', 'needle_right', 11, 12, arrow(true));

	/** First, second and third: a medal on a ribbon. */
	k.texture('gui/arena', 'medals', 48, 16, g => ['#e8b440', '#b9c2cb', '#c07a45'].forEach((c, i) => { const x = i * 16;
		for (let y = 0; y < 6; y++) { for (let a = 0; a < 3; a++) { g.set(x + 4 + (y >> 1) + a, y, tone('#c8412f', a === 1 ? 5 : a ? -2 : 1)); g.set(x + 11 - (y >> 1) - a, y, tone('#3f6fae', a === 1 ? 5 : a ? 1 : -2)); } }
		g.disc(x + 7.5, 9.5, 5.4, (a, b) => { const d = Math.hypot(a, b); return tone(c, d > 4.5 ? (a + b < 0 ? 3 : -5) : d > 3.6 ? -3 : Math.round(1 - (a + b) * .6)); });
		const N = [['.#.', '##.', '.#.', '###'], ['##.', '..#', '.#.', '###'], ['###', '.##', '..#', '##.']][i]; N.forEach((r, j) => [...r].forEach((p, a) => p === '#' && g.set(x + 6 + a, 8 + j, tone(c, -9))));
		g.set(x + 4, 7, hex('#ffffff'));
	}));

	// ---- right where you are: somebody at their own front door, and a pin above them. Last, so that the dice of the pictures above stay the same ----
	k.texture('gui/arena', 'view_here', W, H, g => {
		backdrop(g, '#6aa4da', '#f3e2c4'); sun(g, 206, 10); cloud(g, 26, 5, 25); cloud(g, 128, 4, 22); cloud(g, 176, 9, 17);
		const far = hills(25, 5, 29, 3, 2), h = hills(37, .8, 40, 2, 1);
		land(g, far, (x, y, d) => tone(mix('#7ba382', '#a5c193', Math.min(1, d / 9)), pick([0, 0, 1, -1]) + (d === 0 ? 1.5 : 0)));
		for (let x = 3; x < W; x += 5 + (rnd() * 6 | 0)) oak(g, x, far[x] + 1, 2 + (rnd() * 2 | 0), '#6a9a62');
		land(g, h, (x, y, d) => grass(g, h, x, y, d));
		for (let x = 112; x < 124; x++) for (let y = 37; y < H; y++) g.set(x, y, tone('#b4935f', pick([0, 0, 1, -1]) - (y - 37) * .5));
		// The house: stone below, planks, a dark roof, two windows and a door that stands open.
		const x0 = 62, w = 48, y0 = 15; g.rect(x0, y0, w, 22, (i, j) => j > 18 ? tone('#8d8f91', (j + (i >> 1)) % 2 ? -2 : 1) : i < 2 || i > w - 3 ? tone(SPRUCE, i % 47 < 2 ? 2 : -1) : tone(OAK, (j % 3 === 2 ? -3 : 0) + (i > w * .7 ? -1.5 : 0) + pick([0, 0, 1])));
		for (let r = 0; r < 12; r++) for (let i = -3 + r * 2; i < w + 3 - r * 2; i++) g.set(x0 + i, y0 - 1 - r, tone('#4d5b6a', (i < w / 2 ? 2 : -2) + (i % 4 === 0 ? -2 : 0) + (i === -3 + r * 2 ? 3 : 0))); for (let i = -3; i < w + 3; i++) g.set(x0 + i, y0, tone('#4d5b6a', -6));
		for (const i of [6, 18]) { g.rect(x0 + i, y0 + 6, 8, 7, (a, b) => a === 0 || b === 0 || a === 7 || b === 6 ? tone(SPRUCE, b === 0 ? 2 : -1) : a === 3 || a === 4 ? tone(SPRUCE, 0) : tone('#ffd987', b === 1 ? 2 : -1)); g.rect(x0 + i - 1, y0 + 13, 10, 1, tone('#4d5b6a', 1)); }
		g.rect(x0 + 34, 26, 8, 11, (a, b) => a === 0 || b === 0 ? tone(SPRUCE, -2) : tone('#2a1a10', a > 5 ? 2 : 0)); g.rect(x0 + 42, 26, 3, 11, (a, b) => tone('#7d4a29', a - (b === 4 || b === 8 ? 3 : 0)));
		g.rect(x0 + 40, 6, 5, 8, (a, b) => tone('#8a4a3a', (a + b) % 2 ? -2 : 1)); for (const [a, b, r] of [[43, 3, 1.4], [46, 0, 2]]) g.disc(x0 + a, b, r, () => hex('#eef2f5'));
		// Their chest, a fence, flowers.
		g.rect(50, 30, 9, 7, (x, y) => x === 0 || y === 0 || x === 8 || y === 6 ? tone('#4a2f16', y === 0 ? 2 : 0) : y === 2 ? tone('#4a2f16', -1) : tone(OAK, (y < 2 ? 3 : 0) - x * .3)); g.rect(53, 31, 3, 3, (x, y) => tone(IRON, 3 - x * 2 - y));
		for (let x = 20; x < 46; x++) { if (x % 5 === 0) g.rect(x, 31, 2, 6, tone(SPRUCE, 2)); g.set(x, 33, tone(SPRUCE, 1)); g.set(x, 35, tone(SPRUCE, -1)); }
		for (let i = 0; i < 40; i++) { const x = rnd() * W | 0; if (x < 48 || x > 128) g.set(x, 36, hex(pick(['#e84f3d', '#f5d23c', '#f3f3f3', '#6aa544', '#6aa544']))); }
		oak(g, 12, 37, 11); oak(g, 226, 37, 12);
		/** Somebody, 5 x 13. */
		const who = (x, y, shirt, hair) => { g.rect(x, y, 5, 4, (a, b) => b === 0 || b === 1 && a === 0 ? tone(hair, a < 2 ? 1 : -1) : tone('#d8a27c', a < 3 ? 1 : -2)); g.rect(x, y + 4, 5, 5, (a, b) => a === 0 || a === 4 ? tone(b > 2 ? '#d8a27c' : shirt, a ? -4 : 1) : tone(shirt, a < 3 ? 2 : -1)); g.rect(x, y + 9, 5, 4, (a, b) => b === 3 ? tone('#3a3a3a', 0) : tone('#3c4a78', a < 2 ? 1 : a === 2 ? -4 : -1)); };
		who(117, 25, '#5fa84a', '#5a3a22');
		// The pin.
		g.disc(119, 14, 5, (a, b) => tone(RED, 2 - (a + b) * .7)); for (let r = 0; r < 4; r++) g.rect(117 + r - (r > 2 ? 1 : 0), 18 + r, Math.max(1, 5 - r * 2), 1, () => tone(RED, -2 - r)); g.disc(119, 14, 2, () => hex('#fff4e0'));
		// The others come over the meadow.
		who(176, 25, '#c8412f', '#2c2420'); who(188, 26, '#e8b440', '#8a5a2c'); who(199, 25, '#4f8fd0', '#1f1a18');
		for (const x of [182, 194, 205]) for (let i = 0; i < 5; i++) g.set(x + (i >> 1), 33 - i, tone(IRON, 4 - i));
	});
};
