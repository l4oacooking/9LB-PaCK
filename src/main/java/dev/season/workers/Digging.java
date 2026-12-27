package dev.season.workers;

import dev.season.api.Clock;
import dev.season.api.Money;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * One person digging one hole. How far they are is in {@link Job.Dig} and saved; what is in here is only the swing of the pickaxe and may get lost.
 * They look at the world again before every block, so a chest that was put there meanwhile, or land that has become somebody's home, is left alone.
 */
final class Digging {
	/** With so many stacks on the back they walk to the chest. */
	private static final int PACK = 18;
	/** So many heaps may lie at the edge before they stop and ask: more of them would make the game slow for everybody around. */
	static final int MOST_LYING = 150;
	/** Farther from the hole than this no chest is used. */
	static final int CHEST_FAR = 48;
	/** How many empty places they look at per tick. */
	private static final int LOOK = 1500;
	/** Sand slides and water runs in, but at some point it is enough. */
	private static final int SWEEPS = 4;
	/** So many ticks they wait beside the hole for a moment in which nobody looks, before they come anyway. */
	private static final int SHY = 200;

	private BlockPos target;
	private Vec3 place;
	private boolean anyway, full;
	private float progress;
	private int stage = -1, pause, waited;

	void tick(MinecraftServer server, Person p, Job job) {
		Job.Dig d = job.dig().orElseThrow();
		ServerLevel level = server.getLevel(job.dim());
		if (level == null) { Crew.stop(server, p, p.name() + " could not get there."); return; }
		int[] c = d.box().cell(Math.min(d.cursor(), d.box().cells() - 1));
		BlockPos at = new BlockPos(c[0], c[1], c[2]);
		Crew.keep(level, at);
		if (!level.isPositionEntityTicking(at)) return;
		Worker body = Crew.body(p.id());
		// Too far to walk: away from there first, and here again after that.
		if (body != null && (body.level() != level || away(d.box(), body.position()) > CHEST_FAR + 12)) { Crew.leave(server, p.id()); return; }
		if (body == null) { place = null; anyway = false; come(server, level, p, d.box()); return; }
		body.idle = false;
		Crew.keep(level, body.blockPosition());
		if (pause > 0) { pause--; return; }
		if (d.finished() || d.full() > 0 || job.pack().size() >= PACK || full) { unload(server, level, p, job, d, body); return; }
		if (target == null) { next(server, level, p, job, d); return; }
		dig(server, level, p, job, d, body);
	}

	/** They come from somewhere around, where nobody sees it happen, and walk the rest. */
	private void come(MinecraftServer server, ServerLevel level, Person p, Box b) {
		Vec3 middle = new Vec3((b.x0() + b.x1()) / 2.0, b.y1() + 1, (b.z0() + b.z1()) / 2.0);
		Vec3 from = waited++ % 5 == 0 ? Spots.unseen(level, middle, 7, waited < 20 ? 14 : 30, level.random) : null;
		if (from == null && waited > SHY) { from = Spots.stand(level, BlockPos.containing(middle), 8, 5); if (from == null) from = middle; }
		if (from == null) return;
		waited = 0;
		Crew.appear(level, p, from);
	}

	/** Whether somebody can walk to the hole from where they are. */
	static boolean near(Job job, Worker body) { return body.level().dimension().equals(job.dim()) && away(job.dig().orElseThrow().box(), body.position()) <= CHEST_FAR; }

	void stop(ServerLevel level, Worker body) { if (target != null) crack(level, body, -1); }

	static double away(Box b, Vec3 v) {
		double x = Math.max(Math.max(b.x0() - v.x, v.x - b.x1() - 1), 0), y = Math.max(Math.max(b.y0() - v.y, v.y - b.y1() - 1), 0), z = Math.max(Math.max(b.z0() - v.z, v.z - b.z1() - 1), 0);
		return Math.sqrt(x * x + y * y + z * z);
	}

