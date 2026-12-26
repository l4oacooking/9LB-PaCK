package dev.season.races;

import dev.season.Season;
import dev.season.arena.Game;
import dev.season.arena.Match;
import dev.season.arena.Round;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.pig.PigVariants;
import net.minecraft.world.entity.animal.pig.PigVariant;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Three laps on a sand track, every player on a saddled pig with a carrot on a stick. */
final class PigRace implements Game {
	PigRace() { UseItemCallback.EVENT.register((player, level, hand) -> player instanceof ServerPlayer p && Play.now != null && player.getItemInHand(hand).is(net.minecraft.world.item.Items.CARROT_ON_A_STICK) && Play.now.boost(p) ? InteractionResult.SUCCESS : InteractionResult.PASS); }

	@Override public String id() { return "races_pigs"; }
	@Override public String title() { return "Pig race"; }
	@Override public String rules() { return "Three laps on a pig. It goes where you look; right-click with the carrot for a sprint. Purple arrows make it faster, mud slower. First over the line wins."; }
	@Override public ItemStack icon() { return new ItemStack(Races.PIGS); }
	@Override public Field field() { return Field.VOID; }
	@Override public Items items() { return Items.EQUAL; }
	@Override public int minutes() { return 6; }
	@Override public int radius(int players) { return PigTrack.HALF + PigTrack.OUT + 10; }
	@Override public Round start(Match match) { return Play.now = new Play(match); }
	static void forget() { Play.now = null; }

	/** From the middle of the arena; y 0 is the ground. */
	private record Piece(int x, int y, int z, BlockState state) {}

	private static final class Runner {
		final Pig pig;
		final int number;
		/** Blocks they have come along the lap line since the start; they stand a little behind it. */
		double way, along, best;
		int sprint, ready, fast, slow, wrong;
		Runner(Pig pig, int number, double way) { this.pig = pig; this.number = number; this.way = best = way; along = (way + PigTrack.LAP) % PigTrack.LAP; }
		int lap() { return Mth.clamp((int) Math.floor(Math.max(way, 0) / PigTrack.LAP) + 1, 1, PigTrack.LAPS); }
	}

	private static final class Play implements Round {
		static Play now;
		/** A sprint, how long until the next one, and how long a boost tile and mud last after the pig has left them. In ticks. */
		private static final int SPRINT = 45, REST = 9 * 20, FAST = 30, SLOW = 6;
		/** A bit more than the walking speed of a player, so that three laps take about a minute and a half. */
		private static final double SPEED = .52;
		private static final Identifier FASTER = Season.id("races_faster"), SLOWER = Season.id("races_slower");
		private static final List<String> NAMES = List.of("Truffle", "Hamlet", "Rosie", "Turbo", "Biscuit", "Sir Oinks", "Peanut", "Comet", "Pickles", "Waffles", "Duchess", "Rocket");

		private final Match m;
		private final List<Piece> todo = new ArrayList<>();
		private final Map<UUID, Runner> runners = new LinkedHashMap<>();
		private boolean running;

		Play(Match m) {
			this.m = m;
			plan();
			// Taken from the end: the deepest first, and what was planned later on top of what was planned before.
			todo.sort(Comparator.comparingInt(Piece::y));
			java.util.Collections.reverse(todo);
		}

		// ---- the track ----

		private void put(int x, int y, int z, BlockState s) { todo.add(new Piece(x, y, z, s)); }
		private void put(int x, int y, int z, Block b) { put(x, y, z, b.defaultBlockState()); }

