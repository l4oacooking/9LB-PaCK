// Cars: the app, what lamps and marks are drawn with, and the sounds. The cars themselves come from tools/cars/export.py.
module.exports = k => {
	const { tone } = k, B = '#2f6fd0';
	k.appIcon('cars', '#39424c', g => {
		// A pickup from the side, on a road.
		g.rect(3, 25, 26, 1, x => tone('#c9a24b', x % 6 < 3 ? 2 : -9));
		g.rect(4, 15, 24, 6, (x, y) => tone(B, y === 0 ? 4 : y === 5 ? -5 : 1 - y / 2));
		g.rect(9, 9, 9, 6, (x, y) => x < 2 - y / 2 ? 0 : tone(B, y === 0 ? 5 : 1));
		g.rect(11, 11, 3, 4, (x, y) => tone('#bfe0f2', x + y < 2 ? 3 : -2)); g.rect(15, 11, 2, 4, (x, y) => tone('#bfe0f2', x + y < 2 ? 2 : -3));
		g.rect(19, 15, 8, 1, () => tone('#1b1f24', 1)); g.rect(4, 16, 1, 2, () => tone('#ffe9a8', 3)); g.rect(27, 16, 1, 3, () => tone('#d0392c', 2)); g.rect(3, 19, 2, 2, () => tone('#1b1f24', 2)); g.rect(27, 19, 2, 2, () => tone('#1b1f24', 2));
		for (const x of [9, 23]) { g.disc(x, 21, 3.3, (a, b) => tone('#17191c', a + b < -2 ? 3 : 0)); g.disc(x, 21, 1.5, (a, b) => tone('#c8ced4', a + b < 0 ? 3 : -2)); }
	});
	const A = k.A;
	k.put(A + 'textures/entity/cars/white.png', k.png(4, 4, () => [255, 255, 255, 255]));
	// Light that gets weaker to all sides, with a bright middle.
	k.put(A + 'textures/entity/cars/glow.png', k.png(64, 64, (x, y) => { const r = Math.hypot(x - 31.5, y - 31.5) / 31.5; return [255, 255, 255, r >= 1 ? 0 : 255 * (Math.pow(1 - r, 2.4) * .75 + (r < .16 ? .25 * (1 - r / .16) : 0))]; }));
	const sound = (file, title, far) => { k.text('subtitles.season.' + file, title); return { subtitle: 'subtitles.season.' + file, sounds: [{ name: 'season:cars/' + file.slice(5), attenuation_distance: far }] }; };
	k.put(A + 'sounds.json', { cars_engine: sound('cars_engine', 'Engine runs', 40), cars_engine_deep: sound('cars_engine_deep', 'Big engine runs', 48), cars_horn: sound('cars_horn', 'Car horn', 64), cars_tyres: sound('cars_tyres', 'Tyres squeal', 48), cars_bump: sound('cars_bump', 'Car bumps', 32), cars_door: sound('cars_door', 'Car door', 16) });
	k.text('entity.season.cars_car', 'Car');
};
