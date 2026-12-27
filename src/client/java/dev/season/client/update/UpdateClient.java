package dev.season.client.update;

import dev.season.Season;
import dev.season.update.Pack;
import dev.season.update.SameVersion;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientLoginNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;

/**
 * Looks for a new version of the pack at every start (the user's wish of 2026-12-27: no more files sent to friends).
 * It is fetched while the player is in the menu, a window says what is new, and it goes in as soon as the game is closed.
 * Whoever puts a file called {@code no-updates.txt} into the game folder is left alone.
 */
public final class UpdateClient implements ClientModInitializer {
	static final String PAGE = "https://github.com/l4oacooking/9LB-PaCK/releases";
	/** Another address is only for our tests. */
	private static final String LIST = System.getProperty("season.updates", PAGE + "/latest/download/pack.json");
	private static final List<String> FROM = List.of(PAGE + "/download/", "https://cdn.modrinth.com/data/", LIST.substring(0, LIST.lastIndexOf('/') + 1));

	/** What the window shows. {@code byHand}: why it cannot be done without the player, or empty. */
	record Ready(Pack pack, String byHand) {}
	private static volatile Ready ready;
	private static volatile Path mods;
	private static Path work;
	private static boolean shown;
	private static final AtomicBoolean STARTED = new AtomicBoolean();

