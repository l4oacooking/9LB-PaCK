package dev.season.test.show;

import dev.season.games.FallingFloor;
import dev.season.games.Floors;
import dev.season.games.Floors.Tile;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

/** Runs over the falling floor as long as there is one: always where the longest way is left, and jumps over holes. */
final class CupsRunner implements Consumer<Actor> {
	private final FallingFloor.Run run;
	private final BlockPos base;
	private double way;
	CupsRunner(FallingFloor.Run run, BlockPos base, double way) { this.run = run; this.base = base; this.way = way; }

	private boolean tile(int floor, double x, double z) { return run.floors().has(new Tile(floor, Mth.floor(x) - base.getX(), Mth.floor(z) - base.getZ())); }

	@Override public void accept(Actor a) {
		int floor = -1;
		for (int f = 0; f < Floors.COUNT; f++) if (a.p.getY() - base.getY() > Floors.height(f) - 1) { floor = f; break; }
		if (floor < 0) return;
		double best = -1, turn = 0;
		for (int i = 0; i < 24; i++) {
			double off = (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * Math.PI / 12, w = way + off, len = 0;
			for (double d = .9; d < 8; d += .5) { if (tile(floor, a.p.getX() + Math.cos(w) * d, a.p.getZ() + Math.sin(w) * d)) len += .5; else if (d > 2.6 || len == 0 && d > 1.5) break; }
			double worth = len - Math.abs(off) * 1.1;
			if (worth > best) { best = worth; turn = off; }
		}
		way += Mth.clamp(turn, -.35, .35);
		a.run(a.p.getX() + Math.cos(way) * 4, a.p.getZ() + Math.sin(way) * 4);
		if (a.p.onGround() && !tile(floor, a.p.getX() + Math.cos(way) * .8, a.p.getZ() + Math.sin(way) * .8)) a.jump();
	}
}
