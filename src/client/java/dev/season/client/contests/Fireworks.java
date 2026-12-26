package dev.season.client.contests;

import it.unimi.dsi.fastutil.ints.IntList;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Vanilla fireworks for the winner. Every game makes them by itself, so they hurt nobody and burn nothing. */
final class Fireworks {
	private static final int[] GOLD = {0xf6d27a, 0xf0b93a, 0xfff3c8}, BRIGHT = {0xe0705a, 0x86b6d9, 0x8fc46a, 0xc78ad6, 0xf6d27a};
	private record Shot(Vec3 at, int when, FireworkExplosion what) {}
	private static final List<Shot> SHOTS = new ArrayList<>();
	private static int now;

	private Fireworks() {}

	static void clear() { SHOTS.clear(); }

	/** A salvo over the stage that lasts about four seconds. */
	static void party(BlockPos stage) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) return;
		RandomSource r = RandomSource.create();
		for (int i = 0; i < 9; i++) {
			double a = r.nextDouble() * Math.PI * 2, far = i < 2 ? 2.5 : 3 + r.nextDouble() * 3;
			BlockPos from = BlockPos.containing(stage.getX() + .5 + Math.cos(a) * far, stage.getY() + 1, stage.getZ() + .5 + Math.sin(a) * far);
			SHOTS.add(new Shot(rise(level, from, 3 + r.nextInt(4)), now + i * 9 + r.nextInt(4), burst(r, i)));
		}
	}

	/** So high, but below the ceiling of a hall. */
	private static Vec3 rise(ClientLevel level, BlockPos from, int most) {
		BlockPos p = from;
		for (int i = 0; i < most; i++) {
			BlockState above = level.getBlockState(p.above());
			if (above.isFaceSturdy(level, p.above(), Direction.DOWN)) break;
			p = p.above();
		}
		return Vec3.atCenterOf(p);
	}

	private static FireworkExplosion burst(RandomSource r, int i) {
		boolean star = i % 4 == 0;
		int[] from = star || i % 2 == 0 ? GOLD : BRIGHT;
		return new FireworkExplosion(star ? FireworkExplosion.Shape.STAR : i % 3 == 0 ? FireworkExplosion.Shape.BURST : FireworkExplosion.Shape.SMALL_BALL, IntList.of(from[r.nextInt(from.length)], from[r.nextInt(from.length)]), IntList.of(0xf6ead0), false, i % 2 == 1);
	}

	static void tick() {
		Minecraft mc = Minecraft.getInstance();
		now++;
		if (mc.level == null) { SHOTS.clear(); return; }
		for (Iterator<Shot> it = SHOTS.iterator(); it.hasNext(); ) {
			Shot s = it.next();
			if (s.when > now) continue;
			it.remove();
			mc.level.createFireworks(s.at.x, s.at.y, s.at.z, 0, 0, 0, List.of(s.what));
		}
	}
}
