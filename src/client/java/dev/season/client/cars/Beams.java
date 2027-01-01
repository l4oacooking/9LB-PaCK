package dev.season.client.cars;

import dev.season.cars.Car;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;

/** The road is really lit in front of a car with its lights on. Only in this game's picture of the world: the server never hears of it, and everything is put back as soon as the car has passed. */
final class Beams {
	private static final double[] AHEAD = { 4, 9, 15 };
	private static final int MOST_CARS = 4;
	private static final Set<BlockPos> LIT = new HashSet<>();
	private static ClientLevel where;

	private Beams() {}

	static void forget() { LIT.clear(); where = null; }

	static void tick(Minecraft mc) {
		ClientLevel level = mc.level;
		if (level != where) { LIT.clear(); where = level; }
		if (level == null || mc.player == null || level.getGameTime() % 2 != 0) return;
		Set<BlockPos> want = new HashSet<>();
		int cars = 0;
		// By day nobody sees it.
		boolean dark = level.getSkyDarken() > 3 || level.getMaxLocalRawBrightness(mc.player.blockPosition()) < 9;
		if (dark || !LIT.isEmpty()) for (Car c : level.getEntitiesOfClass(Car.class, mc.player.getBoundingBox().inflate(56))) {
			if (((c.mine() ? c.doing : c.shows()) & Car.LIGHTS) == 0 || !dark || cars++ >= MOST_CARS) continue;
			double yaw = Math.toRadians(c.getYRot()), up = Math.sin(Math.toRadians(-c.getXRot()));
			for (double a : AHEAD) {
				BlockPos at = BlockPos.containing(c.getX() - Math.sin(yaw) * a, c.getY() + 1.2 + up * a, c.getZ() + Math.cos(yaw) * a);
				BlockState s = level.getBlockState(at);
				if (s.is(Blocks.AIR) || LIT.contains(at)) want.add(at); else if (!s.getCollisionShape(level, at).isEmpty()) break;
			}
		}
		for (BlockPos p : LIT) if (!want.contains(p)) put(level, p, Blocks.LIGHT, Blocks.AIR.defaultBlockState());
		for (BlockPos p : want) if (!LIT.contains(p)) put(level, p, Blocks.AIR, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 13));
		LIT.clear();
		LIT.addAll(want);
	}

	/** Only if there is still what we think: the server may have sent something else in the meantime. */
	private static void put(ClientLevel level, BlockPos at, net.minecraft.world.level.block.Block was, BlockState now) { if (level.hasChunkAt(at) && level.getBlockState(at).is(was)) level.setBlock(at, now, 2 | 16); }
}
