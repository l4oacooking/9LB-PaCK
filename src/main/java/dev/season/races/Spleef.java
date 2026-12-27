package dev.season.races;

import dev.season.arena.Game;
import dev.season.arena.Match;
import dev.season.arena.Round;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** Dig the snow away under the others. Three floors, a shovel, and every block gives a snowball to throw. */
final class Spleef implements Game {
	Spleef() { UseItemCallback.EVENT.register((player, level, hand) -> player instanceof ServerPlayer p && Play.now != null && player.getItemInHand(hand).is(net.minecraft.world.item.Items.SNOWBALL) && Play.now.throwOne(p, hand) ? InteractionResult.SUCCESS : InteractionResult.PASS); }

	@Override public String id() { return "races_spleef"; }
	@Override public String title() { return "Spleef"; }
	@Override public String rules() { return "Dig the snow away under the others. Every block gives a snowball that breaks snow and pushes people. Who falls through all three floors is out, the last one wins."; }
	@Override public ItemStack icon() { return new ItemStack(Races.SPLEEF); }
	@Override public Field field() { return Field.VOID; }
	@Override public Items items() { return Items.EQUAL; }
	@Override public int minutes() { return 8; }
	@Override public int radius(int players) { return SnowFloor.radius(players) + 14; }
	@Override public Round start(Match match) { return Play.now = new Play(match); }
	static void forget() { Play.now = null; }

	/** A snowball that digs. The players' games see a normal one. */
	private static final class Ball extends Snowball {
		private final Play play;
		Ball(ServerLevel level, ServerPlayer by, ItemStack stack, Play play) { super(level, by, stack); this.play = play; }

		@Override protected void onHitBlock(BlockHitResult hit) {
			super.onHitBlock(hit);
			if (!level().isClientSide()) play.dig(hit.getBlockPos());
		}
		@Override protected void onHitEntity(EntityHitResult hit) {
			super.onHitEntity(hit);
			if (!(hit.getEntity() instanceof ServerPlayer p) || p == getOwner() || !play.m.alive().contains(p)) return;
			Vec3 push = getDeltaMovement().multiply(1, 0, 1).normalize();
			p.knockback(.55, -push.x, -push.z);
			// Tells the player's own game, which decides about its steps.
			p.hurtMarked = true;
			p.level().playSound(null, p.blockPosition(), SoundEvents.SNOW_HIT, SoundSource.PLAYERS, 1, .8f);
		}
	}

	private static final class Play implements Round {
		/** The one that goes on, there is never more than one. */
		static Play now;
		/** How long a ring is ice before it falls. */
		private static final int WARN = 3 * 20;

		final Match m;
		private final int full, last;
		private final List<BlockPos> todo = new ArrayList<>();
		private final Map<UUID, Integer> dug = new HashMap<>();
		private boolean running;

		Play(Match m) {
			this.m = m;
			full = SnowFloor.radius(m.alive().size());
			last = SnowFloor.CALM + (full - 1 - SnowFloor.LEAST) * SnowFloor.EVERY;
			for (int f = 0; f < SnowFloor.FLOORS; f++) for (int x = -full - 2; x <= full + 2; x++) for (int z = -full - 2; z <= full + 2; z++) if (SnowFloor.inside(x, z, full + 1)) todo.add(floor(f).offset(x, 0, z));
		}

		private BlockPos floor(int f) { return m.center().below(f * SnowFloor.GAP); }
		private int of(BlockPos pos) { return (m.center().getY() - pos.getY()) / SnowFloor.GAP; }
		private void set(BlockPos at, Block b) { set(at, b.defaultBlockState()); }
		private void set(BlockPos at, BlockState s) { m.level().setBlock(at, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS); }

		@Override public boolean prepare() {
			for (int i = 0; i < 500 && !todo.isEmpty(); i++) {
				BlockPos at = todo.removeLast();
				int x = at.getX() - m.center().getX(), z = at.getZ() - m.center().getZ();
				if (SnowFloor.inside(x, z, full)) set(at, SnowFloor.light(x, z, of(at)) ? Blocks.CLAY : Blocks.SNOW_BLOCK); else rim(at, x, z);
			}
			return todo.isEmpty();
		}

