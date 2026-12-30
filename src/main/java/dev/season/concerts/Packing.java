package dev.season.concerts;

import dev.season.Season;
import dev.season.api.Clock;
import dev.season.api.Homes;
import dev.season.api.MoneyBags;
import dev.season.api.Players;
import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Container;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Takes blocks out of the world and puts them back. The order is always the same: look at everything first, write it down, change the world last.
 * Blocks go and come without drops, without waking their neighbours and without the things they normally do when they are placed.
 */
public final class Packing {
	/** Tell the players' games, nothing else happens: no drops, no spilled contents, no updates of neighbours, no "just placed". */
	private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS | Block.UPDATE_SKIP_ON_PLACE;
	/** What survival players cannot carry, so a truck cannot either. Everything that cannot be broken, like bedrock and portals, stays anyway. */
	private static final Set<Block> FIXED = Set.of(Blocks.SPAWNER, Blocks.TRIAL_SPAWNER, Blocks.VAULT, Blocks.BUDDING_AMETHYST, Blocks.REINFORCED_DEEPSLATE, Blocks.END_PORTAL_FRAME, Blocks.END_PORTAL,
		Blocks.END_GATEWAY, Blocks.NETHER_PORTAL, Blocks.BEDROCK, Blocks.SUSPICIOUS_SAND, Blocks.SUSPICIOUS_GRAVEL);
	private static final int MARKS = 60;

	private Packing() {}

	/** What was found while looking. With a problem nothing is done; notes are only good to know. */
	public static final class Report {
		public final Set<String> problems = new LinkedHashSet<>();
		public final List<String> notes = new ArrayList<>();
		/** Blocks that are in the way or make trouble, to show them. */
		public final List<BlockPos> marks = new ArrayList<>();
		public int blocks, contents;
		private final Predicate<BlockPos> sees;
		public Report() { this(p -> true); }
		/** @param sees which blocks the player can see from where they stand. The marks shine through walls, so nothing else may be named or marked: that would find every buried treasure and hidden chest. */
		public Report(Predicate<BlockPos> sees) { this.sees = sees; }
		public boolean ok() { return problems.isEmpty(); }
		Report no(String why) { problems.add(why); return this; }
		void no(String why, BlockPos at) { problems.add(why); if (marks.size() < MARKS && sees.test(at)) marks.add(at.immutable()); }
	}

	/** Whether at least one side of this block is in sight of somebody. */
	public static boolean sees(ServerPlayer p, BlockPos pos) {
		Vec3 eye = p.getEyePosition(), middle = Vec3.atCenterOf(pos);
		for (Direction way : Direction.values()) {
			Vec3 side = middle.relative(way, .51);
			if (eye.subtract(side).dot(way.getUnitVec3()) <= 0 || p.level().getBlockState(pos.relative(way)).isSolidRender()) continue;
			BlockHitResult hit = p.level().clip(new ClipContext(eye, side, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p));
			if (hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(pos)) return true;
		}
		return false;
	}

	private static String name(BlockState s) { return s.getBlock().getName().getString(); }
	private static String name(BlockState s, BlockPos pos, Report r) { return r.sees.test(pos) ? name(s) : "something that you do not see from here"; }
	private static BlockPos at(Area to, Freight f, int x, int y, int z, int turns) { return new BlockPos(to.x0() + Area.turnX(x, z, f.w(), f.d(), turns), to.y0() + y, to.z0() + Area.turnZ(x, z, f.w(), f.d(), turns)); }
	private static AABB box(Area a) { return new AABB(a.x0(), a.y0(), a.z0(), a.x1() + 1, a.y1() + 1, a.z1() + 1); }
	public static Rotation rotation(int turns) { return switch (turns & 3) { case 0 -> Rotation.NONE; case 1 -> Rotation.CLOCKWISE_90; case 2 -> Rotation.CLOCKWISE_180; default -> Rotation.COUNTERCLOCKWISE_90; }; }

	// ---- looking ----