		private void plan() {
			int wide = PigTrack.HALF + PigTrack.OUT + 4, deep = PigTrack.OUT + 4;
			for (int x = -wide; x <= wide; x++) for (int z = -deep; z <= deep; z++) column(x, z, PigTrack.at(x, z));
			arch();
			for (int x : new int[] { -18, -9, 9, 18 }) tree(x, 0);
			pond();
			// Lamps along the outside, so the race looks good at any time of the day.
			for (int i = 0; i < 16; i++) {
				double[] at = PigTrack.point(PigTrack.LAP * (i + .5) / 16, (PigTrack.OUT - PigTrack.IN) / 2.0 + 2.2);
				int x = (int) Math.round(at[0]), z = (int) Math.round(at[1]);
				put(x, 1, z, Blocks.SPRUCE_FENCE); put(x, 2, z, Blocks.SPRUCE_FENCE); put(x, 3, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
			}
		}

		private void column(int x, int z, PigTrack.Tile t) {
			if (t == PigTrack.Tile.OUT) return;
			boolean grass = t == PigTrack.Tile.ISLAND || t == PigTrack.Tile.FENCE;
			put(x, -2, z, Blocks.STONE);
			put(x, -1, z, grass ? Blocks.DIRT : Blocks.SANDSTONE);
			double s = PigTrack.along(x, z);
			put(x, 0, z, switch (t) {
				case LINE -> ((z & 1) == 0 ? Blocks.WHITE_CONCRETE : Blocks.BLACK_CONCRETE).defaultBlockState();
				// Its arrows point where the block faces; a quarter of the way around each bend they turn.
				case BOOST -> Blocks.MAGENTA_GLAZED_TERRACOTTA.defaultBlockState().setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, Direction.fromYRot(PigTrack.yaw(s)).getOpposite());
				case MUD -> Blocks.MUD.defaultBlockState();
				case HAY, SAND -> (m.random().nextInt(9) == 0 ? Blocks.SMOOTH_SANDSTONE : m.random().nextInt(7) == 0 ? Blocks.SANDSTONE : Blocks.SAND).defaultBlockState();
				default -> Blocks.GRASS_BLOCK.defaultBlockState();
			});
			if (t == PigTrack.Tile.FENCE) { put(x, 1, z, Blocks.OAK_FENCE); return; }
			if (t == PigTrack.Tile.HAY) { put(x, 1, z, Blocks.HAY_BLOCK); put(x, 2, z, Blocks.HAY_BLOCK.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X)); return; }
			// Flowers and grass, but nothing right at the fence that looks as if one could go there.
			if (t == PigTrack.Tile.ISLAND && Math.abs(z) > 1) {
				int r = m.random().nextInt(22);
				Block b = r < 5 ? Blocks.SHORT_GRASS : r == 5 ? Blocks.POPPY : r == 6 ? Blocks.DANDELION : r == 7 ? Blocks.OXEYE_DAISY : r == 8 ? Blocks.AZURE_BLUET : null;
				if (b != null) put(x, 1, z, b);
			}
		}

		/** A gate over the start line: two posts and a chequered beam that everybody rides under. */
		private void arch() {
			for (int z : new int[] { -PigTrack.IN + 1, -PigTrack.OUT - 1 }) {
				for (int y = 1; y <= 5; y++) put(0, y, z, Blocks.DARK_OAK_LOG);
				put(0, 6, z, Blocks.GOLD_BLOCK);
				put(0, 7, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
			}
			for (int z = -PigTrack.OUT; z <= -PigTrack.IN; z++) for (int y = 5; y <= 6; y++) put(0, y, z, ((z + y) & 1) == 0 ? Blocks.WHITE_WOOL : Blocks.BLACK_WOOL);
		}

		private void tree(int x, int z) {
			for (int y = 1; y <= 4; y++) put(x, y, z, Blocks.OAK_LOG);
			BlockState leaf = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
			for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int y = 3; y <= 6; y++) {
				int far = Math.abs(dx) + Math.abs(dz);
				if (far <= (y < 5 ? 3 : 7 - y) && !(far == 0 && y < 5) && !(y == 3 && far == 3 && m.random().nextBoolean())) put(x + dx, y, z + dz, leaf);
			}
		}

		private void pond() {
			for (int x = -4; x <= 4; x++) for (int z = -1; z <= 1; z++) {
				if (Math.abs(x) == 4 && z != 0) continue;
				put(x, 0, z, Blocks.WATER);
				put(x, -1, z, Blocks.CLAY);
				if (z == 0 && Math.abs(x) == 2) put(x, 1, z, Blocks.LILY_PAD);
			}
		}