		/** A wooden rail around every floor, so that at first nobody falls off the side. */
		private void rim(BlockPos at, int x, int z) {
			set(at, Blocks.STRIPPED_SPRUCE_LOG);
			long corner = Math.round(Math.toDegrees(Math.atan2(z, x)) / 30) * 30;
			boolean post = Math.abs(Mth.degreesDifference((float) corner, (float) Math.toDegrees(Math.atan2(z, x)))) < 28f / full;
			if (post) { set(at.above(), Blocks.SPRUCE_LOG); set(at.above(2), Blocks.SPRUCE_LOG); set(at.above(3), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false)); return; }
			m.level().setBlock(at.above(), Block.updateFromNeighbourShapes(Blocks.SPRUCE_FENCE.defaultBlockState(), m.level(), at.above()), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
		}

		@Override public void enter(ServerPlayer p) {
			List<ServerPlayer> all = m.alive();
			double a = 2 * Math.PI * all.indexOf(p) / Math.max(1, all.size());
			m.place(p, floor(0).above().getBottomCenter().add(Math.cos(a) * full * .7, 0, Math.sin(a) * full * .7), (float) Math.toDegrees(a) + 90);
		}

		@Override public void begin() {
			running = true;
			ItemStack shovel = new ItemStack(net.minecraft.world.item.Items.DIAMOND_SHOVEL);
			shovel.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
			shovel.enchant(m.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.EFFICIENCY), 5);
			for (ServerPlayer p : m.alive()) m.give(p, shovel.copy());
			m.title(null, "Dig!", "The last one standing wins");
		}

		@Override public void tick() {
			List<ServerPlayer> down = m.alive().stream().filter(p -> p.getY() < floor(SnowFloor.FLOORS - 1).getY() - 3).toList();
			if (!down.isEmpty()) out(down);
			if (!running) return;
			shrink();
			if (m.time() % 10 == 0) board();
		}

		/** Whoever falls in the same moment falls together: if nobody is left, they share it. */
		private void out(List<ServerPlayer> down) {
			for (ServerPlayer p : down) {
				m.out(p);
				m.title(p, "You fell", m.alive().isEmpty() ? "" : m.alive().size() + (m.alive().size() == 1 ? " is" : " are") + " still up there");
				m.level().playSound(null, m.center(), SoundEvents.SNOW_GOLEM_DEATH, SoundSource.PLAYERS, 3, .8f);
			}
			List<UUID> left = m.alive().stream().map(ServerPlayer::getUUID).toList();
			if (left.size() == 1) end(left); else if (left.isEmpty()) end(down.stream().map(ServerPlayer::getUUID).toList());
		}

		private void end(List<UUID> winners) {
			running = false;
			// The last thing the board says, because nothing changes it any more.
			board();
			m.win(winners);
		}

		/** After a while the floors get smaller, ring by ring. Each turns to ice first, so that everybody sees it coming. */
		private void shrink() {
			int t = m.time(), reach = SnowFloor.reach(full, t), soon = SnowFloor.reach(full, t + WARN), before = SnowFloor.reach(full, t - 1);
			if (t == SnowFloor.CALM - WARN) {
				ring(full + 1.5, full, at -> { for (int y = 0; y <= 3; y++) crumble(at.above(y)); });
				m.title(null, "", "The floors are getting smaller");
			}
			if (soon < SnowFloor.reach(full, t + WARN - 1)) {
				ring(soon + 1, soon, at -> { if (snow(m.level().getBlockState(at))) set(at, Blocks.PACKED_ICE); });
				for (int f = 0; f < SnowFloor.FLOORS; f++) m.level().playSound(null, floor(f), SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 1.4f, .6f);
			}
			if (reach < before) ring(before + 1, reach, this::crumble);
			// Should two never meet on the last bit, the snow itself decides.
			if (t > last + 20 * 20 && t % 12 == 0) for (int f = 0; f < SnowFloor.FLOORS; f++) crumble(floor(f).offset(m.random().nextInt(2 * SnowFloor.LEAST + 1) - SnowFloor.LEAST, 0, m.random().nextInt(2 * SnowFloor.LEAST + 1) - SnowFloor.LEAST));
		}

