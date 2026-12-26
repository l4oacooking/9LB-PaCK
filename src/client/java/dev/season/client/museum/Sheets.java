package dev.season.client.museum;

import com.mojang.blaze3d.platform.NativeImage;
import dev.season.Season;
import dev.season.museum.Land;
import dev.season.museum.MuseumNet;
import dev.season.museum.Sketch;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

/** Turns drawn paper into textures: treasure maps and empty sheets for letters. Each is drawn once. */
final class Sheets {
	private static final Map<String, Identifier> MADE = new HashMap<>();

	private Sheets() {}

	private static int[] draw(MuseumNet.Picture p) { return Sketch.draw(Land.unpack(p.land()), p.mark(), p.hunt()); }
	static Identifier map(MuseumNet.Picture p) { return MADE.computeIfAbsent("map_" + p.hunt(), n -> put(n, Sketch.SIZE, Sketch.SIZE, draw(p))); }

	/** Draws a map beside the game, which would stand still for a moment otherwise, and then goes on with {@code then}. */
	static void prepare(MuseumNet.Picture p, Runnable then) {
		if (MADE.containsKey("map_" + p.hunt())) { then.run(); return; }
		Minecraft mc = Minecraft.getInstance();
		CompletableFuture.supplyAsync(() -> draw(p), Util.backgroundExecutor()).whenCompleteAsync((pixels, error) -> {
			if (error != null) Season.LOG.error("Could not draw treasure map {}", p.hunt(), error);
			if (error != null || mc.level == null) return;
			MADE.computeIfAbsent("map_" + p.hunt(), n -> put(n, Sketch.SIZE, Sketch.SIZE, pixels));
			then.run();
		}, mc);
	}
	static Identifier sheet(int w, int h, int seed) { return MADE.computeIfAbsent("sheet_" + w + "_" + h + "_" + seed, n -> put(n, w, h, Sketch.sheet(w, h, seed))); }

	private static Identifier put(String name, int w, int h, int[] pixels) {
		NativeImage image = new NativeImage(w, h, false);
		for (int i = 0; i < pixels.length; i++) image.setPixel(i % w, i / w, pixels[i]);
		Identifier id = Season.id("museum/" + name);
		Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "Season " + name, image));
		return id;
	}

	/** Another world has other maps. */
	static void clear() { MADE.values().forEach(Minecraft.getInstance().getTextureManager()::release); MADE.clear(); }
}
