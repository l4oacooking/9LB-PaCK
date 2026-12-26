// The phone.
module.exports = k => {
	k.texture('item', 'phone', 16, 16, g => {
		g.rect(4, 1, 8, 14, (x, y) => k.tone(k.WALNUT, y == 0 ? 3 : x == 0 ? 1 : x == 7 || y == 13 ? -3 : 0));
		g.rect(5, 3, 6, 9, (x, y) => k.tone('#241a12', y == 0 ? -2 : 0));
		[[5, 4, '#8fc46a'], [8, 4, '#ffb347'], [5, 7, '#86b6d9'], [8, 7, '#e0705a']].forEach(([x, y, c]) => { g.rect(x + .0, y, 2, 2, k.tone(c, 0)); g.set(x, y, k.tone(c, 3)); });
		g.rect(5, 10, 6, 1, k.tone(k.CREAM, -3)); g.rect(7, 13, 2, 1, k.tone(k.BRASS, 2)); g.rect(7, 2, 2, 1, k.tone(k.BRASS, -1));
		g.outline(k.hex('#1c0f07'));
	});
	k.item('phone', 'Phone', { recipe: { pattern: ['PGP', 'PRP', 'PIP'], key: { P: '#minecraft:planks', G: 'minecraft:glass_pane', R: 'minecraft:redstone', I: 'minecraft:iron_ingot' } } });
	k.text('key.season.phone', 'Open phone');
};
