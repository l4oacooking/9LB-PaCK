package dev.season.games;

import dev.season.arena.Game;
import dev.season.arena.Match;
import dev.season.arena.Round;
import dev.season.games.Floors.Change;
import dev.season.games.Floors.Tile;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Three floors of tiles that fall away behind everybody who runs over them. */
public final class FallingFloor implements Game {
	public static final int MINUTES = 8;
	/** Between the edge of the highest floor and the border: the lower floors are wider, and somebody may jump far. */
	private static final int EDGE = 16, MOST = 20;

	@Override public String id() { return "falling_floor"; }
	@Override public String title() { return "Falling floor"; }
	@Override public String rules() { return "Every tile you step on falls away a moment later. Keep running. Whoever falls through lands on the next floor, but there are only three. The last one standing wins."; }
	@Override public ItemStack icon() { return new ItemStack(Games.FLOORS); }
	@Override public Field field() { return Field.VOID; }
	@Override public Items items() { return Items.EQUAL; }
	@Override public int minutes() { return MINUTES; }
	@Override public int radius(int players) { return Floors.radius(players, MOST) + EDGE; }
	@Override public Round start(Match match) { return new Run(match); }

	public final class Run extends Play {
		private final BlockPos base;
		private final Floors floors;
		private final List<Tile> toBuild;
		private int built, placed;
		private Last<UUID> last;

		Run(Match match) {
			super(match);
			base = match.center();
			floors = new Floors(Math.clamp(match.radius() - EDGE, 8, MOST));
			toBuild = List.copyOf(floors.all());
		}

		public Floors floors() { return floors; }
		public BlockPos at(Tile t) { return base.offset(t.x(), Floors.height(t.floor()), t.z()); }
		private static BlockState look(Tile t, int cracks) { return Games.FLOOR.defaultBlockState().setValue(FloorBlock.FLOOR, t.floor()).setValue(FloorBlock.DARK, (t.x() + t.z() & 1) != 0).setValue(FloorBlock.CRACKS, cracks); }

		@Override public boolean prepare() {
			for (int i = 0; i < 1500 && built < toBuild.size(); i++) { Tile t = toBuild.get(built++); match.level().setBlock(at(t), look(t, 0), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE); }
			return built >= toBuild.size();
		}

		/** In a ring on the highest floor, looking at each other. */
		private void start(ServerPlayer p, int n, int of) {
			double a = n * 2 * Math.PI / Math.max(1, of), r = floors.radius(0) * .65;
			Vec3 middle = Vec3.atBottomCenterOf(base.above(Floors.height(0) + 1)), at = middle.add(Math.cos(a) * r, 0, Math.sin(a) * r);
			match.place(p, at, Cues.yaw(at, middle));
		}

		@Override public void enter(ServerPlayer p) { start(p, placed++, 8); }

		@Override public void begin() {
			if (tooFew(2)) return;
			opened();
			List<ServerPlayer> all = List.copyOf(match.alive());
			last = new Last<>(ids());
			for (int i = 0; i < all.size(); i++) { match.clearItems(all.get(i)); start(all.get(i), i, all.size()); }
			match.title(null, "Run!", "In three seconds the tiles begin to fall.");
		}

		@Override void step() {
			if (over() || last == null) return;
			int time = match.time();
			List<ServerPlayer> fallen = new ArrayList<>();
			for (ServerPlayer p : List.copyOf(match.alive())) {
				Vec3 at = p.position().subtract(base.getX(), base.getY(), base.getZ());
				if (at.y < -5) { fallen.add(p); continue; }
				int floor = Floors.floorAt(at.y);
				if (floor >= 0) for (Tile t : floors.under(floor, at.x, at.z)) floors.step(t, time);
				if (time % 100 == 0) p.getFoodData().setFoodLevel(20);
			}
			if (!fallen.isEmpty()) { out(fallen); if (over()) return; }
			for (Change c : floors.tick(time, new Random(match.random().nextLong()))) change(c);
			if (time == Floors.GRACE) everyone(p -> Cues.sound(p, SoundEvents.NOTE_BLOCK_BELL, 1, 1.4f));
			if (time == Floors.ROT) { match.title(null, "", "The tiles are tired: now they also fall by themselves."); everyone(p -> Cues.sound(p, SoundEvents.BELL_BLOCK, 1, .6f)); }
			if (time % 20 == 0) board(time);
		}

