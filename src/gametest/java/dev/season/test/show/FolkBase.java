package dev.season.test.show;

import dev.season.Season;
import dev.season.client.phone.Banners;
import dev.season.client.ui.Btn;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Tools of the scene Folk that the studio does not have: places with a view, the one at the PC as a player, clicks in menus. */
abstract class FolkBase extends Studio {
	/** While true hearts, hotbar and hints are gone, but the hand and the glowing box stay. */
	private static volatile boolean bare;

	protected void hud() {
		t.runOnClient(mc -> {
			for (Identifier id : List.of(VanillaHudElements.HOTBAR, VanillaHudElements.CROSSHAIR, VanillaHudElements.HELD_ITEM_TOOLTIP, VanillaHudElements.INFO_BAR, VanillaHudElements.EXPERIENCE_LEVEL, VanillaHudElements.HEALTH_BAR, VanillaHudElements.FOOD_BAR, VanillaHudElements.ARMOR_BAR,
				VanillaHudElements.SPECTATOR_MENU, VanillaHudElements.SPECTATOR_TOOLTIP, VanillaHudElements.STATUS_EFFECTS, Season.id("workers_stick"), Season.id("missions"), Season.id("banners")))
				HudElementRegistry.replaceElement(id, old -> (g, d) -> { if (!bare) old.render(g, d); });
			mc.options.gamma().set(1.0);
			// These photos are made on 26 December, when Minecraft shows its chests as presents. The posters are for the whole year.
			try {
				var all = net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher.class.getDeclaredField("renderers");
				all.setAccessible(true);
				var present = net.minecraft.client.renderer.blockentity.ChestRenderer.class.getDeclaredField("xmasTextures");
				present.setAccessible(true);
				for (Object r : ((Map<?, ?>) all.get(mc.getBlockEntityRenderDispatcher())).values()) if (r instanceof net.minecraft.client.renderer.blockentity.ChestRenderer<?>) present.setBoolean(r, false);
			} catch (ReflectiveOperationException e) { note("chests stay presents: " + e); }
		});
		cmd("gamerule locator_bar false", "team add quiet", "team modify quiet nametagVisibility never");
	}
	/** No "new recipe" in the corner. */
	protected void clean() { t.runOnClient(mc -> mc.getToastManager().clear()); }
	/** Names over the heads or not. */
	protected void names(boolean on) { cmd(on ? "team leave @a" : "team join quiet @a"); t.waitTicks(2); }
	/** The picture of the test tool is made outside of the normal drawing, where the glowing box of the stick is collected. So the mod draws it just before, and it stays for this picture. */
	protected void glow() {
		t.runOnClient(mc -> {
			try (var c = mc.levelRenderer.collectPerFrameGizmos()) { call(cls("dev.season.client.workers.Marks"), null, "box"); }
			try {
				var f = net.minecraft.client.renderer.LevelRenderer.class.getDeclaredField("collectedGizmos");
				f.setAccessible(true);
				var all = ((net.minecraft.gizmos.SimpleGizmoCollector) f.get(mc.levelRenderer)).getGizmos();
				all.forEach(g -> g.persistForMillis(1300));
				note("glowing: " + all.size());
			} catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
		});
	}
	/** As the player sees it, hand included, but without hotbar and hints. */
	protected void bare(String name) { bare = true; dark(false); clean(); view(name); dark(true); bare = false; }
	/** The dark edges that Minecraft draws around the picture. */
	private void dark(boolean on) { t.runOnClient(mc -> mc.options.vignette().set(on)); }
	/** Pictures of a moving arm, one after the other, as nobody knows beforehand when it is up. */
	protected void burst(String name, java.util.function.Consumer<net.minecraft.server.MinecraftServer> starts, java.util.function.Consumer<String> how) { for (int i = 0; i < 4; i++) { server(starts); t.waitTicks(i); how.accept(name + "_" + i); t.waitTicks(8); } }
	/** The same with the glowing box. */
	protected void glowing(String name) { glowing(name, null, 0); }
	/** @param starts what happens so many ticks before the picture */
	protected void glowing(String name, java.util.function.Consumer<net.minecraft.server.MinecraftServer> starts, int ticks) { bare = true; dark(false); sleep(1.4); clean(); if (starts != null) { server(starts); t.waitTicks(ticks); } glow(); view(name); dark(true); bare = false; }