	@Override public void onInitializeClient() {
		ClientLoginNetworking.registerGlobalReceiver(SameVersion.ASK, (mc, login, question, more) -> CompletableFuture.completedFuture(PacketByteBufs.create().writeUtf(SameVersion.mine())));
		FabricLoader loader = FabricLoader.getInstance();
		if (loader.isDevelopmentEnvironment() && System.getProperty("season.updates") == null || Files.exists(loader.getGameDir().resolve("no-updates.txt"))) return;
		work = loader.getGameDir().toAbsolutePath().normalize().resolve("9lb-update");
		Thread t = new Thread(() -> { try { look(); } catch (Exception e) { Season.LOG.info("No update: {}", e.toString()); } }, "9LB PaCK update");
		t.setDaemon(true);
		t.setPriority(Thread.MIN_PRIORITY);
		t.start();
		ClientTickEvents.END_CLIENT_TICK.register(UpdateClient::tick);
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> hand());
		// Some launchers end the game in other ways.
		Runtime.getRuntime().addShutdownHook(new Thread(UpdateClient::hand, "9LB PaCK update, last chance"));
	}

	private static String version(String id) { return FabricLoader.getInstance().getModContainer(id).map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("0"); }

	private static void look() throws Exception {
		Pack pack = Pack.read(new String(fetch(LIST, 1_000_000), StandardCharsets.UTF_8), FROM);
		String mine = version("season");
		boolean newer = Pack.compare(pack.version(), mine) > 0;
		if (!pack.minecraft().equals(version("minecraft")) || Pack.compare(pack.loader(), version("fabricloader")) > 0) {
			if (newer) ready = new Ready(pack, "It needs Minecraft " + pack.minecraft() + " with a newer Fabric, so it has to be installed once more.");
			return;
		}
		Path folder = folder();
		if (folder == null) { if (newer) ready = new Ready(pack, "The mods folder was not found."); return; }
		// Lunar leaves this folder in every game folder it uses.
		boolean lunar = Files.isDirectory(FabricLoader.getInstance().getGameDir().resolve(".ichor")) || folder.toString().contains(".lunarclient");
		Pack.Plan plan = pack.plan(mine, lunar, Pack.look(folder));
		Files.deleteIfExists(work.resolve("plan.txt"));
		if (plan.nothing()) return;
		if (Files.exists(work.resolve("failed.txt")) && Files.size(work.resolve("failed.txt")) >= 2) { ready = new Ready(pack, "It could not be put in place by itself."); return; }
		Path wait = Files.createDirectories(work.resolve("new"));
		List<String> lines = new ArrayList<>();
		for (Pack.Entry e : plan.get()) {
			get(e, wait.resolve(e.name()));
			lines.add("put\t" + e.sha512() + "\t" + e.name());
		}
		for (String s : plan.out()) lines.add("out\t" + s);
		// What an earlier version left waiting.
		try (DirectoryStream<Path> s = Files.newDirectoryStream(wait)) { for (Path p : s) if (plan.get().stream().noneMatch(e -> e.name().equals(p.getFileName().toString()))) Files.deleteIfExists(p); }
		Files.write(work.resolve("plan.txt"), lines);
		mods = folder;
		Season.LOG.info("Version {} is here: {} files, {} go", pack.version(), plan.get().size(), plan.out().size());
		ready = new Ready(pack, "");
	}

	/** The folder this mod was loaded from. */
	private static Path folder() {
		List<Path> maybe = new ArrayList<>();
		FabricLoader loader = FabricLoader.getInstance();
		loader.getModContainer("season").map(m -> m.getOrigin()).filter(o -> o.getKind() == ModOrigin.Kind.PATH).ifPresent(o -> { for (Path p : o.getPaths()) maybe.add(p.toAbsolutePath().normalize().getParent()); });
		maybe.add(loader.getGameDir().toAbsolutePath().normalize().resolve("mods"));
		for (Path p : maybe) if (p != null && Files.isDirectory(p)) try (DirectoryStream<Path> s = Files.newDirectoryStream(p, "*.jar")) {
			for (Path jar : s) if (Pack.id(jar).equals("season")) return p;
		} catch (IOException e) { }
		return null;
	}

	private static HttpURLConnection open(String url) throws IOException {
		HttpURLConnection c = (HttpURLConnection) URI.create(url).toURL().openConnection();
		c.setConnectTimeout(15_000);
		c.setReadTimeout(30_000);
		c.setRequestProperty("User-Agent", "modpack-updater");
		if (c.getResponseCode() != 200) throw new IOException(url + " says " + c.getResponseCode());
		return c;
	}

	private static byte[] fetch(String url, int most) throws IOException {
		try (InputStream in = open(url).getInputStream()) {
			byte[] all = in.readNBytes(most + 1);
			if (all.length > most) throw new IOException("too long: " + url);
			return all;
		}
	}

	/** Fetches a file unless it is there from last time. It only gets its name once it is whole and the right one. */
	private static void get(Pack.Entry e, Path to) throws Exception {
		if (Files.exists(to) && sum(Files.newInputStream(to), OutputStream.nullOutputStream(), e.size()).equals(e.sha512())) return;
		Path part = to.resolveSibling(e.name() + ".part");
		String sum;
		try (OutputStream out = Files.newOutputStream(part)) { sum = sum(open(e.url()).getInputStream(), out, e.size()); }
		if (!sum.equals(e.sha512())) { Files.deleteIfExists(part); throw new IOException(e.name() + " arrived damaged"); }
		Files.move(part, to, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
	}

	private static String sum(InputStream from, OutputStream to, long most) throws Exception {
		MessageDigest d = MessageDigest.getInstance("SHA-512");
		long all = 0;
		byte[] b = new byte[65536];
		try (from) { for (int n; (n = from.read(b)) > 0; ) { if ((all += n) > most) throw new IOException("bigger than it should be"); d.update(b, 0, n); to.write(b, 0, n); } }
		return HexFormat.of().formatHex(d.digest());
	}

	/** Shows the window once, and only where it does not interrupt anything. */
	private static void tick(Minecraft mc) {
		Ready r = ready;
		if (r == null || shown || mc.level != null || mc.getOverlay() != null || mc.screen == null) return;
		Screen s = mc.screen;
		if (!(s instanceof TitleScreen || s instanceof JoinMultiplayerScreen || s instanceof SelectWorldScreen || s.getClass().getName().startsWith("com.moonsworth."))) return;
		shown = true;
		mc.setScreen(new UpdateScreen(s, r));
	}

	/** Hands the rest over to {@code Swap}, which waits until this game is gone. */
	private static void hand() {
		Path to = mods;
		if (to == null || !STARTED.compareAndSet(false, true)) return;
		try {
			// One class, taken out of our own file, because that file is about to be replaced.
			Path run = work.resolve("run"), cls = run.resolve("dev/season/update/Swap.class");
			Files.createDirectories(cls.getParent());
			try (InputStream in = UpdateClient.class.getResourceAsStream("/dev/season/update/Swap.class")) { Files.write(cls, in.readAllBytes()); }
			Path bin = Path.of(System.getProperty("java.home"), "bin"), java = bin.resolve("javaw.exe");
			if (!Files.exists(java)) java = bin.resolve(Files.exists(bin.resolve("java.exe")) ? "java.exe" : "java");
			new ProcessBuilder(java.toString(), "-Xmx64m", "-XX:+UseSerialGC", "-cp", run.toString(), "dev.season.update.Swap", "" + ProcessHandle.current().pid(), to.toString(), work.toString())
				.directory(work.toFile()).redirectErrorStream(true).redirectOutput(work.resolve("last.txt").toFile()).start();
		} catch (Exception e) { Season.LOG.warn("The new version stays outside until next time", e); }
	}
}