	/** Goes on to the next block there is something to do with. */
	private void next(MinecraftServer server, ServerLevel level, Person p, Job job, Job.Dig d) {
		long cells = d.box().cells(), n = d.cursor();
		int ores = 0;
		boolean wet = false;
		for (int i = 0; i < LOOK && n < cells; i++, n++) {
			int[] c = d.box().cell(n);
			BlockPos pos = new BlockPos(c[0], c[1], c[2]);
			if (!level.isLoaded(pos)) break;
			BlockState s = level.getBlockState(pos);
			if (s.isAir() || Rules.foreign(level, pos, job.customer())) continue;
			if (Rules.liquid(s)) { drain(level, d.box(), pos.getY(), job.customer()); wet = true; continue; }
			if (Rules.treasure(s)) { if (Glows.add(level, job.customer(), pos)) ores++; continue; }
			if (Rules.digs(level, pos, s)) { target = pos; place = null; anyway = false; progress = 0; stage = -1; break; }
		}
		Job.Dig after = d.at(n).ores(ores);
		if (wet) after = after.again();
		if (n >= cells) after = after.found() > 0 && after.sweep() < SWEEPS - 1 ? after.nextSweep() : after.end();
		if (!after.equals(d)) Crew.save(server, p.with(job.with(after)));
	}

