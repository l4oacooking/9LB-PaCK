package dev.season.test.show;

import dev.season.api.Clock;
import dev.season.api.Store;
import dev.season.client.ui.Btn;
import dev.season.events.Director;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.Random;
import java.util.function.ToDoubleBiFunction;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** What all photos of the finds need: the cast, nice places, bricks to build with, and hands on the menus. */
abstract class FindsKit extends Studio {
	private static final Map<String, Integer> LOOKS = Map.of("Nora", 5, "Milo", 10, "Zed", 17, "Ivy", 4, "Rex", 11, "Luna", 0, "Finn", 16, "Kai", 12);

	// ---- people ----

	/** Somebody of the cast, who joins if they are not here yet. With hair, hat and sleeves, which a player without a game would not show. */
	protected Actor who(String name) {
		for (Actor a : actors) if (a.profile.name().equals(name)) return a;
		Actor a = actor(name, LOOKS.get(name));
		wait(2);
		server(s -> {
			ClientInformation c = a.p.clientInformation();
			a.p.updateOptions(new ClientInformation(c.language(), c.viewDistance(), c.chatVisibility(), c.chatColors(), 127, c.mainHand(), c.textFilteringEnabled(), c.allowsListing(), c.particleStatus()));
		});
		return a;
	}

	/** Empty pockets, no clothes, healthy, and never dies. */
	protected static void fresh(Actor... all) {
		for (Actor a : all) {
			a.stop();
			a.sneak(false);
			a.falls = true;
			a.p.stopUsingItem();
			a.p.closeContainer();
			a.p.getInventory().clearContent();
			a.wears(null, null, null, null);
			a.p.removeAllEffects();
			a.each = FindsKit::healthy;
		}
	}
	protected static void healthy(Actor a) { a.p.setHealth(20); a.p.getFoodData().setFoodLevel(20); a.p.clearFire(); }
	/** Everybody goes far away, out of the picture. */
	protected void away(Actor... all) { server(s -> { fresh(all); int i = 0; for (Actor a : all) a.at(me(s).getX() + 400 + i++ * 3, 200, me(s).getZ() + 400, 0).falls = false; }); }

