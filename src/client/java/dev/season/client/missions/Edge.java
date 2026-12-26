package dev.season.client.missions;

import dev.season.api.Homes;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

/** Golden sparks along the border of a territory for a while, only for the player who asked. */
final class Edge {
	private static BlockPos middle;
	private static ResourceKey<Level> where;
	private static int left;

	private Edge() {}

	static void show(Level level, BlockPos home) { middle = home; where = level.dimension(); left = 30 * 20; }
	static void stop() { left = 0; }

	static void tick(Minecraft mc) {
		if (left <= 0 || mc.level == null || mc.player == null || mc.isPaused()) return;
		left--;
		if (mc.level.dimension() != where) { left = 0; return; }
		RandomSource r = mc.level.random;
		// The border runs along the outer side of the last blocks that belong to the home.
		double low = -Homes.RADIUS, high = Homes.RADIUS + 1;
		for (int i = 0; i < 26; i++) {
			double along = low + r.nextDouble() * (high - low), x = middle.getX() + (i % 4 == 0 ? low : i % 4 == 1 ? high : along), z = middle.getZ() + (i % 4 == 2 ? low : i % 4 == 3 ? high : along);
			if (Math.abs(x - mc.player.getX()) > 48 || Math.abs(z - mc.player.getZ()) > 48) continue;
			// At the player's height, so that it can be seen inside of caves and houses, too.
			mc.level.addParticle(ParticleTypes.WAX_ON, x, mc.player.getY() - .5 + r.nextDouble() * r.nextDouble() * 6, z, 0, .6, 0);
		}
	}
}