	private void dig(MinecraftServer server, ServerLevel level, Person p, Job job, Job.Dig d, Worker body) {
		BlockState s = level.getBlockState(target);
		if (!Rules.digs(level, target, s) || Rules.foreign(level, target, job.customer())) { crack(level, body, -1); target = null; return; }
		Vec3 mid = Vec3.atCenterOf(target);
		if (!anyway && body.getEyePosition().distanceTo(mid) > (progress > 0 ? 5 : 3.8)) {
			if (place == null) { Vec3 spot = Spots.stand(level, target.above(), 2, 2); place = spot == null ? Vec3.atBottomCenterOf(target.above()) : spot; }
			// Once they are as near as they can get it has to do, however the ground looks.
			if (!body.go(place, 1.2, 1.15)) return;
			anyway = true;
		}
		if (progress == 0) body.halt();
		ItemStack tool = Rules.tool(s);
		body.hold(tool);
		body.act(Worker.Act.WORK);
		body.getLookControl().setLookAt(mid.x, mid.y, mid.z, 40, 60);
		if (server.getTickCount() % 5 == 0) {
			SoundType sound = s.getSoundType();
			body.swing(InteractionHand.MAIN_HAND);
			level.playSound(null, target, sound.getHitSound(), SoundSource.BLOCKS, (sound.getVolume() + 1) / 8, sound.getPitch() * 0.5f);
		}
		float hard = s.getDestroySpeed(level, target);
		progress += 1f / Wages.digTicks(hard, job.pace());
		if (progress < 1) { crack(level, body, (int) (progress * 10)); return; }
		crack(level, body, -1);
		List<ItemStack> drops = new ArrayList<>(Block.getDrops(s, level, target, null, body, tool));
		// What breaks off with it, a torch on its side or the other half of a door, they pick up too, or it would lie in the hole until it is gone. Things that lay there before are not theirs.
		AABB around = new AABB(target).inflate(2);
		Set<ItemEntity> before = new HashSet<>(level.getEntitiesOfClass(ItemEntity.class, around));
		boolean broken = level.destroyBlock(target, false, body);
		for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, around, e -> !before.contains(e))) { if (!broken) continue; drops.add(e.getItem().copy()); e.discard(); }
		if (!broken) { target = null; Crew.save(server, p.with(job.with(d.at(d.cursor() + 1)))); return; }
		// A block that held water leaves the water behind.
		if (Rules.liquid(level.getBlockState(target))) level.setBlock(target, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		seal(level, d.box(), target, job.customer());
		int ores = 0;
		for (Direction side : Direction.values()) if (Rules.treasure(level.getBlockState(target.relative(side))) && Glows.add(level, job.customer(), target.relative(side))) ores++;
		target = null;
		Crew.save(server, p.with(job.pack(Job.packed(job.pack(), drops)).with(d.dug(Wages.effort(hard)).ores(ores))));
		Crew.dug(server);
	}

	private void crack(ServerLevel level, Worker body, int to) { if (to != stage) { stage = to; level.destroyBlockProgress(body.getId(), target, to); } }

	/** Takes the water or lava out of one whole layer at once: block by block it would run back in behind them. */
	private static void drain(ServerLevel level, Box b, int y, UUID customer) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		boolean first = true;
		for (int x = b.x0(); x <= b.x1(); x++) for (int z = b.z0(); z <= b.z1(); z++) {
			if (!level.isLoaded(pos.set(x, y, z)) || !Rules.liquid(level.getBlockState(pos)) || Rules.foreign(level, pos, customer)) continue;
			if (first) level.playSound(null, pos, SoundEvents.BUCKET_FILL, SoundSource.BLOCKS, 1, 0.8f);
			first = false;
			seal(level, b, pos.immutable(), customer);
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		}
	}

	/** Closes the sides of a dug place with cobblestone where something would run in from outside the box. */
	private static void seal(ServerLevel level, Box b, BlockPos pos, UUID customer) {
		for (Direction side : Direction.values()) {
			BlockPos n = pos.relative(side);
			if (b.has(n.getX(), n.getY(), n.getZ()) || !level.isLoaded(n) || level.getFluidState(n).isEmpty()) continue;
			BlockState s = level.getBlockState(n);
			if (!Rules.liquid(s) && !s.canBeReplaced() || Rules.foreign(level, n, customer)) continue;
			level.setBlock(n, Blocks.COBBLESTONE.defaultBlockState(), Block.UPDATE_ALL);
			level.playSound(null, n, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 0.7f, 0.8f);
		}
	}

	/** Carries what is in the pack to the chest, and what does not fit there to the edge of the hole. */
	private void unload(MinecraftServer server, ServerLevel level, Person p, Job job, Job.Dig d, Worker body) {
		if (job.pack().isEmpty()) {
			body.loaded(false);
			full = false;
			place = null;
			if (d.finished()) Crew.done(server, p, job); else if (d.full() > 0) Crew.save(server, p.with(job.with(d.full(0))));
			return;
		}
		body.loaded(true);
		BlockPos chest = job.chest().orElse(null);
		if (chest != null) { Crew.keep(level, chest); if (!level.isLoaded(chest)) return; }
		Container box = chest == null || full ? null : Rules.open(level, chest);
		if (place == null) {
			if (box != null) { Vec3 spot = Spots.stand(level, chest, 2, 2); place = spot == null ? Vec3.atBottomCenterOf(chest) : spot; } else {
				double[] out = new double[2];
				d.box().edge(body.getX(), body.getZ(), out);
				place = Spots.stand(level, BlockPos.containing(out[0], d.box().y1() + 1, out[1]), 2, 4);
				if (place == null) place = body.position();
			}
		}
		if (!body.go(place, 1.4, 1.1)) return;
		place = null;
		target = null;
		// Another chest was marked while they were on the way: on to that one.
		if (box != null && !body.blockPosition().closerThan(chest, 6)) return;
		if (box != null) {
			List<ItemStack> rest = put(box, job.pack());
			body.getLookControl().setLookAt(Vec3.atCenterOf(chest));
			body.swing(InteractionHand.MAIN_HAND);
			chest(level, chest, true);
			Crew.later(server, 14, () -> chest(level, chest, false));
			pause = 15;
			full = !rest.isEmpty();
			// Only if something went in: otherwise they would wait again from the start, and tell it again.
			if (Errands.count(rest) < Errands.count(job.pack())) {
				Crew.save(server, p.with(job.pack(rest).with(d.full(rest.isEmpty() || d.full() == 0 ? 0 : Clock.now(server)))));
				if (rest.isEmpty()) Crew.delivered(); else Crew.dug(server);
			}
			return;
		}
		if (level.getEntitiesOfClass(ItemEntity.class, new AABB(body.blockPosition()).inflate(8)).size() >= MOST_LYING) {
			long now = Clock.now(server);
			full = false;
			pause = 200;
			if (d.full() == 0) {
				Crew.save(server, p.with(job.with(d.full(Math.max(1, now)))));
				Crew.tell(server, job.customer(), p.name() + " has nowhere to put things", "Make room, or right-click a chest with the marking stick.");
			} else if (now - d.full() > Clock.DAY) Crew.stop(server, p, "Nobody made room, so " + p.name() + " stopped.");
			return;
		}
		List<ItemStack> kept = job.pack().stream().filter(s -> !toss(level, body, s)).toList();
		body.swing(InteractionHand.MAIN_HAND);
		full = false;
		pause = 10;
		Crew.save(server, p.with(job.pack(kept).with(d.full(0))));
		if (kept.size() < job.pack().size()) Crew.delivered();
	}

	/** On the ground, where it stays until somebody takes it. False if that did not work, and they still have it. */
	private static boolean toss(ServerLevel level, Worker body, ItemStack stack) {
		ItemEntity e = new ItemEntity(level, body.getX(), body.getY() + 0.4, body.getZ(), stack.copy(), level.random.nextGaussian() * 0.08, 0.2, level.random.nextGaussian() * 0.08);
		e.setUnlimitedLifetime();
		e.setDefaultPickUpDelay();
		return level.addFreshEntity(e);
	}

	/** Puts as much as possible into the chest and returns what did not fit. */
	static List<ItemStack> put(Container chest, List<ItemStack> pack) {
		List<ItemStack> rest = new ArrayList<>();
		for (ItemStack s : pack) { ItemStack left = HopperBlockEntity.addItem(null, chest, s.copy(), null); if (!left.isEmpty()) rest.add(left); }
		chest.setChanged();
		return List.copyOf(rest);
	}

	/** Opens or closes the lid for everybody to see. */
	static void chest(ServerLevel level, BlockPos pos, boolean open) {
		if (!level.isLoaded(pos)) return;
		BlockState s = level.getBlockState(pos);
		if (!Rules.chest(s)) return;
		boolean barrel = s.getBlock() instanceof BarrelBlock;
		if (barrel) level.setBlock(pos, s.setValue(BarrelBlock.OPEN, open), Block.UPDATE_ALL);
		else level.blockEvent(pos, s.getBlock(), 1, open ? 1 : 0);
		if (s.getBlock() instanceof ChestBlock && s.getValue(ChestBlock.TYPE) != ChestType.SINGLE) level.blockEvent(pos.relative(ChestBlock.getConnectedDirection(s)), s.getBlock(), 1, open ? 1 : 0);
		level.playSound(null, pos, barrel ? open ? SoundEvents.BARREL_OPEN : SoundEvents.BARREL_CLOSE : open ? SoundEvents.CHEST_OPEN : SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.5f, 0.95f);
	}

	/** One line for the menu. */
	static String words(Job job) {
		Job.Dig d = job.dig().orElseThrow();
		return d.full() > 0 ? "Waiting for room in the chest" : d.finished() ? "Tidying up" : String.format(java.util.Locale.ROOT, "%,d of %,d blocks", Math.min(d.dug(), d.blocks()), d.blocks());
	}

	static String result(Job job, long back) {
		Job.Dig d = job.dig().orElseThrow();
		return String.format(java.util.Locale.ROOT, "%,d blocks dug.", d.dug()) + (d.ores() > 0 ? " " + d.ores() + (d.ores() == 1 ? " ore glows" : " ores glow") + " for you." : "") + (back > 0 ? " " + Money.text(back) + " back." : "");
	}
}
