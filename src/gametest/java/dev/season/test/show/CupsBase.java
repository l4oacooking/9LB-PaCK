package dev.season.test.show;

import dev.season.arena.Arena;
import dev.season.arena.Round;
import dev.season.arena.Talk;
import dev.season.arena.Tournament;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** What all photos of tournaments need: the eight who play, starting a real match, and finding a good piece of its land. */
abstract class CupsBase extends Studio {
	/** Who plays, with their looks: eight different people. */
	private static final Object[][] CREW = { { "Nora", 5 }, { "Milo", 15 }, { "Zed", 11 }, { "Ivy", 0 }, { "Rex", 12 }, { "Luna", 4 }, { "Finn", 16 }, { "Kai", 10 } };
	/** Where the one at the PC stands between two matches. */
	protected Vec3 spot = Vec3.ZERO;
	protected Actor nora, milo, zed, ivy, rex, luna, finn, kai;

	/** --only a+b runs every scene with a or b in its name. */
	@Override protected void scene(String name, Runnable what) {
		if (!ONLY.isEmpty() && Arrays.stream(ONLY.split("\\+")).noneMatch(name::contains)) return;
		super.scene(name + (ONLY.isEmpty() ? "" : " " + ONLY), () -> { try { what.run(); } finally { hud(true); stop(); } });
	}

	protected void crew() {
		if (nora != null) return;
		Actor[] a = new Actor[8];
		for (int i = 0; i < 8; i++) a[i] = actor((String) CREW[i][0], (int) CREW[i][1]);
		nora = a[0]; milo = a[1]; zed = a[2]; ivy = a[3]; rex = a[4]; luna = a[5]; finn = a[6]; kai = a[7];
	}
	protected List<Actor> all() { return List.of(nora, milo, zed, ivy, rex, luna, finn, kai); }

	// ---- things of the mod that are not public