		private void change(Change c) {
			BlockPos pos = at(c.tile());
			Vec3 mid = Vec3.atBottomCenterOf(pos);
			if (c.cracks() < 3) {
				match.level().setBlock(pos, look(c.tile(), c.cracks()), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				if (c.cracks() == 1) match.level().playSound(null, pos, SoundEvents.DEEPSLATE_TILES_HIT, SoundSource.BLOCKS, .5f, 1.2f + match.random().nextFloat() * .3f);
				return;
			}
			// A real tile that falls. It breaks where it lands and never becomes a block again.
			FallingBlockEntity tile = FallingBlockEntity.fall(match.level(), pos, look(c.tile(), 2));
			tile.disableDrop();
			tile.dropItem = false;
			match.level().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, look(c.tile(), 2)), mid.x, mid.y + .9, mid.z, 6, .3, .1, .3, 0);
			match.level().playSound(null, pos, SoundEvents.DEEPSLATE_TILES_BREAK, SoundSource.BLOCKS, .5f, .7f + match.random().nextFloat() * .3f);
		}

		private void board(int time) {
			List<String> same = new ArrayList<>(List.of("Standing: " + last.standing().size()));
			same.add(time < Floors.ROT ? "Tiles tire in: " + Near.clock(Floors.ROT - time) : "The tiles are tired");
			match.board(same);
			List<ServerPlayer> standing = List.copyOf(match.alive());
			// Whoever fell had lines of their own, which would stay as they were.
			for (ServerPlayer p : List.copyOf(match.everyone())) if (!standing.contains(p)) match.board(p, same);
			for (ServerPlayer p : standing) {
				int below = 0;
				while (below < Floors.COUNT - 1 && p.getY() - base.getY() < Floors.height(below)) below++;
				List<String> mine = new ArrayList<>(same);
				mine.add(1, "You are on: " + (below == Floors.COUNT - 1 ? "the last floor" : "floor " + (below + 1) + " of " + Floors.COUNT));
				match.board(p, mine);
			}
		}

		private void out(List<ServerPlayer> who) {
			List<UUID> won = last.fell(who.stream().map(ServerPlayer::getUUID).toList());
			for (ServerPlayer p : who) {
				if (won.contains(p.getUUID())) continue;
				match.title(p, "You fell", "Place " + (last.standing().size() + 1));
				match.out(p);
				String left = last.standing().size() == 1 ? "" : ", " + last.standing().size() + " are left";
				for (ServerPlayer o : List.copyOf(match.everyone())) if (o != p) { match.title(o, "", Cues.name(p) + " fell" + left + "."); Cues.sound(o, SoundEvents.BELL_BLOCK, .7f, .9f); }
			}
			if (won.isEmpty()) return;
			// The last thing the board says, because nothing changes it any more.
			board(match.time());
			finish(won, "");
		}

		@Override public void died(ServerPlayer p, DamageSource by) { if (!over() && last != null && last.standing().contains(p.getUUID())) out(List.of(p)); }
		@Override void gone(ServerPlayer p) {
			if (last == null) return;
			List<UUID> won = last.fell(List.of(p.getUUID()));
			if (won.isEmpty()) return;
			board(match.time());
			finish(won, "Nobody is left.");
		}
		@Override public void timeUp() { finish(last == null ? List.of() : last.standing(), "Nobody is left."); }
		@Override public boolean mayBreak(ServerPlayer p, BlockPos pos, BlockState s) { return false; }
		@Override public boolean mayPlace(ServerPlayer p, BlockPos pos) { return false; }
		@Override public boolean mayHurt(ServerPlayer a, ServerPlayer b) { return false; }
	}
}