	/** What both jobs need: the right world, loaded, and nobody else's home. */
	private static void place(ServerLevel level, Area a, UUID who, Report r) {
		if (level.dimension().identifier().getNamespace().equals(Season.ID)) r.no("Not in a tournament.");
		if (!a.fits()) { r.no("A truck holds " + Area.WIDE + " x " + Area.HIGH + " x " + Area.WIDE + " blocks, so the game never stops for the others. This is " + a.size() + "."); return; }
		if (level.isOutsideBuildHeight(a.y0()) || level.isOutsideBuildHeight(a.y1())) r.no("That is above or below the world.");
		for (int x = a.x0() >> 4; x <= a.x1() >> 4; x++) for (int z = a.z0() >> 4; z <= a.z1() >> 4; z++) if (!level.hasChunk(x, z) || !level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(x, z))) { r.no("Part of it is too far away. Go closer."); return; }
		if (!level.getWorldBorder().isWithinBounds(new BlockPos(a.x0(), a.y0(), a.z0())) || !level.getWorldBorder().isWithinBounds(new BlockPos(a.x1(), a.y1(), a.z1()))) r.no("That is outside of the world border.");
		for (int x = a.x0(); x <= a.x1(); x++) for (int z = a.z0(); z <= a.z1(); z++) {
			UUID home = Homes.ownerAt(level, new BlockPos(x, a.y0(), z)).orElse(null);
			if (home != null && !home.equals(who)) { r.no("This is " + Players.name(level.getServer(), home) + "'s home."); return; }
		}
	}

	/** Whether a chest or the like holds things somebody else put there. In your own home everything counts as yours. */
	private static boolean foreign(ServerLevel level, BlockPos pos, BlockState state, UUID who) {
		if (Homes.ownerAt(level, pos).filter(who::equals).isPresent()) return false;
		if (foreign(level.getBlockEntity(pos), who)) return true;
		// Both halves of a large chest are one thing.
		return state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE && foreign(level.getBlockEntity(pos.relative(ChestBlock.getConnectedDirection(state))), who);
	}
	private static boolean foreign(BlockEntity be, UUID who) {
		if (!(be instanceof Container c) || who.equals(Placers.of(be))) return false;
		// Asking a chest of a dungeon whether it is empty would roll its treasure.
		if (be instanceof net.minecraft.world.RandomizableContainer t && t.getLootTable() != null) return true;
		return !c.isEmpty();
	}

	/** Why this block does not go into a truck, or null. */
	private static String stays(ServerLevel level, BlockPos pos, BlockState s, UUID who) {
		if (s.getDestroySpeed(level, pos) < 0 || FIXED.contains(s.getBlock())) return name(s);
		// Without its frame a portal would stand there for ever.
		if (s.is(Blocks.OBSIDIAN)) for (Direction way : Direction.values()) if (level.getBlockState(pos.relative(way)).is(Blocks.NETHER_PORTAL)) return "the frame of a portal";
		if (s.getBlock() instanceof GateBlock) { GateBlockEntity gate = GateBlock.gate(level, pos, s); return gate == null || gate.owns(who) ? null : "a ticket gate of somebody else"; }
		// Stalls, signs and the like of this mod are written down somewhere with their place.
		if (BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals(Season.ID) && !(s.getBlock() instanceof PosterBlock)) return name(s);
		if (foreign(level, pos, s, who)) return name(s) + " with things that you did not put there";
		return null;
	}

	/** The bags of the money cart have to be carried to a counter by somebody everybody can see, so they do not travel in a box, a pot or a frame. */
	private static boolean bag(BlockEntity be) { return be instanceof Container c && !(be instanceof net.minecraft.world.RandomizableContainer t && t.getLootTable() != null) && c.hasAnyMatching(MoneyBags::is); }
	private static boolean bag(Entity e) {
		if (e instanceof ItemFrame f) return MoneyBags.is(f.getItem());
		if (e instanceof LivingEntity l) for (EquipmentSlot slot : EquipmentSlot.values()) if (MoneyBags.is(l.getItemBySlot(slot))) return true;
		return false;
	}
	private static final String BAG = "A money bag is too bulky for the truck. Carry it to a bank counter.";

	/** Whether two neighbouring blocks are one thing, like a door or a DJ booth, that would be cut in half between them. */
	static boolean together(BlockState a, Direction way, BlockState b) {
		if (a.getBlock() instanceof PistonBaseBlock) return a.getValue(PistonBaseBlock.EXTENDED) && a.getValue(PistonBaseBlock.FACING) == way;
		if (a.getBlock() instanceof PistonHeadBlock) return a.getValue(PistonHeadBlock.FACING) == way.getOpposite();
		if (!b.is(a.getBlock())) return false;
		if (a.getBlock() instanceof BedBlock) return BedBlock.getConnectedDirection(a) == way;
		if (a.getBlock() instanceof ChestBlock) return a.getValue(ChestBlock.TYPE) != ChestType.SINGLE && ChestBlock.getConnectedDirection(a) == way;
		for (Property<?> p : a.getProperties()) {
			String va = String.valueOf(a.getValue(p)).toLowerCase(java.util.Locale.ROOT), vb = String.valueOf(b.getValue(p)).toLowerCase(java.util.Locale.ROOT);
			if (p.getName().equals("half") && (va.equals("lower") && vb.equals("upper") && way == Direction.UP || va.equals("upper") && vb.equals("lower") && way == Direction.DOWN)) return true;
			// Wide things of other mods. Two of them side by side have a left next to a right, that is no cut.
			if (p.getName().equals("part") && way.getAxis().isHorizontal() && !va.equals(vb) && !(Set.of("left", "right").contains(va) && Set.of("left", "right").contains(vb))) return true;
		}
		return false;
	}

	/** Copies everything in the area. Changes nothing. What cannot travel is not in it and is named in the report. */
	public static Freight scan(ServerLevel level, Area a, UUID who, Report r) {
		place(level, a, who, r);
		if (r.ok() && Depot.fresh(level, a)) r.no("This stage has only just been put down. Wait a few seconds until it is saved.");
		if (!r.ok()) return null;
		List<Freight.Piece> pieces = new ArrayList<>();
		Map<String, Integer> stay = new LinkedHashMap<>();
		// What stays without being in sight. It counts as if it came along, or the number of blocks would give it away.
		int hidden = 0, contentsSeen = 0;
		for (int y = a.y0(); y <= a.y1(); y++) for (int z = a.z0(); z <= a.z1(); z++) for (int x = a.x0(); x <= a.x1(); x++) {
			BlockPos pos = new BlockPos(x, y, z);
			BlockState s = level.getBlockState(pos);
			if (s.isAir()) continue;
			if (s.is(Blocks.MOVING_PISTON)) { r.no("Wait until the pistons stand still.", pos); continue; }
			String why = stays(level, pos, s, who);
			if (why != null) {
				if (!r.sees.test(pos)) { hidden++; continue; }
				stay.merge(why, 1, Integer::sum);
				if (r.marks.size() < MARKS) r.marks.add(pos);
				continue;
			}
			for (Direction way : Direction.values()) {
				BlockPos next = pos.relative(way);
				if (!a.has(next.getX(), next.getY(), next.getZ()) && together(s, way, level.getBlockState(next))) r.no("The edge cuts through: " + name(s, pos, r) + ". Make the area a little bigger.", pos);
			}
			BlockEntity be = level.getBlockEntity(pos);
			CompoundTag contents = null;
			if (be != null) {
				if (bag(be)) { r.no(BAG, pos); continue; }
				contents = copy(be, level);
				if (contents == null || BlockEntity.loadStatic(pos, s, contents, level.registryAccess()) == null) { r.no("What is in this block cannot be written down: " + name(s, pos, r), pos); continue; }
				if (who.equals(Placers.of(be)) || r.sees.test(pos)) contentsSeen++;
			}
			pieces.add(new Freight.Piece(x - a.x0(), y - a.y0(), z - a.z0(), s, contents, level.getBlockTicks().hasScheduledTick(pos, s.getBlock())));
		}
		if (!level.getEntitiesOfClass(Player.class, box(a), p -> !p.isSpectator()).isEmpty()) r.no("Everybody has to step out of the area first.");
		List<Freight.Extra> extras = new ArrayList<>();
		int extrasSeen = 0;
		for (Entity e : level.getEntitiesOfClass(Entity.class, box(a), e -> e instanceof HangingEntity || e instanceof ArmorStand)) {
			BlockPos block = e instanceof HangingEntity h ? h.getPos() : null, in = block == null ? e.blockPosition() : block;
			if (e.isRemoved() || e.isPassenger() || e.isVehicle() || !a.has(in.getX(), in.getY(), in.getZ())) continue;
			if (bag(e)) { r.no(BAG, in); continue; }
			ProblemReporter.Collector trouble = new ProblemReporter.Collector();
			TagValueOutput out = TagValueOutput.createWithContext(trouble, level.registryAccess());
			if (!e.save(out) || !trouble.isEmpty()) { r.no("This cannot be written down: " + e.getName().getString(), in); continue; }
			if (r.sees.test(in)) extrasSeen++;
			extras.add(new Freight.Extra(e.getUUID(), e.getX() - a.x0(), e.getY() - a.y0(), e.getZ() - a.z0(), block == null ? null : block.offset(-a.x0(), -a.y0(), -a.z0()), out.buildResult()));
		}
		Freight f = new Freight(a.w(), a.h(), a.d(), List.copyOf(pieces), List.copyOf(extras));
		r.blocks = pieces.size() + hidden;
		r.contents = contentsSeen;
		stay.forEach((what, n) -> r.notes.add("Stays here: " + (n > 1 ? n + "x " : "") + what));
		if (extrasSeen > 0) r.notes.add(extrasSeen + (extrasSeen == 1 ? " picture, frame or armour stand comes along" : " pictures, frames and armour stands come along"));
		// Always the same sentence, so it tells nothing.
		r.notes.add("Chests with things of others and the like stay here, also where you do not see them now.");
		if (r.blocks == 0) r.no(stay.isEmpty() ? "There is nothing in this area." : "Nothing in this area can be packed.");
		return f;
	}

	/** Everything the game would save about this block, or null if some of it could not be written, which would lose it. */
	private static CompoundTag copy(BlockEntity be, ServerLevel level) {
		try {
			ProblemReporter.Collector trouble = new ProblemReporter.Collector();
			TagValueOutput out = TagValueOutput.createWithContext(trouble, level.registryAccess());
			be.saveWithFullMetadata(out);
			if (trouble.isEmpty()) return out.buildResult();
			Season.LOG.warn("Cannot be packed: {} {}", be.getNameForReporting(), trouble.getReport());
		} catch (RuntimeException e) { Season.LOG.error("Cannot be packed: {}", be.getNameForReporting(), e); }
		return null;
	}

	// ---- packing ----

	/** Packs what is there now. The load, or null with the reason in the report; then nothing has changed. */
	public static Depot.Load pack(ServerLevel level, Area a, UUID who, String name, Report r) {
		Freight f = scan(level, a, who, r);
		if (f == null || !r.ok()) return null;
		if (f.pieces().isEmpty()) { r.no("Nothing in this area can be packed."); return null; }
		r.blocks = f.pieces().size();
		UUID id = UUID.randomUUID();
		Depot.Journal journal = new Depot.Journal(UUID.randomUUID(), false, level.dimension(), a.x0(), a.y0(), a.z0(), 0);
		Depot.Load load = new Depot.Load(id, who, name, f.w(), f.h(), f.d(), f.pieces().size(), Clock.now(level.getServer()), 1, java.util.Optional.of(journal));
		CompoundTag written = f.write();
		try {
			// Read it back as if it came from the disk, before the first block goes.
			Freight again = Freight.read(written, level.registryAccess().lookupOrThrow(Registries.BLOCK));
			if (!again.pieces().equals(f.pieces()) || !again.extras().equals(f.extras())) throw new IOException("the load changes when it is read");
			Depot.write(load, written);
		} catch (IOException | Freight.Unreadable | RuntimeException e) {
			Season.LOG.error("Could not write down a stage, so it was not packed", e);
			r.no("It could not be saved, so nothing was packed.");
			return null;
		}
		Depot.mark(level, a, journal.mark());
		Set<Freight.Piece> left = new java.util.HashSet<>();
		for (Freight.Piece p : f.pieces()) {
			BlockPos pos = at(a, f, p.x(), p.y(), p.z(), 0);
			try {
				if (level.getBlockEntity(pos) instanceof JukeboxBlockEntity) level.levelEvent(LevelEvent.SOUND_STOP_JUKEBOX_SONG, pos, 0);
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIET);
			} catch (RuntimeException e) { Season.LOG.error("Could not take away {}", p.state(), e); }
			if (level.getBlockState(pos) == p.state()) left.add(p);
		}
		for (Freight.Extra e : f.extras()) { Entity there = level.getEntity(e.id()); if (there != null) there.discard(); }
		if (!left.isEmpty()) {
			// Another mod keeps these blocks where they are: then they may not be in the truck, too.
			Season.LOG.warn("{} blocks did not go away and are not in the truck", left.size());
			Freight rest = f.only(p -> !left.contains(p), e -> true);
			try { load = load.blocks(rest.pieces().size()); Depot.write(load, rest.write()); } catch (IOException e) { Season.LOG.error("Could not write down that some blocks stayed", e); }
		}
		wake(level, a);
		return load;
	}

	/** Water and lava beside the hole start to flow. Everything else outside stays as it is until somebody touches it, so nothing pops off. */
	private static void wake(ServerLevel level, Area a) {
		for (int y = a.y0(); y <= a.y1() + 1; y++) for (int z = a.z0() - 1; z <= a.z1() + 1; z++) for (int x = a.x0() - 1; x <= a.x1() + 1; x++) {
			if (a.has(x, y, z)) continue;
			BlockPos pos = new BlockPos(x, y, z);
			var fluid = level.isLoaded(pos) ? level.getFluidState(pos) : null;
			if (fluid != null && !fluid.isEmpty()) level.scheduleTick(pos, fluid.getType(), fluid.getType().getTickDelay(level));
		}
	}

	// ---- unfolding ----

	private record Ready(BlockPos pos, BlockState state, BlockEntity contents, Freight.Piece piece) {}

	/** The block after quarter turns. Some mods forget to say how their blocks turn, so directions are turned here if nothing happened. */
	static BlockState turned(BlockState s, int turns) {
		Rotation by = rotation(turns);
		BlockState t = s.rotate(by);
		if (t != s || by == Rotation.NONE) return t;
		for (Property<?> p : s.getProperties()) if (p instanceof EnumProperty<?> && s.getValue(p) instanceof Direction way && way.getAxis().isHorizontal()) {
			@SuppressWarnings("unchecked") Property<Direction> facing = (Property<Direction>) p;
			// A desk or a window that looks the same from both sides may know only two of the four.
			Direction to = facing.getPossibleValues().contains(by.rotate(way)) ? by.rotate(way) : by.rotate(way).getOpposite();
			if (facing.getPossibleValues().contains(to)) t = t.setValue(facing, to);
		}
		// Tables have a yes or no for each side with another table beside it.
		Map<Direction, BooleanProperty> sides = new EnumMap<>(Direction.class);
		for (Property<?> p : s.getProperties()) if (p instanceof BooleanProperty yes && Direction.byName(p.getName()) instanceof Direction way && way.getAxis().isHorizontal()) sides.put(way, yes);
		if (sides.size() == 4) for (var side : sides.entrySet()) t = t.setValue(sides.get(by.rotate(side.getKey())), s.getValue(side.getValue()));
		return t;
	}

	/** Works out every block with its contents for the new place. Changes nothing. */
	private static List<Ready> prepare(ServerLevel level, Freight f, Area to, int turns, UUID who, Report r) {
		place(level, to, who, r);
		if (!r.ok()) return null;
		List<Ready> all = new ArrayList<>(f.pieces().size());
		int full = 0;
		boolean dry = level.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, new BlockPos(to.x0(), to.y0(), to.z0()));
		for (Freight.Piece p : f.pieces()) {
			BlockPos pos = at(to, f, p.x(), p.y(), p.z(), turns);
			BlockState there = level.getBlockState(pos), s = turned(p.state(), turns);
			if (!there.isAir() && (!there.canBeReplaced() || there.hasBlockEntity())) { full++; if (r.marks.size() < MARKS) r.marks.add(pos); }
			if (dry && s.getFluidState().is(net.minecraft.tags.FluidTags.WATER)) r.no("There is water in this stage. It would dry up here.");
			BlockEntity be = null;
			if (p.contents() != null) {
				CompoundTag c = p.contents().copy();
				c.putInt("x", pos.getX()); c.putInt("y", pos.getY()); c.putInt("z", pos.getZ());
				// Groovebox's projectors remember where they look as an angle in the world.
				if (turns != 0 && c.getStringOr("id", "").startsWith("groovebox:")) c.getFloat("yaw").ifPresent(yaw -> c.putFloat("yaw", net.minecraft.util.Mth.wrapDegrees(yaw + 90 * turns)));
				be = BlockEntity.loadStatic(pos, s, c, level.registryAccess());
				if (be == null) { r.no("What was in this block cannot be read: " + name(s), pos); continue; }
			}
			all.add(new Ready(pos, s, be, p));
		}
		if (full > 0) r.no(full == 1 ? "1 block is in the way." : full + " blocks are in the way.");
		Map<BlockPos, BlockState> solid = new HashMap<>();
		for (Ready b : all) solid.put(b.pos, b.state);
		for (Entity e : level.getEntitiesOfClass(Entity.class, box(to), e -> !e.isSpectator() && (e instanceof LivingEntity || e.isVehicle()))) for (BlockPos pos : BlockPos.betweenClosed(e.getBoundingBox().deflate(1e-4))) {
			BlockState s = solid.get(pos);
			if (s == null) continue;
			VoxelShape shape = s.getCollisionShape(level, pos);
			if (!shape.isEmpty() && shape.move(pos).toAabbs().stream().anyMatch(b -> b.intersects(e.getBoundingBox()))) { r.no((!r.sees.test(pos) ? "Somebody" : e instanceof Player ? e.getName().getString() : "A " + e.getName().getString()) + " stands in the way.", pos); break; }
		}
		r.blocks = all.size();
		r.contents = f.contents();
		return all;
	}

	/** Whether it would fit. Changes nothing. */
	public static Report check(ServerLevel level, Depot.Load load, BlockPos corner, int turns, UUID who, Report r) {
		Freight f = open(level, load, r);
		if (f != null) prepare(level, f, Area.placed(corner.getX(), corner.getY(), corner.getZ(), f.w(), f.h(), f.d(), turns), turns, who, r);
		return r;
	}

	private static Freight open(ServerLevel level, Depot.Load load, Report r) {
		if (Depot.busy(load)) { r.no("Still being tied down. Try again in a few seconds."); return null; }
		try { return Freight.read(Depot.freight(load.id()), level.registryAccess().lookupOrThrow(Registries.BLOCK)); }
		catch (Freight.Unreadable e) { r.no(e.getMessage()); } catch (IOException e) { Season.LOG.error("Cannot open the packed stage {}", load.id(), e); r.no("The load cannot be read right now. It is still safe on disk."); }
		return null;
	}

	/** Puts a load into the world, all of it or nothing. */
	public static boolean unfold(ServerLevel level, Depot.Load load, BlockPos corner, int turns, UUID who, Report r) {
		Freight f = open(level, load, r);
		if (f == null) return false;
		Area to = Area.placed(corner.getX(), corner.getY(), corner.getZ(), f.w(), f.h(), f.d(), turns);
		List<Ready> all = prepare(level, f, to, turns, who, r);
		if (all == null || !r.ok()) return false;
		Depot.Journal journal = new Depot.Journal(UUID.randomUUID(), true, level.dimension(), corner.getX(), corner.getY(), corner.getZ(), turns);
		if (!Depot.change(load.journal(journal))) { r.no("The disk does not answer, so nothing was unfolded."); return false; }
		Depot.mark(level, to, journal.mark());
		List<BlockState> before = new ArrayList<>(all.size());
		List<Entity> extras = new ArrayList<>();
		try {
			for (Ready b : all) {
				before.add(level.getBlockState(b.pos));
				level.setBlock(b.pos, b.state, QUIET);
				if (level.getBlockState(b.pos) != b.state) throw new IllegalStateException("the world does not take " + b.state);
				if (b.contents != null) level.setBlockEntity(b.contents);
			}
			for (Freight.Extra e : f.extras()) extras.add(bring(level, f, e, to, turns));
		} catch (RuntimeException e) {
			Season.LOG.error("Unfolding \"{}\" did not work and is taken back", load.name(), e);
			extras.forEach(Entity::discard);
			for (int i = before.size() - 1; i >= 0; i--) level.setBlock(all.get(i).pos, before.get(i), QUIET);
			Depot.unmark(level, to, journal.mark());
			if (!Depot.change(load.journal(null))) Depot.close(load.id());
			r.no("That did not work. Everything is still in the truck.");
			return false;
		}
		for (int i = 0; i < all.size(); i++) {
			Ready b = all.get(i);
			if (b.contents != null) b.contents.setChanged();
			if (b.piece.tick()) level.scheduleTick(b.pos, b.state.getBlock(), 2);
			if (!b.state.getFluidState().isEmpty()) level.scheduleTick(b.pos, b.state.getFluidState().getType(), b.state.getFluidState().getType().getTickDelay(level));
			// Tall grass that has lost one half under the stage goes completely.
			if (before.get(i).getBlock() instanceof DoublePlantBlock plant) {
				BlockPos rest = before.get(i).getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.LOWER ? b.pos.above() : b.pos.below();
				if (level.getBlockState(rest).is(plant)) level.setBlock(rest, Blocks.AIR.defaultBlockState(), QUIET);
			}
		}
		return true;
	}

	private static Entity bring(ServerLevel level, Freight f, Freight.Extra e, Area to, int turns) {
		CompoundTag t = e.data().copy();
		double x = to.x0() + Area.turnX(e.x(), e.z(), f.w(), f.d(), turns), y = to.y0() + e.y(), z = to.z0() + Area.turnZ(e.x(), e.z(), f.w(), f.d(), turns);
		ListTag pos = new ListTag();
		for (double v : new double[] {x, y, z}) pos.add(DoubleTag.valueOf(v));
		t.put("Pos", pos);
		if (e.block() != null) t.store("block_pos", BlockPos.CODEC, at(to, f, e.block().getX(), e.block().getY(), e.block().getZ(), turns));
		ProblemReporter.Collector trouble = new ProblemReporter.Collector();
		Entity made = EntityType.create(TagValueInput.create(trouble, level.registryAccess(), t), level, EntitySpawnReason.LOAD).orElseThrow(() -> new IllegalStateException("cannot make " + t.getStringOr("id", "?")));
		float yaw = made.rotate(rotation(turns));
		if (e.block() == null) {
			made.snapTo(x, y, z, yaw, made.getXRot());
			made.setYBodyRot(yaw);
			made.setYHeadRot(yaw);
		}
		if (!level.addFreshEntity(made)) throw new IllegalStateException("the world does not take " + made);
		return made;
	}

	/** Which blocks a load covers, for the glowing outline: six numbers per box. */
	public static int[] shape(ServerLevel level, Depot.Load load) {
		try { return Freight.read(Depot.freight(load.id()), level.registryAccess().lookupOrThrow(Registries.BLOCK)).boxes(); } catch (IOException | Freight.Unreadable e) { return new int[0]; }
	}

	/** Small clouds along the edges, for both jobs. */
	public static void dust(ServerLevel level, Area a) {
		Consumer<double[]> puff = p -> level.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, p[0], p[1], p[2], 2, .3, .2, .3, .02);
		for (int x = a.x0(); x <= a.x1() + 1; x += 2) { puff.accept(new double[] {x, a.y0() + .3, a.z0()}); puff.accept(new double[] {x, a.y0() + .3, a.z1() + 1}); }
		for (int z = a.z0(); z <= a.z1() + 1; z += 2) { puff.accept(new double[] {a.x0(), a.y0() + .3, z}); puff.accept(new double[] {a.x1() + 1, a.y0() + .3, z}); }
	}
}
