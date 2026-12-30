package dev.season.arena;

import dev.season.Season;
import dev.season.api.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.random.RandomGenerator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;

/** Everybody starts with nothing on a ring around the best chests. Run in and risk it, or run away and find the others out in the land. */
final class HungerGames implements Game {
	@Override public String id() { return "hunger_games"; }
	@Override public String title() { return "Hunger games"; }
	@Override public String rules() { return "Start with nothing. The best chests are in the middle, more are hidden around. No fighting in the first 30 seconds, no elytra. The last one standing wins."; }
	@Override public ItemStack icon() { return new ItemStack(net.minecraft.world.item.Items.GOLDEN_APPLE); }
	@Override public Field field() { return Field.WILD; }
	@Override public Items items() { return Items.EQUAL; }
	@Override public int minPlayers() { return 3; }
	@Override public long cost() { return 1000; }
	@Override public int minutes() { return 12; }
	@Override public int radius(int players) { return 70 + players * 10; }
	@Override public boolean noFlying() { return true; }
	@Override public Round start(Match match) { return new Play(match); }

	static ItemStack stack(Loot.Pick pick) { return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(pick.item())), pick.count()); }

	private static final class Play implements Round {
		static final int PEACE = 30 * 20, REFILL = 5 * 60 * 20;
		/** Half the width of the paved place, and how far away everybody starts. */
		private static final int PAVED = 8, SLOPE = 7, RING = 18, ROOM = 12;
		private final Match m;
		private final Shrink shrink;
		private final RandomGenerator random;
		private final List<BlockPos> chests = new ArrayList<>(), pads = new ArrayList<>();
		private final List<int[]> columns = new ArrayList<>();
		private final Map<UUID, Integer> kills = new HashMap<>();
		private int entered, wanted, tries;

		Play(Match m) {
			this.m = m;
			random = new java.util.SplittableRandom(m.random().nextLong());
			shrink = new Shrink(3 * 60 * 20, 11 * 60 * 20, m.radius(), 7, 5);
			for (int x = -PAVED - SLOPE; x <= PAVED + SLOPE; x++) for (int z = -PAVED - SLOPE; z <= PAVED + SLOPE; z++) if (Math.hypot(x, z) <= PAVED + SLOPE + 0.3) columns.add(new int[] { x, z });
			// From the middle outwards, so that slopes at the edge fit what is already there.
			columns.sort(java.util.Comparator.comparingDouble(c -> -Math.hypot(c[0], c[1])));
			wanted = 12 + 4 * m.alive().size();
		}

		private void set(BlockPos at, BlockState s) { m.level().setBlock(at, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS); }

		/** Some columns per tick: first the ground in the middle, then what stands on it, then a place for everybody, then the chests outside. */
		@Override public boolean prepare() {
			for (int i = 0; i < 60 && !columns.isEmpty(); i++) flatten(columns.removeLast());
			if (!columns.isEmpty()) return false;
			if (pads.isEmpty()) { build(); return false; }
			for (int i = 0; i < 6 && wanted > 0; i++) hide();
			return wanted == 0;
		}

		private void flatten(int[] c) {
			BlockPos mid = m.center().offset(c[0], 0, c[1]);
			double d = Math.hypot(c[0], c[1]);
			// Outside of the paving the edge of a hill is only cut back a little, so that no wall is left standing.
			int low = d <= PAVED + 0.5 ? 1 : 1 + (int) Math.round((d - PAVED) * 1.2);
			for (int y = ROOM + 14; y >= low; y--) if (!m.level().getBlockState(mid.above(y)).isAir()) set(mid.above(y), Blocks.AIR.defaultBlockState());
			if (d > PAVED + 0.5) {
				// Where the land is lower, a slope of the same ground leads up, so that everybody can walk in from their side.
				BlockPos top = mid.below((int) Math.round(d - PAVED)), g = m.ground(mid.getX(), mid.getZ());
				BlockState soil = m.level().getBlockState(g);
				if (!soil.isFaceSturdy(m.level(), g, Direction.UP) || soil.hasBlockEntity()) soil = Blocks.COARSE_DIRT.defaultBlockState();
				for (int y = g.getY() + 1; y <= top.getY(); y++) set(top.atY(y), soil);
				return;
			}
			set(mid, floor(c[0], c[1], d));
			for (int y = 1; y < 24; y++) {
				BlockState there = m.level().getBlockState(mid.below(y));
				if (there.isFaceSturdy(m.level(), mid.below(y), Direction.UP)) break;
				set(mid.below(y), (random.nextInt(4) == 0 ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE).defaultBlockState());
			}
		}

		/** A round floor with a star in it, worn at the edge. */
		private BlockState floor(int x, int z, double d) {
			int r = random.nextInt(10);
			if (d > PAVED - 0.6) return (r < 4 ? Blocks.MOSSY_STONE_BRICKS : r < 6 ? Blocks.CRACKED_STONE_BRICKS : r < 7 ? Blocks.MOSSY_COBBLESTONE : Blocks.STONE_BRICKS).defaultBlockState();
			if (Math.abs(d - 5.4) < 0.5) return Blocks.POLISHED_DEEPSLATE.defaultBlockState();
			if (d < 5 && (x == 0 || z == 0 || Math.abs(x) == Math.abs(z))) return Blocks.POLISHED_ANDESITE.defaultBlockState();
			return (r < 2 ? Blocks.CRACKED_STONE_BRICKS : r < 3 ? Blocks.MOSSY_STONE_BRICKS : Blocks.STONE_BRICKS).defaultBlockState();
		}

		private void build() {
			BlockPos c = m.center();
			// Four posts with a frame on top and a lantern in the middle: visible from far away and no place to hide in.
			for (int x : new int[] { -4, 4 }) for (int z : new int[] { -4, 4 }) {
				set(c.offset(x, 1, z), Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
				for (int y = 2; y <= 5; y++) set(c.offset(x, y, z), Blocks.DARK_OAK_LOG.defaultBlockState());
				set(c.offset(x, 7, z), Blocks.LANTERN.defaultBlockState());
				set(c.offset(x, 6, z), Blocks.GOLD_BLOCK.defaultBlockState());
			}
			BlockState beam = Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
			for (int i = -3; i <= 3; i++) {
				for (int side : new int[] { -4, 4 }) { set(c.offset(i, 5, side), beam); set(c.offset(side, 5, i), beam); }
				if (i != 0) { set(c.offset(i, 5, 0), beam); set(c.offset(0, 5, i), beam); }
			}
			set(c.offset(0, 5, 0), Blocks.DARK_OAK_PLANKS.defaultBlockState());
			set(c.offset(0, 4, 0), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
			// The chests stand in a circle on a low step around a pile of hay and melons, which are something to eat, too.
			for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) set(c.offset(x, 1, z), (x == 0 || z == 0 ? Blocks.HAY_BLOCK : Blocks.MELON).defaultBlockState());
			set(c.offset(0, 2, 0), Blocks.CRAFTING_TABLE.defaultBlockState());
			for (Direction d : Direction.Plane.HORIZONTAL) {
				BlockPos at = c.above().relative(d, 3);
				chest(at, d);
				chest(at.relative(d.getClockWise(), 2).relative(d.getOpposite()), d);
			}
			int of = Math.max(1, m.alive().size());
			for (int i = 0; i < of; i++) {
				double[] p = Spots.ring(i, of, RING);
				BlockPos g = m.ground(c.getX() + (int) Math.round(p[0]), c.getZ() + (int) Math.round(p[1]));
				for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
					for (int y = 1; y <= 3; y++) set(g.offset(x, y, z), Blocks.AIR.defaultBlockState());
					set(g.offset(x, 0, z), (x == 0 && z == 0 ? Blocks.CHISELED_STONE_BRICKS : x == 0 || z == 0 ? Blocks.STONE_BRICKS : Blocks.MOSSY_STONE_BRICKS).defaultBlockState());
				}
				pads.add(g);
			}
		}

		private void chest(BlockPos at, Direction to) {
			set(at, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, to));
			chests.add(at);
			fill(at, chests.size() <= 8);
		}

		private void fill(BlockPos at, boolean good) {
			if (!(m.level().getBlockEntity(at) instanceof Container box)) return;
			box.clearContent();
			for (Loot.Pick pick : Loot.chest(random, good)) {
				int slot;
				do slot = random.nextInt(box.getContainerSize()); while (!box.getItem(slot).isEmpty());
				box.setItem(slot, stack(pick));
			}
			box.setChanged();
		}

		/** One more chest somewhere outside, on dry ground and not next to another one. A lantern shows it from some way off. */
		private void hide() {
			// On an island there may not be room for all of them.
			if (tries++ > 600) { wanted = 0; return; }
			double a = random.nextDouble() * 2 * Math.PI, r = RING + 10 + Math.sqrt(random.nextDouble()) * (m.radius() - RING - 16);
			BlockPos g = m.ground(m.center().getX() + (int) (Math.sin(a) * r), m.center().getZ() + (int) (Math.cos(a) * r));
			if (!m.level().getBlockState(g).isFaceSturdy(m.level(), g, Direction.UP) || chests.stream().anyMatch(c -> c.distSqr(g) < 12 * 12)) return;
			chest(g.above(), Direction.from2DDataValue(random.nextInt(4)));
			BlockPos light = g.above().relative(Direction.from2DDataValue(random.nextInt(4)));
			if (m.level().getBlockState(light).canBeReplaced() && m.level().getFluidState(light).isEmpty() && m.level().getBlockState(light.below()).isFaceSturdy(m.level(), light.below(), Direction.UP)) set(light, Blocks.LANTERN.defaultBlockState());
			wanted--;
		}

		@Override public void enter(ServerPlayer p) {
			m.clearItems(p);
			BlockPos pad = pads.get(entered++ % pads.size());
			m.place(p, Vec3.atBottomCenterOf(pad.above()), Spots.inwards(pad.getX() - m.center().getX(), pad.getZ() - m.center().getZ()));
		}

		@Override public void begin() { m.title(null, "Run!", "No fighting for " + PEACE / 20 + " seconds"); }

		@Override public void tick() {
			int t = m.time();
			if (t == PEACE) m.title(null, "", "The fighting begins");
			if (t == REFILL) {
				for (BlockPos c : chests) {
					fill(c, true);
					m.level().sendParticles(ParticleTypes.HAPPY_VILLAGER, c.getX() + 0.5, c.getY() + 1.2, c.getZ() + 0.5, 12, 0.4, 0.3, 0.4, 0);
				}
				m.title(null, "", "All chests are full again, and better than before");
			}
			Shrink.Step s = shrink.at(t);
			if (s != null) { m.border(s.radius(), s.ticks()); m.title(null, "", "The border is closing in"); }
			decide();
			if (t % 20 == 0) boards(t);
		}

		private void boards(int t) {
			for (ServerPlayer p : m.everyone()) {
				List<String> lines = new ArrayList<>(List.of("Alive: " + m.alive().size()));
				if (t < PEACE) lines.add("Peace: " + Clock.text(PEACE - t));
				if (t < REFILL) lines.add("Refill: " + Clock.text(REFILL - t));
				int until = shrink.until(t);
				lines.add(until < 0 ? "Border: closed" : until == 0 ? "Border: closing in" : "Border: " + Clock.text(until));
				if (kills.containsKey(p.getUUID())) lines.add("You caught: " + kills.get(p.getUUID()));
				m.board(p, lines);
			}
		}

		private void decide() {
			List<ServerPlayer> alive = m.alive();
			if (alive.size() != 1) return;
			// The last thing the board says, because nothing changes it any more.
			boards(m.time());
			m.win(List.of(alive.getFirst().getUUID()));
		}

		@Override public void died(ServerPlayer p, DamageSource by) {
			ServerPlayer killer = by.getEntity() instanceof ServerPlayer k && k != p ? k : null;
			if (killer != null) kills.merge(killer.getUUID(), 1, Integer::sum);
			m.dropItems(p);
			m.out(p);
			decide();
			String name = p.getGameProfile().name();
			if (m.alive().size() > 1) m.title(null, "", (killer == null ? name + " is out" : killer.getGameProfile().name() + " got " + name) + ", " + m.alive().size() + " are left");
			m.title(p, "You are out", "Click to look at the others");
		}

		@Override public void left(ServerPlayer p) { decide(); }
		@Override public boolean mayHurt(ServerPlayer a, ServerPlayer v) { return m.time() >= PEACE; }
		@Override public void timeUp() { m.win(m.alive().stream().map(ServerPlayer::getUUID).toList()); }
	}
}