		@Override public boolean prepare() {
			for (int i = 0; i < 900 && !todo.isEmpty(); i++) {
				Piece p = todo.removeLast();
				BlockPos at = m.center().offset(p.x, p.y, p.z);
				BlockState s = p.state;
				boolean fence = s.is(Blocks.OAK_FENCE);
				if (fence) s = Block.updateFromNeighbourShapes(s, m.level(), at);
				m.level().setBlock(at, s, (fence ? Block.UPDATE_NEIGHBORS : Block.UPDATE_KNOWN_SHAPE) | Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
			}
			return todo.isEmpty();
		}

		// ---- the start ----

		private Vec3 at(double way, double side) { double[] p = PigTrack.point(way, side); return m.center().getBottomCenter().add(p[0], 1, p[1]); }

		@Override public void enter(ServerPlayer p) {
			int n = runners.size();
			// Four beside each other, the next row behind them.
			double side = -3 + 2 * (n % 4), way = -4 - 3.2 * (n / 4);
			Pig pig = EntityType.PIG.create(m.level(), EntitySpawnReason.TRIGGERED);
			if (pig == null) return;
			Vec3 at = at(way, side);
			float yaw = PigTrack.yaw(way);
			pig.snapTo(at.x, at.y, at.z, yaw, 0);
			pig.setYBodyRot(yaw);
			pig.setYHeadRot(yaw);
			pig.removeFreeWill();
			pig.setInvulnerable(true);
			pig.setPersistenceRequired();
			pig.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(net.minecraft.world.item.Items.SADDLE));
			pig.setCustomName(Component.literal(NAMES.get(n % NAMES.size())));
			var kinds = m.level().registryAccess().lookupOrThrow(Registries.PIG_VARIANT);
			pig.setComponent(DataComponents.PIG_VARIANT, kinds.getOrThrow(List.of(PigVariants.TEMPERATE, PigVariants.WARM, PigVariants.COLD).get(n % 3)));
			pig.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(SPEED);
			m.level().addFreshEntity(pig);
			runners.put(p.getUUID(), new Runner(pig, n, way));
			// Until it begins they stand beside their pig.
			m.place(p, at(way - 1.5, side), yaw);
		}

