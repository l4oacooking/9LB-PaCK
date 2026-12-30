package dev.season.test.arena;

import dev.season.arena.Game;
import dev.season.arena.Match;
import dev.season.arena.Round;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

/** The smallest game there can be: whoever dies is out, the last one wins. */
class Duel implements Game {
	private final String id;
	private final Field field;
	private final int min;
	private final long cost;
	/** Larger for tests that need all of a house inside the border. */
	int radius = 16;
	/** The round only finishes building when this says so, for tests that need the very last moment before people go in. */
	BooleanSupplier ready = () -> true;

	Duel(String id, Field field) { this(id, field, 2, 0); }
	/** A big one, that also starts by itself. */
	Duel(String id, Field field, int min, long cost) { this.id = id; this.field = field; this.min = min; this.cost = cost; }

	@Override public String id() { return id; }
	@Override public String title() { return "Duel"; }
	@Override public String rules() { return "Only for tests."; }
	@Override public ItemStack icon() { return ItemStack.EMPTY; }
	@Override public Field field() { return field; }
	@Override public Items items() { return Items.CHOICE; }
	@Override public int minPlayers() { return min; }
	@Override public long cost() { return cost; }
	@Override public int radius(int players) { return radius; }

	@Override public Round start(Match m) {
		return new Round() {
			@Override public boolean prepare() {
				if (field == Field.VOID) for (BlockPos p : BlockPos.betweenClosed(m.center().offset(-12, 0, -12), m.center().offset(12, 0, 12))) m.level().setBlock(p, Blocks.STONE.defaultBlockState(), 2);
				return ready.getAsBoolean();
			}
			private void decide() { if (m.alive().size() == 1) m.win(List.of(m.alive().getFirst().getUUID())); }
			@Override public void tick() { decide(); }
			@Override public void died(ServerPlayer player, DamageSource by) { m.dropItems(player); m.out(player); decide(); }
			@Override public void timeUp() { m.nobodyWins("Time is up."); }
		};
	}
}
