package dev.season.client.look;

import com.mojang.blaze3d.platform.Monitor;
import com.mojang.blaze3d.platform.VideoMode;
import com.mojang.blaze3d.platform.Window;
import dev.season.Season;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

/**
 * Full screen as a window without a frame, so other windows can lie on top and changing to them is instant.
 * Minecraft, or Lunar, goes to full screen its own way, and this then only corrects the window. So it does not matter which of them did it or what Lunar's own switch says.
 * The window is one row higher than the screen on purpose: one that fits exactly is taken over by the graphics driver as real full screen.
 */
public final class Borderless implements ClientModInitializer {
	/** Where a window lies and how big it is. */
	record Place(int x, int y, int width, int height) {
		static Place of(Window w) { return new Place(w.getX(), w.getY(), w.getScreenWidth(), w.getScreenHeight()); }
		static Place over(Monitor m) { VideoMode v = m.getCurrentMode(); return new Place(m.getX(), m.getY(), v.getWidth(), v.getHeight() + 1); }
		boolean covers(Place other) { return width >= other.width && height >= other.height - 1; }
	}

	/** Ticks to wait before each try. Minecraft changes the window a moment after it says so, at the start even seconds later. */
	private static final int[] WAIT = { 2, 6, 20, 40, 80, 160 };
	private static final int CALM = 100;
	private static boolean on = true, ours;
	private static int tries, calm, waited;
	private static Place before;

	/** The pack for the normal launcher has a mod of its own for this. */
	public static boolean possible() { return Util.getPlatform() == Util.OS.WINDOWS && !FabricLoader.getInstance().isModLoaded("cwb"); }

	@Override public void onInitializeClient() {
		if (!possible()) return;
		on = !"false".equals(read().getProperty("borderless"));
		ClientTickEvents.END_CLIENT_TICK.register(mc -> tick(mc.getWindow()));
	}

	/** What the switch in the video settings shows. */
	static boolean active() { return on && Minecraft.getInstance().options.fullscreen().get(); }

	/** On means borderless right now, off means a normal window. */
	static void set(boolean value) {
		on = value; tries = waited = 0;
		Properties p = read();
		p.setProperty("borderless", String.valueOf(value));
		try { Files.createDirectories(file().getParent()); try (var out = Files.newBufferedWriter(file())) { p.store(out, "9LB PaCK by L4oa"); } }
		catch (IOException e) { Season.LOG.warn("Could not save the borderless setting", e); }
		Minecraft.getInstance().options.fullscreen().set(value);
	}

	private static void tick(Window w) {
		if (w.isIconified() || w.getScreenWidth() == 0) return;
		if (!w.isFullscreen()) { if (ours) leave(w); else before = Place.of(w); tries = waited = 0; return; }
		Monitor monitor = on ? w.findBestMonitor() : null;
		if (monitor == null) return;
		Place want = Place.over(monitor);
		if (ours && Place.of(w).equals(want)) { waited = 0; if (++calm > CALM) tries = 0; return; }
		// If something else keeps changing the window, it wins; better than a window that jumps for ever.
		calm = 0;
		if (tries == WAIT.length || ++waited < WAIT[tries]) return;
		waited = 0;
		if (++tries == WAIT.length) Season.LOG.warn("Something else keeps changing the window, this is the last try: {} instead of {}", Place.of(w), want);
		GLFW.glfwSetWindowAttrib(w.handle(), GLFW.GLFW_DECORATED, GLFW.GLFW_FALSE);
		put(w, want);
		if (!ours) Season.LOG.info("Borderless: {}", want);
		ours = true;
	}

	private static void leave(Window w) {
		ours = false;
		GLFW.glfwSetWindowAttrib(w.handle(), GLFW.GLFW_DECORATED, GLFW.GLFW_TRUE);
		// Minecraft remembers the wrong size if the resolution was changed in between.
		Monitor monitor = w.findBestMonitor();
		if (before != null && monitor != null && Place.of(w).covers(Place.over(monitor))) put(w, before);
	}

	private static void put(Window w, Place p) { GLFW.glfwSetWindowMonitor(w.handle(), 0, p.x, p.y, p.width, p.height, GLFW.GLFW_DONT_CARE); }

	private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("9lb-pack.properties"); }

	private static Properties read() {
		Properties p = new Properties();
		if (Files.exists(file())) try (var in = Files.newBufferedReader(file())) { p.load(in); } catch (IOException | IllegalArgumentException e) { Season.LOG.warn("Could not read {}", file(), e); }
		return p;
	}
}