		@Override public void begin() {
			running = true;
			for (ServerPlayer p : m.alive()) {
				m.give(p, carrot());
				// In the other hand, too: without it the pig would stop when somebody turns the mouse wheel.
				p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, carrot());
				ride(p, runners.get(p.getUUID()));
			}
			m.title(null, "Go!", "Three laps");
			for (ServerPlayer p : m.alive()) p.level().playSound(null, p.blockPosition(), SoundEvents.PIG_AMBIENT, SoundSource.PLAYERS, 1, .8f + m.random().nextFloat() * .5f);
		}

		/** Whoever has thrown both carrots away could not steer any more. */
		private void carrot(ServerPlayer p) {
			for (var hand : net.minecraft.world.InteractionHand.values()) if (p.getItemInHand(hand).is(net.minecraft.world.item.Items.CARROT_ON_A_STICK)) return;
			m.clearItems(p);
			p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, carrot());
		}
		private static ItemStack carrot() {
			ItemStack s = new ItemStack(net.minecraft.world.item.Items.CARROT_ON_A_STICK);
			s.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
			return s;
		}

		private void ride(ServerPlayer p, Runner r) {
			if (r == null || p.getVehicle() == r.pig) return;
			p.stopRiding();
			r.pig.ejectPassengers();
			p.startRiding(r.pig, true, false);
		}

		// ---- the race ----

		@Override public void tick() {
			if (!running) return;
			List<ServerPlayer> there = new ArrayList<>();
			for (ServerPlayer p : m.alive()) {
				Runner r = runners.get(p.getUUID());
				if (r == null) continue;
				ride(p, r);
				if (m.time() % 20 == 0) carrot(p);
				if (r.pig.getY() < m.center().getY() - 4) back(p, r);
				step(p, r);
				if (r.way >= PigTrack.LAPS * PigTrack.LAP) there.add(p);
			}
			if (!there.isEmpty()) { end(there); return; }
			if (m.time() % 5 == 0) board();
		}

		private void step(ServerPlayer p, Runner r) {
			double x = r.pig.getX() - m.center().getX() - .5, z = r.pig.getZ() - m.center().getZ() - .5, along = PigTrack.along(x, z), by = PigTrack.step(r.along, along);
			int lap = r.lap();
			r.way += by;
			r.along = along;
			if (r.lap() > lap && r.way > r.best) {
				m.title(p, r.lap() == PigTrack.LAPS ? "Last lap" : "Lap " + r.lap(), Standing.word(place(r)) + " place");
				p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 1, 1.4f);
			}
			// Only seen over a while, because a pig that is pushed aside goes back a little, too.
			r.wrong = by < -.02 ? r.wrong + 1 : Math.max(0, r.wrong - 3);
			if (r.wrong == 25) m.title(p, "Turn around", "The race goes the other way");
			r.best = Math.max(r.best, r.way);

			PigTrack.Tile t = PigTrack.at((int) Math.round(x), (int) Math.round(z));
			if (t == PigTrack.Tile.BOOST && r.fast < FAST - 5) { r.fast = FAST; p.level().playSound(null, r.pig.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, .5f, 1.5f); } else if (t == PigTrack.Tile.BOOST) r.fast = FAST;
			if (t == PigTrack.Tile.MUD) r.slow = SLOW;
			if (r.sprint > 0) r.sprint--;
			if (r.ready > 0 && --r.ready == 0) p.level().playSound(null, r.pig.blockPosition(), SoundEvents.PIG_AMBIENT, SoundSource.PLAYERS, .7f, 1.3f);
			if (r.fast > 0) r.fast--;
			if (r.slow > 0) r.slow--;
			speed(r.pig, FASTER, (r.sprint > 0 ? .45 : 0) + (r.fast > 0 ? .55 : 0));
			speed(r.pig, SLOWER, r.slow > 0 ? -.5 : 0);
			if ((r.sprint > 0 || r.fast > 0) && m.time() % 2 == 0) m.level().sendParticles(ParticleTypes.CLOUD, r.pig.getX(), r.pig.getY() + .2, r.pig.getZ(), 2, .2, .1, .2, .01);
		}

		private static void speed(Pig pig, Identifier id, double by) {
			AttributeInstance a = pig.getAttribute(Attributes.MOVEMENT_SPEED);
			AttributeModifier old = a.getModifier(id);
			// Every change is sent to all players, so only when there is one.
			if (by == 0) { if (old != null) a.removeModifier(id); } else if (old == null || old.amount() != by) a.addOrUpdateTransientModifier(new AttributeModifier(id, by, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		}

		/** The sprint: the pig squeals and runs, then it has to rest. */
		boolean boost(ServerPlayer p) {
			Runner r = runners.get(p.getUUID());
			if (!running || r == null || p.level() != m.level() || !m.alive().contains(p)) return false;
			if (r.ready > 0) return true;
			r.sprint = SPRINT;
			r.ready = REST;
			for (var hand : net.minecraft.world.InteractionHand.values()) if (p.getItemInHand(hand).is(net.minecraft.world.item.Items.CARROT_ON_A_STICK)) p.getCooldowns().addCooldown(p.getItemInHand(hand), REST);
			p.level().playSound(null, r.pig.blockPosition(), SoundEvents.PIG_HURT, SoundSource.PLAYERS, .8f, 1.5f);
			return true;
		}

		private void back(ServerPlayer p, Runner r) {
			Vec3 at = at(r.along, 0);
			r.pig.teleportTo(at.x, at.y, at.z);
			r.pig.resetFallDistance();
			ride(p, r);
		}

		private int place(Runner r) { return 1 + (int) runners.values().stream().filter(o -> o.way > r.way).count(); }

		private void board() {
			for (ServerPlayer p : m.everyone()) {
				Runner r = runners.get(p.getUUID());
				List<String> lines = new ArrayList<>();
				if (r != null && m.alive().contains(p)) {
					lines.add("Lap: " + r.lap() + " of " + PigTrack.LAPS);
					lines.add("Place: " + Standing.word(place(r)) + " of " + runners.size());
					lines.add("Sprint: " + (r.ready == 0 ? "right-click" : (r.ready + 19) / 20 + " s"));
					lines.add("Your pig: " + r.pig.getCustomName().getString());
				}
				m.board(p, lines);
			}
		}

		private void end(List<ServerPlayer> winners) { running = false; m.win(winners.stream().map(ServerPlayer::getUUID).toList()); }

		@Override public void died(ServerPlayer p, DamageSource by) { Runner r = runners.get(p.getUUID()); if (r != null) back(p, r); }
		@Override public void left(ServerPlayer p) {
			Runner r = runners.remove(p.getUUID());
			if (r != null) r.pig.discard();
			if (running && m.alive().size() == 1) end(m.alive());
		}
		@Override public boolean mayBreak(ServerPlayer p, BlockPos pos, BlockState state) { return false; }
		@Override public boolean mayPlace(ServerPlayer p, BlockPos pos) { return false; }
		@Override public boolean mayHurt(ServerPlayer a, ServerPlayer v) { return false; }

		/** Whoever is farthest. */
		@Override public void timeUp() {
			double most = m.alive().stream().map(p -> runners.get(p.getUUID())).filter(java.util.Objects::nonNull).mapToDouble(r -> r.way).max().orElse(0);
			end(m.alive().stream().filter(p -> runners.containsKey(p.getUUID()) && runners.get(p.getUUID()).way >= most).toList());
		}
	}
}