	/** Real seconds, for things that move by the clock and not by ticks. */
	protected void sleep(double seconds) { long end = System.nanoTime() + (long) (seconds * 1e9); while (System.nanoTime() < end) t.waitTick(); }
	protected void time(int ticks) { cmd("time set " + ticks); t.waitTicks(3); }
	/** No banner from before slides into the picture. */
	protected void quiet() {
		t.runOnClient(mc -> { try { var w = Banners.class.getDeclaredField("WAITING"); w.setAccessible(true); ((java.util.ArrayDeque<?>) w.get(null)).clear(); var n = Banners.class.getDeclaredField("now"); n.setAccessible(true); n.set(null, null); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); } });
	}

	// ---- the one at the PC as a player

	/** They stand there as a normal player and look at a point. */
	protected void stand(double x, double y, double z, Vec3 to) {
		server(s -> { ServerPlayer p = me(s); p.setGameMode(GameType.SURVIVAL); p.setInvulnerable(true); p.setHealth(20); p.getFoodData().setFoodLevel(20); p.teleportTo(s.overworld(), x, y, z, Set.of(), p.getYRot(), 0, false); });
		t.waitTicks(4);
		look(to);
		t.waitTicks(3);
	}
	/** What lies in the hotbar, the first in the hand. */
	protected void pockets(ItemStack... all) { server(s -> { ServerPlayer p = me(s); p.getInventory().clearContent(); for (int i = 0; i < all.length; i++) p.getInventory().setItem(i, all[i]); p.getInventory().setSelectedSlot(0); }); t.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0)); t.waitTicks(12); }

	protected boolean click(String label) {
		boolean done = t.computeOnClient(mc -> {
			if (mc.screen == null) return false;
			for (var c : List.copyOf(mc.screen.children())) if (c instanceof Btn b && b.active && b.getMessage().getString().startsWith(label)) { mc.screen.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(b.getX() + 2, b.getY() + 2, new net.minecraft.client.input.MouseButtonInfo(0, 0)), false); return true; }
			return false;
		});
		if (!done) note("no button " + label);
		t.waitTicks(8);
		return done;
	}

	/** Grass that would stand in front of somebody; flowers stay. */
	protected static void mow(ServerLevel l, BlockPos middle, int radius) {
		for (BlockPos p : BlockPos.betweenClosed(middle.offset(-radius, -5, -radius), middle.offset(radius, 5, radius))) {
			var b = l.getBlockState(p);
			if (b.is(net.minecraft.world.level.block.Blocks.SHORT_GRASS) || b.is(net.minecraft.world.level.block.Blocks.TALL_GRASS) || b.is(net.minecraft.world.level.block.Blocks.FERN) || b.is(net.minecraft.world.level.block.Blocks.LARGE_FERN)) l.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 18);
		}
	}

	/** Something of the mod that only its own package may call. */
	protected static Object call(Class<?> in, Object on, String name, Object... with) {
		for (Method m : in.getDeclaredMethods()) {
			if (!m.getName().equals(name) || m.getParameterCount() != with.length) continue;
			boolean fits = true;
			for (int i = 0; i < with.length; i++) fits &= with[i] == null || wrap(m.getParameterTypes()[i]).isInstance(with[i]);
			if (!fits) continue;
			try { m.setAccessible(true); return m.invoke(on, with); } catch (ReflectiveOperationException e) { throw new IllegalStateException(name + ": " + (e.getCause() == null ? e : e.getCause()), e); }
		}
		throw new IllegalArgumentException("no " + name + " in " + in);
	}
	private static Class<?> wrap(Class<?> c) { return c == int.class ? Integer.class : c == long.class ? Long.class : c == boolean.class ? Boolean.class : c == double.class ? Double.class : c; }
	protected static Class<?> cls(String name) { try { return Class.forName(name); } catch (ClassNotFoundException e) { throw new IllegalStateException(e); } }

	// ---- places

	/** @param dx,dz where to look */
	protected record Spot(BlockPos at, double dx, double dz, double score) {}

	private static final Map<Long, Integer> HEIGHTS = new HashMap<>();
	/** The height of the land without building it, not counting trees. */
	protected static int high(ServerLevel l, int x, int z) {
		return HEIGHTS.computeIfAbsent((long) x << 32 | z & 0xffffffffL, k -> l.getChunkSource().getGenerator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, l, l.getChunkSource().randomState()));
	}
	protected static Holder<Biome> biomeAt(ServerLevel l, int x, int y, int z) { return l.getChunkSource().getGenerator().getBiomeSource().getNoiseBiome(x >> 2, y >> 2, z >> 2, l.getChunkSource().randomState().sampler()); }
	private static final double[][] WAYS = { { -1, 0 }, { -.9, -.44 }, { -.9, .44 }, { 1, 0 }, { .9, -.44 }, { .9, .44 } };

	/** Places from which one sees far down and mountains behind. */
	protected static List<Spot> vistas(ServerLevel l, BlockPos middle, int radius, int step, Predicate<Holder<Biome>> land, int most) {
		List<Spot> all = new ArrayList<>();
		for (int x = middle.getX() - radius; x <= middle.getX() + radius; x += step) for (int z = middle.getZ() - radius; z <= middle.getZ() + radius; z += step) {
			int h = high(l, x, z);
			if (h < 66 || !land.test(biomeAt(l, x, h, z))) continue;
			for (double[] w : WAYS) {
				if (high(l, x + (int) (w[0] * 8), z + (int) (w[1] * 8)) > h) continue;
				double drop = 0, far = 0;
				for (int d = 24; d <= 104; d += 16) drop += Math.clamp(h - high(l, x + (int) (w[0] * d), z + (int) (w[1] * d)), -25, 35) / 6.0;
				for (int d = 130; d <= 190; d += 20) far = Math.max(far, high(l, x + (int) (w[0] * d), z + (int) (w[1] * d)) - h + 20);
				all.add(new Spot(new BlockPos(x, h, z), w[0], w[1], drop + Math.min(45, far) * .4 + (w[0] < 0 ? 4 : 0)));
			}
		}
		return best(all, most, 70);
	}
	/** Flat ground with a steep hill right behind it. */
	protected static List<Spot> hills(ServerLevel l, BlockPos middle, int radius, int step, Predicate<Holder<Biome>> land, int most) {
		List<Spot> all = new ArrayList<>();
		for (int x = middle.getX() - radius; x <= middle.getX() + radius; x += step) for (int z = middle.getZ() - radius; z <= middle.getZ() + radius; z += step) {
			int h = high(l, x, z);
			if (h < 65 || !land.test(biomeAt(l, x, h, z))) continue;
			for (int[] w : new int[][] { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } }) {
				double score = 0;
				for (int back = 5; back <= 15; back += 5) score -= Math.abs(high(l, x - w[0] * back, z - w[1] * back) - h) * 1.5;
				for (int side = -8; side <= 8; side += 8) { int up = high(l, x + w[0] * 7 + w[1] * side, z + w[1] * 7 + w[0] * side) - h, top = high(l, x + w[0] * 14 + w[1] * side, z + w[1] * 14 + w[0] * side) - h; score += Math.min(up, 8) + Math.min(top, 14) * .7 - Math.abs(high(l, x + w[1] * side, z + w[0] * side) - h); }
				all.add(new Spot(new BlockPos(x, h, z), w[0], w[1], score));
			}
		}
		return best(all, most, 60);
	}
	/** Flat ground, as flat as it gets there. */
	protected static List<Spot> plains(ServerLevel l, BlockPos middle, int radius, int step, Predicate<Holder<Biome>> land, int most) {
		List<Spot> all = new ArrayList<>();
		for (int x = middle.getX() - radius; x <= middle.getX() + radius; x += step) for (int z = middle.getZ() - radius; z <= middle.getZ() + radius; z += step) {
			int h = high(l, x, z);
			if (h < 65 || !land.test(biomeAt(l, x, h, z))) continue;
			double score = 0;
			for (int a = 0; a < 8; a++) { for (int d : new int[] { 8, 16, 24 }) score -= Math.abs(high(l, x + (int) (Math.cos(a * Math.PI / 4) * d), z + (int) (Math.sin(a * Math.PI / 4) * d)) - h); score += Math.min(12, Math.max(0, high(l, x + (int) (Math.cos(a * Math.PI / 4) * 70), z + (int) (Math.sin(a * Math.PI / 4) * 70)) - h)) * .5; }
			all.add(new Spot(new BlockPos(x, h, z), 0, -1, score));
		}
		return best(all, most, 60);
	}
	private static List<Spot> best(List<Spot> all, int most, int apart) {
		all.sort(Comparator.comparingDouble((Spot s) -> -s.score));
		List<Spot> out = new ArrayList<>();
		for (Spot s : all) { if (out.size() >= most) break; if (out.stream().allMatch(o -> o.at.distSqr(s.at) > apart * apart)) out.add(s); }
		return out;
	}

	/** Moves the camera to where p is seen from the side: from the point, so far away, so high above it. angle: 0 = from the south, 90 = from the east. */
	protected void orbit(Vec3 p, double angle, double far, double up, int fov) {
		fov(fov);
		double a = Math.toRadians(angle);
		camera(p.x + Math.sin(a) * far, p.y + up, p.z + Math.cos(a) * far, p.x, p.y, p.z);
	}
}