	protected static ItemStack dyed(Item what, int color) { ItemStack s = new ItemStack(what); s.set(DataComponents.DYED_COLOR, new DyedItemColor(color)); return s; }
	protected static ItemStack named(Item what, String name) { ItemStack s = new ItemStack(what); s.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal(name)); return s; }
	/** Clothes of dyed leather and other things; null leaves one out. */
	protected static void dress(Actor a, ItemStack head, ItemStack chest, ItemStack legs, ItemStack feet) {
		var slots = new net.minecraft.world.entity.EquipmentSlot[] { net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET };
		ItemStack[] all = { head, chest, legs, feet };
		for (int i = 0; i < 4; i++) a.p.setItemSlot(slots[i], all[i] == null ? ItemStack.EMPTY : all[i]);
	}

	/** The one at the PC becomes a player with feet on the ground, for photos with everything on the screen. */
	protected void play(double x, double y, double z, Vec3 to, ItemStack... bar) {
		server(s -> {
			ServerPlayer p = me(s);
			p.setGameMode(GameType.SURVIVAL);
			p.getInventory().clearContent();
			for (int i = 0; i < bar.length; i++) p.getInventory().setItem(i, bar[i]);
			p.setHealth(20);
			p.getFoodData().setFoodLevel(20);
			Vec3 d = to.subtract(x, y + 1.62, z);
			p.teleportTo(s.overworld(), x, y, z, java.util.Set.of(), (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z))), false);
		});
		t.waitTicks(4);
		t.runOnClient(mc -> { mc.player.getAbilities().flying = false; mc.player.getInventory().setSelectedSlot(0); mc.player.setDeltaMovement(Vec3.ZERO); });
		t.waitTicks(4);
		look(to);
	}

	/** Everything that was built is lit now. The game at the PC does not learn about all new light by itself when so much changes at once, so it gets the land once more. */
	@Override protected void drawn() {
		wait(15);
		server(s -> {
			ServerLevel l = s.overworld();
			ServerPlayer p = me(s);
			var c = p.chunkPosition();
			for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) if (l.getChunkSource().getChunkNow(c.x + x, c.z + z) instanceof net.minecraft.world.level.chunk.LevelChunk k) p.connection.send(new net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket(k, l.getLightEngine(), null, null));
		});
		wait(10);
		super.drawn();
	}
	/** How bright shadows are, 0 to 1. The game starts with .5. */
	protected void bright(double much) { t.runOnClient(mc -> mc.options.gamma().set(much)); }
	/** Comes running and is there, still in full run, when this many ticks are over. */
	protected static void arrive(Actor a, Vec3 there, double fromX, double fromZ, int ticks) {
		double dx = there.x - fromX, dz = there.z - fromZ, far = Math.max(.01, Math.hypot(dx, dz));
		dx /= far; dz /= far;
		double x = there.x - dx * .281 * ticks, z = there.z - dz * .281 * ticks;
		a.at(x, top((ServerLevel) a.p.level(), (int) Math.floor(x), (int) Math.floor(z)).getY(), z, 0);
		a.run(there.x + dx * 25, there.z + dz * 25);
		a.p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, new Vec3(there.x + dx * 5, a.p.getEyeY() - .3, there.z + dz * 5));
	}
	/** Small messages in the corner about recipes and advancements. */
	protected void noToasts() { t.runOnClient(mc -> mc.getToastManager().clear()); }

	// ---- time and surprises ----

	private static Object field(Class<?> c, Object on, String name) {
		try { Field f = c.getDeclaredField(name); f.setAccessible(true); return f.get(on); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
	}

	/** The game's own clock, as if they had played until then. */
	@SuppressWarnings("unchecked") protected static void clock(MinecraftServer s, long ticks) { ((Store<Long>) field(Clock.class, null, "TIME")).set(s, ticks); }

	/** No surprise begins by itself while we take photos. */
	@SuppressWarnings("unchecked") protected static void quiet(MinecraftServer s) {
		try {
			Store<Object> plan = (Store<Object>) field(Director.class, null, "PLAN");
			Constructor<?> c = plan.get(s).getClass().getDeclaredConstructors()[0];
			c.setAccessible(true);
			plan.set(s, c.newInstance(1L << 40, Clock.now(s), "", 0L));
		} catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
	}
	protected void over() {
		server(s -> {
			Director.force(s, "stop");
			quiet(s);
			for (var e : s.overworld().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(me(s).blockPosition()).inflate(150))) e.discard();
		});
		wait(5);
	}

	/** Notifications that still wait to slide in would lie over the next photo. */
	protected void noBanners() {
		t.runOnClient(mc -> {
			Class<?> c = dev.season.client.phone.Banners.class;
			((java.util.Collection<?>) field(c, null, "WAITING")).clear();
			try { Field f = c.getDeclaredField("now"); f.setAccessible(true); f.set(null, null); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
		});
	}

	// ---- menus ----

	/** Presses the button with this text in the menu that is open. */
	protected void click(String label) {
		boolean done = t.computeOnClient(mc -> {
			if (mc.screen == null) return false;
			for (var c : mc.screen.children()) if (c instanceof Btn b && b.active && b.visible && b.getMessage().getString().equals(label)) { mc.screen.mouseClicked(new MouseButtonEvent(b.getX() + 2, b.getY() + 2, new MouseButtonInfo(0, 0)), false); return true; }
			return false;
		});
		if (!done) note("no button " + label);
		t.waitTicks(12);
	}
	/** A click somewhere in the menu, in its own pixels. */
	protected void click(double x, double y) { t.runOnClient(mc -> { if (mc.screen != null) mc.screen.mouseClicked(new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0)), false); }); t.waitTicks(4); }
	/** Puts the mouse there, in the menu's own pixels, or away from everything. */
	protected void mouse(double x, double y) { double g = t.computeOnClient(mc -> (double) mc.getWindow().getGuiScale()); t.getInput().setCursorPos(x * g, y * g); t.waitTicks(3); }
	/** A menu without the rest of the screen behind it. */
	protected void page(String name) {
		noBanners();
		t.runOnClient(mc -> mc.options.hideGui = true);
		mouse(2, 2);
		menu(name);
		t.runOnClient(mc -> mc.options.hideGui = false);
	}

	// ---- places ----

	/** The nicest spot of this kind of land. {@code bad} gets a way to ask for the height of the ground (without water) relative to a spot and says how bad that spot is, lower is better. */
	protected BlockPos spot(ResourceKey<Biome> which, int around, ToDoubleBiFunction<BlockPos, java.util.function.IntBinaryOperator> bad) {
		BlockPos found = ask(s -> {
			ServerLevel l = s.overworld();
			var f = l.findClosestBiome3d((Holder<Biome> b) -> b.is(which), new BlockPos(0, 80, 0), 6400, 32, 64);
			if (f == null) return null;
			var gen = l.getChunkSource().getGenerator();
			var random = l.getChunkSource().randomState();
			BlockPos m = f.getFirst(), best = null;
			double least = 1e9;
			for (int dx = -around; dx <= around; dx += 14) for (int dz = -around; dz <= around; dz += 14) {
				int x = m.getX() + dx, z = m.getZ() + dz, h = gen.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, l, random);
				if (h < 63 || !l.getUncachedNoiseBiome(x >> 2, h >> 2, z >> 2).is(which)) continue;
				double b = bad.applyAsDouble(new BlockPos(x, h, z), (ox, oz) -> gen.getBaseHeight(x + ox, z + oz, Heightmap.Types.OCEAN_FLOOR_WG, l, random));
				if (b < least) { least = b; best = new BlockPos(x, h, z); }
			}
			return best == null ? top(l, m.getX(), m.getZ()) : top(l, best.getX(), best.getZ());
		});
		note(which.identifier().getPath() + " at " + found);
		return found;
	}
	/** Flat for so many blocks, dry, with hills around. */
	protected static ToDoubleBiFunction<BlockPos, java.util.function.IntBinaryOperator> flatWithHills(int r) {
		return (at, h) -> {
			double bad = 0;
			for (int a = 0; a < 8; a++) {
				double c = Math.cos(a * Math.PI / 4), s = Math.sin(a * Math.PI / 4);
				for (int f = 1; f <= 2; f++) { int o = h.applyAsInt((int) (c * r * f / 2), (int) (s * r * f / 2)); bad += Math.abs(o - at.getY()) + (o < 63 ? 5 : 0); }
				bad -= Math.min(24, Math.max(0, h.applyAsInt((int) (c * 80), (int) (s * 80)) - at.getY())) * .35;
			}
			return bad;
		};
	}

	/** Grass and flowers on bare ground. */
	protected static void green(ServerLevel l, BlockPos m, int from, int to, long seed, double much, Block... flowers) {
		Random r = new Random(seed);
		for (int x = -to; x <= to; x++) for (int z = -to; z <= to; z++) {
			if (Math.max(Math.abs(x), Math.abs(z)) < from || r.nextDouble() > much) continue;
			BlockPos at = top(l, m.getX() + x, m.getZ() + z);
			if (!l.getBlockState(at).isAir() || !l.getBlockState(at.below()).is(Blocks.GRASS_BLOCK)) continue;
			int n = r.nextInt(10);
			l.setBlock(at, (n < 6 || flowers.length == 0 ? Blocks.SHORT_GRASS : flowers[r.nextInt(flowers.length)]).defaultBlockState(), 2);
		}
	}
	/** Takes the trees away, whole, whose trunk stands inside the square. */
	protected static void clearTrees(ServerLevel l, BlockPos m, int r) {
		for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
			int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING, m.getX() + x, m.getZ() + z);
			for (int h = 0; h < 40; h++) {
				BlockPos b = new BlockPos(m.getX() + x, y - h, m.getZ() + z);
				BlockState s = l.getBlockState(b);
				if (s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS) || s.is(Blocks.BEE_NEST) || s.is(Blocks.VINE)) l.setBlock(b, Blocks.AIR.defaultBlockState(), 18); else if (s.isSolidRender()) break;
			}
		}
	}

	/** Fells the trees whose trunk is this near, whole: what hung on them goes too, what belongs to other trees stays. */
	protected static void fell(ServerLevel l, BlockPos m, double r) {
		java.util.ArrayDeque<BlockPos> next = new java.util.ArrayDeque<>();
		java.util.Set<BlockPos> logs = new java.util.HashSet<>();
		for (BlockPos p : BlockPos.betweenClosed(m.offset(-(int) r, -4, -(int) r), m.offset((int) r, 5, (int) r))) if (Math.hypot(p.getX() - m.getX(), p.getZ() - m.getZ()) <= r && l.getBlockState(p).is(BlockTags.LOGS) && logs.add(p.immutable())) next.add(p.immutable());
		while (!next.isEmpty() && logs.size() < 4000) { BlockPos a = next.poll(); for (BlockPos p : BlockPos.betweenClosed(a.offset(-1, -1, -1), a.offset(1, 1, 1))) if (l.getBlockState(p).is(BlockTags.LOGS) && logs.add(p.immutable())) next.add(p.immutable()); }
		for (BlockPos p : logs) l.setBlock(p, Blocks.AIR.defaultBlockState(), 18);
		java.util.Set<BlockPos> loose = new java.util.HashSet<>();
		for (BlockPos p : logs) for (BlockPos q : BlockPos.betweenClosed(p.offset(-5, -4, -5), p.offset(5, 5, 5))) if (l.getBlockState(q).is(BlockTags.LEAVES) || l.getBlockState(q).is(Blocks.BEE_NEST)) loose.add(q.immutable());
		for (BlockPos q : loose) {
			boolean held = false;
			for (BlockPos p : BlockPos.betweenClosed(q.offset(-4, -4, -4), q.offset(4, 4, 4))) if (l.getBlockState(p).is(BlockTags.LOGS)) { held = true; break; }
			if (!held) l.setBlock(q, Blocks.AIR.defaultBlockState(), 18);
		}
	}
	/** Even ground, round, with soft edges. The leaves above stay. */
	protected static void even(ServerLevel l, BlockPos m, double r) { even(l, m, r, Blocks.GRASS_BLOCK, Blocks.DIRT); }
	protected static void even(ServerLevel l, BlockPos m, double r, Block top, Block under) {
		int R = (int) r + 5;
		for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
			double far = Math.hypot(x, z);
			if (far > R) continue;
			BlockPos c = m.offset(x, 0, z);
			int land = top(l, c.getX(), c.getZ()).getY();
			while (land > l.getMinY() && (!l.getBlockState(c.atY(land - 1)).isSolidRender() || l.getBlockState(c.atY(land - 1)).is(BlockTags.LOGS))) land--;
			int want = (int) Math.round(m.getY() + (land - m.getY()) * Math.clamp((far - r) / 5, 0, 1));
			for (int y = land + 1; y >= want; y--) if (l.getFluidState(c.atY(y)).isEmpty()) l.setBlock(c.atY(y), Blocks.AIR.defaultBlockState(), 18);
			for (int y = land; y < want - 1; y++) l.setBlock(c.atY(y), under.defaultBlockState(), 18);
			l.setBlock(c.atY(want - 1), top.defaultBlockState(), 18);
		}
	}
	/** Cuts what is high enough to stand in the way of the camera or the feet. */
	protected static void mow(ServerLevel l, double x, double z, double r) {
		for (int a = (int) -r - 1; a <= r + 1; a++) for (int b = (int) -r - 1; b <= r + 1; b++) {
			if (Math.hypot(a, b) > r) continue;
			BlockPos at = top(l, (int) Math.floor(x) + a, (int) Math.floor(z) + b);
			BlockState s = l.getBlockState(at);
			if (!s.isAir() && !s.is(Blocks.PINK_PETALS) && s.getCollisionShape(l, at).isEmpty() && l.getFluidState(at).isEmpty()) l.setBlock(at, Blocks.AIR.defaultBlockState(), 18);
		}
	}
	/** Fallen petals. */
	protected static void petals(ServerLevel l, BlockPos m, int r, double much) {
		Random n = new Random(3);
		for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
			BlockPos at = top(l, m.getX() + x, m.getZ() + z);
			if (Math.hypot(x, z) > r || n.nextDouble() > much || !l.getBlockState(at).isAir() || !l.getBlockState(at.below()).is(Blocks.GRASS_BLOCK)) continue;
			l.setBlock(at, n.nextInt(6) == 0 ? Blocks.SHORT_GRASS.defaultBlockState() : Blocks.PINK_PETALS.defaultBlockState().setValue(net.minecraft.world.level.block.FlowerBedBlock.AMOUNT, 1 + n.nextInt(4)).setValue(net.minecraft.world.level.block.FlowerBedBlock.FACING, Direction.Plane.HORIZONTAL.getRandomDirection(l.random)), 2);
		}
	}

	// ---- bricks ----

	protected static BlockState stair(Block b, Direction up, boolean upside) { return b.defaultBlockState().setValue(StairBlock.FACING, up).setValue(StairBlock.HALF, upside ? Half.TOP : Half.BOTTOM); }
	protected static BlockState slab(Block b, boolean top) { return b.defaultBlockState().setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM); }
	protected static BlockState axis(Block b, Direction.Axis a) { return b.defaultBlockState().setValue(RotatedPillarBlock.AXIS, a); }
	protected static BlockState lantern(Block b, boolean hangs) { return b.defaultBlockState().setValue(LanternBlock.HANGING, hangs); }
	protected static BlockState leaves(Block b) { return b.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true); }
	/** A trapdoor that stands upright on the side it opens to. */
	protected static BlockState flap(Block b, Direction away) { return b.defaultBlockState().setValue(TrapDoorBlock.FACING, away).setValue(TrapDoorBlock.OPEN, true).setValue(TrapDoorBlock.HALF, Half.BOTTOM); }

	/** Blocks counted from a corner stone. */
	protected static final class Site {
		final ServerLevel l;
		final BlockPos o;
		Site(ServerLevel l, BlockPos o) { this.l = l; this.o = o; }
		BlockPos at(int x, int y, int z) { return o.offset(x, y, z); }
		BlockState get(int x, int y, int z) { return l.getBlockState(at(x, y, z)); }
		void put(int x, int y, int z, BlockState s) { l.setBlock(at(x, y, z), s, 18); }
		void put(int x, int y, int z, Block b) { put(x, y, z, b.defaultBlockState()); }
		/** For fences, panes and everything else that looks at its neighbours. */
		void join(int x, int y, int z, Block b) { join(x, y, z, b.defaultBlockState()); }
		void join(int x, int y, int z, BlockState b) { l.setBlock(at(x, y, z), Block.updateFromNeighbourShapes(b, l, at(x, y, z)), 3); }
		void fill(int x, int y, int z, int X, int Y, int Z, BlockState s) { for (int a = Math.min(x, X); a <= Math.max(x, X); a++) for (int b = Math.min(y, Y); b <= Math.max(y, Y); b++) for (int c = Math.min(z, Z); c <= Math.max(z, Z); c++) put(a, b, c, s); }
		void fill(int x, int y, int z, int X, int Y, int Z, Block b) { fill(x, y, z, X, Y, Z, b.defaultBlockState()); }
	}
}