	static Object get(Object of, String field) {
		try { Field f = field(of instanceof Class<?> c ? c : of.getClass(), field); return f.get(of instanceof Class<?> ? null : of); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
	}
	static void put(Object of, String field, Object value) {
		try { field(of instanceof Class<?> c ? c : of.getClass(), field).set(of instanceof Class<?> ? null : of, value); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
	}
	private static Field field(Class<?> c, String name) throws NoSuchFieldException {
		for (Class<?> k = c; k != null; k = k.getSuperclass()) try { Field f = k.getDeclaredField(name); f.setAccessible(true); return f; } catch (NoSuchFieldException next) { /* its parent */ }
		throw new NoSuchFieldException(c + "." + name);
	}
	static Class<?> cls(String name) { try { return Class.forName(name); } catch (ClassNotFoundException e) { throw new IllegalStateException(e); } }

	// ---- a match

	static Tournament now() { return Arena.running(); }
	static Round round() { return (Round) get(now(), "round"); }
	static boolean is(Tournament.Phase p) { return now() != null && now().phase() == p; }
	/** The number of the next piece of wild land; the same number is always the same land. */
	@SuppressWarnings("unchecked") protected void nextLand(int n) { server(s -> ((dev.season.api.Store<Integer>) get(cls("dev.season.arena.Fields"), "NEXT")).set(s, n)); }

	/** Somebody presses Start on the phone, the others Join. Nobody is inside yet. */
	protected void ask(String game, boolean own, boolean copy, long fee, Actor starter) {
		stop();
		server(s -> {
			ServerPlayer me = me(s);
			if (me.gameMode() != GameType.SURVIVAL) me.setGameMode(GameType.SURVIVAL);
			if (Arena.isInside(me) || me.distanceToSqr(spot) > 900) me.teleportTo(s.overworld(), spot.x, spot.y, spot.z, java.util.Set.of(), 0, 0, false);
			boolean here = dev.season.arena.Games.get(game).field() == dev.season.arena.Game.Field.HERE;
			String why = Arena.start(starter.p, game, own, here ? 0 : fee);
			if (!why.isEmpty()) throw new IllegalStateException(game + " cannot start: " + why);
		});
	}
	protected void answers(boolean iPlay, Actor... who) {
		server(s -> {
			for (Actor a : actors) Arena.press(a.p, Arrays.asList(who).contains(a) ? Talk.Click.JOIN : Talk.Click.NOT_NOW, a.id());
			Arena.press(me(s), iPlay ? Talk.Click.JOIN : Talk.Click.NOT_NOW, Talk.Press.NOBODY);
		});
	}
	/** Until everybody stands inside and the countdown runs. A game right where everybody is comes after its five minutes and has none. */
	protected void inside() { if (!until("everybody is inside", 8000, s -> is(Tournament.Phase.COUNTDOWN) || is(Tournament.Phase.PLAY))) throw new IllegalStateException("nobody got inside"); }
	protected void begins() { until("it begins", 400, s -> is(Tournament.Phase.PLAY)); }
	/** A whole start: afterwards the round runs. */
	protected void match(String game, boolean own, boolean copy, boolean iPlay, Actor... who) {
		ask(game, own, copy, 50, who[0]);
		answers(iPlay, who);
		inside();
		begins();
	}
	/** The one at the PC comes to watch, as with the button in the app, and can fly around. */
	protected void watch() {
		server(s -> {
			if (Arena.holds(me(s))) Arena.press(me(s), Talk.Click.LEAVE, Talk.Press.NOBODY);
			if (me(s).gameMode() != GameType.SURVIVAL) me(s).setGameMode(GameType.SURVIVAL);
			((java.util.Map<?, ?>) get(Arena.class, "looked")).clear();
			Arena.press(me(s), Talk.Click.WATCH, Talk.Press.NOBODY);
			if (!Arena.isInside(me(s))) throw new IllegalStateException("cannot watch");
		});
		wait(5);
	}
	/** The same as waiting: the clock of the match goes on to this tick. */
	protected static void clock(int tick) { put(now(), "ticks", tick); put(now(), "dirty", true); }
	/** Everybody goes home. */
	protected void stop() {
		server(s -> { for (Actor a : actors) { a.each = null; if (a.p != null) a.stop(); } if (now() != null || Arena.deciding()) Arena.stop(s); });
		wait(3);
	}

	// ---- photos

	/** 3 is what most people play with; the menus of the mod get 4, so that their text is big enough to be cut out. */
	protected void gui(int scale) { t.runOnClient(mc -> { mc.options.guiScale().set(scale); mc.resizeDisplay(); }); wait(2); }
	/** One of our menus, big. */
	protected void app(String name) { gui(4); wait(6); clean(); menu(name); gui(3); }
	/** No lines about who joined, no advancements, no other news of the phone. */
	protected void clean() { t.runOnClient(mc -> { mc.gui.getChat().clearMessages(true); mc.getToastManager().clear(); ((java.util.Collection<?>) get(dev.season.client.phone.Banners.class, "WAITING")).clear(); put(dev.season.client.phone.Banners.class, "now", null); }); }
	private static volatile long alive;
	@Override protected void wait(int ticks) { alive = System.currentTimeMillis(); super.wait(ticks); }
	/** If nothing happens for three minutes, says where it hangs and ends the game, so that the others who wait get their turn. */
	protected static void watchdog() {
		alive = System.currentTimeMillis();
		Thread d = new Thread(() -> {
			while (System.currentTimeMillis() - alive < 180_000) try { Thread.sleep(2000); } catch (InterruptedException e) { return; }
			Thread.getAllStackTraces().forEach((th, st) -> { if (th.getName().contains("Test") || th.getName().contains("Server thread") || th.getName().contains("Render")) note("HANGS " + th.getName() + " " + Arrays.stream(st).limit(18).toList()); });
			Runtime.getRuntime().halt(4);
		}, "Cups watchdog");
		d.setDaemon(true);
		d.start();
	}
	/** Things that lie around and arrows are gone, so that nothing hangs in front of the camera. */
	protected void tidy() { cmd("kill @e[type=item]", "kill @e[type=experience_orb]", "kill @e[type=arrow]"); }
	protected void hud(boolean on) { t.runOnClient(mc -> mc.options.hideGui = !on); }
	/** As the player sees it, without the lines about who joined. */
	protected void seen(String name) {
		clean();
		view(name);
	}
	/** Several photos in a row, some ticks apart. */
	protected void burst(String name, int n, int gap) { hud(false); for (int i = 1; i <= n; i++) { view(name + "-" + i); wait(gap); } }

	// ---- land

	/** A place for people and a camera: f blocks away from the camera's side, r to the right. */
	record Stage(ServerLevel level, Vec3 o, Vec3 d, double score) {
		Vec3 right() { return new Vec3(-d.z, 0, d.x); }
		double x(double f, double r) { return o.x + d.x * f - d.z * r; }
		double z(double f, double r) { return o.z + d.z * f + d.x * r; }
		/** On the ground there. */
		Vec3 at(double f, double r) { double x = x(f, r), z = z(f, r); return new Vec3(x, floor(level, Mth.floor(x), Mth.floor(z)), z); }
		/** So many blocks above the ground of the stage. */
		Vec3 up(double f, double y, double r) { return new Vec3(x(f, r), o.y + y, z(f, r)); }
		BlockPos block(double f, double r) { return BlockPos.containing(at(f, r)); }
		/** Looking away from the camera is 0, to the right 90. */
		float yaw(double turn) { return (float) (Math.toDegrees(Math.atan2(-d.x, d.z)) + turn); }
		Stage turned(double degrees) { double a = Math.toRadians(degrees), c = Math.cos(a), s = Math.sin(a); return new Stage(level, o, new Vec3(d.x * c - d.z * s, 0, d.x * s + d.z * c), score); }
		Stage moved(double f, double r) { return new Stage(level, at(f, r), d, score); }
	}
	protected void camera(Stage s, double f, double y, double r, double toF, double toY, double toR) { camera(s.level, s.up(f, y, r), s.up(toF, toY, toR)); }

	/** The first free height above the ground, not counting trees and plants. */
	static int floor(ServerLevel l, int x, int z) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
		while (p.getY() > l.getMinY()) { BlockState s = l.getBlockState(p.move(0, -1, 0)); if (!s.is(BlockTags.LOGS) && !s.is(BlockTags.LEAVES) && !s.getCollisionShape(l, p).isEmpty()) return p.getY() + 1; }
		return p.getY();
	}

	/** The best piece of land near a point: level, dry and without trees where people stand, and behind it hills to look at. size: radius of the free place. */
	static Stage find(ServerLevel l, BlockPos c, int reach, int size, boolean hills) {
		record Spot(int x, int y, int z, double bad) {}
		List<Spot> spots = new ArrayList<>();
		for (int x = -reach; x <= reach; x += 3) for (int z = -reach; z <= reach; z += 3) {
			int px = c.getX() + x, pz = c.getZ() + z, y = floor(l, px, pz);
			double bad = Math.hypot(x, z) * .02;
			for (int dx = -size; dx <= size && bad < 60; dx++) for (int dz = -size; dz <= size; dz++) {
				if (dx * dx + dz * dz > size * size) continue;
				int h = floor(l, px + dx, pz + dz), top = l.getHeight(Heightmap.Types.MOTION_BLOCKING, px + dx, pz + dz);
				bad += Math.abs(h - y) * .35;
				if (top > h + 1) bad += dx * dx + dz * dz < size * size / 3 ? 2 : .7;
				if (!l.getFluidState(new BlockPos(px + dx, h, pz + dz)).isEmpty() || !l.getFluidState(new BlockPos(px + dx, h - 1, pz + dz)).isEmpty()) bad += 1.5;
			}
			spots.add(new Spot(px, y, pz, bad));
		}
		spots.sort(Comparator.comparingDouble(Spot::bad));
		Stage best = null;
		var g = l.getChunkSource().getGenerator(); var r = l.getChunkSource().randomState();
		for (Spot s : spots.subList(0, Math.min(14, spots.size()))) for (int i = 0; i < 24; i++) {
			double a = i * Math.PI / 12, dx = Math.cos(a), dz = Math.sin(a), high = 0, wall = 0;
			if (hills) for (int far : new int[] { 60, 90, 120, 150, 180 }) high = Math.max(high, Math.toDegrees(Math.atan2(g.getBaseHeight((int) (s.x + dx * far), (int) (s.z + dz * far), Heightmap.Types.WORLD_SURFACE_WG, l, r) - s.y, far)));
			// Nothing right behind the people that closes the view, and some trees further away.
			double trees = 0;
			for (int far = 3; far <= 16; far++) for (int side = -1; side <= 1; side++) { int x = (int) (s.x + dx * far - dz * side * far * .4), z = (int) (s.z + dz * far + dx * side * far * .4); wall = Math.max(wall, (floor(l, x, z) - s.y - 1) / (double) far); if (l.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) > floor(l, x, z) + 2) { if (far < 9) wall += .06; else trees += .5; } }
			// Behind the camera there has to be room, too.
			for (int back = 1; back <= 8; back++) { int x = (int) (s.x - dx * back), z = (int) (s.z - dz * back); if (floor(l, x, z) > s.y + 1 || l.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) > floor(l, x, z) + 1) wall += .15; }
			double score = Math.min(high, 20) + Math.min(trees, 4) - wall * 30 - s.bad * .5;
			if (best == null || score > best.score) best = new Stage(l, new Vec3(s.x + .5, s.y, s.z + .5), new Vec3(dx, 0, dz), score);
		}
		return best;
	}
	/** Takes away high grass where people stand and in front of the camera, and leaves the flowers. */
	static void trim(Stage s, double fromF, double toF, double wide) {
		for (double f = fromF; f <= toF; f += .5) for (double r = -wide; r <= wide; r += .5) {
			BlockPos p = s.block(f, r);
			for (int y = 0; y <= 2; y++) { BlockState b = s.level.getBlockState(p.above(y)); if (b.is(Blocks.SHORT_GRASS) || b.is(Blocks.TALL_GRASS) || b.is(Blocks.FERN) || b.is(Blocks.LARGE_FERN) || b.is(Blocks.BUSH)) s.level.setBlock(p.above(y), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE); }
		}
	}

	/** A level way over uneven land, with soft edges: grass where people run, nothing in front of the camera. Only on the server's thread. */
	static void level(Stage g, double from, double to, double wide) {
		ServerLevel l = g.level;
		int y = Mth.floor(g.o.y);
		java.util.Set<BlockPos> done = new java.util.HashSet<>();
		java.util.Random n = new java.util.Random(5);
		for (double f = from - 5; f <= to + 5; f += .5) for (double r = -wide - 5; r <= wide + 5; r += .5) {
			BlockPos p = BlockPos.containing(g.up(f, 0, r));
			if (!done.add(p)) continue;
			double off = Math.max(0, Math.max(Math.abs(r) - wide, Math.max(from - f, f - to))) / 5;
			int h = floor(l, p.getX(), p.getZ()), want = (int) Math.round(y + (h - y) * Math.min(1, off));
			for (int k = Math.max(h, y) + 16; k >= want; k--) { BlockPos b = p.atY(k); if (!l.getBlockState(b).isAir()) l.setBlock(b, Blocks.AIR.defaultBlockState(), 18); }
			l.setBlock(p.atY(want - 1), Blocks.GRASS_BLOCK.defaultBlockState(), 18);
			for (int k = want - 2; k > want - 9; k--) { BlockPos b = p.atY(k); if (l.getBlockState(b).isSolidRender()) break; l.setBlock(b, Blocks.DIRT.defaultBlockState(), 18); }
			if (Math.abs(r) > 2.6 && n.nextInt(7) == 0) l.setBlock(p.atY(want), new Block[] { Blocks.SHORT_GRASS, Blocks.SHORT_GRASS, Blocks.OXEYE_DAISY, Blocks.POPPY, Blocks.CORNFLOWER }[n.nextInt(5)].defaultBlockState(), 18);
		}
	}

	/** One piece of wild land the arena would take, judged from its numbers only. dir: where the hills are. */
	record Land(int n, BlockPos mid, double score, double dir, String text) {}
	/** The same sums as in Place.nice, so that this is really the land of match n. */
	private static BlockPos middle(ServerLevel l, int n, int radius) {
		BlockPos corner = new BlockPos(1_000_000 + n % 2000 * 10_000, 0, n / 2000 * 10_000), best = corner;
		double most = -1;
		for (int i = 0; i < 36; i++) {
			BlockPos at = corner.offset(i % 6 * 640 + 8, 0, i / 6 * 640 + 8);
			double good = 0;
			for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
				Holder<Biome> b = biome(l, at.getX() + dx * radius / 3, at.getZ() + dz * radius / 3);
				double weight = 1 + 0.5 * (3 - Math.max(Math.abs(dx), Math.abs(dz)));
				if (b.is(BiomeTags.IS_OCEAN) || b.is(BiomeTags.IS_DEEP_OCEAN)) weight *= -1;
				else if (b.is(BiomeTags.IS_RIVER) || b.is(BiomeTags.IS_MOUNTAIN) || b.is(BiomeTags.IS_BEACH)) weight *= 0.2;
				else if (b.is(Biomes.SWAMP) || b.is(Biomes.MANGROVE_SWAMP) || b.is(BiomeTags.IS_JUNGLE) || b.is(Biomes.DARK_FOREST)) weight *= 0.5;
				good += weight;
			}
			if (good > most) { most = good; best = at; }
		}
		return best;
	}
	private static Holder<Biome> biome(ServerLevel l, int x, int z) { return l.getChunkSource().getGenerator().getBiomeSource().getNoiseBiome(x >> 2, 20, z >> 2, l.getChunkSource().randomState().sampler()); }
	private static double nice(Holder<Biome> b) {
		if (b.is(Biomes.CHERRY_GROVE)) return 7;
		if (b.is(Biomes.MEADOW) || b.is(Biomes.FLOWER_FOREST) || b.is(Biomes.SUNFLOWER_PLAINS)) return 5;
		if (b.is(Biomes.PLAINS) || b.is(Biomes.BIRCH_FOREST)) return 3;
		if (b.is(Biomes.SAVANNA) || b.is(Biomes.FOREST) || b.is(Biomes.TAIGA)) return 1;
		return -4;
	}
	/** The best pieces of land out of many, for an arena of this size. */
	protected static List<Land> lands(ServerLevel l, int radius, int many) {
		record Try(int n, BlockPos mid, double score) {}
		List<Try> tries = new ArrayList<>();
		for (int n = 0; n < many; n++) {
			BlockPos m = middle(l, n, radius);
			double score = 0;
			for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) score += nice(biome(l, m.getX() + dx * 24, m.getZ() + dz * 24)) / 9;
			int hills = 0;
			for (int i = 0; i < 16; i++) for (int far : new int[] { 100, 150, 200 }) if (biome(l, (int) (m.getX() + Math.cos(i * Math.PI / 8) * far), (int) (m.getZ() + Math.sin(i * Math.PI / 8) * far)).is(BiomeTags.IS_MOUNTAIN)) hills++;
			tries.add(new Try(n, m, score + Math.min(hills, 14) * .7));
		}
		tries.sort(Comparator.comparingDouble(t -> -t.score));
		var g = l.getChunkSource().getGenerator(); var r = l.getChunkSource().randomState();
		List<Land> out = new ArrayList<>();
		for (Try t : tries.subList(0, Math.min(30, tries.size()))) {
			int y = g.getBaseHeight(t.mid.getX(), t.mid.getZ(), Heightmap.Types.WORLD_SURFACE_WG, l, r);
			double rough = 0, best = -99, dir = 0;
			for (int i = 0; i < 8; i++) for (int far : new int[] { 8, 18 }) rough += Math.abs(g.getBaseHeight((int) (t.mid.getX() + Math.cos(i * Math.PI / 4) * far), (int) (t.mid.getZ() + Math.sin(i * Math.PI / 4) * far), Heightmap.Types.WORLD_SURFACE_WG, l, r) - y);
			double[] up = new double[16];
			for (int i = 0; i < 16; i++) for (int far : new int[] { 70, 100, 130, 160, 190 }) up[i] = Math.max(up[i], Math.toDegrees(Math.atan2(g.getBaseHeight((int) (t.mid.getX() + Math.cos(i * Math.PI / 8) * far), (int) (t.mid.getZ() + Math.sin(i * Math.PI / 8) * far), Heightmap.Types.WORLD_SURFACE_WG, l, r) - y, far)));
			for (int i = 0; i < 16; i++) { double s = (up[(i + 15) % 16] + 2 * up[i] + up[(i + 1) % 16]) / 4; if (s > best) { best = s; dir = i * Math.PI / 8; } }
			double score = t.score + Math.min(best, 22) - rough * .35 - (y <= 63 ? 20 : 0);
			out.add(new Land(t.n, t.mid.atY(y), score, dir, "%s, %.0f degrees of hills, rough %.0f".formatted(biome(l, t.mid.getX(), t.mid.getZ()).unwrapKey().map(k -> k.identifier().getPath()).orElse("?"), best, rough)));
		}
		out.sort(Comparator.comparingDouble(t -> -t.score));
		return out;
	}
	protected static ServerLevel wild(MinecraftServer s) { return (ServerLevel) invokeLevel(s, "WILD"); }
	private static Object invokeLevel(MinecraftServer s, String which) { @SuppressWarnings("unchecked") var key = (net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level>) get(cls("dev.season.arena.Fields"), which); return s.getLevel(key); }
}