		/** Everything inside of one circle but not of the smaller one, on all floors. */
		private void ring(double outer, double inner, java.util.function.Consumer<BlockPos> what) {
			int r = (int) Math.ceil(outer) + 1;
			for (int f = 0; f < SnowFloor.FLOORS; f++) for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) if (SnowFloor.inside(x, z, outer) && !SnowFloor.inside(x, z, inner)) what.accept(floor(f).offset(x, 0, z));
		}

		private void crumble(BlockPos at) {
			BlockState s = m.level().getBlockState(at);
			if (s.isAir()) return;
			m.level().setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
			if (m.random().nextInt(3) == 0) m.level().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, s), at.getX() + .5, at.getY() + .5, at.getZ() + .5, 5, .3, .3, .3, .05);
		}

		private static boolean snow(BlockState s) { return s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.CLAY); }

		/** True if there was snow. */
		boolean dig(BlockPos pos) {
			BlockState s = m.level().getBlockState(pos);
			if (!running || !snow(s) && !s.is(Blocks.PACKED_ICE)) return false;
			return m.level().destroyBlock(pos, false);
		}

		/** The snow goes away here and not in the normal way, because its drops would fall through the hole. */
		@Override public boolean mayBreak(ServerPlayer p, BlockPos pos, BlockState state) {
			if (snow(state) && dig(pos)) {
				dug.merge(p.getUUID(), 1, Integer::sum);
				if (p.getInventory().countItem(net.minecraft.world.item.Items.SNOWBALL) < 32) m.give(p, new ItemStack(net.minecraft.world.item.Items.SNOWBALL));
			}
			return false;
		}
		@Override public boolean mayPlace(ServerPlayer p, BlockPos pos) { return false; }
		@Override public boolean mayHurt(ServerPlayer a, ServerPlayer v) { return false; }
		@Override public boolean use(ServerPlayer p, BlockPos pos) { return true; }

		boolean throwOne(ServerPlayer p, InteractionHand hand) {
			if (!running || p.level() != m.level() || !m.alive().contains(p)) return false;
			ItemStack held = p.getItemInHand(hand);
			Ball b = new Ball(m.level(), p, held.copyWithCount(1), this);
			b.shootFromRotation(p, p.getXRot(), p.getYRot(), 0, 1.6f, .6f);
			m.level().addFreshEntity(b);
			m.level().playSound(null, p.blockPosition(), SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, .5f, .5f);
			held.shrink(1);
			return true;
		}

		@Override public void died(ServerPlayer p, DamageSource by) { out(List.of(p)); }
		@Override public void left(ServerPlayer p) { List<UUID> left = m.alive().stream().map(ServerPlayer::getUUID).toList(); if (left.size() == 1 && running) end(left); }
		@Override public void timeUp() { end(m.alive().stream().map(ServerPlayer::getUUID).toList()); }

		private void board() {
			int next = m.time() < SnowFloor.CALM ? SnowFloor.CALM - m.time() : SnowFloor.EVERY - (m.time() - SnowFloor.CALM) % SnowFloor.EVERY;
			for (ServerPlayer p : m.everyone()) {
				List<String> lines = new ArrayList<>(List.of("Still in: " + m.alive().size(), m.time() >= last ? "Next ring: none" : "Next ring: " + (next + 19) / 20 + " s"));
				if (m.alive().contains(p)) { lines.add("Your floor: " + (1 + Mth.clamp((m.center().getY() - p.getBlockY() + SnowFloor.GAP - 2) / SnowFloor.GAP, 0, SnowFloor.FLOORS - 1)) + " of " + SnowFloor.FLOORS); }
				lines.add("Dug: " + dug.getOrDefault(p.getUUID(), 0));
				m.board(p, lines);
			}
		}
	}
}
