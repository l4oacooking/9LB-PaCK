package dev.season.test.show;

import dev.season.Season;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * For photos of the mod: a normal world, test players that everybody can see, and a camera. Every scene is a class of its own that starts with "public class X extends Studio" and has scenes().
 * Start one with: node tools/dev/shoot.cjs X
 */
public abstract class Studio implements FabricClientGameTest {
	protected ClientGameTestContext t;
	protected TestSingleplayerContext w;
	protected final List<Actor> actors = new java.util.concurrent.CopyOnWriteArrayList<>();
	private final List<String> wrong = new ArrayList<>();
	/** What --only said, or empty. */
	protected static final String ONLY = System.getenv().getOrDefault("SEASON_ONLY", "");

	/** The scenes, one after the other. Put each into scene("name", () -> ...), then one that breaks does not stop the others. */
	protected abstract void scenes();
	/** Another land, if the usual one does not fit. */
	protected String seed() { return "9LB PaCK"; }

	@Override public final void runTest(ClientGameTestContext t) {
		this.t = t;
		t.runOnClient(mc -> {
			mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0);
			mc.options.renderDistance().set(12);
			mc.options.simulationDistance().set(8);
			mc.options.framerateLimit().set(60);
			mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.FANCY);
			mc.options.bobView().set(false);
			mc.options.guiScale().set(4);
		});
		t.getInput().resizeWindow(1920, 1080);
		ServerTickEvents.END_SERVER_TICK.register(s -> { for (Actor a : actors) try { a.tick(); } catch (RuntimeException e) { note("WRONG", "An actor broke: " + a.profile.name() + " " + e); Season.LOG.error("actor", e); actors.remove(a); } });
		try (TestSingleplayerContext world = t.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> { s.setSeed(seed()); s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE); s.setAllowCommands(true); }).create()) {
			w = world;
			cmd("gamerule send_command_feedback false", "gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule show_advancement_messages false", "weather clear", "time set 6000");
			t.waitTicks(20);
			scenes();
			server(s -> { for (Actor a : actors) a.leaves(); actors.clear(); });
			t.waitTicks(5);
		}
		if (!wrong.isEmpty()) throw new AssertionError(String.join("\n", wrong));
	}

	/** Shown in the answer of shoot.cjs. */
	protected static void note(String what) { note("NOTE", what); }
	private static void note(String kind, String what) { Season.LOG.info("SCENE {} {}", kind, what); }

	/** One part of the photos. Skipped if --only says another word. */
	protected void scene(String name, Runnable what) {
		if (!ONLY.isEmpty() && !name.contains(ONLY)) return;
		try { what.run(); } catch (Throwable e) { wrong.add(name + ": " + e); note("WRONG", name + ": " + e + " at " + java.util.Arrays.stream(e.getStackTrace()).filter(f -> f.getClassName().contains("test.show")).limit(3).toList()); Season.LOG.error("scene " + name, e); }
		close();
	}

	// ---- the world, on the server's thread

	protected void server(Consumer<MinecraftServer> what) { w.getServer().runOnServer(what::accept); }
	protected <T> T ask(java.util.function.Function<MinecraftServer, T> what) { Object[] out = new Object[1]; w.getServer().runOnServer(s -> out[0] = what.apply(s)); @SuppressWarnings("unchecked") T r = (T) out[0]; return r; }
	/** The one who sits at the PC. Also the camera. */
	protected static ServerPlayer me(MinecraftServer s) { return s.getPlayerList().getPlayers().stream().filter(p -> s.isSingleplayerOwner(p.nameAndId())).findFirst().orElse(s.getPlayerList().getPlayers().getFirst()); }
	protected void cmd(String... all) { for (String c : all) w.getServer().runCommand(c); }
	/** Commands with places relative to a point: "fill ~ ~ ~ ~5 ~ ~5 stone" counts from there. */
	protected void cmdAt(BlockPos at, String... all) { for (String c : all) w.getServer().runCommand("execute positioned %d %d %d run %s".formatted(at.getX(), at.getY(), at.getZ(), c)); }
	/** Lets time go by: 20 ticks are a second. */
	protected void wait(int ticks) { t.waitTicks(ticks); }
	/** Waits until something is true on the server, and says so in the notes if it never is. */
	protected boolean until(String what, int ticks, Predicate<MinecraftServer> done) {
		for (int i = 0; i < ticks; i++) { if (ask(done::test)) return true; t.waitTick(); }
		note("Waited too long: " + what);
		return false;
	}

	/** Loads the land there, so blocks can be read and set. */
	protected static void load(ServerLevel l, BlockPos at, int chunks) { for (int x = -chunks; x <= chunks; x++) for (int z = -chunks; z <= chunks; z++) l.getChunk((at.getX() >> 4) + x, (at.getZ() >> 4) + z); }
	/** The first free block above the ground, without leaves. */
	protected static BlockPos top(ServerLevel l, int x, int z) { l.getChunk(x >> 4, z >> 4); return l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z)); }
	/** The nearest place with this kind of land, for example Biomes.CHERRY_GROVE, on the surface. */
	protected BlockPos biome(ResourceKey<Biome> which) {
		return ask(s -> { ServerLevel l = s.overworld(); var f = l.findClosestBiome3d((Holder<Biome> b) -> b.is(which), new BlockPos(0, 80, 0), 6400, 32, 64); return f == null ? null : top(l, f.getFirst().getX(), f.getFirst().getZ()); });
	}
	/** Makes flat, free ground: grass at y - 1, dirt below, air above. Softer than a box: the edge follows the land for some blocks. Returns its middle, one above the ground. */
	protected BlockPos flat(BlockPos middle, int radius) {
		server(s -> {
			ServerLevel l = s.overworld();
			load(l, middle, (radius + 10 >> 4) + 1);
			int y = middle.getY();
			for (int x = -radius - 8; x <= radius + 8; x++) for (int z = -radius - 8; z <= radius + 8; z++) {
				double far = Math.max(Math.max(Math.abs(x), Math.abs(z)) - radius, 0);
				BlockPos c = middle.offset(x, 0, z);
				int land = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, c.getX(), c.getZ());
				// Trees are not land.
				while (land > l.getMinY() && !natural(l.getBlockState(c.atY(land - 1)))) land--;
				int want = (int) Math.round(y + (land - y) * Math.min(1, far / 8));
				for (int h = Math.max(land, y) + 40; h >= want; h--) { BlockPos b = c.atY(h); if (!l.getBlockState(b).isAir()) l.setBlock(b, Blocks.AIR.defaultBlockState(), 18); }
				l.setBlock(c.atY(want - 1), Blocks.GRASS_BLOCK.defaultBlockState(), 18);
				for (int h = want - 2; h > want - 6; h--) { BlockPos b = c.atY(h); if (!l.getBlockState(b).isSolidRender()) l.setBlock(b, Blocks.DIRT.defaultBlockState(), 18); }
			}
		});
		return middle;
	}
	private static boolean natural(BlockState s) { return s.isSolidRender() && !s.is(net.minecraft.tags.BlockTags.LOGS) && !s.is(net.minecraft.tags.BlockTags.LEAVES); }
	protected static void set(ServerLevel l, BlockPos at, BlockState s) { l.setBlock(at, s, 3); }
	protected static void set(ServerLevel l, BlockPos at, Block b) { set(l, at, b.defaultBlockState()); }
	protected static void box(ServerLevel l, BlockPos a, BlockPos b, Block what) { for (BlockPos p : BlockPos.betweenClosed(a, b)) l.setBlock(p.immutable(), what.defaultBlockState(), 3); }
	protected static void walls(ServerLevel l, BlockPos a, BlockPos b, Block what) { for (BlockPos p : BlockPos.betweenClosed(a, b)) if (p.getX() == a.getX() || p.getX() == b.getX() || p.getZ() == a.getZ() || p.getZ() == b.getZ()) l.setBlock(p.immutable(), what.defaultBlockState(), 3); }

	// ---- people

	/** Somebody joins the server. look: 0 to 17, one of Minecraft's own skins. Then use at, walk, holds ... inside server(...). */
	protected Actor actor(String name, int look) {
		Actor a = new Actor(name, look);
		for (int i = 0; i < 400; i++) { if (ask(a::joins)) { actors.add(a); return a; } t.waitTick(); }
		throw new AssertionError(name + " cannot join");
	}

	// ---- the camera

	/** Flies there and looks at a point. The camera itself is never in the picture. In a tournament use look() instead, because the one who plays must not fly. */
	protected void camera(double x, double y, double z, double toX, double toY, double toZ) { camera(null, new Vec3(x, y, z), new Vec3(toX, toY, toZ)); }
	/** level null: the normal world. */
	protected void camera(ServerLevel level, Vec3 from, Vec3 to) {
		server(s -> {
			ServerPlayer p = me(s);
			if (p.gameMode() != GameType.SPECTATOR) p.setGameMode(GameType.SPECTATOR);
			Vec3 d = to.subtract(from);
			float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
			p.teleportTo(level == null ? s.overworld() : level, from.x, from.y - p.getEyeHeight(), from.z, Set.of(), yaw, pitch, false);
		});
		t.waitTicks(3);
		t.runOnClient(mc -> { mc.player.getAbilities().flying = true; mc.player.setDeltaMovement(Vec3.ZERO); });
	}
	/** Turns the head of the one at the PC, wherever they stand. */
	protected void look(Vec3 to) { t.runOnClient(mc -> { Vec3 d = to.subtract(mc.player.getEyePosition()); mc.player.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z))); mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)))); }); }
	/** 30 is a long lens and looks calm, 70 is what players see. */
	protected void fov(int degrees) { t.runOnClient(mc -> mc.options.fov().set(degrees)); }
	/** Until the land around the camera is drawn. Call it once after a long way, not for every photo. */
	protected void drawn() { try { w.getClientWorld().waitForChunksRender(false, 500); } catch (AssertionError late) { note("not everything is drawn yet"); } t.waitTicks(10); }

	/** A photo without hearts, hand and hotbar, 1920 x 1080. */
	protected void photo(String name) { t.runOnClient(mc -> mc.options.hideGui = true); t.waitTicks(2); shot(name); t.runOnClient(mc -> mc.options.hideGui = false); }
	/** A photo as the player sees it, with everything on the screen. Also for menus. */
	protected void view(String name) { t.waitTicks(2); shot(name); }
	/** A photo of one of our menus. Next to it lies <name>.json with where the menu is in the picture, so it can be cut out. Chat and messages are gone from it. */
	protected void menu(String name) {
		t.runOnClient(mc -> mc.gui.getChat().clearMessages(true));
		view(name);
		int[] r = t.computeOnClient(mc -> {
			if (!(mc.screen instanceof dev.season.client.ui.SeasonScreen s)) return null;
			int[] out = new int[4];
			try { int i = 0; for (String f : List.of("px", "py", "pw", "ph")) { var x = dev.season.client.ui.SeasonScreen.class.getDeclaredField(f); x.setAccessible(true); out[i++] = (int) (x.getInt(s) * mc.getWindow().getGuiScale()); } } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
			return out;
		});
		if (r == null) { note(name + " is not one of our menus"); return; }
		try { java.nio.file.Files.writeString(Path.of(System.getProperty("season.shots"), name + ".json"), "{\"x\":%d,\"y\":%d,\"w\":%d,\"h\":%d}".formatted(r[0], r[1], r[2], r[3])); } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
	}
	private void shot(String name) { t.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix().withDestinationDir(Path.of(System.getProperty("season.shots")))); }

	/** Opens a menu, for example an app: open(() -> PhoneApps.get("bank").open().get()). */
	protected void open(Supplier<Screen> s) { t.setScreen(s); t.waitTicks(14); }
	protected void close() { t.setScreen(() -> null); t.waitTicks(3); }
}
